package com.apexsports.app.data.repository

import android.content.Context
import android.net.Uri
import com.apexsports.app.core.NetworkModule
import com.apexsports.app.core.SecureStorage
import com.apexsports.app.data.local.MatchdayDatabase
import com.apexsports.app.data.remote.asStringOrNull
import com.apexsports.app.domain.model.EpgProgram
import com.apexsports.app.domain.model.IptvCategory
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.IptvSourceType
import com.apexsports.app.domain.model.PlaylistProfile
import com.apexsports.app.domain.model.StreamFormat
import com.apexsports.app.domain.parser.M3uParser
import com.apexsports.app.domain.parser.XmltvParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

data class ImportProgress(
    val isActive: Boolean = false,
    val label: String = "",
    val detail: String = "",
    val percent: Int? = null
)

data class SmartSyncSummary(
    val updatedCount: Int = 0,
    val epgOnlyCount: Int = 0,
    val skippedCount: Int = 0,
    val failedCount: Int = 0
)

class IptvRepository(
    private val context: Context,
    private val secureStorage: SecureStorage,
    val database: MatchdayDatabase
) {
    private val _playlists = MutableStateFlow<List<PlaylistProfile>>(emptyList())
    val playlists: StateFlow<List<PlaylistProfile>> = _playlists.asStateFlow()

    private val _channels = MutableStateFlow<List<IptvChannel>>(emptyList())
    val channels: StateFlow<List<IptvChannel>> = _channels.asStateFlow()

    private val _categories = MutableStateFlow<List<IptvCategory>>(emptyList())
    val categories: StateFlow<List<IptvCategory>> = _categories.asStateFlow()

    private val _currentEpgByTvgId = MutableStateFlow<Map<String, EpgProgram>>(emptyMap())
    val currentEpgByTvgId: StateFlow<Map<String, EpgProgram>> = _currentEpgByTvgId.asStateFlow()

    private val _importProgress = MutableStateFlow(ImportProgress())
    val importProgress: StateFlow<ImportProgress> = _importProgress.asStateFlow()

    private val _playlistVersion = MutableStateFlow(0L)
    val playlistVersion: StateFlow<Long> = _playlistVersion.asStateFlow()

    private val _lastSyncError = MutableStateFlow<String?>(null)
    val lastSyncError: StateFlow<String?> = _lastSyncError.asStateFlow()

    suspend fun loadCachedPlaylists() = withContext(Dispatchers.IO) {
        val saved = secureStorage.getPlaylists()
        _playlists.value = saved
        rebuildMergedFlows()
        _currentEpgByTvgId.value = database.getCurrentProgramsByTvgId()
    }

    suspend fun addOrUpdateXtreamPlaylist(
        existingId: String? = null,
        playlistName: String,
        serverInput: String,
        username: String,
        password: String,
        epgUrlOverride: String = "",
        preferredFormat: StreamFormat,
        refreshEpgAfterImport: Boolean = true,
        progressPrefix: String = ""
    ): Result<PlaylistProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedServer = NetworkModule.normalizeServerUrl(serverInput)
            require(normalizedServer.isNotBlank()) { "Please enter a valid server URL." }
            val trimmedUser = username.trim()
            val trimmedPass = password.trim()
            require(trimmedUser.isNotBlank() && trimmedPass.isNotBlank()) {
                "Username and password are required."
            }

            fun emitProgress(label: String, detail: String, pct: Int?) {
                _importProgress.value = ImportProgress(
                    isActive = true,
                    label = if (progressPrefix.isBlank()) label else "$progressPrefix $label",
                    detail = detail,
                    percent = pct?.coerceIn(0, 100)
                )
            }

            emitProgress("Connecting to Xtream server...", playlistName, 5)
            val service = NetworkModule.createXtreamApiService(normalizedServer)
            val authResponse = service.authenticate(trimmedUser, trimmedPass)
            val userInfo = authResponse.userInfo
                ?: throw IllegalStateException("Server did not return valid Xtream account info.")

            val authFlag = userInfo.auth.asStringOrNull()
            if (authFlag == "0" || userInfo.status.equals("Disabled", ignoreCase = true) ||
                userInfo.status.equals("Expired", ignoreCase = true)
            ) {
                throw IllegalStateException("Login failed: ${userInfo.message ?: userInfo.status ?: "Invalid credentials"}")
            }

            val playlistId = existingId ?: UUID.randomUUID().toString().take(8)
            val hostTitle = normalizedServer.removePrefix("http://").removePrefix("https://")
            val finalName = playlistName.trim().ifBlank { hostTitle }

            emitProgress("Fetching categories...", finalName, 15)
            val categoryDtos = runCatching {
                service.getLiveCategories(trimmedUser, trimmedPass)
            }.getOrDefault(emptyList())

            val categoryMap = linkedMapOf<String, String>()
            categoryDtos.forEach { dto ->
                val id = dto.categoryId.asStringOrNull() ?: return@forEach
                categoryMap[id] = dto.categoryName?.trim().orEmpty().ifBlank { "Category $id" }
            }

            emitProgress("Streaming live streams...", finalName, 20)
            val encodedUser = encodeSegment(trimmedUser)
            val encodedPass = encodeSegment(trimmedPass)
            val primaryExt = if (preferredFormat == StreamFormat.HLS) "m3u8" else "ts"
            val fallbackExt = if (primaryExt == "ts") "m3u8" else "ts"
            val streamsUrl = "$normalizedServer/player_api.php?username=$encodedUser&password=$encodedPass&action=get_live_streams"

            // Stream JSON one channel at a time directly into a SQLite staging table (~2-4 MB peak RAM even for 60k+ channels!)
            val stagingId = "__stg_$playlistId"
            database.deleteChannelsForPlaylistId(stagingId)
            val seenIds = HashSet<String>()
            val distinctCategories = HashSet<String>()
            val batch = ArrayList<IptvChannel>(1_000)
            var totalImported = 0

            val streamedOk = runCatching {
                NetworkModule.streamingOkHttpClient.newCall(Request.Builder().url(streamsUrl).build()).execute().use { resp ->
                    if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                    val body = resp.body ?: throw IllegalStateException("Empty streams response")
                    val totalBytes = body.contentLength()
                    val counted = XmltvParser.CountingInputStream(body.byteStream()) { read ->
                        val dlPct = if (totalBytes > 0L) {
                            20 + ((read * 74L) / totalBytes).toInt().coerceIn(0, 74)
                        } else null
                        val mb = "%.1f".format(read / (1024f * 1024f))
                        val detail = if (totalImported > 0) "$totalImported ch • $mb MB" else "$finalName • $mb MB"
                        emitProgress("Streaming & indexing...", detail, dlPct)
                    }
                    android.util.JsonReader(counted.bufferedReader(Charsets.UTF_8)).use { reader ->
                        reader.isLenient = true
                        reader.beginArray()
                        var idx = 0
                        while (reader.hasNext()) {
                            var streamId: String? = null
                            var nameRaw: String? = null
                            var catId: String? = null
                            var streamIcon: String? = null
                            var epgChannelId: String? = null
                            var tvArchive = 0
                            var tvArchiveDuration: Int? = null
                            reader.beginObject()
                            while (reader.hasNext()) {
                                when (reader.nextName()) {
                                    "stream_id" -> streamId = readJsonTokenAsString(reader)
                                    "name" -> nameRaw = readJsonTokenAsString(reader)
                                    "category_id" -> catId = readJsonTokenAsString(reader)
                                    "stream_icon" -> streamIcon = readJsonTokenAsString(reader)
                                    "epg_channel_id" -> epgChannelId = readJsonTokenAsString(reader)
                                    "tv_archive" -> tvArchive = readJsonTokenAsString(reader)?.toIntOrNull() ?: 0
                                    "tv_archive_duration" -> tvArchiveDuration = readJsonTokenAsString(reader)?.toIntOrNull()
                                    else -> reader.skipValue()
                                }
                            }
                            reader.endObject()

                            val sid = streamId?.takeIf { it.isNotBlank() } ?: continue
                            val name = nameRaw?.trim().orEmpty().ifBlank { "Channel $sid" }
                            val groupName = catId?.let { categoryMap[it] } ?: "Uncategorized"
                            val baseId = "${stagingId}_$sid"
                            val uniqueId = if (seenIds.add(baseId)) baseId else "${baseId}_$idx"
                            val archiveDays = tvArchiveDuration ?: if (tvArchive == 1) 3 else 0
                            val combined = "$groupName $name"
                            distinctCategories.add(groupName)

                            batch.add(
                                IptvChannel(
                                    id = uniqueId,
                                    name = name,
                                    streamUrl = "$normalizedServer/live/$encodedUser/$encodedPass/$sid.$primaryExt",
                                    fallbackStreamUrl = "$normalizedServer/live/$encodedUser/$encodedPass/$sid.$fallbackExt",
                                    logoUrl = streamIcon?.takeIf { it.isNotBlank() },
                                    groupTitle = groupName,
                                    categoryId = catId,
                                    tvgId = epgChannelId?.takeIf { it.isNotBlank() },
                                    tvgName = name,
                                    epgChannelId = epgChannelId?.takeIf { it.isNotBlank() },
                                    playlistId = stagingId,
                                    playlistName = finalName,
                                    language = M3uParser.detectLanguage(combined),
                                    catchupType = if (tvArchive == 1) "xtream" else null,
                                    catchupDays = archiveDays,
                                    isPpv = combined.contains("ppv", ignoreCase = true) ||
                                        combined.contains("sunday ticket", ignoreCase = true) ||
                                        combined.contains("event only", ignoreCase = true)
                                )
                            )
                            idx++
                            totalImported++
                            if (batch.size >= 1_000) {
                                database.insertChannelsBatch(batch)
                                batch.clear()
                                if (totalBytes <= 0L) {
                                    emitProgress("Indexing streams...", "$totalImported channels", null)
                                }
                            }
                        }
                        reader.endArray()
                    }
                }
                if (batch.isNotEmpty()) {
                    database.insertChannelsBatch(batch)
                    batch.clear()
                }
                true
            }.getOrElse {
                database.deleteChannelsForPlaylistId(stagingId)
                false
            }

            if (!streamedOk) {
                throw IllegalStateException("Failed to stream live channel list from Xtream server.")
            }

            // Preserve existing channels if server returned empty unexpectedly
            if (totalImported == 0) {
                database.deleteChannelsForPlaylistId(stagingId)
                if (existingId != null && database.countChannelsForPlaylist(existingId) > 0) {
                    throw IllegalStateException("Server returned 0 channels; preserved existing playlist.")
                }
            } else {
                emitProgress("Finalizing $totalImported channels...", finalName, 96)
                database.swapStagedPlaylistChannels(stagingId, playlistId)
            }

            val defaultEpg = epgUrlOverride.trim().ifBlank {
                "$normalizedServer/xmltv.php?username=$encodedUser&password=$encodedPass"
            }

            val existing = _playlists.value.firstOrNull { it.id == playlistId }
            val now = System.currentTimeMillis()
            val profile = PlaylistProfile(
                id = playlistId,
                name = finalName,
                sourceType = IptvSourceType.XTREAM,
                displayTitle = hostTitle,
                serverUrl = normalizedServer,
                username = trimmedUser,
                password = trimmedPass,
                epgUrl = defaultEpg,
                isEnabled = existing?.isEnabled ?: true,
                isPreferred = existing?.isPreferred ?: _playlists.value.isEmpty(),
                sourceNumber = existing?.sourceNumber ?: (_playlists.value.size + 1),
                status = userInfo.status ?: "Active",
                expiresAt = formatUnixExpiry(userInfo.expDate.asStringOrNull()),
                maxConnections = userInfo.maxConnections.asStringOrNull(),
                activeConnections = userInfo.activeCons.asStringOrNull(),
                channelCount = totalImported,
                categoryCount = categoryMap.size.coerceAtLeast(distinctCategories.size),
                epgProgramCount = existing?.epgProgramCount ?: 0,
                epgCoveragePercent = existing?.epgCoveragePercent ?: 0,
                lastSyncedEpochMillis = now,
                lastEpgSyncedEpochMillis = existing?.lastEpgSyncedEpochMillis,
                epgEtag = existing?.epgEtag,
                epgLastModified = existing?.epgLastModified,
                lastFailedEpochMillis = null
            )

            saveProfile(profile)
            database.logDiagnostic("Playlist", "Imported Xtream \"$finalName\": $totalImported channels.")
            rebuildMergedFlows()
            emitProgress("Playlist ready", "$totalImported channels", 100)

            // Best-effort EPG guide import (never fails playlist import)
            if (refreshEpgAfterImport) {
                runCatching { refreshGuideForPlaylist(profile.id, defaultEpg, progressPrefix = progressPrefix) }
            }

            _lastSyncError.value = null
            _importProgress.value = ImportProgress(false)
            _playlists.value.firstOrNull { it.id == playlistId } ?: profile
        }.onFailure { err ->
            _importProgress.value = ImportProgress(false)
            _lastSyncError.value = err.localizedMessage ?: "Failed to connect to Xtream server."
            existingId?.let { id ->
                _playlists.value.firstOrNull { it.id == id }?.let { saveProfile(it.copy(lastFailedEpochMillis = System.currentTimeMillis())) }
            }
            database.logDiagnostic("Playlist", "Xtream import error: ${err.localizedMessage}", isError = true)
        }
    }

    suspend fun addOrUpdateM3uFromUrl(
        existingId: String? = null,
        playlistName: String,
        playlistUrlInput: String,
        epgUrlInput: String,
        refreshEpgAfterImport: Boolean = true,
        progressPrefix: String = "",
        forceDownload: Boolean = true
    ): Result<PlaylistProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val url = NetworkModule.normalizeServerUrl(playlistUrlInput)
            require(url.isNotBlank()) { "Please enter an M3U/M3U8 playlist URL." }

            fun emitProgress(label: String, detail: String, pct: Int?) {
                _importProgress.value = ImportProgress(
                    isActive = true,
                    label = if (progressPrefix.isBlank()) label else "$progressPrefix $label",
                    detail = detail,
                    percent = pct?.coerceIn(0, 100)
                )
            }

            emitProgress("Checking M3U playlist...", playlistName, 5)
            val playlistId = existingId ?: UUID.randomUUID().toString().take(8)
            val existing = _playlists.value.firstOrNull { it.id == playlistId }
            val hostTitle = runCatching { Uri.parse(url).host }.getOrNull()?.takeIf { it.isNotBlank() } ?: "M3U Playlist"
            val finalName = playlistName.trim().ifBlank { hostTitle }

            val reqBuilder = Request.Builder().url(url)
            if (!forceDownload && existing != null && existing.channelCount > 0 && existing.m3uUrl == url) {
                existing.m3uEtag?.takeIf { it.isNotBlank() }?.let { reqBuilder.header("If-None-Match", it) }
                existing.m3uLastModified?.takeIf { it.isNotBlank() }?.let { reqBuilder.header("If-Modified-Since", it) }
            }

            var respEtag: String? = null
            var respLastMod: String? = null
            val parsed = NetworkModule.streamingOkHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 304 && existing != null) {
                    val refreshedProfile = existing.copy(
                        lastSyncedEpochMillis = System.currentTimeMillis(),
                        lastFailedEpochMillis = null
                    )
                    saveProfile(refreshedProfile)
                    database.logDiagnostic("Playlist", "M3U \"$finalName\" unchanged (304 Not Modified).")
                    if (refreshEpgAfterImport && refreshedProfile.epgUrl.isNotBlank()) {
                        runCatching { refreshGuideForPlaylist(playlistId, refreshedProfile.epgUrl, progressPrefix = progressPrefix, forceDownload = forceDownload) }
                    }
                    _importProgress.value = ImportProgress(false)
                    return@runCatching _playlists.value.firstOrNull { it.id == playlistId } ?: refreshedProfile
                }
                if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                respEtag = resp.header("ETag")
                respLastMod = resp.header("Last-Modified")
                val body = resp.body ?: throw IllegalStateException("Empty response")
                val totalBytes = body.contentLength()
                val counted = XmltvParser.CountingInputStream(body.byteStream()) { read ->
                    val pct = if (totalBytes > 0L) 5 + ((read * 55L) / totalBytes).toInt().coerceIn(0, 55) else null
                    val mb = "%.1f".format(read / (1024f * 1024f))
                    emitProgress("Downloading M3U playlist...", "$finalName • $mb MB", pct)
                }
                counted.bufferedReader(Charsets.UTF_8).use { reader ->
                    M3uParser.parseLines(
                        lines = reader.lineSequence(),
                        playlistId = playlistId,
                        playlistName = finalName,
                        onChannelParsed = { chCount ->
                            if (totalBytes <= 0L) {
                                emitProgress("Parsing M3U playlist...", "$chCount channels found", null)
                            }
                        }
                    )
                }
            }
            if (parsed.channels.isEmpty()) {
                throw IllegalStateException("No playable channels found; existing data preserved.")
            }

            emitProgress("Indexing ${parsed.channels.size} channels...", finalName, 62)
            database.replacePlaylistChannels(playlistId, parsed.channels) { done, total ->
                val pct = 62 + if (total > 0) ((done * 36L) / total).toInt() else 36
                emitProgress("Indexing channels...", "$done / $total", pct)
            }

            val resolvedEpg = epgUrlInput.trim().ifBlank { parsed.detectedEpgUrl.orEmpty() }
            val profile = PlaylistProfile(
                id = playlistId,
                name = finalName,
                sourceType = IptvSourceType.M3U_URL,
                displayTitle = hostTitle,
                m3uUrl = url,
                epgUrl = resolvedEpg,
                isEnabled = existing?.isEnabled ?: true,
                isPreferred = existing?.isPreferred ?: _playlists.value.isEmpty(),
                sourceNumber = existing?.sourceNumber ?: (_playlists.value.size + 1),
                status = "Active",
                channelCount = parsed.channels.size,
                categoryCount = parsed.categories.size,
                epgProgramCount = existing?.epgProgramCount ?: 0,
                epgCoveragePercent = existing?.epgCoveragePercent ?: 0,
                lastSyncedEpochMillis = System.currentTimeMillis(),
                lastEpgSyncedEpochMillis = existing?.lastEpgSyncedEpochMillis,
                m3uEtag = respEtag ?: existing?.m3uEtag,
                m3uLastModified = respLastMod ?: existing?.m3uLastModified,
                epgEtag = existing?.epgEtag,
                epgLastModified = existing?.epgLastModified,
                lastFailedEpochMillis = null
            )

            saveProfile(profile)
            database.logDiagnostic("Playlist", "Imported M3U \"$finalName\": ${parsed.channels.size} channels.")
            rebuildMergedFlows()
            emitProgress("Playlist ready", "${parsed.channels.size} channels", 100)

            if (refreshEpgAfterImport && resolvedEpg.isNotBlank()) {
                runCatching { refreshGuideForPlaylist(playlistId, resolvedEpg, progressPrefix = progressPrefix, forceDownload = forceDownload) }
            }

            _lastSyncError.value = null
            _importProgress.value = ImportProgress(false)
            _playlists.value.firstOrNull { it.id == playlistId } ?: profile
        }.onFailure { err ->
            _importProgress.value = ImportProgress(false)
            _lastSyncError.value = err.localizedMessage ?: "Failed to load M3U playlist."
            existingId?.let { id ->
                _playlists.value.firstOrNull { it.id == id }?.let { saveProfile(it.copy(lastFailedEpochMillis = System.currentTimeMillis())) }
            }
            database.logDiagnostic("Playlist", "M3U import error: ${err.localizedMessage}", isError = true)
        }
    }

    suspend fun addM3uFromLocalUri(
        playlistName: String,
        uri: Uri,
        displayFileName: String,
        epgUrlInput: String,
        refreshEpgAfterImport: Boolean = true
    ): Result<PlaylistProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val playlistId = UUID.randomUUID().toString().take(8)
            val fileName = displayFileName.ifBlank { "local_playlist.m3u" }
            val finalName = playlistName.trim().ifBlank { fileName }

            val totalBytes = runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            }.getOrDefault(-1L)

            _importProgress.value = ImportProgress(true, "Reading local M3U...", displayFileName, 5)
            val parsed = context.contentResolver.openInputStream(uri)?.use { stream ->
                val counted = XmltvParser.CountingInputStream(stream) { read ->
                    val pct = if (totalBytes > 0L) 5 + ((read * 55L) / totalBytes).toInt().coerceIn(0, 55) else null
                    val mb = "%.1f".format(read / (1024f * 1024f))
                    _importProgress.value = ImportProgress(true, "Reading local M3U...", "$displayFileName • $mb MB", pct)
                }
                counted.bufferedReader(Charsets.UTF_8).use { reader ->
                    M3uParser.parseLines(
                        lines = reader.lineSequence(),
                        playlistId = playlistId,
                        playlistName = finalName,
                        onChannelParsed = { chCount ->
                            if (totalBytes <= 0L) {
                                _importProgress.value = ImportProgress(true, "Parsing local M3U...", "$chCount channels", null)
                            }
                        }
                    )
                }
            } ?: throw IllegalStateException("Could not read selected file.")
            if (parsed.channels.isEmpty()) {
                throw IllegalStateException("No playable channels found in file.")
            }

            _importProgress.value = ImportProgress(true, "Indexing ${parsed.channels.size} channels...", finalName, 62)
            database.replacePlaylistChannels(playlistId, parsed.channels) { done, total ->
                val pct = 62 + if (total > 0) ((done * 36L) / total).toInt() else 36
                _importProgress.value = ImportProgress(true, "Indexing channels...", "$done / $total", pct)
            }

            val resolvedEpg = epgUrlInput.trim().ifBlank { parsed.detectedEpgUrl.orEmpty() }
            val profile = PlaylistProfile(
                id = playlistId,
                name = finalName,
                sourceType = IptvSourceType.M3U_FILE,
                displayTitle = fileName,
                epgUrl = resolvedEpg,
                localFileName = fileName,
                isEnabled = true,
                isPreferred = _playlists.value.isEmpty(),
                sourceNumber = _playlists.value.size + 1,
                status = "Active",
                channelCount = parsed.channels.size,
                categoryCount = parsed.categories.size,
                lastSyncedEpochMillis = System.currentTimeMillis()
            )

            saveProfile(profile)
            database.logDiagnostic("Playlist", "Imported local M3U \"$finalName\": ${parsed.channels.size} channels.")
            rebuildMergedFlows()

            if (refreshEpgAfterImport && resolvedEpg.isNotBlank()) {
                runCatching { refreshGuideForPlaylist(playlistId, resolvedEpg) }
            }

            _lastSyncError.value = null
            _importProgress.value = ImportProgress(false)
            _playlists.value.firstOrNull { it.id == playlistId } ?: profile
        }.onFailure { err ->
            _importProgress.value = ImportProgress(false)
            _lastSyncError.value = err.localizedMessage ?: "Failed to import local M3U."
            database.logDiagnostic("Playlist", "Local M3U error: ${err.localizedMessage}", isError = true)
        }
    }

    suspend fun refreshGuideForPlaylist(
        playlistId: String,
        epgUrl: String,
        progressPrefix: String = "",
        forceDownload: Boolean = true
    ): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = NetworkModule.normalizeServerUrl(epgUrl)
                require(url.isNotBlank()) { "No EPG URL configured." }

                fun emitProgress(label: String, detail: String, pct: Int?) {
                    _importProgress.value = ImportProgress(
                        isActive = true,
                        label = if (progressPrefix.isBlank()) label else "$progressPrefix $label",
                        detail = detail,
                        percent = pct?.coerceIn(0, 100)
                    )
                }

                val existingProfile = _playlists.value.firstOrNull { it.id == playlistId }
                emitProgress("Checking TV guide (XMLTV)...", "", 2)

                val keepSince = System.currentTimeMillis() - 48 * 3600_000L
                var insertedCount = 0
                var lastBytesRead = 0L

                val reqBuilder = Request.Builder().url(url)
                if (!forceDownload && existingProfile != null && existingProfile.epgProgramCount > 0 && existingProfile.epgUrl == url) {
                    existingProfile.epgEtag?.takeIf { it.isNotBlank() }?.let { reqBuilder.header("If-None-Match", it) }
                    existingProfile.epgLastModified?.takeIf { it.isNotBlank() }?.let { reqBuilder.header("If-Modified-Since", it) }
                }

                var respEtag: String? = null
                var respLastMod: String? = null
                var cleared = false
                val totalCount = NetworkModule.streamingOkHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    if (resp.code == 304 && existingProfile != null) {
                        saveProfile(existingProfile.copy(lastEpgSyncedEpochMillis = System.currentTimeMillis()))
                        database.logDiagnostic("EPG", "Guide unchanged (304 Not Modified).")
                        _importProgress.value = ImportProgress(false)
                        return@runCatching existingProfile.epgProgramCount
                    }
                    if (!resp.isSuccessful) throw IllegalStateException("EPG HTTP ${resp.code}")
                    respEtag = resp.header("ETag")
                    respLastMod = resp.header("Last-Modified")
                    val body = resp.body ?: throw IllegalStateException("Empty EPG response")
                    val totalBytes = body.contentLength()
                    val bodyStream = body.byteStream()
                    // Only clear old guide AFTER server confirmed 200 OK!
                    database.clearPlaylistEpgAndPrune(playlistId, keepSince)
                    cleared = true
                    // Stream each 1,500-row batch straight into SQLite (constant ~2 MB RAM!)
                    XmltvParser.parse(
                        rawStream = bodyStream,
                        sourcePlaylistId = playlistId,
                        minEndEpochMillis = keepSince,
                        onBatch = { batch ->
                            database.insertEpgBatch(playlistId, batch, keepSince)
                            insertedCount += batch.size
                            val pct = if (totalBytes > 0L) {
                                2 + ((lastBytesRead * 96L) / totalBytes).toInt().coerceIn(0, 96)
                            } else null
                            emitProgress("Indexing TV guide...", "$insertedCount listings", pct)
                        },
                        onBytesRead = { bytes ->
                            lastBytesRead = bytes
                            val pct = if (totalBytes > 0L) {
                                2 + ((bytes * 96L) / totalBytes).toInt().coerceIn(0, 96)
                            } else null
                            val mb = "%.1f".format(bytes / (1024f * 1024f))
                            val detail = if (insertedCount > 0) "$insertedCount listings • $mb MB" else "$mb MB"
                            emitProgress("Downloading & indexing guide...", detail, pct)
                        }
                    )
                }

                emitProgress("Finalizing TV guide...", "$totalCount listings", 99)
                val enabledIds = _playlists.value.filter { it.isEnabled }.map { it.id }
                val coverage = database.getEpgCoveragePercent(enabledIds)

                _playlists.value.firstOrNull { it.id == playlistId }?.let { profile ->
                    saveProfile(
                        profile.copy(
                            epgUrl = url,
                            epgProgramCount = totalCount,
                            epgCoveragePercent = coverage,
                            lastEpgSyncedEpochMillis = System.currentTimeMillis(),
                            epgEtag = respEtag ?: profile.epgEtag,
                            epgLastModified = respLastMod ?: profile.epgLastModified
                        )
                    )
                }
                _currentEpgByTvgId.value = database.getCurrentProgramsByTvgId()
                database.logDiagnostic("EPG", "Guide refreshed: $totalCount programs ($coverage% coverage).")
                _importProgress.value = ImportProgress(false)
                totalCount
            }.onFailure { err ->
                _importProgress.value = ImportProgress(false)
                database.logDiagnostic("EPG", "Guide refresh failed: ${err.localizedMessage}", isError = true)
            }
        }

    suspend fun refreshAllEnabledGuides(): Int {
        val targets = _playlists.value.filter { it.isEnabled && it.epgUrl.isNotBlank() }
        var success = 0
        targets.forEachIndexed { idx, p ->
            val prefix = if (targets.size > 1) "[${idx + 1}/${targets.size}]" else ""
            if (refreshGuideForPlaylist(p.id, p.epgUrl, progressPrefix = prefix).isSuccess) success++
        }
        return success
    }

    suspend fun syncPlaylist(
        playlistId: String,
        preferredFormat: StreamFormat,
        refreshEpgAfterImport: Boolean = true,
        progressPrefix: String = ""
    ): Result<PlaylistProfile> {
        val profile = _playlists.value.firstOrNull { it.id == playlistId }
            ?: return Result.failure(IllegalStateException("Playlist not found."))
        return when (profile.sourceType) {
            IptvSourceType.XTREAM -> addOrUpdateXtreamPlaylist(
                existingId = profile.id,
                playlistName = profile.name,
                serverInput = profile.serverUrl,
                username = profile.username,
                password = profile.password,
                epgUrlOverride = profile.epgUrl,
                preferredFormat = preferredFormat,
                refreshEpgAfterImport = refreshEpgAfterImport,
                progressPrefix = progressPrefix
            )
            IptvSourceType.M3U_URL -> addOrUpdateM3uFromUrl(
                existingId = profile.id,
                playlistName = profile.name,
                playlistUrlInput = profile.m3uUrl,
                epgUrlInput = profile.epgUrl,
                refreshEpgAfterImport = refreshEpgAfterImport,
                progressPrefix = progressPrefix
            )
            IptvSourceType.M3U_FILE ->
                Result.failure(IllegalStateException("Re-import the local .m3u file to update it."))
            IptvSourceType.NONE -> Result.failure(IllegalStateException("Unsupported source."))
        }
    }

    suspend fun syncStaleEnabledPlaylists(
        preferredFormat: StreamFormat,
        channelIntervalMs: Long,
        epgIntervalMs: Long,
        failureBackoffMs: Long = 30L * 60_000L
    ): SmartSyncSummary {
        val now = System.currentTimeMillis()
        val targets = _playlists.value.filter { it.isEnabled }
        var updated = 0
        var epgOnly = 0
        var skipped = 0
        var failed = 0
        targets.forEachIndexed { idx, p ->
            val lastFail = p.lastFailedEpochMillis
            if (lastFail != null && now - lastFail < failureBackoffMs) {
                skipped++
                return@forEachIndexed
            }
            val channelsStale = p.sourceType != IptvSourceType.M3U_FILE &&
                (p.lastSyncedEpochMillis == null || now - p.lastSyncedEpochMillis >= channelIntervalMs)
            val epgStale = p.epgUrl.isNotBlank() &&
                (p.lastEpgSyncedEpochMillis == null || now - p.lastEpgSyncedEpochMillis >= epgIntervalMs)
            val prefix = if (targets.size > 1) "[${idx + 1}/${targets.size}]" else ""
            when {
                channelsStale -> {
                    val res = when (p.sourceType) {
                        IptvSourceType.M3U_URL -> addOrUpdateM3uFromUrl(
                            existingId = p.id,
                            playlistName = p.name,
                            playlistUrlInput = p.m3uUrl,
                            epgUrlInput = p.epgUrl,
                            refreshEpgAfterImport = epgStale,
                            progressPrefix = prefix,
                            forceDownload = false
                        )
                        else -> syncPlaylist(p.id, preferredFormat, refreshEpgAfterImport = epgStale, progressPrefix = prefix)
                    }
                    if (res.isSuccess) updated++ else failed++
                }
                epgStale -> {
                    if (refreshGuideForPlaylist(p.id, p.epgUrl, progressPrefix = prefix, forceDownload = false).isSuccess) {
                        epgOnly++
                    } else {
                        failed++
                    }
                }
                else -> skipped++
            }
        }
        return SmartSyncSummary(updated, epgOnly, skipped, failed)
    }

    suspend fun syncAllEnabledPlaylists(
        preferredFormat: StreamFormat,
        refreshEpgAfterImport: Boolean = true
    ): Int {
        val targets = _playlists.value.filter { it.isEnabled && it.sourceType != IptvSourceType.M3U_FILE }
        var success = 0
        targets.forEachIndexed { idx, p ->
            val prefix = if (targets.size > 1) "[${idx + 1}/${targets.size}]" else ""
            if (syncPlaylist(p.id, preferredFormat, refreshEpgAfterImport = refreshEpgAfterImport, progressPrefix = prefix).isSuccess) {
                success++
            }
        }
        return success
    }

    suspend fun renamePlaylist(playlistId: String, newName: String) = withContext(Dispatchers.IO) {
        val clean = newName.trim()
        if (clean.isBlank()) return@withContext
        val updated = _playlists.value.map { if (it.id == playlistId) it.copy(name = clean) else it }
        _playlists.value = updated
        secureStorage.savePlaylists(updated)
    }

    suspend fun setPreferredPlaylist(playlistId: String) = withContext(Dispatchers.IO) {
        val updated = _playlists.value.map { it.copy(isPreferred = it.id == playlistId) }
        _playlists.value = updated
        secureStorage.savePlaylists(updated)
        _playlistVersion.value++
    }

    suspend fun togglePlaylistEnabled(playlistId: String) = withContext(Dispatchers.IO) {
        val updated = _playlists.value.map {
            if (it.id == playlistId) it.copy(isEnabled = !it.isEnabled) else it
        }
        _playlists.value = updated
        secureStorage.savePlaylists(updated)
        rebuildMergedFlows()
    }

    suspend fun movePlaylist(playlistId: String, direction: Int) = withContext(Dispatchers.IO) {
        val current = _playlists.value.toMutableList()
        val idx = current.indexOfFirst { it.id == playlistId }
        val target = idx + direction
        if (idx < 0 || target !in current.indices) return@withContext
        val item = current.removeAt(idx)
        current.add(target, item)
        val renumbered = current.mapIndexed { i, p -> p.copy(sourceNumber = i + 1) }
        _playlists.value = renumbered
        secureStorage.savePlaylists(renumbered)
        rebuildMergedFlows()
    }

    suspend fun removePlaylist(playlistId: String) = withContext(Dispatchers.IO) {
        val updated = _playlists.value.filterNot { it.id == playlistId }
        _playlists.value = updated
        secureStorage.savePlaylists(updated)
        database.deletePlaylistData(playlistId)
        rebuildMergedFlows()
    }

    suspend fun applyPreferredStreamFormatToCurrentChannels(format: StreamFormat) =
        withContext(Dispatchers.IO) {
            if (format == StreamFormat.AUTO) return@withContext
            val primary = format.extension
            val fallback = format.opposite().extension
            for (profile in _playlists.value.filter { it.sourceType == IptvSourceType.XTREAM }) {
                val list = database.getChannelsForPlaylists(listOf(profile.id)).map { ch ->
                    if (!ch.streamUrl.contains("/live/")) ch
                    else {
                        val base = ch.streamUrl.substringBeforeLast('.')
                        ch.copy(streamUrl = "$base.$primary", fallbackStreamUrl = "$base.$fallback")
                    }
                }
                database.replacePlaylistChannels(profile.id, list)
            }
            rebuildMergedFlows()
        }

    fun getMaxActiveConnectionsAllowed(): Int? {
        val enabled = _playlists.value.filter { it.isEnabled }
        val nums = enabled.mapNotNull { it.maxConnections?.toIntOrNull() }
        return nums.minOrNull()
    }

    /**
     * Quick pre-game health probe for a channel stream URL (HEAD/Range with 4s timeout).
     * Returns true if server responds 2xx/3xx, false if dead/unreachable.
     */
    suspend fun probeChannelHealth(channel: IptvChannel): Boolean = withContext(Dispatchers.IO) {
        val client = NetworkModule.okHttpClient.newBuilder()
            .connectTimeout(4, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(4, java.util.concurrent.TimeUnit.SECONDS)
            .build()
        runCatching {
            val req = Request.Builder()
                .url(channel.streamUrl)
                .header("Range", "bytes=0-1024")
                .build()
            client.newCall(req).execute().use { resp ->
                resp.isSuccessful || resp.code == 206 || resp.code == 302
            }
        }.getOrDefault(false)
    }

    fun findChannelById(channelId: String): IptvChannel? =
        _channels.value.firstOrNull { it.id == channelId }

    fun getEnabledPlaylistIds(): List<String> =
        _playlists.value.filter { it.isEnabled }.map { it.id }

    fun buildCatchupUrl(channel: IptvChannel, startEpochMillis: Long, durationMinutes: Int = 150): String {
        val startSeconds = startEpochMillis / 1_000L
        val utc = Instant.ofEpochMilli(startEpochMillis).atZone(ZoneId.of("UTC"))
        val xtreamStart = DateTimeFormatter.ofPattern("yyyy-MM-dd:HH-mm").format(utc)

        val customSource = channel.catchupSource
        if (!customSource.isNullOrBlank()) {
            return customSource
                .replace("{start}", startSeconds.toString())
                .replace("{duration}", (durationMinutes * 60).toString())
                .replace("{lutc}", (System.currentTimeMillis() / 1_000L).toString())
        }

        // Xtream Codes timeshift pattern: /timeshift/{user}/{pass}/{duration}/{YYYY-MM-DD:HH-mm}/{stream_id}.ts
        if (channel.streamUrl.contains("/live/")) {
            val prefix = channel.streamUrl.substringBefore("/live/")
            val rest = channel.streamUrl.substringAfter("/live/").split("/")
            if (rest.size >= 3) {
                val user = rest[0]
                val pass = rest[1]
                val streamIdFile = rest[2]
                return "$prefix/timeshift/$user/$pass/$durationMinutes/$xtreamStart/$streamIdFile"
            }
        }

        return when (channel.catchupType?.lowercase()) {
            "shift", "flussonic" -> "${channel.streamUrl}?utc=$startSeconds&lutc=${System.currentTimeMillis() / 1_000L}"
            "append" -> "${channel.streamUrl}?timeshift=$durationMinutes&start=$startSeconds"
            else -> channel.streamUrl
        }
    }

    suspend fun mergeRestoredPlaylists(restored: List<PlaylistProfile>, preferredFormat: StreamFormat): Int {
        var added = 0
        for (p in restored) {
            val exists = _playlists.value.any {
                it.serverUrl.equals(p.serverUrl, true) && p.serverUrl.isNotBlank() && it.username == p.username ||
                    it.m3uUrl.equals(p.m3uUrl, true) && p.m3uUrl.isNotBlank()
            }
            if (!exists) {
                saveProfile(p.copy(id = UUID.randomUUID().toString().take(8), sourceNumber = _playlists.value.size + 1))
                added++
            }
        }
        rebuildMergedFlows()
        // Refresh newly imported enabled playlists
        syncAllEnabledPlaylists(preferredFormat)
        return added
    }

    private fun saveProfile(profile: PlaylistProfile) {
        val current = _playlists.value.toMutableList()
        val idx = current.indexOfFirst { it.id == profile.id }
        if (idx >= 0) current[idx] = profile else current.add(profile)
        _playlists.value = current
        secureStorage.savePlaylists(current)
    }

    private fun rebuildMergedFlows() {
        val enabledIds = getEnabledPlaylistIds()
        _channels.value = database.getChannelsForPlaylists(enabledIds)
        _categories.value = database.getCategoriesForPlaylists(enabledIds)
        _playlistVersion.value++
    }

    private fun formatUnixExpiry(raw: String?): String? {
        val seconds = raw?.toLongOrNull() ?: return null
        if (seconds <= 0L) return "Unlimited"
        return runCatching {
            Instant.ofEpochSecond(seconds)
                .atZone(ZoneId.systemDefault())
                .format(DATE_FORMATTER)
        }.getOrNull()
    }

    private fun encodeSegment(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

    private fun readJsonTokenAsString(reader: android.util.JsonReader): String? =
        when (reader.peek()) {
            android.util.JsonToken.NULL -> {
                reader.nextNull()
                null
            }
            android.util.JsonToken.BOOLEAN -> reader.nextBoolean().toString()
            android.util.JsonToken.NUMBER,
            android.util.JsonToken.STRING -> reader.nextString()
            else -> {
                reader.skipValue()
                null
            }
        }

    companion object {
        private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy")
    }
}

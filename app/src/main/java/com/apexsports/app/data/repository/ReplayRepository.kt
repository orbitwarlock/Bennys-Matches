package com.apexsports.app.data.repository

import com.apexsports.app.core.NetworkModule
import com.apexsports.app.data.local.MatchdayDatabase
import com.apexsports.app.domain.model.EpgProgram
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.League
import com.apexsports.app.domain.model.PlaylistProfile
import com.apexsports.app.domain.model.ReplayCandidate
import com.apexsports.app.domain.model.ReplayEventGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.io.File
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/**
 * High-speed replay discovery engine.
 *
 * Uses inverted token indexes over catch-up IPTV channels and filtered historical XMLTV
 * listings so scanning 40+ games against 10,000+ catch-up channels takes milliseconds instead
 * of scanning O(games × channels × programs).
 *
 * Results are cached on disk and auto-refresh every 6 hours (or immediately on manual rescan).
 */
class ReplayRepository(
    private val espnRepository: EspnRepository,
    private val iptvRepository: IptvRepository,
    private val database: MatchdayDatabase,
    private val cacheFile: File? = null
) {
    @Serializable
    private data class DiskCachePayload(
        val cacheKey: String,
        val savedAtMillis: Long,
        val groups: List<ReplayEventGroup>
    )

    private val scanMutex = Mutex()
    @Volatile private var cachedGroups: List<ReplayEventGroup> = emptyList()
    @Volatile private var cachedAtMillis: Long = 0L
    @Volatile private var cachedKey: String = ""
    @Volatile private var hasScanned: Boolean = false
    @Volatile private var diskLoaded: Boolean = false
    @Volatile private var cachedIndex: ReplayIndex? = null

    private class ReplayIndex(
        val playlistFingerprint: String,
        val builtAtMillis: Long,
        val windowStartMillis: Long,
        val windowEndMillis: Long,
        val channelsByTvg: Map<String, List<IndexedChannel>>,
        val channelsByToken: Map<String, List<IndexedChannel>>,
        val programsByToken: Map<String, List<IndexedProgram>>
    )

    private fun ensureDiskLoaded() {
        if (diskLoaded) return
        synchronized(this) {
            if (diskLoaded) return
            diskLoaded = true
            val file = cacheFile ?: return
            if (!file.exists()) return
            runCatching {
                val raw = file.readText(Charsets.UTF_8)
                val payload = NetworkModule.json.decodeFromString<DiskCachePayload>(raw)
                cachedGroups = payload.groups
                cachedAtMillis = payload.savedAtMillis
                cachedKey = payload.cacheKey
                hasScanned = true
            }
        }
    }

    private fun persistToDisk(key: String, savedAt: Long, groups: List<ReplayEventGroup>) {
        val file = cacheFile ?: return
        runCatching {
            val payload = DiskCachePayload(cacheKey = key, savedAtMillis = savedAt, groups = groups)
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(NetworkModule.json.encodeToString(payload), Charsets.UTF_8)
            if (file.exists()) file.delete()
            tmp.renameTo(file)
        }
    }

    private data class IndexedChannel(
        val channel: IptvChannel,
        val nameLower: String,
        val tvgLower: String
    )

    private data class IndexedProgram(
        val program: EpgProgram,
        val titleNormalized: String
    )

    private val excludedShowKeywords = listOf(
        "sportscenter", "highlights", "documentary", "30 for 30", "pregame",
        "postgame", "first take", "undisputed", "countdown", "studio", "talk", "news",
        "preview", "review show"
    )

    private val stopTokens = setOf(
        "fc", "cf", "sc", "ac", "utd", "united", "city", "town", "club", "team", "the", "and",
        "vs", "at", "hd", "fhd", "uhd", "4k", "us", "uk", "ca", "en", "es", "tv", "live"
    )

    /** Instantly returns previously cached replay groups (persisted across app restarts). */
    fun getCachedReplays(): List<ReplayEventGroup> {
        ensureDiskLoaded()
        return cachedGroups
    }

    /** Off-main-thread async variant so TV UI never blocks on disk I/O or JSON decoding. */
    suspend fun getCachedReplaysAsync(): List<ReplayEventGroup> = withContext(Dispatchers.IO) {
        ensureDiskLoaded()
        cachedGroups
    }

    private fun buildCacheKey(visibleLeagues: List<League>): String {
        val fingerprint = buildPlaylistFingerprint(iptvRepository.playlists.value)
        val leagueSig = visibleLeagues.joinToString(",") { it.id }
        return "fp_${fingerprint}_$leagueSig"
    }

    private fun isCacheKeyMatch(key: String, visibleLeagues: List<League>): Boolean {
        if (cachedKey == key) return true
        val leagueSig = visibleLeagues.joinToString(",") { it.id }
        // Before loadCachedPlaylists() completes at cold start, keep persisted results intact
        val playlistsNotLoadedYet = iptvRepository.playlists.value.isEmpty() && iptvRepository.playlistVersion.value == 0L
        return playlistsNotLoadedYet && cachedGroups.isNotEmpty() && cachedKey.endsWith("_$leagueSig")
    }

    /** True once a scan has already completed within the last 6 hours for the current playlists & visible leagues. */
    fun hasValidCache(visibleLeagues: List<League>): Boolean {
        ensureDiskLoaded()
        val key = buildCacheKey(visibleLeagues)
        val isFresh = (System.currentTimeMillis() - cachedAtMillis) < CACHE_TTL_MILLIS
        return hasScanned && isFresh && isCacheKeyMatch(key, visibleLeagues)
    }

    suspend fun hasValidCacheAsync(visibleLeagues: List<League>): Boolean = withContext(Dispatchers.IO) {
        hasValidCache(visibleLeagues)
    }

    /** Timestamp of the last completed replay scan (0 if never scanned). */
    fun getLastScannedMillis(): Long {
        ensureDiskLoaded()
        return cachedAtMillis
    }

    suspend fun getReplays(
        visibleLeagues: List<League>,
        forceRefresh: Boolean = false
    ): List<ReplayEventGroup> = scanMutex.withLock {
        withContext(Dispatchers.IO) {
            ensureDiskLoaded()
            val key = buildCacheKey(visibleLeagues)
            val now = System.currentTimeMillis()
            val isFresh = (now - cachedAtMillis) < CACHE_TTL_MILLIS
            // Keep cached results across tab visits & app restarts for 6 hours (auto-refreshes after 6h or on manual rescan)
            if (!forceRefresh && hasScanned && isFresh && isCacheKeyMatch(key, visibleLeagues)) {
                return@withContext cachedGroups
            }

            val completedGames = espnRepository.fetchCompletedForReplays(visibleLeagues)
            if (completedGames.isEmpty()) {
                cachedGroups = emptyList()
                cachedAtMillis = now
                cachedKey = key
                hasScanned = true
                persistToDisk(key, now, emptyList())
                return@withContext emptyList()
            }

            val fingerprint = buildPlaylistFingerprint(iptvRepository.playlists.value)
            val windowStart = now - REPLAY_WINDOW_MILLIS
            val index = if (!forceRefresh) {
                cachedIndex?.takeIf {
                    it.playlistFingerprint == fingerprint &&
                        (now - it.builtAtMillis) < INDEX_TTL_MILLIS
                }
            } else {
                null
            } ?: buildIndex(fingerprint, windowStart, now).also { cachedIndex = it }

            val today = LocalDate.now()
            val zone = ZoneId.systemDefault()

            // Match every completed game in near-O(1) via inverted token lookups
            val groups = completedGames.map { game ->
                val candidates = findCandidatesIndexed(
                    game = game,
                    channelsByTvg = index.channelsByTvg,
                    channelsByToken = index.channelsByToken,
                    programsByToken = index.programsByToken
                )
                val airedLocal = game.startEpochMillis?.let {
                    Instant.ofEpochMilli(it).atZone(zone).toLocalDate()
                }
                val airedLabel = if (airedLocal == today) "Aired today" else "Aired yesterday"
                ReplayEventGroup(game = game, airedLabel = airedLabel, candidates = candidates)
            }.sortedWith(
                // Games with available archives first, then newest first within each group
                compareByDescending<ReplayEventGroup> { it.candidates.isNotEmpty() }
                    .thenByDescending { it.game.startEpochMillis ?: 0L }
            )

            cachedGroups = groups
            cachedAtMillis = now
            cachedKey = key
            hasScanned = true
            persistToDisk(key, now, groups)
            groups
        }
    }

    private fun buildIndex(
        fingerprint: String,
        windowStart: Long,
        windowEnd: Long
    ): ReplayIndex {
        val enabledIds = iptvRepository.getEnabledPlaylistIds()
        val catchupChannels = database.getCatchupChannels(enabledIds)

        // 1. Pre-index catch-up channels ONCE (O(C))
        val channelsByTvg = HashMap<String, MutableList<IndexedChannel>>(catchupChannels.size)
        val channelsByToken = HashMap<String, MutableList<IndexedChannel>>()
        val catchupTvgSet = HashSet<String>(catchupChannels.size)

        for (ch in catchupChannels) {
            val tvgLower = ch.tvgId?.lowercase().orEmpty()
            val nameNorm = normalizeText(ch.name)
            val indexed = IndexedChannel(ch, nameNorm, tvgLower)
            if (tvgLower.isNotEmpty()) {
                catchupTvgSet.add(tvgLower)
                channelsByTvg.getOrPut(tvgLower) { ArrayList(2) }.add(indexed)
            }
            forEachToken(nameNorm) { tok ->
                if (tok.length >= 2) {
                    channelsByToken.getOrPut(tok) { ArrayList() }.add(indexed)
                }
            }
        }

        // 2. Load & index historical EPG strictly for catch-up channels via indexed SQL query
        val epgHistory = database.getProgramsForTvgIds(catchupTvgSet, windowStart, windowEnd)
        val programsByToken = HashMap<String, MutableList<IndexedProgram>>()

        for (prog in epgHistory) {
            val titleNorm = normalizeText(prog.title)
            if (isExcludedShow(titleNorm)) continue
            val indexedProg = IndexedProgram(prog, titleNorm)
            forEachToken(titleNorm) { tok ->
                if (tok.length >= 3 && tok !in stopTokens) {
                    programsByToken.getOrPut(tok) { ArrayList() }.add(indexedProg)
                }
            }
        }

        return ReplayIndex(
            playlistFingerprint = fingerprint,
            builtAtMillis = windowEnd,
            windowStartMillis = windowStart,
            windowEndMillis = windowEnd,
            channelsByTvg = channelsByTvg,
            channelsByToken = channelsByToken,
            programsByToken = programsByToken
        )
    }

    /**
     * Builds the catch-up stream URL for either "From kickoff" (scheduled start time)
     * or "Whole broadcast" (beginning of the matched EPG program window).
     */
    fun buildCatchupUrlForMode(
        candidate: ReplayCandidate,
        fromKickoff: Boolean,
        gameStartEpochMillis: Long?
    ): String {
        val useKickoff = fromKickoff &&
            gameStartEpochMillis != null &&
            gameStartEpochMillis in (candidate.startEpochMillis - 15 * 60_000L)..candidate.endEpochMillis
        val startMillis = if (useKickoff) gameStartEpochMillis!! else candidate.startEpochMillis
        val endMillis = candidate.endEpochMillis.coerceAtLeast(startMillis + 60 * 60_000L)
        val durationMin = ((endMillis - startMillis) / 60_000L).toInt().coerceIn(60, 240)
        return iptvRepository.buildCatchupUrl(candidate.channel, startMillis, durationMin)
    }

    /**
     * Fast single-game replay lookup used by MatchupBottomSheet when a user opens a finished game.
     * Reuses cached replay candidates immediately when fresh; otherwise indexes catch-up channels
     * and historical EPG strictly for that single event.
     */
    suspend fun findReplaysForGame(game: Game): List<ReplayCandidate> = withContext(Dispatchers.IO) {
        ensureDiskLoaded()
        val now = System.currentTimeMillis()
        val cachedMatch = cachedGroups.firstOrNull { it.game.compositeKey == game.compositeKey }
        if (cachedMatch != null && (now - cachedAtMillis) < CACHE_TTL_MILLIS && cachedMatch.candidates.isNotEmpty()) {
            return@withContext cachedMatch.candidates
        }
        val gameStart = game.startEpochMillis ?: return@withContext emptyList()
        val fingerprint = buildPlaylistFingerprint(iptvRepository.playlists.value)

        // Reuse warm in-memory index whenever the event falls inside the indexed 54-hour window
        val warmIndex = cachedIndex?.takeIf {
            it.playlistFingerprint == fingerprint &&
                (now - it.builtAtMillis) < INDEX_TTL_MILLIS &&
                gameStart >= it.windowStartMillis &&
                gameStart <= it.windowEndMillis
        }
        if (warmIndex != null) {
            return@withContext findCandidatesIndexed(
                game = game,
                channelsByTvg = warmIndex.channelsByTvg,
                channelsByToken = warmIndex.channelsByToken,
                programsByToken = warmIndex.programsByToken
            )
        }

        // If the game is within the 54h replay window, build & cache the full reusable index once
        val windowStart = (now - REPLAY_WINDOW_MILLIS)
        val index = if (gameStart in windowStart..now) {
            buildIndex(fingerprint, windowStart, now).also { cachedIndex = it }
        } else {
            val narrowStart = gameStart - 6 * 3600_000L
            val narrowEnd = (gameStart + 8 * 3600_000L).coerceAtMost(now)
            buildIndex(fingerprint, narrowStart, narrowEnd)
        }
        if (index.channelsByTvg.isEmpty() && index.channelsByToken.isEmpty()) return@withContext emptyList()

        findCandidatesIndexed(
            game = game,
            channelsByTvg = index.channelsByTvg,
            channelsByToken = index.channelsByToken,
            programsByToken = index.programsByToken
        )
    }

    fun invalidate() {
        cachedAtMillis = 0L
        cachedKey = ""
        hasScanned = false
        cachedIndex = null
        runCatching { cacheFile?.delete() }
    }

    private fun findCandidatesIndexed(
        game: Game,
        channelsByTvg: Map<String, List<IndexedChannel>>,
        channelsByToken: Map<String, List<IndexedChannel>>,
        programsByToken: Map<String, List<IndexedProgram>>
    ): List<ReplayCandidate> {
        val gameStart = game.startEpochMillis ?: return emptyList()
        val awayFull = normalizeText(game.awayTeam.shortDisplayName.ifBlank { game.awayTeam.displayName })
        val homeFull = normalizeText(game.homeTeam.shortDisplayName.ifBlank { game.homeTeam.displayName })
        val awayTokens = teamMatchTokens(awayFull, game.awayTeam.displayName)
        val homeTokens = teamMatchTokens(homeFull, game.homeTeam.displayName)

        val matchedByChannelId = LinkedHashMap<String, ReplayCandidate>()

        // Pass A: Confirmed EPG archive matches via rarest team token intersection
        val candidatePrograms = pickSmallestPosting(awayTokens + homeTokens, programsByToken)
        if (candidatePrograms != null) {
            for (indexedProg in candidatePrograms) {
                val p = indexedProg.program
                if (abs(p.startEpochMillis - gameStart) > 4 * 3600_000L) continue
                val t = indexedProg.titleNormalized
                val hasAway = (awayFull.length >= 3 && t.contains(awayFull)) ||
                    (awayTokens.isNotEmpty() && awayTokens.any { t.contains(it) })
                val hasHome = (homeFull.length >= 3 && t.contains(homeFull)) ||
                    (homeTokens.isNotEmpty() && homeTokens.any { t.contains(it) })
                if (!hasAway || !hasHome) continue

                val tvg = p.channelTvgId.lowercase()
                val channels = channelsByTvg[tvg] ?: continue
                val dur = ((p.endEpochMillis - p.startEpochMillis) / 60_000L).toInt().coerceIn(60, 240)
                for (indexedCh in channels) {
                    if (indexedCh.channel.id in matchedByChannelId) continue
                    matchedByChannelId[indexedCh.channel.id] = ReplayCandidate(
                        channel = indexedCh.channel,
                        programTitle = p.title,
                        replayUrl = iptvRepository.buildCatchupUrl(indexedCh.channel, p.startEpochMillis, dur),
                        startEpochMillis = p.startEpochMillis,
                        endEpochMillis = p.endEpochMillis,
                        isConfirmed = true,
                        reason = "Confirmed Archive (EPG)"
                    )
                }
            }
        }

        // Pass B: Possible time-based broadcast matches via inverted channel token index
        val broadcastsNorm = game.broadcasts.map { normalizeText(it) }.filter { it.length >= 3 }
        for (bcast in broadcastsNorm) {
            val bTokens = tokenize(bcast).filter { it.length >= 2 }
            if (bTokens.isEmpty()) continue
            val posting = pickSmallestPostingChannels(bTokens, channelsByToken) ?: continue
            for (indexedCh in posting) {
                if (indexedCh.channel.id in matchedByChannelId) continue
                if (!indexedCh.nameLower.contains(bcast)) continue
                matchedByChannelId[indexedCh.channel.id] = ReplayCandidate(
                    channel = indexedCh.channel,
                    programTitle = "${game.displayMatchup} (${indexedCh.channel.name})",
                    replayUrl = iptvRepository.buildCatchupUrl(indexedCh.channel, gameStart, 150),
                    startEpochMillis = gameStart,
                    endEpochMillis = gameStart + 150 * 60_000L,
                    isConfirmed = false,
                    reason = "Time-Based Catch-up"
                )
            }
        }

        return matchedByChannelId.values
            .sortedWith(
                compareByDescending<ReplayCandidate> { it.isConfirmed }
                    .thenBy { if (it.channel.language == "en") 0 else if (it.channel.language == "es") 1 else 2 }
                    .thenBy { it.channel.name.lowercase() }
            )
            .take(MAX_CANDIDATES_PER_GAME)
    }

    private fun teamMatchTokens(shortNorm: String, displayRaw: String): List<String> {
        val displayNorm = normalizeText(displayRaw)
        return (tokenize(shortNorm) + tokenize(displayNorm))
            .filter { it.length >= 4 && it !in stopTokens }
            .distinct()
    }

    private fun pickSmallestPosting(
        tokens: List<String>,
        index: Map<String, List<IndexedProgram>>
    ): List<IndexedProgram>? {
        var best: List<IndexedProgram>? = null
        for (tok in tokens) {
            val list = index[tok] ?: continue
            if (best == null || list.size < best.size) best = list
        }
        return best
    }

    private fun pickSmallestPostingChannels(
        tokens: List<String>,
        index: Map<String, List<IndexedChannel>>
    ): List<IndexedChannel>? {
        var best: List<IndexedChannel>? = null
        for (tok in tokens) {
            val list = index[tok] ?: return null
            if (best == null || list.size < best.size) best = list
        }
        return best
    }

    private fun isExcludedShow(titleNorm: String): Boolean {
        for (kw in excludedShowKeywords) {
            if (titleNorm.contains(kw)) return true
        }
        return false
    }

    private inline fun forEachToken(normalized: String, action: (String) -> Unit) {
        val len = normalized.length
        var start = 0
        while (start < len) {
            while (start < len && normalized[start] == ' ') start++
            if (start >= len) break
            var end = start
            while (end < len && normalized[end] != ' ') end++
            action(normalized.substring(start, end))
            start = end + 1
        }
    }

    private fun tokenize(normalized: String): List<String> {
        if (normalized.isEmpty()) return emptyList()
        val tokens = ArrayList<String>(4)
        forEachToken(normalized) { tokens.add(it) }
        return tokens
    }

    companion object {
        const val CACHE_TTL_MILLIS = 6 * 3600_000L // Auto-refresh every 6 hours
        private const val INDEX_TTL_MILLIS = 5 * 60_000L // Reuse in-memory replay index for 5 minutes
        private const val REPLAY_WINDOW_MILLIS = 54 * 3600_000L
        private const val MAX_CANDIDATES_PER_GAME = 30

        /**
         * Stable fingerprint derived from persisted playlist metadata so the 6-hour replay
         * disk cache survives app restarts and only invalidates when playlists/EPGs actually change.
         */
        internal fun buildPlaylistFingerprint(playlists: List<PlaylistProfile>): String {
            val enabled = playlists.filter { it.isEnabled }.sortedBy { it.id }
            if (enabled.isEmpty()) return "none"
            val raw = enabled.joinToString(";") { p ->
                "${p.id}:${p.lastSyncedEpochMillis ?: 0L}:${p.lastEpgSyncedEpochMillis ?: 0L}:${p.channelCount}"
            }
            return Integer.toHexString(raw.hashCode())
        }

        /**
         * Fast text normalizer: avoids Normalizer.normalize(NFD) and Regex allocation on plain
         * ASCII titles (the vast majority of EPG/channel names), collapsing whitespace inline.
         */
        internal fun normalizeText(input: String): String {
            if (input.isBlank()) return ""
            var hasNonAscii = false
            for (i in 0 until input.length) {
                if (input[i].code >= 128) {
                    hasNonAscii = true
                    break
                }
            }
            val source = if (hasNonAscii) Normalizer.normalize(input, Normalizer.Form.NFD) else input
            val sb = StringBuilder(source.length)
            var lastWasSpace = true
            for (i in 0 until source.length) {
                val ch = source[i]
                if (hasNonAscii && Character.getType(ch) == Character.NON_SPACING_MARK.toInt()) continue
                val isAsciiAlnum = (ch in 'a'..'z') || (ch in '0'..'9')
                val isAsciiUpper = ch in 'A'..'Z'
                when {
                    isAsciiAlnum -> {
                        sb.append(ch)
                        lastWasSpace = false
                    }
                    isAsciiUpper -> {
                        sb.append((ch.code + 32).toChar())
                        lastWasSpace = false
                    }
                    ch == '+' -> {
                        if (!lastWasSpace) sb.append(' ')
                        sb.append("plus ")
                        lastWasSpace = true
                    }
                    hasNonAscii && ch.isLetterOrDigit() -> {
                        sb.append(ch.lowercaseChar())
                        lastWasSpace = false
                    }
                    else -> {
                        if (!lastWasSpace) {
                            sb.append(' ')
                            lastWasSpace = true
                        }
                    }
                }
            }
            if (sb.isNotEmpty() && sb[sb.length - 1] == ' ') {
                sb.setLength(sb.length - 1)
            }
            return sb.toString()
        }
    }
}

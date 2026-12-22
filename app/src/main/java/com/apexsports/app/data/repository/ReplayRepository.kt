package com.apexsports.app.data.repository

import com.apexsports.app.core.NetworkModule
import com.apexsports.app.data.local.MatchdayDatabase
import com.apexsports.app.domain.model.EpgProgram
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.League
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

    /** True once a scan has already completed within the last 6 hours for the current playlists & visible leagues. */
    fun hasValidCache(visibleLeagues: List<League>): Boolean {
        ensureDiskLoaded()
        val key = "${iptvRepository.playlistVersion.value}_${visibleLeagues.joinToString(",") { it.id }}"
        val isFresh = (System.currentTimeMillis() - cachedAtMillis) < CACHE_TTL_MILLIS
        return hasScanned && isFresh && (
            cachedKey == key ||
                (iptvRepository.playlistVersion.value == 0L && cachedGroups.isNotEmpty() && cachedKey.endsWith("_${visibleLeagues.joinToString(",") { it.id }}"))
            )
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
            val key = "${iptvRepository.playlistVersion.value}_${visibleLeagues.joinToString(",") { it.id }}"
            val now = System.currentTimeMillis()
            val isFresh = (now - cachedAtMillis) < CACHE_TTL_MILLIS
            // Keep cached results across tab visits & app restarts for 6 hours (auto-refreshes after 6h or on manual rescan)
            val matchesDiskSession = iptvRepository.playlistVersion.value == 0L &&
                cachedGroups.isNotEmpty() &&
                cachedKey.endsWith("_${visibleLeagues.joinToString(",") { it.id }}")
            if (!forceRefresh && hasScanned && isFresh && (cachedKey == key || matchesDiskSession)) {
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

            val enabledIds = iptvRepository.getEnabledPlaylistIds()
            val catchupChannels = database.getCatchupChannels(enabledIds)

            // 1. Pre-index catch-up channels ONCE (O(C))
            val channelsByTvg = HashMap<String, MutableList<IndexedChannel>>()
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
                val tokens = tokenize(nameNorm)
                for (tok in tokens) {
                    if (tok.length >= 2) {
                        channelsByToken.getOrPut(tok) { ArrayList() }.add(indexed)
                    }
                }
            }

            // 2. Load & index historical EPG ONLY for catch-up channels ONCE (O(P))
            val windowStart = now - 54 * 3600_000L
            val epgHistory = database.getProgramsForTvgIds(catchupTvgSet, windowStart, now)
            val programsByToken = HashMap<String, MutableList<IndexedProgram>>()

            for (prog in epgHistory) {
                val titleNorm = normalizeText(prog.title)
                if (excludedShowKeywords.any { titleNorm.contains(it) }) continue
                val indexedProg = IndexedProgram(prog, titleNorm)
                val tokens = tokenize(titleNorm)
                for (tok in tokens) {
                    if (tok.length >= 3 && tok !in stopTokens) {
                        programsByToken.getOrPut(tok) { ArrayList() }.add(indexedProg)
                    }
                }
            }

            val today = LocalDate.now()
            val zone = ZoneId.systemDefault()

            // 3. Match every completed game in near-O(1) via inverted token lookups
            val groups = completedGames.map { game ->
                val candidates = findCandidatesIndexed(
                    game = game,
                    channelsByTvg = channelsByTvg,
                    channelsByToken = channelsByToken,
                    programsByToken = programsByToken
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
        val cachedMatch = cachedGroups.firstOrNull { it.game.compositeKey == game.compositeKey }
        if (cachedMatch != null && (System.currentTimeMillis() - cachedAtMillis) < CACHE_TTL_MILLIS && cachedMatch.candidates.isNotEmpty()) {
            return@withContext cachedMatch.candidates
        }
        val gameStart = game.startEpochMillis ?: return@withContext emptyList()
        val enabledIds = iptvRepository.getEnabledPlaylistIds()
        val catchupChannels = database.getCatchupChannels(enabledIds)
        if (catchupChannels.isEmpty()) return@withContext emptyList()

        val channelsByTvg = HashMap<String, MutableList<IndexedChannel>>()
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
            for (tok in tokenize(nameNorm)) {
                if (tok.length >= 2) {
                    channelsByToken.getOrPut(tok) { ArrayList() }.add(indexed)
                }
            }
        }

        val windowStart = gameStart - 6 * 3600_000L
        val windowEnd = (gameStart + 8 * 3600_000L).coerceAtMost(System.currentTimeMillis())
        val epgHistory = database.getProgramsForTvgIds(catchupTvgSet, windowStart, windowEnd)
        val programsByToken = HashMap<String, MutableList<IndexedProgram>>()
        for (prog in epgHistory) {
            val titleNorm = normalizeText(prog.title)
            if (excludedShowKeywords.any { titleNorm.contains(it) }) continue
            val indexedProg = IndexedProgram(prog, titleNorm)
            for (tok in tokenize(titleNorm)) {
                if (tok.length >= 3 && tok !in stopTokens) {
                    programsByToken.getOrPut(tok) { ArrayList() }.add(indexedProg)
                }
            }
        }

        findCandidatesIndexed(
            game = game,
            channelsByTvg = channelsByTvg,
            channelsByToken = channelsByToken,
            programsByToken = programsByToken
        )
    }

    fun invalidate() {
        cachedAtMillis = 0L
        cachedKey = ""
        hasScanned = false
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

    private fun normalizeText(input: String): String {
        if (input.isBlank()) return ""
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        val sb = StringBuilder(decomposed.length)
        for (ch in decomposed) {
            val type = Character.getType(ch)
            if (type == Character.NON_SPACING_MARK.toInt()) continue
            val lower = ch.lowercaseChar()
            if (lower.isLetterOrDigit() || lower == ' ') {
                sb.append(lower)
            } else if (lower == '+') {
                sb.append(" plus ")
            } else {
                sb.append(' ')
            }
        }
        return sb.toString().replace(MULTI_SPACE_REGEX, " ").trim()
    }

    private fun tokenize(normalized: String): List<String> =
        if (normalized.isEmpty()) emptyList() else normalized.split(' ').filter { it.isNotEmpty() }

    companion object {
        const val CACHE_TTL_MILLIS = 6 * 3600_000L // Auto-refresh every 6 hours
        private const val MAX_CANDIDATES_PER_GAME = 30
        private val MULTI_SPACE_REGEX = Regex("\\s+")
    }
}

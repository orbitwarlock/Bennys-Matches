package com.apexsports.app.data.repository

import com.apexsports.app.data.local.MatchdayDatabase
import com.apexsports.app.data.remote.EspnApiService
import com.apexsports.app.data.remote.EspnCompetitorDto
import com.apexsports.app.data.remote.EspnEventDto
import com.apexsports.app.data.remote.SupplementarySportsClient
import com.apexsports.app.data.remote.asNumberStringOrNull
import com.apexsports.app.data.remote.asScoreString
import com.apexsports.app.domain.model.BoutInfo
import com.apexsports.app.domain.model.CustomLeagueDefinition
import com.apexsports.app.domain.model.EventDetail
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.GameState
import com.apexsports.app.domain.model.League
import com.apexsports.app.domain.model.PeriodScore
import com.apexsports.app.domain.model.PlayByPlayItem
import com.apexsports.app.domain.model.PlayerInjury
import com.apexsports.app.domain.model.PlayerLeaderComparison
import com.apexsports.app.domain.model.PlayerLeaderEntry
import com.apexsports.app.domain.model.RecentFormGame
import com.apexsports.app.domain.model.SportGroup
import com.apexsports.app.domain.model.StandingRow
import com.apexsports.app.domain.model.TeamInfo
import com.apexsports.app.domain.model.TeamStatComparison
import com.apexsports.app.domain.model.WinProbability
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap

data class ScoreboardResult(
    val games: List<Game>,
    val updatedAtEpochMillis: Long,
    val errorMessage: String? = null,
    val fromCache: Boolean = false
)

data class TeamScheduleResult(
    val pastResults: List<Game> = emptyList(),
    val upcomingGames: List<Game> = emptyList(),
    val recordSummary: String? = null,
    val standingSummary: String? = null,
    val fromCache: Boolean = false
)

class EspnRepository(
    private val apiService: EspnApiService,
    private val database: MatchdayDatabase,
    private val supplementary: SupplementarySportsClient
) {
    private data class CacheEntry(
        val games: List<Game>,
        val timestampMillis: Long
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()
    private val standingsCache = ConcurrentHashMap<String, Pair<Long, List<StandingRow>>>()
    private val teamScheduleCache = ConcurrentHashMap<String, Pair<Long, TeamScheduleResult>>()
    private val detailCache = ConcurrentHashMap<String, Pair<Long, EventDetail>>()
    private val teamsCache = ConcurrentHashMap<String, List<TeamInfo>>()
    private val inFlightRequests = ConcurrentHashMap<String, Deferred<ScoreboardResult>>()
    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun loadInstantCachedGames(): List<Game> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = database.searchCachedGames("", limit = 200).filterNot { g ->
                g.league == League.BOXING &&
                    g.awayTeam.displayName.equals("TBD", ignoreCase = true) &&
                    g.homeTeam.displayName.equals("TBD", ignoreCase = true)
            }
            val espnNonCombatKeys = raw
                .filter { it.sourceProvider == "ESPN" && !it.league.isCombat }
                .map { it.league }
                .toSet()
            raw.filterNot { g ->
                g.sourceProvider == "ICKX" &&
                    !g.league.isCombat &&
                    g.league in espnNonCombatKeys
            }
        }.getOrDefault(emptyList())
    }

    suspend fun fetchScoreboard(
        league: League,
        dateParam: String?,
        visibleLeagues: List<League> = League.concreteLeagues.filter { it.defaultEnabled },
        forceRefresh: Boolean = false,
        skipBroadcastEnrichment: Boolean = false
    ): ScoreboardResult {
        val enrichTag = if (skipBroadcastEnrichment) "fast" else "full"
        val coalescingKey = "${league.id}_${dateParam ?: "default"}_${visibleLeagues.joinToString(",") { it.id }}_${forceRefresh}_$enrichTag"
        val deferred = inFlightRequests.compute(coalescingKey) { _, existing ->
            if (existing != null && existing.isActive) {
                existing
            } else {
                repoScope.async {
                    try {
                        executeFetchScoreboard(league, dateParam, visibleLeagues, forceRefresh, skipBroadcastEnrichment)
                    } finally {
                        inFlightRequests.remove(coalescingKey)
                    }
                }
            }
        }!!
        return deferred.await()
    }

    private suspend fun executeFetchScoreboard(
        league: League,
        dateParam: String?,
        visibleLeagues: List<League>,
        forceRefresh: Boolean,
        skipBroadcastEnrichment: Boolean = false
    ): ScoreboardResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val leaguesToFetch = if (league == League.ALL) {
            visibleLeagues.filter { it != League.ALL && it != League.BOXING }.ifEmpty {
                League.concreteLeagues.filter { it.defaultEnabled }
            }
        } else if (league == League.BOXING) {
            emptyList()
        } else {
            listOf(league)
        }

        val includeIckx = supplementary.hasIckxToken()
        val includeBoxerbook = league == League.BOXING ||
            (league == League.ALL && leaguesToFetch.any { it.isCombat } || (league == League.ALL && visibleLeagues.contains(League.BOXING)))
        val ickxDateIso = dateParam?.let {
            runCatching { LocalDate.parse(it, DateTimeFormatter.BASIC_ISO_DATE).toString() }.getOrNull()
        } ?: LocalDate.now().toString()

        val todayStr = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
        val isTodayOrDefault = dateParam == null || dateParam == todayStr
        val ttlMillis = if (isTodayOrDefault) LIVE_CACHE_TTL_MILLIS else ARCHIVE_CACHE_TTL_MILLIS

        if (!forceRefresh && leaguesToFetch.isNotEmpty()) {
            val cachedGames = mutableListOf<Game>()
            var allFresh = true
            for (target in leaguesToFetch) {
                val entry = cache[cacheKey(target, dateParam)]
                if (entry == null || now - entry.timestampMillis > ttlMillis) {
                    allFresh = false
                    break
                }
                cachedGames.addAll(entry.games)
            }
            if (allFresh) {
                return@withContext ScoreboardResult(
                    games = sortGames(cachedGames),
                    updatedAtEpochMillis = now,
                    fromCache = true
                )
            }
        }

        val fetchResults = coroutineScope {
            val espnJobs = leaguesToFetch.map { target ->
                async {
                    target to runCatching {
                        val response = apiService.getScoreboard(
                            sportPath = target.espnPath,
                            dates = dateParam
                        )
                        val leagueSubtitle = target.label.takeIf { target.isSoccer }
                        response.events.filterNotNull().mapNotNull { it.toDomainGame(target, leagueSubtitle) }
                    }.onFailure { if (it is CancellationException) throw it }
                }
            }
            val ickxJob = if (includeIckx) async { supplementary.fetchIckxEvents(dateIso = ickxDateIso) } else null
            val boxerbookScheduleJob = if (includeBoxerbook && !skipBroadcastEnrichment) {
                async { supplementary.fetchBoxerbookSchedule(whenParam = "30d") }
            } else null
            val boxerbookResultsJob = if (includeBoxerbook) async { supplementary.fetchBoxerbookResults(days = 2) } else null

            val espnOut = espnJobs.awaitAll()
            val ickxOut = ickxJob?.await().orEmpty()
            val bbOut = boxerbookScheduleJob?.await().orEmpty() + boxerbookResultsJob?.await().orEmpty()
            Triple(espnOut, ickxOut, bbOut)
        }

        val collectedGames = mutableListOf<Game>()
        val errors = mutableListOf<String>()
        var usedCacheFallback = false

        val requestedLocalDate = dateParam?.let {
            runCatching { LocalDate.parse(it, DateTimeFormatter.BASIC_ISO_DATE) }.getOrNull()
        }
        val zone = ZoneId.systemDefault()

        // Enrich ESPN games with any extra broadcast networks found in ICKX using unordered normalized team matching
        val ickxByUnorderedPair = fetchResults.second.associateBy { unorderedPairKey(it) }
        val ickxBoxing = fetchResults.second.filter { it.league == League.BOXING && it.broadcasts.isNotEmpty() }
        val espnSucceededLeagues = mutableSetOf<League>()

        for ((target, result) in fetchResults.first) {
            val key = cacheKey(target, dateParam)
            result.onSuccess { games ->
                espnSucceededLeagues.add(target)
                val enriched = if (ickxByUnorderedPair.isNotEmpty()) {
                    games.map { g ->
                        val match = ickxByUnorderedPair[unorderedPairKey(g)]
                        if (match != null && match.broadcasts.isNotEmpty()) {
                            g.copy(broadcasts = (g.broadcasts + match.broadcasts).distinctBy { it.lowercase() })
                        } else g
                    }
                } else games
                cache[key] = CacheEntry(enriched, now)
                collectedGames.addAll(enriched)
            }.onFailure { throwable ->
                val stale = cache[key]
                if (stale != null) {
                    collectedGames.addAll(stale.games)
                    usedCacheFallback = true
                } else {
                    // Secondary fallback: exact league query from SQLite schedule_cache
                    val diskFallback = runCatching {
                        database.getCachedGamesForLeague(target.id, limit = 80).let { cached ->
                            if (requestedLocalDate != null) {
                                cached.filter { g ->
                                    g.startEpochMillis?.let {
                                        Instant.ofEpochMilli(it).atZone(zone).toLocalDate() == requestedLocalDate
                                    } ?: false
                                }
                            } else {
                                cached
                            }
                        }
                    }.getOrDefault(emptyList())
                    if (diskFallback.isNotEmpty()) {
                        collectedGames.addAll(diskFallback)
                        usedCacheFallback = true
                    } else {
                        errors.add("${target.label}: ${formatFriendlyError(throwable)}")
                    }
                    database.logDiagnostic("ESPN", "${target.label} error: ${throwable.localizedMessage}", isError = true)
                }
            }
        }

        // Merge supplementary ICKX & Boxerbook events without duplicating ESPN events.
        // Put Boxerbook results before schedule so completed cards win over scheduled copies.
        val existingSignatures = collectedGames.map { eventSignature(it) }.toMutableSet()
        val existingPairKeys = collectedGames.map { unorderedPairKey(it) }.toMutableSet()
        val existingIds = collectedGames.map { it.compositeKey }.toMutableSet()
        val boxerbookOrdered = fetchResults.third.sortedByDescending { it.isFinal }
        val supplementaryAll = boxerbookOrdered + fetchResults.second
        for (suppGame in supplementaryAll) {
            // Never let ICKX inject duplicate logo-less "NS" cards for leagues ESPN already returned cleanly!
            if (suppGame.sourceProvider == "ICKX" &&
                !suppGame.league.isCombat &&
                suppGame.league in espnSucceededLeagues
            ) {
                continue
            }
            if (suppGame.league == League.BOXING &&
                suppGame.awayTeam.displayName.equals("TBD", ignoreCase = true) &&
                suppGame.homeTeam.displayName.equals("TBD", ignoreCase = true)
            ) {
                continue
            }
            // Enrich Boxerbook card broadcasts with matching ICKX boxing broadcast networks
            val mergedSupp = if (suppGame.league == League.BOXING && suppGame.sourceProvider == "Boxerbook" && ickxBoxing.isNotEmpty()) {
                val fighterLastNames = listOf(suppGame.awayTeam.displayName, suppGame.homeTeam.displayName)
                    .mapNotNull { it.trim().split(' ').lastOrNull()?.lowercase()?.takeIf { n -> n.length >= 4 } }
                val ickxMatch = ickxBoxing.firstOrNull { ix ->
                    val blob = "${ix.eventTitle.orEmpty()} ${ix.awayTeam.displayName} ${ix.homeTeam.displayName}".lowercase()
                    fighterLastNames.size == 2 && fighterLastNames.all { blob.contains(it) }
                }
                if (ickxMatch != null) {
                    suppGame.copy(broadcasts = (suppGame.broadcasts + ickxMatch.broadcasts).distinctBy { it.lowercase() })
                } else suppGame
            } else suppGame

            val sig = eventSignature(mergedSupp)
            val pairKey = unorderedPairKey(mergedSupp)
            if (mergedSupp.compositeKey !in existingIds && sig !in existingSignatures && pairKey !in existingPairKeys) {
                val leagueMatches = league == League.ALL || mergedSupp.league == league
                val dateMatches = requestedLocalDate == null ||
                    league == League.BOXING ||
                    mergedSupp.startEpochMillis?.let {
                        Instant.ofEpochMilli(it).atZone(zone).toLocalDate() == requestedLocalDate
                    } ?: mergedSupp.startTimeIso?.take(10)?.let { isoDate ->
                        runCatching { LocalDate.parse(isoDate) == requestedLocalDate }.getOrNull()
                    } ?: true
                if (leagueMatches && dateMatches) {
                    val backfilled = if (mergedSupp.sourceProvider == "ICKX" && !mergedSupp.league.isCombat) {
                        backfillTeamMetadataFromCache(mergedSupp)
                    } else mergedSupp
                    collectedGames.add(backfilled)
                    existingSignatures.add(sig)
                    existingPairKeys.add(pairKey)
                    existingIds.add(backfilled.compositeKey)
                }
            }
        }

        // Quietly warm ICKX EPG listings for the top broadcast networks on today's slate (cached 15m)
        if (!skipBroadcastEnrichment && includeIckx && isTodayOrDefault && collectedGames.isNotEmpty()) {
            val topNets = collectedGames.flatMap { it.broadcasts }.distinct().take(5)
            repoScope.launch {
                runCatching { supplementary.syncIckxProgramsForNetworks(topNets, ickxDateIso) }
            }
        }

        // Enrich up to 6 games missing ESPN broadcast networks using TheSportsDB (free key 3 or user key, cached 60m)
        val enrichedGames = if (!skipBroadcastEnrichment && isTodayOrDefault && collectedGames.any { it.broadcasts.isEmpty() }) {
            val missing = collectedGames.filter { it.broadcasts.isEmpty() && !it.isFinal }.take(6)
            val tsdbMap = HashMap<String, List<String>>()
            for (g in missing) {
                val query = "${g.homeTeam.shortDisplayName.ifBlank { g.homeTeam.displayName }} vs ${g.awayTeam.shortDisplayName.ifBlank { g.awayTeam.displayName }}"
                val found = runCatching { supplementary.lookupBroadcastsFromTheSportsDb(query) }.getOrDefault(emptyList())
                if (found.isNotEmpty()) tsdbMap[g.compositeKey] = found
            }
            if (tsdbMap.isEmpty()) collectedGames
            else collectedGames.map { g ->
                val extra = tsdbMap[g.compositeKey]
                if (extra != null && g.broadcasts.isEmpty()) g.copy(broadcasts = extra) else g
            }
        } else collectedGames

        val sorted = sortGames(enrichedGames.distinctBy { it.compositeKey })
        // Persist locally for instant Global Search & Replay discovery
        runCatching { database.upsertScheduleGames(sorted) }

        val errorSummary = when {
            sorted.isEmpty() && errors.isNotEmpty() -> errors.first()
            usedCacheFallback -> "Showing cached scores (offline)"
            errors.isNotEmpty() && league != League.ALL -> errors.first()
            else -> null
        }

        ScoreboardResult(
            games = sorted,
            updatedAtEpochMillis = now,
            errorMessage = errorSummary,
            fromCache = usedCacheFallback
        )
    }

    /**
     * Fetches completed games from Today & Yesterday for the Replays section.
     */
    suspend fun fetchCompletedForReplays(visibleLeagues: List<League>): List<Game> = withContext(Dispatchers.IO) {
        val today = LocalDate.now()
        val yesterday = today.minusDays(1).format(DateTimeFormatter.BASIC_ISO_DATE)
        coroutineScope {
            val todayJob = async {
                fetchScoreboard(League.ALL, null, visibleLeagues, forceRefresh = false, skipBroadcastEnrichment = true)
            }
            val yestJob = async {
                fetchScoreboard(League.ALL, yesterday, visibleLeagues, forceRefresh = false, skipBroadcastEnrichment = true)
            }
            (todayJob.await().games + yestJob.await().games)
                .filter { it.isFinal }
                .distinctBy { it.compositeKey }
                .sortedByDescending { it.startEpochMillis ?: 0L }
        }
    }

    suspend fun fetchEventBackdropUrl(game: Game): String? =
        supplementary.fetchEventBackdropUrl(game)

    /**
     * Fetches league standings (cached 30 min) with optional highlighted team ID.
     */
    suspend fun fetchLeagueStandings(
        league: League,
        highlightTeamIds: Set<String> = emptySet()
    ): List<StandingRow> = withContext(Dispatchers.IO) {
        if (league.espnPath.isBlank() || league == League.BOXING || league == League.F1) return@withContext emptyList()
        val now = System.currentTimeMillis()
        val cached = standingsCache[league.id]
        if (cached != null && now - cached.first < STANDINGS_CACHE_TTL_MILLIS) {
            return@withContext cached.second.map { it.copy(isHighlighted = it.teamId in highlightTeamIds) }
        }
        val json = runCatching { apiService.getStandings(league.espnPath) }.getOrNull()
            ?: return@withContext cached?.second.orEmpty().map { it.copy(isHighlighted = it.teamId in highlightTeamIds) }
        parseStandings(json, highlightTeamIds).also {
            standingsCache[league.id] = now to it
        }
    }

    /**
     * Fetches a team's full season schedule & past results from ESPN's team schedule endpoint.
     * For soccer leagues, queries both past results and upcoming fixtures in parallel and merges them.
     */
    suspend fun fetchTeamSchedule(
        league: League,
        teamId: String,
        teamNameHint: String? = null,
        forceRefresh: Boolean = false
    ): TeamScheduleResult = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cleanId = teamId.trim()
        val cacheId = "${league.id}:$cleanId:${teamNameHint.orEmpty().lowercase()}"
        if (!forceRefresh) {
            teamScheduleCache[cacheId]?.let { (ts, cached) ->
                if (now - ts < TEAM_SCHEDULE_CACHE_TTL_MILLIS &&
                    (cached.pastResults.isNotEmpty() || cached.upcomingGames.isNotEmpty())
                ) {
                    return@withContext cached.copy(fromCache = true)
                }
            }
        }

        if (cleanId.isNotBlank() && league.espnPath.isNotBlank() && !league.isCombat && league != League.F1) {
            val fetched = runCatching {
                coroutineScope {
                    val primaryJob = async {
                        runCatching { apiService.getTeamSchedule(league.espnPath, cleanId, fixture = null) }.getOrNull()
                    }
                    // ESPN soccer returns results on default/fixture=false and upcoming games on fixture=true.
                    val fixtureJob = if (league.isSoccer) {
                        async {
                            runCatching { apiService.getTeamSchedule(league.espnPath, cleanId, fixture = true) }.getOrNull()
                        }
                    } else null
                    val resultsJob = if (league.isSoccer) {
                        async {
                            runCatching { apiService.getTeamSchedule(league.espnPath, cleanId, fixture = false) }.getOrNull()
                        }
                    } else null

                    val docs = listOfNotNull(primaryJob.await(), fixtureJob?.await(), resultsJob?.await())
                    if (docs.isEmpty()) return@coroutineScope null

                    var recordSummary: String? = null
                    var standingSummary: String? = null
                    val combined = linkedMapOf<String, Game>()
                    docs.forEach { doc ->
                        val parsed = parseTeamScheduleJson(doc, league)
                        if (recordSummary.isNullOrBlank()) recordSummary = parsed.recordSummary
                        if (standingSummary.isNullOrBlank()) standingSummary = parsed.standingSummary
                        (parsed.pastResults + parsed.upcomingGames).forEach { g ->
                            val enriched = backfillTeamMetadataFromCache(g)
                            val prev = combined[enriched.id]
                            // Prefer FINAL or LIVE snapshots if overlapping calls disagree.
                            if (prev == null || (enriched.isFinal && !prev.isFinal) || (enriched.isLive && prev.isUpcoming)) {
                                combined[enriched.id] = enriched
                            }
                        }
                    }

                    val all = combined.values.toList()
                    TeamScheduleResult(
                        pastResults = all.filter { it.isFinal }.sortedByDescending { it.startEpochMillis ?: 0L },
                        upcomingGames = all.filter { it.isLive || it.isUpcoming }.sortedBy { it.startEpochMillis ?: Long.MAX_VALUE },
                        recordSummary = recordSummary,
                        standingSummary = standingSummary
                    )
                }
            }.getOrNull()

            if (fetched != null && (fetched.pastResults.isNotEmpty() || fetched.upcomingGames.isNotEmpty() || !fetched.recordSummary.isNullOrBlank())) {
                teamScheduleCache[cacheId] = now to fetched
                return@withContext fetched
            }
        }

        // Offline / missing-ID fallback: scan local SQLite schedule_cache
        val hintLower = teamNameHint?.trim()?.lowercase().orEmpty()
        val cachedGames = loadInstantCachedGames().filter { g ->
            g.league == league && (
                (cleanId.isNotBlank() && (g.homeTeam.id == cleanId || g.awayTeam.id == cleanId)) ||
                    (hintLower.isNotBlank() && (
                        g.homeTeam.displayName.lowercase().contains(hintLower) ||
                            g.awayTeam.displayName.lowercase().contains(hintLower)
                        ))
                )
        }
        TeamScheduleResult(
            pastResults = cachedGames.filter { it.isFinal }.sortedByDescending { it.startEpochMillis ?: 0L },
            upcomingGames = cachedGames.filter { it.isLive || it.isUpcoming }.sortedBy { it.startEpochMillis ?: Long.MAX_VALUE },
            fromCache = true
        )
    }

    /**
     * Fetches rich Event Details: period scores, team stats, play-by-play, standings,
     * and F1 driver standings from Jolpica when applicable.
     */
    suspend fun fetchEventDetail(game: Game): EventDetail = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val detailKey = game.compositeKey
        val detailTtl = if (game.isLive) 20_000L else 60 * 60_000L
        detailCache[detailKey]?.let { (ts, cached) ->
            if (now - ts < detailTtl) return@withContext cached
        }

        if (game.league == League.F1) {
            val f1 = supplementary.fetchF1DriverStandings()
            return@withContext EventDetail(game = game, f1Standings = f1).also {
                detailCache[detailKey] = now to it
            }
        }
        if (game.sourceProvider != "ESPN" || game.league.espnPath.isBlank() || game.league == League.BOXING) {
            return@withContext EventDetail(game = game)
        }

        coroutineScope {
            val summaryJob = async {
                runCatching { apiService.getEventSummary(game.league.espnPath, game.id) }.getOrNull()
            }
            val standingsJob = async {
                val cachedSt = standingsCache[game.league.id]
                if (cachedSt != null && now - cachedSt.first < STANDINGS_CACHE_TTL_MILLIS) {
                    null
                } else {
                    runCatching { apiService.getStandings(game.league.espnPath) }.getOrNull()
                }
            }
            val summary = summaryJob.await()
            val standingsJson = standingsJob.await()

            val periods = summary?.let { parsePeriodScores(it, game) }.orEmpty()
            val stats = summary?.let { parseStatComparisons(it, game) }.orEmpty()
            val plays = summary?.let { parsePlayByPlay(it) }.orEmpty()
            val winProb = summary?.let { parseWinProbability(it) }
            val odds = summary?.let { parseOddsSummary(it) }
            val series = summary?.let { parseSeasonSeries(it) }
            val leaders = summary?.let { parseTopPlayers(it, game) }.orEmpty()
            val lastFive = summary?.let { parseLastFiveGames(it) }.orEmpty()
            val injuries = summary?.let { parseInjuries(it) }.orEmpty()
            val seasonStats = summary?.let { parseSeasonStats(it, game) }.orEmpty().ifEmpty { stats }
            val standings = if (standingsJson != null) {
                parseStandings(standingsJson, setOf(game.awayTeam.id, game.homeTeam.id)).also {
                    standingsCache[game.league.id] = now to it
                }
            } else {
                standingsCache[game.league.id]?.second.orEmpty().map {
                    it.copy(isHighlighted = it.teamId == game.awayTeam.id || it.teamId == game.homeTeam.id)
                }
            }

            EventDetail(
                game = game,
                periodScores = periods,
                statComparisons = stats,
                playByPlay = plays,
                standings = standings,
                winProbability = winProb,
                oddsSummary = odds,
                seasonSeries = series,
                topPlayers = leaders,
                lastFiveGames = lastFive,
                injuries = injuries,
                seasonStats = seasonStats
            ).also {
                detailCache[detailKey] = now to it
            }
        }
    }

    /**
     * Fetches teams for a league from ESPN's public /teams endpoint (cached in memory),
     * falling back to teams seen in local schedule_cache when offline.
     */
    suspend fun fetchTeamsForLeague(league: League): List<TeamInfo> = withContext(Dispatchers.IO) {
        teamsCache[league.id]?.let { if (it.isNotEmpty()) return@withContext it }
        if (league.espnPath.isBlank() || league == League.ALL || league == League.BOXING) {
            return@withContext emptyList()
        }

        val fetched = runCatching {
            val root = apiService.getTeams(league.espnPath, limit = 200)
            val result = mutableListOf<TeamInfo>()
            val sports = root["sports"].asArr().orEmpty()
            for (sportElem in sports) {
                val leaguesArr = sportElem.asObj()?.get("leagues").asArr().orEmpty()
                for (lgElem in leaguesArr) {
                    val teamsArr = lgElem.asObj()?.get("teams").asArr().orEmpty()
                    for (tElem in teamsArr) {
                        val tObj = tElem.asObj()?.get("team").asObj() ?: continue
                        val id = tObj["id"].asStr().orEmpty()
                        val display = tObj["displayName"].asStr() ?: tObj["name"].asStr() ?: continue
                        val short = tObj["shortDisplayName"].asStr() ?: tObj["name"].asStr() ?: display
                        val abbrev = tObj["abbreviation"].asStr() ?: short.take(3).uppercase()
                        val logo = tObj["logos"].asArr()?.firstNotNullOfOrNull { it.asObj()?.get("href").asStr() }
                        result.add(
                            TeamInfo(
                                id = id,
                                abbreviation = abbrev,
                                displayName = display,
                                shortDisplayName = short,
                                logoUrl = logo,
                                colorHex = tObj["color"].asStr(),
                                alternateColorHex = tObj["alternateColor"].asStr(),
                                score = "",
                                record = null,
                                isHome = true
                            )
                        )
                    }
                }
            }
            result.distinctBy { it.id.ifBlank { it.displayName } }.sortedBy { it.displayName }
        }.onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyList())

        if (fetched.isNotEmpty()) {
            teamsCache[league.id] = fetched
            return@withContext fetched
        }

        // Offline / unsupported endpoint fallback: harvest teams from cached games
        val fallback = runCatching {
            database.getCachedGamesForLeague(league.id, limit = 200)
                .flatMap { listOf(it.awayTeam, it.homeTeam) }
                .filter { it.displayName.isNotBlank() && it.displayName != "TBD" }
                .distinctBy { it.id.ifBlank { it.displayName } }
                .sortedBy { it.displayName }
        }.getOrDefault(emptyList())
        if (fallback.isNotEmpty()) teamsCache[league.id] = fallback
        fallback
    }

    /**
     * Discovers soccer leagues from ESPN's public soccer/all feed, merged with built-in
     * soccer leagues so the catalog always renders immediately and accurately.
     */
    suspend fun discoverSoccerCatalog(): List<CustomLeagueDefinition> = withContext(Dispatchers.IO) {
        val builtIn = League.soccerLeagues.filter { it != League.SOCCER_ALL }.map { lg ->
            CustomLeagueDefinition(
                id = lg.id,
                slug = lg.espnPath.substringAfter("soccer/", lg.id),
                label = lg.label,
                fullName = lg.fullName,
                sportGroup = SportGroup.SOCCER,
                espnPath = lg.espnPath,
                enabled = true
            )
        }
        val live = runCatching {
            val response = apiService.getScoreboard("soccer/all", null)
            response.leagues.filterNotNull().mapNotNull { dto ->
                val name = dto.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val abbrev = dto.abbreviation?.takeIf { it.isNotBlank() } ?: name.take(4).uppercase()
                val id = dto.id ?: abbrev.lowercase()
                CustomLeagueDefinition(
                    id = "soccer_$id",
                    slug = abbrev.lowercase(),
                    label = abbrev,
                    fullName = name,
                    sportGroup = SportGroup.SOCCER,
                    espnPath = "soccer/all",
                    enabled = false
                )
            }
        }.onFailure { if (it is CancellationException) throw it }.getOrDefault(emptyList())

        (builtIn + live)
            .distinctBy { it.fullName.lowercase().replace("english ", "").trim() }
            .sortedBy { it.fullName }
    }

    private fun parsePeriodScores(summary: JsonObject, game: Game): List<PeriodScore> = runCatching {
        val comp = summary["header"].asObj()
            ?.get("competitions").asArr()?.firstOrNull().asObj() ?: return emptyList()
        val competitors = comp["competitors"].asArr() ?: return emptyList()
        val awayObj = competitors.firstOrNull { it.asObj()?.get("homeAway").asStr() == "away" }.asObj()
        val homeObj = competitors.firstOrNull { it.asObj()?.get("homeAway").asStr() == "home" }.asObj()
        val awayLines = awayObj?.get("linescores").asArr() ?: return emptyList()
        val homeLines = homeObj?.get("linescores").asArr() ?: return emptyList()
        val count = minOf(awayLines.size, homeLines.size)
        (0 until count).map { i ->
            val label = when (game.league) {
                League.MLB -> "${i + 1}"
                League.NHL -> "P${i + 1}"
                else -> "Q${i + 1}"
            }
            val a = awayLines[i].asObj()?.get("displayValue").asStr() ?: "-"
            val h = homeLines[i].asObj()?.get("displayValue").asStr() ?: "-"
            PeriodScore(label = label, awayScore = a, homeScore = h)
        }
    }.getOrDefault(emptyList())

    private fun parseStatComparisons(summary: JsonObject, game: Game): List<TeamStatComparison> = runCatching {
        val teams = summary["boxscore"].asObj()?.get("teams").asArr()?.mapNotNull { it.asObj() } ?: return emptyList()
        if (teams.size < 2) return emptyList()
        val awayObj = teams.firstOrNull {
            it["team"].asObj()?.get("id").asStr() == game.awayTeam.id
        } ?: teams[0]
        val homeObj = teams.firstOrNull {
            it["team"].asObj()?.get("id").asStr() == game.homeTeam.id
        } ?: teams[1]

        val awayStats = awayObj["statistics"].asArr()?.mapNotNull { it.asObj() }.orEmpty()
        val homeStats = homeObj["statistics"].asArr()?.mapNotNull { it.asObj() }.orEmpty()
        val homeByName = homeStats.associateBy { it["name"].asStr().orEmpty() }
        awayStats.mapNotNull { obj ->
            val key = obj["name"].asStr() ?: return@mapNotNull null
            val label = obj["label"].asStr() ?: key
            val awayVal = obj["displayValue"].asStr() ?: return@mapNotNull null
            val homeVal = homeByName[key]?.get("displayValue").asStr() ?: "-"
            TeamStatComparison(label = label, awayValue = awayVal, homeValue = homeVal)
        }.take(16)
    }.getOrDefault(emptyList())

    private fun parsePlayByPlay(summary: JsonObject): List<PlayByPlayItem> = runCatching {
        val plays = (summary["plays"] ?: summary["keyEvents"]).asArr() ?: return emptyList()
        plays.asReversed().take(35).mapIndexedNotNull { idx, elem ->
            val obj = elem.asObj() ?: return@mapIndexedNotNull null
            val text = obj["text"].asStr()?.takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
            val clock = obj["clock"].asObj()?.get("displayValue").asStr().orEmpty()
            val period = obj["period"].asObj()?.get("displayValue").asStr()
                ?: obj["period"].asObj()?.get("number").asStr().orEmpty()
            val isScoring = obj["scoringPlay"].asStr() == "true"
            PlayByPlayItem(
                id = obj["id"].asStr() ?: idx.toString(),
                clock = clock,
                period = period,
                text = text,
                isScoringPlay = isScoring
            )
        }
    }.getOrDefault(emptyList())

    private fun parseStandings(root: JsonObject, highlightTeamIds: Set<String>): List<StandingRow> = runCatching {
        val rows = mutableListOf<StandingRow>()
        val children = root["children"].asArr()
        if (children != null && children.isNotEmpty()) {
            for (group in children) {
                val gObj = group.asObj() ?: continue
                val groupName = gObj["name"].asStr() ?: "Standings"
                val entries = gObj["standings"].asObj()?.get("entries").asArr() ?: continue
                entries.forEachIndexed { idx, entryElem ->
                    entryElem.asObj()?.let { parseStandingEntry(it, groupName, idx + 1, highlightTeamIds) }?.let(rows::add)
                }
            }
        } else {
            val entries = root["standings"].asObj()?.get("entries").asArr() ?: JsonArray(emptyList())
            entries.forEachIndexed { idx, entryElem ->
                entryElem.asObj()?.let { parseStandingEntry(it, "Standings", idx + 1, highlightTeamIds) }?.let(rows::add)
            }
        }
        rows.take(40)
    }.getOrDefault(emptyList())

    private fun parseStandingEntry(
        obj: JsonObject,
        groupName: String,
        fallbackRank: Int,
        highlightIds: Set<String>
    ): StandingRow? {
        val team = obj["team"].asObj() ?: return null
        val id = team["id"].asStr().orEmpty()
        val abbrev = team["abbreviation"].asStr().orEmpty()
        val name = team["displayName"].asStr() ?: abbrev
        val logo = team["logos"].asArr()?.firstNotNullOfOrNull { it.asObj()?.get("href").asStr() }
        val stats = obj["stats"].asArr()?.mapNotNull { it.asObj() }.orEmpty()
        val wins = stats.firstOrNull { it["name"].asStr() == "wins" }?.get("displayValue").asStr()
        val losses = stats.firstOrNull { it["name"].asStr() == "losses" }?.get("displayValue").asStr()
        val draws = stats.firstOrNull {
            val n = it["name"].asStr()
            n == "ties" || n == "draws"
        }?.get("displayValue").asStr()
        val pct = stats.firstOrNull {
            val n = it["name"].asStr()
            n == "winPercent" || n == "winPct"
        }?.get("displayValue").asStr()
        val gb = stats.firstOrNull { it["name"].asStr() == "gamesBehind" }?.get("displayValue").asStr()
        val pts = stats.firstOrNull { it["name"].asStr() == "points" }?.get("displayValue").asStr()
        val teamColor = team["color"].asStr()
        val summary = stats.firstOrNull { it["name"].asStr() == "overall" }?.get("displayValue").asStr()
            ?: when {
                pts != null -> "$pts pts"
                wins != null && losses != null -> "$wins-$losses"
                else -> ""
            }
        return StandingRow(
            teamId = id,
            abbreviation = abbrev,
            name = name,
            logoUrl = logo,
            groupName = groupName,
            rank = fallbackRank,
            statsSummary = summary,
            isHighlighted = id in highlightIds,
            wins = wins,
            losses = losses,
            draws = draws,
            pct = pct,
            gamesBehind = gb,
            points = pts,
            teamColorHex = teamColor
        )
    }

    private fun parseWinProbability(summary: JsonObject): WinProbability? = runCatching {
        val predictor = summary["predictor"].asObj() ?: return null
        val awayRaw = predictor["awayTeam"].asObj()?.get("gameProjection").asStr()?.toDoubleOrNull()
        val homeRaw = predictor["homeTeam"].asObj()?.get("gameProjection").asStr()?.toDoubleOrNull()
        val (awayPct, homePct) = when {
            awayRaw != null && homeRaw != null -> awayRaw.toInt() to homeRaw.toInt()
            awayRaw != null -> awayRaw.toInt() to (100 - awayRaw.toInt())
            homeRaw != null -> (100 - homeRaw.toInt()) to homeRaw.toInt()
            else -> return null
        }
        WinProbability(
            awayPercent = awayPct.coerceIn(0, 100),
            homePercent = homePct.coerceIn(0, 100)
        )
    }.getOrNull()

    private fun parseOddsSummary(summary: JsonObject): String? = runCatching {
        val pick = summary["pickcenter"].asArr()?.firstOrNull().asObj() ?: return null
        val details = pick["details"].asStr()?.takeIf { it.isNotBlank() }
        val overUnder = pick["overUnder"].asStr()?.takeIf { it.isNotBlank() }
        buildList {
            details?.let { add(it) }
            overUnder?.let { add("O/U $it") }
        }.takeIf { it.isNotEmpty() }?.joinToString("  •  ")
    }.getOrNull()

    private fun parseSeasonSeries(summary: JsonObject): String? = runCatching {
        summary["seasonseries"].asArr()?.firstOrNull().asObj()?.get("summary").asStr()?.takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun parseTopPlayers(summary: JsonObject, game: Game): List<PlayerLeaderComparison> = runCatching {
        val teams = summary["leaders"].asArr()?.mapNotNull { it.asObj() }.orEmpty()
        if (teams.size < 2) return emptyList()
        val awayBlock = teams.firstOrNull { it["team"].asObj()?.get("id").asStr() == game.awayTeam.id } ?: teams[0]
        val homeBlock = teams.firstOrNull { it["team"].asObj()?.get("id").asStr() == game.homeTeam.id } ?: teams[1]

        fun extractByCat(block: JsonObject): Map<String, Pair<String, PlayerLeaderEntry>> {
            val map = linkedMapOf<String, Pair<String, PlayerLeaderEntry>>()
            block["leaders"].asArr()?.forEach { catElem ->
                val catObj = catElem.asObj() ?: return@forEach
                val key = catObj["name"].asStr()?.lowercase() ?: return@forEach
                val label = catObj["displayName"].asStr() ?: catObj["shortDisplayName"].asStr() ?: key.replaceFirstChar { it.uppercase() }
                val leaderObj = catObj["leaders"].asArr()?.firstOrNull().asObj() ?: return@forEach
                val value = leaderObj["displayValue"].asStr() ?: return@forEach
                val athlete = leaderObj["athlete"].asObj() ?: return@forEach
                val name = athlete["shortName"].asStr() ?: athlete["displayName"].asStr() ?: return@forEach
                val jersey = athlete["jersey"].asStr()
                val headshot = athlete["headshot"].asObj()?.get("href").asStr()
                map[key] = label to PlayerLeaderEntry(name = name, jersey = jersey, headshotUrl = headshot, value = value)
            }
            return map
        }

        val awayMap = extractByCat(awayBlock)
        val homeMap = extractByCat(homeBlock)
        val orderedKeys = (awayMap.keys + homeMap.keys).distinct().take(4)
        orderedKeys.map { k ->
            val label = awayMap[k]?.first ?: homeMap[k]?.first ?: k.replaceFirstChar { it.uppercase() }
            PlayerLeaderComparison(
                category = label,
                awayLeader = awayMap[k]?.second,
                homeLeader = homeMap[k]?.second
            )
        }
    }.getOrDefault(emptyList())

    private fun parseLastFiveGames(summary: JsonObject): Map<String, List<RecentFormGame>> = runCatching {
        val result = linkedMapOf<String, List<RecentFormGame>>()
        summary["lastFiveGames"].asArr()?.forEach { blockElem ->
            val block = blockElem.asObj() ?: return@forEach
            val teamId = block["team"].asObj()?.get("id").asStr().orEmpty()
            if (teamId.isBlank()) return@forEach
            val events = block["events"].asArr()?.mapNotNull { evElem ->
                val ev = evElem.asObj() ?: return@mapNotNull null
                val res = ev["gameResult"].asStr()?.take(1)?.uppercase() ?: return@mapNotNull null
                val score = ev["score"].asStr().orEmpty()
                val opp = ev["opponent"].asObj()?.get("abbreviation").asStr()
                    ?: ev["opponent"].asObj()?.get("displayName").asStr().orEmpty()
                val atVs = ev["atVs"].asStr().orEmpty()
                RecentFormGame(
                    result = res,
                    score = score,
                    opponent = opp,
                    isHome = !atVs.equals("@", ignoreCase = true)
                )
            }.orEmpty().take(5)
            if (events.isNotEmpty()) {
                result[teamId] = events
            }
        }
        result
    }.getOrDefault(emptyMap())

    private fun parseInjuries(summary: JsonObject): Map<String, List<PlayerInjury>> = runCatching {
        val result = linkedMapOf<String, List<PlayerInjury>>()
        summary["injuries"].asArr()?.forEach { blockElem ->
            val block = blockElem.asObj() ?: return@forEach
            val teamId = block["team"].asObj()?.get("id").asStr().orEmpty()
            if (teamId.isBlank()) return@forEach
            val list = block["injuries"].asArr()?.mapNotNull { injElem ->
                val inj = injElem.asObj() ?: return@mapNotNull null
                val athlete = inj["athlete"].asObj() ?: return@mapNotNull null
                val name = athlete["shortName"].asStr() ?: athlete["displayName"].asStr() ?: return@mapNotNull null
                val headshot = athlete["headshot"].asObj()?.get("href").asStr()
                val status = inj["status"].asStr() ?: "Out"
                val detail = inj["details"].asObj()?.get("type").asStr()
                    ?: inj["shortComment"].asStr()?.take(36)
                    ?: ""
                PlayerInjury(name = name, status = status, detail = detail, headshotUrl = headshot)
            }.orEmpty().take(8)
            if (list.isNotEmpty()) {
                result[teamId] = list
            }
        }
        result
    }.getOrDefault(emptyMap())

    private fun parseSeasonStats(summary: JsonObject, game: Game): List<TeamStatComparison> = runCatching {
        val teams = summary["boxscore"].asObj()?.get("teams").asArr()?.mapNotNull { it.asObj() } ?: return emptyList()
        if (teams.size < 2) return emptyList()
        val awayObj = teams.firstOrNull { it["team"].asObj()?.get("id").asStr() == game.awayTeam.id } ?: teams[0]
        val homeObj = teams.firstOrNull { it["team"].asObj()?.get("id").asStr() == game.homeTeam.id } ?: teams[1]

        fun extractAvgMap(teamObj: JsonObject): Map<String, Pair<String, String>> {
            val map = linkedMapOf<String, Pair<String, String>>()
            teamObj["statistics"].asArr()?.forEach { sElem ->
                val s = sElem.asObj() ?: return@forEach
                val key = s["name"].asStr() ?: return@forEach
                val label = s["label"].asStr() ?: key
                val value = s["displayValue"].asStr() ?: return@forEach
                map[key] = label to value
            }
            return map
        }

        val awayStats = extractAvgMap(awayObj)
        val homeStats = extractAvgMap(homeObj)
        awayStats.keys.mapNotNull { k ->
            val aPair = awayStats[k] ?: return@mapNotNull null
            val hVal = homeStats[k]?.second ?: "-"
            TeamStatComparison(label = aPair.first, awayValue = aPair.second, homeValue = hVal)
        }.take(16)
    }.getOrDefault(emptyList())

    private fun JsonElement?.asObj(): JsonObject? = this as? JsonObject
    private fun JsonElement?.asArr(): JsonArray? = this as? JsonArray
    private fun JsonElement?.asStr(): String? = (this as? JsonPrimitive)?.contentOrNull

    private fun formatFriendlyError(throwable: Throwable): String = when (throwable) {
        is SerializationException -> "Feed format changed — unable to parse scores"
        is IOException -> "Network error — check connection"
        else -> throwable.localizedMessage?.take(100) ?: "Unable to load scores"
    }

    private fun eventSignature(g: Game): String {
        val dateBucket = g.startEpochMillis?.let {
            Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate().toString()
        } ?: g.startTimeIso?.take(10) ?: "0"
        return "${g.league.id}|${unorderedPairKey(g)}|$dateBucket"
    }

    private fun unorderedPairKey(g: Game): String {
        val a = teamMatchToken(g.awayTeam)
        val b = teamMatchToken(g.homeTeam)
        val ordered = if (a <= b) "$a|$b" else "$b|$a"
        return "${g.league.id}|$ordered"
    }

    private fun teamMatchToken(team: TeamInfo): String {
        val src = team.displayName.ifBlank { team.shortDisplayName }.ifBlank { team.abbreviation }
        val clean = src.lowercase().replace(Regex("[^a-z0-9 ]"), " ")
        val words = clean.split(' ').filter { it.isNotBlank() }
        // Mascot / final word uniquely identifies US pro teams (e.g. "Los Angeles Lakers" -> "lakers", "Lakers" -> "lakers")
        return words.lastOrNull()?.takeIf { it.length >= 3 }
            ?: words.joinToString("")
    }

    private fun backfillTeamMetadataFromCache(game: Game): Game {
        if (!game.awayTeam.logoUrl.isNullOrBlank() && !game.homeTeam.logoUrl.isNullOrBlank()) return game
        val cachedTeams = runCatching {
            database.getCachedGamesForLeague(game.league.id, limit = 120)
                .filter { it.sourceProvider == "ESPN" }
                .flatMap { listOf(it.awayTeam, it.homeTeam) }
                .filter { !it.logoUrl.isNullOrBlank() }
        }.getOrDefault(emptyList())
        if (cachedTeams.isEmpty()) return game
        val byToken = cachedTeams.associateBy { teamMatchToken(it) }
        fun enrich(t: TeamInfo): TeamInfo {
            if (!t.logoUrl.isNullOrBlank() && !t.colorHex.isNullOrBlank()) return t
            val match = byToken[teamMatchToken(t)] ?: return t
            return t.copy(
                abbreviation = match.abbreviation.ifBlank { t.abbreviation },
                logoUrl = t.logoUrl ?: match.logoUrl,
                colorHex = t.colorHex ?: match.colorHex,
                shortDisplayName = match.shortDisplayName.ifBlank { t.shortDisplayName }
            )
        }
        return game.copy(awayTeam = enrich(game.awayTeam), homeTeam = enrich(game.homeTeam))
    }

    private fun cacheKey(league: League, dateParam: String?): String =
        "${league.id}_${dateParam ?: "today"}"

    private fun sortGames(games: List<Game>): List<Game> = games.sortedWith(
        compareBy<Game> { it.startTimeIso?.take(10) ?: "9999-99-99" }
            .thenBy { it.startEpochMillis ?: Long.MAX_VALUE }
            .thenBy { it.league.ordinal }
            .thenBy { it.displayMatchup }
    )

    private fun EspnEventDto.toDomainGame(
        league: League,
        leagueSubtitle: String?
    ): Game? {
        val competition = competitions.firstOrNull { it != null } ?: return null
        val competitors = competition.competitors.filterNotNull()

        val statusType = status?.type
        val state = GameState.fromEspn(statusType?.state)
        val rawShortDetail = statusType?.shortDetail?.takeIf { it.isNotBlank() }
            ?: statusType?.detail?.takeIf { it.isNotBlank() }
            ?: statusType?.description
            ?: ""

        val broadcastNames = buildList {
            competition.broadcasts.filterNotNull().forEach { broadcast ->
                broadcast.names.filterNotNull().forEach { name ->
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) add(trimmed)
                }
            }
            if (isEmpty()) {
                competition.geoBroadcasts.filterNotNull().forEach { geo ->
                    val shortName = geo.media?.shortName?.trim()
                    if (!shortName.isNullOrEmpty()) add(shortName)
                }
            }
        }.distinctBy { it.lowercase() }

        val isoDate = date?.takeIf { it.isNotBlank() } ?: competition.date
        val epochMillis = isoDate?.let { parseEspnIsoDate(it) }
        val safeId = id.orEmpty()

        // Support individual/event sports (F1, PGA, Tennis, UFC) where competitors may be < 2 or event-named
        if (competitors.size < 2) {
            val title = name ?: shortName ?: league.fullName
            return Game(
                id = safeId.ifBlank { "${league.id}_${title.hashCode()}" },
                league = league,
                leagueSubtitle = leagueSubtitle ?: league.label,
                state = state,
                statusDetail = statusType?.detail ?: rawShortDetail,
                shortDetail = rawShortDetail,
                startTimeIso = isoDate,
                startEpochMillis = epochMillis,
                awayTeam = TeamInfo("", league.label, title, title, null, null, null, "", null, false),
                homeTeam = TeamInfo("", league.label, league.fullName, league.label, null, null, null, "", null, true),
                broadcasts = broadcastNames,
                venue = competition.venue?.fullName,
                isPpv = league.isCombat || title.contains("PPV", ignoreCase = true),
                eventTitle = title
            )
        }

        val homeDto = competitors.firstOrNull { it.homeAway.equals("home", ignoreCase = true) }
            ?: competitors.first()
        val awayDto = competitors.firstOrNull { it.homeAway.equals("away", ignoreCase = true) }
            ?: competitors.firstOrNull { it !== homeDto }
            ?: competitors.last()

        val bouts = if (league.isCombat) {
            competitions.filterNotNull().mapIndexedNotNull { idx, c ->
                val cs = c.competitors.filterNotNull()
                if (cs.size < 2) return@mapIndexedNotNull null
                val r = cs[0].athlete?.displayName ?: cs[0].team?.displayName ?: cs[0].team?.name ?: "TBD"
                val b = cs[1].athlete?.displayName ?: cs[1].team?.displayName ?: cs[1].team?.name ?: "TBD"
                BoutInfo(
                    id = c.id ?: idx.toString(),
                    redCorner = r,
                    blueCorner = b,
                    redRecord = cs[0].records.firstOrNull { it != null }?.summary,
                    blueRecord = cs[1].records.firstOrNull { it != null }?.summary,
                    isTitleFight = idx == 0,
                    cardSegment = if (idx == 0) "Main Event" else if (idx < 5) "Main Card" else "Prelims",
                    isEstimatedTime = idx > 0
                )
            }
        } else emptyList()

        val oddsSummary = competition.odds.firstOrNull { it != null }?.let { o ->
            buildList {
                o.details?.takeIf { it.isNotBlank() }?.let(::add)
                o.overUnder.asNumberStringOrNull()?.let { add("O/U $it") }
            }.joinToString(" • ").takeIf { it.isNotBlank() }
        }
        val weatherSummary = weather?.let { w ->
            buildList {
                w.temperature.asNumberStringOrNull()?.toDoubleOrNull()?.let { add("${it.toInt()}°") }
                w.displayValue?.takeIf { it.isNotBlank() }?.let(::add)
            }.joinToString(" ").takeIf { it.isNotBlank() }
        }

        return Game(
            id = safeId.ifBlank { "${league.id}_${homeDto.team?.abbreviation}_${awayDto.team?.abbreviation}" },
            league = league,
            leagueSubtitle = leagueSubtitle,
            state = state,
            statusDetail = statusType?.detail ?: rawShortDetail,
            shortDetail = rawShortDetail,
            startTimeIso = isoDate,
            startEpochMillis = epochMillis,
            homeTeam = homeDto.toDomainTeam(isHome = true),
            awayTeam = awayDto.toDomainTeam(isHome = false),
            broadcasts = broadcastNames,
            venue = competition.venue?.fullName,
            isPpv = league.isCombat,
            eventTitle = if (league.isCombat) name else null,
            bouts = bouts,
            oddsSummary = oddsSummary,
            weatherSummary = weatherSummary
        )
    }

    private fun EspnCompetitorDto.toDomainTeam(isHome: Boolean): TeamInfo {
        val teamDto = team
        val athleteDto = athlete
        val logo = teamDto?.logo?.takeIf { it.isNotBlank() }
            ?: teamDto?.logos?.firstOrNull { it != null }?.href?.takeIf { it.isNotBlank() }
            ?: athleteDto?.flag?.href?.takeIf { it.isNotBlank() }
        val nonNullRecords = records.filterNotNull()
        val recordSummary = nonNullRecords.firstOrNull { it.type.equals("total", ignoreCase = true) }?.summary
            ?: nonNullRecords.firstOrNull()?.summary

        val displayName = teamDto?.displayName ?: teamDto?.name
            ?: athleteDto?.displayName ?: athleteDto?.shortName
            ?: if (isHome) "Home" else "Away"
        val shortName = teamDto?.shortDisplayName ?: teamDto?.name
            ?: athleteDto?.shortName ?: athleteDto?.displayName
            ?: teamDto?.abbreviation.orEmpty()
        val abbrev = teamDto?.abbreviation?.takeIf { it.isNotBlank() }
            ?: shortName.take(3).uppercase().ifBlank { if (isHome) "HME" else "AWY" }

        return TeamInfo(
            id = teamDto?.id ?: athleteDto?.id ?: id.orEmpty(),
            abbreviation = abbrev,
            displayName = displayName,
            shortDisplayName = shortName,
            logoUrl = logo,
            colorHex = teamDto?.color,
            alternateColorHex = teamDto?.alternateColor,
            score = score.asScoreString(),
            record = recordSummary?.takeIf { it.isNotBlank() },
            isHome = isHome,
            isWinner = winner == true
        )
    }

    private fun parseEspnIsoDate(raw: String): Long? {
        val normalized = if (raw.endsWith("Z") && raw.count { it == ':' } == 1) {
            raw.dropLast(1) + ":00Z"
        } else {
            raw
        }
        return runCatching { Instant.parse(normalized).toEpochMilli() }.getOrNull()
    }

    companion object {
        private const val LIVE_CACHE_TTL_MILLIS = 60_000L          // 60s for Today / live slates
        private const val ARCHIVE_CACHE_TTL_MILLIS = 15 * 60_000L  // 15m for past & future dates
        private const val STANDINGS_CACHE_TTL_MILLIS = 30 * 60_000L // 30m for standings
        private const val TEAM_SCHEDULE_CACHE_TTL_MILLIS = 10 * 60_000L // 10m for team schedules

        internal fun parseTeamScheduleJson(root: JsonObject, league: League): TeamScheduleResult {
            val teamObj = root["team"] as? JsonObject
            val recordSummary = (teamObj?.get("recordSummary") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            val standingSummary = (teamObj?.get("standingSummary") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            val events = root["events"] as? JsonArray ?: return TeamScheduleResult(
                recordSummary = recordSummary,
                standingSummary = standingSummary
            )

            val parsedGames = events.mapNotNull { el ->
                val ev = el as? JsonObject ?: return@mapNotNull null
                val comp = (ev["competitions"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return@mapNotNull null
                val comps = comp["competitors"] as? JsonArray ?: return@mapNotNull null
                val compObjs = comps.mapNotNull { it as? JsonObject }
                if (compObjs.size < 2) return@mapNotNull null

                val statusType = ((comp["status"] as? JsonObject) ?: (ev["status"] as? JsonObject))
                    ?.get("type") as? JsonObject
                val state = GameState.fromEspn((statusType?.get("state") as? JsonPrimitive)?.contentOrNull)
                val shortDetail = (statusType?.get("shortDetail") as? JsonPrimitive)?.contentOrNull
                    ?.takeIf { it.isNotBlank() }
                    ?: (statusType?.get("detail") as? JsonPrimitive)?.contentOrNull
                        ?.takeIf { it.isNotBlank() }
                    ?: (statusType?.get("description") as? JsonPrimitive)?.contentOrNull
                    ?: ""
                val statusDetail = (statusType?.get("detail") as? JsonPrimitive)?.contentOrNull ?: shortDetail

                val homeObj = compObjs.firstOrNull {
                    (it["homeAway"] as? JsonPrimitive)?.contentOrNull.equals("home", ignoreCase = true)
                } ?: compObjs.first()
                val awayObj = compObjs.firstOrNull {
                    (it["homeAway"] as? JsonPrimitive)?.contentOrNull.equals("away", ignoreCase = true)
                } ?: compObjs.firstOrNull { it !== homeObj } ?: compObjs.last()

                val isoDate = (ev["date"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: (comp["date"] as? JsonPrimitive)?.contentOrNull
                val epochMillis = isoDate?.let { raw ->
                    val norm = if (raw.endsWith("Z") && raw.count { it == ':' } == 1) raw.dropLast(1) + ":00Z" else raw
                    runCatching { Instant.parse(norm).toEpochMilli() }.getOrNull()
                }

                val broadcasts = buildList {
                    (comp["broadcasts"] as? JsonArray)?.forEach { bEl ->
                        val bObj = bEl as? JsonObject ?: return@forEach
                        (bObj["names"] as? JsonArray)?.forEach { nEl ->
                            val n = (nEl as? JsonPrimitive)?.contentOrNull?.trim()
                            if (!n.isNullOrEmpty()) add(n)
                        }
                    }
                    if (isEmpty()) {
                        (comp["geoBroadcasts"] as? JsonArray)?.forEach { gEl ->
                            val gObj = gEl as? JsonObject ?: return@forEach
                            val sn = ((gObj["media"] as? JsonObject)?.get("shortName") as? JsonPrimitive)?.contentOrNull?.trim()
                            if (!sn.isNullOrEmpty()) add(sn)
                        }
                    }
                }.distinctBy { it.lowercase() }

                val venue = ((comp["venue"] as? JsonObject)?.get("fullName") as? JsonPrimitive)?.contentOrNull
                val id = (ev["id"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: (comp["id"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                if (id.isBlank()) return@mapNotNull null

                Game(
                    id = id,
                    league = league,
                    state = state,
                    statusDetail = statusDetail,
                    shortDetail = shortDetail,
                    startTimeIso = isoDate,
                    startEpochMillis = epochMillis,
                    homeTeam = parseScheduleCompetitor(homeObj, isHome = true),
                    awayTeam = parseScheduleCompetitor(awayObj, isHome = false),
                    broadcasts = broadcasts,
                    venue = venue
                )
            }

            return TeamScheduleResult(
                pastResults = parsedGames.filter { it.isFinal }.sortedByDescending { it.startEpochMillis ?: 0L },
                upcomingGames = parsedGames.filter { it.isLive || it.isUpcoming }.sortedBy { it.startEpochMillis ?: Long.MAX_VALUE },
                recordSummary = recordSummary,
                standingSummary = standingSummary
            )
        }

        private fun parseScheduleCompetitor(obj: JsonObject, isHome: Boolean): TeamInfo {
            val teamObj = obj["team"] as? JsonObject
            val scoreEl = obj["score"]
            val scoreStr = when (scoreEl) {
                is JsonPrimitive -> scoreEl.contentOrNull?.takeIf { it.isNotBlank() } ?: ""
                is JsonObject -> (scoreEl["displayValue"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                    ?: (scoreEl["value"] as? JsonPrimitive)?.contentOrNull?.substringBefore(".0").orEmpty()
                else -> ""
            }
            val logo = (teamObj?.get("logo") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: ((teamObj?.get("logos") as? JsonArray)?.firstOrNull() as? JsonObject)
                    ?.get("href")?.let { (it as? JsonPrimitive)?.contentOrNull }?.takeIf { it.isNotBlank() }
            val recordsArr = obj["records"] as? JsonArray
            val recordSummary = recordsArr?.mapNotNull { it as? JsonObject }?.let { recs ->
                recs.firstOrNull { (it["type"] as? JsonPrimitive)?.contentOrNull.equals("total", ignoreCase = true) }
                    ?: recs.firstOrNull()
            }?.get("summary")?.let { (it as? JsonPrimitive)?.contentOrNull }?.takeIf { it.isNotBlank() }

            val displayName = (teamObj?.get("displayName") as? JsonPrimitive)?.contentOrNull
                ?: (teamObj?.get("name") as? JsonPrimitive)?.contentOrNull
                ?: if (isHome) "Home" else "Away"
            val shortName = (teamObj?.get("shortDisplayName") as? JsonPrimitive)?.contentOrNull
                ?: (teamObj?.get("name") as? JsonPrimitive)?.contentOrNull
                ?: (teamObj?.get("abbreviation") as? JsonPrimitive)?.contentOrNull
                ?: displayName
            val abbr = (teamObj?.get("abbreviation") as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: shortName.take(3).uppercase().ifBlank { if (isHome) "HME" else "AWY" }

            return TeamInfo(
                id = (teamObj?.get("id") as? JsonPrimitive)?.contentOrNull
                    ?: (obj["id"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                abbreviation = abbr,
                displayName = displayName,
                shortDisplayName = shortName,
                logoUrl = logo,
                colorHex = (teamObj?.get("color") as? JsonPrimitive)?.contentOrNull,
                alternateColorHex = (teamObj?.get("alternateColor") as? JsonPrimitive)?.contentOrNull,
                score = scoreStr,
                record = recordSummary,
                isHome = isHome,
                isWinner = (obj["winner"] as? JsonPrimitive)?.contentOrNull.equals("true", ignoreCase = true)
            )
        }
    }
}

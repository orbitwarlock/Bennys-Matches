package com.apexsports.app.data.remote

import com.apexsports.app.core.CredentialRedactor
import com.apexsports.app.core.NetworkModule
import com.apexsports.app.core.SecureStorage
import com.apexsports.app.data.local.MatchdayDatabase
import com.apexsports.app.domain.model.BoutInfo
import com.apexsports.app.domain.model.EpgProgram
import com.apexsports.app.domain.model.F1DriverStanding
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.GameState
import com.apexsports.app.domain.model.League
import com.apexsports.app.domain.model.TeamInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.Request
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Supplementary sports data providers:
 * - ICKX Sports API (https://data-api.ickx.st) â€” user-supplied token stored encrypted in SecureStorage (NEVER hardcoded!)
 * - Boxerbook API v1 (https://boxerbook.com/v1) â€” open read-only boxing schedules, fight times, results & where_to_watch
 * - Jolpica F1 (Ergast replacement) â€” live Formula 1 driver standings
 * - TheSportsDB (optional) â€” supplementary broadcast network enrichment
 *
 * Every provider fails gracefully so core ESPN + IPTV playback always stays up.
 */
class SupplementarySportsClient(
    private val secureStorage: SecureStorage,
    private val database: MatchdayDatabase
) {
    private val ickxEventsCache = ConcurrentHashMap<String, Pair<Long, List<Game>>>()
    private val ickxProgramsCache = ConcurrentHashMap<String, Pair<Long, List<EpgProgram>>>()
    private var cachedIckxChannels: Pair<Long, List<IckxEpgChannel>>? = null
    private var cachedBoxerbookSchedule: Pair<Long, List<Game>>? = null
    private var cachedBoxerbookResults: Pair<Long, List<Game>>? = null
    private var cachedF1Standings: Pair<Long, List<F1DriverStanding>>? = null
    private val tsdbBroadcastCache = ConcurrentHashMap<String, Pair<Long, List<String>>>()

    data class IckxEpgChannel(
        val bossId: String,
        val name: String,
        val xmlSource: String?
    )

    // --- ICKX Sports API ---

    fun hasIckxToken(): Boolean = secureStorage.getIckxToken().isNotBlank()

    suspend fun validateIckxToken(rawTokenOrUrl: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val token = CredentialRedactor.extractIckxToken(rawTokenOrUrl)
            require(token.isNotBlank()) { "Please paste your ICKX API token or authenticated URL." }
            val url = "$ICKX_BASE/epg/channels?xml_source=USA&token=${encode(token)}"
            val body = fetchString(url)
            val count = runCatching {
                val parsed = NetworkModule.json.parseToJsonElement(body)
                extractArray(parsed, "channels", "data", "items").size
            }.getOrDefault(0)
            secureStorage.saveIckxToken(token)
            cachedIckxChannels = null
            ickxEventsCache.clear()
            ickxProgramsCache.clear()
            database.logDiagnostic("ICKX", "Validated API token ($count USA EPG channels visible).")
            count
        }.onFailure { err ->
            database.logDiagnostic("ICKX", "Token validation failed: ${err.localizedMessage}", isError = true)
        }
    }

    /**
     * Fetches ICKX events filtered by optional ISO date (YYYY-MM-DD) and optional sport_name.
     */
    suspend fun fetchIckxEvents(
        dateIso: String? = null,
        sportName: String? = null
    ): List<Game> = withContext(Dispatchers.IO) {
        val token = secureStorage.getIckxToken()
        if (token.isBlank()) return@withContext emptyList()
        val key = "${dateIso.orEmpty()}_${sportName.orEmpty()}"
        val now = System.currentTimeMillis()
        ickxEventsCache[key]?.let { (ts, list) ->
            if (now - ts < EVENTS_CACHE_TTL_MS) return@withContext list
        }
        runCatching {
            val params = buildList {
                dateIso?.takeIf { it.isNotBlank() }?.let { add("date=${encode(it)}") }
                sportName?.takeIf { it.isNotBlank() }?.let { add("sport_name=${encode(it)}") }
                add("token=${encode(token)}")
            }.joinToString("&")
            val body = fetchString("$ICKX_BASE/events?$params")
            val root = NetworkModule.json.parseToJsonElement(body)
            val arr = extractArray(root, "events", "data", "items")
            parseIckxEvents(arr).also {
                ickxEventsCache[key] = now to it
            }
        }.onFailure { err ->
            database.logDiagnostic("ICKX", "Events fetch error: ${err.localizedMessage}", isError = true)
        }.getOrDefault(ickxEventsCache[key]?.second.orEmpty())
    }

    suspend fun fetchIckxLeagues(): List<String> = withContext(Dispatchers.IO) {
        val token = secureStorage.getIckxToken()
        if (token.isBlank()) return@withContext emptyList()
        runCatching {
            val body = fetchString("$ICKX_BASE/leagues?token=${encode(token)}")
            val root = NetworkModule.json.parseToJsonElement(body)
            extractArray(root, "leagues", "data", "items").mapNotNull { elem ->
                val obj = elem.asObj() ?: return@mapNotNull null
                obj.str("name") ?: obj.str("league_name") ?: obj.str("slug")
            }.distinct()
        }.getOrDefault(emptyList())
    }

    suspend fun fetchIckxEpgChannels(xmlSource: String? = "USA"): List<IckxEpgChannel> = withContext(Dispatchers.IO) {
        val token = secureStorage.getIckxToken()
        if (token.isBlank()) return@withContext emptyList()
        val now = System.currentTimeMillis()
        cachedIckxChannels?.let { (ts, list) ->
            if (now - ts < CHANNELS_CACHE_TTL_MS && list.isNotEmpty()) return@withContext list
        }
        runCatching {
            val query = buildString {
                if (!xmlSource.isNullOrBlank()) append("xml_source=${encode(xmlSource)}&")
                append("token=${encode(token)}")
            }
            val body = fetchString("$ICKX_BASE/epg/channels?$query")
            val root = NetworkModule.json.parseToJsonElement(body)
            extractArray(root, "channels", "data", "items").mapNotNull { elem ->
                val obj = elem.asObj() ?: return@mapNotNull null
                val bossId = obj.str("boss_id") ?: obj.str("channel_id") ?: obj.str("id") ?: return@mapNotNull null
                val name = obj.str("channel_name") ?: obj.str("display_name") ?: obj.str("name") ?: bossId
                IckxEpgChannel(bossId = bossId, name = name, xmlSource = obj.str("xml_source"))
            }.also {
                if (it.isNotEmpty()) cachedIckxChannels = now to it
            }
        }.onFailure { err ->
            database.logDiagnostic("ICKX", "EPG channels error: ${err.localizedMessage}", isError = true)
        }.getOrDefault(cachedIckxChannels?.second.orEmpty())
    }

    /**
     * Fetches ICKX EPG programs for a boss_id (e.g. "espn2.us") and persists them into SQLite
     * so Channels inline EPG, BroadcastMatcher, and Replays all benefit automatically.
     * Handles XMLTV timestamps like "20261212170000 +0000" as well as ISO-8601.
     */
    suspend fun fetchIckxPrograms(
        bossId: String,
        startIso: String? = null,
        endIso: String? = null
    ): List<EpgProgram> = withContext(Dispatchers.IO) {
        val token = secureStorage.getIckxToken()
        if (token.isBlank() || bossId.isBlank()) return@withContext emptyList()
        val key = "${bossId.lowercase()}_${startIso.orEmpty()}_${endIso.orEmpty()}"
        val now = System.currentTimeMillis()
        ickxProgramsCache[key]?.let { (ts, list) ->
            if (now - ts < PROGRAMS_CACHE_TTL_MS) return@withContext list
        }
        runCatching {
            val params = buildList {
                add("boss_id=${encode(bossId)}")
                startIso?.takeIf { it.isNotBlank() }?.let { add("start=${encode(it)}") }
                endIso?.takeIf { it.isNotBlank() }?.let { add("end=${encode(it)}") }
                add("token=${encode(token)}")
            }.joinToString("&")
            val body = fetchString("$ICKX_BASE/epg/programs?$params")
            val root = NetworkModule.json.parseToJsonElement(body)
            val arr = extractArray(root, "programs", "data", "items")
            parseIckxPrograms(bossId, arr).also { programs ->
                ickxProgramsCache[key] = now to programs
                if (programs.isNotEmpty()) {
                    val keepSince = now - 54 * 3600_000L
                    runCatching { database.insertEpgBatch("ickx", programs, keepSince) }
                }
            }
        }.onFailure { err ->
            database.logDiagnostic("ICKX", "EPG programs error ($bossId): ${err.localizedMessage}", isError = true)
        }.getOrDefault(ickxProgramsCache[key]?.second.orEmpty())
    }

    /**
     * Syncs ICKX EPG programs for the top broadcast networks seen in the current scoreboard
     * (capped tightly to keep requests fast and light).
     */
    suspend fun syncIckxProgramsForNetworks(networkNames: Collection<String>, dateIso: String) = withContext(Dispatchers.IO) {
        if (!hasIckxToken() || networkNames.isEmpty()) return@withContext
        val channels = fetchIckxEpgChannels("USA")
        if (channels.isEmpty()) return@withContext
        val startIso = "${dateIso}T00:00:00"
        val endIso = runCatching { LocalDate.parse(dateIso).plusDays(1).toString() + "T00:00:00" }.getOrNull()
            ?: return@withContext

        val targets = networkNames.asSequence()
            .map { it.trim().lowercase() }
            .filter { it.length >= 3 }
            .distinct()
            .mapNotNull { net ->
                channels.firstOrNull { ch ->
                    val b = ch.bossId.lowercase()
                    val n = ch.name.lowercase()
                    b.startsWith("$net.") || n == net || n.contains(net)
                }?.bossId
            }
            .distinct()
            .take(5)
            .toList()

        for (bossId in targets) {
            fetchIckxPrograms(bossId, startIso, endIso)
        }
    }

    // --- Boxerbook API v1 (Open read-only boxing schedule, fight times & results) ---

    suspend fun fetchBoxerbookSchedule(
        whenParam: String = "30d",
        country: String? = null
    ): List<Game> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        cachedBoxerbookSchedule?.let { (ts, list) ->
            if (now - ts < BOXERBOOK_CACHE_TTL_MS && list.isNotEmpty()) return@withContext list
        }
        runCatching {
            val params = buildList {
                add("when=${encode(whenParam)}")
                country?.takeIf { it.isNotBlank() }?.let { add("country=${encode(it)}") }
            }.joinToString("&")
            val body = fetchBoxerbookString("$BOXERBOOK_BASE/schedule?$params")
            val root = NetworkModule.json.parseToJsonElement(body)
            parseBoxerbookGames(root, isResults = false).also {
                cachedBoxerbookSchedule = now to it
            }
        }.onFailure { err ->
            database.logDiagnostic("Boxerbook", "Schedule fetch error: ${err.localizedMessage}", isError = true)
        }.getOrDefault(cachedBoxerbookSchedule?.second.orEmpty())
    }

    suspend fun fetchBoxerbookResults(
        days: Int = 2,
        country: String? = null
    ): List<Game> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        cachedBoxerbookResults?.let { (ts, list) ->
            if (now - ts < BOXERBOOK_CACHE_TTL_MS && list.isNotEmpty()) return@withContext list
        }
        runCatching {
            val params = buildList {
                add("days=${days.coerceIn(1, 14)}")
                country?.takeIf { it.isNotBlank() }?.let { add("country=${encode(it)}") }
            }.joinToString("&")
            val body = fetchBoxerbookString("$BOXERBOOK_BASE/results?$params")
            val root = NetworkModule.json.parseToJsonElement(body)
            parseBoxerbookGames(root, isResults = true).also {
                cachedBoxerbookResults = now to it
            }
        }.onFailure { err ->
            database.logDiagnostic("Boxerbook", "Results fetch error: ${err.localizedMessage}", isError = true)
        }.getOrDefault(cachedBoxerbookResults?.second.orEmpty())
    }

    suspend fun searchBoxerbookBoxers(query: String): List<String> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2) return@withContext emptyList()
        runCatching {
            val body = fetchBoxerbookString("$BOXERBOOK_BASE/boxers/search?q=${encode(q)}")
            val root = NetworkModule.json.parseToJsonElement(body)
            extractArray(root, "boxers", "results", "data", "items").mapNotNull { elem ->
                elem.asObj()?.let { it.str("name") ?: it.str("full_name") }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun validateBoxerbookApiKey(rawKeyOrUrl: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val key = CredentialRedactor.extractIckxToken(rawKeyOrUrl)
            // Public Boxerbook list endpoints work with no key; saving an optional key enables ID lookups
            val body = fetchBoxerbookString("$BOXERBOOK_BASE/schedule?when=weekend", overrideKey = key.ifBlank { null })
            val count = runCatching {
                extractArray(NetworkModule.json.parseToJsonElement(body), "events", "bouts", "schedule", "data", "items").size
            }.getOrDefault(0)
            if (key.isNotBlank()) {
                secureStorage.saveBoxerbookApiKey(key)
                database.logDiagnostic("Boxerbook", "Connected with API key ($count weekend events).")
                "Connected ($count weekend events)"
            } else {
                database.logDiagnostic("Boxerbook", "Open tier reachable ($count weekend events).")
                "Open API active ($count weekend events)"
            }
        }.onFailure { err ->
            database.logDiagnostic("Boxerbook", "Check failed: ${err.localizedMessage}", isError = true)
        }
    }

    // --- Jolpica F1 Driver Standings ---

    suspend fun fetchF1DriverStandings(): List<F1DriverStanding> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        cachedF1Standings?.let { (ts, list) ->
            if (now - ts < 6 * 3600_000L && list.isNotEmpty()) return@withContext list
        }
        runCatching {
            val body = fetchString("https://api.jolpi.ca/ergast/f1/current/driverStandings.json")
            val root = NetworkModule.json.parseToJsonElement(body).asObj() ?: return@runCatching emptyList()
            val lists = root["MRData"].asObj()
                ?.get("StandingsTable").asObj()
                ?.get("StandingsLists").asArr()
                ?: return@runCatching emptyList()
            val standings = lists.firstOrNull().asObj()
                ?.get("DriverStandings").asArr()
                ?: return@runCatching emptyList()

            standings.mapNotNull { elem ->
                val obj = elem.asObj() ?: return@mapNotNull null
                val driver = obj["Driver"].asObj() ?: return@mapNotNull null
                val constructor = obj["Constructors"].asArr()?.firstOrNull().asObj()
                val first = driver.str("givenName").orEmpty()
                val last = driver.str("familyName").orEmpty()
                F1DriverStanding(
                    position = obj.str("position")?.toIntOrNull() ?: 0,
                    code = driver.str("code") ?: last.take(3).uppercase(),
                    driverName = "$first $last".trim(),
                    constructorName = constructor?.str("name").orEmpty(),
                    points = obj.str("points") ?: "0",
                    wins = obj.str("wins")?.toIntOrNull() ?: 0
                )
            }.also {
                cachedF1Standings = now to it
            }
        }.onFailure { err ->
            database.logDiagnostic("Jolpica F1", "Standings error: ${err.localizedMessage}", isError = true)
        }.getOrDefault(cachedF1Standings?.second.orEmpty())
    }

    // --- TheSportsDB API Validation & Cached Lookup ---

    suspend fun validateTheSportsDbApiKey(rawKey: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val key = rawKey.trim().ifBlank { "3" }
            val body = fetchString("https://www.thesportsdb.com/api/v1/json/$key/all_leagues.php")
            val root = NetworkModule.json.parseToJsonElement(body).asObj()
            val count = root?.get("leagues").asArr()?.size ?: 0
            require(count > 0) { "TheSportsDB returned no leagues for this key." }
            secureStorage.saveTheSportsDbApiKey(key)
            database.logDiagnostic("TheSportsDB", "Validated API key ($count leagues).")
            if (key == "3") "Free public tier (key 3)" else "Connected ($count leagues)"
        }.onFailure { err ->
            database.logDiagnostic("TheSportsDB", "Key validation failed: ${err.localizedMessage}", isError = true)
        }
    }

    suspend fun lookupBroadcastsFromTheSportsDb(eventName: String): List<String> = withContext(Dispatchers.IO) {
        val key = secureStorage.getTheSportsDbApiKey().ifBlank { "3" }
        if (eventName.isBlank()) return@withContext emptyList()
        val cacheKey = eventName.lowercase().trim()
        val now = System.currentTimeMillis()
        tsdbBroadcastCache[cacheKey]?.let { (ts, list) ->
            if (now - ts < 30 * 60_000L) return@withContext list
        }
        runCatching {
            val url = "https://www.thesportsdb.com/api/v1/json/$key/searchevents.php?e=${encode(eventName)}"
            val body = fetchString(url)
            val root = NetworkModule.json.parseToJsonElement(body).asObj()
            val events = root?.get("event").asArr() ?: return@runCatching emptyList()
            events.mapNotNull { elem ->
                elem.asObj()?.str("strTVStation")
            }.flatMap { raw ->
                raw.split(",", "/", "|").map { it.trim() }
            }.filter { it.isNotBlank() }.distinct().also {
                tsdbBroadcastCache[cacheKey] = now to it
            }
        }.getOrDefault(emptyList())
    }

    // --- Networking ---

    private fun fetchBoxerbookString(url: String, overrideKey: String? = null): String {
        val key = overrideKey ?: secureStorage.getBoxerbookApiKey().takeIf { it.isNotBlank() }
        val builder = Request.Builder().url(url)
        if (!key.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $key")
        }
        return NetworkModule.okHttpClient.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            response.body?.string() ?: throw IllegalStateException("Empty body")
        }
    }

    private fun fetchString(url: String): String {
        val request = Request.Builder().url(url).build()
        return NetworkModule.okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IllegalStateException("HTTP ${response.code}")
            response.body?.string() ?: throw IllegalStateException("Empty body")
        }
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, Charsets.UTF_8.name())

    companion object {
        const val ICKX_BASE = "https://data-api.ickx.st"
        const val BOXERBOOK_BASE = "https://boxerbook.com/v1"

        private const val EVENTS_CACHE_TTL_MS = 10 * 60_000L
        private const val CHANNELS_CACHE_TTL_MS = 6 * 3600_000L
        private const val PROGRAMS_CACHE_TTL_MS = 15 * 60_000L
        private const val BOXERBOOK_CACHE_TTL_MS = 15 * 60_000L

        private val XMLTV_WITH_OFFSET = DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z", Locale.US)
        private val XMLTV_NO_SPACE_OFFSET = DateTimeFormatter.ofPattern("yyyyMMddHHmmssZ", Locale.US)
        private val XMLTV_PLAIN = DateTimeFormatter.ofPattern("yyyyMMddHHmmss", Locale.US)

        /**
         * Parses XMLTV timestamps ("20261212170000 +0000"), ISO-8601 instants,
         * local datetimes, or date-only strings into UTC epoch millis.
         */
        fun parseFlexibleTimestampMillis(raw: String?): Long? {
            val s = raw?.trim()?.takeIf { it.isNotEmpty() && it != "null" } ?: return null
            // Fast path: XMLTV format returned by ICKX (e.g. "20261212170000 +0000")
            if (s.length >= 14 && s.take(14).all { it.isDigit() }) {
                runCatching { return ZonedDateTime.parse(s, XMLTV_WITH_OFFSET).toInstant().toEpochMilli() }
                runCatching { return ZonedDateTime.parse(s, XMLTV_NO_SPACE_OFFSET).toInstant().toEpochMilli() }
                runCatching { return LocalDateTime.parse(s.take(14), XMLTV_PLAIN).toInstant(ZoneOffset.UTC).toEpochMilli() }
            }
            // ISO-8601 instant with offset/Z
            runCatching { return Instant.parse(s).toEpochMilli() }
            runCatching { return ZonedDateTime.parse(s).toInstant().toEpochMilli() }
            runCatching { return LocalDateTime.parse(s).toInstant(ZoneOffset.UTC).toEpochMilli() }
            runCatching { return LocalDate.parse(s.take(10)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
            return null
        }

        internal fun parseIckxEvents(arr: JsonArray): List<Game> {
            return arr.mapNotNull { elem ->
                val obj = elem.asObj() ?: return@mapNotNull null
                val id = obj.str("id") ?: obj.str("event_id") ?: return@mapNotNull null
                val title = obj.str("name") ?: obj.str("title") ?: obj.str("event_name") ?: return@mapNotNull null
                val sportRaw = (obj.str("sport_name") ?: obj.str("sport") ?: obj.str("league_name") ?: obj.str("league") ?: "").lowercase()
                val leagueRaw = (obj.str("league_name") ?: obj.str("league") ?: "").lowercase()
                val league = mapIckxLeague(sportRaw, leagueRaw) ?: return@mapNotNull null

                val startIso = obj.str("start_time") ?: obj.str("startTime") ?: obj.str("event_date") ?: obj.str("date")
                val epoch = parseFlexibleTimestampMillis(startIso)
                val homeName = obj.str("home_team") ?: obj.str("home") ?: title.substringAfter(" vs ", title.substringAfter(" @ ", title))
                val awayName = obj.str("away_team") ?: obj.str("away") ?: title.substringBefore(" vs ", title.substringBefore(" @ ", title))

                val broadcasts = buildList {
                    listOf("broadcasts", "channels", "tv_channels", "broadcasters").forEach { key ->
                        val field = obj[key]
                        when (field) {
                            is JsonArray -> field.forEach { b ->
                                (b as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
                                b.asObj()?.let { bo ->
                                    (bo.str("name") ?: bo.str("channel_name") ?: bo.str("short_name"))?.let(::add)
                                }
                            }
                            is JsonPrimitive -> field.contentOrNull?.split(",", "|", "/")
                                ?.map { it.trim() }?.filter { it.isNotEmpty() }?.forEach(::add)
                            else -> Unit
                        }
                    }
                    obj.str("network")?.let(::add)
                    obj.str("channel")?.let(::add)
                }.distinctBy { it.lowercase() }

                val rawState = obj.str("state") ?: obj.str("status")
                Game(
                    id = "ickx_$id",
                    league = league,
                    leagueSubtitle = obj.str("league_name") ?: league.label,
                    state = GameState.fromEspn(rawState),
                    statusDetail = obj.str("status") ?: "Scheduled",
                    shortDetail = obj.str("short_status") ?: obj.str("status") ?: "Scheduled",
                    startTimeIso = startIso,
                    startEpochMillis = epoch,
                    awayTeam = TeamInfo(awayName.lowercase(), awayName.take(3).uppercase(), awayName, awayName, obj.str("away_logo"), null, null, obj.str("away_score") ?: "0", null, false),
                    homeTeam = TeamInfo(homeName.lowercase(), homeName.take(3).uppercase(), homeName, homeName, obj.str("home_logo"), null, null, obj.str("home_score") ?: "0", null, true),
                    broadcasts = broadcasts,
                    venue = obj.str("venue"),
                    sourceProvider = "ICKX",
                    isPpv = title.contains("PPV", ignoreCase = true) || league.isCombat,
                    eventTitle = title
                )
            }
        }

        internal fun parseIckxPrograms(bossId: String, arr: JsonArray): List<EpgProgram> {
            return arr.mapNotNull { elem ->
                val obj = elem.asObj() ?: return@mapNotNull null
                val title = obj.str("program_title") ?: obj.str("title") ?: obj.str("name") ?: return@mapNotNull null
                val startRaw = obj.str("program_start") ?: obj.str("start") ?: obj.str("start_time")
                val endRaw = obj.str("program_end") ?: obj.str("end") ?: obj.str("stop") ?: obj.str("end_time")
                val startMs = parseFlexibleTimestampMillis(startRaw) ?: return@mapNotNull null
                val endMs = parseFlexibleTimestampMillis(endRaw) ?: (startMs + 2 * 3600_000L)
                EpgProgram(
                    channelTvgId = bossId.lowercase(),
                    title = title,
                    description = obj.str("program_desc") ?: obj.str("description") ?: obj.str("desc"),
                    startEpochMillis = startMs,
                    endEpochMillis = endMs,
                    sourcePlaylistId = "ickx",
                    isLiveFlag = title.contains("live", ignoreCase = true)
                )
            }
        }

        internal fun parseBoxerbookGames(root: JsonElement, isResults: Boolean): List<Game> {
            val arr = extractArray(root, "events", "results", "bouts", "schedule", "data", "items")
            return arr.mapNotNull { elem ->
                val obj = elem.asObj() ?: return@mapNotNull null
                val id = obj.str("id") ?: obj.str("event_id") ?: obj.str("bout_id")
                    ?: (obj.str("title") ?: obj.str("name") ?: return@mapNotNull null).hashCode().toString()
                val title = obj.str("title") ?: obj.str("name") ?: obj.str("event_name")
                val startRaw = obj.str("start_time") ?: obj.str("starts_at") ?: obj.str("start_utc")
                    ?: obj.str("date") ?: obj.str("event_date")
                val epoch = parseFlexibleTimestampMillis(startRaw)
                val venue = obj.str("venue") ?: obj.str("location") ?: obj.str("city")

                // Extract where_to_watch broadcast/streaming networks
                val broadcasts = buildList {
                    listOf("where_to_watch", "broadcasts", "broadcasters", "tv", "networks").forEach { key ->
                        when (val f = obj[key]) {
                            is JsonArray -> f.forEach { b ->
                                (b as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
                                b.asObj()?.let { bo ->
                                    (bo.str("name") ?: bo.str("network") ?: bo.str("channel") ?: bo.str("platform"))?.let(::add)
                                }
                            }
                            is JsonPrimitive -> f.contentOrNull?.split(",", "/", "|")
                                ?.map { it.trim() }?.filter { it.isNotEmpty() }?.forEach(::add)
                            else -> Unit
                        }
                    }
                }.distinctBy { it.lowercase() }

                // Parse nested bouts[] if this is a card/event object
                val boutsArr = obj["bouts"].asArr().orEmpty()
                val parsedBouts = boutsArr.mapIndexedNotNull { idx, bElem ->
                    val bo = bElem.asObj() ?: return@mapIndexedNotNull null
                    val red = bo.str("fighter_a") ?: bo.str("boxer_a") ?: bo.str("home_name")
                        ?: bo["red"].asObj()?.str("name") ?: bo["boxer_a"].asObj()?.str("name") ?: bo.str("red_corner") ?: return@mapIndexedNotNull null
                    val blue = bo.str("fighter_b") ?: bo.str("boxer_b") ?: bo.str("away_name")
                        ?: bo["blue"].asObj()?.str("name") ?: bo["boxer_b"].asObj()?.str("name") ?: bo.str("blue_corner") ?: return@mapIndexedNotNull null
                    BoutInfo(
                        id = bo.str("id") ?: "${id}_$idx",
                        redCorner = red,
                        blueCorner = blue,
                        redRecord = bo.str("fighter_a_record") ?: bo["boxer_a"].asObj()?.str("record"),
                        blueRecord = bo.str("fighter_b_record") ?: bo["boxer_b"].asObj()?.str("record"),
                        weightClass = bo.str("division") ?: bo.str("weight_class"),
                        scheduledRounds = bo.str("rounds")?.toIntOrNull(),
                        isTitleFight = bo.str("title_fight") == "true" || !bo.str("titles").isNullOrBlank(),
                        cardSegment = if (idx == 0) "Main Event" else "Undercard",
                        isEstimatedTime = idx > 0,
                        result = if (isResults) (bo.str("method") ?: bo.str("result")) else null
                    )
                }

                // Determine fighter A vs B display names (handles flat bout objects too!)
                val mainBout = parsedBouts.firstOrNull()
                val redName = mainBout?.redCorner
                    ?: obj.str("fighter_a") ?: obj.str("boxer_a") ?: obj["boxer_a"].asObj()?.str("name")
                    ?: title?.substringBefore(" vs ", title.substringBefore(" v ", title)) ?: "TBD"
                val blueName = mainBout?.blueCorner
                    ?: obj.str("fighter_b") ?: obj.str("boxer_b") ?: obj["boxer_b"].asObj()?.str("name")
                    ?: title?.substringAfter(" vs ", title.substringAfter(" v ", "TBD")) ?: "TBD"
                val displayTitle = title?.takeIf { it.isNotBlank() } ?: "$redName vs $blueName"
                val statusLabel = if (isResults) (obj.str("method") ?: obj.str("result") ?: "Final") else "Scheduled"

                Game(
                    id = "boxerbook_$id",
                    league = League.BOXING,
                    leagueSubtitle = obj.str("division") ?: "Boxing",
                    state = if (isResults) GameState.POST else GameState.PRE,
                    statusDetail = statusLabel,
                    shortDetail = statusLabel,
                    startTimeIso = startRaw,
                    startEpochMillis = epoch,
                    awayTeam = TeamInfo(blueName.lowercase(), blueName.take(3).uppercase(), blueName, blueName, null, null, null, "0", mainBout?.blueRecord, false),
                    homeTeam = TeamInfo(redName.lowercase(), redName.take(3).uppercase(), redName, redName, null, null, null, "0", mainBout?.redRecord, true),
                    broadcasts = broadcasts,
                    venue = venue,
                    sourceProvider = "Boxerbook",
                    isPpv = displayTitle.contains("PPV", ignoreCase = true) || mainBout?.isTitleFight == true,
                    eventTitle = displayTitle,
                    bouts = parsedBouts
                )
            }
        }

        private fun mapIckxLeague(sport: String, league: String): League? = when {
            league.contains("premier league") || league.contains("epl") -> League.EPL
            league.contains("la liga") -> League.LALIGA
            league.contains("liga mx") -> League.LIGAMX
            league.contains("mls") -> League.MLS
            league.contains("bundesliga") -> League.BUNDESLIGA
            league.contains("serie a") -> League.SERIEA
            league.contains("ligue 1") -> League.LIGUE1
            league.contains("championship") -> League.EFL_CHAMP
            league.contains("champions league") || league.contains("ucl") -> League.UCL
            league.contains("europa") -> League.UEL
            sport.contains("ufc") || sport.contains("mma") || league.contains("ufc") -> League.UFC
            sport.contains("box") || league.contains("box") -> League.BOXING
            sport.contains("f1") || sport.contains("formula") -> League.F1
            sport.contains("nba") || league.contains("nba") -> League.NBA
            sport.contains("nfl") || league.contains("nfl") -> League.NFL
            sport.contains("mlb") || league.contains("mlb") -> League.MLB
            sport.contains("nhl") || league.contains("nhl") -> League.NHL
            sport.contains("tennis") -> League.ATP
            sport.contains("golf") -> League.PGA
            else -> null
        }

        private fun extractArray(root: JsonElement, vararg keys: String): JsonArray {
            if (root is JsonArray) return root
            val obj = root as? JsonObject ?: return JsonArray(emptyList())
            for (k in keys) {
                val arr = obj[k] as? JsonArray
                if (arr != null) return arr
            }
            return JsonArray(emptyList())
        }

        private fun JsonElement?.asObj(): JsonObject? = this as? JsonObject
        private fun JsonElement?.asArr(): JsonArray? = this as? JsonArray
        private fun JsonObject.str(key: String): String? =
            (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }
    }
}

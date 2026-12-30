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
 * - ICKX Sports API (https://data-api.ickx.st) — user-supplied token stored encrypted in SecureStorage (NEVER hardcoded!)
 * - Boxerbook API v1 (https://boxerbook.com/v1) — open read-only boxing schedules, fight times, results & where_to_watch
 * - Jolpica F1 (Ergast replacement) — live Formula 1 driver standings
 * - TheSportsDB (optional) — supplementary broadcast network enrichment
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
    private val tsdbArtworkMemCache = ConcurrentHashMap<String, String>()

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
            val key = rawKey.trim().ifBlank { DEFAULT_TSDB_KEY }
            val body = fetchString("https://www.thesportsdb.com/api/v1/json/$key/all_leagues.php")
            val root = NetworkModule.json.parseToJsonElement(body).asObj()
            val count = root?.get("leagues").asArr()?.size ?: 0
            require(count > 0) { "TheSportsDB returned no leagues for this key." }
            secureStorage.saveTheSportsDbApiKey(key)
            database.logDiagnostic("TheSportsDB", "Validated API key ($count leagues).")
            if (key == DEFAULT_TSDB_KEY) "Free public tier (key $DEFAULT_TSDB_KEY)" else "Connected ($count leagues)"
        }.onFailure { err ->
            database.logDiagnostic("TheSportsDB", "Key validation failed: ${err.localizedMessage}", isError = true)
        }
    }

    private fun resolveTheSportsDbKey(): String {
        val saved = secureStorage.getTheSportsDbApiKey().trim()
        // Key "3" was permanently disabled by TheSportsDB; transparently migrate to "123"
        return if (saved.isBlank() || saved == "3") DEFAULT_TSDB_KEY else saved
    }

    suspend fun lookupBroadcastsFromTheSportsDb(eventName: String): List<String> = withContext(Dispatchers.IO) {
        val key = resolveTheSportsDbKey()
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

    /**
     * Fetches a widescreen matchup/stadium backdrop URL from TheSportsDB (cached in memory + SQLite).
     * Priority: Event strThumb / strBanner → Venue strFanart1 / strThumb → Home Team strFanart1 / strBanner.
     * Caches venues/teams for 30 days and events for 24 hours so free-tier calls stay tiny.
     */
    suspend fun fetchEventBackdropUrl(game: Game): String? = withContext(Dispatchers.IO) {
        val homeName = game.homeTeam.displayName.trim()
        val awayName = game.awayTeam.displayName.trim()
        if (homeName.isBlank() || homeName.equals("TBD", ignoreCase = true) || game.league == League.F1) {
            return@withContext null
        }

        val eventCacheKey = "event:${game.compositeKey}"
        tsdbArtworkMemCache[eventCacheKey]?.let { return@withContext it.ifBlank { null } }
        database.getCachedArtworkUrl(eventCacheKey, ARTWORK_EVENT_TTL_MS)?.let { cached ->
            tsdbArtworkMemCache[eventCacheKey] = cached
            return@withContext cached.ifBlank { null }
        }

        val key = resolveTheSportsDbKey()
        val venueCacheKey = "team_venue:${homeName.lowercase()}"

        // 1. Try exact matchup artwork first (e.g. "Manchester United vs Arsenal")
        var resolvedUrl: String? = null
        var venueIdFromEvent: String? = null
        if (!awayName.equals("TBD", ignoreCase = true) && awayName.isNotBlank()) {
            runCatching {
                val query = "${homeName}_vs_${awayName}".replace(' ', '_')
                val body = fetchString("https://www.thesportsdb.com/api/v1/json/$key/searchevents.php?e=${encode(query)}")
                val parsed = parseEventArtworkJson(body)
                resolvedUrl = parsed.imageUrl
                venueIdFromEvent = parsed.venueId
            }
        }

        // 2. Fallback to cached Home Team Venue / Stadium photo (30-day TTL!)
        if (resolvedUrl.isNullOrBlank()) {
            val cachedVenueUrl = database.getCachedArtworkUrl(venueCacheKey, ARTWORK_VENUE_TTL_MS)
            if (cachedVenueUrl != null) {
                resolvedUrl = cachedVenueUrl.ifBlank { null }
            } else {
                var venueId = venueIdFromEvent
                var teamFanart: String? = null
                runCatching {
                    val body = fetchString("https://www.thesportsdb.com/api/v1/json/$key/searchteams.php?t=${encode(homeName)}")
                    val parsed = parseTeamArtworkJson(body)
                    if (venueId.isNullOrBlank()) venueId = parsed.venueId
                    teamFanart = parsed.fanartUrl
                }
                val stadiumPhoto = if (!venueId.isNullOrBlank()) {
                    runCatching {
                        val vKey = "venue:$venueId"
                        database.getCachedArtworkUrl(vKey, ARTWORK_VENUE_TTL_MS)?.ifBlank { null }
                            ?: run {
                                val vBody = fetchString("https://www.thesportsdb.com/api/v1/json/$key/lookupvenue.php?id=${encode(venueId!!)}")
                                val vUrl = parseVenuePhotoJson(vBody).orEmpty()
                                database.upsertArtworkUrl(vKey, vUrl)
                                vUrl.ifBlank { null }
                            }
                    }.getOrNull()
                } else null

                val bestFallback = stadiumPhoto ?: teamFanart.orEmpty()
                database.upsertArtworkUrl(venueCacheKey, bestFallback)
                resolvedUrl = bestFallback.ifBlank { null }
            }
        }

        val finalValue = resolvedUrl.orEmpty()
        tsdbArtworkMemCache[eventCacheKey] = finalValue
        database.upsertArtworkUrl(eventCacheKey, finalValue)
        finalValue.ifBlank { null }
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
        const val DEFAULT_TSDB_KEY = "123"

        private const val EVENTS_CACHE_TTL_MS = 10 * 60_000L
        private const val CHANNELS_CACHE_TTL_MS = 6 * 3600_000L
        private const val PROGRAMS_CACHE_TTL_MS = 15 * 60_000L
        private const val BOXERBOOK_CACHE_TTL_MS = 15 * 60_000L
        private const val ARTWORK_EVENT_TTL_MS = 24 * 3600_000L
        private const val ARTWORK_VENUE_TTL_MS = 30L * 24 * 3600_000L

        internal data class ParsedEventArtwork(val imageUrl: String?, val venueId: String?)
        internal data class ParsedTeamArtwork(val fanartUrl: String?, val venueId: String?)

        internal fun parseEventArtworkJson(json: String): ParsedEventArtwork {
            val obj = runCatching { NetworkModule.json.parseToJsonElement(json).asObj() }.getOrNull()
                ?: return ParsedEventArtwork(null, null)
            val first = obj["event"].asArr()?.firstOrNull()?.asObj()
                ?: return ParsedEventArtwork(null, null)
            val img = first.str("strThumb")
                ?.takeIf { it.isNotBlank() }
                ?: first.str("strBanner")?.takeIf { it.isNotBlank() }
            val venueId = first.str("idVenue")?.takeIf { it.isNotBlank() && it != "0" }
            return ParsedEventArtwork(imageUrl = img, venueId = venueId)
        }

        internal fun parseTeamArtworkJson(json: String): ParsedTeamArtwork {
            val obj = runCatching { NetworkModule.json.parseToJsonElement(json).asObj() }.getOrNull()
                ?: return ParsedTeamArtwork(null, null)
            val first = obj["teams"].asArr()?.firstOrNull()?.asObj()
                ?: return ParsedTeamArtwork(null, null)
            val img = first.str("strFanart1")?.takeIf { it.isNotBlank() }
                ?: first.str("strBanner")?.takeIf { it.isNotBlank() }
                ?: first.str("strFanart2")?.takeIf { it.isNotBlank() }
            val venueId = first.str("idVenue")?.takeIf { it.isNotBlank() && it != "0" }
            return ParsedTeamArtwork(fanartUrl = img, venueId = venueId)
        }

        internal fun parseVenuePhotoJson(json: String): String? {
            val obj = runCatching { NetworkModule.json.parseToJsonElement(json).asObj() }.getOrNull() ?: return null
            val first = obj["venues"].asArr()?.firstOrNull()?.asObj() ?: return null
            return first.str("strFanart1")?.takeIf { it.isNotBlank() }
                ?: first.str("strThumb")?.takeIf { it.isNotBlank() }
                ?: first.str("strFanart2")?.takeIf { it.isNotBlank() }
        }

        private val XMLTV_WITH_OFFSET = DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z", Locale.US)
        private val XMLTV_NO_SPACE_OFFSET = DateTimeFormatter.ofPattern("yyyyMMddHHmmssZ", Locale.US)
        private val XMLTV_PLAIN = DateTimeFormatter.ofPattern("yyyyMMddHHmmss", Locale.US)

        /**
         * Parses XMLTV timestamps ("20261212170000 +0000"), ISO-8601 instants (including
         * minute-precision like "2027-01-10T03:00Z"), local datetimes, or date-only strings.
         */
        fun parseFlexibleTimestampMillis(raw: String?): Long? {
            val s = raw?.trim()?.takeIf { it.isNotEmpty() && it != "null" } ?: return null
            // Fast path: XMLTV format returned by ICKX (e.g. "20261212170000 +0000")
            if (s.length >= 14 && s.take(14).all { it.isDigit() }) {
                runCatching { return ZonedDateTime.parse(s, XMLTV_WITH_OFFSET).toInstant().toEpochMilli() }
                runCatching { return ZonedDateTime.parse(s, XMLTV_NO_SPACE_OFFSET).toInstant().toEpochMilli() }
                runCatching { return LocalDateTime.parse(s.take(14), XMLTV_PLAIN).toInstant(ZoneOffset.UTC).toEpochMilli() }
            }
            // Normalize minute-precision UTC timestamps (e.g. Boxerbook "2027-01-10T03:00Z") for API 26-33
            val normalizedIso = normalizeIsoTimestamp(s)
            // ISO-8601 instant with offset/Z
            runCatching { return Instant.parse(normalizedIso).toEpochMilli() }
            runCatching { return ZonedDateTime.parse(normalizedIso).toInstant().toEpochMilli() }
            runCatching { return LocalDateTime.parse(normalizedIso).toInstant(ZoneOffset.UTC).toEpochMilli() }
            runCatching { return LocalDate.parse(s.take(10)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
            return null
        }

        private fun normalizeIsoTimestamp(raw: String): String {
            var s = raw.trim()
            if (s.length == 16 && s[10] == ' ' && s[13] == ':') {
                s = s.replace(' ', 'T') + ":00Z"
            } else if (s.contains('T') && s.endsWith("Z") && s.count { it == ':' } == 1) {
                s = s.dropLast(1) + ":00Z"
            }
            return s
        }

        private fun isDateOnlyString(raw: String?): Boolean {
            val s = raw?.trim() ?: return false
            return s.length == 10 && s[4] == '-' && s[7] == '-' && s.take(4).all { it.isDigit() }
        }

        private fun splitVersusTitle(title: String?): Pair<String, String>? {
            val clean = title?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            val delimiters = listOf(" vs. ", " vs ", " VS. ", " VS ", " v. ", " v ", " @ ", " – ", " - ")
            for (d in delimiters) {
                val idx = clean.indexOf(d)
                if (idx > 0 && idx + d.length < clean.length) {
                    val left = clean.substring(0, idx).trim()
                    val right = clean.substring(idx + d.length).trim()
                    if (left.isNotEmpty() && right.isNotEmpty()) return left to right
                }
            }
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

                val rawDate = obj.str("event_date") ?: obj.str("date")
                val rawTime = obj.str("time") ?: obj.str("event_time") ?: obj.str("start_time_only")
                val rawStart = obj.str("start_time") ?: obj.str("startTime") ?: obj.str("start_utc")
                    ?: obj.str("commence_time") ?: obj.str("kickoff") ?: obj.str("start")
                    ?: obj.str("datetime")
                    ?: if (!rawDate.isNullOrBlank() && !rawTime.isNullOrBlank()) "${rawDate}T$rawTime" else rawDate
                val isDateOnly = isDateOnlyString(rawStart)
                val epoch = if (isDateOnly) {
                    null
                } else {
                    rawStart?.toLongOrNull()?.let { num ->
                        if (num > 1_000_000_000_000L) num else if (num > 1_000_000_000L) num * 1000L else null
                    } ?: parseFlexibleTimestampMillis(rawStart)
                }

                val competitors = obj["competitors"].asArr() ?: obj["fighters"].asArr()
                val parsedPair = splitVersusTitle(title)
                val homeName = extractNestedName(obj, "home_team", "home", "fighter_b", "boxer_b", "b")
                    ?: competitors?.getOrNull(1).asObj()?.let { it.str("name") ?: it.str("display_name") }
                    ?: parsedPair?.second
                    ?: title
                val awayName = extractNestedName(obj, "away_team", "away", "fighter_a", "boxer_a", "a")
                    ?: competitors?.getOrNull(0).asObj()?.let { it.str("name") ?: it.str("display_name") }
                    ?: parsedPair?.first
                    ?: title
                val awayLogo = obj.str("away_logo") ?: obj.str("awayLogo") ?: obj.str("away_team_logo")
                    ?: obj["away_team"].asObj()?.str("logo") ?: obj["away"].asObj()?.str("logo")
                val homeLogo = obj.str("home_logo") ?: obj.str("homeLogo") ?: obj.str("home_team_logo")
                    ?: obj["home_team"].asObj()?.str("logo") ?: obj["home"].asObj()?.str("logo")

                val broadcasts = buildList {
                    listOf("broadcasts", "channels", "tv_channels", "broadcasters", "where_to_watch").forEach { key ->
                        val field = obj[key]
                        when (field) {
                            is JsonArray -> field.forEach { b ->
                                (b as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.let(::add)
                                b.asObj()?.let { bo ->
                                    (bo.str("platform") ?: bo.str("name") ?: bo.str("channel_name") ?: bo.str("short_name") ?: bo.str("network"))?.let(::add)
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
                val cleanStatus = obj.str("status")?.trim()?.takeUnless {
                    it.equals("NS", ignoreCase = true) || it.equals("NOT STARTED", ignoreCase = true) || it.equals("TBD", ignoreCase = true)
                }
                val cleanShort = obj.str("short_status")?.trim()?.takeUnless {
                    it.equals("NS", ignoreCase = true) || it.equals("NOT STARTED", ignoreCase = true) || it.equals("TBD", ignoreCase = true)
                }
                Game(
                    id = "ickx_$id",
                    league = league,
                    leagueSubtitle = obj.str("league_name") ?: league.label,
                    state = GameState.fromEspn(rawState),
                    statusDetail = cleanStatus ?: if (epoch == null) "Time TBA" else "Scheduled",
                    shortDetail = cleanShort ?: cleanStatus ?: if (epoch == null) "TBA" else "Scheduled",
                    startTimeIso = rawStart,
                    startEpochMillis = epoch,
                    awayTeam = TeamInfo(awayName.lowercase(), awayName.take(3).uppercase(), awayName, awayName, awayLogo, null, null, obj.str("away_score") ?: "0", null, false),
                    homeTeam = TeamInfo(homeName.lowercase(), homeName.take(3).uppercase(), homeName, homeName, homeLogo, null, null, obj.str("home_score") ?: "0", null, true),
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

        /**
         * Parses live Boxerbook API v1 responses:
         * - GET /v1/schedule -> { "events": [ { id, date, start_utc?, venue, city, country, broadcasts: [{platform, region}], bouts: [{ id, date, start_utc?, a: {name, record}, b: {name, record}, display: ["b","a"], division, scheduled_rounds, title_text, market? }] } ] }
         * - GET /v1/results  -> { "bouts":  [ { id, event_id, date, a: {name, record}, b: {name, record}, display, winner, method, round, time, division, title_text } ] }
         * Also remains backward compatible with legacy fighter_a/fighter_b fixtures.
         */
        internal fun parseBoxerbookGames(root: JsonElement, isResults: Boolean): List<Game> {
            val rootObj = root.asObj()
            // Live Boxerbook /v1/results returns flat bouts[] linked by event_id — group them by fight card!
            val rootResultsBouts = rootObj?.get("bouts").asArr()
            if (isResults && rootObj?.get("events").asArr() == null && rootResultsBouts != null) {
                return groupBoxerbookResultBouts(rootResultsBouts.mapNotNull { it.asObj() })
            }

            val arr = extractArray(root, "events", "results", "bouts", "schedule", "data", "items")
            return arr.mapNotNull { elem ->
                val obj = elem.asObj() ?: return@mapNotNull null
                val rawEventId = obj.str("id") ?: obj.str("event_id") ?: obj.str("bout_id")
                    ?: (obj.str("title") ?: obj.str("name") ?: obj.str("date") ?: return@mapNotNull null).hashCode().toString()
                val cardTitle = obj.str("title") ?: obj.str("name") ?: obj.str("event_name")
                val cardDate = obj.str("date") ?: obj.str("event_date")
                val cardStartUtc = obj.str("start_utc") ?: obj.str("start_time") ?: obj.str("starts_at")
                val venue = formatBoxerbookVenue(obj)
                val broadcasts = extractBoxerbookBroadcasts(obj)

                // Parse nested bouts[] preserving richer metadata to pick the real Main Event
                val boutsArr = obj["bouts"].asArr().orEmpty()
                data class ParsedBoutCandidate(
                    val bout: BoutInfo,
                    val startUtc: String?,
                    val hasMarket: Boolean,
                    val hasBothRecords: Boolean,
                    val rawDivision: String?,
                    val origIndex: Int
                )

                val candidates = boutsArr.mapIndexedNotNull { idx, bElem ->
                    val bo = bElem.asObj() ?: return@mapIndexedNotNull null
                    val pair = extractBoxerbookFighters(bo) ?: return@mapIndexedNotNull null
                    val divRaw = bo.str("division") ?: bo.str("weight_class")
                    val divLabel = formatBoxerbookDivision(divRaw)
                    val rounds = bo.str("scheduled_rounds")?.toIntOrNull() ?: bo.str("rounds")?.toIntOrNull()
                    val titleText = bo.str("title_text") ?: bo.str("titles")
                    val isTitle = bo.str("title_fight") == "true" || !titleText.isNullOrBlank()
                    val boutStartUtc = bo.str("start_utc") ?: bo.str("start_time") ?: bo.str("starts_at") ?: cardStartUtc
                    val boutStartLabel = boutStartUtc?.let { parseFlexibleTimestampMillis(it) }?.let { ms ->
                        Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault())
                            .format(DateTimeFormatter.ofPattern("h:mm a"))
                    }
                    val resultStr = if (isResults) formatBoxerbookResult(bo, pair.first, pair.second) else null

                    ParsedBoutCandidate(
                        bout = BoutInfo(
                            id = bo.str("id") ?: "${rawEventId}_$idx",
                            redCorner = pair.first,
                            blueCorner = pair.second,
                            redRecord = pair.third,
                            blueRecord = pair.fourth,
                            weightClass = listOfNotNull(divLabel, titleText).joinToString(" • ").ifBlank { null },
                            scheduledRounds = rounds,
                            isTitleFight = isTitle,
                            cardSegment = "Undercard",
                            startTimeLabel = boutStartLabel,
                            isEstimatedTime = boutStartLabel == null,
                            result = resultStr
                        ),
                        startUtc = boutStartUtc,
                        hasMarket = bo["market"].asObj() != null,
                        hasBothRecords = !pair.third.isNullOrBlank() && !pair.fourth.isNullOrBlank(),
                        rawDivision = divRaw,
                        origIndex = idx
                    )
                }

                // Choose the headline Main Event (title fight -> odds market -> highest rounds -> records -> original order)
                val rankedCandidates = candidates.sortedWith(
                    compareByDescending<ParsedBoutCandidate> { it.bout.isTitleFight }
                        .thenByDescending { it.hasMarket }
                        .thenByDescending { it.bout.scheduledRounds ?: 0 }
                        .thenByDescending { it.hasBothRecords }
                        .thenBy { it.origIndex }
                )
                val orderedBouts = rankedCandidates.mapIndexed { idx, c ->
                    c.bout.copy(
                        cardSegment = when {
                            idx == 0 -> "Main Event"
                            idx < 4 -> "Main Card"
                            else -> "Undercard"
                        },
                        isEstimatedTime = idx > 0 || c.bout.isEstimatedTime
                    )
                }
                val mainCandidate = rankedCandidates.firstOrNull()
                val mainBout = orderedBouts.firstOrNull()

                // Fallback for flat single-bout objects
                val flatPair = if (mainBout == null) extractBoxerbookFighters(obj) else null
                val titlePair = if (mainBout == null && flatPair == null) splitVersusTitle(cardTitle) else null

                val redName = mainBout?.redCorner ?: flatPair?.first ?: titlePair?.first
                val blueName = mainBout?.blueCorner ?: flatPair?.second ?: titlePair?.second
                if (redName.isNullOrBlank() || blueName.isNullOrBlank()) {
                    // Never emit meaningless "TBD vs TBD" ghost cards
                    return@mapNotNull null
                }

                val effectiveStartUtc = (mainCandidate?.startUtc ?: cardStartUtc)?.takeIf { !isDateOnlyString(it) }
                val effectiveStartIso = effectiveStartUtc ?: cardDate
                val epoch = effectiveStartUtc?.let { parseFlexibleTimestampMillis(it) }

                val displayTitle = cardTitle?.takeIf { it.isNotBlank() } ?: "$redName vs $blueName"
                val statusLabel = when {
                    isResults -> mainBout?.result ?: formatBoxerbookResult(obj, redName, blueName) ?: "Final"
                    effectiveStartUtc != null -> "Scheduled"
                    else -> "Time TBA"
                }
                val shortLabel = when {
                    isResults -> mainBout?.result?.substringBefore(" • ") ?: obj.str("method") ?: "Final"
                    effectiveStartUtc != null -> "Scheduled"
                    else -> "TBA"
                }
                val subtitle = formatBoxerbookDivision(mainCandidate?.rawDivision ?: obj.str("division")) ?: "Boxing"

                Game(
                    id = "boxerbook_$rawEventId",
                    league = League.BOXING,
                    leagueSubtitle = subtitle,
                    state = if (isResults) GameState.POST else GameState.PRE,
                    statusDetail = statusLabel,
                    shortDetail = shortLabel,
                    startTimeIso = effectiveStartIso,
                    startEpochMillis = epoch,
                    awayTeam = TeamInfo(
                        id = blueName.lowercase(),
                        abbreviation = fighterAbbrev(blueName),
                        displayName = blueName,
                        shortDisplayName = blueName,
                        logoUrl = null,
                        colorHex = null,
                        alternateColorHex = null,
                        score = "0",
                        record = mainBout?.blueRecord ?: flatPair?.fourth,
                        isHome = false
                    ),
                    homeTeam = TeamInfo(
                        id = redName.lowercase(),
                        abbreviation = fighterAbbrev(redName),
                        displayName = redName,
                        shortDisplayName = redName,
                        logoUrl = null,
                        colorHex = null,
                        alternateColorHex = null,
                        score = "0",
                        record = mainBout?.redRecord ?: flatPair?.third,
                        isHome = true
                    ),
                    broadcasts = broadcasts,
                    venue = venue,
                    sourceProvider = "Boxerbook",
                    isPpv = displayTitle.contains("PPV", ignoreCase = true) ||
                        mainBout?.isTitleFight == true ||
                        broadcasts.any { it.contains("PPV", ignoreCase = true) || it.contains("Box Office", ignoreCase = true) },
                    eventTitle = displayTitle,
                    bouts = orderedBouts
                )
            }
        }

        private fun groupBoxerbookResultBouts(bouts: List<JsonObject>): List<Game> {
            val byEvent = bouts.groupBy { bo ->
                bo.str("event_id") ?: bo.str("date") ?: bo.str("id") ?: "unknown"
            }
            return byEvent.entries.mapNotNull { (eventKey, group) ->
                val dateStr = group.firstNotNullOfOrNull { it.str("date") }
                data class ResCand(
                    val bout: BoutInfo,
                    val hasBothRecords: Boolean,
                    val rawDiv: String?,
                    val winnerSide: String?,
                    val origIndex: Int
                )
                val cands = group.mapIndexedNotNull { idx, bo ->
                    val pair = extractBoxerbookFighters(bo) ?: return@mapIndexedNotNull null
                    val divRaw = bo.str("division") ?: bo.str("weight_class")
                    val titleText = bo.str("title_text") ?: bo.str("titles")
                    val res = formatBoxerbookResult(bo, pair.first, pair.second)
                    ResCand(
                        bout = BoutInfo(
                            id = bo.str("id") ?: "${eventKey}_$idx",
                            redCorner = pair.first,
                            blueCorner = pair.second,
                            redRecord = pair.third,
                            blueRecord = pair.fourth,
                            weightClass = listOfNotNull(formatBoxerbookDivision(divRaw), titleText).joinToString(" • ").ifBlank { null },
                            scheduledRounds = bo.str("scheduled_rounds")?.toIntOrNull(),
                            isTitleFight = !titleText.isNullOrBlank(),
                            cardSegment = "Undercard",
                            isEstimatedTime = false,
                            result = res
                        ),
                        hasBothRecords = !pair.third.isNullOrBlank() && !pair.fourth.isNullOrBlank(),
                        rawDiv = divRaw,
                        winnerSide = bo.str("winner")?.lowercase(),
                        origIndex = idx
                    )
                }
                val ranked = cands.sortedWith(
                    compareByDescending<ResCand> { it.bout.isTitleFight }
                        .thenByDescending { it.hasBothRecords }
                        .thenByDescending { it.bout.scheduledRounds ?: 0 }
                        .thenBy { it.origIndex }
                )
                val main = ranked.firstOrNull() ?: return@mapNotNull null
                val ordered = ranked.mapIndexed { idx, c ->
                    c.bout.copy(cardSegment = if (idx == 0) "Main Event" else "Undercard")
                }
                val mainBout = ordered.first()
                val shortRes = mainBout.result?.substringBefore(" • ") ?: "Final"
                val redWon = main.winnerSide == "a" || main.winnerSide == "red"
                val blueWon = main.winnerSide == "b" || main.winnerSide == "blue"

                Game(
                    id = "boxerbook_$eventKey",
                    league = League.BOXING,
                    leagueSubtitle = formatBoxerbookDivision(main.rawDiv) ?: "Boxing",
                    state = GameState.POST,
                    statusDetail = mainBout.result ?: "Final",
                    shortDetail = shortRes,
                    startTimeIso = dateStr,
                    startEpochMillis = null,
                    awayTeam = TeamInfo(
                        id = mainBout.blueCorner.lowercase(),
                        abbreviation = fighterAbbrev(mainBout.blueCorner),
                        displayName = mainBout.blueCorner,
                        shortDisplayName = mainBout.blueCorner,
                        logoUrl = null,
                        colorHex = null,
                        alternateColorHex = null,
                        score = if (blueWon) "W" else if (redWon) "L" else "–",
                        record = mainBout.blueRecord,
                        isHome = false,
                        isWinner = blueWon
                    ),
                    homeTeam = TeamInfo(
                        id = mainBout.redCorner.lowercase(),
                        abbreviation = fighterAbbrev(mainBout.redCorner),
                        displayName = mainBout.redCorner,
                        shortDisplayName = mainBout.redCorner,
                        logoUrl = null,
                        colorHex = null,
                        alternateColorHex = null,
                        score = if (redWon) "W" else if (blueWon) "L" else "–",
                        record = mainBout.redRecord,
                        isHome = true,
                        isWinner = redWon
                    ),
                    broadcasts = emptyList(),
                    venue = null,
                    sourceProvider = "Boxerbook",
                    isPpv = mainBout.isTitleFight,
                    eventTitle = "${mainBout.redCorner} vs ${mainBout.blueCorner}",
                    bouts = ordered
                )
            }
        }

        private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

        /**
         * Extracts (headlineFighter, opponent, headlineRecord, opponentRecord) from either
         * live Boxerbook v1 (`a`, `b`, `display`) or legacy (`fighter_a`/`boxer_a`) objects.
         */
        private fun extractBoxerbookFighters(obj: JsonObject): Quad<String, String, String?, String?>? {
            val aObj = obj["a"].asObj() ?: obj["boxer_a"].asObj() ?: obj["red"].asObj()
            val bObj = obj["b"].asObj() ?: obj["boxer_b"].asObj() ?: obj["blue"].asObj()
            val aName = aObj?.str("name") ?: obj.str("fighter_a") ?: obj.str("boxer_a")
                ?: obj.str("home_name") ?: obj.str("red_corner")
            val bName = bObj?.str("name") ?: obj.str("fighter_b") ?: obj.str("boxer_b")
                ?: obj.str("away_name") ?: obj.str("blue_corner")
            if (aName.isNullOrBlank() || bName.isNullOrBlank()) return null

            val aRec = aObj?.str("record") ?: obj.str("fighter_a_record") ?: obj.str("a_record")
            val bRec = bObj?.str("record") ?: obj.str("fighter_b_record") ?: obj.str("b_record")

            // Respect Boxerbook's display ordering (e.g. ["b", "a"] puts the A-side / favourite first)
            val displayFirst = obj["display"].asArr()?.firstOrNull()
                ?.let { (it as? JsonPrimitive)?.contentOrNull?.lowercase() }
            return if (displayFirst == "b") {
                Quad(bName, aName, bRec, aRec)
            } else {
                Quad(aName, bName, aRec, bRec)
            }
        }

        private fun extractBoxerbookBroadcasts(obj: JsonObject): List<String> {
            val regionOrder = mapOf("us" to 0, "worldwide" to 1, "global" to 1, "gb" to 2, "uk" to 2, "ca" to 3, "au" to 4)
            val ranked = mutableListOf<Pair<Int, String>>()
            listOf("broadcasts", "where_to_watch", "broadcasters", "tv", "networks").forEach { key ->
                when (val f = obj[key]) {
                    is JsonArray -> f.forEach { b ->
                        (b as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.let {
                            ranked.add(5 to it)
                        }
                        b.asObj()?.let { bo ->
                            val platform = bo.str("platform") ?: bo.str("name") ?: bo.str("network") ?: bo.str("channel")
                            if (!platform.isNullOrBlank()) {
                                val reg = bo.str("region")?.lowercase().orEmpty()
                                ranked.add((regionOrder[reg] ?: 6) to platform)
                            }
                        }
                    }
                    is JsonPrimitive -> f.contentOrNull?.split(",", "/", "|")
                        ?.map { it.trim() }?.filter { it.isNotEmpty() }?.forEach { ranked.add(5 to it) }
                    else -> Unit
                }
            }
            return ranked.sortedBy { it.first }.map { it.second }.distinctBy { it.lowercase() }
        }

        private fun formatBoxerbookVenue(obj: JsonObject): String? {
            val venue = obj.str("venue")
            val city = obj.str("city")?.let { raw ->
                // Normalize occasional weird casing like "sAn Francisco"
                if (raw.length > 2 && raw.any { it.isUpperCase() } && raw[0].isLowerCase()) {
                    raw.split(" ").joinToString(" ") { w -> w.lowercase().replaceFirstChar { it.uppercase() } }
                } else raw
            }
            val country = obj.str("country")
            return listOfNotNull(venue, city, country.takeIf { it != "US" || venue == null })
                .filter { it.isNotBlank() }
                .joinToString(", ")
                .ifBlank { null }
        }

        private fun formatBoxerbookResult(bo: JsonObject, first: String, second: String): String? {
            val method = bo.str("method") ?: bo.str("result") ?: return null
            val round = bo.str("round")
            val time = bo.str("time")
            val winnerSide = bo.str("winner")?.lowercase()
            val winnerName = when (winnerSide) {
                "a" -> first
                "b" -> second
                "draw" -> "Draw"
                else -> null
            }
            return buildString {
                append(method)
                if (!round.isNullOrBlank() && round != "null") append(" R$round")
                if (!time.isNullOrBlank() && time != "null") append(" $time")
                if (!winnerName.isNullOrBlank()) append(" • $winnerName")
            }
        }

        private fun formatBoxerbookDivision(code: String?): String? {
            val c = code?.trim()?.lowercase()?.takeIf { it.isNotEmpty() && it != "other" } ?: return null
            val isWomen = c.startsWith("w_")
            val base = if (isWomen) c.removePrefix("w_") else c
            val name = when (base) {
                "hea", "heavy", "heavyweight" -> "Heavyweight"
                "bri" -> "Bridgerweight"
                "cru", "cw" -> "Cruiserweight"
                "lhea" -> "Light Heavyweight"
                "smid" -> "Super Middleweight"
                "mid" -> "Middleweight"
                "swel" -> "Super Welterweight"
                "wel" -> "Welterweight"
                "slig" -> "Super Lightweight"
                "lig" -> "Lightweight"
                "sfea" -> "Super Featherweight"
                "fea" -> "Featherweight"
                "sban" -> "Super Bantamweight"
                "ban" -> "Bantamweight"
                "sfly" -> "Super Flyweight"
                "fly" -> "Flyweight"
                "lfly" -> "Light Flyweight"
                "min", "straw" -> "Strawweight"
                "atom" -> "Atomweight"
                else -> return code.replaceFirstChar { it.uppercase() }
            }
            return if (isWomen) "Women's $name" else name
        }

        private fun fighterAbbrev(name: String): String {
            val parts = name.trim().split(' ').filter { it.isNotBlank() }
            val last = parts.lastOrNull()?.replace(Regex("[^A-Za-z]"), "").orEmpty()
            return if (last.length >= 3) last.take(3).uppercase() else name.take(3).uppercase()
        }

        private fun extractNestedName(obj: JsonObject, vararg keys: String): String? {
            for (k in keys) {
                obj.str(k)?.let { return it }
                obj[k].asObj()?.let { nested ->
                    (nested.str("name") ?: nested.str("display_name"))?.let { return it }
                }
            }
            return null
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

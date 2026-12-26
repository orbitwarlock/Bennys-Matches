package com.apexsports.app.domain.matcher

import com.apexsports.app.domain.model.ChannelMatch
import com.apexsports.app.domain.model.EpgProgram
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.League
import com.apexsports.app.domain.model.PreferredRegion
import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.min

/**
 * Full-featured, linear-time broadcast & event channel matcher combining:
 * 1. Team-name & league PPV / event feed matching
 * 2. tvg-id and group-title signals (sports boost / non-sports demotion)
 * 3. RSN aliases (Bally <-> FanDuel, YES, NESN, MSG, NBC Sports regions, etc.),
 *    international soccer equivalents, and separated US TNT vs UK TNT Sports
 * 4. User manual pin/override learning
 * 5. Stream health scores and playlist priority order
 * 6. Region preference (US/UK/CA/AU/All) and East/West timezone tiebreaker
 * 7. Non-sports sister-channel guards and lightweight fuzzy fallback
 */
object BroadcastMatcher {

    data class MatchContext(
        val preferredRegion: PreferredRegion = PreferredRegion.US,
        val preferWestCoast: Boolean = detectPreferWestCoast(),
        val playlistPriorityById: Map<String, Int> = emptyMap(),
        val preferredPlaylistId: String? = null,
        val pinnedByNetwork: Map<String, String> = emptyMap(),
        val healthScores: Map<String, Int> = emptyMap(),
        val currentEpgByTvgId: Map<String, EpgProgram> = emptyMap()
    )

    data class IndexedChannel(
        val channel: IptvChannel,
        val normalizedName: String,
        val compactName: String,
        val tvgIdNormalized: String,
        val tokens: List<String>,
        val detectedRegion: String?,
        val isEastFeed: Boolean,
        val isWestFeed: Boolean,
        val isEventOnly: Boolean,
        val isNoiseChannel: Boolean,
        val groupBoost: Int,
        val qualityTag: String?,
        val qualityBonus: Int
    )

    class ChannelIndex internal constructor(
        private val byToken: Map<String, List<IndexedChannel>>,
        private val byId: Map<String, IndexedChannel>,
        internal val all: List<IndexedChannel>
    ) {
        val isEmpty: Boolean get() = all.isEmpty()

        internal fun byIdOrNull(id: String): IndexedChannel? = byId[id]

        internal fun candidatesFor(tokens: Set<String>): List<IndexedChannel> {
            if (tokens.isEmpty()) return emptyList()
            val seen = HashSet<String>(64)
            val result = ArrayList<IndexedChannel>(64)
            for (token in tokens) {
                val bucket = byToken[token] ?: continue
                for (item in bucket) {
                    if (seen.add(item.channel.id)) {
                        result.add(item)
                    }
                }
            }
            return result
        }
    }

    private val REGION_ALIAS_TO_CODE = mapOf(
        "us" to "us", "usa" to "us", "us1" to "us",
        "uk" to "uk", "gb" to "uk", "eng" to "uk",
        "ca" to "ca", "can" to "ca",
        "au" to "au", "aus" to "au",
        "de" to "de", "ger" to "de",
        "fr" to "fr", "es" to "es", "sp" to "es",
        "it" to "it", "nl" to "nl", "pt" to "pt",
        "br" to "br", "mx" to "mx", "ar" to "ar",
        "nz" to "nz", "ie" to "ie", "za" to "za",
        "in" to "in", "eu" to "eu", "int" to "int"
    )

    private val NON_REGION_PREFIX_TAGS = setOf(
        "vip", "en", "he", "lat", "lang", "raw", "4k", "uhd", "fhd", "hd", "sd"
    )

    private val QUALITY_AND_NOISE_TOKENS = setOf(
        "hd", "fhd", "uhd", "4k", "8k", "sd", "hevc", "h265", "h264", "x265",
        "1080p", "1080i", "720p", "540p", "480p",
        "60fps", "50fps", "30fps", "fps", "raw", "vip", "hq", "lq",
        "backup", "bk", "bu", "alt", "feed", "multi", "dual", "sub", "subs",
        "us", "uk", "ca", "can", "au", "aus", "en", "eng", "int", "global",
        "east", "west", "local", "national", "tv"
    )

    private val RESTRICTED_ESPN_SUFFIXES = setOf("2", "3", "4", "5", "u", "news", "deportes", "plus")
    private val SHORT_AMBIGUOUS_NETWORKS = setOf("fox", "cbs", "nbc", "abc", "espn", "tsn", "sn", "cw", "ion")

    private val EVENT_MARKERS = setOf(
        "ppv", "ticket", "sunday", "pass", "league", "center", "ice",
        "extra", "innings", "season", "event", "match", "live",
        "box", "boxing", "fight", "bout", "ring", "dazn", "main"
    )

    private val SPORTS_GROUP_KEYWORDS = listOf(
        "sport", "nfl", "nba", "mlb", "nhl", "mls", "epl", "premier",
        "soccer", "football", "ucl", "champions", "laliga", "la liga",
        "bundesliga", "serie a", "ligue 1", "espn", "fox sports", "ppv",
        "league pass", "sunday ticket", "center ice", "extra innings", "live event",
        "boxing", "box office", "ufc", "mma", "combat", "fight", "dazn"
    )

    private val NOISE_GROUP_KEYWORDS = listOf(
        "movie", "cinema", "film", "kids", "cartoon", "24/7", "vod",
        "music", "radio", "news", "documentary", "religion", "shopping",
        "reality", "comedy", "series", "adult", "xxx"
    )

    private val NOISE_CHANNEL_PHRASES = listOf(
        "abc news", "fox news", "fox business", "fox soul", "fox weather",
        "cbs news", "nbc news", "sky news", "bbc news", "msnbc", "cnbc",
        "cnn", "movies", "cinema", "kids", "junior", "music", "radio",
        "comedy central", "qvc", "hsn"
    )

    private val ALIAS_MAP: Map<String, List<String>> = mapOf(
        // Core US National Networks
        "espn" to listOf("espn", "espn 1"),
        "espn2" to listOf("espn2", "espn 2"),
        "espn 2" to listOf("espn2", "espn 2"),
        "espnu" to listOf("espnu", "espn u"),
        "espn+" to listOf("espn plus", "espn+"),
        "espn plus" to listOf("espn plus", "espn+"),
        "espnews" to listOf("espnews", "espn news"),
        "espn deportes" to listOf("espn deportes"),
        // IMPORTANT: US TNT kept separate from UK TNT Sports!
        "tnt" to listOf("tnt"),
        "tnt sports" to listOf("tnt sports", "bt sport"),
        "bt sport" to listOf("tnt sports", "bt sport"),
        "tbs" to listOf("tbs"),
        "trutv" to listOf("trutv", "tru tv"),
        "tru tv" to listOf("trutv", "tru tv"),
        "abc" to listOf("abc"),
        "cbs" to listOf("cbs"),
        "cbssn" to listOf("cbssn", "cbs sports network", "cbs sports"),
        "cbs sports network" to listOf("cbssn", "cbs sports network", "cbs sports"),
        "nbc" to listOf("nbc"),
        "nbcsn" to listOf("nbcsn", "nbc sports", "nbc sports network"),
        "fox" to listOf("fox"),
        "fs1" to listOf("fs1", "fox sports 1"),
        "fox sports 1" to listOf("fs1", "fox sports 1"),
        "fs2" to listOf("fs2", "fox sports 2"),
        "fox sports 2" to listOf("fs2", "fox sports 2"),
        "fox deportes" to listOf("fox deportes"),
        "usa" to listOf("usa", "usa network", "usa net"),
        "usa net" to listOf("usa", "usa network", "usa net"),
        "usa network" to listOf("usa", "usa network", "usa net"),
        "nbatv" to listOf("nbatv", "nba tv", "nba"),
        "nba tv" to listOf("nbatv", "nba tv", "nba"),
        "mlbn" to listOf("mlbn", "mlb network"),
        "mlb network" to listOf("mlbn", "mlb network"),
        "nfln" to listOf("nfln", "nfl network"),
        "nfl network" to listOf("nfln", "nfl network"),
        "nfl redzone" to listOf("nfl redzone", "redzone", "red zone"),
        "nhln" to listOf("nhln", "nhl network"),
        "nhl network" to listOf("nhln", "nhl network"),
        "secn" to listOf("secn", "sec network"),
        "sec network" to listOf("secn", "sec network"),
        "accn" to listOf("accn", "acc network"),
        "acc network" to listOf("accn", "acc network"),
        "btn" to listOf("btn", "big ten network", "big ten"),
        "big ten network" to listOf("btn", "big ten network"),
        "cw" to listOf("cw", "the cw"),
        "ion" to listOf("ion"),
        "peacock" to listOf("peacock"),
        "paramount+" to listOf("paramount plus", "paramount+", "paramount"),
        "paramount plus" to listOf("paramount plus", "paramount+", "paramount"),
        "prime video" to listOf("prime video", "amazon prime", "amazon prime video", "tnf prime"),
        "amazon prime" to listOf("prime video", "amazon prime", "amazon prime video"),
        "apple tv+" to listOf("apple tv", "apple tv plus", "apple tv+", "mls season pass"),
        "apple tv" to listOf("apple tv", "apple tv plus", "apple tv+"),
        "max" to listOf("max", "hbo max"),
        // Regional Sports Networks (RSNs) & Bally <-> FanDuel rebrand
        "bally sports" to listOf("bally sports", "fanduel sports", "fanduel sports network", "fdsn"),
        "fanduel sports" to listOf("fanduel sports", "fanduel sports network", "fdsn", "bally sports"),
        "fanduel sports network" to listOf("fanduel sports network", "fanduel sports", "fdsn", "bally sports"),
        "yes" to listOf("yes", "yes network"),
        "yes network" to listOf("yes network", "yes"),
        "nesn" to listOf("nesn"),
        "msg" to listOf("msg", "msg sportsnet"),
        "masn" to listOf("masn"),
        "marquee" to listOf("marquee", "marquee sports network"),
        "marquee sports network" to listOf("marquee sports network", "marquee"),
        "altitude" to listOf("altitude", "altitude sports"),
        "space city home network" to listOf("space city", "schn", "space city home network"),
        "root sports" to listOf("root sports", "root"),
        "monumental" to listOf("monumental", "monumental sports"),
        "sportsnet pittsburgh" to listOf("sportsnet pittsburgh", "snp"),
        "chicago sports network" to listOf("chicago sports network", "chsn"),
        "nbc sports bay area" to listOf("nbc sports bay area", "nbcsba", "nbcs bay area"),
        "nbc sports california" to listOf("nbc sports california", "nbcsc", "nbcs california"),
        "nbc sports boston" to listOf("nbc sports boston", "nbcsb", "nbcs boston"),
        "nbc sports chicago" to listOf("nbc sports chicago", "nbcsch", "nbcs chicago"),
        "nbc sports philadelphia" to listOf("nbc sports philadelphia", "nbcsp", "nbcs philadelphia"),
        "nbc sports washington" to listOf("nbc sports washington", "nbcsw", "monumental"),
        // International & Soccer Broadcasters
        "tsn" to listOf("tsn", "tsn 1", "tsn1"),
        "tsn1" to listOf("tsn1", "tsn 1"),
        "tsn2" to listOf("tsn2", "tsn 2"),
        "tsn3" to listOf("tsn3", "tsn 3"),
        "tsn4" to listOf("tsn4", "tsn 4"),
        "tsn5" to listOf("tsn5", "tsn 5"),
        "sn" to listOf("sportsnet", "sn"),
        "sportsnet" to listOf("sportsnet", "sn"),
        "sky sports" to listOf("sky sports", "sky sport"),
        "sky sports premier league" to listOf("sky sports premier league", "sky sports pl", "sky pl"),
        "sky sports main event" to listOf("sky sports main event", "sky main event"),
        "bein" to listOf("bein sports", "bein sport", "bein"),
        "bein sports" to listOf("bein sports", "bein sport", "bein"),
        "supersport" to listOf("supersport", "super sport"),
        "optus sport" to listOf("optus sport", "optus"),
        "dazn" to listOf("dazn", "dazn ppv", "dazn 1"),
        "dazn ppv" to listOf("dazn ppv", "dazn"),
        "sky sports box office" to listOf("sky sports box office", "sky box office", "box office"),
        "box office" to listOf("box office", "sky sports box office", "tnt sports box office"),
        "tnt sports box office" to listOf("tnt sports box office", "bt sport box office", "box office"),
        "showtime" to listOf("showtime", "showtime championship boxing"),
        "top rank" to listOf("top rank", "espn plus", "espn"),
        "probox" to listOf("probox", "probox tv"),
        "triller" to listOf("triller", "trillertv", "fite"),
        "viaplay" to listOf("viaplay"),
        "canal+" to listOf("canal plus", "canal+"),
        "stan sport" to listOf("stan sport"),
        "astro supersport" to listOf("astro supersport", "astro sport"),
        "telemundo" to listOf("telemundo"),
        "univision" to listOf("univision"),
        "tudn" to listOf("tudn")
    )

    private val SOCCER_FALLBACK_NETWORKS_BY_LEAGUE: Map<League, List<String>> = mapOf(
        League.EPL to listOf("sky sports premier league", "sky sports main event", "tnt sports", "optus sport", "supersport premier league"),
        League.UCL to listOf("tnt sports", "paramount plus", "dazn", "bein sports", "supersport"),
        League.LALIGA to listOf("espn deportes", "bein sports", "premier sports", "dazn"),
        League.BUNDESLIGA to listOf("sky sports", "dazn", "bein sports"),
        League.SERIEA to listOf("paramount plus", "tnt sports", "dazn", "bein sports"),
        League.LIGUE1 to listOf("bein sports", "canal plus", "dazn"),
        League.MLS to listOf("mls season pass", "apple tv", "tsn")
    )

    private val PRECOMPUTED_CANDIDATES: Map<String, List<String>> by lazy {
        ALIAS_MAP.mapValues { (_, values) ->
            values.map { normalize(it) }.filter { it.isNotEmpty() }.distinct()
        }
    }

    private fun detectPreferWestCoast(): Boolean {
        val offsetHours = ZoneId.systemDefault().rules.getOffset(Instant.now()).totalSeconds / 3600
        return offsetHours <= -7
    }

    fun buildIndex(channels: List<IptvChannel>): ChannelIndex {
        if (channels.isEmpty()) return ChannelIndex(emptyMap(), emptyMap(), emptyList())

        val byToken = HashMap<String, MutableList<IndexedChannel>>(channels.size.coerceAtLeast(16))
        val byId = HashMap<String, IndexedChannel>(channels.size)
        val indexed = ArrayList<IndexedChannel>(channels.size)

        for (channel in channels) {
            val raw = channel.matchName
            if (raw.isBlank()) continue
            val detectedRegion = detectRegion(raw, channel.tvgId)
            val norm = normalize(raw)
            val tvgIdNorm = normalizeTvgId(channel.tvgId)
            if (norm.isEmpty() && tvgIdNorm.isEmpty()) continue

            val effectiveNorm = norm.ifEmpty { tvgIdNorm }
            val tokens = effectiveNorm.split(' ').filter { it.isNotEmpty() }
            if (tokens.isEmpty()) continue

            val lowerRaw = raw.lowercase()
            val compact = effectiveNorm.replace(" ", "")
            val item = IndexedChannel(
                channel = channel,
                normalizedName = effectiveNorm,
                compactName = compact,
                tvgIdNormalized = tvgIdNorm,
                tokens = tokens,
                detectedRegion = detectedRegion,
                isEastFeed = containsToken(lowerRaw.uppercase(), "EAST"),
                isWestFeed = containsToken(lowerRaw.uppercase(), "WEST"),
                isEventOnly = lowerRaw.contains("event only") || lowerRaw.contains("(event)"),
                isNoiseChannel = isNoiseChannelName(lowerRaw),
                groupBoost = computeGroupBoost(channel.groupTitle),
                qualityTag = extractQualityTag(raw),
                qualityBonus = qualityBonus(raw)
            )
            indexed.add(item)
            byId[channel.id] = item

            val added = HashSet<String>(tokens.size + 4)
            for (t in tokens) {
                if (t.length >= 2 && added.add(t)) {
                    byToken.getOrPut(t) { ArrayList(4) }.add(item)
                }
            }
            if (added.add(compact)) {
                byToken.getOrPut(compact) { ArrayList(4) }.add(item)
            }
            if (tvgIdNorm.isNotEmpty()) {
                for (t in tvgIdNorm.split(' ')) {
                    if (t.length >= 2 && added.add(t)) {
                        byToken.getOrPut(t) { ArrayList(4) }.add(item)
                    }
                }
            }
        }

        return ChannelIndex(byToken, byId, indexed)
    }

    /**
     * Full game-aware matcher implementing all 7 improvements.
     */
    fun matchGameIndexed(
        game: Game,
        index: ChannelIndex,
        context: MatchContext = MatchContext(),
        limit: Int = 20
    ): List<ChannelMatch> {
        if (index.isEmpty) return emptyList()

        val bestMatchByChannelId = HashMap<String, ChannelMatch>()
        val normalizedBroadcasts = game.broadcasts
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }

        // 1. User-pinned manual overrides promoted directly to top (score 90 base + pin flag)
        for (broadcast in normalizedBroadcasts) {
            val pinKey = normalize(broadcast, preservePlus = true)
            val pinnedId = context.pinnedByNetwork[pinKey]
                ?: context.pinnedByNetwork[normalize(broadcast)]
            if (pinnedId != null) {
                val pinnedItem = index.byIdOrNull(pinnedId)
                if (pinnedItem != null) {
                    val health = context.healthScores[pinnedItem.channel.id] ?: 0
                    bestMatchByChannelId[pinnedId] = ChannelMatch(
                        channel = pinnedItem.channel,
                        matchedBroadcast = broadcast,
                        score = (90 + health.coerceIn(-10, 8)).coerceAtLeast(60),
                        qualityTag = pinnedItem.qualityTag,
                        matchReason = "Pinned for $broadcast",
                        isPinned = true,
                        currentProgramTitle = pinnedItem.channel.tvgId?.lowercase()
                            ?.let { context.currentEpgByTvgId[it]?.title }
                    )
                }
            }
        }

        // 1b. EPG live guide matching (100 = both teams + live, 98 = both teams, 70 = 1 team + sport/league)
        if (context.currentEpgByTvgId.isNotEmpty()) {
            matchEpgGuideListings(game, index, context, bestMatchByChannelId)
        }

        // 2. Exact & alias matching against channel name + tvg-id
        for (broadcast in normalizedBroadcasts) {
            val normBroadcastPlus = normalize(broadcast, preservePlus = true)
            val normBroadcast = normalize(broadcast, preservePlus = false)
            if (normBroadcast.isEmpty()) continue

            val candidates = LinkedHashSet<String>()
            candidates.add(normBroadcast)
            PRECOMPUTED_CANDIDATES[normBroadcastPlus]?.let { candidates.addAll(it) }
            PRECOMPUTED_CANDIDATES[normBroadcast]?.let { candidates.addAll(it) }

            // Guard: if US league (NFL/NBA/MLB/NHL) lists "TNT", do NOT expand to UK "TNT Sports"
            val lookupTokens = HashSet<String>()
            for (c in candidates) {
                val parts = c.split(' ')
                if (parts.isNotEmpty() && parts[0].isNotEmpty()) lookupTokens.add(parts[0])
                lookupTokens.add(c.replace(" ", ""))
            }

            val requiresPlus = broadcast.contains("+")
            val pool = index.candidatesFor(lookupTokens)
            for (item in pool) {
                if (requiresPlus && !item.normalizedName.contains("plus") && !item.tvgIdNormalized.contains("plus")) {
                    continue
                }
                // Avoid cross-matching US TNT to UK TNT Sports for US sports leagues
                if (normBroadcast == "tnt" && !game.league.isSoccer && item.normalizedName.startsWith("tnt sports")) {
                    continue
                }
                val baseNameScore = scorePair(candidates, item.normalizedName, item.compactName)
                val baseTvgScore = if (item.tvgIdNormalized.isNotEmpty()) {
                    (scorePair(candidates, item.tvgIdNormalized, item.tvgIdNormalized.replace(" ", "")) - 2)
                        .coerceAtLeast(0)
                } else 0
                val baseScore = maxOf(baseNameScore, baseTvgScore)
                if (baseScore < 60) continue

                val adjusted = computeTotalScore(baseScore, item, context)
                val reason = if (baseTvgScore > baseNameScore) "EPG match ($broadcast)" else "Matches $broadcast"
                recordIfBetter(bestMatchByChannelId, item, broadcast, adjusted, reason)
            }
        }

        // 3. Dedicated Team / Event / PPV Feed Matching (e.g. "NBA 04 | Lakers @ Celtics")
        matchEventFeeds(game, index, context, bestMatchByChannelId)

        // 4. Soccer international fallback rightsholders (lower base score so ESPN US match still wins)
        if (game.league.isSoccer) {
            val fallbacks = SOCCER_FALLBACK_NETWORKS_BY_LEAGUE[game.league].orEmpty()
            for (fallbackNet in fallbacks) {
                val normNet = normalize(fallbackNet)
                val candidates = LinkedHashSet<String>().apply {
                    add(normNet)
                    PRECOMPUTED_CANDIDATES[normNet]?.let { addAll(it) }
                }
                val tokens = candidates.mapNotNull { it.split(' ').firstOrNull() }.toSet()
                val pool = index.candidatesFor(tokens)
                for (item in pool) {
                    val baseScore = scorePair(candidates, item.normalizedName, item.compactName)
                    if (baseScore < 72) continue
                    // Lower priority than direct ESPN broadcast matches
                    val adjusted = computeTotalScore(baseScore - 16, item, context)
                    recordIfBetter(bestMatchByChannelId, item, fallbackNet, adjusted, "${game.league.label} feed")
                }
            }
        }

        // 5. Fuzzy fallback ONLY when nothing matched yet
        if (bestMatchByChannelId.isEmpty() && normalizedBroadcasts.isNotEmpty()) {
            matchFuzzyFallback(normalizedBroadcasts, index, context, bestMatchByChannelId)
        }

        if (bestMatchByChannelId.isEmpty()) return emptyList()
        return bestMatchByChannelId.values
            .sortedWith(
                compareByDescending<ChannelMatch> { it.isPinned }
                    .thenByDescending { it.score }
                    .thenBy { it.channel.name.length }
                    .thenBy { it.channel.name.lowercase() }
            )
            .take(limit)
    }

    private fun matchEventFeeds(
        game: Game,
        index: ChannelIndex,
        context: MatchContext,
        out: MutableMap<String, ChannelMatch>
    ) {
        val awayTerms = extractTeamTerms(game.awayTeam.displayName, game.awayTeam.shortDisplayName, game.awayTeam.abbreviation)
        val homeTerms = extractTeamTerms(game.homeTeam.displayName, game.homeTeam.shortDisplayName, game.homeTeam.abbreviation)
        val undercardPairs = if (game.league.isCombat && game.bouts.size > 1) {
            game.bouts.drop(1).map { b ->
                extractFighterLastName(b.redCorner) to extractFighterLastName(b.blueCorner)
            }.filter { it.first != null && it.second != null }
        } else emptyList()
        val undercardTokens = undercardPairs.flatMap { listOfNotNull(it.first, it.second) }.toSet()

        if (awayTerms.isEmpty() && homeTerms.isEmpty() && undercardTokens.isEmpty()) return

        val allTeamTokens = awayTerms + homeTerms + undercardTokens
        val pool = index.candidatesFor(allTeamTokens)
        val leagueToken = game.league.id.lowercase()

        for (item in pool) {
            if (item.isNoiseChannel) continue
            val tokenSet = item.tokens.toSet()
            val hasAway = awayTerms.any { it in tokenSet || item.normalizedName.contains(it) }
            val hasHome = homeTerms.any { it in tokenSet || item.normalizedName.contains(it) }
            val hasUndercardPair = undercardPairs.any { (r, b) ->
                r != null && b != null &&
                    (r in tokenSet || item.normalizedName.contains(r)) &&
                    (b in tokenSet || item.normalizedName.contains(b))
            }
            val hasLeagueOrEvent = leagueToken in tokenSet ||
                item.channel.groupTitle.lowercase().contains(leagueToken) ||
                EVENT_MARKERS.any { it in tokenSet }

            val baseScore = when {
                hasAway && hasHome -> 114 // Strongest possible dedicated game / main-event fight feed!
                hasUndercardPair -> 106
                (hasAway || hasHome) && hasLeagueOrEvent -> 90
                else -> 0
            }
            if (baseScore == 0) continue
            val adjusted = computeTotalScore(baseScore, item, context, isEventFeed = true)
            recordIfBetter(
                out,
                item,
                if (game.league.isCombat) game.displayMatchup else "${game.awayTeam.abbreviation} @ ${game.homeTeam.abbreviation}",
                adjusted,
                if (hasUndercardPair && !(hasAway && hasHome)) "Undercard feed" else "Event feed"
            )
        }
    }

    private fun extractFighterLastName(fullName: String): String? {
        val parts = normalize(fullName).split(' ').filter { it.length >= 4 && it !in SHORT_AMBIGUOUS_NETWORKS }
        return parts.lastOrNull()
    }

    private fun extractTeamTerms(displayName: String, shortName: String, abbrev: String): Set<String> {
        val terms = HashSet<String>()
        val cleanShort = normalize(shortName)
        if (cleanShort.length >= 4) terms.add(cleanShort)
        // Mascot/last word of full displayName (e.g., "Los Angeles Lakers" -> "lakers")
        val lastWord = normalize(displayName).split(' ').lastOrNull()
        if (!lastWord.isNullOrEmpty() && lastWord.length >= 4 && lastWord !in SHORT_AMBIGUOUS_NETWORKS) {
            terms.add(lastWord)
        }
        val lowerAbbrev = abbrev.trim().lowercase()
        if (lowerAbbrev.length >= 3 && lowerAbbrev !in SHORT_AMBIGUOUS_NETWORKS) {
            // Only keep distinctive 3+ letter abbreviations when paired with event marker
            terms.add(lowerAbbrev)
        }
        return terms
    }

    private fun matchFuzzyFallback(
        broadcasts: List<String>,
        index: ChannelIndex,
        context: MatchContext,
        out: MutableMap<String, ChannelMatch>
    ) {
        for (broadcast in broadcasts) {
            val norm = normalize(broadcast)
            if (norm.length < 4) continue
            val targetCompact = norm.replace(" ", "")
            val maxDist = if (targetCompact.length >= 8) 2 else 1

            for (item in index.all) {
                if (item.isNoiseChannel) continue
                if (abs(item.compactName.length - targetCompact.length) > maxDist) continue
                val dist = levenshtein(targetCompact, item.compactName, maxDist)
                if (dist in 1..maxDist) {
                    val base = (76 - dist * 8).coerceAtLeast(60)
                    val adjusted = computeTotalScore(base, item, context)
                    recordIfBetter(out, item, broadcast, adjusted, "Close match ($broadcast)")
                }
            }
        }
    }

    private fun matchEpgGuideListings(
        game: Game,
        index: ChannelIndex,
        context: MatchContext,
        out: MutableMap<String, ChannelMatch>
    ) {
        val awayTerms = extractTeamTerms(game.awayTeam.displayName, game.awayTeam.shortDisplayName, game.awayTeam.abbreviation)
        val homeTerms = extractTeamTerms(game.homeTeam.displayName, game.homeTeam.shortDisplayName, game.homeTeam.abbreviation)
        if (awayTerms.isEmpty() && homeTerms.isEmpty()) return
        val leagueToken = game.league.label.lowercase()

        for (item in index.all) {
            val tvgKey = item.channel.tvgId?.lowercase() ?: continue
            val prog = context.currentEpgByTvgId[tvgKey] ?: continue
            val titleNorm = normalize(prog.title)
            if (titleNorm.isEmpty()) continue
            val hasAway = awayTerms.any { titleNorm.contains(it) }
            val hasHome = homeTerms.any { titleNorm.contains(it) }
            val hasLeague = titleNorm.contains(leagueToken) || titleNorm.contains(game.league.id)

            val baseScore = when {
                hasAway && hasHome && prog.isLiveFlag -> 100
                hasAway && hasHome -> 98
                (hasAway || hasHome) && hasLeague -> 70
                else -> 0
            }
            if (baseScore == 0) continue
            val adjusted = computeTotalScore(baseScore, item, context, isEventFeed = true)
            recordIfBetter(
                out,
                item,
                "${game.awayTeam.abbreviation} @ ${game.homeTeam.abbreviation}",
                adjusted,
                if (prog.isLiveFlag) "Live in Guide" else "Guide Match"
            )
            out[item.channel.id]?.let { existing ->
                out[item.channel.id] = existing.copy(currentProgramTitle = prog.title)
            }
        }
    }

    private fun computeTotalScore(
        baseScore: Int,
        item: IndexedChannel,
        context: MatchContext,
        isEventFeed: Boolean = false
    ): Int {
        val regionBonus = when {
            context.preferredRegion == PreferredRegion.ALL -> 0
            item.detectedRegion == context.preferredRegion.code -> 8
            item.detectedRegion != null && item.detectedRegion != context.preferredRegion.code -> -14
            else -> 0
        }

        val langBonus = when (item.channel.language) {
            "en" -> 6
            "es" -> 3
            else -> 0
        }

        val tzBonus = when {
            item.isWestFeed && context.preferWestCoast -> 3
            item.isEastFeed && !context.preferWestCoast -> 3
            else -> 0
        }

        val preferredPlaylistBonus = if (item.channel.playlistId == context.preferredPlaylistId) 4 else 0
        val priorityRank = context.playlistPriorityById[item.channel.playlistId] ?: 99
        val playlistBonus = (3 - priorityRank).coerceIn(0, 3)

        val eventOnlyPenalty = if (!isEventFeed && item.isEventOnly) -10 else 0
        val noisePenalty = if (item.isNoiseChannel) -35 else 0
        val healthBonus = (context.healthScores[item.channel.id] ?: 0).coerceIn(-25, 10)

        return baseScore +
            langBonus +
            preferredPlaylistBonus +
            item.qualityBonus +
            regionBonus +
            tzBonus +
            item.groupBoost +
            playlistBonus +
            healthBonus +
            eventOnlyPenalty +
            noisePenalty
    }

    private fun recordIfBetter(
        map: MutableMap<String, ChannelMatch>,
        item: IndexedChannel,
        broadcast: String,
        score: Int,
        reason: String
    ) {
        if (score < 45) return
        val existing = map[item.channel.id]
        if (existing != null && existing.isPinned) return
        if (existing == null || score > existing.score) {
            map[item.channel.id] = ChannelMatch(
                channel = item.channel,
                matchedBroadcast = broadcast,
                score = score,
                qualityTag = item.qualityTag,
                matchReason = reason,
                isPinned = false
            )
        }
    }

    private fun detectRegion(rawName: String, tvgId: String?): String? {
        // Check leading prefix token first (e.g. "US:", "De:", "UK -", "[CA]")
        var i = 0
        val len = rawName.length
        while (i < len && rawName[i].isWhitespace()) i++
        if (i < len && (rawName[i] == '[' || rawName[i] == '(')) i++
        while (i < len && rawName[i].isWhitespace()) i++
        val start = i
        while (i < len && rawName[i].isLetterOrDigit()) i++
        if (i > start) {
            val first = rawName.substring(start, i).lowercase()
            REGION_ALIAS_TO_CODE[first]?.let { code ->
                var j = i
                while (j < len && rawName[j].isWhitespace()) j++
                if (j < len && (rawName[j] == ']' || rawName[j] == ')')) j++
                while (j < len && rawName[j].isWhitespace()) j++
                if (j < len && isSeparatorChar(rawName[j])) {
                    return code
                }
            }
        }
        // Fallback: tvg-id suffix like "ESPN.us" or "TNT.uk"
        if (!tvgId.isNullOrBlank() && tvgId.contains('.')) {
            val suffix = tvgId.substringAfterLast('.').trim().lowercase()
            REGION_ALIAS_TO_CODE[suffix]?.let { return it }
        }
        return null
    }

    private fun normalizeTvgId(tvgId: String?): String {
        if (tvgId.isNullOrBlank()) return ""
        val withoutCountrySuffix = if (tvgId.contains('.')) {
            val suffix = tvgId.substringAfterLast('.').lowercase()
            if (suffix in REGION_ALIAS_TO_CODE) tvgId.substringBeforeLast('.') else tvgId
        } else tvgId
        return normalize(withoutCountrySuffix)
    }

    private fun computeGroupBoost(groupTitle: String): Int {
        if (groupTitle.isBlank()) return 0
        val lower = groupTitle.lowercase()
        return when {
            NOISE_GROUP_KEYWORDS.any { lower.contains(it) } -> -18
            SPORTS_GROUP_KEYWORDS.any { lower.contains(it) } -> 6
            else -> 0
        }
    }

    private fun isNoiseChannelName(lowerName: String): Boolean =
        NOISE_CHANNEL_PHRASES.any { lowerName.contains(it) }

    fun matchChannels(
        broadcasts: List<String>,
        channels: List<IptvChannel>,
        limit: Int = 20
    ): List<ChannelMatch> {
        if (broadcasts.isEmpty() || channels.isEmpty()) return emptyList()
        return matchChannelsIndexed(broadcasts, buildIndex(channels), limit)
    }

    fun matchChannelsIndexed(
        broadcasts: List<String>,
        index: ChannelIndex,
        limit: Int = 20,
        context: MatchContext = MatchContext()
    ): List<ChannelMatch> {
        if (broadcasts.isEmpty() || index.isEmpty) return emptyList()

        val normalizedBroadcasts = broadcasts
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }

        val bestMatchByChannelId = HashMap<String, ChannelMatch>()

        for (broadcast in normalizedBroadcasts) {
            val normBroadcastPlus = normalize(broadcast, preservePlus = true)
            val normBroadcast = normalize(broadcast, preservePlus = false)
            if (normBroadcast.isEmpty()) continue

            val candidates = LinkedHashSet<String>()
            candidates.add(normBroadcast)
            PRECOMPUTED_CANDIDATES[normBroadcastPlus]?.let { candidates.addAll(it) }
            PRECOMPUTED_CANDIDATES[normBroadcast]?.let { candidates.addAll(it) }

            val lookupTokens = HashSet<String>()
            for (c in candidates) {
                val parts = c.split(' ')
                if (parts.isNotEmpty() && parts[0].isNotEmpty()) lookupTokens.add(parts[0])
                lookupTokens.add(c.replace(" ", ""))
            }

            val requiresPlus = broadcast.contains("+")
            val pool = index.candidatesFor(lookupTokens)
            for (item in pool) {
                if (requiresPlus && !item.normalizedName.contains("plus")) continue
                val baseScore = scorePair(candidates, item.normalizedName, item.compactName)
                if (baseScore >= 60) {
                    val adjusted = computeTotalScore(baseScore, item, context)
                    recordIfBetter(bestMatchByChannelId, item, broadcast, adjusted, "Matches $broadcast")
                }
            }
        }

        if (bestMatchByChannelId.isEmpty()) return emptyList()
        return bestMatchByChannelId.values
            .sortedWith(
                compareByDescending<ChannelMatch> { it.score }
                    .thenBy { it.channel.name.length }
                    .thenBy { it.channel.name.lowercase() }
            )
            .take(limit)
    }

    fun normalize(raw: String, preservePlus: Boolean = false): String {
        if (raw.isEmpty()) return ""
        val deAccented = stripAccents(raw)
        val withoutPrefixes = stripRegionPrefixes(deAccented)
        val withoutBrackets = stripBracketedSegments(withoutPrefixes)

        val sb = StringBuilder(withoutBrackets.length + 4)
        for (ch in withoutBrackets) {
            when {
                ch.isLetterOrDigit() -> sb.append(ch.lowercaseChar())
                ch == '+' -> if (preservePlus) sb.append('+') else sb.append(" plus ")
                else -> sb.append(' ')
            }
        }

        val rawTokens = sb.toString().split(' ').filter { it.isNotEmpty() }
        if (rawTokens.isEmpty()) return ""

        val filtered = rawTokens.filter { it !in QUALITY_AND_NOISE_TOKENS }
        return if (filtered.isEmpty()) rawTokens.joinToString(" ") else filtered.joinToString(" ")
    }

    private fun stripAccents(input: String): String {
        var hasNonAscii = false
        for (ch in input) {
            if (ch.code > 127) {
                hasNonAscii = true
                break
            }
        }
        if (!hasNonAscii) return input
        val normalized = Normalizer.normalize(input, Normalizer.Form.NFD)
        val sb = StringBuilder(normalized.length)
        for (ch in normalized) {
            if (Character.getType(ch) != Character.NON_SPACING_MARK.toInt()) {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun stripRegionPrefixes(input: String): String {
        var i = 0
        val len = input.length
        while (i < len) {
            while (i < len && input[i].isWhitespace()) i++
            if (i >= len) break
            val start = i
            if (input[i] == '[' || input[i] == '(') i++
            while (i < len && input[i].isWhitespace()) i++

            val tokenStart = i
            while (i < len && input[i].isLetterOrDigit()) i++
            if (i == tokenStart) {
                i = start
                break
            }
            val token = input.substring(tokenStart, i).lowercase()
            if (token !in REGION_ALIAS_TO_CODE && token !in NON_REGION_PREFIX_TAGS) {
                i = start
                break
            }
            while (i < len && input[i].isWhitespace()) i++
            if (i < len && (input[i] == ']' || input[i] == ')')) i++
            while (i < len && input[i].isWhitespace()) i++

            var sepCount = 0
            while (i < len && isSeparatorChar(input[i])) {
                sepCount++
                i++
            }
            if (sepCount == 0) {
                i = start
                break
            }
        }
        return if (i == 0) input else input.substring(i)
    }

    private fun stripBracketedSegments(input: String): String {
        if (!input.contains('[') && !input.contains('(')) return input
        val sb = StringBuilder(input.length)
        var depthSquare = 0
        var depthParen = 0
        for (ch in input) {
            when (ch) {
                '[' -> depthSquare++
                ']' -> if (depthSquare > 0) depthSquare--
                '(' -> depthParen++
                ')' -> if (depthParen > 0) depthParen--
                else -> if (depthSquare == 0 && depthParen == 0) sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun isSeparatorChar(ch: Char): Boolean =
        ch == ':' || ch == '|' || ch == '-' || ch == '–' || ch == '—' || ch == '/'

    fun extractQualityTag(raw: String): String? {
        if (raw.isEmpty()) return null
        val upper = raw.uppercase()
        return when {
            containsToken(upper, "4K") || containsToken(upper, "UHD") -> "4K"
            containsToken(upper, "FHD") || containsToken(upper, "1080P") -> "FHD"
            containsToken(upper, "60FPS") -> "60fps"
            containsToken(upper, "HD") || containsToken(upper, "720P") -> "HD"
            containsToken(upper, "HEVC") -> "HEVC"
            containsToken(upper, "SD") -> "SD"
            else -> null
        }
    }

    private fun containsToken(upper: String, token: String): Boolean {
        var idx = upper.indexOf(token)
        while (idx >= 0) {
            val beforeOk = idx == 0 || !upper[idx - 1].isLetterOrDigit()
            val afterIdx = idx + token.length
            val afterOk = afterIdx == upper.length || !upper[afterIdx].isLetterOrDigit()
            if (beforeOk && afterOk) return true
            idx = upper.indexOf(token, idx + 1)
        }
        return false
    }

    private fun scorePair(
        candidates: Set<String>,
        normalizedChannel: String,
        compactChannel: String
    ): Int {
        var best = 0
        for (candidate in candidates) {
            if (candidate.isEmpty()) continue
            val compactCandidate = candidate.replace(" ", "")
            val score = when {
                normalizedChannel == candidate -> 100
                compactChannel == compactCandidate -> 98
                startsWithWordBoundary(normalizedChannel, candidate) -> {
                    val remainder = normalizedChannel.removePrefix(candidate).trim()
                    val candidateHasNumber = candidate.any { it.isDigit() }
                    val remainderStartsWithNumber = remainder.isNotEmpty() && remainder[0].isDigit()
                    when {
                        remainder in RESTRICTED_ESPN_SUFFIXES && !candidateHasNumber -> 0
                        candidate == "cbs" && remainder.startsWith("sports") -> 0
                        candidate == "nbc" && remainder.startsWith("sports") -> 0
                        candidate == "fox" && (
                            remainder.startsWith("sports") ||
                                remainder.startsWith("news") ||
                                remainder.startsWith("business") ||
                                remainder.startsWith("soul") ||
                                remainder.startsWith("weather")
                            ) -> 0
                        remainderStartsWithNumber && !candidateHasNumber -> 0
                        remainder.length <= 8 -> 84
                        else -> 72
                    }
                }
                candidate.length >= 3 && containsWordBoundary(normalizedChannel, candidate) -> {
                    if (candidate in SHORT_AMBIGUOUS_NETWORKS) 0 else 66
                }
                else -> 0
            }
            if (score > best) best = score
        }
        return best
    }

    private fun startsWithWordBoundary(text: String, prefix: String): Boolean {
        if (!text.startsWith(prefix)) return false
        return text.length == prefix.length || text[prefix.length] == ' '
    }

    private fun containsWordBoundary(text: String, target: String): Boolean {
        var idx = text.indexOf(target)
        while (idx >= 0) {
            val beforeOk = idx == 0 || text[idx - 1] == ' '
            val afterIdx = idx + target.length
            val afterOk = afterIdx == text.length || text[afterIdx] == ' '
            if (beforeOk && afterOk) return true
            idx = text.indexOf(target, idx + 1)
        }
        return false
    }

    private fun qualityBonus(raw: String): Int {
        val upper = raw.uppercase()
        return when {
            upper.contains("4K") || upper.contains("UHD") -> 5
            upper.contains("60FPS") -> 4
            upper.contains("FHD") || upper.contains("1080P") -> 3
            upper.contains("HD") || upper.contains("720P") -> 2
            upper.contains("HEVC") -> 1
            else -> 0
        }
    }

    private fun levenshtein(a: String, b: String, maxAllowed: Int): Int {
        val m = a.length
        val n = b.length
        if (abs(m - n) > maxAllowed) return maxAllowed + 1
        var prev = IntArray(n + 1) { it }
        var curr = IntArray(n + 1)
        for (i in 1..m) {
            curr[0] = i
            var rowMin = curr[0]
            for (j in 1..n) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
                if (curr[j] < rowMin) rowMin = curr[j]
            }
            if (rowMin > maxAllowed) return maxAllowed + 1
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[n]
    }
}

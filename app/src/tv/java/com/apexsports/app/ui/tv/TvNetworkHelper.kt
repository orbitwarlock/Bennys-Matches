package com.apexsports.app.ui.tv

import android.content.Context
import com.apexsports.app.domain.model.ChannelMatch
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import java.lang.ref.WeakReference

/**
 * Lightweight network catalog & SharedPreferences helper for followed networks + recent searches
 * on Android TV (zero Room schema changes, zero new dependencies, instant reads).
 */
data class TvNetworkDef(
    val id: String,
    val name: String,
    val callsign: String,
    val country: String,
    val tokens: List<String>
) {
    val nameLower: String = name.lowercase()
    val tokensLower: List<String> = tokens.map { it.lowercase() }
    val trimmedTokensLower: List<String> = tokens.map { it.trim().lowercase() }
}

data class TvNetworkGroup(
    val def: TvNetworkDef,
    val channels: List<IptvChannel>,
    val liveGames: List<Game>,
    val upcomingGames: List<Game>
)

object TvNetworkCatalog {
    val ALL: List<TvNetworkDef> = listOf(
        TvNetworkDef("espn", "ESPN", "ESPN", "United States", listOf("espn", "espn2", "espnu", "espn+")),
        TvNetworkDef("fox", "FOX", "FOX", "United States", listOf("fox sports", "fox hd", "fox uhd", "us| fox", "us | fox")),
        TvNetworkDef("fs1", "FS1", "FS1", "United States", listOf("fs1", "fox sports 1")),
        TvNetworkDef("cbs", "CBS", "CBS", "United States", listOf("cbs", "paramount")),
        TvNetworkDef("nbc", "NBC", "NBC", "United States", listOf("nbc", "usa network", "peacock", "universo")),
        TvNetworkDef("abc", "ABC", "ABC", "United States", listOf("abc ", "abc hd", "us| abc", "us | abc")),
        TvNetworkDef("tnt", "TNT", "TNT", "United States", listOf("tnt", "tru tv", "trutv")),
        TvNetworkDef("tbs", "TBS", "TBS", "United States", listOf("tbs")),
        TvNetworkDef("nba_tv", "NBA TV", "NBATV", "United States", listOf("nba tv", "nbatv")),
        TvNetworkDef("nfl_net", "NFL Network", "NFLN", "United States", listOf("nfl network", "nfl redzone", "redzone")),
        TvNetworkDef("mlb_net", "MLB Network", "MLBN", "United States", listOf("mlb network")),
        TvNetworkDef("nhl_net", "NHL Network", "NHLN", "United States", listOf("nhl network")),
        TvNetworkDef("yes", "YES Network", "YESN", "United States", listOf("yes network", "yes uhd", "yes hd")),
        TvNetworkDef("msg", "MSG", "MSG", "United States", listOf("msg")),
        TvNetworkDef("sny", "SNY", "SNY", "United States", listOf("sny")),
        TvNetworkDef("nesn", "NESN", "NESN", "United States", listOf("nesn")),
        TvNetworkDef("spectrum", "Spectrum SportsNet", "SPEC", "United States", listOf("spectrum sportsnet")),
        TvNetworkDef("golf", "Golf Channel", "GOLF", "United States", listOf("golf channel")),
        TvNetworkDef("sky_sports", "Sky Sports", "SKY", "United Kingdom", listOf("sky sports", "sky sp")),
        TvNetworkDef("tnt_uk", "TNT Sports UK", "TNTS", "United Kingdom", listOf("tnt sports", "bt sport")),
        TvNetworkDef("bbc", "BBC One", "BBC1", "United Kingdom", listOf("bbc one", "bbc 1", "bbc sport")),
        TvNetworkDef("itv", "ITV1", "ITV1", "United Kingdom", listOf("itv1", "itv 1", "itv sport")),
        TvNetworkDef("tsn", "TSN", "TSN", "Canada", listOf("tsn")),
        TvNetworkDef("sportsnet", "Sportsnet", "SN", "Canada", listOf("sportsnet")),
        TvNetworkDef("dazn", "DAZN", "DAZN", "International", listOf("dazn")),
        TvNetworkDef("bein", "beIN Sports", "BEIN", "International", listOf("bein")),
        TvNetworkDef("tudn", "TUDN", "TUDN", "Mexico", listOf("tudn", "univision")),
        TvNetworkDef("canal_plus", "Canal+", "C+", "France", listOf("canal+", "canal plus")),
        TvNetworkDef("espndeportes", "ESPN Deportes", "ESPD", "Mexico", listOf("espn deportes")),
        TvNetworkDef("foxdeportes", "FOX Deportes", "FOXD", "Mexico", listOf("fox deportes"))
    )

    val DEFAULT_FOLLOWED: Set<String> = setOf(
        "espn", "fox", "cbs", "nbc", "tnt", "tbs", "nba_tv", "mlb_net", "nfl_net", "yes", "fs1", "sky_sports", "tsn", "sportsnet", "dazn"
    )

    fun inferNetworkForChannel(channel: IptvChannel): TvNetworkDef? {
        val hay = "${channel.name} ${channel.groupTitle}".lowercase()
        return ALL.firstOrNull { def -> def.tokensLower.any { hay.contains(it) } }
    }

    fun inferNetworkForBroadcast(name: String): TvNetworkDef? {
        val hay = name.lowercase()
        return ALL.firstOrNull { def ->
            hay.contains(def.nameLower) || def.trimmedTokensLower.any { hay.contains(it) }
        }
    }

    // Weak-referenced snapshot so stale 10k-50k channel lists are never pinned in memory after updates
    // and can be dropped immediately under memory pressure via clearCache().
    private val channelCacheLock = Any()
    private var cachedChannelSourceRef: WeakReference<List<IptvChannel>>? = null
    private var cachedChannelBuckets: Map<String, List<IptvChannel>> = emptyMap()

    fun clearCache() {
        synchronized(channelCacheLock) {
            cachedChannelSourceRef = null
            cachedChannelBuckets = emptyMap()
        }
    }

    fun indexChannels(channels: List<IptvChannel>): Map<String, List<IptvChannel>> =
        synchronized(channelCacheLock) {
            if (cachedChannelSourceRef?.get() === channels) return@synchronized cachedChannelBuckets
            val buckets = mutableMapOf<String, MutableList<IptvChannel>>()
            for (ch in channels) {
                val net = inferNetworkForChannel(ch) ?: continue
                buckets.getOrPut(net.id) { ArrayList() }.add(ch)
            }
            val result = buckets.mapValues { it.value.toList() }
            cachedChannelSourceRef = WeakReference(channels)
            cachedChannelBuckets = result
            result
        }

    fun buildGroups(
        channels: List<IptvChannel>,
        games: List<Game>,
        followedIds: Set<String>
    ): List<TvNetworkGroup> = buildGroupsFromIndex(indexChannels(channels), games, followedIds)

    fun buildGroupsFromIndex(
        chMap: Map<String, List<IptvChannel>>,
        games: List<Game>,
        followedIds: Set<String>
    ): List<TvNetworkGroup> {
        val liveByNet = mutableMapOf<String, MutableList<Game>>()
        val upByNet = mutableMapOf<String, MutableList<Game>>()
        for (g in games) {
            val nets = g.broadcasts.mapNotNull { inferNetworkForBroadcast(it)?.id }.toSet()
            for (nid in nets) {
                if (g.isLive) liveByNet.getOrPut(nid) { mutableListOf() }.add(g)
                else if (g.isUpcoming) upByNet.getOrPut(nid) { mutableListOf() }.add(g)
            }
        }
        return ALL.mapNotNull { def ->
            val chs = chMap[def.id].orEmpty()
            val live = liveByNet[def.id].orEmpty()
            val up = upByNet[def.id].orEmpty()
            if (def.id in followedIds || chs.isNotEmpty() || live.isNotEmpty()) {
                TvNetworkGroup(def, chs, live, up)
            } else null
        }
    }

    private val cachedCountries: List<String> = listOf("All") + ALL.map { it.country }.distinct()

    fun countries(): List<String> = cachedCountries

    /**
     * Classifies matched channels into Home / Away / National / By-name market buckets
     * for the Stitch Matchup screen!
     */
    data class MarketBucket(
        val id: String,
        val title: String,
        val subtitle: String,
        val matches: List<ChannelMatch>
    )

    fun buildMarketBuckets(game: Game, matches: List<ChannelMatch>): List<MarketBucket> {
        if (matches.isEmpty()) return emptyList()
        val homeName = game.homeTeam.shortDisplayName.ifBlank { game.homeTeam.displayName }
        val awayName = game.awayTeam.shortDisplayName.ifBlank { game.awayTeam.displayName }
        val homeAbbr = game.homeTeam.abbreviation.lowercase()
        val awayAbbr = game.awayTeam.abbreviation.lowercase()
        val homeTok = homeName.lowercase()
        val awayTok = awayName.lowercase()

        val homeMatches = mutableListOf<ChannelMatch>()
        val awayMatches = mutableListOf<ChannelMatch>()
        val byNameMatches = mutableListOf<ChannelMatch>()
        val nationalByNet = linkedMapOf<String, MutableList<ChannelMatch>>()

        for (m in matches) {
            val chLow = "${m.channel.name} ${m.matchedBroadcast}".lowercase()
            val hasHome = (homeAbbr.length >= 2 && chLow.contains(homeAbbr)) || (homeTok.length >= 3 && chLow.contains(homeTok))
            val hasAway = (awayAbbr.length >= 2 && chLow.contains(awayAbbr)) || (awayTok.length >= 3 && chLow.contains(awayTok))
            when {
                hasHome && hasAway -> byNameMatches.add(m)
                hasHome -> homeMatches.add(m)
                hasAway -> awayMatches.add(m)
                else -> {
                    val net = inferNetworkForBroadcast(m.matchedBroadcast)
                        ?: inferNetworkForChannel(m.channel)
                    val key = net?.name?.take(10) ?: "National"
                    nationalByNet.getOrPut(key) { mutableListOf() }.add(m)
                }
            }
        }

        val out = mutableListOf<MarketBucket>()
        if (homeMatches.isNotEmpty()) out.add(MarketBucket("home", homeName, "Home", homeMatches))
        if (awayMatches.isNotEmpty()) out.add(MarketBucket("away", awayName, "Away", awayMatches))
        nationalByNet.entries.take(2).forEach { (netName, list) ->
            out.add(MarketBucket("nat_$netName", netName, "National", list))
        }
        if (byNameMatches.isNotEmpty()) {
            out.add(MarketBucket("byname", "${game.awayTeam.abbreviation} @ ${game.homeTeam.abbreviation}", "By name", byNameMatches))
        }
        if (out.isEmpty()) {
            out.add(MarketBucket("all", "All Feeds", "Matched", matches))
        }
        return out
    }
}

object TvPrefs {
    private const val FILE = "bennys_tv_ui_prefs"
    private const val KEY_FOLLOWED_NETS = "followed_networks"
    private const val KEY_RECENT_SEARCHES = "recent_searches"

    @Volatile private var cachedFollowedNetworks: Set<String>? = null
    @Volatile private var cachedRecentSearches: List<String>? = null

    fun getFollowedNetworks(context: Context): Set<String> {
        cachedFollowedNetworks?.let { return it }
        val sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val raw = sp.getStringSet(KEY_FOLLOWED_NETS, null)
        return (raw?.toSet() ?: TvNetworkCatalog.DEFAULT_FOLLOWED).also {
            cachedFollowedNetworks = it
        }
    }

    fun setFollowedNetworks(context: Context, ids: Set<String>) {
        cachedFollowedNetworks = ids.toSet()
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_FOLLOWED_NETS, ids)
            .apply()
    }

    fun getRecentSearches(context: Context): List<String> {
        cachedRecentSearches?.let { return it }
        val sp = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val raw = sp.getString(KEY_RECENT_SEARCHES, "") ?: ""
        return raw.split("||").filter { it.isNotBlank() }.ifEmpty {
            listOf("Lakers", "ESPN", "NFL", "4K UHD")
        }.also { cachedRecentSearches = it }
    }

    fun pushRecentSearch(context: Context, query: String) {
        val q = query.trim()
        if (q.length < 2) return
        val cur = getRecentSearches(context).filterNot { it.equals(q, ignoreCase = true) }
        val next = (listOf(q) + cur).take(8)
        cachedRecentSearches = next
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RECENT_SEARCHES, next.joinToString("||"))
            .apply()
    }
}

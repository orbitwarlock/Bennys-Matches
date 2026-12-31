package com.apexsports.app.domain.model

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Serializable
enum class SportGroup(val label: String) {
    AMERICAN("American Sports"),
    SOCCER("Soccer"),
    COMBAT("Combat Sports"),
    MOTORSPORT("Motorsport"),
    TENNIS("Tennis"),
    GOLF("Golf"),
    OTHER("Other Sports")
}

@Serializable
enum class League(
    val id: String,
    val label: String,
    val fullName: String,
    val espnPath: String,
    val sportGroup: SportGroup,
    val isSoccer: Boolean = false,
    val defaultEnabled: Boolean = false
) {
    ALL("all", "ALL", "All Sports", "", SportGroup.OTHER, defaultEnabled = true),

    // American Sports
    NFL("nfl", "NFL", "NFL Football", "football/nfl", SportGroup.AMERICAN, defaultEnabled = true),
    NBA("nba", "NBA", "NBA Basketball", "basketball/nba", SportGroup.AMERICAN, defaultEnabled = true),
    WNBA("wnba", "WNBA", "WNBA Basketball", "basketball/wnba", SportGroup.AMERICAN, defaultEnabled = false),
    MLB("mlb", "MLB", "MLB Baseball", "baseball/mlb", SportGroup.AMERICAN, defaultEnabled = true),
    NHL("nhl", "NHL", "NHL Hockey", "hockey/nhl", SportGroup.AMERICAN, defaultEnabled = false),
    NCAAF("ncaaf", "NCAAF", "College Football", "football/college-football", SportGroup.AMERICAN, defaultEnabled = false),
    NCAAM("ncaam", "NCAAM", "Men's College Basketball", "basketball/mens-college-basketball", SportGroup.AMERICAN, defaultEnabled = false),
    NCAAW("ncaaw", "NCAAW", "Women's College Basketball", "basketball/womens-college-basketball", SportGroup.AMERICAN, defaultEnabled = false),

    // Soccer (Core & Default Enabled: EPL, La Liga, Liga MX, MLS, EFL Championship, UCL)
    EPL("epl", "EPL", "English Premier League", "soccer/eng.1", SportGroup.SOCCER, isSoccer = true, defaultEnabled = true),
    LALIGA("laliga", "La Liga", "La Liga", "soccer/esp.1", SportGroup.SOCCER, isSoccer = true, defaultEnabled = true),
    LIGAMX("ligamx", "Liga MX", "Liga MX", "soccer/mex.1", SportGroup.SOCCER, isSoccer = true, defaultEnabled = true),
    MLS("mls", "MLS", "Major League Soccer", "soccer/usa.1", SportGroup.SOCCER, isSoccer = true, defaultEnabled = true),
    BUNDESLIGA("bundesliga", "Bundesliga", "Bundesliga", "soccer/ger.1", SportGroup.SOCCER, isSoccer = true, defaultEnabled = false),
    SERIEA("seriea", "Serie A", "Serie A", "soccer/ita.1", SportGroup.SOCCER, isSoccer = true, defaultEnabled = false),
    LIGUE1("ligue1", "Ligue 1", "Ligue 1", "soccer/fra.1", SportGroup.SOCCER, isSoccer = true, defaultEnabled = false),
    EFL_CHAMP("championship", "EFL", "EFL Championship", "soccer/eng.2", SportGroup.SOCCER, isSoccer = true, defaultEnabled = true),
    UCL("ucl", "UCL", "UEFA Champions League", "soccer/uefa.champions", SportGroup.SOCCER, isSoccer = true, defaultEnabled = true),
    UEL("uel", "UEL", "UEFA Europa League", "soccer/uefa.europa", SportGroup.SOCCER, isSoccer = true, defaultEnabled = false),
    UECL("uecl", "UECL", "UEFA Conference League", "soccer/uefa.europa.conf", SportGroup.SOCCER, isSoccer = true, defaultEnabled = false),
    FA_CUP("facup", "FA Cup", "FA Cup", "soccer/eng.fa", SportGroup.SOCCER, isSoccer = true, defaultEnabled = false),
    CARABAO("carabao", "Carabao", "EFL Cup (Carabao Cup)", "soccer/eng.league_cup", SportGroup.SOCCER, isSoccer = true, defaultEnabled = false),
    COPA_DEL_REY("copadelrey", "Copa Rey", "Copa del Rey", "soccer/esp.copa_del_rey", SportGroup.SOCCER, isSoccer = true, defaultEnabled = false),
    DFB_POKAL("dfbpokal", "DFB-Pokal", "DFB-Pokal", "soccer/ger.dfb_pokal", SportGroup.SOCCER, isSoccer = true, defaultEnabled = false),
    COPPA_ITALIA("coppaitalia", "Coppa IT", "Coppa Italia", "soccer/ita.coppa_italia", SportGroup.SOCCER, isSoccer = true, defaultEnabled = false),
    INTL_FRIENDLY("intl", "INTL", "International Competitions", "soccer/fifa.friendly", SportGroup.SOCCER, isSoccer = true, defaultEnabled = false),
    WORLD_CUP("worldcup", "World Cup", "FIFA World Cup", "soccer/fifa.world", SportGroup.SOCCER, isSoccer = true, defaultEnabled = false),
    EURO("euro", "EURO", "UEFA European Championship", "soccer/uefa.euro", SportGroup.SOCCER, isSoccer = true, defaultEnabled = false),
    COPA_AMERICA("copaamerica", "Copa Am.", "Copa América", "soccer/conmebol.america", SportGroup.SOCCER, isSoccer = true, defaultEnabled = false),
    NATIONS_LEAGUE("nations", "UNL", "UEFA Nations League", "soccer/uefa.nations", SportGroup.SOCCER, isSoccer = true, defaultEnabled = false),
    SOCCER_ALL("soccer_all", "More Soccer", "All ESPN Soccer Leagues", "soccer/all", SportGroup.SOCCER, isSoccer = true, defaultEnabled = false),

    // Additional Sports
    F1("f1", "F1", "Formula 1", "racing/f1", SportGroup.MOTORSPORT, defaultEnabled = false),
    UFC("ufc", "UFC", "UFC / MMA", "mma/ufc", SportGroup.COMBAT, defaultEnabled = false),
    BOXING("boxing", "Boxing", "Professional Boxing", "boxing", SportGroup.COMBAT, defaultEnabled = false),
    ATP("atp", "ATP", "ATP Men's Tennis", "tennis/atp", SportGroup.TENNIS, defaultEnabled = false),
    WTA("wta", "WTA", "WTA Women's Tennis", "tennis/wta", SportGroup.TENNIS, defaultEnabled = false),
    PGA("pga", "PGA", "PGA Tour Golf", "golf/pga", SportGroup.GOLF, defaultEnabled = false);

    val isCombat: Boolean get() = sportGroup == SportGroup.COMBAT

    /** Public ESPN CDN logo URL for crisp league icons in the TV sidebar & picker grids. */
    val cdnLogoUrl: String?
        get() = when (this) {
            NFL -> "https://a.espncdn.com/i/teamlogos/leagues/500/nfl.png"
            NBA -> "https://a.espncdn.com/i/teamlogos/leagues/500/nba.png"
            WNBA -> "https://a.espncdn.com/i/teamlogos/leagues/500/wnba.png"
            MLB -> "https://a.espncdn.com/i/teamlogos/leagues/500/mlb.png"
            NHL -> "https://a.espncdn.com/i/teamlogos/leagues/500/nhl.png"
            NCAAF -> "https://a.espncdn.com/i/teamlogos/leagues/500/ncaa.png"
            NCAAM -> "https://a.espncdn.com/i/teamlogos/leagues/500/ncaa.png"
            NCAAW -> "https://a.espncdn.com/i/teamlogos/leagues/500/ncaa.png"
            EPL -> "https://a.espncdn.com/i/leaguelogos/soccer/500/23.png"
            LALIGA -> "https://a.espncdn.com/i/leaguelogos/soccer/500/15.png"
            LIGAMX -> "https://a.espncdn.com/i/leaguelogos/soccer/500/22.png"
            MLS -> "https://a.espncdn.com/i/leaguelogos/soccer/500/19.png"
            BUNDESLIGA -> "https://a.espncdn.com/i/leaguelogos/soccer/500/10.png"
            SERIEA -> "https://a.espncdn.com/i/leaguelogos/soccer/500/12.png"
            LIGUE1 -> "https://a.espncdn.com/i/leaguelogos/soccer/500/9.png"
            EFL_CHAMP -> "https://a.espncdn.com/i/leaguelogos/soccer/500/24.png"
            UCL -> "https://a.espncdn.com/i/leaguelogos/soccer/500/2.png"
            UEL -> "https://a.espncdn.com/i/leaguelogos/soccer/500/2310.png"
            UECL -> "https://a.espncdn.com/i/leaguelogos/soccer/500/20296.png"
            FA_CUP -> "https://a.espncdn.com/i/leaguelogos/soccer/500/40.png"
            CARABAO -> "https://a.espncdn.com/i/leaguelogos/soccer/500/41.png"
            COPA_DEL_REY -> "https://a.espncdn.com/i/leaguelogos/soccer/500/80.png"
            DFB_POKAL -> "https://a.espncdn.com/i/leaguelogos/soccer/500/2061.png"
            COPPA_ITALIA -> "https://a.espncdn.com/i/leaguelogos/soccer/500/2192.png"
            INTL_FRIENDLY -> "https://a.espncdn.com/i/leaguelogos/soccer/500/4.png"
            WORLD_CUP -> "https://a.espncdn.com/i/leaguelogos/soccer/500/4.png"
            EURO -> "https://a.espncdn.com/i/leaguelogos/soccer/500/186.png"
            COPA_AMERICA -> "https://a.espncdn.com/i/leaguelogos/soccer/500/83.png"
            NATIONS_LEAGUE -> "https://a.espncdn.com/i/leaguelogos/soccer/500/2394.png"
            F1 -> "https://a.espncdn.com/i/teamlogos/leagues/500/f1.png"
            UFC -> "https://a.espncdn.com/i/teamlogos/leagues/500/ufc.png"
            ATP -> "https://a.espncdn.com/i/teamlogos/leagues/500/atp.png"
            WTA -> "https://a.espncdn.com/i/teamlogos/leagues/500/wta.png"
            PGA -> "https://a.espncdn.com/i/teamlogos/leagues/500/pga.png"
            else -> null
        }

    companion object {
        val concreteLeagues: List<League> = entries.filter { it != ALL }
        /** Real selectable leagues for UI grids & sidebars (excludes aggregate "More Soccer" endpoint). */
        val selectableLeagues: List<League> = concreteLeagues.filter { it != SOCCER_ALL }
        val defaultEnabledIds: Set<String> = concreteLeagues.filter { it.defaultEnabled }.map { it.id }.toSet()
        val soccerLeagues: List<League> = concreteLeagues.filter { it.isSoccer && it != SOCCER_ALL }

        fun fromId(id: String): League? = entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
}

/**
 * Dynamic league descriptor enabling runtime soccer/provider leagues without rebuilding.
 */
@Serializable
data class CustomLeagueDefinition(
    val id: String,
    val slug: String,
    val label: String,
    val fullName: String,
    val sportGroup: SportGroup = SportGroup.SOCCER,
    val espnPath: String,
    val logoUrl: String? = null,
    val enabled: Boolean = true
)

@Serializable
enum class GameState {
    PRE,
    IN,
    POST;

    companion object {
        fun fromEspn(raw: String?): GameState = when (raw?.lowercase()) {
            "in" -> IN
            "post" -> POST
            else -> PRE
        }
    }
}

@Serializable
data class FavoriteTeam(
    val key: String,
    val leagueId: String,
    val teamId: String,
    val abbreviation: String,
    val displayName: String,
    val logoUrl: String? = null,
    val colorHex: String? = null,
    val isFighter: Boolean = false
)

@Serializable
data class TeamInfo(
    val id: String,
    val abbreviation: String,
    val displayName: String,
    val shortDisplayName: String,
    val logoUrl: String?,
    val colorHex: String?,
    val alternateColorHex: String?,
    val score: String,
    val record: String?,
    val isHome: Boolean,
    val isWinner: Boolean = false
) {
    fun favoriteKey(league: League): String =
        "${league.id}:${id.ifBlank { abbreviation.lowercase() }}"

    fun toFavoriteTeam(league: League): FavoriteTeam = FavoriteTeam(
        key = favoriteKey(league),
        leagueId = league.id,
        teamId = id,
        abbreviation = abbreviation,
        displayName = displayName,
        logoUrl = logoUrl,
        colorHex = colorHex,
        isFighter = league.isCombat
    )
}

@Serializable
data class BoutInfo(
    val id: String,
    val redCorner: String,
    val blueCorner: String,
    val redRecord: String? = null,
    val blueRecord: String? = null,
    val weightClass: String? = null,
    val scheduledRounds: Int? = null,
    val isTitleFight: Boolean = false,
    val cardSegment: String = "Main Card", // Prelim, Main Card, Main Event
    val startTimeLabel: String? = null,
    val isEstimatedTime: Boolean = false,
    val result: String? = null
)

@Serializable
data class F1DriverStanding(
    val position: Int,
    val code: String,
    val driverName: String,
    val constructorName: String,
    val points: String,
    val wins: Int
)

@Serializable
data class Game(
    val id: String,
    val league: League,
    val leagueSubtitle: String? = null,
    val leagueLogoUrl: String? = null,
    val state: GameState,
    val statusDetail: String,
    val shortDetail: String,
    val startTimeIso: String?,
    val startEpochMillis: Long?,
    val homeTeam: TeamInfo,
    val awayTeam: TeamInfo,
    val broadcasts: List<String>,
    val venue: String? = null,
    val sourceProvider: String = "ESPN",
    val isPpv: Boolean = false,
    val isEstimatedTime: Boolean = false,
    val eventTitle: String? = null,
    val bouts: List<BoutInfo> = emptyList(),
    val replayAvailable: Boolean = false,
    val oddsSummary: String? = null,
    val weatherSummary: String? = null
) {
    val isLive: Boolean get() = state == GameState.IN
    val isFinal: Boolean get() = state == GameState.POST
    val isUpcoming: Boolean get() = state == GameState.PRE
    val compositeKey: String get() = "${league.id}_$id"

    val displayMatchup: String
        get() = eventTitle?.takeIf { it.isNotBlank() }
            ?: "${awayTeam.abbreviation} @ ${homeTeam.abbreviation}"

    fun isStartingSoon(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (!isUpcoming) return false
        val start = startEpochMillis ?: return false
        val delta = start - nowMillis
        return delta in 0L..(90 * 60 * 1_000L)
    }

    fun hasFavoriteTeam(favoriteKeys: Set<String>): Boolean {
        if (homeTeam.favoriteKey(league) in favoriteKeys) return true
        if (awayTeam.favoriteKey(league) in favoriteKeys) return true
        return bouts.any { bout ->
            "${league.id}:${bout.redCorner.lowercase()}" in favoriteKeys ||
                "${league.id}:${bout.blueCorner.lowercase()}" in favoriteKeys
        }
    }

    fun formattedLocalStartTime(): String {
        val instant = startEpochMillis?.let { Instant.ofEpochMilli(it) }
            ?: startTimeIso?.let { raw ->
                val normalized = normalizeIsoInstant(raw)
                runCatching { Instant.parse(normalized) }.getOrNull()
            }
        if (instant != null) {
            val localDateTime = instant.atZone(ZoneId.systemDefault())
            return localDateTime.format(TIME_FORMATTER)
        }
        // Date-only event (e.g. Boxerbook "2026-12-29" with no announced ring-walk time yet)
        val dateOnly = startTimeIso?.trim()?.takeIf { it.length >= 10 && it[4] == '-' && it[7] == '-' }
            ?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
        if (dateOnly != null) {
            return "${dateOnly.format(DATE_ONLY_FORMATTER)} • TBA"
        }
        return shortDetail
    }

    companion object {
        private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")
        private val DATE_ONLY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d")

        private fun normalizeIsoInstant(raw: String): String {
            val s = raw.trim()
            return if (s.endsWith("Z") && s.contains('T') && s.count { it == ':' } == 1) {
                s.dropLast(1) + ":00Z"
            } else {
                s
            }
        }
    }
}

data class PeriodScore(
    val label: String,
    val awayScore: String,
    val homeScore: String
)

data class TeamStatComparison(
    val label: String,
    val awayValue: String,
    val homeValue: String
)

data class PlayByPlayItem(
    val id: String,
    val clock: String,
    val period: String,
    val text: String,
    val isScoringPlay: Boolean = false
)

data class WinProbability(
    val awayPercent: Int,
    val homePercent: Int
)

data class PlayerLeaderEntry(
    val name: String,
    val jersey: String? = null,
    val headshotUrl: String? = null,
    val value: String
)

data class PlayerLeaderComparison(
    val category: String,
    val awayLeader: PlayerLeaderEntry?,
    val homeLeader: PlayerLeaderEntry?
)

data class RecentFormGame(
    val result: String, // "W", "L", "D", "T"
    val score: String,
    val opponent: String,
    val isHome: Boolean
)

data class PlayerInjury(
    val name: String,
    val status: String,
    val detail: String,
    val headshotUrl: String? = null
)

data class StandingRow(
    val teamId: String,
    val abbreviation: String,
    val name: String,
    val logoUrl: String?,
    val groupName: String,
    val rank: Int,
    val statsSummary: String,
    val isHighlighted: Boolean = false,
    val wins: String? = null,
    val losses: String? = null,
    val draws: String? = null,
    val pct: String? = null,
    val gamesBehind: String? = null,
    val points: String? = null,
    val teamColorHex: String? = null
)

data class EventDetail(
    val game: Game,
    val periodScores: List<PeriodScore> = emptyList(),
    val statComparisons: List<TeamStatComparison> = emptyList(),
    val playByPlay: List<PlayByPlayItem> = emptyList(),
    val standings: List<StandingRow> = emptyList(),
    val f1Standings: List<F1DriverStanding> = emptyList(),
    val notes: List<String> = emptyList(),
    val winProbability: WinProbability? = null,
    val oddsSummary: String? = null,
    val seasonSeries: String? = null,
    val topPlayers: List<PlayerLeaderComparison> = emptyList(),
    val lastFiveGames: Map<String, List<RecentFormGame>> = emptyMap(),
    val injuries: Map<String, List<PlayerInjury>> = emptyMap(),
    val seasonStats: List<TeamStatComparison> = emptyList()
)

data class DateOption(
    val date: LocalDate,
    val label: String
) {
    val espnParam: String
        get() = date.format(ESPN_DATE_FORMATTER)

    companion object {
        private val ESPN_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")
        private val SHORT_DAY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE M/d")

        fun defaultWindow(today: LocalDate = LocalDate.now()): List<DateOption> = listOf(
            DateOption(today.minusDays(2), today.minusDays(2).format(SHORT_DAY_FORMATTER)),
            DateOption(today.minusDays(1), "Yesterday"),
            DateOption(today, "Today"),
            DateOption(today.plusDays(1), "Tomorrow"),
            DateOption(today.plusDays(2), today.plusDays(2).format(SHORT_DAY_FORMATTER)),
            DateOption(today.plusDays(3), today.plusDays(3).format(SHORT_DAY_FORMATTER))
        )

        fun forDate(date: LocalDate, today: LocalDate = LocalDate.now()): DateOption {
            val label = when (date) {
                today -> "Today"
                today.minusDays(1) -> "Yesterday"
                today.plusDays(1) -> "Tomorrow"
                else -> date.format(SHORT_DAY_FORMATTER)
            }
            return DateOption(date, label)
        }
    }
}

@Serializable
data class ReminderItem(
    val id: String,
    val eventId: String,
    val leagueId: String,
    val title: String,
    val startEpochMillis: Long,
    val minutesBefore: Int,
    val isTeamAuto: Boolean = false
)

@Serializable
data class DiagnosticEntry(
    val id: Long = 0,
    val timestampMillis: Long,
    val category: String,
    val message: String,
    val isError: Boolean = false
)

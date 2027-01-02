package com.apexsports.app.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexsports.app.data.repository.EspnRepository
import com.apexsports.app.data.repository.TeamScheduleResult
import com.apexsports.app.domain.model.EventDetail
import com.apexsports.app.domain.model.StandingRow
import com.apexsports.app.domain.model.Game
import com.apexsports.app.ui.theme.TabularTextStyles
import com.apexsports.app.ui.theme.parseHexColor
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class ScoreBoxTeamTab(val label: String) {
    GAMES("Games"),
    STATS("Stats"),
    STANDINGS("Standings")
}

/**
 * Exact ScoreBoxTV Team Page (Video 0, 0:06 – 0:08 — Denver Broncos style):
 * - Left vivid team-color summary panel: big logo, City + bold Name, standing, L/W/W/W/L form squares,
 *   2-column team stats grid, and bottom league pill
 * - Right main content panel: Purple active tab pill (`Games` / `Stats` / `Standings`), `Refresh games`,
 *   clock, and wide `Recent` / `This week` / `Later` matchup rows!
 */
@Composable
fun TvStatsScreen(
    game: Game,
    focusAwayTeam: Boolean = true,
    espnRepository: EspnRepository,
    allGames: List<Game> = emptyList(),
    hasMatchedChannel: Boolean,
    isFollowing: Boolean = false,
    onToggleFollow: (() -> Unit)? = null,
    onWatch: (() -> Unit)?,
    onOpenGame: ((Game) -> Unit)? = null,
    onBack: () -> Unit
) {
    val isPlaceholderGame = game.id.startsWith("team_sched_")
    val focusTeam = if (focusAwayTeam) game.awayTeam else game.homeTeam
    var detail by remember(game.compositeKey) { mutableStateOf<EventDetail?>(null) }
    var teamSchedule by remember(game.league, focusTeam.id) { mutableStateOf(TeamScheduleResult()) }
    var fallbackStandings by remember(game.league, focusTeam.id) { mutableStateOf<List<StandingRow>>(emptyList()) }
    var loadingDetail by remember(game.compositeKey) { mutableStateOf(true) }
    var loadingSchedule by remember(game.league, focusTeam.id) { mutableStateOf(true) }
    var activeTab by remember { mutableStateOf(ScoreBoxTeamTab.GAMES) }
    val gamesListState = rememberLazyListState()
    val statsListState = rememberLazyListState()
    val standingsListState = rememberLazyListState()

    val teamBase = remember(focusTeam.colorHex) {
        vividTeamColor(parseHexColor(focusTeam.colorHex, Color(0xFF1D4E7A)), Color(0xFF1D4E7A))
    }
    val teamPanelBrush = remember(teamBase) {
        Brush.verticalGradient(
            0.0f to teamBase,
            0.6f to darkenColor(teamBase, 0.55f),
            1.0f to Color(0xFF0E121B)
        )
    }
    val city = remember(focusTeam.displayName, game.league) {
        focusTeam.displayName.substringBeforeLast(" ", "").ifBlank { game.league.label }
    }
    val nickname = focusTeam.shortDisplayName.ifBlank { focusTeam.displayName }

    BackHandler(onBack = onBack)

    val initialTabFocus = remember { FocusRequester() }
    LaunchedEffect(game.compositeKey) {
        withFrameNanos { }
        withFrameNanos { }
        runCatching { initialTabFocus.requestFocus() }
        if (!isPlaceholderGame) {
            loadingDetail = true
            detail = runCatching { espnRepository.fetchEventDetail(game) }.getOrNull()
            loadingDetail = false
        }
    }

    LaunchedEffect(game.league, focusTeam.id, isPlaceholderGame) {
        if (isPlaceholderGame) {
            loadingDetail = true
            fallbackStandings = runCatching {
                espnRepository.fetchLeagueStandings(game.league, setOf(focusTeam.id))
            }.getOrDefault(emptyList())
            loadingDetail = false
        }
    }

    LaunchedEffect(game.league, focusTeam.id, focusTeam.displayName) {
        loadingSchedule = true
        teamSchedule = runCatching {
            espnRepository.fetchTeamSchedule(game.league, focusTeam.id, focusTeam.displayName)
        }.getOrDefault(TeamScheduleResult())
        loadingSchedule = false
    }

    // Prefer full ESPN season schedule & results; fall back to today's slate if offline/empty.
    val localMatches = remember(allGames, focusTeam.id, focusTeam.abbreviation, game.compositeKey, isPlaceholderGame) {
        val hits = allGames.filter { g ->
            (focusTeam.id.isNotBlank() && (g.awayTeam.id == focusTeam.id || g.homeTeam.id == focusTeam.id)) ||
                g.awayTeam.abbreviation.equals(focusTeam.abbreviation, ignoreCase = true) ||
                g.homeTeam.abbreviation.equals(focusTeam.abbreviation, ignoreCase = true)
        }
        val seed = if (isPlaceholderGame) emptyList() else listOf(game)
        (if (hits.isNotEmpty()) hits else seed).distinctBy { it.compositeKey }
    }
    val recentGames = remember(teamSchedule.pastResults, localMatches) {
        teamSchedule.pastResults.ifEmpty { localMatches.filter { it.isFinal }.sortedByDescending { it.startEpochMillis ?: 0L } }.take(12)
    }
    val upcomingGames = remember(teamSchedule.upcomingGames, localMatches) {
        teamSchedule.upcomingGames.ifEmpty { localMatches.filter { it.isLive || it.isUpcoming }.sortedBy { it.startEpochMillis ?: Long.MAX_VALUE } }.take(15)
    }
    val lastFiveForm = remember(recentGames, focusTeam.id, focusTeam.abbreviation) {
        recentGames.take(5).reversed().map { g ->
            val isAway = (focusTeam.id.isNotBlank() && g.awayTeam.id == focusTeam.id) ||
                g.awayTeam.abbreviation.equals(focusTeam.abbreviation, ignoreCase = true)
            val teamScore = (if (isAway) g.awayTeam.score else g.homeTeam.score).toIntOrNull()
            val oppScore = (if (isAway) g.homeTeam.score else g.awayTeam.score).toIntOrNull()
            when {
                teamScore == null || oppScore == null -> "–"
                teamScore > oppScore -> "W"
                teamScore < oppScore -> "L"
                else -> "D"
            }
        }
    }

    Row(modifier = Modifier.fillMaxSize().background(TvTokens.Background)) {
        // LEFT-MIDDLE: Vivid Team Summary Panel (Video 0 0:06 exact!)
        Column(
            modifier = Modifier
                .width(268.dp)
                .fillMaxHeight()
                .background(teamPanelBrush)
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TvCornerPill("Back", Icons.Rounded.ChevronLeft, onClick = onBack)

                TvTeamLogoBadge(focusTeam.logoUrl, size = 76.dp, fallbackLabel = focusTeam.abbreviation)

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(city, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.85f))
                    Text(nickname.uppercase(), fontSize = 26.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val recordLine = listOfNotNull(
                        teamSchedule.recordSummary?.takeIf { it.isNotBlank() } ?: focusTeam.record?.takeIf { it.isNotBlank() },
                        teamSchedule.standingSummary?.takeIf { it.isNotBlank() }
                    ).joinToString(" · ")
                    if (recordLine.isNotBlank()) {
                        Text(recordLine, style = TabularTextStyles.record, fontSize = 12.sp, color = Color.White.copy(alpha = 0.88f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (lastFiveForm.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 6.dp)) {
                            lastFiveForm.forEach { res ->
                                val badgeBg = when (res) {
                                    "W" -> TvTokens.Verified
                                    "L" -> TvTokens.Live
                                    else -> Color.White.copy(alpha = 0.25f)
                                }
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(badgeBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(res, fontSize = 10.sp, fontWeight = FontWeight.Black, color = if (res == "W") Color(0xFF052E16) else Color.White)
                                }
                            }
                        }
                    }
                }

                // Follow button right on the team panel
                if (onToggleFollow != null) {
                    TvFollowPill(isFollowing = isFollowing, onClick = onToggleFollow)
                }

                HorizontalDivider(thickness = 0.75.dp, color = Color.White.copy(alpha = 0.16f))

                // Crisp 2-col stats preview from ESPN matchup detail
                val statsPairs = remember(detail) { detail?.statComparisons.orEmpty().take(6).chunked(2) }
                if (statsPairs.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        statsPairs.forEach { pair ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { s ->
                                    Column(Modifier.weight(1f)) {
                                        Text(s.label, fontSize = 10.sp, color = Color.White.copy(alpha = 0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(if (focusAwayTeam) s.awayValue else s.homeValue, style = TabularTextStyles.clock, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    Text(
                        text = game.venue ?: "Full matchup stats appear once the game begins.",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.75f)
                    )
                }
            }

            // Bottom league pill footer
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(TvTokens.RadiusFull))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                TvSmallLogo(game.league.cdnLogoUrl, size = 18.dp, fallbackLabel = game.league.label)
                Text(game.league.label.uppercase(), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }

        // RIGHT: Games Schedule / Stats / Standings Panel
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(TvTokens.Background)
                .padding(horizontal = 24.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top bar: Purple active tab pill + Refresh + Clock
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScoreBoxTeamTab.entries.forEachIndexed { idx, tab ->
                        TvStitchFilterPill(
                            label = tab.label,
                            selected = activeTab == tab,
                            modifier = if (idx == 0) Modifier.focusRequester(initialTabFocus) else Modifier
                        ) { activeTab = tab }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (onWatch != null && (hasMatchedChannel || game.isFinal)) {
                        TvCornerPill(if (game.isFinal) "Watch replay" else "Watch live", primary = true, onClick = onWatch)
                    }
                    TvClockPill(alpha = 1f)
                }
            }

            if ((loadingDetail && activeTab != ScoreBoxTeamTab.GAMES) || (loadingSchedule && activeTab == ScoreBoxTeamTab.GAMES && recentGames.isEmpty() && upcomingGames.isEmpty())) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = TvTokens.PrimaryContainer, strokeWidth = 3.dp)
                }
            } else {
                when (activeTab) {
                    ScoreBoxTeamTab.GAMES -> {
                        LazyColumn(
                            state = gamesListState,
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 18.dp)
                        ) {
                            if (upcomingGames.isNotEmpty()) {
                                item(key = "hdr_upcoming", contentType = "section_hdr") {
                                    Text("Schedule (${upcomingGames.size})", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurfaceVariant)
                                }
                                items(upcomingGames, key = { "tc_${it.compositeKey}" }, contentType = { "team_game" }) { cg ->
                                    ScoreBoxTeamScheduleRow(cg, focusTeam.id, focusTeam.abbreviation) { onOpenGame?.invoke(cg) }
                                }
                            }
                            if (recentGames.isNotEmpty()) {
                                item(key = "hdr_recent", contentType = "section_hdr") {
                                    Text("Recent results (${recentGames.size})", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurfaceVariant, modifier = Modifier.padding(top = if (upcomingGames.isNotEmpty()) 8.dp else 0.dp))
                                }
                                items(recentGames, key = { "tr_${it.compositeKey}" }, contentType = { "team_game" }) { rg ->
                                    ScoreBoxTeamScheduleRow(rg, focusTeam.id, focusTeam.abbreviation) { onOpenGame?.invoke(rg) }
                                }
                            }
                            if (upcomingGames.isEmpty() && recentGames.isEmpty()) {
                                item(key = "empty_sched", contentType = "empty") {
                                    Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("No schedule or results found yet for ${focusTeam.displayName}.", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TvTokens.OnSurface)
                                        Text("Check your connection or try another team.", fontSize = 12.5.sp, color = TvTokens.OnSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }

                    ScoreBoxTeamTab.STATS -> {
                        val stats = detail?.statComparisons.orEmpty()
                        if (stats.isEmpty()) {
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Text("Team comparison stats appear once this game starts.", color = TvTokens.OnSurfaceVariant)
                            }
                        } else {
                            LazyColumn(
                                state = statsListState,
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(bottom = 18.dp)
                            ) {
                                itemsIndexed(stats, key = { idx, it -> "st_${idx}_${it.label}" }, contentType = { _, _ -> "stat_row" }) { _, s ->
                                    var focused by remember { mutableStateOf(false) }
                                    val frac = remember(s.awayValue, s.homeValue) {
                                        val aV = s.awayValue.trim().removeSuffix("%").substringBefore("/").toFloatOrNull() ?: 0f
                                        val hV = s.homeValue.trim().removeSuffix("%").substringBefore("/").toFloatOrNull() ?: 0f
                                        (aV / (aV + hV).coerceAtLeast(1f)).coerceIn(0.06f, 0.94f)
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(TvTokens.RadiusMd))
                                            .background(if (focused) TvTokens.SurfaceContainerHighest else TvTokens.SurfaceContainer)
                                            .border(
                                                width = if (focused) 2.5.dp else 1.dp,
                                                color = if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant.copy(alpha = 0.35f),
                                                shape = RoundedCornerShape(TvTokens.RadiusMd)
                                            )
                                            .tvFocusableClick(onClick = {}, onFocusedChange = { focused = it })
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(s.awayValue, fontFamily = TvTokens.MonoFamily, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                                            Text(s.label, fontSize = 12.5.sp, color = TvTokens.OnSurfaceVariant)
                                            Text(s.homeValue, fontFamily = TvTokens.MonoFamily, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                                        }
                                        Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)).background(TvTokens.SurfaceContainerHighest)) {
                                            Box(Modifier.fillMaxWidth(frac).height(7.dp).clip(RoundedCornerShape(4.dp)).background(TvTokens.PrimaryContainer))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    ScoreBoxTeamTab.STANDINGS -> {
                        val rows = detail?.standings.orEmpty().ifEmpty { fallbackStandings }
                        if (rows.isEmpty()) {
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Text("No standings available for ${game.league.label}.", color = TvTokens.OnSurfaceVariant)
                            }
                        } else {
                            LazyColumn(
                                state = standingsListState,
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(bottom = 24.dp)
                            ) {
                                items(rows, key = { "${it.groupName}_${it.teamId}" }, contentType = { "standing_row" }) { r ->
                                    var focused by remember { mutableStateOf(false) }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(TvTokens.RadiusMd))
                                            .background(
                                                when {
                                                    focused -> TvTokens.SurfaceContainerHighest
                                                    r.isHighlighted -> TvTokens.SecondaryContainer
                                                    else -> TvTokens.SurfaceContainer
                                                }
                                            )
                                            .border(
                                                width = if (focused) 2.5.dp else if (r.isHighlighted) 1.5.dp else 1.dp,
                                                color = when {
                                                    focused -> TvTokens.FocusRing
                                                    r.isHighlighted -> TvTokens.Primary
                                                    else -> TvTokens.OutlineVariant.copy(alpha = 0.35f)
                                                },
                                                shape = RoundedCornerShape(TvTokens.RadiusMd)
                                            )
                                            .tvFocusableClick(onClick = {}, onFocusedChange = { focused = it })
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text("${r.rank}", fontFamily = TvTokens.MonoFamily, fontSize = 12.sp, color = TvTokens.OnSurfaceVariant, modifier = Modifier.width(24.dp))
                                        TvSmallLogo(r.logoUrl, size = 22.dp)
                                        Text(r.name, fontSize = 14.sp, fontWeight = if (r.isHighlighted || focused) FontWeight.Bold else FontWeight.SemiBold, color = TvTokens.OnSurface, modifier = Modifier.weight(1f), maxLines = 1)
                                        Text(r.statsSummary, fontFamily = TvTokens.MonoFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScoreBoxTeamScheduleRow(g: Game, focusTeamId: String, focusAbbr: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val isAwayFocus = (focusTeamId.isNotBlank() && g.awayTeam.id == focusTeamId) ||
        g.awayTeam.abbreviation.equals(focusAbbr, ignoreCase = true)
    val focusScore = (if (isAwayFocus) g.awayTeam.score else g.homeTeam.score).toIntOrNull()
    val oppScore = (if (isAwayFocus) g.homeTeam.score else g.awayTeam.score).toIntOrNull()
    val outcome = when {
        !g.isFinal || focusScore == null || oppScore == null -> null
        focusScore > oppScore -> "W"
        focusScore < oppScore -> "L"
        else -> "D"
    }
    val opp = if (isAwayFocus) g.homeTeam else g.awayTeam
    val (oppBg, oppFg) = remember(opp.colorHex) {
        val c = vividTeamColor(parseHexColor(opp.colorHex, TvTokens.SurfaceContainerHigh), TvTokens.SurfaceContainerHigh)
        val bg = darkenColor(c, 0.72f)
        bg to contrastTextOn(bg)
    }
    val dateLabel = remember(g.startEpochMillis) {
        g.startEpochMillis?.let {
            Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(SB_TM_DATE_FMT)
        }.orEmpty()
    }
    val dateTimeLabel = remember(g.startEpochMillis) {
        g.startEpochMillis?.let {
            Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(SB_TM_DATETIME_FMT)
        } ?: g.formattedLocalStartTime()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tvFocusScale(focused, 1.02f)
            .clip(RoundedCornerShape(TvTokens.RadiusLg))
            .background(if (focused) TvTokens.SurfaceContainerHighest else TvTokens.SurfaceContainer)
            .border(if (focused) 3.dp else 1.dp, if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant.copy(alpha = 0.5f), RoundedCornerShape(TvTokens.RadiusLg))
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = if (isAwayFocus) "@" else "vs",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = TvTokens.OnSurfaceVariant,
            modifier = Modifier.width(24.dp)
        )
        // Team-color badge block for opponent
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(10.dp))
                .background(oppBg)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            TvSmallLogo(opp.logoUrl, size = 28.dp, fallbackLabel = opp.abbreviation)
            Column {
                Text(opp.displayName, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = oppFg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                opp.record?.takeIf { it.isNotBlank() }?.let { rec ->
                    Text(rec, style = TabularTextStyles.record, fontSize = 11.sp, color = oppFg.copy(alpha = 0.8f))
                }
            }
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (g.isFinal) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (outcome != null) {
                        Text(
                            text = outcome,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = when (outcome) {
                                "W" -> TvTokens.Verified
                                "L" -> TvTokens.Live
                                else -> TvTokens.OnSurfaceVariant
                            }
                        )
                    }
                    Text("${g.awayTeam.score}–${g.homeTeam.score}", style = TabularTextStyles.clock, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                }
                Text(if (dateLabel.isNotBlank()) "$dateLabel · Final" else "Final", fontSize = 11.sp, color = TvTokens.OnSurfaceVariant)
            } else {
                Text(
                    text = if (g.isLive) "● ${g.shortDetail.ifBlank { "Live" }}" else dateTimeLabel,
                    style = TabularTextStyles.clock,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (g.isLive) TvTokens.Live else TvTokens.OnSurface
                )
                Text(g.broadcasts.firstOrNull().orEmpty().ifBlank { g.venue.orEmpty() }, fontSize = 11.sp, color = TvTokens.OnSurfaceVariant, maxLines = 1)
            }
        }
    }
}

private val SB_TM_CLOCK_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")
private val SB_TM_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d")
private val SB_TM_DATETIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d · h:mm a")

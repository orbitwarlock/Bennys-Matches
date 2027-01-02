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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.League
import com.apexsports.app.ui.theme.TabularTextStyles
import com.apexsports.app.ui.theme.parseHexColor
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class ScoreBoxLeagueTab(val label: String) {
    SCHEDULE("Schedule"),
    RESULTS("Results")
}

/**
 * Exact ScoreBoxTV League Page (Video 1, 00:02 – 00:07 — EFL Championship style):
 * - Left panel: vivid blue/purple vertical gradient, circular back button, league badge, HUGE title & sport label
 * - Right panel: purple active tab pill (`Schedule` / `Results`), `Refresh games`, clock, and signature
 *   dual solid team-color `vs` rows (away color block + logo/record | `vs` | home color block + logo/record | time/network/venue)!
 */
private val SB_LG_PANEL_BRUSH: Brush = Brush.verticalGradient(
    0.0f to Color(0xFF1E3A8A),
    0.55f to Color(0xFF3B1F7E),
    1.0f to Color(0xFF11131B)
)

@Composable
fun TvLeaguePageScreen(
    league: League,
    games: List<Game>,
    favoriteTeamKeys: Set<String>,
    initialFocusRequester: FocusRequester = remember { FocusRequester() },
    onRefresh: () -> Unit,
    onOpenGame: (Game) -> Unit,
    onBack: () -> Unit
) {
    var activeTab by remember { mutableStateOf(ScoreBoxLeagueTab.SCHEDULE) }

    LaunchedEffect(league) {
        withFrameNanos { }
        withFrameNanos { }
        runCatching { initialFocusRequester.requestFocus() }
    }

    BackHandler(onBack = onBack)

    val leagueGames = remember(games, league) { games.filter { it.league == league } }
    val scheduleList = remember(leagueGames) { leagueGames.filter { it.isLive || it.isUpcoming } }
    val resultsList = remember(leagueGames) { leagueGames.filter { it.isFinal } }
    val liveCount = remember(leagueGames) { leagueGames.count { it.isLive } }
    val shownList = if (activeTab == ScoreBoxLeagueTab.SCHEDULE) {
        scheduleList.ifEmpty { resultsList }
    } else {
        resultsList
    }
    val listState = rememberLazyListState()
    LaunchedEffect(league, activeTab) { listState.scrollToItem(0) }

    Row(modifier = Modifier.fillMaxSize().background(TvTokens.Background)) {
        // LEFT: Vivid Blue-Purple Vertical Gradient League Panel (Video 1 00:02 exact!)
        Column(
            modifier = Modifier
                .width(248.dp)
                .fillMaxHeight()
                .background(SB_LG_PANEL_BRUSH)
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            TvCornerPill("Back", Icons.Rounded.ChevronLeft, onClick = onBack)
            Spacer(Modifier.height(10.dp))
            TvSmallLogo(league.cdnLogoUrl, size = 76.dp, fallbackLabel = league.label)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(league.fullName, fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.Black, color = Color.White)
                Text(
                    text = if (league.isSoccer) "Soccer" else if (league.isCombat) "Combat Sports" else "Pro Sports",
                    fontSize = 13.5.sp,
                    color = Color.White.copy(alpha = 0.78f)
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = "$liveCount live · ${leagueGames.size} today",
                style = TabularTextStyles.clock,
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.75f)
            )
        }

        // RIGHT: Schedule / Results Dual-Color Matchup List
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(TvTokens.Background)
                .padding(horizontal = 24.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TvStitchFilterPill(
                        "Schedule",
                        activeTab == ScoreBoxLeagueTab.SCHEDULE,
                        modifier = Modifier.focusRequester(initialFocusRequester)
                    ) { activeTab = ScoreBoxLeagueTab.SCHEDULE }
                    TvStitchFilterPill("Results", activeTab == ScoreBoxLeagueTab.RESULTS) { activeTab = ScoreBoxLeagueTab.RESULTS }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvCornerPill("Refresh games", Icons.Rounded.Refresh, onClick = onRefresh)
                    TvClockPill(alpha = 1f)
                }
            }

            if (shownList.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("No ${activeTab.label.lowercase()} for ${league.label} on this date.", color = TvTokens.OnSurfaceVariant, fontSize = 15.sp)
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 22.dp)
                ) {
                    items(shownList, key = { "lgm_${it.compositeKey}" }, contentType = { "league_match" }) { g ->
                        ScoreBoxDualColorVsRow(g) { onOpenGame(g) }
                    }
                }
            }
        }
    }
}

/**
 * Signature ScoreBoxTV EFL Championship matchup row:
 * [Solid Away Color Block (Logo, Name, Record)] [ vs ] [Solid Home Color Block (Logo, Name, Record)] [Time · Network · Venue]
 */
@Composable
private fun ScoreBoxDualColorVsRow(g: Game, onClick: () -> Unit) {
    var focused by remember(g.compositeKey) { mutableStateOf(false) }
    val (awayBg, homeBg, awayFg, homeFg) = remember(g.awayTeam.colorHex, g.homeTeam.colorHex) {
        val awayC = vividTeamColor(parseHexColor(g.awayTeam.colorHex, Color(0xFF1E3A8A)), Color(0xFF1E3A8A))
        val homeC = vividTeamColor(parseHexColor(g.homeTeam.colorHex, Color(0xFF7F1D1D)), Color(0xFF7F1D1D))
        val aBg = darkenColor(awayC, 0.85f)
        val hBg = darkenColor(homeC, 0.85f)
        arrayOf(aBg, hBg, contrastTextOn(aBg), contrastTextOn(hBg))
    }
    val statusText = remember(g.compositeKey, g.isLive, g.isFinal, g.shortDetail, g.startTimeIso) {
        when {
            g.isLive -> "● ${g.shortDetail.ifBlank { "Live" }}"
            g.isFinal -> "Final"
            else -> g.formattedLocalStartTime()
        }
    }
    val metaText = remember(g.broadcasts, g.venue, g.league) {
        listOfNotNull(
            g.broadcasts.firstOrNull()?.takeIf { it.isNotBlank() },
            g.venue?.takeIf { it.isNotBlank() }
        ).joinToString(" · ").ifBlank { g.league.label }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .tvFocusScale(focused, 1.015f)
            .clip(RoundedCornerShape(TvTokens.RadiusMd))
            .background(if (focused) TvTokens.SurfaceContainerHighest else TvTokens.SurfaceContainer)
            .border(
                width = if (focused) 3.dp else 1.dp,
                color = if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant.copy(alpha = 0.4f),
                shape = RoundedCornerShape(TvTokens.RadiusMd)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it }),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Away color block
        Row(
            modifier = Modifier.weight(1f).fillMaxHeight().background(awayBg).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                TvSmallLogo(g.awayTeam.logoUrl, size = 24.dp, fallbackLabel = g.awayTeam.abbreviation)
                Column {
                    Text(g.awayTeam.shortDisplayName, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = awayFg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    g.awayTeam.record?.takeIf { it.isNotBlank() }?.let { r ->
                        Text(r, style = TabularTextStyles.record, fontSize = 9.5.sp, color = awayFg.copy(alpha = 0.78f))
                    }
                }
            }
            if (!g.isUpcoming) {
                Text(g.awayTeam.score, style = TabularTextStyles.scoreLarge, fontSize = 18.sp, fontWeight = FontWeight.Black, color = awayFg)
            }
        }

        // Center "vs" divider
        Box(
            modifier = Modifier.width(34.dp).fillMaxHeight().background(Color(0xFF0E1018)),
            contentAlignment = Alignment.Center
        ) {
            Text(if (g.isUpcoming) "vs" else "–", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurfaceVariant)
        }

        // Home color block
        Row(
            modifier = Modifier.weight(1f).fillMaxHeight().background(homeBg).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (!g.isUpcoming) {
                Text(g.homeTeam.score, style = TabularTextStyles.scoreLarge, fontSize = 18.sp, fontWeight = FontWeight.Black, color = homeFg)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f)) {
                    Text(g.homeTeam.shortDisplayName, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = homeFg, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
                    g.homeTeam.record?.takeIf { it.isNotBlank() }?.let { r ->
                        Text(r, style = TabularTextStyles.record, fontSize = 9.5.sp, color = homeFg.copy(alpha = 0.78f))
                    }
                }
                TvSmallLogo(g.homeTeam.logoUrl, size = 24.dp, fallbackLabel = g.homeTeam.abbreviation)
            }
        }

        // Far right: Kickoff / Network / Venue
        Column(
            modifier = Modifier.width(156.dp).fillMaxHeight().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = statusText,
                style = TabularTextStyles.clock,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = if (g.isLive) TvTokens.Live else TvTokens.OnSurface,
                maxLines = 1
            )
            Text(
                text = metaText,
                fontSize = 10.sp,
                color = TvTokens.OnSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private val SB_LG_CLOCK_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

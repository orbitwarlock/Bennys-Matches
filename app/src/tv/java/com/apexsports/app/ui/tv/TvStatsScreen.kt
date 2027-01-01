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
import com.apexsports.app.domain.model.EventDetail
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
    var detail by remember(game.compositeKey) { mutableStateOf<EventDetail?>(null) }
    var loading by remember(game.compositeKey) { mutableStateOf(true) }
    var activeTab by remember { mutableStateOf(ScoreBoxTeamTab.GAMES) }
    var clockLabel by remember {
        mutableStateOf(Instant.now().atZone(ZoneId.systemDefault()).format(SB_TM_CLOCK_FMT))
    }

    val focusTeam = if (focusAwayTeam) game.awayTeam else game.homeTeam
    val teamBase = remember(focusTeam.colorHex) {
        vividTeamColor(parseHexColor(focusTeam.colorHex, Color(0xFF1D4E7A)), Color(0xFF1D4E7A))
    }
    val city = focusTeam.displayName.substringBeforeLast(" ", "").ifBlank { game.league.label }
    val nickname = focusTeam.shortDisplayName.ifBlank { focusTeam.displayName }

    BackHandler(onBack = onBack)

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            clockLabel = Instant.now().atZone(ZoneId.systemDefault()).format(SB_TM_CLOCK_FMT)
        }
    }

    val initialTabFocus = remember { FocusRequester() }
    LaunchedEffect(game.compositeKey) {
        withFrameNanos { }
        withFrameNanos { }
        runCatching { initialTabFocus.requestFocus() }
        loading = true
        detail = runCatching { espnRepository.fetchEventDetail(game) }.getOrNull()
        loading = false
    }

    val teamGames = remember(allGames, focusTeam.abbreviation, game.compositeKey) {
        val hits = allGames.filter { g ->
            g.awayTeam.abbreviation.equals(focusTeam.abbreviation, ignoreCase = true) ||
                g.homeTeam.abbreviation.equals(focusTeam.abbreviation, ignoreCase = true)
        }
        (if (hits.isNotEmpty()) hits else listOf(game)).distinctBy { it.compositeKey }
    }
    val recentGames = remember(teamGames) { teamGames.filter { it.isFinal } }
    val currentGames = remember(teamGames) { teamGames.filter { it.isLive || it.isUpcoming } }

    Row(modifier = Modifier.fillMaxSize().background(TvTokens.Background)) {
        // LEFT-MIDDLE: Vivid Team Summary Panel (Video 0 0:06 exact!)
        Column(
            modifier = Modifier
                .width(268.dp)
                .fillMaxHeight()
                .background(
                    Brush.verticalGradient(
                        0.0f to teamBase,
                        0.6f to darkenColor(teamBase, 0.55f),
                        1.0f to Color(0xFF0E121B)
                    )
                )
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TvCornerPill("Back", Icons.Rounded.ChevronLeft, onClick = onBack)

                TvSmallLogo(focusTeam.logoUrl, size = 68.dp, fallbackLabel = focusTeam.abbreviation)

                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(city, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.85f))
                    Text(nickname.uppercase(), fontSize = 26.sp, fontWeight = FontWeight.Black, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    focusTeam.record?.takeIf { it.isNotBlank() }?.let { rec ->
                        Text(rec, style = TabularTextStyles.record, fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.85f))
                    }
                }

                // Follow button right on the team panel
                if (onToggleFollow != null) {
                    TvFollowPill(isFollowing = isFollowing, onClick = onToggleFollow)
                }

                HorizontalDivider(thickness = 0.75.dp, color = Color.White.copy(alpha = 0.16f))

                // Crisp 2-col stats preview from ESPN matchup detail
                val statsList = detail?.statComparisons.orEmpty().take(6)
                if (statsList.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        statsList.chunked(2).forEach { pair ->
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
                    TvStatusScrimPill(clockLabel, alpha = 1f)
                }
            }

            if (loading && activeTab != ScoreBoxTeamTab.GAMES) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = TvTokens.PrimaryContainer, strokeWidth = 3.dp)
                }
            } else {
                when (activeTab) {
                    ScoreBoxTeamTab.GAMES -> {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(bottom = 18.dp)
                        ) {
                            if (recentGames.isNotEmpty()) {
                                item { Text("Recent", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurfaceVariant) }
                                items(recentGames, key = { "tr_${it.compositeKey}" }) { rg ->
                                    ScoreBoxTeamScheduleRow(rg, focusTeam.abbreviation) { onOpenGame?.invoke(rg) }
                                }
                            }
                            if (currentGames.isNotEmpty()) {
                                item { Text("This week", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurfaceVariant, modifier = Modifier.padding(top = 6.dp)) }
                                items(currentGames, key = { "tc_${it.compositeKey}" }) { cg ->
                                    ScoreBoxTeamScheduleRow(cg, focusTeam.abbreviation) { onOpenGame?.invoke(cg) }
                                }
                            }
                            item {
                                Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Later", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurfaceVariant)
                                    Text("Details appear closer to game day.", fontSize = 12.sp, color = TvTokens.Outline)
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
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(bottom = 18.dp)
                            ) {
                                items(stats, key = { it.label }) { s ->
                                    val aV = s.awayValue.trim().removeSuffix("%").substringBefore("/").toFloatOrNull() ?: 0f
                                    val hV = s.homeValue.trim().removeSuffix("%").substringBefore("/").toFloatOrNull() ?: 0f
                                    val frac = (aV / (aV + hV).coerceAtLeast(1f)).coerceIn(0.06f, 0.94f)
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(TvTokens.RadiusMd))
                                            .background(TvTokens.SurfaceContainer)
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
                        val rows = detail?.standings.orEmpty()
                        if (rows.isEmpty()) {
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Text("No standings available for ${game.league.label}.", color = TvTokens.OnSurfaceVariant)
                            }
                        } else {
                            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(rows, key = { "${it.groupName}_${it.teamId}" }) { r ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(TvTokens.RadiusMd))
                                            .background(if (r.isHighlighted) TvTokens.SecondaryContainer else TvTokens.SurfaceContainer)
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text("${r.rank}", fontFamily = TvTokens.MonoFamily, fontSize = 12.sp, color = TvTokens.OnSurfaceVariant, modifier = Modifier.width(24.dp))
                                        TvSmallLogo(r.logoUrl, size = 22.dp)
                                        Text(r.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TvTokens.OnSurface, modifier = Modifier.weight(1f), maxLines = 1)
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
private fun ScoreBoxTeamScheduleRow(g: Game, focusAbbr: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val isAwayFocus = g.awayTeam.abbreviation.equals(focusAbbr, ignoreCase = true)
    val opp = if (isAwayFocus) g.homeTeam else g.awayTeam
    val oppColor = vividTeamColor(parseHexColor(opp.colorHex, TvTokens.SurfaceContainerHigh), TvTokens.SurfaceContainerHigh)
    val won = g.isFinal && ((if (isAwayFocus) g.awayTeam.score.toIntOrNull() else g.homeTeam.score.toIntOrNull()) ?: 0) >
        ((if (isAwayFocus) g.homeTeam.score.toIntOrNull() else g.awayTeam.score.toIntOrNull()) ?: 0)

    val oppBg = darkenColor(oppColor, 0.72f)
    val oppFg = contrastTextOn(oppBg)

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
                    Text(if (won) "W" else "L", fontSize = 12.sp, fontWeight = FontWeight.Black, color = if (won) TvTokens.Verified else TvTokens.Live)
                    Text("${g.awayTeam.score}–${g.homeTeam.score}", style = TabularTextStyles.clock, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                }
                Text("Final", fontSize = 11.sp, color = TvTokens.OnSurfaceVariant)
            } else {
                Text(if (g.isLive) "● ${g.shortDetail}" else g.formattedLocalStartTime(), style = TabularTextStyles.clock, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = if (g.isLive) TvTokens.Live else TvTokens.OnSurface)
                Text(g.broadcasts.firstOrNull().orEmpty().ifBlank { g.venue.orEmpty() }, fontSize = 11.sp, color = TvTokens.OnSurfaceVariant, maxLines = 1)
            }
        }
    }
}

private val SB_TM_CLOCK_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

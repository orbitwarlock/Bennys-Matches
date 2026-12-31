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
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexsports.app.data.repository.EspnRepository
import com.apexsports.app.domain.model.EventDetail
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.TeamStatComparison
import com.apexsports.app.ui.theme.TabularTextStyles
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class TvTeamStatsTab(val label: String) {
    OVERVIEW("Overview & Stats"),
    SCHEDULE("Schedule & Replays"),
    LEADERS("Play-by-Play"),
    STANDINGS("Standings")
}

/**
 * Exact Stitch spec implementation for `Team Stats` (`benny_s_matches_team_stats/code.html`):
 * - Header: `‹ Back`, league/division pill, `Following`/`Follow` pill, clock
 * - Team Identity Hero Banner: logo/code tile, display-lg name, record pill, venue + right `Watch Live` primary blue pill
 * - Sub-nav pills: `Overview & Stats`, `Schedule & Replays`, `Play-by-Play`, `Standings`
 * - 12-col content grid: Left 7 cols 4-card Season Team Stats + comparison bars; Right 5 cols Schedule & Replays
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
    var activeTab by remember { mutableStateOf(TvTeamStatsTab.OVERVIEW) }
    var clockLabel by remember {
        mutableStateOf(Instant.now().atZone(ZoneId.systemDefault()).format(TV_ST_CLOCK_FMT))
    }

    val focusTeam = if (focusAwayTeam) game.awayTeam else game.homeTeam
    val otherTeam = if (focusAwayTeam) game.homeTeam else game.awayTeam

    BackHandler(onBack = onBack)

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            clockLabel = Instant.now().atZone(ZoneId.systemDefault()).format(TV_ST_CLOCK_FMT)
        }
    }

    LaunchedEffect(game.compositeKey) {
        loading = true
        detail = runCatching { espnRepository.fetchEventDetail(game) }.getOrNull()
        loading = false
    }

    val teamSchedule = remember(allGames, focusTeam.id, focusTeam.abbreviation) {
        allGames.filter { g ->
            g.awayTeam.abbreviation.equals(focusTeam.abbreviation, ignoreCase = true) ||
                g.homeTeam.abbreviation.equals(focusTeam.abbreviation, ignoreCase = true)
        }.take(6).ifEmpty { listOf(game) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TvTokens.Background)
            .padding(horizontal = TvTokens.PageMargin, vertical = TvTokens.GutterLg),
        verticalArrangement = Arrangement.spacedBy(TvTokens.GutterMd)
    ) {
        // Top Header Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TvCornerPill("Back", Icons.Rounded.ChevronLeft, onClick = onBack)
                TvStatusScrimPill(game.leagueSubtitle ?: game.league.label, alpha = 1f)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onToggleFollow != null) {
                    TvFollowPill(isFollowing = isFollowing, onClick = onToggleFollow)
                }
                TvStatusScrimPill(clockLabel, alpha = 1f)
            }
        }

        // Team Identity Hero Banner
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(TvTokens.RadiusXl))
                .background(TvTokens.SurfaceContainerLow)
                .border(1.dp, TvTokens.OutlineVariant, RoundedCornerShape(TvTokens.RadiusXl))
                .padding(TvTokens.GutterLg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(TvTokens.RadiusXl))
                        .background(TvTokens.SurfaceContainerHigh)
                        .border(1.dp, TvTokens.OutlineVariant, RoundedCornerShape(TvTokens.RadiusXl)),
                    contentAlignment = Alignment.Center
                ) {
                    TvSmallLogo(focusTeam.logoUrl, size = 44.dp, fallbackLabel = focusTeam.abbreviation)
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = focusTeam.displayName,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TvTokens.OnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        focusTeam.record?.takeIf { it.isNotBlank() }?.let { rec ->
                            Text(
                                text = rec,
                                fontFamily = TvTokens.MonoFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TvTokens.OnSurface,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(TvTokens.RadiusFull))
                                    .background(TvTokens.SurfaceContainerHigh)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Text(
                        text = listOfNotNull(
                            game.league.fullName,
                            game.venue?.takeIf { it.isNotBlank() }
                        ).joinToString(" · "),
                        fontSize = 15.sp,
                        color = TvTokens.OnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (onWatch != null && (hasMatchedChannel || game.isFinal)) {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TvCornerPill(
                        label = when {
                            game.isLive -> "Watch Live · ${game.awayTeam.abbreviation} ${game.awayTeam.score} – ${game.homeTeam.score} ${game.homeTeam.abbreviation}"
                            game.isFinal -> "Watch Replay"
                            else -> "Open Matchup Channels"
                        },
                        badgeDotColor = if (game.isLive) TvTokens.Live else null,
                        primary = true,
                        onClick = onWatch
                    )
                    Text(
                        text = "${if (game.isLive) game.shortDetail else game.formattedLocalStartTime()} · ${game.broadcasts.firstOrNull().orEmpty()}",
                        style = TabularTextStyles.clock,
                        fontSize = 12.sp,
                        color = TvTokens.OnSurfaceVariant
                    )
                }
            }
        }

        // Sub-Navigation Tabs
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TvTeamStatsTab.entries.forEach { tab ->
                TvStitchFilterPill(tab.label, activeTab == tab) { activeTab = tab }
            }
        }

        if (loading) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = TvTokens.PrimaryContainer, strokeWidth = 3.dp)
            }
        } else {
            val loaded = detail
            when (activeTab) {
                TvTeamStatsTab.OVERVIEW -> {
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(TvTokens.GutterLg)
                    ) {
                        // Left 7 cols: KPI Cards + Comparison Bars
                        LazyColumn(
                            modifier = Modifier.weight(7f).fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            val stats = loaded?.statComparisons.orEmpty()
                            item {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Matchup Team Stats", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                                    Text("${game.awayTeam.abbreviation} vs ${game.homeTeam.abbreviation}", fontSize = 12.sp, color = TvTokens.OnSurfaceVariant)
                                }
                            }
                            if (stats.isEmpty()) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                            .background(TvTokens.SurfaceContainer)
                                            .border(1.dp, TvTokens.OutlineVariant, RoundedCornerShape(TvTokens.RadiusLg))
                                            .padding(24.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Detailed team stats appear once this matchup is underway.", color = TvTokens.OnSurfaceVariant, fontSize = 14.sp)
                                    }
                                }
                            } else {
                                // Top 4 KPI cards
                                item {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        stats.take(4).forEach { s ->
                                            val value = if (focusAwayTeam) s.awayValue else s.homeValue
                                            val opp = if (focusAwayTeam) s.homeValue else s.awayValue
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                                    .background(TvTokens.SurfaceContainer)
                                                    .border(1.dp, TvTokens.OutlineVariant, RoundedCornerShape(TvTokens.RadiusLg))
                                                    .padding(14.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(s.label, fontSize = 11.5.sp, color = TvTokens.OnSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(value, style = TabularTextStyles.scoreLarge, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                                                Text("vs $opp", fontFamily = TvTokens.MonoFamily, fontSize = 11.sp, color = TvTokens.Verified)
                                            }
                                        }
                                    }
                                }
                                // Full comparison bars card
                                item {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                            .background(TvTokens.SurfaceContainer)
                                            .border(1.dp, TvTokens.OutlineVariant, RoundedCornerShape(TvTokens.RadiusLg))
                                            .padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        stats.forEach { s -> TvStitchStatBar(s) }
                                    }
                                }
                            }
                        }

                        // Right 5 cols: Schedule & Replays
                        Column(
                            modifier = Modifier.weight(5f).fillMaxHeight(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Schedule & Replays", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(teamSchedule, key = { "ts_${it.compositeKey}" }) { sg ->
                                    TvTeamScheduleCard(sg, onClick = { onOpenGame?.invoke(sg) })
                                }
                            }
                        }
                    }
                }

                TvTeamStatsTab.SCHEDULE -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(teamSchedule, key = { "tsc_${it.compositeKey}" }) { sg ->
                            TvTeamScheduleCard(sg, onClick = { onOpenGame?.invoke(sg) })
                        }
                    }
                }

                TvTeamStatsTab.LEADERS -> {
                    val plays = loaded?.playByPlay.orEmpty()
                    if (plays.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("No play-by-play feed available yet.", color = TvTokens.OnSurfaceVariant)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                .background(TvTokens.SurfaceContainer)
                                .border(1.dp, TvTokens.OutlineVariant, RoundedCornerShape(TvTokens.RadiusLg)),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(plays, key = { it.id }) { p ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(TvTokens.RadiusMd))
                                        .background(if (p.isScoringPlay) TvTokens.SecondaryContainer else Color.Transparent)
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Text(
                                        text = listOfNotNull(p.period.takeIf { it.isNotBlank() }, p.clock.takeIf { it.isNotBlank() }).joinToString(" · "),
                                        fontFamily = TvTokens.MonoFamily,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (p.isScoringPlay) TvTokens.Primary else TvTokens.OnSurfaceVariant,
                                        modifier = Modifier.width(86.dp)
                                    )
                                    Text(p.text, fontSize = 13.5.sp, color = TvTokens.OnSurface, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                TvTeamStatsTab.STANDINGS -> {
                    val standings = loaded?.standings.orEmpty()
                    if (standings.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("No standings published for ${game.league.label}.", color = TvTokens.OnSurfaceVariant)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                .background(TvTokens.SurfaceContainer)
                                .border(1.dp, TvTokens.OutlineVariant, RoundedCornerShape(TvTokens.RadiusLg)),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            standings.groupBy { it.groupName }.forEach { (grp, rows) ->
                                item(key = "sg_$grp") {
                                    Text(grp.uppercase(), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = TvTokens.Primary, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
                                }
                                items(rows, key = { "sr_${it.groupName}_${it.teamId}" }) { row ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(TvTokens.RadiusMd))
                                            .background(if (row.isHighlighted) TvTokens.SecondaryContainer else Color.Transparent)
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text("${row.rank}", fontFamily = TvTokens.MonoFamily, fontSize = 12.sp, color = TvTokens.OnSurfaceVariant, modifier = Modifier.width(24.dp))
                                        TvSmallLogo(row.logoUrl, size = 22.dp)
                                        Text(row.name, fontSize = 14.sp, fontWeight = if (row.isHighlighted) FontWeight.Bold else FontWeight.Medium, color = TvTokens.OnSurface, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(row.statsSummary, fontFamily = TvTokens.MonoFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurfaceVariant)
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
private fun TvStitchStatBar(stat: TeamStatComparison) {
    val aVal = stat.awayValue.trim().removeSuffix("%").substringBefore("/").toFloatOrNull() ?: 0f
    val hVal = stat.homeValue.trim().removeSuffix("%").substringBefore("/").toFloatOrNull() ?: 0f
    val sum = (aVal + hVal).takeIf { it > 0f } ?: 1f
    val aFrac = (aVal / sum).coerceIn(0.06f, 0.94f)
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stat.awayValue, fontFamily = TvTokens.MonoFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
            Text(stat.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TvTokens.OnSurfaceVariant)
            Text(stat.homeValue, fontFamily = TvTokens.MonoFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(TvTokens.RadiusFull))
                .background(TvTokens.SurfaceContainerHigh)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(aFrac)
                    .height(8.dp)
                    .clip(RoundedCornerShape(TvTokens.RadiusFull))
                    .background(TvTokens.PrimaryContainer)
            )
        }
    }
}

@Composable
private fun TvTeamScheduleCard(sg: Game, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TvTokens.RadiusLg))
            .background(if (sg.isLive) TvTokens.SurfaceContainerHigh else TvTokens.SurfaceContainer)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) TvTokens.FocusRing else if (sg.isLive) TvTokens.Primary else TvTokens.OutlineVariant,
                shape = RoundedCornerShape(TvTokens.RadiusLg)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (sg.isLive) TvLiveDot(size = 7.dp)
                Text(
                    text = when {
                        sg.isLive -> "LIVE · ${sg.shortDetail}"
                        sg.isFinal -> "FINAL · REPLAY"
                        else -> sg.formattedLocalStartTime()
                    },
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (sg.isLive) TvTokens.Live else TvTokens.OnSurfaceVariant
                )
            }
            Text(sg.displayMatchup, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            sg.broadcasts.firstOrNull()?.let { b ->
                Text(b, fontSize = 11.5.sp, color = TvTokens.OnSurfaceVariant, maxLines = 1)
            }
        }
        Text(
            text = if (sg.isUpcoming) "Upcoming" else "${sg.awayTeam.score} – ${sg.homeTeam.score}",
            fontFamily = if (sg.isUpcoming) null else TvTokens.MonoFamily,
            fontSize = if (sg.isUpcoming) 11.5.sp else 17.sp,
            fontWeight = FontWeight.Bold,
            color = if (sg.isFinal) TvTokens.Verified else TvTokens.OnSurface
        )
    }
}

private val TV_ST_CLOCK_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

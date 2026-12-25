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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexsports.app.data.repository.EspnRepository
import com.apexsports.app.domain.model.EventDetail
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.PeriodScore
import com.apexsports.app.domain.model.TeamStatComparison
import com.apexsports.app.ui.theme.ApexColors
import com.apexsports.app.ui.theme.TabularTextStyles
import com.apexsports.app.ui.theme.parseHexColor

private enum class TvStatsTab(val label: String) {
    TEAM_STATS("Team Stats"),
    PLAY_BY_PLAY("Play-by-Play"),
    STANDINGS("Standings")
}

/**
 * Full-screen 10-foot Android TV Team Stats / Play-by-Play / Standings page
 * matching mockups #8 & #9, powered by real ESPN EventDetail data.
 *
 * Zero blur shaders and crisp D-pad focus highlights for Onn 4K / 2 GB RAM boxes.
 */
@Composable
fun TvStatsScreen(
    game: Game,
    espnRepository: EspnRepository,
    hasMatchedChannel: Boolean,
    onWatch: (() -> Unit)?,
    onBack: () -> Unit
) {
    var detail by remember(game.compositeKey) { mutableStateOf<EventDetail?>(null) }
    var loading by remember(game.compositeKey) { mutableStateOf(true) }
    var activeTab by remember { mutableStateOf(TvStatsTab.TEAM_STATS) }
    val firstTabFocus = remember { FocusRequester() }

    BackHandler(onBack = onBack)

    LaunchedEffect(game.compositeKey) {
        loading = true
        detail = runCatching { espnRepository.fetchEventDetail(game) }.getOrNull()
        loading = false
        runCatching { firstTabFocus.requestFocus() }
    }

    val awayColor = remember(game.awayTeam.colorHex) { parseHexColor(game.awayTeam.colorHex, Color(0xFF7C3AED)) }
    val homeColor = remember(game.homeTeam.colorHex) { parseHexColor(game.homeTeam.colorHex, Color(0xFF22C55E)) }

    TvBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top bar: ← Back | League • Status (or compact matchup pill) | Gold Watch Live pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TvActionPill(
                    label = "Back",
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    onClick = onBack
                )

                if (activeTab == TvStatsTab.TEAM_STATS) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "${game.leagueSubtitle ?: game.league.label} • ${if (game.isLive) "Live" else if (game.isFinal) "Final" else "Upcoming"}",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = ApexColors.TextPrimary
                        )
                        if (game.isLive) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ApexColors.LiveRed)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White))
                                Text(
                                    text = game.shortDetail.ifBlank { "LIVE" },
                                    style = TabularTextStyles.clock,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .background(ApexColors.CardSurface)
                            .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(22.dp))
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        TvSmallLogo(game.awayTeam.logoUrl, size = 20.dp)
                        Text(
                            text = if (game.isUpcoming) game.displayMatchup
                            else "${game.awayTeam.shortDisplayName} ${game.awayTeam.score} – ${game.homeTeam.score} ${game.homeTeam.shortDisplayName}",
                            style = TabularTextStyles.clock,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ApexColors.TextPrimary
                        )
                        TvSmallLogo(game.homeTeam.logoUrl, size = 20.dp)
                    }
                }

                if (onWatch != null && (hasMatchedChannel || game.isFinal)) {
                    TvActionPill(
                        label = if (game.isFinal) "Replay" else "Watch Live",
                        icon = Icons.Rounded.PlayArrow,
                        gold = true,
                        onClick = onWatch
                    )
                } else {
                    Spacer(Modifier.width(100.dp))
                }
            }

            // Hero Scoreboard Banner (shown prominently on Team Stats tab)
            if (activeTab == TvStatsTab.TEAM_STATS) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(ApexColors.CardSurface)
                        .background(
                            Brush.horizontalGradient(
                                0.0f to awayColor.copy(alpha = 0.28f),
                                0.5f to Color.Transparent,
                                1.0f to homeColor.copy(alpha = 0.28f)
                            )
                        )
                        .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(20.dp))
                        .padding(horizontal = 28.dp, vertical = 18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Away Team
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            TvSmallLogo(game.awayTeam.logoUrl, size = 56.dp)
                            Column {
                                Text(
                                    text = game.awayTeam.shortDisplayName.ifBlank { game.awayTeam.displayName },
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = ApexColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                game.awayTeam.record?.let {
                                    Text(it, style = TabularTextStyles.record, fontSize = 13.sp, color = ApexColors.TextSecondary)
                                }
                            }
                        }

                        // Center Score + Period breakdown
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = if (game.isUpcoming) game.formattedLocalStartTime()
                                else "${game.awayTeam.score}   –   ${game.homeTeam.score}",
                                style = TabularTextStyles.scoreSheet,
                                fontSize = if (game.isUpcoming) 28.sp else 40.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = ApexColors.TextPrimary
                            )
                            val periods = detail?.periodScores.orEmpty()
                            if (periods.isNotEmpty()) {
                                PeriodBreakdownStrip(periods = periods, totalAway = game.awayTeam.score, totalHome = game.homeTeam.score)
                            }
                        }

                        // Home Team
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.End),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = game.homeTeam.shortDisplayName.ifBlank { game.homeTeam.displayName },
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = ApexColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                game.homeTeam.record?.let {
                                    Text(it, style = TabularTextStyles.record, fontSize = 13.sp, color = ApexColors.TextSecondary)
                                }
                            }
                            TvSmallLogo(game.homeTeam.logoUrl, size = 56.dp)
                        }
                    }
                }
            }

            // Tab Switcher Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvStatsTab.entries.forEachIndexed { idx, tab ->
                        var focused by remember { mutableStateOf(false) }
                        val selected = activeTab == tab
                        val bg = when {
                            focused || selected -> Color.White
                            else -> ApexColors.CardSurface
                        }
                        val fg = if (focused || selected) Color(0xFF0A1F16) else ApexColors.TextPrimary
                        Text(
                            text = tab.label,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = fg,
                            modifier = Modifier
                                .then(if (idx == 0) Modifier.focusRequester(firstTabFocus) else Modifier)
                                .clip(RoundedCornerShape(22.dp))
                                .background(bg)
                                .border(
                                    1.dp,
                                    if (focused || selected) Color.White else ApexColors.HairlineBorder,
                                    RoundedCornerShape(22.dp)
                                )
                                .tvFocusableClick(
                                    onClick = { activeTab = tab },
                                    onFocusedChange = { focused = it }
                                )
                                .padding(horizontal = 22.dp, vertical = 9.dp)
                        )
                    }
                }
            }

            // Main Content Card
            if (loading) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ApexColors.PrimaryCta, strokeWidth = 3.dp)
                }
            } else {
                val loaded = detail
                when (activeTab) {
                    TvStatsTab.TEAM_STATS -> {
                        val stats = loaded?.statComparisons.orEmpty()
                        val plays = loaded?.playByPlay.orEmpty()
                        if (stats.isEmpty()) {
                            TvEmptyCard("Team stats will appear once this game gets underway.")
                        } else {
                            Row(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                // Main Comparison Bars Card
                                LazyColumn(
                                    modifier = Modifier
                                        .weight(if (plays.isNotEmpty()) 0.65f else 1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(ApexColors.CardSurface)
                                        .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(18.dp))
                                        .padding(horizontal = 22.dp, vertical = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    itemsIndexed(stats, key = { i, s -> "st_${s.label}_$i" }) { _, stat ->
                                        StatComparisonBarRow(stat = stat, awayColor = awayColor, homeColor = homeColor)
                                    }
                                }
                                // Compact Live Play-by-Play preview card alongside (like mockup #9!)
                                if (plays.isNotEmpty()) {
                                    Column(
                                        modifier = Modifier
                                            .weight(0.35f)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(ApexColors.CardSurface)
                                            .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(18.dp))
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "Play-by-Play",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = ApexColors.TextPrimary
                                        )
                                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(plays.take(10), key = { it.id }) { p ->
                                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Text(
                                                            text = p.clock.ifBlank { p.period },
                                                            style = TabularTextStyles.clock,
                                                            fontSize = 11.sp,
                                                            color = if (p.isScoringPlay) ApexColors.PrimaryCta else ApexColors.TextSecondary,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                        Text(
                                                            text = p.text,
                                                            fontSize = 12.sp,
                                                            color = ApexColors.TextPrimary,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    HorizontalDivider(thickness = 0.5.dp, color = ApexColors.HairlineBorder)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    TvStatsTab.PLAY_BY_PLAY -> {
                        val plays = loaded?.playByPlay.orEmpty()
                        if (plays.isEmpty()) {
                            TvEmptyCard("No play-by-play updates available yet for this event.")
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(ApexColors.CardSurface)
                                    .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(18.dp)),
                                contentPadding = PaddingValues(18.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(plays, key = { it.id }) { p ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (p.isScoringPlay) ApexColors.PrimaryCta.copy(alpha = 0.14f) else Color.Transparent)
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = listOfNotNull(p.period.takeIf { it.isNotBlank() }, p.clock.takeIf { it.isNotBlank() }).joinToString(" • "),
                                            style = TabularTextStyles.clock,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (p.isScoringPlay) ApexColors.PrimaryCta else ApexColors.TextSecondary,
                                            modifier = Modifier.width(86.dp)
                                        )
                                        Text(
                                            text = p.text,
                                            fontSize = 13.5.sp,
                                            fontWeight = if (p.isScoringPlay) FontWeight.Bold else FontWeight.Normal,
                                            color = ApexColors.TextPrimary,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    HorizontalDivider(thickness = 0.5.dp, color = ApexColors.HairlineBorder.copy(alpha = 0.6f))
                                }
                            }
                        }
                    }

                    TvStatsTab.STANDINGS -> {
                        val standings = loaded?.standings.orEmpty()
                        if (standings.isEmpty()) {
                            TvEmptyCard("No standings published for ${game.league.label} right now.")
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(ApexColors.CardSurface)
                                    .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(18.dp)),
                                contentPadding = PaddingValues(18.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val grouped = standings.groupBy { it.groupName }
                                grouped.forEach { (groupName, rows) ->
                                    item(key = "std_hdr_$groupName") {
                                        Text(
                                            text = groupName.uppercase(),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ApexColors.PrimaryCta,
                                            modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                                        )
                                    }
                                    items(rows, key = { "std_${it.groupName}_${it.teamId}" }) { row ->
                                        var focused by remember { mutableStateOf(false) }
                                        val highlight = row.isHighlighted
                                        val bg = when {
                                            focused -> Color.White
                                            highlight -> ApexColors.PrimaryCta.copy(alpha = 0.16f)
                                            else -> Color.Transparent
                                        }
                                        val fg = if (focused) Color.Black else ApexColors.TextPrimary
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(bg)
                                                .border(
                                                    width = if (highlight && !focused) 1.dp else 0.dp,
                                                    color = if (highlight && !focused) ApexColors.PrimaryCta.copy(alpha = 0.65f) else Color.Transparent,
                                                    shape = RoundedCornerShape(10.dp)
                                                )
                                                .tvFocusableClick(onClick = {}, onFocusedChange = { focused = it })
                                                .padding(horizontal = 12.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Text(
                                                text = "${row.rank}",
                                                style = TabularTextStyles.clock,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (focused) Color.Black else ApexColors.TextSecondary,
                                                modifier = Modifier.width(26.dp)
                                            )
                                            TvSmallLogo(row.logoUrl, size = 24.dp)
                                            Text(
                                                text = row.name,
                                                fontSize = 14.sp,
                                                fontWeight = if (highlight) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                color = fg,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = row.statsSummary,
                                                style = TabularTextStyles.clock,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (focused) Color.Black else ApexColors.TextSecondary
                                            )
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
}

@Composable
private fun PeriodBreakdownStrip(periods: List<PeriodScore>, totalAway: String, totalHome: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        periods.take(6).forEach { p ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(p.label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextTertiary)
                Text("${p.awayScore}–${p.homeScore}", style = TabularTextStyles.clock, fontSize = 12.sp, color = ApexColors.TextSecondary)
            }
        }
        Box(Modifier.width(1.dp).height(24.dp).background(ApexColors.HairlineBorder))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("TOT", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = ApexColors.PrimaryCta)
            Text("$totalAway–$totalHome", style = TabularTextStyles.clock, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = ApexColors.TextPrimary)
        }
    }
}

@Composable
private fun StatComparisonBarRow(stat: TeamStatComparison, awayColor: Color, homeColor: Color) {
    val awayNum = parseStatNumeric(stat.awayValue)
    val homeNum = parseStatNumeric(stat.homeValue)
    val sum = (awayNum + homeNum).takeIf { it > 0f } ?: 1f
    val awayFrac = (awayNum / sum).coerceIn(0.05f, 0.95f)
    val homeFrac = (homeNum / sum).coerceIn(0.05f, 0.95f)

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stat.awayValue,
                style = TabularTextStyles.clock,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = ApexColors.TextPrimary,
                modifier = Modifier.width(80.dp)
            )
            Text(
                text = stat.label,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = ApexColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stat.homeValue,
                style = TabularTextStyles.clock,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = ApexColors.TextPrimary,
                textAlign = TextAlign.End,
                modifier = Modifier.width(80.dp)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(ApexColors.SecondarySurface),
                contentAlignment = Alignment.CenterEnd
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(awayFrac)
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(awayColor)
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(ApexColors.SecondarySurface),
                contentAlignment = Alignment.CenterStart
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(homeFrac)
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(homeColor)
                )
            }
        }
    }
}

@Composable
private fun TvActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    gold: Boolean = false,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> Color.White
        gold -> ApexColors.PrimaryCta
        else -> ApexColors.CardSurface
    }
    val fg = when {
        focused -> Color.Black
        gold -> ApexColors.OnPrimaryCta
        else -> ApexColors.TextPrimary
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .background(bg)
            .border(1.dp, if (focused) Color.White else if (gold) ApexColors.PrimaryCta else ApexColors.HairlineBorder, RoundedCornerShape(22.dp))
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, label, tint = fg, modifier = Modifier.size(17.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = fg)
    }
}

@Composable
private fun TvEmptyCard(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(ApexColors.CardSurface)
            .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(18.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(message, fontSize = 14.sp, color = ApexColors.TextSecondary)
    }
}

private fun parseStatNumeric(raw: String): Float {
    val clean = raw.trim().removeSuffix("%")
    if (clean.contains(":")) {
        val parts = clean.split(":")
        val m = parts.getOrNull(0)?.toFloatOrNull() ?: 0f
        val s = parts.getOrNull(1)?.toFloatOrNull() ?: 0f
        return m * 60f + s
    }
    if (clean.contains("/")) {
        val parts = clean.split("/")
        return parts.getOrNull(0)?.toFloatOrNull() ?: 0f
    }
    return clean.toFloatOrNull() ?: 0f
}

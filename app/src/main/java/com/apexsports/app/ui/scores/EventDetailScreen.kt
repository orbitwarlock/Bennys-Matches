package com.apexsports.app.ui.scores

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.apexsports.app.data.repository.EspnRepository
import com.apexsports.app.domain.model.EventDetail
import com.apexsports.app.domain.model.FavoriteTeam
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.PeriodScore
import com.apexsports.app.domain.model.PlayByPlayItem
import com.apexsports.app.domain.model.PlayerInjury
import com.apexsports.app.domain.model.PlayerLeaderComparison
import com.apexsports.app.domain.model.RecentFormGame
import com.apexsports.app.domain.model.StandingRow
import com.apexsports.app.domain.model.TeamStatComparison
import com.apexsports.app.domain.model.WinProbability
import com.apexsports.app.ui.components.PulsingLiveDot
import com.apexsports.app.ui.components.TeamLogo
import com.apexsports.app.ui.theme.ApexColors
import com.apexsports.app.ui.theme.TabularTextStyles
import com.apexsports.app.ui.theme.parseHexColor
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class EventDetailTab { PREVIEW, SEASON, STANDINGS }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EventDetailScreen(
    game: Game,
    espnRepository: EspnRepository,
    favoriteTeamKeys: Set<String>,
    reminderActive: Boolean = false,
    onToggleReminder: (() -> Unit)? = null,
    onToggleFavoriteTeam: (FavoriteTeam) -> Unit,
    onWatchClick: () -> Unit,
    onChooseChannels: (() -> Unit)? = null,
    onBack: () -> Unit
) {
    var selectedTab by remember(game.compositeKey) { mutableStateOf(EventDetailTab.PREVIEW) }
    var detail by remember(game.compositeKey) { mutableStateOf<EventDetail?>(null) }
    var isLoading by remember(game.compositeKey) { mutableStateOf(true) }
    var backdropUrl by remember(game.compositeKey) { mutableStateOf<String?>(null) }

    LaunchedEffect(game.compositeKey) {
        isLoading = true
        backdropUrl = runCatching { espnRepository.fetchEventBackdropUrl(game) }.getOrNull()
        detail = runCatching { espnRepository.fetchEventDetail(game) }.getOrNull()
        isLoading = false
    }

    val awayTint = parseHexColor(game.awayTeam.colorHex, Color(0xFF1B3A5C))
    val homeTint = parseHexColor(game.homeTeam.colorHex, Color(0xFF21463A))
    val heroBrush = Brush.horizontalGradient(
        0.0f to awayTint.copy(alpha = 0.72f),
        0.5f to ApexColors.TrueBlack.copy(alpha = 0.85f),
        1.0f to homeTint.copy(alpha = 0.72f)
    )

    val isAwayFav = game.awayTeam.favoriteKey(game.league) in favoriteTeamKeys
    val isHomeFav = game.homeTeam.favoriteKey(game.league) in favoriteTeamKeys
    val formattedDate = remember(game.startEpochMillis) {
        game.startEpochMillis?.let {
            Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("EEE, MMM d"))
        } ?: ""
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ApexColors.TrueBlack)
    ) {
        // Pinned compact top bar matching stadium-emerald theme
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(heroBrush)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White, modifier = Modifier.size(20.dp))
            }
            Text(
                text = game.leagueSubtitle ?: game.league.label,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.align(Alignment.Center)
            )
            if (onToggleReminder != null) {
                IconButton(
                    onClick = onToggleReminder,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (reminderActive) ApexColors.PrimaryCta else ApexColors.PrimaryCta.copy(alpha = 0.25f))
                ) {
                    Icon(
                        imageVector = if (reminderActive) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                        contentDescription = "Reminder",
                        tint = if (reminderActive) ApexColors.OnPrimaryCta else ApexColors.PrimaryCta,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            // Hero Matchup Banner with cached TheSportsDB stadium / matchup backdrop
            item(key = "hero_banner") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(heroBrush)
                ) {
                    if (!backdropUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = backdropUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            alpha = 0.36f,
                            modifier = Modifier.matchParentSize()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Black.copy(alpha = 0.32f), Color.Black.copy(alpha = 0.62f))
                                    )
                                )
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Away Team
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            TeamLogo(game.awayTeam.logoUrl, game.awayTeam.abbreviation, game.awayTeam.colorHex, size = 54.dp)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.clickable { onToggleFavoriteTeam(game.awayTeam.toFavoriteTeam(game.league)) }
                            ) {
                                Text(
                                    text = game.awayTeam.shortDisplayName,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = if (isAwayFav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = "Favorite",
                                    tint = if (isAwayFav) ApexColors.PrimaryCta else Color.White.copy(alpha = 0.55f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            game.awayTeam.record?.let {
                                Text(it, style = TabularTextStyles.record, color = Color.White.copy(alpha = 0.72f))
                            }
                        }

                        // Center Time / Live Score + Watch pill
                        Column(
                            modifier = Modifier.padding(horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (game.isLive) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFFFF3B30).copy(alpha = 0.22f))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    PulsingLiveDot(size = 5.dp)
                                    Text(
                                        game.shortDetail.ifBlank { "LIVE" },
                                        style = TabularTextStyles.clock,
                                        color = Color(0xFFFF7B72)
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "${game.awayTeam.score} – ${game.homeTeam.score}",
                                    style = TabularTextStyles.scoreLarge,
                                    fontSize = 24.sp,
                                    color = Color.White
                                )
                            } else if (game.isFinal) {
                                Text("FINAL", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.7f))
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "${game.awayTeam.score} – ${game.homeTeam.score}",
                                    style = TabularTextStyles.scoreLarge,
                                    fontSize = 24.sp,
                                    color = Color.White
                                )
                            } else {
                                if (formattedDate.isNotBlank()) {
                                    Text(formattedDate, fontSize = 12.sp, color = Color.White.copy(alpha = 0.75f))
                                }
                                Text(
                                    game.formattedLocalStartTime(),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    style = TabularTextStyles.clock
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(ApexColors.PrimaryCta)
                                    .clickable(onClick = onWatchClick)
                                    .padding(horizontal = 18.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = ApexColors.OnPrimaryCta, modifier = Modifier.size(16.dp))
                                Text(
                                    text = when {
                                        game.isFinal -> "Replay"
                                        game.isLive -> "Watch Live"
                                        else -> "Watch"
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = ApexColors.OnPrimaryCta
                                )
                            }
                            if (onChooseChannels != null && !game.isFinal) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Channels & Signal",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.White.copy(alpha = 0.14f))
                                        .clickable(onClick = onChooseChannels)
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // Home Team
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            TeamLogo(game.homeTeam.logoUrl, game.homeTeam.abbreviation, game.homeTeam.colorHex, size = 54.dp)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.clickable { onToggleFavoriteTeam(game.homeTeam.toFavoriteTeam(game.league)) }
                            ) {
                                Text(
                                    text = game.homeTeam.shortDisplayName,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = if (isHomeFav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = "Favorite",
                                    tint = if (isHomeFav) ApexColors.PrimaryCta else Color.White.copy(alpha = 0.55f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            game.homeTeam.record?.let {
                                Text(it, style = TabularTextStyles.record, color = Color.White.copy(alpha = 0.72f))
                            }
                        }
                    }
                    }
                }
            }

            // Sticky Segmented Tabs: Preview (Live) | Season | Standings
            stickyHeader(key = "event_tabs") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ApexColors.TrueBlack)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(ApexColors.CardSurface)
                            .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(24.dp))
                            .padding(4.dp)
                    ) {
                        val tabs = listOf(
                            EventDetailTab.PREVIEW to if (game.isLive) "Live" else "Preview",
                            EventDetailTab.SEASON to "Season",
                            EventDetailTab.STANDINGS to "Standings"
                        )
                        tabs.forEach { (tab, label) ->
                            val sel = selectedTab == tab
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(if (sel) ApexColors.TextPrimary else Color.Transparent)
                                    .clickable { selectedTab = tab }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sel) ApexColors.TrueBlack else ApexColors.TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            if (isLoading) {
                item(key = "loading") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = ApexColors.PrimaryCta, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
                    }
                }
            } else {
                val d = detail
                when (selectedTab) {
                    EventDetailTab.PREVIEW -> {
                        if (d?.winProbability != null) {
                            item(key = "win_prob") {
                                WinProbabilityCard(game, d.winProbability, awayTint, homeTint)
                            }
                        }
                        if (d?.periodScores?.isNotEmpty() == true) {
                            item(key = "periods") {
                                PeriodBreakdownCard(game, d.periodScores)
                            }
                        }
                        item(key = "game_details") {
                            GameDetailsCard(game, d?.oddsSummary, d?.seasonSeries)
                        }
                        if (game.league.isCombat && game.bouts.isNotEmpty()) {
                            item(key = "fight_card_header") {
                                Text(
                                    "Fight Card (${game.bouts.size})",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ApexColors.TextPrimary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                            items(game.bouts, key = { "bout_${it.id}" }) { bout ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(ApexColors.CardSurface)
                                        .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(12.dp))
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = buildString {
                                            append(bout.cardSegment)
                                            if (bout.isTitleFight) append(" • Title Fight")
                                            bout.scheduledRounds?.let { append(" • ${it}R") }
                                            bout.startTimeLabel?.let { append(" • $it") }
                                        },
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (bout.isTitleFight) ApexColors.PrimaryCta else ApexColors.TextSecondary
                                    )
                                    Text(
                                        text = "${bout.redCorner} vs ${bout.blueCorner}",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ApexColors.TextPrimary
                                    )
                                    val meta = buildList {
                                        bout.weightClass?.let(::add)
                                        if (!bout.redRecord.isNullOrBlank() || !bout.blueRecord.isNullOrBlank()) {
                                            add("${bout.redRecord ?: "—"} vs ${bout.blueRecord ?: "—"}")
                                        }
                                        bout.result?.let(::add)
                                    }.joinToString("  •  ")
                                    if (meta.isNotBlank()) {
                                        Text(
                                            text = meta,
                                            fontSize = 11.5.sp,
                                            color = ApexColors.TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                        if (d?.topPlayers?.isNotEmpty() == true) {
                            item(key = "top_players") {
                                TopPlayersCard(game, d.topPlayers)
                            }
                        }
                        if (d?.playByPlay?.isNotEmpty() == true && (game.isLive || game.isFinal)) {
                            item(key = "pbp_header") {
                                Text(
                                    "Play-by-Play",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ApexColors.TextPrimary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                )
                            }
                            items(d.playByPlay.take(15), key = { "pbp_${it.id}" }) { play ->
                                PlayByPlayRow(play)
                            }
                        }
                        if (d?.lastFiveGames?.isNotEmpty() == true) {
                            item(key = "last5") {
                                LastFiveGamesCard(game, d.lastFiveGames)
                            }
                        }
                        if (d?.injuries?.isNotEmpty() == true) {
                            item(key = "injuries") {
                                InjuriesCard(game, d.injuries)
                            }
                        }
                    }

                    EventDetailTab.SEASON -> {
                        val rows = d?.seasonStats.orEmpty().ifEmpty { d?.statComparisons.orEmpty() }
                        if (rows.isEmpty()) {
                            item(key = "no_stats") {
                                EmptyTabMessage("Team stats are not available for this event yet.")
                            }
                        } else {
                            item(key = "season_stats_card") {
                                SeasonStatsComparisonCard(game, rows)
                            }
                        }
                    }

                    EventDetailTab.STANDINGS -> {
                        val st = d?.standings.orEmpty()
                        if (st.isEmpty()) {
                            item(key = "no_standings") {
                                EmptyTabMessage("Standings are not available for this league.")
                            }
                        } else {
                            val grouped = st.groupBy { it.groupName }
                            grouped.forEach { (groupName, groupRows) ->
                                item(key = "st_grp_$groupName") {
                                    StandingsGroupCard(groupName, groupRows, game.awayTeam.id, game.homeTeam.id)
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
private fun WinProbabilityCard(game: Game, prob: WinProbability, awayTint: Color, homeTint: Color) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(ApexColors.CardSurface)
            .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TeamLogo(game.awayTeam.logoUrl, game.awayTeam.abbreviation, game.awayTeam.colorHex, size = 22.dp)
                Text("${game.awayTeam.abbreviation} ${prob.awayPercent}%", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = ApexColors.TextPrimary, style = TabularTextStyles.clock)
            }
            Text("Chance to Win", fontSize = 12.sp, color = ApexColors.TextSecondary)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${prob.homePercent}% ${game.homeTeam.abbreviation}", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = ApexColors.TextPrimary, style = TabularTextStyles.clock)
                TeamLogo(game.homeTeam.logoUrl, game.homeTeam.abbreviation, game.homeTeam.colorHex, size = 22.dp)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(ApexColors.SecondarySurface)
        ) {
            val awayWeight = prob.awayPercent.coerceAtLeast(1).toFloat()
            val homeWeight = prob.homePercent.coerceAtLeast(1).toFloat()
            Box(modifier = Modifier.weight(awayWeight).fillMaxHeight().background(if (awayTint == ApexColors.SecondarySurface) Color(0xFF3B82F6) else awayTint))
            Box(modifier = Modifier.weight(homeWeight).fillMaxHeight().background(ApexColors.PrimaryCta))
        }
    }
}

@Composable
private fun GameDetailsCard(game: Game, oddsSummary: String?, seasonSeries: String?) {
    val rows = buildList {
        game.venue?.takeIf { it.isNotBlank() }?.let { add("Where" to it) }
        if (game.broadcasts.isNotEmpty()) add("On TV" to game.broadcasts.joinToString(", "))
        oddsSummary?.takeIf { it.isNotBlank() }?.let { add("Odds" to it) }
        seasonSeries?.takeIf { it.isNotBlank() }?.let { add("Season Series" to it) }
    }
    if (rows.isEmpty()) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(ApexColors.CardSurface)
            .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        rows.forEachIndexed { idx, (k, v) ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(k, fontSize = 13.sp, color = ApexColors.TextSecondary)
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    v,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ApexColors.TextPrimary,
                    textAlign = TextAlign.End,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            if (idx < rows.lastIndex) HorizontalDivider(color = ApexColors.HairlineBorder)
        }
    }
}

@Composable
private fun PeriodBreakdownCard(game: Game, periods: List<PeriodScore>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(ApexColors.CardSurface)
            .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text("", modifier = Modifier.width(56.dp))
            periods.forEach { p ->
                Text(p.label, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 11.sp, color = ApexColors.TextSecondary)
            }
            Text("T", modifier = Modifier.width(36.dp), textAlign = TextAlign.End, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextSecondary)
        }
        HorizontalDivider(color = ApexColors.HairlineBorder)
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(game.awayTeam.abbreviation, modifier = Modifier.width(56.dp), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextPrimary)
            periods.forEach { p ->
                Text(p.awayScore, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 13.sp, style = TabularTextStyles.clock, color = ApexColors.TextPrimary)
            }
            Text(game.awayTeam.score, modifier = Modifier.width(36.dp), textAlign = TextAlign.End, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, style = TabularTextStyles.clock, color = ApexColors.PrimaryCta)
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(game.homeTeam.abbreviation, modifier = Modifier.width(56.dp), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextPrimary)
            periods.forEach { p ->
                Text(p.homeScore, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 13.sp, style = TabularTextStyles.clock, color = ApexColors.TextPrimary)
            }
            Text(game.homeTeam.score, modifier = Modifier.width(36.dp), textAlign = TextAlign.End, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, style = TabularTextStyles.clock, color = ApexColors.PrimaryCta)
        }
    }
}

@Composable
private fun TopPlayersCard(game: Game, leaders: List<PlayerLeaderComparison>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(ApexColors.CardSurface)
            .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                TeamLogo(game.awayTeam.logoUrl, game.awayTeam.abbreviation, game.awayTeam.colorHex, size = 20.dp)
                Text(game.awayTeam.abbreviation, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextPrimary)
            }
            Text("Top Players", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextPrimary)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(game.homeTeam.abbreviation, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextPrimary)
                TeamLogo(game.homeTeam.logoUrl, game.homeTeam.abbreviation, game.homeTeam.colorHex, size = 20.dp)
            }
        }
        leaders.forEach { comp ->
            HorizontalDivider(color = ApexColors.HairlineBorder)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(comp.category, fontSize = 12.sp, color = ApexColors.TextSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    // Away Leader
                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlayerAvatar(comp.awayLeader?.headshotUrl, comp.awayLeader?.name.orEmpty())
                        Column(modifier = Modifier.weight(1f)) {
                            Text(comp.awayLeader?.value ?: "—", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = ApexColors.TextPrimary, style = TabularTextStyles.clock)
                            Text(comp.awayLeader?.name ?: "—", fontSize = 12.sp, color = ApexColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            comp.awayLeader?.jersey?.let { Text("#$it", fontSize = 11.sp, color = ApexColors.TextTertiary) }
                        }
                    }
                    // Home Leader
                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            Text(comp.homeLeader?.value ?: "—", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = ApexColors.TextPrimary, style = TabularTextStyles.clock)
                            Text(comp.homeLeader?.name ?: "—", fontSize = 12.sp, color = ApexColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
                            comp.homeLeader?.jersey?.let { Text("#$it", fontSize = 11.sp, color = ApexColors.TextTertiary) }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        PlayerAvatar(comp.homeLeader?.headshotUrl, comp.homeLeader?.name.orEmpty())
                    }
                }
            }
        }
    }
}

@Composable
private fun LastFiveGamesCard(game: Game, formMap: Map<String, List<RecentFormGame>>) {
    val awayList = formMap[game.awayTeam.id].orEmpty()
    val homeList = formMap[game.homeTeam.id].orEmpty()
    if (awayList.isEmpty() && homeList.isEmpty()) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(ApexColors.CardSurface)
            .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Last 5 Games", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextPrimary)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FormColumn(game.awayTeam.logoUrl, game.awayTeam.abbreviation, game.awayTeam.colorHex, awayList, Modifier.weight(1f))
            Box(modifier = Modifier.width(1.dp).height((maxOf(awayList.size, homeList.size) * 28 + 26).dp).background(ApexColors.HairlineBorder))
            FormColumn(game.homeTeam.logoUrl, game.homeTeam.abbreviation, game.homeTeam.colorHex, homeList, Modifier.weight(1f))
        }
    }
}

@Composable
private fun FormColumn(logo: String?, abbrev: String, hex: String?, games: List<RecentFormGame>, modifier: Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TeamLogo(logo, abbrev, hex, size = 20.dp)
            Text(abbrev, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextPrimary)
        }
        games.forEach { g ->
            val badgeBg = when (g.result) {
                "W" -> Color(0xFF34C759)
                "L" -> Color(0xFFFF453A)
                else -> Color(0xFF8E8E93)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier.size(18.dp).clip(CircleShape).background(badgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    Text(g.result, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0A1410))
                }
                Text(
                    "${g.score} ${if (g.isHome) "vs" else "@"} ${g.opponent}",
                    fontSize = 11.5.sp,
                    style = TabularTextStyles.clock,
                    color = ApexColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun InjuriesCard(game: Game, injuriesMap: Map<String, List<PlayerInjury>>) {
    val awayInj = injuriesMap[game.awayTeam.id].orEmpty()
    val homeInj = injuriesMap[game.homeTeam.id].orEmpty()
    if (awayInj.isEmpty() && homeInj.isEmpty()) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(ApexColors.CardSurface)
            .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Injuries", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextPrimary)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            InjuryColumn(game.awayTeam.logoUrl, game.awayTeam.abbreviation, game.awayTeam.colorHex, awayInj, Modifier.weight(1f))
            InjuryColumn(game.homeTeam.logoUrl, game.homeTeam.abbreviation, game.homeTeam.colorHex, homeInj, Modifier.weight(1f))
        }
    }
}

@Composable
private fun InjuryColumn(logo: String?, abbrev: String, hex: String?, list: List<PlayerInjury>, modifier: Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TeamLogo(logo, abbrev, hex, size = 20.dp)
            Text(abbrev, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextPrimary)
        }
        if (list.isEmpty()) {
            Text("None reported", fontSize = 11.5.sp, color = ApexColors.TextTertiary)
        } else {
            list.forEach { inj ->
                val isDayToDay = inj.status.contains("day", ignoreCase = true) || inj.status.contains("questionable", ignoreCase = true)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    PlayerAvatar(inj.headshotUrl, inj.name, size = 28)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(inj.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ApexColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOf(inj.status, inj.detail).filter { it.isNotBlank() }.joinToString(" • "),
                            fontSize = 10.5.sp,
                            color = if (isDayToDay) ApexColors.WarningAmber else Color(0xFFFF7B72),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SeasonStatsComparisonCard(game: Game, rows: List<TeamStatComparison>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(ApexColors.CardSurface)
            .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            TeamLogo(game.awayTeam.logoUrl, game.awayTeam.abbreviation, game.awayTeam.colorHex, size = 24.dp)
            Text("Team Stats", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextPrimary)
            TeamLogo(game.homeTeam.logoUrl, game.homeTeam.abbreviation, game.homeTeam.colorHex, size = 24.dp)
        }
        rows.forEachIndexed { idx, row ->
            val aNum = row.awayValue.replace("%", "").toDoubleOrNull()
            val hNum = row.homeValue.replace("%", "").toDoubleOrNull()
            val lowerIsBetter = row.label.contains("turnover", true) || row.label.contains("against", true) || row.label.contains("foul", true)
            val awayLeads = if (aNum != null && hNum != null && aNum != hNum) {
                if (lowerIsBetter) aNum < hNum else aNum > hNum
            } else false
            val homeLeads = if (aNum != null && hNum != null && aNum != hNum) {
                if (lowerIsBetter) hNum < aNum else hNum > aNum
            } else false
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (awayLeads) "${row.awayValue} ◂" else row.awayValue,
                    modifier = Modifier.weight(0.75f),
                    fontSize = 13.5.sp,
                    fontWeight = if (awayLeads) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = if (awayLeads) ApexColors.PrimaryCta else ApexColors.TextPrimary,
                    style = TabularTextStyles.clock
                )
                Text(
                    text = row.label,
                    modifier = Modifier.weight(1.3f),
                    textAlign = TextAlign.Center,
                    fontSize = 12.sp,
                    color = ApexColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (homeLeads) "▸ ${row.homeValue}" else row.homeValue,
                    modifier = Modifier.weight(0.75f),
                    textAlign = TextAlign.End,
                    fontSize = 13.5.sp,
                    fontWeight = if (homeLeads) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = if (homeLeads) ApexColors.PrimaryCta else ApexColors.TextPrimary,
                    style = TabularTextStyles.clock
                )
            }
            if (idx < rows.lastIndex) HorizontalDivider(color = ApexColors.HairlineBorder)
        }
    }
}

@Composable
private fun StandingsGroupCard(groupName: String, rows: List<StandingRow>, awayId: String, homeId: String) {
    val hasStructuredUs = rows.any { it.wins != null && it.losses != null && it.points == null }
    val hasSoccerPts = rows.any { it.points != null }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(ApexColors.CardSurface)
            .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(16.dp))
            .padding(vertical = 10.dp, horizontal = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(groupName, modifier = Modifier.weight(1f), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextPrimary)
            when {
                hasSoccerPts -> {
                    Text("W", modifier = Modifier.width(28.dp), textAlign = TextAlign.End, fontSize = 11.sp, color = ApexColors.TextSecondary)
                    Text("D", modifier = Modifier.width(28.dp), textAlign = TextAlign.End, fontSize = 11.sp, color = ApexColors.TextSecondary)
                    Text("L", modifier = Modifier.width(28.dp), textAlign = TextAlign.End, fontSize = 11.sp, color = ApexColors.TextSecondary)
                    Text("PTS", modifier = Modifier.width(34.dp), textAlign = TextAlign.End, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextSecondary)
                }
                hasStructuredUs -> {
                    Text("W", modifier = Modifier.width(28.dp), textAlign = TextAlign.End, fontSize = 11.sp, color = ApexColors.TextSecondary)
                    Text("L", modifier = Modifier.width(28.dp), textAlign = TextAlign.End, fontSize = 11.sp, color = ApexColors.TextSecondary)
                    Text("PCT", modifier = Modifier.width(42.dp), textAlign = TextAlign.End, fontSize = 11.sp, color = ApexColors.TextSecondary)
                    Text("GB", modifier = Modifier.width(34.dp), textAlign = TextAlign.End, fontSize = 11.sp, color = ApexColors.TextSecondary)
                }
                else -> Text("REC", modifier = Modifier.width(64.dp), textAlign = TextAlign.End, fontSize = 11.sp, color = ApexColors.TextSecondary)
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        rows.forEach { row ->
            val isAway = row.teamId == awayId
            val isHome = row.teamId == homeId
            val highlightBorder = when {
                isAway -> parseHexColor(row.teamColorHex, Color(0xFF3B82F6))
                isHome -> ApexColors.PrimaryCta
                else -> Color.Transparent
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isAway || isHome) highlightBorder.copy(alpha = 0.14f) else Color.Transparent)
                    .border(if (isAway || isHome) 1.5.dp else 0.dp, highlightBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 6.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${row.rank}", modifier = Modifier.width(22.dp), fontSize = 11.5.sp, style = TabularTextStyles.clock, color = ApexColors.TextTertiary)
                TeamLogo(row.logoUrl, row.abbreviation, row.teamColorHex, size = 20.dp)
                Spacer(modifier = Modifier.width(7.dp))
                Text(
                    row.name,
                    modifier = Modifier.weight(1f),
                    fontSize = 12.5.sp,
                    fontWeight = if (isAway || isHome) FontWeight.ExtraBold else FontWeight.Medium,
                    color = ApexColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                when {
                    hasSoccerPts -> {
                        Text(row.wins ?: "-", modifier = Modifier.width(28.dp), textAlign = TextAlign.End, fontSize = 12.sp, style = TabularTextStyles.clock, color = ApexColors.TextPrimary)
                        Text(row.draws ?: "-", modifier = Modifier.width(28.dp), textAlign = TextAlign.End, fontSize = 12.sp, style = TabularTextStyles.clock, color = ApexColors.TextSecondary)
                        Text(row.losses ?: "-", modifier = Modifier.width(28.dp), textAlign = TextAlign.End, fontSize = 12.sp, style = TabularTextStyles.clock, color = ApexColors.TextSecondary)
                        Text(row.points ?: "-", modifier = Modifier.width(34.dp), textAlign = TextAlign.End, fontSize = 12.sp, fontWeight = FontWeight.Bold, style = TabularTextStyles.clock, color = ApexColors.TextPrimary)
                    }
                    hasStructuredUs -> {
                        Text(row.wins ?: "-", modifier = Modifier.width(28.dp), textAlign = TextAlign.End, fontSize = 12.sp, fontWeight = FontWeight.Bold, style = TabularTextStyles.clock, color = ApexColors.TextPrimary)
                        Text(row.losses ?: "-", modifier = Modifier.width(28.dp), textAlign = TextAlign.End, fontSize = 12.sp, style = TabularTextStyles.clock, color = ApexColors.TextSecondary)
                        Text(row.pct ?: "-", modifier = Modifier.width(42.dp), textAlign = TextAlign.End, fontSize = 12.sp, style = TabularTextStyles.clock, color = ApexColors.TextPrimary)
                        Text(row.gamesBehind ?: "-", modifier = Modifier.width(34.dp), textAlign = TextAlign.End, fontSize = 12.sp, style = TabularTextStyles.clock, color = ApexColors.TextSecondary)
                    }
                    else -> {
                        Text(row.statsSummary, modifier = Modifier.width(64.dp), textAlign = TextAlign.End, fontSize = 12.sp, style = TabularTextStyles.clock, color = ApexColors.TextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayByPlayRow(play: PlayByPlayItem) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 3.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (play.isScoringPlay) ApexColors.PrimaryCta.copy(alpha = 0.14f) else ApexColors.CardSurface)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            listOf(play.period, play.clock).filter { it.isNotBlank() }.joinToString(" "),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            style = TabularTextStyles.clock,
            color = if (play.isScoringPlay) ApexColors.PrimaryCta else ApexColors.TextSecondary,
            modifier = Modifier.width(52.dp)
        )
        Text(
            play.text,
            fontSize = 12.5.sp,
            color = ApexColors.TextPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun PlayerAvatar(headshotUrl: String?, name: String, size: Int = 34) {
    val initials = remember(name) {
        name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }.ifBlank { "?" }
    }
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(ApexColors.SecondarySurface)
            .border(1.dp, ApexColors.HairlineBorder, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (!headshotUrl.isNullOrBlank()) {
            AsyncImage(
                model = headshotUrl,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
        } else {
            Text(initials, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextSecondary)
        }
    }
}

@Composable
private fun EmptyTabMessage(message: String) {
    Text(
        text = message,
        fontSize = 13.5.sp,
        color = ApexColors.TextSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp)
    )
}

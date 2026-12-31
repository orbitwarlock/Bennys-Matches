package com.apexsports.app.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsBaseball
import androidx.compose.material.icons.rounded.SportsBasketball
import androidx.compose.material.icons.rounded.SportsFootball
import androidx.compose.material.icons.rounded.SportsGolf
import androidx.compose.material.icons.rounded.SportsHockey
import androidx.compose.material.icons.rounded.SportsMma
import androidx.compose.material.icons.rounded.SportsMotorsports
import androidx.compose.material.icons.rounded.SportsScore
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.SportsTennis
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexsports.app.core.AppContainer
import com.apexsports.app.domain.model.ChannelMatch
import com.apexsports.app.domain.model.FavoriteTeam
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.League
import com.apexsports.app.domain.model.ReplayEventGroup
import com.apexsports.app.domain.model.SpoilerSettings
import com.apexsports.app.ui.scores.ScoresViewModel
import com.apexsports.app.ui.theme.TabularTextStyles
import com.apexsports.app.ui.theme.parseHexColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Exact Stitch spec implementation for:
 * 1. `Tonight` (`benny_s_matches_tonight/code.html`) — full-bleed diagonal team-color hero with
 *    corner pill nav bar, live scoreboard, Follow/Following pills, Stats links, focus-updates-hero,
 *    4-col Live Now & Starting Soon rails, Browse by League chips + Final · Tap for replay split.
 * 2. `Replays` (`benny_s_matches_replays/code.html`) — date & league pills, spoiler-free toggle,
 *    3-col diagonal team-color replay cards with Watch replay pill.
 * 3. `All Leagues` / `LeagueView` — crisp tonal slate grid matching DESIGN.md.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvHomeScreen(
    destination: TvDestination,
    scoresViewModel: ScoresViewModel,
    container: AppContainer,
    activeChannelName: String? = null,
    spoilersHidden: Boolean = false,
    onSelectDestination: (TvDestination) -> Unit,
    onOpenNowPlaying: (() -> Unit)? = null,
    onToggleSpoilers: () -> Unit = {},
    onOpenGame: (Game) -> Unit,
    onOpenTeamStats: (Game, Boolean) -> Unit,
    onWatchBestGame: (Game) -> Unit,
    onOpenMultiviewGame: (Game) -> Unit,
    onWatchChannel: (IptvChannel, List<IptvChannel>, String, Boolean) -> Unit
) {
    val state by scoresViewModel.uiState.collectAsStateWithLifecycle()
    val spoilers by container.settingsRepository.spoilerSettings.collectAsStateWithLifecycle(SpoilerSettings())

    var clockLabel by remember {
        mutableStateOf(Instant.now().atZone(ZoneId.systemDefault()).format(TV_STITCH_CLOCK_FMT))
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            clockLabel = Instant.now().atZone(ZoneId.systemDefault()).format(TV_STITCH_CLOCK_FMT)
        }
    }

    LaunchedEffect(destination) {
        when (destination) {
            TvDestination.Home -> {
                scoresViewModel.setSearchActive(false)
                scoresViewModel.updateSearchQuery("")
                scoresViewModel.selectLeague(League.ALL)
            }
            TvDestination.LiveNow -> {
                scoresViewModel.setSearchActive(false)
                scoresViewModel.updateSearchQuery("")
                scoresViewModel.showLiveOnly()
            }
            TvDestination.MyTeams -> {
                scoresViewModel.setSearchActive(false)
                scoresViewModel.updateSearchQuery("")
                scoresViewModel.showFavoritesOnly()
            }
            is TvDestination.LeagueView -> {
                scoresViewModel.setSearchActive(false)
                scoresViewModel.updateSearchQuery("")
                scoresViewModel.selectLeague(destination.league)
            }
            else -> Unit
        }
    }

    when (destination) {
        TvDestination.Replays -> {
            TvReplaysScreen(
                container = container,
                clockLabel = clockLabel,
                hideScoresDefault = spoilers.hideReplayScores,
                onBack = { onSelectDestination(TvDestination.Home) },
                onWatchReplay = { ch, q, label -> onWatchChannel(ch, q, label, true) }
            )
        }

        TvDestination.AllLeagues -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TvTokens.Background)
                    .padding(horizontal = TvTokens.PageMargin, vertical = TvTokens.GutterLg),
                verticalArrangement = Arrangement.spacedBy(TvTokens.GutterMd)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TvCornerPill("Back", Icons.Rounded.ChevronLeft) { onSelectDestination(TvDestination.Home) }
                        Text("All Leagues", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                    }
                    TvStatusScrimPill(clockLabel, alpha = 1f)
                }
                TvAllLeaguesGrid(
                    leagues = state.visibleLeagues.filter { it != League.SOCCER_ALL && it != League.ALL },
                    liveCounts = state.liveCountsByLeague,
                    onPickLeague = { onSelectDestination(TvDestination.LeagueView(it)) }
                )
            }
        }

        else -> {
            val gamesToShow = if (destination == TvDestination.Upcoming) {
                state.games.filter { it.isUpcoming }
            } else state.games

            val (myTeamGames, liveGames, upcomingGames, finalGames) = remember(gamesToShow, state.favoriteTeamKeys) {
                val favs = gamesToShow.filter { it.hasFavoriteTeam(state.favoriteTeamKeys) }
                val rest = gamesToShow.filterNot { it.hasFavoriteTeam(state.favoriteTeamKeys) }
                listOf(
                    favs,
                    rest.filter { it.isLive },
                    rest.filter { it.isUpcoming },
                    rest.filter { it.isFinal }
                )
            }

            val allLiveCount = remember(gamesToShow) { gamesToShow.count { it.isLive } }
            val liveStrip = remember(myTeamGames, liveGames) {
                (myTeamGames.filter { it.isLive } + liveGames).distinctBy { it.compositeKey }
            }
            val heroPool = remember(liveStrip, myTeamGames, upcomingGames, finalGames) {
                when {
                    liveStrip.isNotEmpty() -> liveStrip.take(8)
                    myTeamGames.isNotEmpty() -> myTeamGames.take(6)
                    upcomingGames.isNotEmpty() -> upcomingGames.take(6)
                    else -> finalGames.take(4)
                }
            }

            var focusedHeroKey by remember { mutableStateOf<String?>(null) }
            val heroGame = remember(heroPool, focusedHeroKey) {
                heroPool.firstOrNull { it.compositeKey == focusedHeroKey } ?: heroPool.firstOrNull()
            }

            val isSubView = destination != TvDestination.Home
            val todayIdx = state.dateOptions.indexOfFirst { it.label == "Today" }.coerceAtLeast(0)
            val yestIdx = (todayIdx - 1).coerceAtLeast(0)
            val tmrwIdx = (todayIdx + 1).coerceAtMost(state.dateOptions.lastIndex)

            if (state.isLoading && gamesToShow.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().background(TvTokens.Background),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(color = TvTokens.PrimaryContainer, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
                        Text("Loading tonight's slate…", fontSize = 14.sp, color = TvTokens.OnSurfaceVariant)
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(TvTokens.Background),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(TvTokens.GutterLg)
                ) {
                    // 1. FULL-BLEED DIAGONAL TEAM-COLOR HERO (includes minimal corner nav bar!)
                    item(key = "stitch_tonight_hero") {
                        TvStitchHeroSection(
                            heroGame = heroGame,
                            activeDestination = destination,
                            favoriteTeamKeys = state.favoriteTeamKeys,
                            matchedCount = heroGame?.let { state.matchedByGameId[it.id]?.size ?: 0 } ?: 0,
                            liveCount = allLiveCount,
                            dateShort = state.selectedDate.date.format(TV_SHORT_DATE_FMT),
                            clockLabel = clockLabel,
                            spoilersHidden = spoilersHidden,
                            hideHeroScore = heroGame?.let { g ->
                                (g.isFinal && spoilers.hideCompletedScores) ||
                                    (g.isLive && spoilers.hideAllLiveScores) ||
                                    (g.isLive && g.hasFavoriteTeam(state.favoriteTeamKeys) && spoilers.hideFavoriteLiveScores)
                            } ?: false,
                            activeChannelName = activeChannelName,
                            espnRepository = container.espnRepository,
                            onSelectDestination = onSelectDestination,
                            onOpenNowPlaying = onOpenNowPlaying,
                            onRefresh = { scoresViewModel.refresh(showPullIndicator = true) },
                            onToggleSpoilers = onToggleSpoilers,
                            onToggleFollowTeam = scoresViewModel::toggleFavoriteTeam,
                            onOpenTeamStats = { g, isAway -> onOpenTeamStats(g, isAway) },
                            onCompareChannels = { g -> onOpenGame(g) }
                        )
                    }

                    // Optional league/subview back + date bar
                    if (isSubView) {
                        item(key = "stitch_sub_bar") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = TvTokens.PageMargin),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TvCornerPill("Tonight", Icons.Rounded.ChevronLeft) { onSelectDestination(TvDestination.Home) }
                                Text(
                                    text = destination.label,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TvTokens.OnSurface,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )
                                Spacer(Modifier.weight(1f))
                                TvStitchFilterPill("Yesterday", state.selectedDateIndex == yestIdx) { scoresViewModel.selectDate(yestIdx) }
                                TvStitchFilterPill("Today", state.selectedDateIndex == todayIdx) { scoresViewModel.selectDate(todayIdx) }
                                TvStitchFilterPill("Upcoming", state.selectedDateIndex == tmrwIdx) { scoresViewModel.selectDate(tmrwIdx) }
                            }
                        }
                    }

                    // 2. LIVE NOW · N (4-col cards; focusing updates hero!)
                    if (liveStrip.isNotEmpty() || (isSubView && myTeamGames.isNotEmpty())) {
                        val liveList = if (isSubView) gamesToShow.filter { it.isLive } else liveStrip
                        if (liveList.isNotEmpty()) {
                            item(key = "stitch_live_hdr") {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = TvTokens.PageMargin),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Live now · ${liveList.size}",
                                        style = TabularTextStyles.clock,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TvTokens.OnSurface
                                    )
                                    TvTextLink("Open 4-screen Multiview →") {
                                        onSelectDestination(TvDestination.Multiview)
                                    }
                                }
                            }
                            itemsIndexed(liveList.chunked(4), key = { idx, r -> "slive_${r.first().compositeKey}_$idx" }) { _, rowGames ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = TvTokens.PageMargin),
                                    horizontalArrangement = Arrangement.spacedBy(TvTokens.GutterMd)
                                ) {
                                    for (i in 0 until 4) {
                                        val g = rowGames.getOrNull(i)
                                        if (g != null) {
                                            val matches = state.matchedByGameId[g.id].orEmpty()
                                            val hide = spoilers.hideAllLiveScores ||
                                                (g.hasFavoriteTeam(state.favoriteTeamKeys) && spoilers.hideFavoriteLiveScores)
                                            TvStitchLiveCard(
                                                game = g,
                                                matches = matches,
                                                hideScores = hide,
                                                modifier = Modifier.weight(1f),
                                                onFocused = { focusedHeroKey = g.compositeKey },
                                                onClick = { onOpenGame(g) }
                                            )
                                        } else Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    // 3. STARTING SOON (4-col upcoming cards)
                    val soonList = (myTeamGames.filter { it.isUpcoming } + upcomingGames).distinctBy { it.compositeKey }
                    if (soonList.isNotEmpty()) {
                        item(key = "stitch_soon_hdr") {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = TvTokens.PageMargin),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Starting soon",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TvTokens.OnSurface
                                )
                                if (!isSubView) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TvStitchFilterPill("Yesterday", state.selectedDateIndex == yestIdx) { scoresViewModel.selectDate(yestIdx) }
                                        TvStitchFilterPill("Today", state.selectedDateIndex == todayIdx) { scoresViewModel.selectDate(todayIdx) }
                                        TvStitchFilterPill("Upcoming", state.selectedDateIndex == tmrwIdx) { scoresViewModel.selectDate(tmrwIdx) }
                                    }
                                }
                            }
                        }
                        item(key = "stitch_soon_row") {
                            val now = remember { System.currentTimeMillis() }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = TvTokens.PageMargin),
                                horizontalArrangement = Arrangement.spacedBy(TvTokens.GutterMd)
                            ) {
                                val shown = soonList.take(4)
                                for (i in 0 until 4) {
                                    val g = shown.getOrNull(i)
                                    if (g != null) {
                                        val diffMin = g.startEpochMillis?.let { ((it - now) / 60_000L).toInt() }
                                        val timeLabel = when {
                                            diffMin != null && diffMin in 1..180 -> if (diffMin >= 60) "in ${diffMin / 60}h ${diffMin % 60}m" else "in ${diffMin}m"
                                            else -> g.formattedLocalStartTime()
                                        }
                                        TvStitchUpcomingCard(
                                            game = g,
                                            timeLabel = timeLabel,
                                            modifier = Modifier.weight(1f),
                                            onFocused = { focusedHeroKey = g.compositeKey },
                                            onClick = { onOpenGame(g) }
                                        )
                                    } else Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    // 4. BROWSE BY LEAGUE (5 cols) & FINAL · TAP FOR REPLAY (7 cols) SPLIT
                    if (!isSubView) {
                        item(key = "stitch_bottom_split") {
                            val railLeagues = state.visibleLeagues.filter { it != League.ALL && it != League.SOCCER_ALL }
                            val finList = (myTeamGames.filter { it.isFinal } + finalGames).distinctBy { it.compositeKey }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = TvTokens.PageMargin),
                                horizontalArrangement = Arrangement.spacedBy(TvTokens.GutterLg),
                                verticalAlignment = Alignment.Top
                            ) {
                                // Left 5 cols: Browse by league
                                Column(
                                    modifier = Modifier.weight(5f),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Browse by league",
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TvTokens.OnSurface
                                        )
                                        TvTextLink("All →") { onSelectDestination(TvDestination.AllLeagues) }
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        railLeagues.take(10).forEach { lg ->
                                            val live = state.liveCountsByLeague[lg] ?: 0
                                            TvStitchLeagueChip(
                                                league = lg,
                                                liveCount = live,
                                                onClick = { onSelectDestination(TvDestination.LeagueView(lg)) }
                                            )
                                        }
                                    }
                                }

                                // Right 7 cols: Final · Tap for replay · N
                                Column(
                                    modifier = Modifier.weight(7f),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Final · Tap for replay · ${finList.size}",
                                            style = TabularTextStyles.clock,
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TvTokens.OnSurface
                                        )
                                        TvTextLink("All replays →") { onSelectDestination(TvDestination.Replays) }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        val shownFin = finList.take(3)
                                        for (i in 0 until 3) {
                                            val fg = shownFin.getOrNull(i)
                                            if (fg != null) {
                                                TvStitchFinalMiniCard(
                                                    game = fg,
                                                    hideScores = spoilers.hideCompletedScores,
                                                    modifier = Modifier.weight(1f),
                                                    onClick = { onOpenGame(fg) }
                                                )
                                            } else Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    } else if (finalGames.isNotEmpty() || myTeamGames.any { it.isFinal }) {
                        val finList = (myTeamGames.filter { it.isFinal } + finalGames).distinctBy { it.compositeKey }
                        item(key = "stitch_sub_fin_hdr") {
                            Text(
                                text = "Final · ${finList.size}",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = TvTokens.OnSurface,
                                modifier = Modifier.padding(horizontal = TvTokens.PageMargin)
                            )
                        }
                        itemsIndexed(finList.chunked(3), key = { idx, r -> "sfin_${r.first().compositeKey}_$idx" }) { _, row ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = TvTokens.PageMargin),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                for (i in 0 until 3) {
                                    val g = row.getOrNull(i)
                                    if (g != null) {
                                        TvStitchFinalMiniCard(
                                            game = g,
                                            hideScores = spoilers.hideCompletedScores,
                                            modifier = Modifier.weight(1f),
                                            onClick = { onOpenGame(g) }
                                        )
                                    } else Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    if (gamesToShow.isEmpty()) {
                        item(key = "stitch_empty") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = state.errorMessage ?: "No games found for ${destination.label}.",
                                    color = TvTokens.OnSurfaceVariant,
                                    fontSize = 15.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvStitchHeroSection(
    heroGame: Game?,
    activeDestination: TvDestination,
    favoriteTeamKeys: Set<String>,
    matchedCount: Int,
    liveCount: Int,
    dateShort: String,
    clockLabel: String,
    spoilersHidden: Boolean,
    hideHeroScore: Boolean,
    activeChannelName: String?,
    espnRepository: com.apexsports.app.data.repository.EspnRepository,
    onSelectDestination: (TvDestination) -> Unit,
    onOpenNowPlaying: (() -> Unit)?,
    onRefresh: () -> Unit,
    onToggleSpoilers: () -> Unit,
    onToggleFollowTeam: (FavoriteTeam) -> Unit,
    onOpenTeamStats: (Game, Boolean) -> Unit,
    onCompareChannels: (Game) -> Unit
) {
    val awayColor = remember(heroGame?.awayTeam?.colorHex) {
        darkenColor(parseHexColor(heroGame?.awayTeam?.colorHex, Color(0xFF5C4404)), 0.78f)
    }
    val homeColor = remember(heroGame?.homeTeam?.colorHex) {
        darkenColor(parseHexColor(heroGame?.homeTeam?.colorHex, Color(0xFF004C54)), 0.78f)
    }
    var backdropUrl by remember(heroGame?.compositeKey) { mutableStateOf<String?>(null) }
    LaunchedEffect(heroGame?.compositeKey) {
        backdropUrl = heroGame?.let { runCatching { espnRepository.fetchEventBackdropUrl(it) }.getOrNull() }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(TvTokens.SurfaceContainerLow)
    ) {
        TvDiagonalSplitBackground(
            awayColor = awayColor,
            homeColor = homeColor,
            diagonalRatio = 0.06f,
            verticalSplit = false,
            modifier = Modifier.matchParentSize()
        )
        // Subtle clean stadium backdrop layered softly underneath text
        TvBackdropPhoto(
            imageUrl = backdropUrl,
            alpha = 0.22f,
            modifier = Modifier.matchParentSize()
        )
        // Soft bottom fade to deep slate #11131B for seamless rail transition
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.35f),
                        0.65f to Color.Transparent,
                        1.0f to TvTokens.Background.copy(alpha = 0.65f)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TvTokens.PageMargin, vertical = TvTokens.GutterLg),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Minimal ScoreBox-style Corner Navigation & Utility Bar (EXACT Stitch Tonight header!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TvCornerPill(
                        label = if (!activeChannelName.isNullOrBlank()) "Live: ${activeChannelName.take(12)}" else "Benny's Matches",
                        icon = Icons.Rounded.SportsScore,
                        badgeDotColor = if (!activeChannelName.isNullOrBlank()) TvTokens.Verified else null,
                        onClick = {
                            if (!activeChannelName.isNullOrBlank() && onOpenNowPlaying != null) onOpenNowPlaying()
                            else onSelectDestination(TvDestination.Home)
                        }
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(TvTokens.RadiusFull))
                            .background(TvTokens.SurfaceContainerLowest.copy(alpha = 0.80f))
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        TvHeroNavLink("Channels", activeDestination == TvDestination.LiveTv) { onSelectDestination(TvDestination.LiveTv) }
                        TvHeroNavLink("Networks", activeDestination == TvDestination.Networks) { onSelectDestination(TvDestination.Networks) }
                        TvHeroNavLink("Multiview", activeDestination == TvDestination.Multiview) { onSelectDestination(TvDestination.Multiview) }
                        TvHeroNavLink("Replays", activeDestination == TvDestination.Replays) { onSelectDestination(TvDestination.Replays) }
                        TvHeroNavLink("Settings", activeDestination == TvDestination.Settings) { onSelectDestination(TvDestination.Settings) }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TvStatusScrimPill("Tonight · $dateShort · $liveCount live", alpha = 0.80f)
                    TvIconScrimButton(Icons.Rounded.Refresh, "Refresh games", onClick = onRefresh)
                    TvIconScrimButton(Icons.Rounded.Search, "Search", onClick = { onSelectDestination(TvDestination.Search) })
                    TvIconScrimButton(
                        icon = if (spoilersHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        desc = if (spoilersHidden) "Scores hidden" else "Scores shown",
                        tint = if (spoilersHidden) TvTokens.Tertiary else TvTokens.OnSurface,
                        onClick = onToggleSpoilers
                    )
                    TvStatusScrimPill(clockLabel, alpha = 0.85f)
                }
            }

            // Hero Matchup Scoreboard (3 balanced columns matching `grid-cols-12`!)
            if (heroGame != null) {
                val awayFav = heroGame.awayTeam.favoriteKey(heroGame.league) in favoriteTeamKeys
                val homeFav = heroGame.homeTeam.favoriteKey(heroGame.league) in favoriteTeamKeys
                val awayCity = heroGame.awayTeam.displayName.substringBeforeLast(" ", "").ifBlank { heroGame.league.label }
                val homeCity = heroGame.homeTeam.displayName.substringBeforeLast(" ", "").ifBlank { heroGame.league.label }
                val awayShort = heroGame.awayTeam.shortDisplayName.ifBlank { heroGame.awayTeam.displayName }
                val homeShort = heroGame.homeTeam.shortDisplayName.ifBlank { heroGame.homeTeam.displayName }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left 4 cols: Away team
                    Column(
                        modifier = Modifier.weight(4f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            var awayFocused by remember { mutableStateOf(false) }
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(if (awayFocused) 2.dp else 0.dp, if (awayFocused) TvTokens.FocusRing else Color.Transparent, RoundedCornerShape(12.dp))
                                    .tvFocusableClick(onClick = { onOpenTeamStats(heroGame, true) }, onFocusedChange = { awayFocused = it })
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "$awayCity · Stats ›",
                                    fontSize = 14.sp,
                                    color = TvTokens.OnSurface.copy(alpha = 0.88f),
                                    maxLines = 1
                                )
                                Text(
                                    text = awayShort,
                                    fontSize = 38.sp,
                                    lineHeight = 42.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = TvTokens.OnSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TvFollowPill(
                                isFollowing = awayFav,
                                onClick = { onToggleFollowTeam(heroGame.awayTeam.toFavoriteTeam(heroGame.league)) }
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TvSmallLogo(heroGame.awayTeam.logoUrl, size = 46.dp, fallbackLabel = heroGame.awayTeam.abbreviation)
                            val netTag = heroGame.broadcasts.firstOrNull()?.take(16)
                            if (!netTag.isNullOrBlank()) {
                                Text(
                                    text = netTag,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TvTokens.OnSurface,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(TvTokens.RadiusSm))
                                        .background(TvTokens.SurfaceContainerLowest.copy(alpha = 0.80f))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // Center 4 cols: Live clock pill + display-xl scores + primary compare button
                    Column(
                        modifier = Modifier.weight(4f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TvStatusScrimPill(
                            text = when {
                                heroGame.isLive -> "${heroGame.league.label} · ${heroGame.shortDetail.ifBlank { "Live" }}"
                                heroGame.isFinal -> "${heroGame.league.label} · Final"
                                else -> "${heroGame.league.label} · ${heroGame.formattedLocalStartTime()}"
                            },
                            dotColor = if (heroGame.isLive) TvTokens.Live else null,
                            alpha = 0.85f
                        )
                        if (heroGame.isUpcoming) {
                            Text(
                                text = "VS",
                                style = TabularTextStyles.scoreSheet,
                                fontSize = 44.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = TvTokens.OnSurface
                            )
                        } else {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(28.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (hideHeroScore) "••" else heroGame.awayTeam.score,
                                    style = TabularTextStyles.scoreSheet,
                                    fontSize = 64.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = TvTokens.OnSurface
                                )
                                Text(
                                    text = if (hideHeroScore) "••" else heroGame.homeTeam.score,
                                    style = TabularTextStyles.scoreSheet,
                                    fontSize = 64.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = TvTokens.OnSurface
                                )
                            }
                        }
                        TvCornerPill(
                            label = if (matchedCount > 0) "Compare $matchedCount matched channels"
                            else if (heroGame.isFinal) "Find replays & streams"
                            else "Open matchup hub",
                            icon = Icons.Rounded.PlayArrow,
                            primary = true,
                            onClick = { onCompareChannels(heroGame) }
                        )
                    }

                    // Right 4 cols: Home team
                    Column(
                        modifier = Modifier.weight(4f),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TvFollowPill(
                                isFollowing = homeFav,
                                onClick = { onToggleFollowTeam(heroGame.homeTeam.toFavoriteTeam(heroGame.league)) }
                            )
                            var homeFocused by remember { mutableStateOf(false) }
                            Column(
                                horizontalAlignment = Alignment.End,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(if (homeFocused) 2.dp else 0.dp, if (homeFocused) TvTokens.FocusRing else Color.Transparent, RoundedCornerShape(12.dp))
                                    .tvFocusableClick(onClick = { onOpenTeamStats(heroGame, false) }, onFocusedChange = { homeFocused = it })
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "‹ Stats · $homeCity",
                                    fontSize = 14.sp,
                                    color = TvTokens.OnSurface.copy(alpha = 0.88f),
                                    maxLines = 1
                                )
                                Text(
                                    text = homeShort,
                                    fontSize = 38.sp,
                                    lineHeight = 42.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = TvTokens.OnSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            heroGame.venue?.takeIf { it.isNotBlank() }?.let { venue ->
                                Text(
                                    text = venue,
                                    fontSize = 13.sp,
                                    color = TvTokens.OnSurface.copy(alpha = 0.86f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TvSmallLogo(heroGame.homeTeam.logoUrl, size = 46.dp, fallbackLabel = heroGame.homeTeam.abbreviation)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvHeroNavLink(label: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> TvTokens.SurfaceContainerHigh
        selected -> TvTokens.PrimaryContainer
        else -> Color.Transparent
    }
    val fg = when {
        focused || selected -> TvTokens.OnSurface
        else -> TvTokens.OnSurfaceVariant
    }
    Text(
        text = label,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = fg,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(TvTokens.RadiusFull))
            .background(bg)
            .border(if (focused) 1.5.dp else 0.dp, if (focused) TvTokens.FocusRing else Color.Transparent, RoundedCornerShape(TvTokens.RadiusFull))
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 12.dp, vertical = 5.dp)
    )
}

@Composable
private fun TvIconScrimButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    tint: Color = TvTokens.OnSurface,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(TvTokens.SurfaceContainerHigh)
            .border(if (focused) 2.dp else 1.dp, if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant.copy(alpha = 0.55f), CircleShape)
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it }),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, desc, tint = tint, modifier = Modifier.size(16.dp))
    }
}

@Composable
fun TvFollowPill(isFollowing: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(TvTokens.RadiusFull))
            .background(TvTokens.SurfaceContainerLowest.copy(alpha = 0.90f))
            .border(
                if (focused) 2.dp else 1.dp,
                if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant,
                RoundedCornerShape(TvTokens.RadiusFull)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = if (isFollowing) Icons.Rounded.Star else Icons.Rounded.StarOutline,
            contentDescription = null,
            tint = if (isFollowing) TvTokens.Verified else TvTokens.OnSurface,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = if (isFollowing) "Following" else "Follow",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = TvTokens.OnSurface,
            maxLines = 1
        )
    }
}

@Composable
private fun TvStitchLiveCard(
    game: Game,
    matches: List<ChannelMatch>,
    hideScores: Boolean,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bestQ = matches.firstOrNull()?.channel?.name?.let { tvChannelQualityTag(it) } ?: if (matches.isNotEmpty()) "HD" else null
    val isHighQ = bestQ == "4K"
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(TvTokens.RadiusLg))
            .background(TvTokens.SurfaceContainer)
            .border(
                width = 2.dp,
                color = if (focused) TvTokens.FocusRing else Color.Transparent,
                shape = RoundedCornerShape(TvTokens.RadiusLg)
            )
            .tvFocusableClick(
                onClick = onClick,
                onFocusedChange = {
                    focused = it
                    if (it) onFocused()
                }
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "● ${game.shortDetail.ifBlank { "Live" }}",
                style = TabularTextStyles.clock,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = TvTokens.Live,
                maxLines = 1
            )
            Text(
                text = game.league.label.uppercase(),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = TvTokens.OnSurfaceVariant
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = game.awayTeam.shortDisplayName.ifBlank { game.awayTeam.displayName },
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = TvTokens.OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (hideScores) "••" else game.awayTeam.score,
                    style = TabularTextStyles.scoreLarge,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = TvTokens.OnSurface
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = game.homeTeam.shortDisplayName.ifBlank { game.homeTeam.displayName },
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = TvTokens.OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (hideScores) "••" else game.homeTeam.score,
                    style = TabularTextStyles.scoreLarge,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = TvTokens.OnSurface
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = TvTokens.OutlineVariant.copy(alpha = 0.65f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = game.broadcasts.firstOrNull().orEmpty().ifBlank { if (matches.isNotEmpty()) "${matches.size} feeds" else "Streams" },
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = TvTokens.OnSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (bestQ != null) {
                Text(
                    text = bestQ,
                    fontFamily = TvTokens.MonoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isHighQ) TvTokens.Verified else TvTokens.OnSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TvStitchUpcomingCard(
    game: Game,
    timeLabel: String,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(TvTokens.RadiusLg))
            .background(TvTokens.SurfaceContainer)
            .border(
                width = 2.dp,
                color = if (focused) TvTokens.FocusRing else Color.Transparent,
                shape = RoundedCornerShape(TvTokens.RadiusLg)
            )
            .tvFocusableClick(
                onClick = onClick,
                onFocusedChange = {
                    focused = it
                    if (it) onFocused()
                }
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(timeLabel, style = TabularTextStyles.clock, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = TvTokens.OnSurfaceVariant)
            Text(game.league.label.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TvTokens.OnSurfaceVariant)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "${game.awayTeam.shortDisplayName} @ ${game.homeTeam.shortDisplayName}",
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Bold,
                color = TvTokens.OnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = game.broadcasts.take(2).joinToString(" · ").ifBlank { "Broadcast TBA" },
                fontSize = 12.5.sp,
                color = TvTokens.OnSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TvStitchFinalMiniCard(
    game: Game,
    hideScores: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(TvTokens.RadiusLg))
            .background(TvTokens.SurfaceContainer)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant.copy(alpha = 0.7f),
                shape = RoundedCornerShape(TvTokens.RadiusLg)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(game.league.label.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TvTokens.OnSurfaceVariant)
            Text("FT", fontFamily = TvTokens.MonoFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurfaceVariant)
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(game.awayTeam.shortDisplayName, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(if (hideScores) "••" else game.awayTeam.score, style = TabularTextStyles.scoreLarge, fontSize = 15.sp, color = TvTokens.OnSurface)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(game.homeTeam.shortDisplayName, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(if (hideScores) "••" else game.homeTeam.score, style = TabularTextStyles.scoreLarge, fontSize = 15.sp, color = TvTokens.OnSurfaceVariant)
            }
        }
    }
}

@Composable
private fun TvStitchLeagueChip(league: League, liveCount: Int, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(TvTokens.RadiusFull))
            .background(TvTokens.SurfaceContainerHigh)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant,
                shape = RoundedCornerShape(TvTokens.RadiusFull)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 13.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(leagueFallbackIcon(league), null, tint = TvTokens.Primary, modifier = Modifier.size(16.dp))
        Text(league.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TvTokens.OnSurface)
        if (liveCount > 0) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(TvTokens.Live))
        }
    }
}

@Composable
fun TvStitchFilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        selected -> TvTokens.PrimaryContainer
        else -> TvTokens.SurfaceContainerHigh
    }
    val fg = when {
        selected -> TvTokens.OnPrimaryContainer
        else -> TvTokens.OnSurfaceVariant
    }
    Text(
        text = label,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = fg,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(TvTokens.RadiusFull))
            .background(bg)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) TvTokens.FocusRing else if (selected) Color.Transparent else TvTokens.OutlineVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(TvTokens.RadiusFull)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 13.dp, vertical = 6.dp)
    )
}

@Composable
private fun TvTextLink(label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Text(
        text = label,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = TvTokens.Primary,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .border(if (focused) 1.5.dp else 0.dp, if (focused) TvTokens.FocusRing else Color.Transparent, RoundedCornerShape(8.dp))
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 6.dp, vertical = 3.dp)
    )
}

@Composable
private fun TvAllLeaguesGrid(
    leagues: List<League>,
    liveCounts: Map<League, Int>,
    onPickLeague: (League) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        itemsIndexed(leagues.chunked(4), key = { i, _ -> "lgrow_$i" }) { _, rowLeagues ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (i in 0 until 4) {
                    val lg = rowLeagues.getOrNull(i)
                    if (lg != null) {
                        var focused by remember { mutableStateOf(false) }
                        val live = liveCounts[lg] ?: 0
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                .background(TvTokens.SurfaceContainer)
                                .border(
                                    width = if (focused) 2.dp else 1.dp,
                                    color = if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(TvTokens.RadiusLg)
                                )
                                .tvFocusableClick(onClick = { onPickLeague(lg) }, onFocusedChange = { focused = it })
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TvSmallLogo(lg.cdnLogoUrl, size = 30.dp, fallbackIcon = leagueFallbackIcon(lg), fallbackLabel = lg.label)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(lg.label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                                Text(
                                    text = if (live > 0) "● $live live" else lg.fullName,
                                    fontSize = 11.5.sp,
                                    color = if (live > 0) TvTokens.Live else TvTokens.OnSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * Exact Stitch `Replays` screen (`benny_s_matches_replays/code.html`):
 * - Header: `‹ Replays  Final · Tap for replay` + `Spoiler-free: On/Off` + clock
 * - Date pills (`Today`, `Yesterday`, `This Week`) + League pills
 * - 3-col replay cards with diagonal team-color top split, league/FT chips, big scores, bottom Watch replay pill
 */
@Composable
private fun TvReplaysScreen(
    container: AppContainer,
    clockLabel: String,
    hideScoresDefault: Boolean,
    onBack: () -> Unit,
    onWatchReplay: (IptvChannel, List<IptvChannel>, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var groups by remember { mutableStateOf(container.replayRepository.getCachedReplays()) }
    var loading by remember { mutableStateOf(groups.isEmpty()) }
    var spoilerFree by remember { mutableStateOf(hideScoresDefault) }
    var peekedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedDate by remember { mutableStateOf("All") }
    var selectedLeague by remember { mutableStateOf("All Leagues") }

    LaunchedEffect(Unit) {
        runCatching {
            val order = container.settingsRepository.leagueOrder.first()
            val hidden = container.settingsRepository.hiddenLeagues.first()
            val visible = order.filter { it !in hidden && it != League.ALL }
            if (!container.replayRepository.hasValidCache(visible)) {
                loading = true
                groups = container.replayRepository.getReplays(visible, forceRefresh = false)
            } else {
                groups = container.replayRepository.getCachedReplays()
            }
        }
        loading = false
    }

    val leagueOptions = remember(groups) {
        listOf("All Leagues") + groups.map { it.game.league.label }.distinct().take(6)
    }
    val visibleGroups = remember(groups, selectedLeague, selectedDate) {
        groups.filter { grp ->
            val leagueOk = selectedLeague == "All Leagues" || grp.game.league.label == selectedLeague
            val dateOk = when (selectedDate) {
                "Today" -> grp.airedLabel.contains("Today", ignoreCase = true)
                "Yesterday" -> grp.airedLabel.contains("Yesterday", ignoreCase = true)
                else -> true
            }
            leagueOk && dateOk
        }.ifEmpty {
            if (selectedDate != "All") groups.filter { selectedLeague == "All Leagues" || it.game.league.label == selectedLeague }
            else emptyList()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TvTokens.Background)
            .padding(horizontal = TvTokens.PageMargin, vertical = TvTokens.GutterLg),
        verticalArrangement = Arrangement.spacedBy(TvTokens.GutterMd)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                TvCornerPill("Replays", Icons.Rounded.ChevronLeft, onClick = onBack)
                Text("Final · Tap for replay", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TvCornerPill(
                    label = "Rescan",
                    icon = Icons.Rounded.Refresh
                ) {
                    scope.launch {
                        loading = true
                        val order = container.settingsRepository.leagueOrder.first()
                        val hidden = container.settingsRepository.hiddenLeagues.first()
                        val visible = order.filter { it !in hidden && it != League.ALL }
                        groups = container.replayRepository.getReplays(visible, forceRefresh = true)
                        loading = false
                    }
                }
                TvCornerPill(
                    label = if (spoilerFree) "Spoiler-free: On" else "Spoiler-free: Off",
                    icon = if (spoilerFree) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    iconTint = TvTokens.Primary
                ) { spoilerFree = !spoilerFree }
                TvStatusScrimPill(clockLabel, alpha = 1f)
            }
        }

        // Date & League filter pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("All", "Today", "Yesterday").forEach { d ->
                    TvStitchFilterPill(if (d == "All") "This Week" else d, selectedDate == d) { selectedDate = d }
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(leagueOptions, key = { "rl_$it" }) { lg ->
                    TvStitchFilterPill(lg, selectedLeague == lg) { selectedLeague = lg }
                }
            }
        }

        if (loading) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = TvTokens.PrimaryContainer, strokeWidth = 3.dp)
            }
        } else if (visibleGroups.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("No replays found yet. Sync a catch-up playlist & XMLTV guide.", color = TvTokens.OnSurfaceVariant, fontSize = 15.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                itemsIndexed(visibleGroups.chunked(3), key = { idx, r -> "sr_${r.first().game.compositeKey}_$idx" }) { _, row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        for (i in 0 until 3) {
                            val group = row.getOrNull(i)
                            if (group != null) {
                                val key = group.game.compositeKey
                                val showScore = !spoilerFree || key in peekedKeys
                                TvStitchReplayCard(
                                    group = group,
                                    showScore = showScore,
                                    modifier = Modifier.weight(1f),
                                    onWatch = {
                                        if (spoilerFree && key !in peekedKeys && group.candidates.isEmpty()) {
                                            peekedKeys = peekedKeys + key
                                        }
                                        val top = group.candidates.firstOrNull() ?: return@TvStitchReplayCard
                                        val queue = group.candidates.map { c ->
                                            c.channel.copy(streamUrl = c.replayUrl, fallbackStreamUrl = null)
                                        }
                                        onWatchReplay(queue.first(), queue, "Replay: ${group.game.displayMatchup}")
                                    }
                                )
                            } else Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvStitchReplayCard(
    group: ReplayEventGroup,
    showScore: Boolean,
    modifier: Modifier = Modifier,
    onWatch: () -> Unit
) {
    val g = group.game
    val top = group.candidates.firstOrNull()
    val awayColor = remember(g.awayTeam.colorHex) { darkenColor(parseHexColor(g.awayTeam.colorHex, Color(0xFF9C131C)), 0.90f) }
    val homeColor = remember(g.homeTeam.colorHex) { darkenColor(parseHexColor(g.homeTeam.colorHex, Color(0xFF1B458F)), 0.72f) }
    var focused by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(TvTokens.RadiusXl))
            .background(TvTokens.SurfaceContainer)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant.copy(alpha = 0.7f),
                shape = RoundedCornerShape(TvTokens.RadiusXl)
            )
            .tvFocusableClick(onClick = onWatch, onFocusedChange = { focused = it })
    ) {
        // Diagonal team-color top panel
        Box(modifier = Modifier.fillMaxWidth().height(168.dp)) {
            TvDiagonalSplitBackground(
                awayColor = awayColor,
                homeColor = homeColor,
                diagonalRatio = 0.14f,
                verticalSplit = false,
                modifier = Modifier.matchParentSize()
            )
            Column(
                modifier = Modifier.fillMaxSize().padding(18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = g.league.label.uppercase(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TvTokens.OnSurface,
                        modifier = Modifier
                            .clip(RoundedCornerShape(TvTokens.RadiusSm))
                            .background(TvTokens.SurfaceContainerLowest.copy(alpha = 0.85f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                    Text(
                        text = "FT",
                        fontFamily = TvTokens.MonoFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = TvTokens.OnSurface,
                        modifier = Modifier
                            .clip(RoundedCornerShape(TvTokens.RadiusSm))
                            .background(TvTokens.SurfaceContainerLowest.copy(alpha = 0.85f))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(g.awayTeam.shortDisplayName, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(if (showScore) g.awayTeam.score else "••", style = TabularTextStyles.scoreSheet, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, color = TvTokens.OnSurface)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(g.homeTeam.shortDisplayName, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface.copy(alpha = 0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(if (showScore) g.homeTeam.score else "••", style = TabularTextStyles.scoreSheet, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, color = TvTokens.OnSurface.copy(alpha = 0.9f))
                    }
                }
            }
        }
        // Bottom metadata + Watch replay pill
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = top?.channel?.name ?: "No archive matched",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = TvTokens.OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOfNotNull(
                        if (top?.isConfirmed == true) "Full Match" else "Time-based",
                        group.airedLabel,
                        top?.channel?.name?.let { tvChannelQualityTag(it) }
                    ).joinToString(" · "),
                    fontFamily = TvTokens.MonoFamily,
                    fontSize = 11.sp,
                    color = TvTokens.OnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(TvTokens.RadiusFull))
                    .background(if (focused) TvTokens.PrimaryContainer else TvTokens.SurfaceContainerHigh)
                    .border(
                        1.dp,
                        if (focused) Color.Transparent else TvTokens.OutlineVariant,
                        RoundedCornerShape(TvTokens.RadiusFull)
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = if (focused) TvTokens.OnPrimaryContainer else TvTokens.OnSurface,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (top != null) "Watch replay" else "Unavailable",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (focused) TvTokens.OnPrimaryContainer else TvTokens.OnSurface,
                    maxLines = 1
                )
            }
        }
    }
}

private fun leagueFallbackIcon(lg: League) = when (lg) {
    League.NFL, League.NCAAF -> Icons.Rounded.SportsFootball
    League.NBA, League.WNBA, League.NCAAM, League.NCAAW -> Icons.Rounded.SportsBasketball
    League.MLB -> Icons.Rounded.SportsBaseball
    League.NHL -> Icons.Rounded.SportsHockey
    League.PGA -> Icons.Rounded.SportsGolf
    League.ATP, League.WTA -> Icons.Rounded.SportsTennis
    League.UFC, League.BOXING -> Icons.Rounded.SportsMma
    League.F1 -> Icons.Rounded.SportsMotorsports
    else -> Icons.Rounded.SportsSoccer
}

private val TV_SHORT_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d")
private val TV_STITCH_CLOCK_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

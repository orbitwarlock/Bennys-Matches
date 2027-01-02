package com.apexsports.app.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsBaseball
import androidx.compose.material.icons.rounded.SportsBasketball
import androidx.compose.material.icons.rounded.SportsFootball
import androidx.compose.material.icons.rounded.SportsGolf
import androidx.compose.material.icons.rounded.SportsHockey
import androidx.compose.material.icons.rounded.SportsMma
import androidx.compose.material.icons.rounded.SportsMotorsports
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.SportsTennis
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexsports.app.core.AppContainer
import com.apexsports.app.domain.model.ChannelMatch
import com.apexsports.app.domain.model.ContinueWatchingItem
import com.apexsports.app.domain.model.EpgProgram
import com.apexsports.app.domain.model.FavoriteTeam
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.League
import com.apexsports.app.domain.model.ReplayEventGroup
import com.apexsports.app.domain.model.SpoilerSettings
import com.apexsports.app.ui.components.BennysBrandIcon
import com.apexsports.app.ui.scores.ScoresViewModel
import com.apexsports.app.ui.theme.TabularTextStyles
import com.apexsports.app.ui.theme.parseHexColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.withFrameNanos
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private sealed class ScoreBoxHeroTarget {
    data class GameHero(val game: Game) : ScoreBoxHeroTarget()
    data class ChannelHero(val channel: IptvChannel, val group: String) : ScoreBoxHeroTarget()
    data class NetworkHero(val group: TvNetworkGroup) : ScoreBoxHeroTarget()
}

/**
 * Exact ScoreBoxTV Home Screen matching Videos 0, 1 & 2:
 * - Pinned top Hero (~46% height) that stays fixed while scrolling shelves underneath!
 * - Morphs instantly between:
 *   1. Vivid diagonal team-color Game Hero (records, crests, heart favorite, scores, broadcasts, venue)
 *   2. Brand-tinted Channel Hero (logo, live EPG show, time range, description, Next)
 *   3. Brand-tinted Network Hero (callsign, matched count, live show, episode details, Next)
 * - Scrolling shelves directly beneath: Today, Recently watched, Followed networks (N followed), Finished
 */
@Composable
fun TvHomeScreen(
    destination: TvDestination,
    scoresViewModel: ScoresViewModel,
    container: AppContainer,
    activeChannelName: String? = null,
    spoilersHidden: Boolean = false,
    recentChannels: List<IptvChannel> = emptyList(),
    initialFocusRequester: FocusRequester = remember { FocusRequester() },
    drawerReturnTick: Int = 0,
    onSelectDestination: (TvDestination) -> Unit,
    onOpenNowPlaying: (() -> Unit)? = null,
    onToggleSpoilers: () -> Unit = {},
    onOpenGame: (Game) -> Unit,
    onOpenTeamStats: (Game, Boolean) -> Unit,
    onOpenNetwork: (String) -> Unit = { onSelectDestination(TvDestination.Networks) },
    onWatchBestGame: (Game) -> Unit,
    onOpenMultiviewGame: (Game) -> Unit,
    onWatchChannel: (IptvChannel, List<IptvChannel>, String, Boolean) -> Unit
) {
    val context = LocalContext.current
    val state by scoresViewModel.uiState.collectAsStateWithLifecycle()
    val spoilers by container.settingsRepository.spoilerSettings.collectAsStateWithLifecycle(SpoilerSettings())

    var clockLabel by remember {
        mutableStateOf(Instant.now().atZone(ZoneId.systemDefault()).format(SB_CLOCK_FMT))
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            clockLabel = Instant.now().atZone(ZoneId.systemDefault()).format(SB_CLOCK_FMT)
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
                initialFocusRequester = initialFocusRequester,
                onBack = { onSelectDestination(TvDestination.Home) },
                onWatchReplay = { ch, q, label -> onWatchChannel(ch, q, label, true) }
            )
        }

        TvDestination.AllLeagues -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TvTokens.Background)
                    .padding(horizontal = TvTokens.PageMargin, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TvCornerPill("Home", Icons.Rounded.ChevronLeft) { onSelectDestination(TvDestination.Home) }
                        Text("Games & Leagues", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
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

            // Strictly Game-Focused Home shelves, ALWAYS sorting followed/favorite teams FIRST!
            val (liveShelfGames, upcomingShelfGames, finishedGames) = remember(gamesToShow, state.favoriteTeamKeys) {
                val favFirst = compareByDescending<Game> { it.hasFavoriteTeam(state.favoriteTeamKeys) }
                val live = gamesToShow.filter { it.isLive }.sortedWith(favFirst).distinctBy { it.compositeKey }
                val up = gamesToShow.filter { it.isUpcoming }.sortedWith(favFirst).distinctBy { it.compositeKey }
                val fin = gamesToShow.filter { it.isFinal }.sortedWith(favFirst).distinctBy { it.compositeKey }
                Triple(live, up, fin)
            }

            // Default Hero target = first followed/live game, else first followed/upcoming, else first finished
            val defaultGame = liveShelfGames.firstOrNull() ?: upcomingShelfGames.firstOrNull() ?: finishedGames.firstOrNull()
            var heroTarget by remember { mutableStateOf<ScoreBoxHeroTarget?>(null) }
            var pendingHero by remember { mutableStateOf<ScoreBoxHeroTarget?>(null) }
            LaunchedEffect(pendingHero) {
                val next = pendingHero ?: return@LaunchedEffect
                delay(110L) // Don't redraw the entire featured panel on every held D-pad tick.
                heroTarget = next
            }
            // Use the freshest score object even if a previously selected hero is remembered.
            val currentHero = when (val selected = heroTarget) {
                is ScoreBoxHeroTarget.GameHero -> {
                    val updated = gamesToShow.firstOrNull { it.compositeKey == selected.game.compositeKey }
                    updated?.let { ScoreBoxHeroTarget.GameHero(it) }
                }
                else -> selected
            }
            val activeHero = currentHero ?: defaultGame?.let { ScoreBoxHeroTarget.GameHero(it) }
            val heroAlpha by androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (pendingHero != null && pendingHero != heroTarget) 0.88f else 1f,
                animationSpec = androidx.compose.animation.core.tween(durationMillis = 125),
                label = "tv_hero_focus_settle"
            )

            // Remember exact last-focused game card so returning from the left nav rail ALWAYS lands back with a crisp visible cursor!
            val hasAnyGame = defaultGame != null
            var lastFocusedGameKey by remember(destination) { mutableStateOf<String?>(null) }
            val lastFocusedCardRequester = remember(destination) { FocusRequester() }
            var hasRequestedInitialFocus by remember(destination) { mutableStateOf(false) }
            LaunchedEffect(destination, hasAnyGame) {
                if (hasAnyGame && !hasRequestedInitialFocus) {
                    withFrameNanos { }
                    withFrameNanos { }
                    if (runCatching { initialFocusRequester.requestFocus() }.isSuccess) {
                        hasRequestedInitialFocus = true
                    }
                }
            }
            LaunchedEffect(drawerReturnTick) {
                if (drawerReturnTick > 0) {
                    withFrameNanos { }
                    withFrameNanos { }
                    val restoredLast = if (lastFocusedGameKey != null) {
                        runCatching { lastFocusedCardRequester.requestFocus() }.isSuccess
                    } else false
                    if (!restoredLast) {
                        runCatching { initialFocusRequester.requestFocus() }
                    }
                }
            }

            // Load EPG live info lazily ONLY for Channel / Network heroes (skip entirely for Game heroes!)
            var heroEpgNow by remember { mutableStateOf<EpgProgram?>(null) }
            var heroEpgNext by remember { mutableStateOf<EpgProgram?>(null) }
            val epgHeroKey = when (activeHero) {
                is ScoreBoxHeroTarget.ChannelHero -> "ch_${activeHero.channel.id}"
                is ScoreBoxHeroTarget.NetworkHero -> "net_${activeHero.group.def.id}"
                else -> null
            }
            LaunchedEffect(epgHeroKey) {
                if (epgHeroKey == null) {
                    if (heroEpgNow != null) heroEpgNow = null
                    if (heroEpgNext != null) heroEpgNext = null
                    return@LaunchedEffect
                }
                val tvgIds = when (activeHero) {
                    is ScoreBoxHeroTarget.ChannelHero -> listOfNotNull(activeHero.channel.tvgId?.lowercase()?.takeIf { it.isNotBlank() }).toSet()
                    is ScoreBoxHeroTarget.NetworkHero -> activeHero.group.channels.mapNotNull { it.tvgId?.lowercase()?.takeIf { s -> s.isNotBlank() } }.take(6).toSet()
                    else -> emptySet()
                }
                if (tvgIds.isEmpty()) {
                    heroEpgNow = null
                    heroEpgNext = null
                } else {
                    val progs = withContext(Dispatchers.IO) {
                        val now = System.currentTimeMillis()
                        runCatching {
                            container.database.getProgramsForTvgIds(tvgIds, now - 3600_000L, now + 4 * 3600_000L)
                                .sortedBy { it.startEpochMillis }
                        }.getOrDefault(emptyList())
                    }
                    val now = System.currentTimeMillis()
                    heroEpgNow = progs.firstOrNull { it.startEpochMillis <= now && it.endEpochMillis >= now } ?: progs.firstOrNull()
                    heroEpgNext = progs.firstOrNull { it.startEpochMillis > (heroEpgNow?.startEpochMillis ?: now) }
                }
            }

            val isSubView = destination != TvDestination.Home
            val todayIdx = state.dateOptions.indexOfFirst { it.label == "Today" }.coerceAtLeast(0)
            val yestIdx = (todayIdx - 1).coerceAtLeast(0)
            val tmrwIdx = (todayIdx + 1).coerceAtMost(state.dateOptions.lastIndex)

            // Concept A: Inline Home filter bar (All · Live · Following · active leagues · Final)
            var activeHomeFilter by remember(destination) { mutableStateOf("All") }
            val homeFilterLeagues = remember(gamesToShow, state.visibleLeagues) {
                val present = gamesToShow.map { it.league }.toSet()
                state.visibleLeagues.filter { it in present && it != League.ALL && it != League.SOCCER_ALL }
            }
            val effectiveFilter = remember(activeHomeFilter, homeFilterLeagues) {
                if (activeHomeFilter in listOf("All", "Live", "Following", "Final") ||
                    homeFilterLeagues.any { it.label == activeHomeFilter }
                ) activeHomeFilter else "All"
            }
            val (filteredLive, filteredUpcoming, filteredFinal) = remember(
                liveShelfGames, upcomingShelfGames, finishedGames, effectiveFilter, state.favoriteTeamKeys
            ) {
                val matchFn: (Game) -> Boolean = when (effectiveFilter) {
                    "All" -> { _ -> true }
                    "Live" -> { g -> g.isLive }
                    "Following" -> { g -> g.hasFavoriteTeam(state.favoriteTeamKeys) }
                    "Final" -> { g -> g.isFinal }
                    else -> { g -> g.league.label == effectiveFilter }
                }
                Triple(
                    liveShelfGames.filter(matchFn),
                    upcomingShelfGames.filter(matchFn),
                    finishedGames.filter(matchFn)
                )
            }
            val filteredTotal = filteredLive.size + filteredUpcoming.size + filteredFinal.size
            val favTotal = remember(liveShelfGames, upcomingShelfGames, finishedGames, state.favoriteTeamKeys) {
                (liveShelfGames + upcomingShelfGames + finishedGames).count { it.hasFavoriteTeam(state.favoriteTeamKeys) }
            }

            Column(modifier = Modifier.fillMaxSize().background(TvTokens.Background)) {
                // SLIM PINNED DIAGONAL HERO (~36% height — frees room for 8–12 diagonal game cards below!)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(206.dp)
                        .graphicsLayer { alpha = heroAlpha }
                ) {
                    when (activeHero) {
                        is ScoreBoxHeroTarget.GameHero -> {
                            val g = activeHero.game
                            val hide = (g.isFinal && spoilers.hideCompletedScores) ||
                                (g.isLive && spoilers.hideAllLiveScores) ||
                                (g.isLive && g.hasFavoriteTeam(state.favoriteTeamKeys) && spoilers.hideFavoriteLiveScores)
                            ScoreBoxGameHero(
                                game = g,
                                dateLong = state.selectedDate.date.format(SB_DATE_LONG_FMT),
                                clockLabel = clockLabel,
                                isSubViewTitle = if (isSubView) destination.label else "Tonight",
                                hideScores = hide,
                                awayFav = g.awayTeam.favoriteKey(g.league) in state.favoriteTeamKeys,
                                homeFav = g.homeTeam.favoriteKey(g.league) in state.favoriteTeamKeys,
                                onRefresh = { scoresViewModel.refresh(showPullIndicator = true) },
                                onToggleAwayFav = { scoresViewModel.toggleFavoriteTeam(g.awayTeam.toFavoriteTeam(g.league)) },
                                onToggleHomeFav = { scoresViewModel.toggleFavoriteTeam(g.homeTeam.toFavoriteTeam(g.league)) },
                                onOpenStats = { isAway -> onOpenTeamStats(g, isAway) },
                                onOpenMatchup = { onOpenGame(g) }
                            )
                        }

                        is ScoreBoxHeroTarget.ChannelHero -> {
                            ScoreBoxChannelHero(
                                channel = activeHero.channel,
                                dateLong = state.selectedDate.date.format(SB_DATE_LONG_FMT),
                                clockLabel = clockLabel,
                                nowProg = heroEpgNow,
                                nextProg = heroEpgNext,
                                onRefresh = { scoresViewModel.refresh(showPullIndicator = true) },
                                onWatch = { onWatchChannel(activeHero.channel, recentChannels.ifEmpty { listOf(activeHero.channel) }, activeHero.channel.groupTitle, false) }
                            )
                        }

                        is ScoreBoxHeroTarget.NetworkHero -> {
                            val grp = activeHero.group
                            ScoreBoxNetworkHero(
                                group = grp,
                                dateLong = state.selectedDate.date.format(SB_DATE_LONG_FMT),
                                clockLabel = clockLabel,
                                nowProg = heroEpgNow,
                                nextProg = heroEpgNext,
                                onRefresh = { scoresViewModel.refresh(showPullIndicator = true) },
                                onOpenNetwork = { onOpenNetwork(grp.def.id) }
                            )
                        }

                        null -> {
                            // Empty / loading top banner
                            Box(
                                modifier = Modifier.fillMaxSize().background(TvTokens.SurfaceContainerLow),
                                contentAlignment = Alignment.Center
                            ) {
                                if (state.isLoading) {
                                    CircularProgressIndicator(color = TvTokens.PrimaryContainer, strokeWidth = 3.dp)
                                } else {
                                    Text("No games available for this date.", color = TvTokens.OnSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                // INLINE FILTER STRIP (1 click to filter Live, Following, any active league, or Final!)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TvTokens.SurfaceContainerLowest)
                        .padding(horizontal = TvTokens.PageMargin, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isSubView) {
                            item(key = "hf_back_home") {
                                TvCornerPill("Home", Icons.Rounded.ChevronLeft) { onSelectDestination(TvDestination.Home) }
                            }
                            item(key = "hf_yest") {
                                TvStitchFilterPill("Yesterday", state.selectedDateIndex == yestIdx) { scoresViewModel.selectDate(yestIdx) }
                            }
                            item(key = "hf_today") {
                                TvStitchFilterPill("Today", state.selectedDateIndex == todayIdx) { scoresViewModel.selectDate(todayIdx) }
                            }
                            item(key = "hf_tmrw") {
                                TvStitchFilterPill("Upcoming", state.selectedDateIndex == tmrwIdx) { scoresViewModel.selectDate(tmrwIdx) }
                            }
                        }
                        item(key = "hf_all") {
                            TvStitchFilterPill("All", effectiveFilter == "All") { activeHomeFilter = "All" }
                        }
                        if (liveShelfGames.isNotEmpty()) {
                            item(key = "hf_live") {
                                TvStitchFilterPill("● Live (${liveShelfGames.size})", effectiveFilter == "Live") { activeHomeFilter = "Live" }
                            }
                        }
                        if (favTotal > 0) {
                            item(key = "hf_fav") {
                                TvStitchFilterPill("★ Following ($favTotal)", effectiveFilter == "Following") { activeHomeFilter = "Following" }
                            }
                        }
                        itemsIndexed(homeFilterLeagues, key = { _, lg -> "hfl_${lg.id}" }) { _, lg ->
                            TvStitchFilterPill(lg.label, effectiveFilter == lg.label) { activeHomeFilter = lg.label }
                        }
                        if (finishedGames.isNotEmpty()) {
                            item(key = "hf_final") {
                                TvStitchFilterPill("Final (${finishedGames.size})", effectiveFilter == "Final") { activeHomeFilter = "Final" }
                            }
                        }
                    }
                    Text(
                        text = "$filteredTotal shown",
                        style = TabularTextStyles.clock,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TvTokens.OnSurfaceVariant
                    )
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(TvTokens.OutlineVariant.copy(alpha = 0.45f)))

                // 4-COLUMN RESPONSIVE DIAGONAL GAME GRID (Live -> Upcoming -> Final, followed teams first!)
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth().background(TvTokens.Background),
                    contentPadding = PaddingValues(horizontal = TvTokens.PageMargin, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (filteredTotal == 0) {
                        item(key = "sb_grid_empty") {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (state.isLoading) "Loading games…" else "No games match \"$effectiveFilter\" right now.",
                                    color = TvTokens.OnSurfaceVariant,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }

                    // 1. LIVE GAMES GRID
                    if (filteredLive.isNotEmpty()) {
                        item(key = "sb_live_hdr") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TvLiveDot(size = 8.dp)
                                Text("Live games", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                                Text("${filteredLive.size}", style = TabularTextStyles.clock, fontSize = 12.sp, color = TvTokens.Live)
                            }
                        }
                        itemsIndexed(
                            items = filteredLive.chunked(4),
                            key = { rIdx, row -> "sbl_r_${rIdx}_${row.first().compositeKey}" }
                        ) { rIdx, rowGames ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                for (cIdx in 0 until 4) {
                                    val g = rowGames.getOrNull(cIdx)
                                    if (g != null) {
                                        val isFav = g.hasFavoriteTeam(state.favoriteTeamKeys)
                                        val hide = spoilers.hideAllLiveScores || (isFav && spoilers.hideFavoriteLiveScores)
                                        val isVeryFirst = rIdx == 0 && cIdx == 0
                                        val isLastCard = lastFocusedGameKey == g.compositeKey
                                        ScoreBoxGameCard(
                                            game = g,
                                            isFav = isFav,
                                            hideScores = hide,
                                            modifier = Modifier
                                                .weight(1f)
                                                .then(if (isVeryFirst) Modifier.focusRequester(initialFocusRequester) else Modifier)
                                                .then(if (isLastCard) Modifier.focusRequester(lastFocusedCardRequester) else Modifier),
                                            onFocused = {
                                                lastFocusedGameKey = g.compositeKey
                                                pendingHero = ScoreBoxHeroTarget.GameHero(g)
                                            },
                                            onClick = { onOpenGame(g) }
                                        )
                                    } else {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    // 2. UPCOMING GAMES GRID
                    if (filteredUpcoming.isNotEmpty()) {
                        item(key = "sb_up_hdr") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = if (filteredLive.isNotEmpty()) 6.dp else 0.dp)
                            ) {
                                Text("Upcoming games", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                                Text("${filteredUpcoming.size}", style = TabularTextStyles.clock, fontSize = 12.sp, color = TvTokens.OnSurfaceVariant)
                            }
                        }
                        itemsIndexed(
                            items = filteredUpcoming.take(40).chunked(4),
                            key = { rIdx, row -> "sbu_r_${rIdx}_${row.first().compositeKey}" }
                        ) { rIdx, rowGames ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                for (cIdx in 0 until 4) {
                                    val g = rowGames.getOrNull(cIdx)
                                    if (g != null) {
                                        val isFav = g.hasFavoriteTeam(state.favoriteTeamKeys)
                                        val isVeryFirst = filteredLive.isEmpty() && rIdx == 0 && cIdx == 0
                                        val isLastCard = lastFocusedGameKey == g.compositeKey
                                        ScoreBoxGameCard(
                                            game = g,
                                            isFav = isFav,
                                            hideScores = false,
                                            modifier = Modifier
                                                .weight(1f)
                                                .then(if (isVeryFirst) Modifier.focusRequester(initialFocusRequester) else Modifier)
                                                .then(if (isLastCard) Modifier.focusRequester(lastFocusedCardRequester) else Modifier),
                                            onFocused = {
                                                lastFocusedGameKey = g.compositeKey
                                                pendingHero = ScoreBoxHeroTarget.GameHero(g)
                                            },
                                            onClick = { onOpenGame(g) }
                                        )
                                    } else {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    // 3. FINISHED GAMES GRID
                    if (filteredFinal.isNotEmpty()) {
                        item(key = "sb_fin_hdr") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = if (filteredLive.isNotEmpty() || filteredUpcoming.isNotEmpty()) 6.dp else 0.dp)
                            ) {
                                Text("Finished games", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                                Text("${filteredFinal.size}", style = TabularTextStyles.clock, fontSize = 12.sp, color = TvTokens.OnSurfaceVariant)
                            }
                        }
                        itemsIndexed(
                            items = filteredFinal.take(40).chunked(4),
                            key = { rIdx, row -> "sbf_r_${rIdx}_${row.first().compositeKey}" }
                        ) { rIdx, rowGames ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                for (cIdx in 0 until 4) {
                                    val g = rowGames.getOrNull(cIdx)
                                    if (g != null) {
                                        val isVeryFirst = filteredLive.isEmpty() && filteredUpcoming.isEmpty() && rIdx == 0 && cIdx == 0
                                        val isLastCard = lastFocusedGameKey == g.compositeKey
                                        ScoreBoxGameCard(
                                            game = g,
                                            isFav = g.hasFavoriteTeam(state.favoriteTeamKeys),
                                            hideScores = spoilers.hideCompletedScores,
                                            modifier = Modifier
                                                .weight(1f)
                                                .then(if (isVeryFirst) Modifier.focusRequester(initialFocusRequester) else Modifier)
                                                .then(if (isLastCard) Modifier.focusRequester(lastFocusedCardRequester) else Modifier),
                                            onFocused = {
                                                lastFocusedGameKey = g.compositeKey
                                                pendingHero = ScoreBoxHeroTarget.GameHero(g)
                                            },
                                            onClick = { onOpenGame(g) }
                                        )
                                    } else {
                                        Spacer(Modifier.weight(1f))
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
private fun ScoreBoxGameHero(
    game: Game,
    dateLong: String,
    clockLabel: String,
    isSubViewTitle: String,
    hideScores: Boolean,
    awayFav: Boolean,
    homeFav: Boolean,
    onRefresh: () -> Unit,
    onToggleAwayFav: () -> Unit,
    onToggleHomeFav: () -> Unit,
    onOpenStats: (Boolean) -> Unit,
    onOpenMatchup: () -> Unit
) {
    val awayColor = remember(game.awayTeam.colorHex) {
        vividTeamColor(parseHexColor(game.awayTeam.colorHex, Color(0xFF0E63BE)), Color(0xFF0E63BE))
    }
    val homeColor = remember(game.homeTeam.colorHex) {
        vividTeamColor(parseHexColor(game.homeTeam.colorHex, Color(0xFFD91E26)), Color(0xFFD91E26))
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Vivid diagonal split matching Videos 0, 1 & 2!
        TvDiagonalSplitBackground(
            awayColor = awayColor,
            homeColor = homeColor,
            diagonalRatio = 0.055f,
            verticalSplit = false,
            modifier = Modifier.matchParentSize()
        )
        // Very light bottom gradient just for broadcast/venue readability
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.20f),
                        0.72f to Color.Transparent,
                        1.0f to Color.Black.copy(alpha = 0.34f)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = TvTokens.PageMargin, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar: [icon] Tonight Wednesday, December 30  |  [Final]  |  [Refresh games] 10:48 PM
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BennysBrandIcon(size = 20.dp)
                    Text(isSubViewTitle, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    Text(dateLong, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White.copy(alpha = 0.85f))
                }

                // Centered status pill with league icon
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(TvTokens.RadiusMd))
                        .background(Color(0xDD1A1D29))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(TvTokens.RadiusMd))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    TvSmallLogo(game.league.cdnLogoUrl, size = 18.dp, fallbackLabel = game.league.label)
                    if (game.isLive) TvLiveDot(size = 6.dp)
                    Text(
                        text = when {
                            game.isLive -> game.shortDetail.ifBlank { "Live" }
                            game.isFinal -> "Final"
                            else -> game.formattedLocalStartTime()
                        },
                        style = TabularTextStyles.clock,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvCornerPill("Refresh games", Icons.Rounded.Refresh, onClick = onRefresh)
                    Text(clockLabel, style = TabularTextStyles.clock, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }

            val awayFg = contrastTextOn(awayColor)
            val homeFg = contrastTextOn(homeColor)
            var awayNameFocused by remember { mutableStateOf(false) }
            var awayFavFocused by remember { mutableStateOf(false) }
            var homeNameFocused by remember { mutableStateOf(false) }
            var homeFavFocused by remember { mutableStateOf(false) }

            // Center giant ScoreBox matchup row (individual team/heart buttons own focus — no nested clickable wrapper!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Team
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    game.awayTeam.record?.takeIf { it.isNotBlank() }?.let { rec ->
                        Text(rec, style = TabularTextStyles.record, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = awayFg.copy(alpha = 0.85f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TvTeamLogoBadge(game.awayTeam.logoUrl, size = 50.dp, fallbackLabel = game.awayTeam.abbreviation)
                        Text(
                            text = game.awayTeam.shortDisplayName.ifBlank { game.awayTeam.displayName },
                            fontSize = 30.sp,
                            lineHeight = 34.sp,
                            fontWeight = FontWeight.Black,
                            color = if (awayNameFocused) TvTokens.FocusRingText else awayFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (awayNameFocused) TvTokens.FocusRing else Color.Transparent)
                                .tvFocusableClick(onClick = { onOpenStats(true) }, onFocusedChange = { awayNameFocused = it })
                                .padding(horizontal = if (awayNameFocused) 8.dp else 0.dp)
                        )
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(if (awayFavFocused) TvTokens.FocusRing else Color.Transparent)
                                .tvFocusableClick(onClick = onToggleAwayFav, onFocusedChange = { awayFavFocused = it }),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (awayFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Favorite away team",
                                tint = when {
                                    awayFavFocused -> Color(0xFFE11D48)
                                    awayFav -> Color(0xFFFF4D6D)
                                    else -> awayFg.copy(alpha = 0.72f)
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Giant Centered Scores
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(38.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (game.isUpcoming) {
                        Text(
                            text = "VS",
                            style = TabularTextStyles.scoreSheet,
                            fontSize = 42.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    } else {
                        Text(
                            text = if (hideScores) "••" else game.awayTeam.score,
                            style = TabularTextStyles.scoreSheet,
                            fontSize = 54.sp,
                            fontWeight = FontWeight.Bold,
                            color = awayFg
                        )
                        Text(
                            text = if (hideScores) "••" else game.homeTeam.score,
                            style = TabularTextStyles.scoreSheet,
                            fontSize = 54.sp,
                            fontWeight = FontWeight.Bold,
                            color = homeFg
                        )
                    }
                }

                // Right Team
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    game.homeTeam.record?.takeIf { it.isNotBlank() }?.let { rec ->
                        Text(rec, style = TabularTextStyles.record, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = homeFg.copy(alpha = 0.85f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(if (homeFavFocused) TvTokens.FocusRing else Color.Transparent)
                                .tvFocusableClick(onClick = onToggleHomeFav, onFocusedChange = { homeFavFocused = it }),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (homeFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Favorite home team",
                                tint = when {
                                    homeFavFocused -> Color(0xFFE11D48)
                                    homeFav -> Color(0xFFFF4D6D)
                                    else -> homeFg.copy(alpha = 0.72f)
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = game.homeTeam.shortDisplayName.ifBlank { game.homeTeam.displayName },
                            fontSize = 30.sp,
                            lineHeight = 34.sp,
                            fontWeight = FontWeight.Black,
                            color = if (homeNameFocused) TvTokens.FocusRingText else homeFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (homeNameFocused) TvTokens.FocusRing else Color.Transparent)
                                .tvFocusableClick(onClick = { onOpenStats(false) }, onFocusedChange = { homeNameFocused = it })
                                .padding(horizontal = if (homeNameFocused) 8.dp else 0.dp)
                        )
                        TvTeamLogoBadge(game.homeTeam.logoUrl, size = 50.dp, fallbackLabel = game.homeTeam.abbreviation)
                    }
                }
            }

            // Bottom broadcast chips (left) + venue name (right)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = game.broadcasts.take(3).joinToString("  •  ").ifBlank { "Press OK for channels & replay options" },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = awayFg.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                game.venue?.takeIf { it.isNotBlank() }?.let { v ->
                    Text(
                        text = v,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = homeFg.copy(alpha = 0.88f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ScoreBoxChannelHero(
    channel: IptvChannel,
    dateLong: String,
    clockLabel: String,
    nowProg: EpgProgram?,
    nextProg: EpgProgram?,
    onRefresh: () -> Unit,
    onWatch: () -> Unit
) {
    val accent = remember(channel.name) {
        val up = channel.name.uppercase()
        when {
            "TSN" in up || "ESPN" in up -> Color(0xFFB91C1C)
            "FOX" in up || "CBS" in up -> Color(0xFF1D4ED8)
            "NBC" in up || "TNT" in up -> Color(0xFF4F46E5)
            else -> Color(0xFF2563EB)
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tvChannelHeroBrush(accent))
            .padding(horizontal = TvTokens.PageMargin, vertical = 12.dp)
            .tvFocusableClick(onClick = onWatch)
    ) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BennysBrandIcon(size = 20.dp)
                    Text("Tonight", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    Text(dateLong, fontSize = 13.sp, color = Color.White.copy(alpha = 0.82f))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvCornerPill("Refresh games", Icons.Rounded.Refresh, onClick = onRefresh)
                    Text(clockLabel, style = TabularTextStyles.clock, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Box(
                    modifier = Modifier
                        .width(126.dp)
                        .height(86.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    TvSmallLogo(channel.logoUrl, size = 64.dp, fallbackLabel = channel.name)
                }
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(channel.name, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(channel.playlistName.takeIf { it.isNotBlank() }, channel.groupTitle).joinToString(" | "), fontSize = 13.sp, color = Color.White.copy(alpha = 0.80f))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(nowProg?.title ?: "Live Sports Broadcast", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Box(Modifier.size(7.dp).clip(CircleShape).background(TvTokens.Verified))
                        Text("Live", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TvTokens.Verified)
                    }
                    nowProg?.let { p ->
                        val s = Instant.ofEpochMilli(p.startEpochMillis).atZone(ZoneId.systemDefault()).format(SB_CLOCK_FMT)
                        val e = Instant.ofEpochMilli(p.endEpochMillis).atZone(ZoneId.systemDefault()).format(SB_CLOCK_FMT)
                        Text("$s – $e", style = TabularTextStyles.clock, fontSize = 12.sp, color = Color.White.copy(alpha = 0.78f))
                    }
                    nowProg?.description?.takeIf { it.isNotBlank() }?.let { desc ->
                        Text(desc, fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.76f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            Text(
                text = "Next: ${nextProg?.title ?: "Press OK to watch ${channel.name}"}",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.88f)
            )
        }
    }
}

@Composable
private fun ScoreBoxNetworkHero(
    group: TvNetworkGroup,
    dateLong: String,
    clockLabel: String,
    nowProg: EpgProgram?,
    nextProg: EpgProgram?,
    onRefresh: () -> Unit,
    onOpenNetwork: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tvChannelHeroBrush(Color(0xFF1D4ED8)))
            .padding(horizontal = TvTokens.PageMargin, vertical = 12.dp)
            .tvFocusableClick(onClick = onOpenNetwork)
    ) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BennysBrandIcon(size = 20.dp)
                    Text("Tonight", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    Text(dateLong, fontSize = 13.sp, color = Color.White.copy(alpha = 0.82f))
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvCornerPill("Refresh games", Icons.Rounded.Refresh, onClick = onRefresh)
                    Text(clockLabel, style = TabularTextStyles.clock, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Box(
                    modifier = Modifier
                        .width(126.dp)
                        .height(86.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(group.def.callsign, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(group.def.name, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    Text("${group.def.country} · ${group.channels.size} matched channels", fontSize = 13.sp, color = Color.White.copy(alpha = 0.80f))
                    Text(
                        text = group.liveGames.firstOrNull()?.displayMatchup ?: nowProg?.title ?: "Live Sports Network",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    nowProg?.description?.takeIf { it.isNotBlank() }?.let { d ->
                        Text(d, fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.78f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            Text(
                text = "Next: ${nextProg?.title ?: group.upcomingGames.firstOrNull()?.displayMatchup ?: "Open ${group.def.name} page →"}",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.88f)
            )
        }
    }
}

@Composable
private fun ScoreBoxGameCard(
    game: Game,
    isFav: Boolean,
    hideScores: Boolean,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val statusText = remember(game.compositeKey, game.isLive, game.isFinal, game.shortDetail, game.startTimeIso) {
        when {
            game.isLive -> game.shortDetail.ifBlank { "Live" }
            game.isFinal -> "Final"
            else -> game.formattedLocalStartTime()
        }
    }
    // Match the Hero banner's exact vivid left-to-right diagonal split style!
    val awayColor = remember(game.awayTeam.colorHex) {
        vividTeamColor(parseHexColor(game.awayTeam.colorHex, Color(0xFF0E63BE)), Color(0xFF0E63BE))
    }
    val homeColor = remember(game.homeTeam.colorHex) {
        vividTeamColor(parseHexColor(game.homeTeam.colorHex, Color(0xFFD91E26)), Color(0xFFD91E26))
    }
    val awayFg = contrastTextOn(awayColor)
    val homeFg = contrastTextOn(homeColor)

    Box(
        modifier = modifier
            .height(98.dp)
            .tvFocusScale(focused, 1.04f)
            .clip(RoundedCornerShape(TvTokens.RadiusMd))
            .border(
                width = if (focused) 3.5.dp else 1.dp,
                color = if (focused) TvTokens.FocusRing else Color.White.copy(alpha = 0.22f),
                shape = RoundedCornerShape(TvTokens.RadiusMd)
            )
            .tvFocusableClick(
                onClick = onClick,
                onFocusedChange = {
                    focused = it
                    if (it) onFocused()
                }
            )
    ) {
        // Exact same left-to-right diagonal split as ScoreBoxGameHero!
        TvDiagonalSplitBackground(
            awayColor = awayColor,
            homeColor = homeColor,
            diagonalRatio = 0.055f,
            verticalSplit = false,
            modifier = Modifier.matchParentSize()
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = if (focused) 0.14f else 0.24f),
                        0.5f to Color.Black.copy(alpha = if (focused) 0.04f else 0.10f),
                        1.0f to Color.Black.copy(alpha = if (focused) 0.22f else 0.34f)
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar: status chip on left, favorite heart on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.Black.copy(alpha = 0.52f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    if (game.isLive) TvLiveDot(size = 5.dp)
                    Text(
                        text = statusText,
                        style = TabularTextStyles.clock,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1
                    )
                }
                if (isFav) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = null,
                            tint = Color(0xFFFF6B81),
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = game.league.label,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.Black.copy(alpha = 0.45f))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                } else {
                    Text(
                        text = game.league.label,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.92f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.45f))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }

            // Center row: Away team (LEFT) | Score / VS (MIDDLE on diagonal seam) | Home team (RIGHT)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Away side
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    TvTeamLogoBadge(game.awayTeam.logoUrl, size = 28.dp, fallbackLabel = game.awayTeam.abbreviation)
                    Text(
                        text = game.awayTeam.abbreviation.ifBlank { game.awayTeam.shortDisplayName },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        color = awayFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Center Score / VS straddling the diagonal seam
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    if (game.isUpcoming) {
                        Text(
                            text = "VS",
                            style = TabularTextStyles.scoreLarge,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    } else {
                        Text(
                            text = if (hideScores) "••" else game.awayTeam.score,
                            style = TabularTextStyles.scoreLarge,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black,
                            color = awayFg
                        )
                        Text(
                            text = if (hideScores) "••" else game.homeTeam.score,
                            style = TabularTextStyles.scoreLarge,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black,
                            color = homeFg
                        )
                    }
                }

                // Home side
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    TvTeamLogoBadge(game.homeTeam.logoUrl, size = 28.dp, fallbackLabel = game.homeTeam.abbreviation)
                    Text(
                        text = game.homeTeam.abbreviation.ifBlank { game.homeTeam.shortDisplayName },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        color = homeFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End
                    )
                }
            }

            // Bottom subtle broadcast/league label
            Text(
                text = game.broadcasts.firstOrNull().orEmpty().ifBlank { game.league.label },
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}

@Composable
private fun ScoreBoxChannelTile(
    channel: IptvChannel,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val qTag = tvChannelQualityTag(channel.name)
    Column(
        modifier = Modifier.width(176.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .clip(RoundedCornerShape(TvTokens.RadiusMd))
                .background(TvTokens.SurfaceContainerHigh)
                .border(
                    width = if (focused) 2.5.dp else 1.dp,
                    color = if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(TvTokens.RadiusMd)
                )
                .tvFocusableClick(
                    onClick = onClick,
                    onFocusedChange = {
                        focused = it
                        if (it) onFocused()
                    }
                )
                .padding(8.dp)
        ) {
            Text(
                text = qTag,
                fontFamily = TvTokens.MonoFamily,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = TvTokens.OnSurface,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
            Box(Modifier.align(Alignment.Center)) {
                TvSmallLogo(channel.logoUrl, size = 46.dp, fallbackLabel = channel.name)
            }
        }
        Text(channel.name, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(channel.groupTitle.ifBlank { channel.playlistName }, fontSize = 10.sp, color = TvTokens.OnSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ScoreBoxNetworkTile(
    group: TvNetworkGroup,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.width(156.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp)
                .clip(RoundedCornerShape(TvTokens.RadiusMd))
                .background(if (focused) TvTokens.PrimaryContainer else TvTokens.SurfaceContainerHigh)
                .border(
                    width = if (focused) 2.5.dp else 1.dp,
                    color = if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(TvTokens.RadiusMd)
                )
                .tvFocusableClick(
                    onClick = onClick,
                    onFocusedChange = {
                        focused = it
                        if (it) onFocused()
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = group.def.callsign,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (focused) TvTokens.OnPrimaryContainer else TvTokens.OnSurface,
                maxLines = 1
            )
        }
        Text(group.def.name, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${group.channels.size} channels · ${group.def.country}", fontSize = 10.sp, color = TvTokens.OnSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            imageVector = if (isFollowing) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = null,
            tint = if (isFollowing) Color(0xFFFF6B81) else TvTokens.OnSurface,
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
fun TvStitchFilterPill(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    logoUrl: String? = null,
    fallbackIcon: ImageVector? = null,
    fallbackLabel: String? = null,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> TvTokens.FocusRing
        selected -> TvTokens.PrimaryContainer
        else -> TvTokens.SurfaceContainerHigh
    }
    val fg = when {
        focused -> TvTokens.FocusRingText
        selected -> TvTokens.OnPrimaryContainer
        else -> TvTokens.OnSurfaceVariant
    }
    val hasLogo = !logoUrl.isNullOrBlank() || fallbackIcon != null
    Row(
        modifier = modifier
            .tvFocusScale(focused, 1.05f)
            .clip(RoundedCornerShape(TvTokens.RadiusFull))
            .background(bg)
            .border(
                width = if (focused) 2.5.dp else 1.dp,
                color = if (focused) TvTokens.FocusRing else if (selected) TvTokens.Primary else TvTokens.OutlineVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(TvTokens.RadiusFull)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(
                start = if (hasLogo) 8.dp else 13.dp,
                end = 13.dp,
                top = if (hasLogo) 5.dp else 6.dp,
                bottom = if (hasLogo) 5.dp else 6.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (hasLogo) {
            TvSmallLogo(
                logoUrl = logoUrl,
                size = 17.dp,
                fallbackIcon = fallbackIcon,
                fallbackLabel = fallbackLabel ?: label
            )
        }
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (focused || selected) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = fg,
            maxLines = 1
        )
    }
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
                                .padding(14.dp),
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

@Composable
private fun TvReplaysScreen(
    container: AppContainer,
    clockLabel: String,
    hideScoresDefault: Boolean,
    initialFocusRequester: FocusRequester = remember { FocusRequester() },
    onBack: () -> Unit,
    onWatchReplay: (IptvChannel, List<IptvChannel>, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var groups by remember { mutableStateOf<List<com.apexsports.app.domain.model.ReplayEventGroup>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var isRescanning by remember { mutableStateOf(false) }
    var spoilerFree by remember { mutableStateOf(hideScoresDefault) }
    var selectedLeague by remember { mutableStateOf("All Leagues") }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        withFrameNanos { }
        runCatching { initialFocusRequester.requestFocus() }
        runCatching {
            val cached = container.replayRepository.getCachedReplaysAsync()
            if (cached.isNotEmpty()) {
                groups = cached
                loading = false
            }
            val order = container.settingsRepository.leagueOrder.first()
            val hidden = container.settingsRepository.hiddenLeagues.first()
            val visible = order.filter { it !in hidden && it != League.ALL }
            if (!container.replayRepository.hasValidCacheAsync(visible)) {
                if (cached.isEmpty()) loading = true
                groups = container.replayRepository.getReplays(visible, forceRefresh = false)
            } else {
                groups = container.replayRepository.getCachedReplaysAsync()
            }
        }
        loading = false
    }

    val leagueOptions = remember(groups) {
        listOf<League?>(null) + groups.map { it.game.league }.distinct().take(6)
    }
    val visibleGroups = remember(groups, selectedLeague) {
        groups.filter { selectedLeague == "All Leagues" || it.game.league.label == selectedLeague }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TvTokens.Background)
            .padding(horizontal = TvTokens.PageMargin, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvCornerPill("Home", Icons.Rounded.ChevronLeft, onClick = onBack)
                Text("Replays", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TvCornerPill(if (isRescanning) "Scanning…" else "Rescan", Icons.Rounded.Refresh) {
                    if (isRescanning) return@TvCornerPill
                    isRescanning = true
                    loading = true
                    scope.launch {
                        try {
                            runCatching {
                                val order = container.settingsRepository.leagueOrder.first()
                                val hidden = container.settingsRepository.hiddenLeagues.first()
                                val visible = order.filter { it !in hidden && it != League.ALL }
                                groups = container.replayRepository.getReplays(visible, forceRefresh = true)
                            }
                        } finally {
                            isRescanning = false
                            loading = false
                        }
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

        LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            itemsIndexed(leagueOptions, key = { _, lg -> "rl_${lg?.id ?: "all"}" }) { idx, lg ->
                val pillLabel = lg?.label ?: "All Leagues"
                TvStitchFilterPill(
                    label = pillLabel,
                    selected = selectedLeague == pillLabel,
                    logoUrl = lg?.cdnLogoUrl,
                    fallbackIcon = lg?.let { leagueFallbackIcon(it) },
                    fallbackLabel = lg?.label,
                    modifier = if (idx == 0) Modifier.focusRequester(initialFocusRequester) else Modifier
                ) { selectedLeague = pillLabel }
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
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                itemsIndexed(visibleGroups.chunked(3), key = { idx, r -> "sr_${r.first().game.compositeKey}_$idx" }) { _, row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        for (i in 0 until 3) {
                            val group = row.getOrNull(i)
                            if (group != null) {
                                val g = group.game
                                val top = group.candidates.firstOrNull()
                                val awayC = vividTeamColor(parseHexColor(g.awayTeam.colorHex, Color(0xFF9C131C)), Color(0xFF9C131C))
                                val homeC = vividTeamColor(parseHexColor(g.homeTeam.colorHex, Color(0xFF1B458F)), Color(0xFF1B458F))
                                val awayFg = contrastTextOn(awayC)
                                val homeFg = contrastTextOn(homeC)
                                var focused by remember { mutableStateOf(false) }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .tvFocusScale(focused, 1.028f)
                                        .clip(RoundedCornerShape(TvTokens.RadiusXl))
                                        .background(TvTokens.SurfaceContainer)
                                        .border(
                                            width = if (focused) 3.dp else 1.dp,
                                            color = if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant.copy(alpha = 0.65f),
                                            shape = RoundedCornerShape(TvTokens.RadiusXl)
                                        )
                                        .tvFocusableClick(
                                            onClick = {
                                                if (top == null) return@tvFocusableClick
                                                val q = group.candidates.map { c -> c.channel.copy(streamUrl = c.replayUrl, fallbackStreamUrl = null) }
                                                onWatchReplay(q.first(), q, "Replay: ${g.displayMatchup}")
                                            },
                                            onFocusedChange = { focused = it }
                                        )
                                ) {
                                    Box(modifier = Modifier.fillMaxWidth().height(166.dp)) {
                                        TvDiagonalSplitBackground(
                                            awayColor = awayC,
                                            homeColor = homeC,
                                            diagonalRatio = 0.08f,
                                            modifier = Modifier.matchParentSize()
                                        )
                                        // Subtle edge vignette keeps white/light halves readable while grounding crests
                                        Box(
                                            modifier = Modifier
                                                .matchParentSize()
                                                .background(
                                                    Brush.verticalGradient(
                                                        0.0f to Color.Black.copy(alpha = 0.16f),
                                                        0.48f to Color.Black.copy(alpha = 0.02f),
                                                        1.0f to Color.Black.copy(alpha = 0.22f)
                                                    )
                                                )
                                        )
                                        Column(
                                            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 11.dp),
                                            verticalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            // Top: League logo + name pill (left) | FT badge (right)
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(TvTokens.RadiusFull))
                                                        .background(Color(0x9E0A0C12))
                                                        .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(TvTokens.RadiusFull))
                                                        .padding(start = 5.dp, end = 8.dp, top = 3.dp, bottom = 3.dp)
                                                ) {
                                                    TvSmallLogo(
                                                        logoUrl = g.league.cdnLogoUrl,
                                                        size = 15.dp,
                                                        fallbackIcon = leagueFallbackIcon(g.league),
                                                        fallbackLabel = g.league.label
                                                    )
                                                    Text(
                                                        text = g.league.label.uppercase(),
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = Color.White,
                                                        maxLines = 1
                                                    )
                                                }
                                                Text(
                                                    text = "FT",
                                                    fontFamily = TvTokens.MonoFamily,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(TvTokens.RadiusFull))
                                                        .background(Color(0x9E0A0C12))
                                                        .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(TvTokens.RadiusFull))
                                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }

                                            // Center: Away crest + name (left) | Scores / spoiler dots pill (middle) | Home crest + name (right)
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                // Away side
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    TvTeamLogoBadge(
                                                        logoUrl = g.awayTeam.logoUrl,
                                                        size = 54.dp,
                                                        fallbackLabel = g.awayTeam.abbreviation
                                                    )
                                                    Text(
                                                        text = g.awayTeam.shortDisplayName.ifBlank { g.awayTeam.displayName },
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.Black,
                                                        color = awayFg,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        textAlign = TextAlign.Center
                                                    )
                                                }

                                                // Centered Score / Spoiler-free Pill straddling diagonal seam
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(Color(0xB80A0C12))
                                                        .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(10.dp))
                                                        .padding(horizontal = 9.dp, vertical = 5.dp)
                                                ) {
                                                    Text(
                                                        text = if (spoilerFree) "••" else g.awayTeam.score,
                                                        style = TabularTextStyles.scoreSheet,
                                                        fontSize = 17.sp,
                                                        fontWeight = FontWeight.Black,
                                                        color = Color.White
                                                    )
                                                    Text(
                                                        text = "–",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White.copy(alpha = 0.48f)
                                                    )
                                                    Text(
                                                        text = if (spoilerFree) "••" else g.homeTeam.score,
                                                        style = TabularTextStyles.scoreSheet,
                                                        fontSize = 17.sp,
                                                        fontWeight = FontWeight.Black,
                                                        color = Color.White
                                                    )
                                                }

                                                // Home side
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    TvTeamLogoBadge(
                                                        logoUrl = g.homeTeam.logoUrl,
                                                        size = 54.dp,
                                                        fallbackLabel = g.homeTeam.abbreviation
                                                    )
                                                    Text(
                                                        text = g.homeTeam.shortDisplayName.ifBlank { g.homeTeam.displayName },
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.Black,
                                                        color = homeFg,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        textAlign = TextAlign.Center
                                                    )
                                                }
                                            }
                                            Spacer(Modifier.height(1.dp))
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(top?.channel?.name ?: "No archive", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = TvTokens.OnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(group.airedLabel, fontSize = 11.sp, color = TvTokens.OnSurfaceVariant)
                                        }
                                        val watchFg = if (focused) TvTokens.OnPrimaryContainer else TvTokens.OnSurface
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(TvTokens.RadiusFull))
                                                .background(if (focused) TvTokens.PrimaryContainer else TvTokens.SurfaceContainerHigh)
                                                .padding(horizontal = 11.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, null, tint = watchFg, modifier = Modifier.size(14.dp))
                                            Text("Watch", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = watchFg)
                                        }
                                    }
                                }
                            } else Spacer(Modifier.weight(1f))
                        }
                    }
                }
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

private val SB_DATE_LONG_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, MMMM d")
private val SB_CLOCK_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

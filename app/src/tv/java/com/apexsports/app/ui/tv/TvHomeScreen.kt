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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
    val allChannels by container.iptvRepository.channels.collectAsStateWithLifecycle()
    val continueWatching by container.settingsRepository.continueWatching.collectAsStateWithLifecycle(emptyList())
    val followedNetIds = remember(destination) { TvPrefs.getFollowedNetworks(context) }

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

            val (todayGames, finishedGames) = remember(gamesToShow, state.favoriteTeamKeys) {
                val favs = gamesToShow.filter { it.hasFavoriteTeam(state.favoriteTeamKeys) }
                val live = gamesToShow.filter { it.isLive }
                val up = gamesToShow.filter { it.isUpcoming }
                val activeList = (favs + live + up).distinctBy { it.compositeKey }
                val fin = gamesToShow.filter { it.isFinal }.distinctBy { it.compositeKey }
                val primary = if (activeList.isNotEmpty()) activeList else fin.take(6)
                primary to fin
            }

            // Build Recently Watched channels list (persisted continueWatching + live session recents + top sports channels)
            val recentDisplayChannels = remember(recentChannels, continueWatching, allChannels) {
                val byId = allChannels.associateBy { it.id }
                val persisted = continueWatching.mapNotNull { byId[it.channelId] }
                val combined = (recentChannels + persisted).distinctBy { it.id }
                if (combined.size >= 4) combined.take(10)
                else (combined + allChannels.take(8)).distinctBy { it.id }.take(10)
            }

            // Build Followed Networks row
            val followedNetworks = remember(allChannels, state.games, followedNetIds) {
                TvNetworkCatalog.buildGroups(allChannels, state.games, followedNetIds)
                    .filter { it.def.id in followedNetIds }
                    .ifEmpty { TvNetworkCatalog.buildGroups(allChannels, state.games, followedNetIds).take(12) }
            }

            // Default Hero target = first favorite / live / today game
            val defaultGame = todayGames.firstOrNull() ?: finishedGames.firstOrNull()
            var heroTarget by remember { mutableStateOf<ScoreBoxHeroTarget?>(null) }
            val activeHero = heroTarget ?: defaultGame?.let { ScoreBoxHeroTarget.GameHero(it) }

            // Load EPG live info for Channel / Network heroes lazily on IO
            var heroEpgNow by remember { mutableStateOf<EpgProgram?>(null) }
            var heroEpgNext by remember { mutableStateOf<EpgProgram?>(null) }
            LaunchedEffect(activeHero) {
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

            Column(modifier = Modifier.fillMaxSize().background(TvTokens.Background)) {
                // PINNED TOP HERO (~47% of screen height — NEVER scrolls off screen, matches Videos 0, 1 & 2!)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(308.dp)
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
                                onWatch = { onWatchChannel(activeHero.channel, recentDisplayChannels, activeHero.channel.groupTitle, false) }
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

                // SCROLLING HORIZONTAL RAILS DIRECTLY BELOW PINNED HERO
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth().background(TvTokens.Background),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 26.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (isSubView) {
                        item(key = "sb_sub_pills") {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = TvTokens.PageMargin),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TvCornerPill("Home", Icons.Rounded.ChevronLeft) { onSelectDestination(TvDestination.Home) }
                                TvStitchFilterPill("Yesterday", state.selectedDateIndex == yestIdx) { scoresViewModel.selectDate(yestIdx) }
                                TvStitchFilterPill("Today", state.selectedDateIndex == todayIdx) { scoresViewModel.selectDate(todayIdx) }
                                TvStitchFilterPill("Upcoming", state.selectedDateIndex == tmrwIdx) { scoresViewModel.selectDate(tmrwIdx) }
                            }
                        }
                    }

                    // 1. TODAY (Live / Upcoming / Favorites)
                    if (todayGames.isNotEmpty()) {
                        item(key = "sb_today_hdr") {
                            Text(
                                text = if (isSubView) destination.label else "Today",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = TvTokens.OnSurface,
                                modifier = Modifier.padding(horizontal = TvTokens.PageMargin)
                            )
                        }
                        item(key = "sb_today_row") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = TvTokens.PageMargin),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(todayGames.take(18), key = { "sbt_${it.compositeKey}" }) { g ->
                                    val isFav = g.hasFavoriteTeam(state.favoriteTeamKeys)
                                    val hide = (g.isFinal && spoilers.hideCompletedScores) ||
                                        (g.isLive && spoilers.hideAllLiveScores) ||
                                        (g.isLive && isFav && spoilers.hideFavoriteLiveScores)
                                    ScoreBoxGameCard(
                                        game = g,
                                        isFav = isFav,
                                        hideScores = hide,
                                        onFocused = { heroTarget = ScoreBoxHeroTarget.GameHero(g) },
                                        onClick = { onOpenGame(g) }
                                    )
                                }
                            }
                        }
                    }

                    // 2. RECENTLY WATCHED (Channel cards with big logos + resolution badge)
                    if (!isSubView && recentDisplayChannels.isNotEmpty()) {
                        item(key = "sb_rec_hdr") {
                            Text(
                                text = "Recently watched",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = TvTokens.OnSurface,
                                modifier = Modifier.padding(horizontal = TvTokens.PageMargin)
                            )
                        }
                        item(key = "sb_rec_row") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = TvTokens.PageMargin),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                itemsIndexed(recentDisplayChannels, key = { i, ch -> "sbr_${ch.id}_$i" }) { _, ch ->
                                    ScoreBoxChannelTile(
                                        channel = ch,
                                        onFocused = { heroTarget = ScoreBoxHeroTarget.ChannelHero(ch, ch.groupTitle) },
                                        onClick = { onWatchChannel(ch, recentDisplayChannels, ch.groupTitle, false) }
                                    )
                                }
                            }
                        }
                    }

                    // 3. FOLLOWED NETWORKS (N followed)
                    if (!isSubView && followedNetworks.isNotEmpty()) {
                        item(key = "sb_net_hdr") {
                            Row(
                                modifier = Modifier.padding(horizontal = TvTokens.PageMargin),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Followed networks", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                                Text(
                                    text = "${followedNetIds.size} followed",
                                    style = TabularTextStyles.clock,
                                    fontSize = 12.sp,
                                    color = TvTokens.OnSurfaceVariant
                                )
                            }
                        }
                        item(key = "sb_net_row") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = TvTokens.PageMargin),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(followedNetworks, key = { "sbn_${it.def.id}" }) { grp ->
                                    ScoreBoxNetworkTile(
                                        group = grp,
                                        onFocused = { heroTarget = ScoreBoxHeroTarget.NetworkHero(grp) },
                                        onClick = {
                                            val ch = grp.channels.firstOrNull()
                                            if (ch != null) onWatchChannel(ch, grp.channels, grp.def.name, false)
                                            else onOpenNetwork(grp.def.id)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // 4. FINISHED (Completed matches)
                    if (finishedGames.isNotEmpty()) {
                        item(key = "sb_fin_hdr") {
                            Text(
                                text = "Finished",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = TvTokens.OnSurface,
                                modifier = Modifier.padding(horizontal = TvTokens.PageMargin)
                            )
                        }
                        item(key = "sb_fin_row") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = TvTokens.PageMargin),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(finishedGames.take(18), key = { "sbf_${it.compositeKey}" }) { g ->
                                    ScoreBoxGameCard(
                                        game = g,
                                        isFav = g.hasFavoriteTeam(state.favoriteTeamKeys),
                                        hideScores = spoilers.hideCompletedScores,
                                        onFocused = { heroTarget = ScoreBoxHeroTarget.GameHero(g) },
                                        onClick = { onOpenGame(g) }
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

            // Center giant ScoreBox matchup row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .tvFocusableClick(onClick = onOpenMatchup),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Team
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    game.awayTeam.record?.takeIf { it.isNotBlank() }?.let { rec ->
                        Text(rec, style = TabularTextStyles.record, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.85f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = game.awayTeam.shortDisplayName.ifBlank { game.awayTeam.displayName },
                            fontSize = 38.sp,
                            lineHeight = 42.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false).tvFocusableClick(onClick = { onOpenStats(true) })
                        )
                        Icon(
                            imageVector = if (awayFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorite away team",
                            tint = if (awayFav) Color(0xFFFF6B81) else Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(20.dp).tvFocusableClick(onClick = onToggleAwayFav)
                        )
                    }
                    TvSmallLogo(game.awayTeam.logoUrl, size = 76.dp, fallbackLabel = game.awayTeam.abbreviation)
                }

                // Giant Centered Scores
                Row(
                    modifier = Modifier.padding(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(56.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (game.isUpcoming) {
                        Text(
                            text = "VS",
                            style = TabularTextStyles.scoreSheet,
                            fontSize = 52.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    } else {
                        Text(
                            text = if (hideScores) "••" else game.awayTeam.score,
                            style = TabularTextStyles.scoreSheet,
                            fontSize = 72.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = if (hideScores) "••" else game.homeTeam.score,
                            style = TabularTextStyles.scoreSheet,
                            fontSize = 72.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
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
                        Text(rec, style = TabularTextStyles.record, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.85f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            imageVector = if (homeFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorite home team",
                            tint = if (homeFav) Color(0xFFFF6B81) else Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(20.dp).tvFocusableClick(onClick = onToggleHomeFav)
                        )
                        Text(
                            text = game.homeTeam.shortDisplayName.ifBlank { game.homeTeam.displayName },
                            fontSize = 38.sp,
                            lineHeight = 42.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.tvFocusableClick(onClick = { onOpenStats(false) })
                        )
                    }
                    TvSmallLogo(game.homeTeam.logoUrl, size = 76.dp, fallbackLabel = game.homeTeam.abbreviation)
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
                    color = Color.White.copy(alpha = 0.92f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                game.venue?.takeIf { it.isNotBlank() }?.let { v ->
                    Text(
                        text = v,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White.copy(alpha = 0.88f),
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
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .width(196.dp)
            .clip(RoundedCornerShape(TvTokens.RadiusMd))
            .background(TvTokens.SurfaceContainer)
            .border(
                width = if (focused) 2.5.dp else 1.dp,
                color = if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(TvTokens.RadiusMd)
            )
            .tvFocusableClick(
                onClick = onClick,
                onFocusedChange = {
                    focused = it
                    if (it) onFocused()
                }
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = when {
                game.isLive -> "● ${game.shortDetail.ifBlank { "Live" }}"
                game.isFinal -> "Final"
                else -> game.formattedLocalStartTime()
            },
            style = TabularTextStyles.clock,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (game.isLive) TvTokens.Live else TvTokens.OnSurfaceVariant,
            maxLines = 1
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TvSmallLogo(game.awayTeam.logoUrl, size = 18.dp, fallbackLabel = game.awayTeam.abbreviation)
            Spacer(Modifier.width(7.dp))
            Text(game.awayTeam.shortDisplayName, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (!game.isUpcoming) {
                Text(if (hideScores) "••" else game.awayTeam.score, style = TabularTextStyles.scoreLarge, fontSize = 14.sp, color = TvTokens.OnSurface)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TvSmallLogo(game.homeTeam.logoUrl, size = 18.dp, fallbackLabel = game.homeTeam.abbreviation)
            Spacer(Modifier.width(7.dp))
            Text(game.homeTeam.shortDisplayName, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (!game.isUpcoming) {
                Text(if (hideScores) "••" else game.homeTeam.score, style = TabularTextStyles.scoreLarge, fontSize = 14.sp, color = TvTokens.OnSurface)
            }
        }
        Text(
            text = game.broadcasts.firstOrNull().orEmpty().ifBlank { game.league.label },
            fontSize = 10.5.sp,
            color = TvTokens.OnSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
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
            Text(group.def.callsign, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1)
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
    onBack: () -> Unit,
    onWatchReplay: (IptvChannel, List<IptvChannel>, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var groups by remember { mutableStateOf(container.replayRepository.getCachedReplays()) }
    var loading by remember { mutableStateOf(groups.isEmpty()) }
    var spoilerFree by remember { mutableStateOf(hideScoresDefault) }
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
                TvCornerPill("Rescan", Icons.Rounded.Refresh) {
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

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(leagueOptions, key = { "rl_$it" }) { lg ->
                TvStitchFilterPill(lg, selectedLeague == lg) { selectedLeague = lg }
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
                                var focused by remember { mutableStateOf(false) }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(TvTokens.RadiusXl))
                                        .background(TvTokens.SurfaceContainer)
                                        .border(if (focused) 2.5.dp else 1.dp, if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant.copy(alpha = 0.65f), RoundedCornerShape(TvTokens.RadiusXl))
                                        .tvFocusableClick(
                                            onClick = {
                                                if (top == null) return@tvFocusableClick
                                                val q = group.candidates.map { c -> c.channel.copy(streamUrl = c.replayUrl, fallbackStreamUrl = null) }
                                                onWatchReplay(q.first(), q, "Replay: ${g.displayMatchup}")
                                            },
                                            onFocusedChange = { focused = it }
                                        )
                                ) {
                                    Box(modifier = Modifier.fillMaxWidth().height(152.dp)) {
                                        TvDiagonalSplitBackground(awayC, homeC, diagonalRatio = 0.12f, modifier = Modifier.matchParentSize())
                                        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text(g.league.label.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 7.dp, vertical = 2.dp))
                                                Text("FT", fontFamily = TvTokens.MonoFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 7.dp, vertical = 2.dp))
                                            }
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                    Text(g.awayTeam.shortDisplayName, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, modifier = Modifier.weight(1f))
                                                    Text(if (spoilerFree) "••" else g.awayTeam.score, style = TabularTextStyles.scoreSheet, fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                                }
                                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                                    Text(g.homeTeam.shortDisplayName, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, modifier = Modifier.weight(1f))
                                                    Text(if (spoilerFree) "••" else g.homeTeam.score, style = TabularTextStyles.scoreSheet, fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                                }
                                            }
                                        }
                                    }
                                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(top?.channel?.name ?: "No archive", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = TvTokens.OnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(group.airedLabel, fontSize = 11.sp, color = TvTokens.OnSurfaceVariant)
                                        }
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(TvTokens.RadiusFull))
                                                .background(if (focused) TvTokens.PrimaryContainer else TvTokens.SurfaceContainerHigh)
                                                .padding(horizontal = 11.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                            Text("Watch", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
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

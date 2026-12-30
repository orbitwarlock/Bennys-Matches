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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsBaseball
import androidx.compose.material.icons.rounded.SportsBasketball
import androidx.compose.material.icons.rounded.SportsFootball
import androidx.compose.material.icons.rounded.SportsGolf
import androidx.compose.material.icons.rounded.SportsHockey
import androidx.compose.material.icons.rounded.SportsMma
import androidx.compose.material.icons.rounded.SportsMotorsports
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.SportsTennis
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexsports.app.core.AppContainer
import com.apexsports.app.domain.model.ChannelMatch
import com.apexsports.app.domain.model.EventCardStyle
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.League
import com.apexsports.app.domain.model.ReplayEventGroup
import com.apexsports.app.domain.model.SpoilerSettings
import com.apexsports.app.ui.components.eventCardBorderBrush
import com.apexsports.app.ui.components.eventCardSurfaceBackground
import com.apexsports.app.ui.scores.ScoresViewModel
import com.apexsports.app.ui.theme.ApexColors
import com.apexsports.app.ui.theme.LocalEventCardStyle
import com.apexsports.app.ui.theme.TabularTextStyles
import com.apexsports.app.ui.theme.parseHexColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Clean-sheet Android TV Home & Replays Vault:
 * - Full-bleed Ambient Spotlight Hero with team-color radial atmosphere & progress-bar rotation
 * - Intent-driven horizontal swimlanes: Your Teams, Happening Right Now, Starting Soon, Browse Leagues
 * - Editorial 3-column Replays Vault with team logos, EventCardStyle, sport filters & per-card Peek/Hide
 * - Zero nested vertical scroll & zero real-time blur shaders for locked 60fps on Onn 4K TV boxes.
 */
@Composable
fun TvHomeScreen(
    destination: TvDestination,
    scoresViewModel: ScoresViewModel,
    container: AppContainer,
    showSearch: Boolean = false,
    onSelectDestination: (TvDestination) -> Unit,
    onOpenGame: (Game) -> Unit,
    onWatchBestGame: (Game) -> Unit,
    onOpenMultiviewGame: (Game) -> Unit,
    onWatchChannel: (IptvChannel, List<IptvChannel>, String, Boolean) -> Unit
) {
    val state by scoresViewModel.uiState.collectAsStateWithLifecycle()
    val spoilers by container.settingsRepository.spoilerSettings.collectAsStateWithLifecycle(SpoilerSettings())

    LaunchedEffect(destination) {
        when (destination) {
            TvDestination.Home -> {
                scoresViewModel.setSearchActive(false)
                scoresViewModel.updateSearchQuery("")
                scoresViewModel.selectLeague(League.ALL)
            }
            TvDestination.Upcoming -> {
                scoresViewModel.setSearchActive(false)
                scoresViewModel.updateSearchQuery("")
                scoresViewModel.selectLeague(League.ALL)
                val todayIdx = state.dateOptions.indexOfFirst { it.label == "Today" }.coerceAtLeast(0)
                val tmrwIdx = (todayIdx + 1).coerceAtMost(state.dateOptions.lastIndex)
                scoresViewModel.selectDate(tmrwIdx)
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
            TvReplaysVault(
                container = container,
                hideScoresDefault = spoilers.hideReplayScores,
                onWatchReplay = { ch, q, label -> onWatchChannel(ch, q, label, true) }
            )
        }

        TvDestination.AllLeagues -> {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("All Leagues", fontSize = 22.sp, fontWeight = FontWeight.Black, color = ApexColors.TextPrimary)
                    TvDatePill("← Back to Tonight", false) { onSelectDestination(TvDestination.Home) }
                }
                TvAllLeaguesGrid(
                    leagues = state.visibleLeagues.filter { it != League.SOCCER_ALL },
                    liveCounts = state.liveCountsByLeague,
                    onPickLeague = { onSelectDestination(TvDestination.LeagueView(it)) }
                )
            }
        }

        else -> {
            Column(modifier = Modifier.fillMaxSize()) {
                // Toggleable Search bar tucked directly under the top pill dock (zero accidental keyboard!)
                if (showSearch) {
                    val focusManager = LocalFocusManager.current
                    val keyboard = LocalSoftwareKeyboardController.current
                    val searchFocus = remember { FocusRequester() }
                    LaunchedEffect(Unit) {
                        delay(60L)
                        runCatching { searchFocus.requestFocus() }
                    }
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = { q ->
                            scoresViewModel.setSearchActive(q.isNotBlank())
                            scoresViewModel.updateSearchQuery(q)
                        },
                        placeholder = { Text("Search teams, leagues, matchups…", color = ApexColors.TextTertiary, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = ApexColors.TextSecondary, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            keyboard?.hide()
                            focusManager.moveFocus(FocusDirection.Down)
                        }),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.White,
                            unfocusedBorderColor = ApexColors.HairlineBorder,
                            focusedTextColor = ApexColors.TextPrimary,
                            unfocusedTextColor = ApexColors.TextPrimary,
                            focusedContainerColor = ApexColors.CardSurface.copy(alpha = 0.88f),
                            unfocusedContainerColor = ApexColors.CardSurface.copy(alpha = 0.72f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 4.dp)
                            .focusRequester(searchFocus)
                            .tvTextFieldDpadEscape()
                    )
                }

                val gamesToShow = if (destination == TvDestination.Upcoming) {
                    state.games.filter { it.isUpcoming }
                } else {
                    state.games
                }

                val isLeagueOrSub = destination != TvDestination.Home
                val todayIdx = state.dateOptions.indexOfFirst { it.label == "Today" }.coerceAtLeast(0)
                val yestIdx = (todayIdx - 1).coerceAtLeast(0)
                val tmrwIdx = (todayIdx + 1).coerceAtMost(state.dateOptions.lastIndex)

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

                val heroCandidates = remember(destination, myTeamGames, liveGames, upcomingGames) {
                    if (destination == TvDestination.Home || destination == TvDestination.LiveNow) {
                        val liveList = (myTeamGames.filter { it.isLive } + liveGames).distinctBy { it.compositeKey }
                        if (liveList.isNotEmpty()) liveList.take(4)
                        else (myTeamGames.filter { it.isUpcoming } + upcomingGames).distinctBy { it.compositeKey }.take(3)
                    } else emptyList()
                }

                if (state.isLoading && gamesToShow.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ApexColors.TextPrimary, strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Ambient Full-Bleed Spotlight Hero on Home
                        if (heroCandidates.isNotEmpty() && !showSearch && state.searchQuery.isBlank()) {
                            item(key = "cs_spotlight_hero") {
                                var heroIndex by remember(heroCandidates.size) { mutableStateOf(0) }
                                var heroPaused by remember { mutableStateOf(false) }
                                LaunchedEffect(heroCandidates.size, heroPaused) {
                                    if (heroCandidates.size <= 1 || heroPaused) return@LaunchedEffect
                                    while (true) {
                                        delay(7_000L)
                                        heroIndex = (heroIndex + 1) % heroCandidates.size
                                    }
                                }
                                val safeIdx = heroIndex.coerceIn(heroCandidates.indices)
                                val heroGame = heroCandidates[safeIdx]
                                val heroMatches = state.matchedByGameId[heroGame.id].orEmpty()
                                val heroHide = (heroGame.isFinal && spoilers.hideCompletedScores) ||
                                    (heroGame.isLive && spoilers.hideAllLiveScores) ||
                                    (heroGame.isLive && heroGame.hasFavoriteTeam(state.favoriteTeamKeys) && spoilers.hideFavoriteLiveScores)

                                TvSpotlightHero(
                                    candidates = heroCandidates,
                                    activeIndex = safeIdx,
                                    hideScores = heroHide,
                                    feedCount = heroMatches.size,
                                    espnRepository = container.espnRepository,
                                    onSelectHero = { heroIndex = it; heroPaused = true },
                                    onFocusChanged = { heroPaused = it },
                                    onWatchBest = { onWatchBestGame(heroGame) },
                                    onOpenHub = { onOpenGame(heroGame) },
                                    onAddMultiview = { onOpenMultiviewGame(heroGame) }
                                )
                            }
                        }

                        // Compact date + context row
                        item(key = "cs_date_row") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (isLeagueOrSub) {
                                    TvDatePill("← Tonight", false) { onSelectDestination(TvDestination.Home) }
                                    Text(
                                        text = destination.label,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Black,
                                        color = ApexColors.TextPrimary,
                                        modifier = Modifier.padding(horizontal = 6.dp)
                                    )
                                }
                                TvDatePill("Yesterday", state.selectedDateIndex == yestIdx) { scoresViewModel.selectDate(yestIdx) }
                                TvDatePill("Today", state.selectedDateIndex == todayIdx) { scoresViewModel.selectDate(todayIdx) }
                                TvDatePill("Upcoming", state.selectedDateIndex == tmrwIdx) { scoresViewModel.selectDate(tmrwIdx) }
                                Spacer(modifier = Modifier.weight(1f))
                                Text(
                                    text = state.selectedDate.date.format(TV_DAY_FMT),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ApexColors.TextSecondary
                                )
                                var refFocused by remember { mutableStateOf(false) }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(if (refFocused) Color.White else ApexColors.CardSurface.copy(alpha = 0.72f))
                                        .border(1.dp, if (refFocused) Color.White else ApexColors.HairlineBorder, RoundedCornerShape(18.dp))
                                        .tvFocusableClick(
                                            onClick = { scoresViewModel.refresh(showPullIndicator = true) },
                                            onFocusedChange = { refFocused = it }
                                        )
                                        .padding(horizontal = 11.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, "Refresh", tint = if (refFocused) Color.Black else ApexColors.TextPrimary, modifier = Modifier.size(14.dp))
                                    Text("Refresh", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (refFocused) Color.Black else ApexColors.TextPrimary)
                                }
                            }
                        }

                        if (gamesToShow.isEmpty()) {
                            item(key = "cs_empty") {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = state.errorMessage ?: "No games found for ${destination.label}.",
                                        color = ApexColors.TextSecondary,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        } else if (destination == TvDestination.Home && state.searchQuery.isBlank()) {
                            // Clean-Sheet Intent-Driven Horizontal Swimlanes!
                            if (myTeamGames.isNotEmpty()) {
                                item(key = "lane_fav_hdr") { TvShelfHeader("YOUR TEAMS", "${myTeamGames.size}") }
                                item(key = "lane_fav_row") {
                                    TvHorizontalGameShelf(myTeamGames, state.favoriteTeamKeys, state.matchedByGameId, spoilers, onOpenGame)
                                }
                            }
                            if (liveGames.isNotEmpty()) {
                                item(key = "lane_live_hdr") { TvShelfHeader("HAPPENING RIGHT NOW", "${liveGames.size} live") }
                                item(key = "lane_live_row") {
                                    TvHorizontalGameShelf(liveGames, state.favoriteTeamKeys, state.matchedByGameId, spoilers, onOpenGame)
                                }
                            }
                            if (upcomingGames.isNotEmpty()) {
                                item(key = "lane_soon_hdr") { TvShelfHeader("STARTING SOON", "${upcomingGames.size} upcoming") }
                                item(key = "lane_soon_row") {
                                    TvStartingSoonShelf(upcomingGames.take(16), onOpenGame)
                                }
                            }
                            // Dynamic League Browse Rail (respects hidden/reordered leagues!)
                            val railLeagues = state.visibleLeagues.filter { it != League.ALL && it != League.SOCCER_ALL }
                            if (railLeagues.isNotEmpty()) {
                                item(key = "lane_lg_hdr") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("BROWSE BY LEAGUE", fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp, color = ApexColors.TextSecondary)
                                        var allFocused by remember { mutableStateOf(false) }
                                        Text(
                                            text = "All Leagues →",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (allFocused) Color.Black else ApexColors.TextPrimary,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(if (allFocused) Color.White else Color.Transparent)
                                                .tvFocusableClick(onClick = { onSelectDestination(TvDestination.AllLeagues) }, onFocusedChange = { allFocused = it })
                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                item(key = "lane_lg_row") {
                                    TvLeagueChipRail(
                                        leagues = railLeagues,
                                        liveCounts = state.liveCountsByLeague,
                                        onPickLeague = { onSelectDestination(TvDestination.LeagueView(it)) }
                                    )
                                }
                            }
                            if (finalGames.isNotEmpty()) {
                                item(key = "lane_fin_hdr") { TvShelfHeader("FINAL · TAP FOR REPLAY", "${finalGames.size}") }
                                itemsIndexed(finalGames.chunked(3), key = { i, r -> "fin_${r.first().id}_$i" }) { _, rowGames ->
                                    Box(Modifier.padding(horizontal = 24.dp)) {
                                        TvGameRow3(rowGames, state.favoriteTeamKeys, state.matchedByGameId, spoilers, onOpenGame)
                                    }
                                }
                            }
                        } else {
                            // League View / Search / Sub-filters use clean 3-col grid
                            if (myTeamGames.isNotEmpty()) {
                                item(key = "hdr_myteams") { TvShelfHeader("YOUR TEAMS") }
                                itemsIndexed(myTeamGames.chunked(3), key = { i, r -> "mt_${r.first().id}_$i" }) { _, rowGames ->
                                    Box(Modifier.padding(horizontal = 24.dp)) {
                                        TvGameRow3(rowGames, state.favoriteTeamKeys, state.matchedByGameId, spoilers, onOpenGame)
                                    }
                                }
                            }
                            if (liveGames.isNotEmpty()) {
                                item(key = "hdr_live") { TvShelfHeader("LIVE NOW") }
                                itemsIndexed(liveGames.chunked(3), key = { i, r -> "live_${r.first().id}_$i" }) { _, rowGames ->
                                    Box(Modifier.padding(horizontal = 24.dp)) {
                                        TvGameRow3(rowGames, state.favoriteTeamKeys, state.matchedByGameId, spoilers, onOpenGame)
                                    }
                                }
                            }
                            if (upcomingGames.isNotEmpty()) {
                                item(key = "hdr_up") { TvShelfHeader("UPCOMING") }
                                itemsIndexed(upcomingGames.chunked(3), key = { i, r -> "up_${r.first().id}_$i" }) { _, rowGames ->
                                    Box(Modifier.padding(horizontal = 24.dp)) {
                                        TvGameRow3(rowGames, state.favoriteTeamKeys, state.matchedByGameId, spoilers, onOpenGame)
                                    }
                                }
                            }
                            if (finalGames.isNotEmpty()) {
                                item(key = "hdr_final") { TvShelfHeader("FINAL") }
                                itemsIndexed(finalGames.chunked(3), key = { i, r -> "fin_${r.first().id}_$i" }) { _, rowGames ->
                                    Box(Modifier.padding(horizontal = 24.dp)) {
                                        TvGameRow3(rowGames, state.favoriteTeamKeys, state.matchedByGameId, spoilers, onOpenGame)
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
private fun TvSpotlightHero(
    candidates: List<Game>,
    activeIndex: Int,
    hideScores: Boolean,
    feedCount: Int,
    espnRepository: com.apexsports.app.data.repository.EspnRepository,
    onSelectHero: (Int) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onWatchBest: () -> Unit,
    onOpenHub: () -> Unit,
    onAddMultiview: () -> Unit
) {
    val game = candidates[activeIndex]
    var backdropUrl by remember(game.compositeKey) { mutableStateOf<String?>(null) }
    LaunchedEffect(game.compositeKey) {
        backdropUrl = runCatching { espnRepository.fetchEventBackdropUrl(game) }.getOrNull()
    }
    val awayColor = remember(game.awayTeam.colorHex) { parseHexColor(game.awayTeam.colorHex, Color(0xFF552583)) }
    val homeColor = remember(game.homeTeam.colorHex) { parseHexColor(game.homeTeam.colorHex, Color(0xFF1D428A)) }
    val shape = remember { RoundedCornerShape(24.dp) }
    val bgBrush = remember(awayColor, homeColor) {
        Brush.linearGradient(
            listOf(
                awayColor.copy(alpha = 0.72f),
                Color(0xFF0A0F1A),
                homeColor.copy(alpha = 0.68f)
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .clip(shape)
            .background(Color(0xFF080C14))
            .background(bgBrush)
            .border(1.dp, Color.White.copy(alpha = 0.18f), shape)
    ) {
        TvBackdropPhoto(
            imageUrl = backdropUrl,
            alpha = 0.44f,
            modifier = Modifier.matchParentSize()
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.66f),
                            Color.Black.copy(alpha = 0.36f),
                            Color.Black.copy(alpha = 0.52f)
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 26.dp, vertical = 22.dp)
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Left: Big spotlight matchup + CTAs
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (game.isLive) Color(0xFFE53935) else ApexColors.PrimaryCta)
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        if (game.isLive) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White))
                        }
                        Text(
                            text = if (game.isLive) "LIVE NOW" else "SPOTLIGHT",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.6.sp,
                            color = if (game.isLive) Color.White else ApexColors.OnPrimaryCta
                        )
                    }
                    Text(
                        text = (game.leagueSubtitle ?: game.league.label).uppercase(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.46f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                    Text(
                        text = if (game.isLive) game.shortDetail.ifBlank { "In Progress" } else game.formattedLocalStartTime(),
                        style = TabularTextStyles.clock,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                }

                // Giant team logos + score
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TvSmallLogo(game.awayTeam.logoUrl, size = 44.dp, fallbackLabel = game.awayTeam.abbreviation)
                    Text(
                        text = game.awayTeam.shortDisplayName.ifBlank { game.awayTeam.displayName },
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            game.isUpcoming -> "vs"
                            hideScores -> "•• : ••"
                            else -> "${game.awayTeam.score} : ${game.homeTeam.score}"
                        },
                        style = TabularTextStyles.scoreSheet,
                        fontSize = if (game.isUpcoming) 20.sp else 32.sp,
                        fontWeight = FontWeight.Black,
                        color = ApexColors.PrimaryCta
                    )
                    Text(
                        text = game.homeTeam.shortDisplayName.ifBlank { game.homeTeam.displayName },
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    TvSmallLogo(game.homeTeam.logoUrl, size = 44.dp, fallbackLabel = game.homeTeam.abbreviation)
                }

                Text(
                    text = listOfNotNull(
                        game.venue?.takeIf { it.isNotBlank() },
                        if (feedCount > 0) "$feedCount feeds ready" else null,
                        game.broadcasts.take(3).joinToString(" · ").takeIf { it.isNotBlank() }
                    ).joinToString("  •  ").ifBlank { "Press Watch Best to launch the highest-ranked stream immediately." },
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    var watchFocused by remember { mutableStateOf(false) }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .background(if (watchFocused) Color.White else ApexColors.PrimaryCta)
                            .border(if (watchFocused) 2.5.dp else 0.dp, Color.White, RoundedCornerShape(24.dp))
                            .tvFocusableClick(
                                onClick = onWatchBest,
                                onFocusedChange = { watchFocused = it; onFocusChanged(it) }
                            )
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Text("Watch Best Stream", fontSize = 12.5.sp, fontWeight = FontWeight.Black, color = Color.Black)
                    }

                    var hubFocused by remember { mutableStateOf(false) }
                    Text(
                        text = "Game Hub & Stats",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (hubFocused) Color.Black else Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .background(if (hubFocused) Color.White else Color.Black.copy(alpha = 0.45f))
                            .border(1.dp, if (hubFocused) Color.White else Color.White.copy(alpha = 0.2f), RoundedCornerShape(24.dp))
                            .tvFocusableClick(
                                onClick = onOpenHub,
                                onFocusedChange = { hubFocused = it; onFocusChanged(it) }
                            )
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    )

                    var mvFocused by remember { mutableStateOf(false) }
                    Text(
                        text = "+ Multiview",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (mvFocused) Color.Black else Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .background(if (mvFocused) Color.White else Color.Black.copy(alpha = 0.45f))
                            .border(1.dp, if (mvFocused) Color.White else Color.White.copy(alpha = 0.2f), RoundedCornerShape(24.dp))
                            .tvFocusableClick(
                                onClick = onAddMultiview,
                                onFocusedChange = { mvFocused = it; onFocusChanged(it) }
                            )
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }

            // Right: Rotating hero selector tiles with progress bars
            if (candidates.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    candidates.take(3).forEachIndexed { idx, cand ->
                        val active = idx == activeIndex
                        var tileFocused by remember { mutableStateOf(false) }
                        Column(
                            modifier = Modifier
                                .width(126.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    when {
                                        tileFocused -> Color.White
                                        active -> Color.White.copy(alpha = 0.94f)
                                        else -> Color.Black.copy(alpha = 0.46f)
                                    }
                                )
                                .border(
                                    width = if (tileFocused) 2.dp else 1.dp,
                                    color = if (tileFocused || active) Color.White else Color.White.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .tvFocusableClick(
                                    onClick = { onSelectHero(idx) },
                                    onFocusedChange = { tileFocused = it; onFocusChanged(it) }
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "${cand.awayTeam.abbreviation} vs ${cand.homeTeam.abbreviation}",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (active || tileFocused) Color.Black.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.72f),
                                maxLines = 1
                            )
                            Text(
                                text = when {
                                    cand.isUpcoming -> cand.formattedLocalStartTime()
                                    hideScores -> "•• – ••"
                                    else -> "${cand.awayTeam.score}–${cand.homeTeam.score} · ${cand.shortDetail}"
                                },
                                style = TabularTextStyles.clock,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (active || tileFocused) Color.Black else Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (active || tileFocused) Color.Black.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.2f))
                            ) {
                                if (active) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.65f)
                                            .height(3.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(Color.Black)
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

@Composable
private fun TvHorizontalGameShelf(
    games: List<Game>,
    favKeys: Set<String>,
    matchedByGameId: Map<String, List<ChannelMatch>>,
    spoilers: SpoilerSettings,
    onOpenGame: (Game) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(games, key = { "shelf_${it.compositeKey}" }) { g ->
            val awayFav = g.awayTeam.favoriteKey(g.league) in favKeys
            val homeFav = g.homeTeam.favoriteKey(g.league) in favKeys
            val isFav = awayFav || homeFav
            val hide = (g.isFinal && spoilers.hideCompletedScores) ||
                (g.isLive && spoilers.hideAllLiveScores) ||
                (g.isLive && isFav && spoilers.hideFavoriteLiveScores)
            val matches = matchedByGameId[g.id].orEmpty()
            TvGameCard(
                game = g,
                isFavorite = isFav,
                awayIsFavorite = awayFav,
                homeIsFavorite = homeFav,
                hideScores = hide,
                hasMatchedChannel = matches.isNotEmpty(),
                feedCount = matches.size,
                onClick = { onOpenGame(g) },
                modifier = Modifier.width(268.dp)
            )
        }
    }
}

@Composable
private fun TvStartingSoonShelf(
    games: List<Game>,
    onOpenGame: (Game) -> Unit
) {
    val now = remember { System.currentTimeMillis() }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(games, key = { "soon_${it.compositeKey}" }) { g ->
            var focused by remember { mutableStateOf(false) }
            val diffMin = g.startEpochMillis?.let { ((it - now) / 60_000L).toInt() }
            val countdownLabel = when {
                diffMin != null && diffMin in 1..180 -> if (diffMin >= 60) "in ${diffMin / 60}h ${diffMin % 60}m" else "in ${diffMin}m"
                else -> g.formattedLocalStartTime()
            }
            val fallbackDot = ApexColors.PrimaryCta
            val dotColor = remember(g.awayTeam.colorHex, fallbackDot) { parseHexColor(g.awayTeam.colorHex, fallbackDot) }

            Row(
                modifier = Modifier
                    .width(248.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (focused) Color.White else ApexColors.CardSurface.copy(alpha = 0.72f))
                    .border(
                        width = if (focused) 2.dp else 1.dp,
                        color = if (focused) Color.White else ApexColors.HairlineBorder.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .tvFocusableClick(onClick = { onOpenGame(g) }, onFocusedChange = { focused = it })
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(dotColor))
                        Text(
                            text = (g.leagueSubtitle ?: g.league.label).uppercase(),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (focused) Color.Black.copy(alpha = 0.65f) else ApexColors.TextSecondary
                        )
                    }
                    Text(
                        text = "${g.awayTeam.shortDisplayName} vs ${g.homeTeam.shortDisplayName}",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (focused) Color.Black else ApexColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = g.broadcasts.take(2).joinToString(" · ").ifBlank { "Broadcast TBA" },
                        fontSize = 10.sp,
                        color = if (focused) Color.Black.copy(alpha = 0.65f) else ApexColors.TextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = countdownLabel,
                    style = TabularTextStyles.clock,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Black,
                    color = if (focused) Color.White else ApexColors.TextPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (focused) Color.Black else Color.Black.copy(alpha = 0.42f))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun TvLeagueChipRail(
    leagues: List<League>,
    liveCounts: Map<League, Int>,
    onPickLeague: (League) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(leagues, key = { "lgr_${it.id}" }) { lg ->
            var focused by remember { mutableStateOf(false) }
            val live = liveCounts[lg] ?: 0
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (focused) Color.White else ApexColors.CardSurface.copy(alpha = 0.72f))
                    .border(
                        width = if (focused) 2.dp else 1.dp,
                        color = if (focused) Color.White else ApexColors.HairlineBorder.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .tvFocusableClick(onClick = { onPickLeague(lg) }, onFocusedChange = { focused = it })
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                TvSmallLogo(
                    logoUrl = lg.cdnLogoUrl,
                    size = 24.dp,
                    fallbackIcon = leagueFallbackIcon(lg),
                    fallbackLabel = lg.label
                )
                Text(
                    text = lg.label,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (focused) Color.Black else ApexColors.TextPrimary
                )
                if (live > 0) {
                    Text(
                        text = "$live LIVE",
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFFE53935))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TvGameRow3(
    games: List<Game>,
    favKeys: Set<String>,
    matchedByGameId: Map<String, List<ChannelMatch>>,
    spoilers: SpoilerSettings,
    onOpenGame: (Game) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        for (i in 0 until 3) {
            val g = games.getOrNull(i)
            if (g != null) {
                val awayFav = g.awayTeam.favoriteKey(g.league) in favKeys
                val homeFav = g.homeTeam.favoriteKey(g.league) in favKeys
                val isFav = awayFav || homeFav
                val hide = (g.isFinal && spoilers.hideCompletedScores) ||
                    (g.isLive && spoilers.hideAllLiveScores) ||
                    (g.isLive && isFav && spoilers.hideFavoriteLiveScores)
                val matches = matchedByGameId[g.id].orEmpty()
                TvGameCard(
                    game = g,
                    isFavorite = isFav,
                    awayIsFavorite = awayFav,
                    homeIsFavorite = homeFav,
                    hideScores = hide,
                    hasMatchedChannel = matches.isNotEmpty(),
                    feedCount = matches.size,
                    onClick = { onOpenGame(g) },
                    modifier = Modifier.weight(1f)
                )
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun TvShelfHeader(text: String, badge: String? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = text,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.2.sp,
            color = ApexColors.TextSecondary
        )
        if (!badge.isNullOrBlank()) {
            Text(
                text = badge,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = ApexColors.PrimaryCta,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(ApexColors.PrimaryCta.copy(alpha = 0.14f))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun TvDatePill(label: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> ApexColors.PrimaryCta
        selected -> Color.White
        else -> ApexColors.CardSurface.copy(alpha = 0.72f)
    }
    val fg = if (focused || selected) Color(0xFF0A141C) else ApexColors.TextPrimary
    Text(
        text = label,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = fg,
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .border(
                1.dp,
                if (selected && !focused) ApexColors.TextPrimary.copy(alpha = 0.35f) else Color.Transparent,
                RoundedCornerShape(18.dp)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 14.dp, vertical = 6.dp)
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
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        itemsIndexed(leagues.chunked(4), key = { i, _ -> "lgrow_$i" }) { _, rowLeagues ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (i in 0 until 4) {
                    val lg = rowLeagues.getOrNull(i)
                    if (lg != null) {
                        var focused by remember { mutableStateOf(false) }
                        val live = liveCounts[lg] ?: 0
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (focused) Color.White else ApexColors.CardSurface.copy(alpha = 0.72f))
                                .border(1.dp, if (focused) Color.White else ApexColors.HairlineBorder, RoundedCornerShape(14.dp))
                                .tvFocusableClick(onClick = { onPickLeague(lg) }, onFocusedChange = { focused = it })
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TvSmallLogo(
                                logoUrl = lg.cdnLogoUrl,
                                size = 30.dp,
                                fallbackIcon = leagueFallbackIcon(lg),
                                fallbackLabel = lg.label
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = lg.label,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (focused) Color.Black else ApexColors.TextPrimary
                                )
                                Text(
                                    text = if (live > 0) "$live Live" else lg.fullName,
                                    fontSize = 11.sp,
                                    color = if (focused) Color.Black.copy(alpha = 0.7f)
                                    else if (live > 0) ApexColors.LiveRed else ApexColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/**
 * Editorial Replays Vault:
 * Replaces old plain text rows with a 3-column team-logo + EventCardStyle grid,
 * sport filter pills, CONFIRMED / EST. TIME badges, and per-card Peek / Hide score toggles.
 */
@Composable
private fun TvReplaysVault(
    container: AppContainer,
    hideScoresDefault: Boolean,
    onWatchReplay: (IptvChannel, List<IptvChannel>, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var groups by remember { mutableStateOf(container.replayRepository.getCachedReplays()) }
    var loading by remember { mutableStateOf(groups.isEmpty()) }
    var revealAll by remember { mutableStateOf(!hideScoresDefault) }
    var peekedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedSport by remember { mutableStateOf("All") }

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

    val sportOptions = remember(groups) {
        val present = groups.map { it.game.league.replayCategory() }.distinct()
        listOf("All") + present
    }
    val visibleGroups = remember(groups, selectedSport) {
        if (selectedSport == "All") groups
        else groups.filter { it.game.league.replayCategory() == selectedSport }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        // Header + actions
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Replays Vault", fontSize = 24.sp, fontWeight = FontWeight.Black, color = ApexColors.TextPrimary)
                Text("Spoiler-safe by default • Indexed 6-hour disk cache", fontSize = 11.5.sp, color = ApexColors.TextSecondary)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TvDatePill("Rescan", false) {
                    scope.launch {
                        loading = true
                        val order = container.settingsRepository.leagueOrder.first()
                        val hidden = container.settingsRepository.hiddenLeagues.first()
                        val visible = order.filter { it !in hidden && it != League.ALL }
                        groups = container.replayRepository.getReplays(visible, forceRefresh = true)
                        loading = false
                    }
                }
                TvDatePill(if (revealAll) "Hide All Scores" else "Reveal All Scores", revealAll) {
                    revealAll = !revealAll
                }
            }
        }

        // Sport filter pills
        if (sportOptions.size > 1) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 12.dp)
            ) {
                items(sportOptions, key = { "rs_$it" }) { sp ->
                    TvDatePill(sp, selectedSport == sp) { selectedSport = sp }
                }
            }
        }

        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ApexColors.TextPrimary, strokeWidth = 2.5.dp)
            }
        } else if (visibleGroups.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No replays found yet. Sync a catch-up playlist & EPG guide.", color = ApexColors.TextSecondary)
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                itemsIndexed(visibleGroups.chunked(3), key = { idx, row -> "vrep_${row.first().game.compositeKey}_$idx" }) { _, row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        for (i in 0 until 3) {
                            val group = row.getOrNull(i)
                            if (group != null) {
                                val key = group.game.compositeKey
                                val showScore = revealAll || key in peekedKeys
                                TvReplayVaultCard(
                                    group = group,
                                    showScore = showScore,
                                    modifier = Modifier.weight(1f),
                                    onTogglePeek = {
                                        peekedKeys = if (key in peekedKeys) peekedKeys - key else peekedKeys + key
                                    },
                                    onWatch = {
                                        val top = group.candidates.firstOrNull() ?: return@TvReplayVaultCard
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
private fun TvReplayVaultCard(
    group: ReplayEventGroup,
    showScore: Boolean,
    modifier: Modifier = Modifier,
    onTogglePeek: () -> Unit,
    onWatch: () -> Unit
) {
    val g = group.game
    val cardStyle = LocalEventCardStyle.current
    val cardSurface = ApexColors.CardSurface
    val awayTint = remember(g.awayTeam.colorHex) { parseHexColor(g.awayTeam.colorHex, Color(0xFF1E4E82)) }
    val homeTint = remember(g.homeTeam.colorHex, cardSurface) { parseHexColor(g.homeTeam.colorHex, cardSurface) }
    val top = group.candidates.firstOrNull()
    val hasConfirmed = group.candidates.any { it.isConfirmed }
    val shape = remember { RoundedCornerShape(18.dp) }
    var watchFocused by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .clip(shape)
            .eventCardSurfaceBackground(cardStyle, awayTint, homeTint, cardSurface)
            .border(
                width = if (watchFocused) 2.5.dp else 1.dp,
                brush = eventCardBorderBrush(cardStyle, awayTint, homeTint, false, watchFocused, Color.White.copy(alpha = 0.16f)),
                shape = shape
            )
            .padding(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = (g.leagueSubtitle ?: g.league.label).uppercase(),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.48f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                )
                Text(
                    text = if (hasConfirmed) "CONFIRMED" else if (top != null) "TIME-BASED" else "NO ARCHIVE",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    color = when {
                        hasConfirmed -> Color(0xFF4ADE80)
                        top != null -> ApexColors.WarningAmber
                        else -> Color.White.copy(alpha = 0.6f)
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                    TvSmallLogo(g.awayTeam.logoUrl, size = 22.dp)
                    Text(g.awayTeam.shortDisplayName.ifBlank { g.awayTeam.displayName }, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(if (showScore) g.awayTeam.score else "••", style = TabularTextStyles.scoreLarge, fontSize = 16.sp, color = ApexColors.TextPrimary)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                    TvSmallLogo(g.homeTeam.logoUrl, size = 22.dp)
                    Text(g.homeTeam.shortDisplayName.ifBlank { g.homeTeam.displayName }, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(if (showScore) g.homeTeam.score else "••", style = TabularTextStyles.scoreLarge, fontSize = 16.sp, color = ApexColors.TextPrimary)
            }
            Text(
                text = "${group.airedLabel} • ${group.candidates.size} archive${if (group.candidates.size == 1) "" else "s"}",
                fontSize = 10.5.sp,
                color = ApexColors.TextPrimary.copy(alpha = 0.72f)
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (watchFocused) Color.White else if (top != null) ApexColors.PrimaryCta else Color.Black.copy(alpha = 0.35f))
                        .tvFocusableClick(onClick = { if (top != null) onWatch() }, onFocusedChange = { watchFocused = it })
                        .padding(vertical = 7.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (top != null) Icons.Rounded.PlayArrow else Icons.Rounded.History,
                        contentDescription = null,
                        tint = if (watchFocused || top != null) Color.Black else Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = if (top != null) "Watch" else "No archive",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (watchFocused || top != null) Color.Black else Color.White.copy(alpha = 0.7f)
                    )
                }
                var peekFocused by remember { mutableStateOf(false) }
                Text(
                    text = if (showScore) "Hide" else "Peek",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (peekFocused) Color.Black else Color.White,
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (peekFocused) Color.White else Color.Black.copy(alpha = 0.45f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                        .tvFocusableClick(onClick = onTogglePeek, onFocusedChange = { peekFocused = it })
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
    }
}

private fun League.replayCategory(): String = when {
    isSoccer -> "Soccer"
    isCombat -> "Combat"
    this == League.NBA || this == League.WNBA || this == League.NCAAM || this == League.NCAAW -> "Basketball"
    this == League.NFL || this == League.NCAAF -> "Football"
    this == League.NHL -> "Hockey"
    this == League.MLB -> "Baseball"
    this == League.F1 -> "Motorsport"
    else -> "Other"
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

private val TV_DAY_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, MMM d")

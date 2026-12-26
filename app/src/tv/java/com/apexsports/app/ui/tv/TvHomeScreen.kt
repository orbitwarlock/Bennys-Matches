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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexsports.app.core.AppContainer
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.League
import com.apexsports.app.domain.model.ReplayEventGroup
import com.apexsports.app.domain.model.SpoilerSettings
import com.apexsports.app.ui.scores.ScoresViewModel
import com.apexsports.app.ui.theme.ApexColors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

/**
 * 10-foot Android TV Home / Live Now / Upcoming / My Teams / Find a Game / Replays / All Leagues
 * screen matching reference screenshot #3.
 *
 * Uses chunked 3-column rows inside a single LazyColumn (zero nested grids) for rock-solid
 * 60fps D-pad scrolling on low-RAM Onn 4K TV boxes.
 */
@Composable
fun TvHomeScreen(
    destination: TvDestination,
    scoresViewModel: ScoresViewModel,
    container: AppContainer,
    onSelectDestination: (TvDestination) -> Unit,
    onOpenGame: (Game) -> Unit,
    onWatchChannel: (IptvChannel, List<IptvChannel>, String, Boolean) -> Unit,
    onOpenLiveTv: () -> Unit,
    onOpenPlayer: (() -> Unit)?
) {
    val state by scoresViewModel.uiState.collectAsStateWithLifecycle()
    val spoilers by container.settingsRepository.spoilerSettings.collectAsStateWithLifecycle(SpoilerSettings())
    var showHomeSearch by remember { mutableStateOf(false) }

    LaunchedEffect(destination) {
        when (destination) {
            TvDestination.Home -> {
                showHomeSearch = false
                scoresViewModel.setSearchActive(false)
                scoresViewModel.updateSearchQuery("")
                scoresViewModel.selectLeague(League.ALL)
            }
            TvDestination.Upcoming -> {
                scoresViewModel.setSearchActive(false)
                scoresViewModel.updateSearchQuery("")
                scoresViewModel.selectLeague(League.ALL)
                // Default straight to Tomorrow / Upcoming games instead of staying on Today!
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

    val titleIcon = when (destination) {
        TvDestination.Home -> Icons.Rounded.Home
        TvDestination.Upcoming -> Icons.Rounded.AccessTime
        TvDestination.MyTeams -> Icons.Rounded.Star
        TvDestination.Replays -> Icons.Rounded.History
        TvDestination.AllLeagues -> Icons.Rounded.GridView
        else -> null
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TvTopBar(
            title = destination.label,
            icon = titleIcon,
            lastUpdatedMillis = state.lastUpdatedEpochMillis,
            onRefresh = { scoresViewModel.refresh(showPullIndicator = true) },
            onOpenLiveTv = onOpenLiveTv,
            onOpenPlayer = onOpenPlayer
        )

        when (destination) {
            TvDestination.Replays -> {
                TvReplaysContent(
                    container = container,
                    hideScoresDefault = spoilers.hideReplayScores,
                    onWatchReplay = { ch, q, label -> onWatchChannel(ch, q, label, true) }
                )
            }

            TvDestination.AllLeagues -> {
                TvAllLeaguesGrid(
                    leagues = state.visibleLeagues.filter { it != League.SOCCER_ALL },
                    liveCounts = state.liveCountsByLeague,
                    onPickLeague = { onSelectDestination(TvDestination.LeagueView(it)) }
                )
            }

            else -> {
                // Search sits cleanly at the very top (toggleable pill) so pressing DOWN from
                // Yesterday/Today/Upcoming lands straight on games with zero accidental keyboard popup!
                if (destination == TvDestination.Home && showHomeSearch) {
                    val focusManager = LocalFocusManager.current
                    val keyboard = LocalSoftwareKeyboardController.current
                    val searchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
                    LaunchedEffect(Unit) {
                        kotlinx.coroutines.delay(80L)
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
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ApexColors.TextPrimary,
                            unfocusedBorderColor = ApexColors.HairlineBorder,
                            focusedTextColor = ApexColors.TextPrimary,
                            unfocusedTextColor = ApexColors.TextPrimary,
                            focusedContainerColor = ApexColors.CardSurface.copy(alpha = 0.85f),
                            unfocusedContainerColor = ApexColors.CardSurface.copy(alpha = 0.68f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp)
                            .focusRequester(searchFocus)
                            .tvTextFieldDpadEscape()
                    )
                }

                // Yesterday | Today | Upcoming date selector tabs (+ compact Search pill at far right)
                val todayIdx = state.dateOptions.indexOfFirst { it.label == "Today" }.coerceAtLeast(0)
                val yestIdx = (todayIdx - 1).coerceAtLeast(0)
                val tmrwIdx = (todayIdx + 1).coerceAtMost(state.dateOptions.lastIndex)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TvDatePill("Yesterday", state.selectedDateIndex == yestIdx) { scoresViewModel.selectDate(yestIdx) }
                    TvDatePill("Today", state.selectedDateIndex == todayIdx) { scoresViewModel.selectDate(todayIdx) }
                    TvDatePill("Upcoming", state.selectedDateIndex == tmrwIdx) { scoresViewModel.selectDate(tmrwIdx) }
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = state.selectedDate.date.format(TV_DAY_FMT),
                        fontSize = 12.sp,
                        color = ApexColors.TextSecondary
                    )
                    if (destination == TvDestination.Home) {
                        var searchBtnFocused by remember { mutableStateOf(false) }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    when {
                                        searchBtnFocused -> Color.White
                                        showHomeSearch -> ApexColors.PrimaryCta
                                        else -> ApexColors.CardSurface.copy(alpha = 0.85f)
                                    }
                                )
                                .border(
                                    width = if (searchBtnFocused) 2.dp else 1.dp,
                                    color = if (searchBtnFocused) Color.White else ApexColors.HairlineBorder,
                                    shape = RoundedCornerShape(20.dp)
                                )
                                .tvFocusableClick(
                                    onClick = {
                                        val next = !showHomeSearch
                                        showHomeSearch = next
                                        if (!next) {
                                            scoresViewModel.setSearchActive(false)
                                            scoresViewModel.updateSearchQuery("")
                                        }
                                    },
                                    onFocusedChange = { searchBtnFocused = it }
                                )
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search",
                                tint = if (searchBtnFocused || showHomeSearch) Color.Black else ApexColors.TextPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (showHomeSearch) "Close Search" else "Search",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (searchBtnFocused || showHomeSearch) Color.Black else ApexColors.TextPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                val gamesToShow = if (destination == TvDestination.Upcoming) {
                    state.games.filter { it.isUpcoming }
                } else {
                    state.games
                }

                if (state.isLoading && gamesToShow.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ApexColors.TextPrimary, strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
                    }
                } else if (gamesToShow.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = state.errorMessage ?: "No games found for ${destination.label}.",
                            color = ApexColors.TextSecondary,
                            fontSize = 14.sp
                        )
                    }
                } else {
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

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Rotating Featured Hero Live Match Card (auto-rotates every 7s across live games; pauses while focused!)
                        val heroCandidates = if (destination == TvDestination.Home || destination == TvDestination.LiveNow) {
                            (myTeamGames.filter { it.isLive } + liveGames).distinctBy { it.compositeKey }.take(8)
                        } else emptyList()
                        if (heroCandidates.isNotEmpty()) {
                            item(key = "tv_hero_carousel") {
                                var heroIndex by remember(heroCandidates.size) { mutableStateOf(0) }
                                var heroFocused by remember { mutableStateOf(false) }
                                LaunchedEffect(heroCandidates.size, heroFocused) {
                                    if (heroCandidates.size <= 1 || heroFocused) return@LaunchedEffect
                                    while (true) {
                                        kotlinx.coroutines.delay(7_000L)
                                        heroIndex = (heroIndex + 1) % heroCandidates.size
                                    }
                                }
                                val heroGame = heroCandidates[heroIndex.coerceIn(heroCandidates.indices)]
                                val heroMatches = state.matchedByGameId[heroGame.id].orEmpty()
                                TvHeroMatchCard(
                                    game = heroGame,
                                    hideScores = spoilers.hideAllLiveScores || (spoilers.hideFavoriteLiveScores && heroGame.hasFavoriteTeam(state.favoriteTeamKeys)),
                                    hasMatch = heroMatches.isNotEmpty(),
                                    dotCount = heroCandidates.size,
                                    activeDot = heroIndex.coerceIn(heroCandidates.indices),
                                    onFocusedChange = { heroFocused = it },
                                    onWatch = { onOpenGame(heroGame) }
                                )
                            }
                        }
                        if (myTeamGames.isNotEmpty()) {
                            item(key = "hdr_myteams") { TvSectionTitle("My Teams") }
                            itemsIndexed(myTeamGames.chunked(3), key = { i, r -> "mt_${r.first().id}_$i" }) { _, rowGames ->
                                TvGameRow3(rowGames, state.favoriteTeamKeys, state.matchedByGameId, spoilers, onOpenGame)
                            }
                        }
                        if (liveGames.isNotEmpty()) {
                            item(key = "hdr_live") { TvSectionTitle("Live Now") }
                            itemsIndexed(liveGames.chunked(3), key = { i, r -> "live_${r.first().id}_$i" }) { _, rowGames ->
                                TvGameRow3(rowGames, state.favoriteTeamKeys, state.matchedByGameId, spoilers, onOpenGame)
                            }
                        }
                        if (upcomingGames.isNotEmpty()) {
                            item(key = "hdr_up") { TvSectionTitle("Upcoming") }
                            itemsIndexed(upcomingGames.chunked(3), key = { i, r -> "up_${r.first().id}_$i" }) { _, rowGames ->
                                TvGameRow3(rowGames, state.favoriteTeamKeys, state.matchedByGameId, spoilers, onOpenGame)
                            }
                        }
                        if (finalGames.isNotEmpty()) {
                            item(key = "hdr_final") { TvSectionTitle("Final") }
                            itemsIndexed(finalGames.chunked(3), key = { i, r -> "fin_${r.first().id}_$i" }) { _, rowGames ->
                                TvGameRow3(rowGames, state.favoriteTeamKeys, state.matchedByGameId, spoilers, onOpenGame)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvGameRow3(
    games: List<Game>,
    favKeys: Set<String>,
    matchedByGameId: Map<String, List<com.apexsports.app.domain.model.ChannelMatch>>,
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
                val isFav = g.hasFavoriteTeam(favKeys)
                val hide = (g.isFinal && spoilers.hideCompletedScores) ||
                    (g.isLive && spoilers.hideAllLiveScores) ||
                    (g.isLive && isFav && spoilers.hideFavoriteLiveScores)
                val hasMatch = !matchedByGameId[g.id].isNullOrEmpty()
                TvGameCard(
                    game = g,
                    isFavorite = isFav,
                    hideScores = hide,
                    hasMatchedChannel = hasMatch,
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
private fun TvHeroMatchCard(
    game: Game,
    hideScores: Boolean,
    hasMatch: Boolean,
    dotCount: Int = 1,
    activeDot: Int = 0,
    onFocusedChange: (Boolean) -> Unit = {},
    onWatch: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val cardSurface = ApexColors.CardSurface
    val awayTint = com.apexsports.app.ui.theme.parseHexColor(game.awayTeam.colorHex, androidx.compose.ui.graphics.Color(0xFF1E4E82))
    val homeTint = com.apexsports.app.ui.theme.parseHexColor(game.homeTeam.colorHex, cardSurface)
    val shape = remember { RoundedCornerShape(20.dp) }
    val gradient = remember(awayTint, homeTint, cardSurface) {
        androidx.compose.ui.graphics.Brush.linearGradient(
            listOf(
                awayTint.copy(alpha = 0.88f),
                androidx.compose.ui.graphics.Color(
                    red = (awayTint.red + homeTint.red) * 0.42f,
                    green = (awayTint.green + homeTint.green) * 0.42f,
                    blue = (awayTint.blue + homeTint.blue) * 0.42f,
                    alpha = 0.85f
                ),
                homeTint.copy(alpha = 0.88f)
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardSurface)
            .background(gradient)
            .background(
                androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.14f), Color.Black.copy(alpha = 0.36f))
                )
            )
            .border(
                width = if (focused) 3.dp else 1.dp,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.22f),
                shape = shape
            )
            .tvFocusableClick(
                onClick = onWatch,
                onFocusedChange = {
                    focused = it
                    onFocusedChange(it)
                }
            )
            .padding(horizontal = 26.dp, vertical = 18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                modifier = Modifier.weight(1f)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TvSmallLogo(game.awayTeam.logoUrl, size = 48.dp)
                    Text(
                        text = game.awayTeam.shortDisplayName.ifBlank { game.awayTeam.abbreviation },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = ApexColors.TextPrimary
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(ApexColors.LiveRed.copy(alpha = 0.2f))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Box(Modifier.size(6.dp).clip(androidx.compose.foundation.shape.CircleShape).background(ApexColors.LiveRed))
                        Text(
                            text = "LIVE • ${game.shortDetail.ifBlank { "In Progress" }}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFFF6B63)
                        )
                    }
                    Text(
                        text = if (hideScores) "••  –  ••" else "${game.awayTeam.score}  –  ${game.homeTeam.score}",
                        style = com.apexsports.app.ui.theme.TabularTextStyles.scoreSheet,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ApexColors.TextPrimary
                    )
                    val meta = buildList {
                        add(game.leagueSubtitle ?: game.league.label)
                        if (game.broadcasts.isNotEmpty()) add(game.broadcasts.take(2).joinToString(" • "))
                    }.joinToString(" • ")
                    Text(meta, fontSize = 11.5.sp, color = ApexColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TvSmallLogo(game.homeTeam.logoUrl, size = 48.dp)
                    Text(
                        text = game.homeTeam.shortDisplayName.ifBlank { game.homeTeam.abbreviation },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = ApexColors.TextPrimary
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (focused) Color.White else ApexColors.PrimaryCta)
                    .padding(horizontal = 22.dp, vertical = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = if (focused) Color.Black else ApexColors.OnPrimaryCta,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (hasMatch) "Watch Live" else "Open Match",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (focused) Color.Black else ApexColors.OnPrimaryCta
                )
            }
        }
        if (dotCount > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (i in 0 until dotCount) {
                    val active = i == activeDot
                    Box(
                        modifier = Modifier
                            .height(5.dp)
                            .size(width = if (active) 22.dp else 6.dp, height = 5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (active) Color.White else Color.White.copy(alpha = 0.38f))
                    )
                }
            }
        }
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
    val fg = if (focused || selected) Color(0xFF0A1F16) else ApexColors.TextPrimary
    Text(
        text = label,
        fontSize = 13.sp,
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
            .padding(horizontal = 16.dp, vertical = 7.dp)
    )
}

@Composable
private fun TvSectionTitle(text: String) {
    Text(
        text = text,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        color = ApexColors.TextPrimary,
        modifier = Modifier.padding(top = 4.dp)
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
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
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
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (focused) ApexColors.TextPrimary else ApexColors.CardSurface.copy(alpha = 0.72f))
                                .border(1.dp, if (focused) ApexColors.TextPrimary else ApexColors.HairlineBorder, RoundedCornerShape(12.dp))
                                .tvFocusableClick(onClick = { onPickLeague(lg) }, onFocusedChange = { focused = it })
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val fallbackIcon = when (lg) {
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
                            TvSmallLogo(
                                logoUrl = lg.cdnLogoUrl,
                                size = 30.dp,
                                fallbackIcon = fallbackIcon,
                                fallbackLabel = lg.label
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = lg.label,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (focused) ApexColors.TrueBlack else ApexColors.TextPrimary
                                )
                                Text(
                                    text = if (live > 0) "$live Live" else lg.fullName,
                                    fontSize = 11.sp,
                                    color = if (focused) ApexColors.TrueBlack.copy(alpha = 0.7f)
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

@Composable
private fun TvReplaysContent(
    container: AppContainer,
    hideScoresDefault: Boolean,
    onWatchReplay: (IptvChannel, List<IptvChannel>, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var groups by remember { mutableStateOf(container.replayRepository.getCachedReplays()) }
    var loading by remember { mutableStateOf(groups.isEmpty()) }
    var showScores by remember { mutableStateOf(false) }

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

    val hideScore = hideScoresDefault && !showScores

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TvDatePill(if (hideScore) "Show scores" else "Hide scores", !hideScore) { showScores = !showScores }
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
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "Auto-refreshes every 6h",
                fontSize = 11.sp,
                color = ApexColors.TextSecondary
            )
        }
        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ApexColors.TextPrimary, strokeWidth = 2.5.dp)
            }
        } else if (groups.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No replays found yet. Sync a catch-up playlist & EPG guide.", color = ApexColors.TextSecondary)
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                itemsIndexed(groups, key = { idx, g -> "tvrep_${g.game.compositeKey}_$idx" }) { _, group ->
                    val top = group.candidates.firstOrNull()
                    val title = if (hideScore) {
                        "${group.game.awayTeam.shortDisplayName} vs ${group.game.homeTeam.shortDisplayName}"
                    } else {
                        "${group.game.awayTeam.shortDisplayName} ${group.game.awayTeam.score} – ${group.game.homeTeam.score} ${group.game.homeTeam.shortDisplayName}"
                    }
                    TvSettingsRow(
                        title = title,
                        subtitle = "${group.game.leagueSubtitle ?: group.game.league.label} • ${group.airedLabel} • ${group.candidates.size} streams",
                        trailing = if (top != null) "Play" else "No archive",
                        icon = if (top != null) Icons.Rounded.PlayArrow else Icons.Rounded.History,
                        onClick = {
                            if (top != null) {
                                val queue = group.candidates.map { c ->
                                    c.channel.copy(streamUrl = c.replayUrl, fallbackStreamUrl = null)
                                }
                                onWatchReplay(queue.first(), queue, "Replay: ${group.game.displayMatchup}")
                            }
                        }
                    )
                }
            }
        }
    }
}

private val TV_DAY_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, MMM d")

package com.apexsports.app.ui.scores

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsScore
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.League
import com.apexsports.app.domain.model.RefreshInterval
import com.apexsports.app.ui.components.BennysBrandIcon
import com.apexsports.app.ui.components.GameCard
import com.apexsports.app.ui.components.MatchupBottomSheet
import com.apexsports.app.ui.components.PulsingLiveDot
import com.apexsports.app.ui.theme.ApexColors
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ScoresScreen(
    viewModel: ScoresViewModel,
    onWatchChannel: (IptvChannel, List<IptvChannel>, String) -> Unit,
    onWatchReplay: ((IptvChannel, List<IptvChannel>, String) -> Unit)? = null,
    onNavigateToSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(lifecycleOwner, state.refreshInterval) {
        if (state.refreshInterval == RefreshInterval.MANUAL) return@LaunchedEffect
        val intervalMillis = state.refreshInterval.seconds * 1_000L
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                delay(intervalMillis)
                viewModel.pollIfNeeded()
            }
        }
    }

    // Partition into Following (Live -> Upcoming -> Final) -> Live Now -> Upcoming -> Final
    val favoriteGames = state.games
        .filter { it.hasFavoriteTeam(state.favoriteTeamKeys) }
        .sortedWith(
            compareBy<Game> {
                when {
                    it.isLive -> 0
                    it.isUpcoming -> 1
                    else -> 2
                }
            }.thenBy { it.startEpochMillis ?: Long.MAX_VALUE }
        )
    val nonFavoriteGames = if (!state.favoritesOnly) {
        state.games.filterNot { it.hasFavoriteTeam(state.favoriteTeamKeys) }
    } else {
        emptyList()
    }

    val liveGames = nonFavoriteGames.filter { it.isLive }
    val upcomingGames = nonFavoriteGames.filter { it.isUpcoming }
    val finalGames = nonFavoriteGames.filter { it.isFinal }

    // Remember Finished section collapse state per date; auto-expand when viewing past dates or no live/upcoming games
    val hasActiveOrUpcoming = favoriteGames.any { !it.isFinal } || liveGames.isNotEmpty() || upcomingGames.isNotEmpty()
    var finalsExpandedOverride by remember(state.selectedDateIndex, state.selectedLeague) { mutableStateOf<Boolean?>(null) }
    val finalsExpanded = if (state.isSearchActive && state.searchQuery.isNotBlank()) true
    else finalsExpandedOverride ?: (!state.isTodaySelected || !hasActiveOrUpcoming)
    val nowMillis = System.currentTimeMillis()

    val pullState = rememberPullToRefreshState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ApexColors.TrueBlack)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BennysBrandIcon(size = 32.dp)
                    Text(
                        text = "Scores",
                        style = MaterialTheme.typography.displayLarge
                    )
                }
                val subtitle = buildString {
                    if (state.liveCount > 0) {
                        append("${state.liveCount} Live")
                    } else {
                        append(state.selectedDate.label)
                    }
                    state.lastUpdatedEpochMillis?.let { millis ->
                        val formatted = Instant.ofEpochMilli(millis)
                            .atZone(ZoneId.systemDefault())
                            .format(LAST_UPDATED_FORMATTER)
                        append("  •  Updated $formatted")
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state.liveCount > 0) ApexColors.LiveRed else ApexColors.TextSecondary
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = { viewModel.setSearchActive(!state.isSearchActive) },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (state.isSearchActive) ApexColors.TextPrimary
                            else ApexColors.CardSurface
                        )
                ) {
                    Icon(
                        imageVector = if (state.isSearchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = if (state.isSearchActive) "Close search" else "Search games",
                        tint = if (state.isSearchActive) ApexColors.TrueBlack else ApexColors.TextPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }

                IconButton(
                    onClick = { viewModel.toggleQuickSpoilers() },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (state.anyScoreHidden) ApexColors.WarningAmber.copy(alpha = 0.2f)
                            else ApexColors.CardSurface
                        )
                ) {
                    Icon(
                        imageVector = if (state.anyScoreHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (state.anyScoreHidden) "Show scores" else "Hide scores",
                        tint = if (state.anyScoreHidden) ApexColors.WarningAmber else ApexColors.TextSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }

                IconButton(
                    onClick = { viewModel.refresh(showPullIndicator = true) },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(ApexColors.CardSurface)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh scores",
                        tint = ApexColors.TextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Dynamic live search bar (Yesterday, Today & Upcoming)
        if (state.isSearchActive) {
            val focusRequester = remember { FocusRequester() }
            LaunchedEffect(Unit) {
                runCatching { focusRequester.requestFocus() }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = viewModel::updateSearchQuery,
                    placeholder = {
                        Text(
                            "Search teams, leagues, matchups…",
                            color = ApexColors.TextTertiary,
                            fontSize = 14.sp
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, null, tint = ApexColors.TextSecondary, modifier = Modifier.size(19.dp))
                    },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                Icon(Icons.Rounded.Close, "Clear", tint = ApexColors.TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        } else if (state.isSearchLoading) {
                            CircularProgressIndicator(
                                color = ApexColors.TextSecondary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ApexColors.TextPrimary,
                        unfocusedBorderColor = ApexColors.HairlineBorder,
                        focusedTextColor = ApexColors.TextPrimary,
                        unfocusedTextColor = ApexColors.TextPrimary,
                        focusedContainerColor = ApexColors.CardSurface,
                        unfocusedContainerColor = ApexColors.CardSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
                Text(
                    text = if (state.searchQuery.isBlank()) "Searching yesterday, today & upcoming games"
                    else "${state.games.size} matching games • Yesterday, Today & Upcoming",
                    style = MaterialTheme.typography.labelSmall,
                    color = ApexColors.TextSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        } else {
        // Date selector row
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(state.dateOptions) { index, option ->
                val selected = index == state.selectedDateIndex
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (selected) ApexColors.SecondarySurface else ApexColors.TrueBlack
                        )
                        .border(
                            width = 1.dp,
                            color = if (selected) ApexColors.TertiarySurface else ApexColors.HairlineBorder,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { viewModel.selectDate(index) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = option.label,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) ApexColors.TextPrimary else ApexColors.TextSecondary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Horizontal league filter chips: ALL, Favorites, + user-ordered visible leagues
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "chip_all") {
                val selected = !state.favoritesOnly && !state.liveOnly && state.selectedLeague == League.ALL
                LeagueChip(
                    label = League.ALL.label,
                    selected = selected,
                    onClick = { viewModel.selectLeague(League.ALL) }
                )
            }

            if (state.totalLiveCount > 0 || state.liveOnly) {
                item(key = "chip_live") {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                if (state.liveOnly) ApexColors.LiveRed else ApexColors.LiveRed.copy(alpha = 0.14f)
                            )
                            .border(
                                width = 1.dp,
                                color = if (state.liveOnly) ApexColors.LiveRed else ApexColors.LiveRed.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(20.dp)
                            )
                            .clickable { viewModel.selectLiveOnly() }
                            .padding(horizontal = 13.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PulsingLiveDot(
                            size = 6.dp,
                            color = if (state.liveOnly) ApexColors.TextPrimary else ApexColors.LiveRed
                        )
                        Text(
                            text = if (state.totalLiveCount > 0) "Live (${state.totalLiveCount})" else "Live",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (state.liveOnly) ApexColors.TextPrimary else ApexColors.LiveRed
                        )
                    }
                }
            }

            if (state.favoriteTeamKeys.isNotEmpty() || state.favoritesOnly) {
                item(key = "chip_favorites") {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(
                                if (state.favoritesOnly) ApexColors.WarningAmber else ApexColors.CardSurface
                            )
                            .clickable { viewModel.selectFavoritesOnly() }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = if (state.favoritesOnly) ApexColors.TrueBlack else ApexColors.WarningAmber,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Following",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (state.favoritesOnly) ApexColors.TrueBlack else ApexColors.TextSecondary
                        )
                    }
                }
            }

            items(state.visibleLeagues, key = { it.id }) { league ->
                val selected = !state.favoritesOnly && !state.liveOnly && league == state.selectedLeague
                LeagueChip(
                    label = league.label,
                    liveBadgeCount = state.liveCountsByLeague[league] ?: 0,
                    selected = selected,
                    onClick = { viewModel.selectLeague(league) }
                )
            }
        }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Offline / cache warning pill
        state.errorMessage?.takeIf { state.games.isNotEmpty() }?.let { warning ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ApexColors.CardSurface)
                    .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.WifiOff,
                    contentDescription = null,
                    tint = ApexColors.WarningAmber,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = warning,
                    style = MaterialTheme.typography.labelSmall,
                    color = ApexColors.TextSecondary
                )
            }
        }

        // Scoreboard list with pull-to-refresh + horizontal date swipe gesture
        var swipeAccumulated by remember { mutableFloatStateOf(0f) }
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.refresh(showPullIndicator = true) },
            state = pullState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = state.isRefreshing,
                    containerColor = ApexColors.CardSurface,
                    color = ApexColors.TextPrimary,
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .pointerInput(state.selectedDateIndex, state.dateOptions.size) {
                    detectHorizontalDragGestures(
                        onDragStart = { swipeAccumulated = 0f },
                        onHorizontalDrag = { _, dragAmount -> swipeAccumulated += dragAmount },
                        onDragEnd = {
                            if (swipeAccumulated < -120f && state.selectedDateIndex < state.dateOptions.lastIndex) {
                                viewModel.selectDate(state.selectedDateIndex + 1)
                            } else if (swipeAccumulated > 120f && state.selectedDateIndex > 0) {
                                viewModel.selectDate(state.selectedDateIndex - 1)
                            }
                            swipeAccumulated = 0f
                        }
                    )
                }
        ) {
            when {
                state.isLoading && state.games.isEmpty() -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = ApexColors.TextPrimary,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                state.games.isEmpty() -> {
                    EmptyScoresState(
                        errorMessage = state.errorMessage,
                        leagueLabel = when {
                            state.liveOnly -> "live"
                            state.favoritesOnly -> "favorite team"
                            else -> state.selectedLeague.label
                        },
                        dateLabel = state.selectedDate.label,
                        onRetry = { viewModel.refresh(showPullIndicator = true) }
                    )
                }

                else -> {
                    val dateHeader = state.selectedDate.date.format(DAY_HEADER_FORMATTER)
                    val renderGameItem: @Composable (Game) -> Unit = { game ->
                        val matches = state.matchedByGameId[game.id].orEmpty()
                        val bestMatch = matches.firstOrNull()
                        val isFav = game.hasFavoriteTeam(state.favoriteTeamKeys)
                        val isStartingSoon = game.isUpcoming && game.startEpochMillis?.let { start ->
                            val diff = start - nowMillis
                            diff in 0..(60 * 60_000L)
                        } == true
                        val dayTag = if (state.isSearchActive && state.searchQuery.isNotBlank()) {
                            val todayLocal = java.time.LocalDate.now()
                            val gDate = game.startEpochMillis?.let {
                                Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate()
                            }
                            when (gDate) {
                                todayLocal.minusDays(1) -> "Yesterday"
                                todayLocal -> "Today"
                                todayLocal.plusDays(1) -> "Tomorrow"
                                null -> null
                                else -> gDate.format(DateTimeFormatter.ofPattern("EEE M/d"))
                            }
                        } else null
                        val displayGame = if (dayTag != null) {
                            game.copy(leagueSubtitle = "${game.leagueSubtitle ?: game.league.label} • $dayTag")
                        } else game
                        val hideScore = when {
                            game.isFinal && state.spoilerSettings.hideCompletedScores -> true
                            game.isLive && state.spoilerSettings.hideAllLiveScores -> true
                            game.isLive && isFav && state.spoilerSettings.hideFavoriteLiveScores -> true
                            else -> false
                        }
                        val quickWatchAction: (() -> Unit)? = if (bestMatch != null && (game.isLive || isStartingSoon)) {
                            {
                                onWatchChannel(
                                    bestMatch.channel,
                                    matches.map { it.channel },
                                    game.displayMatchup
                                )
                            }
                        } else {
                            null
                        }
                        GameCard(
                            game = displayGame,
                            hasMatchedChannel = bestMatch != null,
                            matchedChannelLabel = bestMatch?.matchedBroadcast,
                            isFavoriteMatchup = isFav,
                            isStartingSoon = isStartingSoon,
                            hideScores = hideScore,
                            onQuickWatch = quickWatchAction,
                            onClick = { viewModel.openGameSheet(game) }
                        )
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 4.dp,
                            bottom = 24.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (!state.groupByStatus) {
                            stickyHeader(key = "header_day") {
                                SectionHeader(
                                    title = dateHeader.uppercase(),
                                    count = state.games.size,
                                    isLive = state.liveCount > 0,
                                    modifier = Modifier.background(ApexColors.TrueBlack)
                                )
                            }
                            itemsIndexed(
                                items = state.games,
                                key = { idx, g -> "flat_${g.compositeKey}_$idx" }
                            ) { _, game ->
                                renderGameItem(game)
                            }
                        } else {
                            // 1. Following (favorite-team matchups, live -> upcoming -> final)
                            if (favoriteGames.isNotEmpty()) {
                                stickyHeader(key = "header_following") {
                                    SectionHeader(
                                        title = "FOLLOWING",
                                        count = favoriteGames.size,
                                        isFavorite = true,
                                        modifier = Modifier.background(ApexColors.TrueBlack)
                                    )
                                }
                                itemsIndexed(
                                    items = favoriteGames,
                                    key = { idx, g -> "fav_${g.compositeKey}_$idx" }
                                ) { _, game ->
                                    renderGameItem(game)
                                }
                            }

                            // 2. Live Now
                            if (liveGames.isNotEmpty()) {
                                stickyHeader(key = "header_live") {
                                    SectionHeader(
                                        title = "LIVE NOW",
                                        count = liveGames.size,
                                        isLive = true,
                                        modifier = Modifier.background(ApexColors.TrueBlack)
                                    )
                                }
                                itemsIndexed(
                                    items = liveGames,
                                    key = { idx, g -> "live_${g.compositeKey}_$idx" }
                                ) { _, game ->
                                    renderGameItem(game)
                                }
                            }

                            // 3. Upcoming (chronological, Starting Soon pill within 60m)
                            if (upcomingGames.isNotEmpty()) {
                                stickyHeader(key = "header_upcoming") {
                                    SectionHeader(
                                        title = "UPCOMING",
                                        count = upcomingGames.size,
                                        modifier = Modifier.background(ApexColors.TrueBlack)
                                    )
                                }
                                itemsIndexed(
                                    items = upcomingGames,
                                    key = { idx, g -> "up_${g.compositeKey}_$idx" }
                                ) { _, game ->
                                    renderGameItem(game)
                                }
                            }

                            // 4. Finished (collapsible when live/upcoming exist on Today)
                            if (finalGames.isNotEmpty()) {
                                stickyHeader(key = "header_final") {
                                    CollapsibleSectionHeader(
                                        title = "FINAL",
                                        count = finalGames.size,
                                        expanded = finalsExpanded,
                                        onToggle = { finalsExpandedOverride = !finalsExpanded },
                                        modifier = Modifier.background(ApexColors.TrueBlack)
                                    )
                                }
                                if (finalsExpanded) {
                                    itemsIndexed(
                                        items = finalGames,
                                        key = { idx, g -> "final_${g.compositeKey}_$idx" }
                                    ) { _, game ->
                                        renderGameItem(game)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val selectedGame: Game? = state.selectedGameForSheet
    if (selectedGame != null) {
        val matches = state.matchedByGameId[selectedGame.id].orEmpty()
        MatchupBottomSheet(
            game = selectedGame,
            matchedChannels = matches,
            allChannels = state.allChannels,
            favoriteTeamKeys = state.favoriteTeamKeys,
            onToggleFavoriteTeam = viewModel::toggleFavoriteTeam,
            onTogglePinChannel = { broadcast, channelId, currentlyPinned ->
                if (currentlyPinned) {
                    viewModel.unpinBroadcastChannel(broadcast)
                } else {
                    viewModel.pinBroadcastChannel(broadcast, channelId)
                }
            },
            onDismiss = { viewModel.dismissGameSheet() },
            onWatchChannel = { channel, queue, label ->
                viewModel.dismissGameSheet()
                onWatchChannel(channel, queue, label)
            },
            onWatchReplay = { channel, queue, label ->
                viewModel.dismissGameSheet()
                if (onWatchReplay != null) onWatchReplay(channel, queue, label)
                else onWatchChannel(channel, queue, label)
            },
            onOpenSettings = {
                viewModel.dismissGameSheet()
                onNavigateToSettings()
            }
        )
    }
}

@Composable
private fun LeagueChip(
    label: String,
    liveBadgeCount: Int = 0,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) ApexColors.TextPrimary else ApexColors.CardSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) ApexColors.TrueBlack else ApexColors.TextSecondary
        )
        if (liveBadgeCount > 0) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (selected) ApexColors.LiveRed else ApexColors.LiveRed.copy(alpha = 0.22f)
                    )
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$liveBadgeCount",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) ApexColors.TextPrimary else ApexColors.LiveRed
                )
            }
        }
    }
}

@Composable
private fun CollapsibleSectionHeader(
    title: String,
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = ApexColors.TextSecondary
            )
            Text(
                text = "$count",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = ApexColors.TextTertiary
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = if (expanded) "Hide" else "Show",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = ApexColors.TextTertiary
            )
            Icon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                tint = ApexColors.TextSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    count: Int,
    isLive: Boolean = false,
    isFavorite: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        when {
            isLive -> PulsingLiveDot(size = 5.dp)
            isFavorite -> Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = null,
                tint = ApexColors.WarningAmber,
                modifier = Modifier.size(13.dp)
            )
        }
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = when {
                isLive -> ApexColors.LiveRed
                isFavorite -> ApexColors.WarningAmber
                else -> ApexColors.TextSecondary
            }
        )
        Text(
            text = "$count",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = ApexColors.TextTertiary
        )
    }
}

@Composable
private fun EmptyScoresState(
    errorMessage: String?,
    leagueLabel: String,
    dateLabel: String,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (errorMessage != null) Icons.Rounded.WifiOff else Icons.Rounded.SportsScore,
            contentDescription = null,
            tint = ApexColors.TextTertiary,
            modifier = Modifier.size(44.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = if (errorMessage != null) "Unable to load scores" else "No games scheduled",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = errorMessage ?: "No $leagueLabel matchups found for $dateLabel.",
            style = MaterialTheme.typography.bodyMedium,
            color = ApexColors.TextSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(18.dp))
        Button(
            onClick = onRetry,
            colors = ButtonDefaults.buttonColors(
                containerColor = ApexColors.CardSurface,
                contentColor = ApexColors.TextPrimary
            ),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Retry")
        }
    }
}

private val LAST_UPDATED_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm:ss a")
private val DAY_HEADER_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, MMM d")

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
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsScore
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiOff
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.text.style.TextOverflow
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
import com.apexsports.app.ui.components.eventCardSurfaceBackground
import com.apexsports.app.ui.components.GameCard
import com.apexsports.app.ui.components.MatchupBottomSheet
import com.apexsports.app.ui.components.PulsingLiveDot
import com.apexsports.app.ui.components.WatchChannelsSheet
import com.apexsports.app.ui.theme.ApexColors
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class HomeStatusFilter(val label: String) {
    ALL("All"),
    LIVE("Live"),
    FAVORITES("Favorites"),
    UPCOMING("Upcoming"),
    FINISHED("Finished")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ScoresScreen(
    viewModel: ScoresViewModel,
    isMyTeamsTab: Boolean = false,
    onWatchChannel: (IptvChannel, List<IptvChannel>, String) -> Unit,
    onWatchReplay: ((IptvChannel, List<IptvChannel>, String) -> Unit)? = null,
    onNavigateToSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var statusFilter by remember { mutableStateOf(if (isMyTeamsTab) HomeStatusFilter.FAVORITES else HomeStatusFilter.ALL) }
    var eventDetailGame by remember { mutableStateOf<Game?>(null) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val espnRepo = remember(ctx) { (ctx.applicationContext as com.apexsports.app.ApexSportsApp).container.espnRepository }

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

    val liveGames = if (statusFilter == HomeStatusFilter.UPCOMING || statusFilter == HomeStatusFilter.FINISHED || statusFilter == HomeStatusFilter.FAVORITES) {
        emptyList()
    } else {
        nonFavoriteGames.filter { it.isLive }
    }
    val upcomingGames = if (statusFilter == HomeStatusFilter.LIVE || statusFilter == HomeStatusFilter.FINISHED || statusFilter == HomeStatusFilter.FAVORITES) {
        emptyList()
    } else {
        nonFavoriteGames.filter { it.isUpcoming }
    }
    val finalGames = if (statusFilter == HomeStatusFilter.LIVE || statusFilter == HomeStatusFilter.UPCOMING || statusFilter == HomeStatusFilter.FAVORITES) {
        emptyList()
    } else {
        nonFavoriteGames.filter { it.isFinal }
    }

    // Remember Finished section collapse state per date; auto-expand when viewing past dates or Finished filter
    val hasActiveOrUpcoming = favoriteGames.any { !it.isFinal } || liveGames.isNotEmpty() || upcomingGames.isNotEmpty()
    var finalsExpandedOverride by remember(state.selectedDateIndex, state.selectedLeague) { mutableStateOf<Boolean?>(null) }
    val finalsExpanded = if ((state.isSearchActive && state.searchQuery.isNotBlank()) || statusFilter == HomeStatusFilter.FINISHED) true
    else finalsExpandedOverride ?: (!state.isTodaySelected || !hasActiveOrUpcoming)
    val nowMillis = System.currentTimeMillis()

    val pullState = rememberPullToRefreshState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ApexColors.TrueBlack)
    ) {
        // Header matching approved mockup: Logo + "Benny's Matches" | Gold Search, Spoilers, Refresh
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 12.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BennysBrandIcon(size = 28.dp)
                Text(
                    text = if (isMyTeamsTab) "My Teams" else "Benny's Matches",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = ApexColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(
                    onClick = { viewModel.setSearchActive(!state.isSearchActive) },
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (state.isSearchActive) ApexColors.PrimaryCta
                            else ApexColors.CardSurface
                        )
                ) {
                    Icon(
                        imageVector = if (state.isSearchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = if (state.isSearchActive) "Close search" else "Search games",
                        tint = if (state.isSearchActive) ApexColors.OnPrimaryCta else ApexColors.PrimaryCta,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = { viewModel.toggleQuickSpoilers() },
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (state.anyScoreHidden) ApexColors.PrimaryCta.copy(alpha = 0.22f)
                            else ApexColors.CardSurface
                        )
                ) {
                    Icon(
                        imageVector = if (state.anyScoreHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (state.anyScoreHidden) "Show scores" else "Hide scores",
                        tint = ApexColors.PrimaryCta,
                        modifier = Modifier.size(17.dp)
                    )
                }

                IconButton(
                    onClick = { viewModel.refresh(showPullIndicator = true) },
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(ApexColors.CardSurface)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh scores",
                        tint = ApexColors.PrimaryCta,
                        modifier = Modifier.size(18.dp)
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
        // Streamlined single-row compact header chrome (~150dp reclaimed!)
        // Combines date stepper + status chips + league logos into ONE unified horizontal rail.
        val ctx = LocalContext.current

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(ApexColors.CardSurface)
                    .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                IconButton(
                    onClick = { if (state.selectedDateIndex > 0) viewModel.selectDate(state.selectedDateIndex - 1) },
                    enabled = state.selectedDateIndex > 0,
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(Icons.Rounded.ChevronLeft, "Previous day", tint = if (state.selectedDateIndex > 0) ApexColors.PrimaryCta else ApexColors.TextTertiary, modifier = Modifier.size(18.dp))
                }
                Text(
                    text = state.selectedDate.date.format(DAY_HEADER_FORMATTER),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = ApexColors.TextPrimary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                IconButton(
                    onClick = { if (state.selectedDateIndex < state.dateOptions.lastIndex) viewModel.selectDate(state.selectedDateIndex + 1) },
                    enabled = state.selectedDateIndex < state.dateOptions.lastIndex,
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(Icons.Rounded.ChevronRight, "Next day", tint = if (state.selectedDateIndex < state.dateOptions.lastIndex) ApexColors.PrimaryCta else ApexColors.TextTertiary, modifier = Modifier.size(18.dp))
                }
            }
            state.lastUpdatedEpochMillis?.let { millis ->
                val formatted = Instant.ofEpochMilli(millis)
                    .atZone(ZoneId.systemDefault())
                    .format(LAST_UPDATED_FORMATTER)
                Text(
                    text = "Updated $formatted",
                    fontSize = 10.5.sp,
                    color = ApexColors.TextSecondary
                )
            }
        }

        // Single unified scrollable chip rail: Live | All | Fav | Upcoming | Final | League Logos
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            item(key = "uni_live") {
                val selected = statusFilter == HomeStatusFilter.LIVE
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (selected) ApexColors.LiveRed else ApexColors.CardSurface)
                        .border(1.dp, if (selected) ApexColors.LiveRed else ApexColors.HairlineBorder, RoundedCornerShape(18.dp))
                        .clickable {
                            statusFilter = HomeStatusFilter.LIVE
                            viewModel.selectLiveOnly()
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    PulsingLiveDot(size = 5.dp)
                    Text(
                        text = if (state.totalLiveCount > 0) "Live ${state.totalLiveCount}" else "Live",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (selected) androidx.compose.ui.graphics.Color.White else ApexColors.TextPrimary
                    )
                }
            }
            item(key = "uni_all") {
                val selected = statusFilter == HomeStatusFilter.ALL && state.selectedLeague == League.ALL && !state.liveOnly && !state.favoritesOnly
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (selected) ApexColors.PrimaryCta else ApexColors.CardSurface)
                        .border(1.dp, if (selected) ApexColors.PrimaryCta else ApexColors.HairlineBorder, RoundedCornerShape(18.dp))
                        .clickable {
                            statusFilter = HomeStatusFilter.ALL
                            viewModel.selectLeague(League.ALL)
                        }
                        .padding(horizontal = 13.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = "All",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) ApexColors.OnPrimaryCta else ApexColors.TextPrimary
                    )
                }
            }
            item(key = "uni_fav") {
                val selected = statusFilter == HomeStatusFilter.FAVORITES
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (selected) ApexColors.PrimaryCta else ApexColors.CardSurface)
                        .border(1.dp, if (selected) ApexColors.PrimaryCta else ApexColors.HairlineBorder, RoundedCornerShape(18.dp))
                        .clickable {
                            statusFilter = HomeStatusFilter.FAVORITES
                            viewModel.selectFavoritesOnly()
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = "★ Fav",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) ApexColors.OnPrimaryCta else ApexColors.TextPrimary
                    )
                }
            }
            item(key = "uni_up") {
                val selected = statusFilter == HomeStatusFilter.UPCOMING
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (selected) ApexColors.PrimaryCta else ApexColors.CardSurface)
                        .border(1.dp, if (selected) ApexColors.PrimaryCta else ApexColors.HairlineBorder, RoundedCornerShape(18.dp))
                        .clickable {
                            statusFilter = HomeStatusFilter.UPCOMING
                            viewModel.selectLeague(state.selectedLeague)
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = "Upcoming",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) ApexColors.OnPrimaryCta else ApexColors.TextPrimary
                    )
                }
            }
            item(key = "uni_fin") {
                val selected = statusFilter == HomeStatusFilter.FINISHED
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (selected) ApexColors.PrimaryCta else ApexColors.CardSurface)
                        .border(1.dp, if (selected) ApexColors.PrimaryCta else ApexColors.HairlineBorder, RoundedCornerShape(18.dp))
                        .clickable {
                            statusFilter = HomeStatusFilter.FINISHED
                            viewModel.selectLeague(state.selectedLeague)
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = "Final",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) ApexColors.OnPrimaryCta else ApexColors.TextPrimary
                    )
                }
            }
            if (!isMyTeamsTab) {
                items(state.visibleLeagues, key = { "uni_lg_${it.id}" }) { league ->
                    val selected = league == state.selectedLeague && !state.liveOnly && !state.favoritesOnly
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (selected) ApexColors.PrimaryCta else ApexColors.CardSurface)
                            .border(1.dp, if (selected) ApexColors.PrimaryCta else ApexColors.HairlineBorder, RoundedCornerShape(18.dp))
                            .clickable {
                                statusFilter = HomeStatusFilter.ALL
                                viewModel.selectLeague(league)
                            }
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        league.cdnLogoUrl?.let { url ->
                            val req = remember(url, ctx) {
                                ImageRequest.Builder(ctx).data(url).size(48).crossfade(false).build()
                            }
                            AsyncImage(model = req, contentDescription = league.label, modifier = Modifier.size(15.dp))
                        }
                        Text(
                            text = league.label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) ApexColors.OnPrimaryCta else ApexColors.TextPrimary
                        )
                    }
                }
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
                        val quickWatchAction: (() -> Unit)? = if (bestMatch != null && !game.isFinal) {
                            {
                                onWatchChannel(
                                    bestMatch.channel,
                                    matches.map { it.channel },
                                    game.displayMatchup
                                )
                            }
                        } else null
                        GameCard(
                            game = displayGame,
                            hasMatchedChannel = bestMatch != null,
                            matchedChannelLabel = bestMatch?.matchedBroadcast,
                            isFavoriteMatchup = isFav,
                            isStartingSoon = isStartingSoon,
                            hideScores = hideScore,
                            onQuickWatch = quickWatchAction,
                            onChooseChannels = { viewModel.openGameSheet(game) },
                            onClick = { eventDetailGame = game }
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
                        // Rotating Featured Event Hero Carousel (live games first; includes upcoming when < 2 live!)
                        val heroCandidates = if (!isMyTeamsTab && !state.isSearchActive && statusFilter in setOf(HomeStatusFilter.ALL, HomeStatusFilter.LIVE)) {
                            val liveFirst = (favoriteGames.filter { it.isLive } + liveGames).distinctBy { it.compositeKey }
                            if (liveFirst.size >= 2) liveFirst.take(8)
                            else (liveFirst + favoriteGames.filter { it.isUpcoming } + upcomingGames).distinctBy { it.compositeKey }.take(6)
                        } else emptyList()
                        if (heroCandidates.isNotEmpty()) {
                            item(key = "home_hero_carousel") {
                                var heroIndex by remember(heroCandidates.size) { mutableStateOf(0) }
                                LaunchedEffect(heroCandidates.size) {
                                    if (heroCandidates.size <= 1) return@LaunchedEffect
                                    while (true) {
                                        kotlinx.coroutines.delay(5_500L)
                                        heroIndex = (heroIndex + 1) % heroCandidates.size
                                    }
                                }
                                val heroLive = heroCandidates[heroIndex.coerceIn(heroCandidates.indices)]
                                val heroMatches = state.matchedByGameId[heroLive.id].orEmpty()
                                val heroHideScore = state.spoilerSettings.hideAllLiveScores ||
                                    (state.spoilerSettings.hideFavoriteLiveScores && heroLive.hasFavoriteTeam(state.favoriteTeamKeys))
                                HomeHeroLiveCard(
                                    game = heroLive,
                                    isFavorite = heroLive.hasFavoriteTeam(state.favoriteTeamKeys),
                                    matchCount = heroMatches.size,
                                    hideScore = heroHideScore,
                                    espnRepository = espnRepo,
                                    dotCount = heroCandidates.size,
                                    activeDot = heroIndex.coerceIn(heroCandidates.indices),
                                    onSelectDot = { heroIndex = it },
                                    onWatch = {
                                        val best = heroMatches.firstOrNull()
                                        if (best != null) {
                                            onWatchChannel(best.channel, heroMatches.map { it.channel }, heroLive.displayMatchup)
                                        } else {
                                            viewModel.openGameSheet(heroLive)
                                        }
                                    },
                                    onChooseChannels = { viewModel.openGameSheet(heroLive) },
                                    onOpenDetail = { eventDetailGame = heroLive }
                                )
                            }
                        }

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

    val detailScreenGame = eventDetailGame
    if (detailScreenGame != null) {
        androidx.activity.compose.BackHandler(enabled = state.selectedGameForSheet == null) {
            eventDetailGame = null
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ApexColors.TrueBlack)
        ) {
            EventDetailScreen(
                game = detailScreenGame,
                espnRepository = espnRepo,
                favoriteTeamKeys = state.favoriteTeamKeys,
                onToggleFavoriteTeam = viewModel::toggleFavoriteTeam,
                onWatchClick = {
                    val m = state.matchedByGameId[detailScreenGame.id].orEmpty()
                    val best = m.firstOrNull()
                    if (best != null && !detailScreenGame.isFinal) {
                        eventDetailGame = null
                        onWatchChannel(best.channel, m.map { it.channel }, detailScreenGame.displayMatchup)
                    } else {
                        viewModel.openGameSheet(detailScreenGame)
                    }
                },
                onChooseChannels = { viewModel.openGameSheet(detailScreenGame) },
                onBack = { eventDetailGame = null }
            )
        }
    }

    val selectedGame: Game? = state.selectedGameForSheet
    if (selectedGame != null) {
        val matches = state.matchedByGameId[selectedGame.id].orEmpty()
        WatchChannelsSheet(
            game = selectedGame,
            matchedChannels = matches,
            allChannels = state.allChannels,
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
                eventDetailGame = null
                onWatchChannel(channel, queue, label)
            },
            onWatchReplay = { channel, queue, label ->
                viewModel.dismissGameSheet()
                eventDetailGame = null
                if (onWatchReplay != null) onWatchReplay(channel, queue, label)
                else onWatchChannel(channel, queue, label)
            },
            onOpenSettings = {
                viewModel.dismissGameSheet()
                eventDetailGame = null
                onNavigateToSettings()
            }
        )
    }
}

@Composable
private fun HomeHeroLiveCard(
    game: Game,
    isFavorite: Boolean,
    matchCount: Int,
    hideScore: Boolean,
    espnRepository: com.apexsports.app.data.repository.EspnRepository,
    dotCount: Int = 1,
    activeDot: Int = 0,
    onSelectDot: (Int) -> Unit = {},
    onWatch: () -> Unit,
    onChooseChannels: () -> Unit,
    onOpenDetail: () -> Unit
) {
    val cardStyle = com.apexsports.app.ui.theme.LocalEventCardStyle.current
    val awayTint = com.apexsports.app.ui.theme.parseHexColor(game.awayTeam.colorHex, androidx.compose.ui.graphics.Color(0xFF1A3A5C))
    val homeTint = com.apexsports.app.ui.theme.parseHexColor(game.homeTeam.colorHex, androidx.compose.ui.graphics.Color(0xFF14422E))
    var backdropUrl by remember(game.compositeKey) { mutableStateOf<String?>(null) }
    LaunchedEffect(game.compositeKey) {
        backdropUrl = runCatching { espnRepository.fetchEventBackdropUrl(game) }.getOrNull()
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .eventCardSurfaceBackground(
                style = cardStyle,
                awayTint = awayTint,
                homeTint = homeTint,
                cardSurface = ApexColors.CardSurface
            )
            .border(1.dp, ApexColors.PrimaryCta.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .clickable(onClick = onOpenDetail)
    ) {
        if (!backdropUrl.isNullOrBlank()) {
            AsyncImage(
                model = backdropUrl,
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                alpha = 0.36f,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            listOf(
                                androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.30f),
                                androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.62f)
                            )
                        )
                    )
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (game.isLive) {
                    PulsingLiveDot(size = 6.dp)
                    Text(
                        text = game.shortDetail.ifBlank { "LIVE" },
                        style = com.apexsports.app.ui.theme.TabularTextStyles.clock,
                        color = androidx.compose.ui.graphics.Color(0xFFFF7B72),
                        fontWeight = FontWeight.ExtraBold
                    )
                } else {
                    Text(
                        text = "UPCOMING • ${game.formattedLocalStartTime()}",
                        style = com.apexsports.app.ui.theme.TabularTextStyles.clock,
                        color = ApexColors.PrimaryCta,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
            Text(
                text = buildString {
                    append(game.leagueSubtitle ?: game.league.label)
                    if (isFavorite) append(" • ★ Following")
                },
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = ApexColors.TextSecondary
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                com.apexsports.app.ui.components.TeamLogo(game.awayTeam.logoUrl, game.awayTeam.abbreviation, game.awayTeam.colorHex, size = 38.dp)
                Column {
                    Text(game.awayTeam.shortDisplayName, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = ApexColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    game.awayTeam.record?.let { Text(it, style = com.apexsports.app.ui.theme.TabularTextStyles.record, color = ApexColors.TextSecondary) }
                }
            }
            Text(
                text = when {
                    game.isUpcoming -> "VS"
                    hideScore -> "– : –"
                    else -> "${game.awayTeam.score} – ${game.homeTeam.score}"
                },
                style = com.apexsports.app.ui.theme.TabularTextStyles.scoreLarge,
                fontSize = 22.sp,
                color = ApexColors.TextPrimary,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(game.homeTeam.shortDisplayName, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = ApexColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    game.homeTeam.record?.let { Text(it, style = com.apexsports.app.ui.theme.TabularTextStyles.record, color = ApexColors.TextSecondary) }
                }
                com.apexsports.app.ui.components.TeamLogo(game.homeTeam.logoUrl, game.homeTeam.abbreviation, game.homeTeam.colorHex, size = 38.dp)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = buildString {
                    if (game.broadcasts.isNotEmpty()) append(game.broadcasts.take(2).joinToString(" • "))
                    if (matchCount > 0) {
                        if (isNotEmpty()) append(" • ")
                        append("$matchCount feeds ready")
                    }
                }.ifBlank { "Tap for stats & streams" },
                fontSize = 11.5.sp,
                color = ApexColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            if (matchCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(ApexColors.SecondarySurface.copy(alpha = 0.85f))
                        .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(18.dp))
                        .clickable(onClick = onChooseChannels)
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                ) {
                    Text("Feeds", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextPrimary)
                }
                Spacer(modifier = Modifier.width(6.dp))
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(ApexColors.PrimaryCta)
                    .clickable(onClick = onWatch)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Rounded.PlayArrow, null, tint = ApexColors.OnPrimaryCta, modifier = Modifier.size(16.dp))
                Text("Watch Live", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = ApexColors.OnPrimaryCta)
            }
        }
        if (dotCount > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (i in 0 until dotCount) {
                    val active = i == activeDot
                    Box(
                        modifier = Modifier
                            .height(5.dp)
                            .width(if (active) 18.dp else 5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (active) ApexColors.PrimaryCta else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.32f))
                            .clickable { onSelectDot(i) }
                    )
                }
            }
        }
        }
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

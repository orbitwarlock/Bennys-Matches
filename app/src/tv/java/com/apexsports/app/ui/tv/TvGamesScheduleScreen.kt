package com.apexsports.app.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.League
import com.apexsports.app.ui.scores.ScoresViewModel
import com.apexsports.app.ui.theme.TabularTextStyles
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class SportFilterBucket(val label: String) {
    FAVORITES("Favorites"),
    LIVE("Live"),
    ALL("All"),
    SOCCER("Soccer"),
    FOOTBALL("Football"),
    BASKETBALL("Basketball"),
    BASEBALL("Baseball"),
    HOCKEY("Hockey"),
    FIGHT("Fight")
}

/**
 * Exact ScoreBoxTV "Today Games - Schedule" Screen (Video 2, 00:02 – 00:07):
 * - Left sport filter rail: Favorites, Live, All (white active pill!), Soccer, Football, Basketball, Baseball, Hockey, Fight
 * - Top header: "Today Games - Schedule" | Refresh games + clock
 * - Horizontal Date Selector Strip (purple active date tile!)
 * - League-grouped 3-column game cards with blue heart favorite icons, winner arrows & broadcaster footer
 * - Bottom summary line listing leagues with no games today
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TvGamesScheduleScreen(
    scoresViewModel: ScoresViewModel,
    initialFocusRequester: FocusRequester = remember { FocusRequester() },
    onOpenGame: (Game) -> Unit,
    onOpenLeague: (League) -> Unit,
    onBack: () -> Unit
) {
    val state by scoresViewModel.uiState.collectAsStateWithLifecycle()
    var sportFilter by remember { mutableStateOf(SportFilterBucket.ALL) }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        withFrameNanos { }
        runCatching { initialFocusRequester.requestFocus() }
    }

    BackHandler(onBack = onBack)

    val filteredGames = remember(state.games, sportFilter, state.favoriteTeamKeys) {
        when (sportFilter) {
            SportFilterBucket.ALL -> state.games
            SportFilterBucket.FAVORITES -> state.games.filter { it.hasFavoriteTeam(state.favoriteTeamKeys) }
            SportFilterBucket.LIVE -> state.games.filter { it.isLive }
            SportFilterBucket.SOCCER -> state.games.filter { it.league.isSoccer }
            SportFilterBucket.FOOTBALL -> state.games.filter { it.league == League.NFL || it.league == League.NCAAF }
            SportFilterBucket.BASKETBALL -> state.games.filter { it.league == League.NBA || it.league == League.WNBA || it.league == League.NCAAM || it.league == League.NCAAW }
            SportFilterBucket.BASEBALL -> state.games.filter { it.league == League.MLB }
            SportFilterBucket.HOCKEY -> state.games.filter { it.league == League.NHL }
            SportFilterBucket.FIGHT -> state.games.filter { it.league.isCombat }
        }
    }

    val grouped = remember(filteredGames) { filteredGames.groupBy { it.league } }
    val groupedRows = remember(grouped) { grouped.mapValues { (_, list) -> list.chunked(3) } }
    val emptyLeagues = remember(state.visibleLeagues, grouped) {
        state.visibleLeagues.filter { it != League.ALL && it != League.SOCCER_ALL && it !in grouped.keys }
    }

    Row(modifier = Modifier.fillMaxSize().background(TvTokens.Background)) {
        // Left Sport Filter Rail
        val railRequesters = remember { SportFilterBucket.entries.associateWith { FocusRequester() } }
        val dateListState = rememberLazyListState()
        val firstGridFocus = remember { FocusRequester() }
        LaunchedEffect(state.selectedDateIndex) {
            if (state.selectedDateIndex in state.dateOptions.indices) {
                runCatching { dateListState.scrollToItem(state.selectedDateIndex) }
            }
        }
        Column(
            modifier = Modifier
                .width(142.dp)
                .fillMaxHeight()
                .background(TvTokens.SurfaceContainerLowest)
                .focusGroup()
                .padding(horizontal = 10.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SportFilterBucket.entries.forEachIndexed { idx, bucket ->
                var focused by remember { mutableStateOf(false) }
                val active = sportFilter == bucket
                val bg = when {
                    focused -> TvTokens.FocusRing
                    active -> TvTokens.PrimaryContainer
                    else -> Color.Transparent
                }
                val fg = when {
                    focused -> TvTokens.FocusRingText
                    active -> TvTokens.OnPrimaryContainer
                    else -> TvTokens.OnSurfaceVariant
                }
                val prevReq = SportFilterBucket.entries.getOrNull(idx - 1)?.let { railRequesters[it] }
                val nextReq = SportFilterBucket.entries.getOrNull(idx + 1)?.let { railRequesters[it] }
                Text(
                    text = bucket.label,
                    fontSize = 13.sp,
                    fontWeight = if (active || focused) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = fg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .tvFocusScale(focused, 1.03f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(bg)
                        .border(
                            width = if (focused) 2.5.dp else 0.dp,
                            color = if (focused) TvTokens.FocusRing else Color.Transparent,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .focusRequester(railRequesters.getValue(bucket))
                        .then(if (bucket == SportFilterBucket.ALL) Modifier.focusRequester(initialFocusRequester) else Modifier)
                        .focusProperties {
                            up = prevReq ?: FocusRequester.Cancel
                            down = nextReq ?: FocusRequester.Cancel
                            val selectedVisible = dateListState.layoutInfo.visibleItemsInfo.any { it.index == state.selectedDateIndex }
                            if (selectedVisible) right = firstGridFocus
                        }
                        .tvFocusableClick(onClick = { sportFilter = bucket }, onFocusedChange = { focused = it })
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        // Main Schedule Area
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(TvTokens.Background)
                .padding(horizontal = 22.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = state.dateOptions.getOrNull(state.selectedDateIndex)?.label ?: "Today",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = TvTokens.OnSurface
                    )
                    Text("Games - Schedule", fontSize = 16.sp, color = TvTokens.OnSurfaceVariant)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvCornerPill("Refresh games", Icons.Rounded.Refresh) { scoresViewModel.refresh(showPullIndicator = true) }
                    TvClockPill(alpha = 1f)
                }
            }

            // Horizontal Date Selector Strip (purple active date tile!)
            LazyRow(state = dateListState, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(
                    items = state.dateOptions,
                    key = { _, opt -> "gsd_${opt.date.toEpochDay()}" },
                    contentType = { _, _ -> "date_tile" }
                ) { idx, opt ->
                    var focused by remember { mutableStateOf(false) }
                    val selected = state.selectedDateIndex == idx
                    val dayText = remember(opt.date) { opt.date.format(SB_GS_DAY_FMT) }
                    Column(
                        modifier = Modifier
                            .then(if (idx == state.selectedDateIndex) Modifier.focusRequester(firstGridFocus) else Modifier)
                            .tvFocusScale(focused, 1.05f)
                            .clip(RoundedCornerShape(TvTokens.RadiusMd))
                            .background(if (focused) TvTokens.FocusRing else if (selected) TvTokens.PrimaryContainer else TvTokens.SurfaceContainer)
                            .border(
                                width = if (focused) 2.5.dp else 1.dp,
                                color = if (focused) TvTokens.FocusRing else if (selected) TvTokens.Primary else TvTokens.OutlineVariant.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(TvTokens.RadiusMd)
                            )
                            .tvFocusableClick(onClick = { scoresViewModel.selectDate(idx) }, onFocusedChange = { focused = it })
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val dateFg = when {
                            focused -> TvTokens.FocusRingText
                            selected -> TvTokens.OnPrimaryContainer
                            else -> TvTokens.OnSurface
                        }
                        Text(opt.label, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = dateFg, maxLines = 1)
                        Text(
                            text = dayText,
                            style = TabularTextStyles.clock,
                            fontSize = 10.sp,
                            color = dateFg.copy(alpha = 0.78f)
                        )
                    }
                }
            }

            // League-grouped 3-col cards
            val scheduleListState = rememberLazyListState()
            LaunchedEffect(sportFilter, state.selectedDateIndex) { scheduleListState.scrollToItem(0) }
            LazyColumn(
                state = scheduleListState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 22.dp)
            ) {
                grouped.forEach { (league, lgGames) ->
                    item(key = "gsh_${league.id}", contentType = "league_hdr") {
                        var hf by remember { mutableStateOf(false) }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .border(if (hf) 1.5.dp else 0.dp, if (hf) TvTokens.FocusRing else Color.Transparent, RoundedCornerShape(8.dp))
                                .tvFocusableClick(onClick = { onOpenLeague(league) }, onFocusedChange = { hf = it })
                                .padding(horizontal = 4.dp, vertical = 3.dp)
                        ) {
                            TvSmallLogo(league.cdnLogoUrl, size = 20.dp, fallbackLabel = league.label)
                            Text(league.label, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                            Text("${league.fullName} • ${lgGames.size} games", fontSize = 12.sp, color = TvTokens.OnSurfaceVariant)
                        }
                    }
                    itemsIndexed(
                        items = groupedRows[league].orEmpty(),
                        key = { _, r -> "gsr_${league.id}_${r.first().compositeKey}" },
                        contentType = { _, _ -> "schedule_row" }
                    ) { _, row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            for (k in 0 until 3) {
                                val g = row.getOrNull(k)
                                if (g != null) {
                                    ScoreBoxScheduleCard(
                                        game = g,
                                        isFav = g.hasFavoriteTeam(state.favoriteTeamKeys),
                                        modifier = Modifier.weight(1f),
                                        onClick = { onOpenGame(g) }
                                    )
                                } else Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }

                if (emptyLeagues.isNotEmpty()) {
                    item(key = "gs_empty_lgs") {
                        Text(
                            text = "No games today — ${emptyLeagues.take(6).joinToString(", ") { it.label }}${if (emptyLeagues.size > 6) " +${emptyLeagues.size - 6} more" else ""}",
                            fontSize = 11.5.sp,
                            color = TvTokens.Outline,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScoreBoxScheduleCard(
    game: Game,
    isFav: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember(game.compositeKey) { mutableStateOf(false) }
    val (awayWon, homeWon, statusText) = remember(game.compositeKey, game.isLive, game.isFinal, game.shortDetail, game.startTimeIso, game.awayTeam.score, game.homeTeam.score) {
        val aS = game.awayTeam.score.toIntOrNull() ?: 0
        val hS = game.homeTeam.score.toIntOrNull() ?: 0
        val st = when {
            game.isLive -> "● ${game.shortDetail.ifBlank { "Live" }}"
            game.isFinal -> "Final"
            else -> game.formattedLocalStartTime()
        }
        Triple(game.isFinal && aS > hS, game.isFinal && hS > aS, st)
    }
    Column(
        modifier = modifier
            .tvFocusScale(focused, 1.035f)
            .clip(RoundedCornerShape(TvTokens.RadiusMd))
            .background(if (focused) TvTokens.SurfaceContainerHighest else TvTokens.SurfaceContainer)
            .border(
                width = if (focused) 3.dp else 1.dp,
                color = if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(TvTokens.RadiusMd)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = statusText,
            style = TabularTextStyles.clock,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (game.isLive) TvTokens.Live else TvTokens.OnSurfaceVariant
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TvSmallLogo(game.awayTeam.logoUrl, size = 18.dp, fallbackLabel = game.awayTeam.abbreviation)
            Spacer(Modifier.width(7.dp))
            Text(game.awayTeam.shortDisplayName, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (isFav) Icon(Icons.Rounded.Favorite, null, tint = TvTokens.Primary, modifier = Modifier.size(11.dp).padding(end = 3.dp))
            if (!game.isUpcoming) Text("${game.awayTeam.score}${if (awayWon) " ◂" else ""}", style = TabularTextStyles.scoreLarge, fontSize = 13.5.sp, color = TvTokens.OnSurface)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TvSmallLogo(game.homeTeam.logoUrl, size = 18.dp, fallbackLabel = game.homeTeam.abbreviation)
            Spacer(Modifier.width(7.dp))
            Text(game.homeTeam.shortDisplayName, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (!game.isUpcoming) Text("${game.homeTeam.score}${if (homeWon) " ◂" else ""}", style = TabularTextStyles.scoreLarge, fontSize = 13.5.sp, color = TvTokens.OnSurface)
        }
        Text(
            text = game.broadcasts.firstOrNull().orEmpty().ifBlank { game.league.label },
            fontSize = 10.sp,
            color = TvTokens.OnSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private val SB_GS_CLOCK_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")
private val SB_GS_DAY_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d")

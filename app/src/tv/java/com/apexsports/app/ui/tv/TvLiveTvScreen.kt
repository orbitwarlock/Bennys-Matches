package com.apexsports.app.ui.tv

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexsports.app.data.local.MatchdayDatabase
import com.apexsports.app.domain.model.CategorySortMode
import com.apexsports.app.domain.model.EpgProgram
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.ui.channels.ChannelsUiState
import com.apexsports.app.ui.channels.ChannelsViewModel
import com.apexsports.app.ui.theme.ApexColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Clean-sheet Android TV Visual Sports Channel Wall:
 * - Network Quick-Jump strip (All, Favorites, PPV, ESPN, TNT, FOX, CBS, NBC, DAZN)
 * - Visible Playlist selector pills + toggleable Categories & Search (zero accidental keyboard!)
 * - 2-column chunked live channel cards with EPG progress bars & quality badges
 * - Right floating Schedule Preview Rail showing On Now, Up Next & Later for the focused channel
 *
 * Paginated and zero-blur for locked 60fps on Onn 4K / 2 GB RAM TV boxes.
 */
@Composable
fun TvLiveTvScreen(
    viewModel: ChannelsViewModel,
    database: MatchdayDatabase? = null,
    onWatchChannel: (IptvChannel, List<IptvChannel>, String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val channelsListState = rememberLazyListState()
    var showCategories by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var focusedChannel by remember { mutableStateOf<IptvChannel?>(null) }
    var schedulePrograms by remember { mutableStateOf<List<EpgProgram>>(emptyList()) }
    var activeQuickJump by remember { mutableStateOf("All") }

    // Keep scrolling snappy & reset to top on category/playlist switch
    LaunchedEffect(state.selectedCategory, state.selectedPlaylistId) {
        channelsListState.scrollToItem(0)
    }

    // Load upcoming schedule (On Now / Up Next / Later) strictly for the single focused channel on IO
    LaunchedEffect(focusedChannel?.id, focusedChannel?.tvgId) {
        val ch = focusedChannel
        val tvg = ch?.tvgId?.lowercase()?.takeIf { it.isNotBlank() }
        if (tvg == null || database == null) {
            schedulePrograms = emptyList()
        } else {
            schedulePrograms = withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                runCatching {
                    database.getProgramsForTvgIds(setOf(tvg), now, now + 6 * 3600_000L)
                        .sortedBy { it.startEpochMillis }
                        .take(3)
                }.getOrDefault(emptyList())
            }
        }
    }

    val previewChannel = focusedChannel ?: state.visibleChannels.firstOrNull()
    val quickJumpPills = remember(state.ppvDiscoveryEnabled, state.ppvCount) {
        buildList {
            add("All")
            add("★ Favorites")
            if (state.ppvDiscoveryEnabled && state.ppvCount > 0) add("PPV")
            add("ESPN")
            add("TNT")
            add("FOX")
            add("CBS")
            add("NBC")
            add("DAZN")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Row 1: Network Quick-Jump pills + Playlist pills + Categories/Search toggles
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                items(quickJumpPills, key = { "qj_$it" }) { pill ->
                    val active = activeQuickJump == pill
                    TvWallChip(label = pill, selected = active) {
                        activeQuickJump = pill
                        when (pill) {
                            "All" -> {
                                viewModel.updateSearch("")
                                viewModel.selectCategory(ChannelsUiState.CATEGORY_ALL)
                            }
                            "★ Favorites" -> {
                                viewModel.updateSearch("")
                                viewModel.selectCategory(ChannelsUiState.CATEGORY_FAVORITES)
                            }
                            "PPV" -> {
                                viewModel.updateSearch("")
                                viewModel.selectCategory(ChannelsUiState.CATEGORY_PPV)
                            }
                            else -> {
                                viewModel.selectCategory(ChannelsUiState.CATEGORY_ALL)
                                viewModel.updateSearch(pill)
                            }
                        }
                    }
                }
            }

            TvWallChip(label = if (showCategories) "Hide Categories" else "Categories", selected = showCategories) {
                showCategories = !showCategories
            }
            var sFocused by remember { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (sFocused || showSearch) Color.White else ApexColors.CardSurface.copy(alpha = 0.72f))
                    .border(1.dp, if (sFocused) Color.White else ApexColors.HairlineBorder, CircleShape)
                    .tvFocusableClick(
                        onClick = {
                            showSearch = !showSearch
                            if (!showSearch) {
                                viewModel.updateSearch("")
                                activeQuickJump = "All"
                            }
                        },
                        onFocusedChange = { sFocused = it }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                    contentDescription = "Search channels",
                    tint = if (sFocused || showSearch) Color.Black else ApexColors.TextPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Row 2: Visible Playlist Switcher + Channel Count
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TvWallChip(
                label = "All Playlists",
                selected = state.selectedPlaylistId == ChannelsUiState.PLAYLIST_ALL,
                accent = true
            ) { viewModel.selectPlaylist(ChannelsUiState.PLAYLIST_ALL) }
            state.enabledPlaylists.forEach { pl ->
                TvWallChip(
                    label = pl.name,
                    selected = state.selectedPlaylistId == pl.id,
                    accent = true
                ) { viewModel.selectPlaylist(pl.id) }
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "${state.filteredChannels.size} channels",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = ApexColors.TextSecondary
            )
        }

        // Optional Search bar (never pops keyboard automatically!)
        if (showSearch) {
            val focusManager = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            val sReq = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { sReq.requestFocus() } }
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = {
                    activeQuickJump = if (it.isBlank()) "All" else ""
                    viewModel.updateSearch(it)
                },
                placeholder = { Text("Search channels across enabled playlists…", color = ApexColors.TextTertiary, fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = ApexColors.TextSecondary, modifier = Modifier.size(16.dp)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    keyboard?.hide()
                    focusManager.moveFocus(FocusDirection.Down)
                }),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.White,
                    unfocusedBorderColor = ApexColors.HairlineBorder,
                    focusedTextColor = ApexColors.TextPrimary,
                    unfocusedTextColor = ApexColors.TextPrimary,
                    focusedContainerColor = ApexColors.CardSurface.copy(alpha = 0.85f),
                    unfocusedContainerColor = ApexColors.CardSurface.copy(alpha = 0.65f)
                ),
                modifier = Modifier.fillMaxWidth().focusRequester(sReq).tvTextFieldDpadEscape()
            )
        }

        // Main Split Area: [Optional Categories] | [2-col Visual Channel Wall] | [Schedule Preview Rail]
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (showCategories) {
                Column(
                    modifier = Modifier
                        .width(210.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(18.dp))
                        .background(ApexColors.TrueBlack.copy(alpha = 0.56f))
                        .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(18.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        CategorySortMode.entries.forEach { mode ->
                            TvWallChip(
                                label = if (mode == CategorySortMode.PLAYLIST_DEFAULT) "Default" else "A–Z",
                                selected = state.categorySortMode == mode,
                                modifier = Modifier.weight(1f)
                            ) { viewModel.setCategorySortMode(mode) }
                        }
                    }
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        item(key = "cat_all") {
                            TvCatRow("All Channels", state.categoriesForActivePlaylist.sumOf { it.channelCount }, state.selectedCategory == ChannelsUiState.CATEGORY_ALL) {
                                activeQuickJump = "All"
                                viewModel.selectCategory(ChannelsUiState.CATEGORY_ALL)
                            }
                        }
                        item(key = "cat_fav") {
                            TvCatRow("★ Favorites", state.favoriteIds.size, state.selectedCategory == ChannelsUiState.CATEGORY_FAVORITES) {
                                activeQuickJump = "★ Favorites"
                                viewModel.selectCategory(ChannelsUiState.CATEGORY_FAVORITES)
                            }
                        }
                        itemsIndexed(state.categoriesForActivePlaylist, key = { idx, c -> "cat_${c.id}_$idx" }) { _, cat ->
                            TvCatRow(cat.name, cat.channelCount, state.selectedCategory == cat.name) {
                                activeQuickJump = ""
                                viewModel.selectCategory(cat.name)
                            }
                        }
                    }
                }
            }

            // Center: 2-Column Visual Sports Channel Wall
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                if (state.visibleChannels.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (state.allChannelsCount == 0) "No playlist connected. Go to Settings → Sources & QR Sync."
                            else "No channels match this filter.",
                            color = ApexColors.TextSecondary,
                            fontSize = 14.sp
                        )
                    }
                } else {
                    LazyColumn(
                        state = channelsListState,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        itemsIndexed(
                            items = state.visibleChannels.chunked(2),
                            key = { idx, row -> "wrow_${row.first().id}_$idx" }
                        ) { _, rowChannels ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                for (i in 0 until 2) {
                                    val ch = rowChannels.getOrNull(i)
                                    if (ch != null) {
                                        val nowProg = ch.tvgId?.lowercase()?.let { state.currentProgramsByTvgId[it] }
                                        TvWallChannelCard(
                                            channel = ch,
                                            nowProgram = nowProg,
                                            modifier = Modifier.weight(1f),
                                            onFocused = { focusedChannel = ch },
                                            onClick = { onWatchChannel(ch, state.visibleChannels, ch.groupTitle) }
                                        )
                                    } else {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                        if (state.hasMore) {
                            item(key = "tv_load_more") {
                                var f by remember { mutableStateOf(false) }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (f) Color.White else ApexColors.CardSurface.copy(alpha = 0.72f))
                                        .tvFocusableClick(onClick = { viewModel.loadMore() }, onFocusedChange = { f = it })
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Load more channels (${state.filteredChannels.size - state.visibleChannels.size} remaining)",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = if (f) Color.Black else ApexColors.TextPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Right: Floating Schedule Preview Rail (On Now / Up Next / Later)
            if (previewChannel != null) {
                val nowProg = previewChannel.tvgId?.lowercase()?.let { state.currentProgramsByTvgId[it] }
                Column(
                    modifier = Modifier
                        .width(276.dp)
                        .fillMaxHeight()
                        .padding(bottom = 18.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(ApexColors.TrueBlack.copy(alpha = 0.62f))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "SCHEDULE PREVIEW",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.2.sp,
                        color = ApexColors.TextSecondary
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvSmallLogo(previewChannel.logoUrl, size = 36.dp, fallbackLabel = previewChannel.name)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(previewChannel.name, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = ApexColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOfNotNull(previewChannel.playlistName.takeIf { it.isNotBlank() }, previewChannel.groupTitle).joinToString(" • "),
                                fontSize = 11.sp,
                                color = ApexColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // On Now
                    TvScheduleSlot(
                        badge = "ON NOW",
                        badgeColor = Color(0xFF4ADE80),
                        title = nowProg?.title ?: "Live Broadcast",
                        time = nowProg?.let { formatProgRange(it) } ?: "No guide data synced"
                    )
                    // Up Next / Later from SQLite EPG
                    val upcoming = schedulePrograms.filter { it.startEpochMillis > (nowProg?.startEpochMillis ?: 0L) }.take(2)
                    if (upcoming.isNotEmpty()) {
                        upcoming.forEachIndexed { idx, p ->
                            TvScheduleSlot(
                                badge = if (idx == 0) "UP NEXT" else "LATER",
                                badgeColor = ApexColors.TextSecondary,
                                title = p.title,
                                time = formatProgRange(p)
                            )
                        }
                    } else {
                        TvScheduleSlot(
                            badge = "UP NEXT",
                            badgeColor = ApexColors.TextSecondary,
                            title = "Live programming continues",
                            time = "Sync XMLTV for full schedule"
                        )
                    }

                    Spacer(Modifier.weight(1f))

                    var watchFocused by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(if (watchFocused) Color.White else ApexColors.PrimaryCta)
                            .tvFocusableClick(
                                onClick = { onWatchChannel(previewChannel, state.visibleChannels, previewChannel.groupTitle) },
                                onFocusedChange = { watchFocused = it }
                            )
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Watch Channel", fontSize = 12.5.sp, fontWeight = FontWeight.Black, color = Color.Black)
                    }
                }
            }
        }
    }
}

@Composable
private fun TvWallChannelCard(
    channel: IptvChannel,
    nowProgram: EpgProgram?,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val epgProgress = remember(nowProgram) {
        nowProgram?.let { p ->
            val dur = (p.endEpochMillis - p.startEpochMillis).coerceAtLeast(1L)
            val elapsed = (System.currentTimeMillis() - p.startEpochMillis).coerceIn(0L, dur)
            (elapsed.toFloat() / dur.toFloat()).coerceIn(0.04f, 1f)
        }
    }
    val qualityBadge = remember(channel.name) {
        val up = channel.name.uppercase()
        when {
            "4K" in up || "UHD" in up -> "4K"
            "FHD" in up || "1080" in up || "60FPS" in up -> "FHD"
            "HD" in up || "720" in up -> "HD"
            else -> null
        }
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (focused) Color.White else ApexColors.CardSurface.copy(alpha = 0.72f))
            .border(
                width = if (focused) 2.5.dp else 1.dp,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(16.dp)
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
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TvSmallLogo(channel.logoUrl, size = 30.dp, fallbackLabel = channel.name)
            Text(
                text = channel.name,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (focused) Color.Black else ApexColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (qualityBadge != null) {
                Text(
                    text = qualityBadge,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    color = if (focused) Color.White else ApexColors.PrimaryCta,
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (focused) Color.Black else Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = nowProgram?.title ?: channel.groupTitle,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (focused) Color.Black.copy(alpha = 0.85f) else ApexColors.TextPrimary.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (nowProgram != null) "${channel.playlistName} • ${formatProgRange(nowProgram)}"
                else channel.playlistName.ifBlank { "Live TV" },
                fontSize = 10.sp,
                color = if (focused) Color.Black.copy(alpha = 0.62f) else ApexColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (focused) Color.Black.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.14f))
        ) {
            if (epgProgress != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(epgProgress)
                        .height(3.5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (focused) Color.Black else ApexColors.PrimaryCta)
                )
            }
        }
    }
}

@Composable
private fun TvScheduleSlot(badge: String, badgeColor: Color, title: String, time: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(0.75.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(badge, fontSize = 9.sp, fontWeight = FontWeight.Black, color = badgeColor)
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(time, fontSize = 10.sp, color = ApexColors.TextSecondary)
    }
}

@Composable
private fun TvWallChip(
    label: String,
    selected: Boolean,
    accent: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> ApexColors.PrimaryCta
        selected && accent -> ApexColors.PrimaryCta.copy(alpha = 0.9f)
        selected -> Color.White
        else -> ApexColors.CardSurface.copy(alpha = 0.72f)
    }
    val fg = when {
        focused || selected -> Color(0xFF0A141C)
        else -> ApexColors.TextPrimary
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.12f),
                shape = RoundedCornerShape(18.dp)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected || focused) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
private fun TvCatRow(name: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (focused || selected) Color.White else Color.Transparent)
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = name,
            fontSize = 11.5.sp,
            fontWeight = if (selected || focused) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = if (focused || selected) Color.Black else ApexColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "$count",
            fontSize = 10.sp,
            color = if (focused || selected) Color.Black.copy(alpha = 0.65f) else ApexColors.TextSecondary
        )
    }
}

private fun formatProgRange(p: EpgProgram): String {
    val s = Instant.ofEpochMilli(p.startEpochMillis).atZone(ZoneId.systemDefault()).format(TV_EPG_FMT)
    val e = Instant.ofEpochMilli(p.endEpochMillis).atZone(ZoneId.systemDefault()).format(TV_EPG_FMT)
    return "$s – $e"
}

private val TV_EPG_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexsports.app.domain.model.CategorySortMode
import com.apexsports.app.domain.model.EpgProgram
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.ui.channels.ChannelsUiState
import com.apexsports.app.ui.channels.ChannelsViewModel
import com.apexsports.app.ui.theme.ApexColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Exact 3-column Android TV Live TV browser matching reference screenshot #1:
 * [Sidebar (rendered by parent)] | [Playlist + Search + Categories] | [Numbered Channels + Live EPG]
 *
 * Paginated and zero-blur for locked 60fps on Onn 4K / 2 GB RAM TV boxes.
 */
@Composable
fun TvLiveTvScreen(
    viewModel: ChannelsViewModel,
    onWatchChannel: (IptvChannel, List<IptvChannel>, String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val channelsListState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    // Always jump back to the very top of the channel list when picking a new category or playlist!
    LaunchedEffect(state.selectedCategory, state.selectedPlaylistId) {
        channelsListState.scrollToItem(0)
    }

    val playlistChoices = remember(state.enabledPlaylists) {
        listOf(ChannelsUiState.PLAYLIST_ALL to "All Playlists") +
            state.enabledPlaylists.map { it.id to it.name }
    }
    val cyclePlaylist: () -> Unit = {
        if (playlistChoices.size > 1) {
            val idx = playlistChoices.indexOfFirst { it.first == state.selectedPlaylistId }.coerceAtLeast(0)
            val next = playlistChoices[(idx + 1) % playlistChoices.size].first
            viewModel.selectPlaylist(next)
        }
    }

    Row(modifier = Modifier.fillMaxSize()) {
        // Column 2: Playlist selector + Search + Categories list (248.dp)
        Column(
            modifier = Modifier
                .width(248.dp)
                .fillMaxHeight()
                .background(ApexColors.TrueBlack.copy(alpha = 0.28f))
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Playlist cycler button (cycles across connected playlists on D-pad OK)
            var plFocused by remember { mutableStateOf(false) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (plFocused) ApexColors.TextPrimary else ApexColors.TrueBlack.copy(alpha = 0.72f))
                    .border(1.dp, if (plFocused) ApexColors.TextPrimary else ApexColors.HairlineBorder, RoundedCornerShape(10.dp))
                    .tvFocusableClick(onClick = cyclePlaylist, onFocusedChange = { plFocused = it })
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = state.activePlaylistName,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (plFocused) ApexColors.TrueBlack else ApexColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Switch playlist",
                    tint = if (plFocused) ApexColors.TrueBlack else ApexColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            // Compact Search box
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::updateSearch,
                placeholder = { Text("Search channels", color = ApexColors.TextTertiary, fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = ApexColors.TextSecondary, modifier = Modifier.size(16.dp)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    keyboard?.hide()
                    focusManager.moveFocus(FocusDirection.Down)
                }),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ApexColors.TextPrimary,
                    unfocusedBorderColor = ApexColors.HairlineBorder.copy(alpha = 0.6f),
                    focusedTextColor = ApexColors.TextPrimary,
                    unfocusedTextColor = ApexColors.TextPrimary,
                    focusedContainerColor = ApexColors.CardSurface.copy(alpha = 0.6f),
                    unfocusedContainerColor = ApexColors.CardSurface.copy(alpha = 0.45f)
                ),
                modifier = Modifier.fillMaxWidth().tvTextFieldDpadEscape()
            )

            // Sort toggle: Playlist Default | A-Z
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CategorySortMode.entries.forEach { mode ->
                    var sortFocused by remember { mutableStateOf(false) }
                    val active = state.categorySortMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                when {
                                    sortFocused -> ApexColors.TextPrimary
                                    active -> ApexColors.SecondarySurface
                                    else -> ApexColors.CardSurface.copy(alpha = 0.45f)
                                }
                            )
                            .tvFocusableClick(
                                onClick = { viewModel.setCategorySortMode(mode) },
                                onFocusedChange = { sortFocused = it }
                            )
                            .padding(vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (mode == CategorySortMode.PLAYLIST_DEFAULT) "Default" else "A–Z",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (sortFocused) ApexColors.TrueBlack else ApexColors.TextPrimary
                        )
                    }
                }
            }

            // Categories vertical list
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                item(key = "tv_cat_all") {
                    TvCategoryItem(
                        name = "All Channels",
                        count = state.categoriesForActivePlaylist.sumOf { it.channelCount },
                        selected = state.selectedCategory == ChannelsUiState.CATEGORY_ALL,
                        onClick = { viewModel.selectCategory(ChannelsUiState.CATEGORY_ALL) }
                    )
                }
                item(key = "tv_cat_fav") {
                    TvCategoryItem(
                        name = "★ Favorites",
                        count = state.favoriteIds.size,
                        selected = state.selectedCategory == ChannelsUiState.CATEGORY_FAVORITES,
                        onClick = { viewModel.selectCategory(ChannelsUiState.CATEGORY_FAVORITES) }
                    )
                }
                if (state.ppvDiscoveryEnabled && state.ppvCount > 0) {
                    item(key = "tv_cat_ppv") {
                        TvCategoryItem(
                            name = "PPV",
                            count = state.ppvCount,
                            selected = state.selectedCategory == ChannelsUiState.CATEGORY_PPV,
                            onClick = { viewModel.selectCategory(ChannelsUiState.CATEGORY_PPV) }
                        )
                    }
                }
                itemsIndexed(
                    items = state.categoriesForActivePlaylist,
                    key = { idx, cat -> "tvcat_${cat.name}_$idx" }
                ) { _, cat ->
                    TvCategoryItem(
                        name = cat.name,
                        count = cat.channelCount,
                        selected = state.selectedCategory == cat.name,
                        onClick = { viewModel.selectCategory(cat.name) }
                    )
                }
            }
        }

        // Column 3: Numbered channel list with inline live EPG
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            val heading = when (state.selectedCategory) {
                ChannelsUiState.CATEGORY_ALL -> "All Channels"
                ChannelsUiState.CATEGORY_FAVORITES -> "Favorites"
                ChannelsUiState.CATEGORY_PPV -> "PPV"
                else -> state.selectedCategory
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = heading,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = ApexColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${state.filteredChannels.size} channels",
                    fontSize = 12.sp,
                    color = ApexColors.TextSecondary
                )
            }

            if (state.visibleChannels.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (state.allChannelsCount == 0) "No playlist connected. Go to Settings → Profile & IPTV Account."
                        else "No channels match this filter.",
                        color = ApexColors.TextSecondary,
                        fontSize = 14.sp
                    )
                }
            } else {
                LazyColumn(
                    state = channelsListState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 20.dp)
                ) {
                    itemsIndexed(
                        items = state.visibleChannels,
                        key = { idx, ch -> "tvch_${ch.id}_$idx" }
                    ) { index, channel ->
                        val nowProg = channel.tvgId?.lowercase()?.let { state.currentProgramsByTvgId[it] }
                        TvChannelRow(
                            number = index + 1,
                            channel = channel,
                            nowProgram = nowProg,
                            onClick = { onWatchChannel(channel, state.visibleChannels, heading) }
                        )
                    }
                    if (state.hasMore) {
                        item(key = "tv_load_more") {
                            var f by remember { mutableStateOf(false) }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (f) ApexColors.TextPrimary else ApexColors.CardSurface.copy(alpha = 0.65f))
                                    .tvFocusableClick(onClick = { viewModel.loadMore() }, onFocusedChange = { f = it })
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Load more channels (${state.filteredChannels.size - state.visibleChannels.size} remaining)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = if (f) ApexColors.TrueBlack else ApexColors.TextPrimary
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
private fun TvCategoryItem(
    name: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused || selected -> ApexColors.TextPrimary
        else -> ApexColors.CardSurface.copy(alpha = 0.56f)
    }
    val fg = if (focused || selected) ApexColors.TrueBlack else ApexColors.TextPrimary
    val sub = if (focused || selected) ApexColors.TrueBlack.copy(alpha = 0.72f) else ApexColors.TextSecondary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) ApexColors.AccentBlue else Color.Transparent,
                shape = RoundedCornerShape(10.dp)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = name,
            fontSize = 13.sp,
            fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = "$count", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = sub)
    }
}

@Composable
private fun TvChannelRow(
    number: Int,
    channel: IptvChannel,
    nowProgram: EpgProgram?,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = if (focused) ApexColors.CardSurface.copy(alpha = 0.96f) else ApexColors.CardSurface.copy(alpha = 0.72f)
    val primary = ApexColors.TextPrimary
    val secondary = ApexColors.TextSecondary

    val subtitle = remember(nowProgram, channel.playlistName, channel.groupTitle) {
        if (nowProgram != null) {
            val s = Instant.ofEpochMilli(nowProgram.startEpochMillis).atZone(ZoneId.systemDefault()).format(TV_EPG_FMT)
            val e = Instant.ofEpochMilli(nowProgram.endEpochMillis).atZone(ZoneId.systemDefault()).format(TV_EPG_FMT)
            "${nowProgram.title} • $s – $e"
        } else {
            listOfNotNull(
                channel.playlistName.takeIf { it.isNotBlank() },
                channel.groupTitle
            ).joinToString(" • ")
        }
    }
    val epgProgress = remember(nowProgram) {
        nowProgram?.let { p ->
            val dur = (p.endEpochMillis - p.startEpochMillis).coerceAtLeast(1L)
            val elapsed = (System.currentTimeMillis() - p.startEpochMillis).coerceIn(0L, dur)
            (elapsed.toFloat() / dur.toFloat()).coerceIn(0.03f, 1f)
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

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(
                width = if (focused) 2.5.dp else 1.dp,
                color = if (focused) Color.White else ApexColors.HairlineBorder.copy(alpha = 0.65f),
                shape = RoundedCornerShape(14.dp)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = number.toString().padStart(2, '0'),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (focused) Color.White else secondary,
            modifier = Modifier.width(26.dp)
        )
        TvSmallLogo(logoUrl = channel.logoUrl, size = 34.dp, fallbackLabel = channel.name)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = channel.name,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 11.5.sp,
                color = if (nowProgram != null) ApexColors.TextPrimary.copy(alpha = 0.8f) else secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (epgProgress != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(ApexColors.SecondarySurface)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(epgProgress)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(ApexColors.PrimaryCta)
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (channel.playlistName.isNotBlank()) {
                Text(
                    text = channel.playlistName.take(10),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ApexColors.TextSecondary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(ApexColors.SecondarySurface.copy(alpha = 0.7f))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                )
            }
            qualityBadge?.let { q ->
                Text(
                    text = q,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (q == "4K") ApexColors.PrimaryCta else ApexColors.TextPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .border(
                            0.8.dp,
                            if (q == "4K") ApexColors.PrimaryCta.copy(alpha = 0.7f) else ApexColors.HairlineBorder,
                            RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
    }
}

private val TV_EPG_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

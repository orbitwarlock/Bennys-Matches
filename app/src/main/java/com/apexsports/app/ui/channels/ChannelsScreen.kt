package com.apexsports.app.ui.channels

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import com.apexsports.app.domain.matcher.BroadcastMatcher
import com.apexsports.app.domain.model.CategorySortMode
import com.apexsports.app.domain.model.EpgProgram
import com.apexsports.app.domain.model.IptvCategory
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.ui.components.BennysBrandIcon
import com.apexsports.app.ui.theme.ApexColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelsScreen(
    viewModel: ChannelsViewModel,
    onWatchChannel: (IptvChannel, List<IptvChannel>, String) -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showCategorySheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ApexColors.TrueBlack)
    ) {
        // Header (clean — Guide removed, Categories moved under search bar!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BennysBrandIcon(size = 32.dp)
                    Text(text = "Channels", style = MaterialTheme.typography.displayLarge)
                }
                if (state.allChannelsCount > 0) {
                    val catName = when (state.selectedCategory) {
                        ChannelsUiState.CATEGORY_ALL -> "All Categories"
                        ChannelsUiState.CATEGORY_FAVORITES -> "Favorites"
                        ChannelsUiState.CATEGORY_PPV -> "PPV"
                        else -> state.selectedCategory
                    }
                    Text(
                        text = "${state.filteredChannels.size} channels • ${state.activePlaylistName} • $catName",
                        style = MaterialTheme.typography.labelSmall,
                        color = ApexColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (state.allChannelsCount == 0) {
            EmptyChannelsState(onNavigateToSettings = onNavigateToSettings)
            return@Column
        }

        // Playlist Switcher Bar (prominent whenever 1+ playlists loaded!)
        if (state.enabledPlaylists.size > 1) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "pl_all") {
                    PlaylistPill(
                        label = "All Playlists",
                        count = state.allChannelsCount,
                        selected = state.selectedPlaylistId == ChannelsUiState.PLAYLIST_ALL,
                        onClick = { viewModel.selectPlaylist(ChannelsUiState.PLAYLIST_ALL) }
                    )
                }
                items(state.enabledPlaylists, key = { "pl_${it.id}" }) { playlist ->
                    PlaylistPill(
                        label = playlist.name,
                        count = playlist.channelCount,
                        selected = state.selectedPlaylistId == playlist.id,
                        onClick = { viewModel.selectPlaylist(playlist.id) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        // Search input
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = viewModel::updateSearch,
            placeholder = {
                Text("Search ${state.activePlaylistName}...", color = ApexColors.TextTertiary)
            },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = ApexColors.TextSecondary) },
            trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { viewModel.updateSearch("") }) {
                        Icon(Icons.Rounded.Close, "Clear search", tint = ApexColors.TextSecondary)
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ApexColors.TertiarySurface,
                unfocusedBorderColor = ApexColors.HairlineBorder,
                focusedContainerColor = ApexColors.CardSurface,
                unfocusedContainerColor = ApexColors.CardSurface,
                cursorColor = ApexColors.TextPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(6.dp))

        // Quick-jump sports network pills right under search
        val quickNets = remember { listOf("ESPN", "TNT", "FOX", "CBS", "NBC", "DAZN", "PPV") }
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(quickNets.size, key = { "qn_${quickNets[it]}" }) { idx ->
                val net = quickNets[idx]
                val active = state.searchQuery.equals(net, ignoreCase = true)
                Text(
                    text = net,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (active) ApexColors.OnPrimaryCta else ApexColors.TextPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (active) ApexColors.PrimaryCta else ApexColors.CardSurface)
                        .border(1.dp, if (active) ApexColors.PrimaryCta else ApexColors.HairlineBorder, RoundedCornerShape(14.dp))
                        .clickable {
                            viewModel.updateSearch(if (active) "" else net)
                        }
                        .padding(horizontal = 11.dp, vertical = 5.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Quick Categories button pinned right next to the scrolling category chips under search!
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(ApexColors.SecondarySurface)
                    .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(20.dp))
                    .clickable { showCategorySheet = true }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(Icons.Rounded.Category, null, tint = ApexColors.TextPrimary, modifier = Modifier.size(14.dp))
                Text(
                    text = "Categories (${state.categoriesForActivePlaylist.size})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = ApexColors.TextPrimary
                )
            }

            LazyRow(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(end = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "cat_all") {
                    CategoryFilterChip(
                        label = "All",
                        selected = state.selectedCategory == ChannelsUiState.CATEGORY_ALL,
                        onClick = { viewModel.selectCategory(ChannelsUiState.CATEGORY_ALL) }
                    )
                }
                item(key = "cat_fav") {
                    CategoryFilterChip(
                        label = "★ Favorites (${state.favoriteIds.size})",
                        selected = state.selectedCategory == ChannelsUiState.CATEGORY_FAVORITES,
                        onClick = { viewModel.selectCategory(ChannelsUiState.CATEGORY_FAVORITES) }
                    )
                }
                if (state.ppvDiscoveryEnabled && state.ppvCount > 0) {
                    item(key = "cat_ppv") {
                        CategoryFilterChip(
                            label = "PPV (${state.ppvCount})",
                            selected = state.selectedCategory == ChannelsUiState.CATEGORY_PPV,
                            onClick = { viewModel.selectCategory(ChannelsUiState.CATEGORY_PPV) }
                        )
                    }
                }
                itemsIndexed(
                    items = state.categoriesForActivePlaylist,
                    key = { idx, cat -> "quick_cat_${cat.name}_$idx" }
                ) { _, cat ->
                    CategoryFilterChip(
                        label = "${cat.name} (${cat.channelCount})",
                        selected = state.selectedCategory == cat.name,
                        onClick = { viewModel.selectCategory(cat.name) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Channel list (paginated cleanly for 60,000+ channels!)
        if (state.visibleChannels.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (state.selectedCategory == ChannelsUiState.CATEGORY_FAVORITES) {
                        "No favorite channels yet. Tap the star icon on any channel."
                    } else {
                        "No channels match your current filter."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = ApexColors.TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 32.dp)
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(
                    items = state.visibleChannels,
                    key = { idx, ch -> "ch_${ch.id}_$idx" }
                ) { _, channel ->
                    val nowProg = channel.tvgId?.lowercase()?.let { state.currentProgramsByTvgId[it] }
                    ChannelListRow(
                        channel = channel,
                        nowProgram = nowProg,
                        isFavorite = channel.id in state.favoriteIds,
                        onToggleFavorite = { viewModel.toggleFavorite(channel.id) },
                        onClick = {
                            val label = when (state.selectedCategory) {
                                ChannelsUiState.CATEGORY_ALL -> state.activePlaylistName
                                ChannelsUiState.CATEGORY_FAVORITES -> "Favorites"
                                ChannelsUiState.CATEGORY_PPV -> "PPV"
                                else -> state.selectedCategory
                            }
                            onWatchChannel(channel, state.visibleChannels, label)
                        }
                    )
                }

                if (state.hasMore) {
                    item(key = "load_more") {
                        OutlinedButton(
                            onClick = viewModel::loadMore,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp)
                        ) {
                            Text("Load More (${state.filteredChannels.size - state.visibleChannels.size} remaining)")
                        }
                    }
                }
            }
        }
    }

    // Searchable Category Browser Sheet
    if (showCategorySheet) {
        CategoryBrowserSheet(
            playlistName = state.activePlaylistName,
            categories = state.categoriesForActivePlaylist,
            selectedCategory = state.selectedCategory,
            sortMode = state.categorySortMode,
            onChangeSortMode = viewModel::setCategorySortMode,
            onSelectCategory = { cat ->
                viewModel.selectCategory(cat)
                showCategorySheet = false
            },
            onDismiss = { showCategorySheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryBrowserSheet(
    playlistName: String,
    categories: List<IptvCategory>,
    selectedCategory: String,
    sortMode: CategorySortMode,
    onChangeSortMode: (CategorySortMode) -> Unit,
    onSelectCategory: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, categories) {
        if (query.isBlank()) categories
        else {
            val q = query.trim().lowercase()
            categories.filter { it.name.lowercase().contains(q) }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ApexColors.CardSurface,
        contentColor = ApexColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Categories • $playlistName",
                style = MaterialTheme.typography.titleLarge,
                color = ApexColors.TextPrimary
            )
            Text(
                text = if (sortMode == CategorySortMode.PLAYLIST_DEFAULT) "Sorted by playlist provider order"
                else "Sorted alphabetically (A–Z) per playlist",
                style = MaterialTheme.typography.labelSmall,
                color = ApexColors.TextSecondary
            )
            Spacer(modifier = Modifier.height(10.dp))

            // Sort mode segmented toggle: Playlist Default | A–Z
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(ApexColors.TrueBlack)
                    .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CategorySortMode.entries.forEach { mode ->
                    val active = mode == sortMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) ApexColors.TextPrimary else ApexColors.TrueBlack)
                            .clickable { onChangeSortMode(mode) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (active) ApexColors.TrueBlack else ApexColors.TextSecondary
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search ${categories.size} categories...", color = ApexColors.TextTertiary) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = ApexColors.TextSecondary) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ApexColors.TextPrimary,
                    unfocusedBorderColor = ApexColors.TertiarySurface,
                    focusedTextColor = ApexColors.TextPrimary,
                    unfocusedTextColor = ApexColors.TextPrimary,
                    focusedContainerColor = ApexColors.TrueBlack,
                    unfocusedContainerColor = ApexColors.TrueBlack
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item {
                    CategorySheetRow(
                        name = "All Categories",
                        count = categories.sumOf { it.channelCount },
                        isPpv = false,
                        selected = selectedCategory == ChannelsUiState.CATEGORY_ALL,
                        onClick = { onSelectCategory(ChannelsUiState.CATEGORY_ALL) }
                    )
                }
                itemsIndexed(filtered, key = { idx, c -> "sheet_cat_${c.name}_$idx" }) { _, cat ->
                    CategorySheetRow(
                        name = cat.name,
                        count = cat.channelCount,
                        isPpv = cat.isPpv,
                        selected = selectedCategory == cat.name,
                        onClick = { onSelectCategory(cat.name) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CategorySheetRow(
    name: String,
    count: Int,
    isPpv: Boolean,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) ApexColors.SecondarySurface else ApexColors.TrueBlack)
            .border(
                1.dp,
                if (selected) ApexColors.TextPrimary else ApexColors.HairlineBorder,
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = name,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = ApexColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (isPpv) {
            Text(
                text = "PPV",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = ApexColors.WarningAmber,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(ApexColors.SecondarySurface)
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
        Text(
            text = "$count",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = ApexColors.TextSecondary
        )
    }
}

@Composable
private fun PlaylistPill(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) ApexColors.AccentBlue else ApexColors.CardSurface)
            .border(
                1.dp,
                if (selected) ApexColors.AccentBlue else ApexColors.HairlineBorder,
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) ApexColors.TrueBlack else ApexColors.TextPrimary,
            maxLines = 1
        )
        Text(
            text = "$count",
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) ApexColors.TrueBlack.copy(alpha = 0.75f) else ApexColors.TextSecondary
        )
    }
}

@Composable
private fun CategoryFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (selected) ApexColors.TextPrimary else ApexColors.CardSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) ApexColors.TrueBlack else ApexColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ChannelListRow(
    channel: IptvChannel,
    nowProgram: EpgProgram? = null,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit
) {
    val qualityTag = remember(channel.name) { BroadcastMatcher.extractQualityTag(channel.name) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ApexColors.CardSurface)
            .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(ApexColors.TrueBlack),
            contentAlignment = Alignment.Center
        ) {
            if (!channel.logoUrl.isNullOrBlank()) {
                SubcomposeAsyncImage(
                    model = channel.logoUrl,
                    contentDescription = channel.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(42.dp).padding(4.dp),
                    error = { Icon(Icons.Rounded.Tv, null, tint = ApexColors.TextSecondary, modifier = Modifier.size(20.dp)) }
                )
            } else {
                Icon(Icons.Rounded.Tv, null, tint = ApexColors.TextSecondary, modifier = Modifier.size(20.dp))
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = ApexColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!qualityTag.isNullOrBlank()) {
                    Text(
                        text = qualityTag,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = ApexColors.TextPrimary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(ApexColors.SecondarySurface)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            if (nowProgram != null) {
                val endLabel = remember(nowProgram.endEpochMillis) {
                    Instant.ofEpochMilli(nowProgram.endEpochMillis)
                        .atZone(ZoneId.systemDefault())
                        .format(EPG_TIME_FMT)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape)
                            .background(ApexColors.SuccessGreen)
                    )
                    Text(
                        text = "${nowProgram.title} • till $endLabel",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = ApexColors.SuccessGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val progFraction = remember(nowProgram.startEpochMillis, nowProgram.endEpochMillis) {
                    val total = (nowProgram.endEpochMillis - nowProgram.startEpochMillis).coerceAtLeast(1L)
                    ((System.currentTimeMillis() - nowProgram.startEpochMillis).toFloat() / total.toFloat()).coerceIn(0.03f, 1f)
                }
                Spacer(modifier = Modifier.height(3.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(ApexColors.SecondarySurface)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progFraction)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(ApexColors.SuccessGreen)
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (channel.playlistName.isNotBlank()) {
                        Text(
                            text = channel.playlistName,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = ApexColors.AccentBlue,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = channel.groupTitle,
                        fontSize = 10.sp,
                        color = ApexColors.TextTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (channel.playlistName.isNotBlank()) {
                        Text(
                            text = channel.playlistName,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = ApexColors.AccentBlue,
                            maxLines = 1,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(ApexColors.SecondarySurface)
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                    Text(
                        text = channel.groupTitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = ApexColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
        }

        IconButton(onClick = onToggleFavorite) {
            Icon(
                imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
                tint = if (isFavorite) ApexColors.WarningAmber else ApexColors.TextTertiary,
                modifier = Modifier.size(20.dp)
            )
        }

        IconButton(onClick = onClick) {
            Icon(Icons.Rounded.PlayArrow, "Play channel", tint = ApexColors.TextPrimary, modifier = Modifier.size(22.dp))
        }
    }
}

private val EPG_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

@Composable
private fun EmptyChannelsState(onNavigateToSettings: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Rounded.LiveTv, null, tint = ApexColors.TextTertiary, modifier = Modifier.size(52.dp))
        Spacer(modifier = Modifier.height(14.dp))
        Text("No Playlist Connected", style = MaterialTheme.typography.titleLarge, color = ApexColors.TextPrimary, textAlign = TextAlign.Center)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            "Add your Xtream Codes account or M3U playlist in Settings to browse live channels and enable smart matching.",
            style = MaterialTheme.typography.bodyMedium,
            color = ApexColors.TextSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onNavigateToSettings,
            colors = ButtonDefaults.buttonColors(containerColor = ApexColors.TextPrimary, contentColor = ApexColors.TrueBlack),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.height(48.dp)
        ) {
            Icon(Icons.Rounded.Settings, null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Go to Settings", fontWeight = FontWeight.Bold)
        }
    }
}

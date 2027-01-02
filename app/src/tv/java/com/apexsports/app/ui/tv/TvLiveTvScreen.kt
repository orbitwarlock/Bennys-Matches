package com.apexsports.app.ui.tv

import android.util.LruCache
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexsports.app.data.local.MatchdayDatabase
import com.apexsports.app.domain.model.EpgProgram
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.ui.channels.ChannelsUiState
import com.apexsports.app.ui.channels.ChannelsViewModel
import com.apexsports.app.ui.theme.TabularTextStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Exact Stitch spec implementation for `Channels` (`benny_s_matches_channels/code.html`):
 * - 12-col layout:
 *   - Left+Middle 9 cols (border-r `#434655`): Top bar (`‹ Channels`, `Search`, `Manage channels`, `N channels`),
 *     2-col Categories sidebar (`Filter categories`, **`Your networks`** pinned + category counts) +
 *     Channel List (`Your networks · N networks · Edit`, stacked channel rows with monogram badge,
 *     title, EPG show + time range).
 *   - Right 3 cols (`#191B23`): Clock, large secondary-container network callsign card, name + playlist/group,
 *     `● On now`, show title, time range, blue EPG progress bar, description, `Next:` & `OK opens the ... page`.
 */
@Composable
fun TvLiveTvScreen(
    viewModel: ChannelsViewModel,
    database: MatchdayDatabase? = null,
    initialFocusRequester: FocusRequester = remember { FocusRequester() },
    onOpenSearch: () -> Unit = {},
    onOpenNetworks: (String?) -> Unit = {},
    onManageChannels: () -> Unit = {},
    onWatchChannel: (IptvChannel, List<IptvChannel>, String) -> Unit,
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val channelsListState = rememberLazyListState()
    var catFilter by remember { mutableStateOf("") }
    var useYourNetworks by remember { mutableStateOf(false) }
    var focusedChannel by remember { mutableStateOf<IptvChannel?>(null) }
    var schedulePrograms by remember { mutableStateOf<List<EpgProgram>>(emptyList()) }
    val epgPreviewCache = remember { LruCache<String, List<EpgProgram>>(20) }

    val followedNetIds = remember { TvPrefs.getFollowedNetworks(context) }

    // Apply "Your networks" across the ENTIRE playlist off-main inside ChannelsViewModel (never capped at 250!)
    LaunchedEffect(useYourNetworks, followedNetIds) {
        if (useYourNetworks) {
            viewModel.setChannelPredicate("your_nets_${followedNetIds.hashCode()}") { ch ->
                val net = TvNetworkCatalog.inferNetworkForChannel(ch)
                net != null && net.id in followedNetIds
            }
        } else {
            viewModel.setChannelPredicate(null, null)
        }
    }
    DisposableEffect(viewModel) {
        onDispose { viewModel.setChannelPredicate(null, null) }
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        withFrameNanos { }
        runCatching { initialFocusRequester.requestFocus() }
    }

    LaunchedEffect(state.selectedCategory, state.selectedPlaylistId, useYourNetworks) {
        channelsListState.scrollToItem(0)
    }

    BackHandler(onBack = onBack)

    val displayChannels = state.visibleChannels
    val displayChannelKeys = remember(displayChannels) {
        displayChannels.mapTo(HashSet(displayChannels.size * 2)) { "${it.playlistId}_${it.id}" }
    }

    // Don't keep the previous category's channel highlighted after a filter switch.
    val previewChannel = focusedChannel?.takeIf { focused ->
        "${focused.playlistId}_${focused.id}" in displayChannelKeys
    } ?: displayChannels.firstOrNull()
    val previewNetDef = remember(previewChannel?.id) {
        previewChannel?.let { TvNetworkCatalog.inferNetworkForChannel(it) }
    }

    LaunchedEffect(previewChannel?.id, previewChannel?.tvgId, previewChannel?.playlistId) {
        val tvg = previewChannel?.tvgId?.lowercase()?.takeIf { it.isNotBlank() }
        if (tvg == null || database == null) {
            schedulePrograms = emptyList()
            return@LaunchedEffect
        }
        epgPreviewCache.get(tvg)?.let { cached ->
            schedulePrograms = cached
            return@LaunchedEffect
        }
        delay(175L) // Keep prior preview visible while scrolling — zero blank flash!
        val loaded = withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            runCatching {
                database.getProgramsForTvgIds(setOf(tvg), now - 3600_000L, now + 5 * 3600_000L)
                    .sortedBy { it.startEpochMillis }
                    .take(3)
            }.getOrDefault(emptyList())
        }
        epgPreviewCache.put(tvg, loaded)
        schedulePrograms = loaded
    }

    val filteredCategories = remember(state.categoriesForActivePlaylist, catFilter) {
        val q = catFilter.trim().lowercase()
        if (q.isBlank()) state.categoriesForActivePlaylist
        else state.categoriesForActivePlaylist.filter { it.name.lowercase().contains(q) }
    }

    val networkBadgeCount = remember(followedNetIds) { followedNetIds.size }

    Row(modifier = Modifier.fillMaxSize().background(TvTokens.Background)) {
        // LEFT + MIDDLE (9 cols)
        Column(
            modifier = Modifier
                .weight(9f)
                .fillMaxHeight()
                .background(TvTokens.Background)
                .padding(TvTokens.GutterLg),
            verticalArrangement = Arrangement.spacedBy(TvTokens.GutterMd)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TvCornerPill("Channels", Icons.Rounded.ChevronLeft, onClick = onBack)
                    TvCornerPill("Search", Icons.Rounded.Search, onClick = onOpenSearch)
                    TvCornerPill("Manage channels", onClick = onManageChannels)
                }
                Text(
                    text = "${state.allChannelsCount} channels",
                    style = TabularTextStyles.clock,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TvTokens.OnSurfaceVariant
                )
            }

            // 2-Column Categories Sidebar (4/12) + Channel List (8/12)
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TvTokens.GutterMd)
            ) {
                // Categories Sidebar
                Column(
                    modifier = Modifier.weight(4f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val focusManager = LocalFocusManager.current
                    val keyboard = LocalSoftwareKeyboardController.current
                    OutlinedTextField(
                        value = catFilter,
                        onValueChange = { catFilter = it },
                        placeholder = { Text("Filter categories", fontSize = 13.sp, color = TvTokens.OnSurfaceVariant) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = TvTokens.OnSurfaceVariant, modifier = Modifier.size(16.dp)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            keyboard?.hide()
                            focusManager.moveFocus(FocusDirection.Down)
                        }),
                        shape = RoundedCornerShape(TvTokens.RadiusMd),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = TvTokens.FocusRing,
                            unfocusedBorderColor = TvTokens.OutlineVariant,
                            focusedTextColor = TvTokens.OnSurface,
                            unfocusedTextColor = TvTokens.OnSurface,
                            focusedContainerColor = TvTokens.SurfaceContainer,
                            unfocusedContainerColor = TvTokens.SurfaceContainer
                        ),
                        modifier = Modifier.fillMaxWidth().tvTextFieldDpadEscape()
                    )

                    val catsListState = rememberLazyListState()
                    LazyColumn(
                        state = catsListState,
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        item(key = "cat_your_nets", contentType = "cat_item") {
                            TvStitchCatItem(
                                label = "Your networks",
                                count = networkBadgeCount,
                                selected = useYourNetworks,
                                isPinned = true,
                                modifier = Modifier.focusRequester(initialFocusRequester)
                            ) {
                                useYourNetworks = true
                                viewModel.selectCategory(ChannelsUiState.CATEGORY_ALL)
                            }
                        }
                        item(key = "cat_all") {
                            TvStitchCatItem(
                                label = "All Channels",
                                count = state.allChannelsCount,
                                selected = !useYourNetworks && state.selectedCategory == ChannelsUiState.CATEGORY_ALL
                            ) {
                                useYourNetworks = false
                                viewModel.selectCategory(ChannelsUiState.CATEGORY_ALL)
                            }
                        }
                        item(key = "cat_favs") {
                            TvStitchCatItem(
                                label = "★ Favorites",
                                count = state.favoriteIds.size,
                                selected = !useYourNetworks && state.selectedCategory == ChannelsUiState.CATEGORY_FAVORITES
                            ) {
                                useYourNetworks = false
                                viewModel.selectCategory(ChannelsUiState.CATEGORY_FAVORITES)
                            }
                        }
                        itemsIndexed(
                            items = filteredCategories,
                            key = { _, c -> "sc_${c.id}_${c.name}" },
                            contentType = { _, _ -> "cat_item" }
                        ) { _, cat ->
                            TvStitchCatItem(
                                label = cat.name,
                                count = cat.channelCount,
                                selected = !useYourNetworks && state.selectedCategory == cat.name
                            ) {
                                useYourNetworks = false
                                viewModel.selectCategory(cat.name)
                            }
                        }
                    }
                }

                // Channel List
                Column(
                    modifier = Modifier.weight(8f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = if (useYourNetworks) "Your networks" else state.selectedCategory,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = TvTokens.OnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (useYourNetworks) "$networkBadgeCount networks" else "${displayChannels.size} shown",
                            style = TabularTextStyles.clock,
                            fontSize = 13.sp,
                            color = TvTokens.OnSurfaceVariant
                        )
                        if (useYourNetworks) {
                            TvStitchFilterPill("Edit", false) { onOpenNetworks(null) }
                        }
                    }

                    if (displayChannels.isEmpty()) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text(
                                text = if (state.allChannelsCount == 0) "No playlist connected. Open Settings → Playlists & EPG."
                                else if (useYourNetworks) "No followed network channels found in this playlist. Tap Edit or browse All Channels."
                                else "No channels match this filter.",
                                color = TvTokens.OnSurfaceVariant,
                                fontSize = 14.sp
                            )
                        }
                    } else {
                        LazyColumn(
                            state = channelsListState,
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            contentPadding = PaddingValues(bottom = 16.dp)
                        ) {
                            itemsIndexed(
                                items = displayChannels,
                                key = { _, ch -> "sl_${ch.playlistId}_${ch.id}" },
                                contentType = { _, _ -> "channel_row" }
                            ) { idx, ch ->
                                val nowProg = ch.tvgId?.lowercase()?.let { state.currentProgramsByTvgId[it] }
                                TvStitchChannelRow(
                                    channel = ch,
                                    nowProgram = nowProg,
                                    isPrimaryBadge = idx == 0 && focusedChannel == null,
                                    onFocused = { focusedChannel = ch },
                                    onClick = { onWatchChannel(ch, displayChannels, ch.groupTitle) }
                                )
                            }
                            if (state.hasMore) {
                                item(key = "stitch_load_more") {
                                    var f by remember { mutableStateOf(false) }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                            .background(TvTokens.SurfaceContainerHigh)
                                            .border(if (f) 2.dp else 1.dp, if (f) TvTokens.FocusRing else TvTokens.OutlineVariant, RoundedCornerShape(TvTokens.RadiusLg))
                                            .tvFocusableClick(onClick = { viewModel.loadMore() }, onFocusedChange = { f = it })
                                            .padding(vertical = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Load more (${state.filteredChannels.size - state.visibleChannels.size} remaining)",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = TvTokens.OnSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Hairline vertical divider (`border-r border-dark-outline-variant`)
        Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(TvTokens.OutlineVariant))

        // RIGHT 3 COLS: Channel Detail Preview Pane (`bg-dark-surface-container-low` #191B23)
        val nowProg = previewChannel?.tvgId?.lowercase()?.let { state.currentProgramsByTvgId[it] }
            ?: schedulePrograms.firstOrNull()
        Column(
            modifier = Modifier
                .weight(3f)
                .fillMaxHeight()
                .background(TvTokens.SurfaceContainerLow)
                .padding(TvTokens.GutterLg),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TvClockText(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TvTokens.OnSurface)
                }

                // Rounded network callsign banner (`bg-dark-secondary-container`)
                val bannerText = remember(previewChannel?.id, previewNetDef) {
                    previewNetDef?.callsign
                        ?: previewChannel?.name?.replace(TV_CH_NON_ALNUM_RX, " ")?.trim()
                            ?.split(TV_CH_WS_RX)?.firstOrNull()?.take(5)?.uppercase()
                        ?: "TV"
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .clip(RoundedCornerShape(TvTokens.RadiusLg))
                        .background(TvTokens.SecondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = bannerText,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TvTokens.OnSecondaryContainer,
                        maxLines = 1
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = previewChannel?.name ?: "Select a channel",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = TvTokens.OnSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    previewChannel?.let { ch ->
                        Text(
                            text = listOfNotNull(ch.playlistName.takeIf { it.isNotBlank() }, ch.groupTitle).joinToString(" · "),
                            fontSize = 13.sp,
                            color = TvTokens.OnSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = TvTokens.OutlineVariant)

                val progress = remember(nowProg) {
                    nowProg?.let { p ->
                        val dur = (p.endEpochMillis - p.startEpochMillis).coerceAtLeast(1L)
                        val elapsed = (System.currentTimeMillis() - p.startEpochMillis).coerceIn(0L, dur)
                        (elapsed.toFloat() / dur.toFloat()).coerceIn(0.05f, 1f)
                    } ?: 0.5f
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("● On now", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TvTokens.Live)
                    Text(
                        text = nowProg?.title ?: "Live Broadcast",
                        fontSize = 19.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = TvTokens.OnSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = nowProg?.let { formatChRange(it) } ?: "No guide data synced",
                        style = TabularTextStyles.clock,
                        fontSize = 12.sp,
                        color = TvTokens.OnSurfaceVariant
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(TvTokens.RadiusFull))
                            .background(TvTokens.SurfaceContainerHighest)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress)
                                .height(6.dp)
                                .clip(RoundedCornerShape(TvTokens.RadiusFull))
                                .background(TvTokens.Primary)
                        )
                    }
                    Text(
                        text = nowProg?.description?.takeIf { it.isNotBlank() }
                            ?: "Press OK to launch this channel in fullscreen.",
                        fontSize = 13.sp,
                        color = TvTokens.OnSurfaceVariant,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                HorizontalDivider(thickness = 1.dp, color = TvTokens.OutlineVariant, modifier = Modifier.padding(bottom = 8.dp))
                val nextProg = schedulePrograms.firstOrNull { it.startEpochMillis > (nowProg?.startEpochMillis ?: 0L) }
                Text(
                    text = "Next: ${nextProg?.title ?: "Live programming continues"}",
                    fontSize = 13.sp,
                    color = TvTokens.OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (previewNetDef != null) "OK watches · Tap Networks for ${previewNetDef.name}"
                    else "OK watches this channel",
                    fontSize = 12.sp,
                    color = TvTokens.OnSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TvStitchCatItem(
    label: String,
    count: Int,
    selected: Boolean,
    isPinned: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> TvTokens.FocusRing
        selected -> TvTokens.PrimaryContainer
        else -> Color.Transparent
    }
    val fg = when {
        focused -> TvTokens.FocusRingText
        selected -> TvTokens.OnPrimaryContainer
        isPinned -> TvTokens.OnSurface
        else -> TvTokens.OnSurfaceVariant
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .tvFocusScale(focused, 1.02f)
            .clip(RoundedCornerShape(TvTokens.RadiusMd))
            .background(bg)
            .border(
                width = if (focused) 2.5.dp else 0.dp,
                color = if (focused) TvTokens.FocusRing else Color.Transparent,
                shape = RoundedCornerShape(TvTokens.RadiusMd)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontSize = 13.5.sp,
            fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "$count",
            style = TabularTextStyles.clock,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (focused) TvTokens.FocusRingText.copy(alpha = 0.78f) else if (selected) TvTokens.OnPrimaryContainer.copy(alpha = 0.85f) else TvTokens.Outline
        )
    }
}

private val TV_CH_NON_ALNUM_RX = Regex("[^A-Za-z0-9 ]")
private val TV_CH_WS_RX = Regex("\\s+")

@Composable
private fun TvStitchChannelRow(
    channel: IptvChannel,
    nowProgram: EpgProgram?,
    isPrimaryBadge: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val badge = remember(channel.name) {
        channel.name.replace(TV_CH_NON_ALNUM_RX, " ").trim()
            .split(TV_CH_WS_RX).firstOrNull()?.take(4)?.uppercase() ?: "TV"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tvFocusScale(focused, 1.015f)
            .clip(RoundedCornerShape(TvTokens.RadiusLg))
            .background(if (focused) TvTokens.SurfaceContainerHighest else TvTokens.SurfaceContainer)
            .border(
                width = if (focused) 3.dp else 1.dp,
                color = if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant.copy(alpha = 0.7f),
                shape = RoundedCornerShape(TvTokens.RadiusLg)
            )
            .tvFocusableClick(
                onClick = onClick,
                onFocusedChange = {
                    focused = it
                    if (it) onFocused()
                }
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .width(56.dp)
                .height(38.dp)
                .clip(RoundedCornerShape(TvTokens.RadiusMd))
                .background(if (focused || isPrimaryBadge) TvTokens.PrimaryContainer else TvTokens.SurfaceContainerHighest),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = badge,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = if (focused || isPrimaryBadge) TvTokens.OnPrimaryContainer else TvTokens.OnSurface,
                maxLines = 1
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = channel.name,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = TvTokens.OnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (nowProgram != null) "${nowProgram.title} · ${formatChRange(nowProgram)}"
                else listOfNotNull(channel.playlistName.takeIf { it.isNotBlank() }, channel.groupTitle).joinToString(" · "),
                fontSize = 12.5.sp,
                color = TvTokens.OnSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatChRange(p: EpgProgram): String {
    val s = Instant.ofEpochMilli(p.startEpochMillis).atZone(ZoneId.systemDefault()).format(TV_CH_CLOCK_FMT)
    val e = Instant.ofEpochMilli(p.endEpochMillis).atZone(ZoneId.systemDefault()).format(TV_CH_CLOCK_FMT)
    return "$s – $e"
}

private val TV_CH_CLOCK_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

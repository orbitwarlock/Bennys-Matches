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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexsports.app.data.local.MatchdayDatabase
import com.apexsports.app.domain.model.EpgProgram
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.ui.theme.TabularTextStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Exact Stitch spec implementation for `Networks` (`benny_s_matches_networks/code.html`):
 * - Left 3 cols (`#33467E` secondary container): `‹ Networks` pill, country label, giant network
 *   callsign, `N matched channels`, bottom `● On now` pill, live show title, time range, description & Next.
 * - Right 9 cols (`#11131B`): Header (`Networks  N you follow`, `Refresh games`, clock, `Edit`),
 *   country filter pills, `On now` 5-col network tiles (blue when focused w/ white ring),
 *   `Later today` list, and `Other networks` list with live EPG.
 */
@Composable
fun TvNetworksScreen(
    allChannels: List<IptvChannel>,
    games: List<Game>,
    database: MatchdayDatabase,
    initialNetworkId: String? = null,
    initialFocusRequester: FocusRequester = remember { FocusRequester() },
    onWatchChannel: (IptvChannel, List<IptvChannel>, String) -> Unit,
    onRefreshGames: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var followedIds by remember { mutableStateOf(TvPrefs.getFollowedNetworks(context)) }
    var countryFilter by remember { mutableStateOf("All") }
    var editMode by remember { mutableStateOf(false) }

    val editDoneFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        withFrameNanos { }
        runCatching { initialFocusRequester.requestFocus() }
    }
    var seenEditToggle by remember { mutableStateOf(false) }
    LaunchedEffect(editMode) {
        if (!seenEditToggle) {
            seenEditToggle = true
            return@LaunchedEffect
        }
        withFrameNanos { }
        withFrameNanos { }
        if (editMode) runCatching { editDoneFocus.requestFocus() }
        else runCatching { initialFocusRequester.requestFocus() }
    }

    // Index provider channels on a background dispatcher, and reuse across visits.
    // Changes to scores now rebuild only the small game-to-broadcast mapping.
    var indexedChannels by remember {
        mutableStateOf<Pair<List<IptvChannel>, Map<String, List<IptvChannel>>>?>(null)
    }
    LaunchedEffect(allChannels) {
        val snapshot = withContext(Dispatchers.Default) {
            TvPerf.measure("networks.channel_index") { TvNetworkCatalog.indexChannels(allChannels) }
        }
        indexedChannels = allChannels to snapshot
    }
    val channelBuckets = if (indexedChannels?.first === allChannels) indexedChannels?.second.orEmpty() else emptyMap()
    var allGroups by remember { mutableStateOf<List<TvNetworkGroup>>(emptyList()) }
    LaunchedEffect(channelBuckets, games, followedIds) {
        allGroups = withContext(Dispatchers.Default) {
            TvNetworkCatalog.buildGroupsFromIndex(channelBuckets, games, followedIds)
        }
    }
    val followedGroups = remember(allGroups, followedIds, countryFilter) {
        allGroups.filter { grp ->
            grp.def.id in followedIds && (countryFilter == "All" || grp.def.country == countryFilter)
        }
    }
    val onNowGroups = remember(followedGroups) {
        followedGroups.filter { it.liveGames.isNotEmpty() || it.channels.isNotEmpty() }.take(10)
    }
    val onNowRows = remember(onNowGroups) { onNowGroups.take(5).chunked(5) }
    val editRows = remember { TvNetworkCatalog.ALL.chunked(3) }
    val countries = remember { TvNetworkCatalog.countries() }
    val laterGames = remember(followedGroups) {
        followedGroups.flatMap { grp -> grp.upcomingGames.map { grp.def to it } }
            .distinctBy { it.second.compositeKey }
            .take(8)
    }
    val otherGroups = remember(allGroups, followedIds, countryFilter) {
        allGroups.filter { grp ->
            grp.def.id !in followedIds && (countryFilter == "All" || grp.def.country == countryFilter)
        }.take(12)
    }

    var focusedNetworkId by remember(initialNetworkId) {
        mutableStateOf(initialNetworkId ?: followedGroups.firstOrNull()?.def?.id ?: TvNetworkCatalog.ALL.first().id)
    }
    var settledNetworkId by remember(initialNetworkId) { mutableStateOf(focusedNetworkId) }
    LaunchedEffect(focusedNetworkId) {
        delay(110L)
        settledNetworkId = focusedNetworkId
    }
    val selectedGroup = remember(allGroups, settledNetworkId, followedGroups) {
        allGroups.firstOrNull { it.def.id == settledNetworkId } ?: followedGroups.firstOrNull()
    }

    val netEpgCache = remember { LruCache<String, List<EpgProgram>>(20) }
    var previewEpg by remember { mutableStateOf<List<EpgProgram>>(emptyList()) }
    LaunchedEffect(selectedGroup?.def?.id) {
        val netId = selectedGroup?.def?.id ?: run {
            previewEpg = emptyList()
            return@LaunchedEffect
        }
        netEpgCache.get(netId)?.let { cached ->
            previewEpg = cached
            return@LaunchedEffect
        }
        delay(150L) // Keep previous EPG visible while settling — zero blank flash!
        val chs = selectedGroup.channels
        val tvgIds = chs.mapNotNull { it.tvgId?.lowercase()?.takeIf { s -> s.isNotBlank() } }.take(12).toSet()
        val loaded = if (tvgIds.isEmpty()) {
            emptyList()
        } else {
            withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                runCatching {
                    database.getProgramsForTvgIds(tvgIds, now, now + 4 * 3600_000L)
                        .sortedBy { it.startEpochMillis }
                        .take(3)
                }.getOrDefault(emptyList())
            }
        }
        netEpgCache.put(netId, loaded)
        previewEpg = loaded
    }

    BackHandler {
        if (editMode) editMode = false else onBack()
    }

    Row(modifier = Modifier.fillMaxSize().background(TvTokens.Background)) {
        // LEFT 3 COLS: Selected Network Detail Column (`bg-dark-secondary-container` #33467E)
        Column(
            modifier = Modifier
                .weight(3f)
                .fillMaxHeight()
                .background(TvTokens.SecondaryContainer)
                .padding(TvTokens.GutterLg),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(28.dp)) {
                TvCornerPill("Networks", Icons.Rounded.ChevronLeft, onClick = onBack)

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = selectedGroup?.def?.country ?: "United States",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TvTokens.OnSecondaryContainer
                    )
                    Text(
                        text = selectedGroup?.def?.name ?: "FOX",
                        fontSize = 40.sp,
                        lineHeight = 44.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TvTokens.OnSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${selectedGroup?.channels?.size ?: 0} matched channels",
                        style = TabularTextStyles.clock,
                        fontSize = 14.sp,
                        color = TvTokens.OnSecondaryContainer
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HorizontalDivider(thickness = 1.dp, color = TvTokens.OutlineVariant.copy(alpha = 0.7f))
                TvStatusScrimPill(
                    text = "On now",
                    dotColor = TvTokens.Live,
                    alpha = 1f
                )
                val onNowGame = selectedGroup?.liveGames?.firstOrNull()
                val onNowEpg = previewEpg.firstOrNull()
                val nextEpg = previewEpg.getOrNull(1)
                Text(
                    text = onNowGame?.let { "${it.league.label}: ${it.awayTeam.displayName} at ${it.homeTeam.displayName}" }
                        ?: onNowEpg?.title
                        ?: "${selectedGroup?.def?.name ?: "Live"} Sports Coverage",
                    fontSize = 20.sp,
                    lineHeight = 25.sp,
                    fontWeight = FontWeight.Bold,
                    color = TvTokens.OnSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = onNowEpg?.let { formatNetRange(it) }
                        ?: onNowGame?.shortDetail
                        ?: "Live Broadcast",
                    style = TabularTextStyles.clock,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TvTokens.OnSecondaryContainer
                )
                Text(
                    text = onNowEpg?.description?.takeIf { it.isNotBlank() }
                        ?: onNowGame?.venue?.let { "Live coverage from $it." }
                        ?: "Press OK on any network tile to start watching immediately.",
                    fontSize = 13.sp,
                    color = TvTokens.OnSecondaryContainer,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Next: ${nextEpg?.title ?: selectedGroup?.upcomingGames?.firstOrNull()?.displayMatchup ?: "Check full guide"}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = TvTokens.OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // RIGHT 9 COLS: Networks Grid & Schedule
        Column(
            modifier = Modifier
                .weight(9f)
                .fillMaxHeight()
                .background(TvTokens.Background)
                .padding(horizontal = TvTokens.GutterXl, vertical = TvTokens.GutterLg),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Networks", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                    Text(
                        text = "${followedIds.size} you follow",
                        style = TabularTextStyles.clock,
                        fontSize = 15.sp,
                        color = TvTokens.OnSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TvCornerPill("Refresh games", Icons.Rounded.Refresh, onClick = onRefreshGames)
                    TvClockPill(alpha = 1f)
                    TvCornerPill(
                        label = if (editMode) "Done" else "Edit",
                        primary = editMode,
                        modifier = Modifier.focusRequester(editDoneFocus)
                    ) { editMode = !editMode }
                }
            }

            if (editMode) {
                // Follow/Unfollow grid
                val editListState = rememberLazyListState()
                LazyColumn(
                    state = editListState,
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    item(key = "ne_hdr", contentType = "section_hdr") {
                        Text(
                            text = "Select networks to pin to your Networks Hub and Channels sidebar.",
                            fontSize = 13.sp,
                            color = TvTokens.OnSurfaceVariant
                        )
                    }
                    itemsIndexed(
                        items = editRows,
                        key = { _, row -> "ne_${row.first().id}" },
                        contentType = { _, _ -> "net_edit_row" }
                    ) { _, row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (k in 0 until 3) {
                                val def = row.getOrNull(k)
                                if (def != null) {
                                    val isFol = def.id in followedIds
                                    var f by remember { mutableStateOf(false) }
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(TvTokens.RadiusMd))
                                            .background(if (isFol) TvTokens.SecondaryContainer else TvTokens.SurfaceContainer)
                                            .border(
                                                if (f) 2.dp else 1.dp,
                                                if (f) TvTokens.FocusRing else if (isFol) TvTokens.Primary else TvTokens.OutlineVariant,
                                                RoundedCornerShape(TvTokens.RadiusMd)
                                            )
                                            .tvFocusableClick(
                                                onClick = {
                                                    val next = if (isFol) followedIds - def.id else followedIds + def.id
                                                    followedIds = next
                                                    TvPrefs.setFollowedNetworks(context, next)
                                                },
                                                onFocusedChange = { f = it }
                                            )
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text(def.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                                            Text(def.country, fontSize = 11.5.sp, color = TvTokens.OnSurfaceVariant)
                                        }
                                        if (isFol) Icon(Icons.Rounded.Check, null, tint = TvTokens.Verified, modifier = Modifier.size(18.dp))
                                    }
                                } else Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else {
                // Country Filter pills
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(
                        items = countries,
                        key = { _, c -> "nc_$c" },
                        contentType = { _, _ -> "country_pill" }
                    ) { idx, c ->
                        TvStitchFilterPill(
                            label = c,
                            selected = countryFilter == c,
                            modifier = if (idx == 0) Modifier.focusRequester(initialFocusRequester) else Modifier
                        ) { countryFilter = c }
                    }
                }

                val netListState = rememberLazyListState()
                LaunchedEffect(countryFilter) { netListState.scrollToItem(0) }
                LazyColumn(
                    state = netListState,
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    // On now 5-column network tiles
                    item(key = "non_hdr", contentType = "section_hdr") {
                        Text("On now", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurfaceVariant)
                    }
                    itemsIndexed(
                        items = onNowRows,
                        key = { _, row -> "non_${row.first().def.id}" },
                        contentType = { _, _ -> "net_hero_row" }
                    ) { _, row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            for (k in 0 until 5) {
                                val grp = row.getOrNull(k)
                                if (grp != null) {
                                    var focused by remember { mutableStateOf(false) }
                                    val isSel = selectedGroup?.def?.id == grp.def.id
                                    val liveCount = grp.liveGames.size
                                    val firstLive = grp.liveGames.firstOrNull()
                                    val bg = if (focused || isSel) TvTokens.PrimaryContainer else TvTokens.SurfaceContainer
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(148.dp)
                                            .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                            .background(bg)
                                            .border(
                                                if (focused) 2.dp else 1.dp,
                                                if (focused) TvTokens.FocusRing else if (isSel) TvTokens.FocusRing.copy(alpha = 0.6f) else TvTokens.OutlineVariant,
                                                RoundedCornerShape(TvTokens.RadiusLg)
                                            )
                                            .tvFocusableClick(
                                                onClick = {
                                                    focusedNetworkId = grp.def.id
                                                    val firstCh = grp.channels.firstOrNull()
                                                    if (firstCh != null) {
                                                        onWatchChannel(firstCh, grp.channels.take(50), grp.def.name)
                                                    }
                                                },
                                                onFocusedChange = {
                                                    focused = it
                                                    if (it) focusedNetworkId = grp.def.id
                                                }
                                            )
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = grp.def.callsign,
                                            fontSize = if (focused || isSel) 30.sp else 24.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (focused || isSel) TvTokens.OnPrimaryContainer else TvTokens.OnSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = if (liveCount > 0) "● Live now" else "● On air",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (focused || isSel) TvTokens.OnPrimaryContainer else TvTokens.Live
                                            )
                                            Text(
                                                text = when {
                                                    liveCount > 1 -> "$liveCount games"
                                                    firstLive != null -> firstLive.displayMatchup
                                                    else -> "${grp.channels.size} channels"
                                                },
                                                fontSize = if (liveCount > 1) 17.sp else 12.5.sp,
                                                fontWeight = if (liveCount > 1) FontWeight.Bold else FontWeight.Medium,
                                                color = if (focused || isSel) TvTokens.OnPrimaryContainer else TvTokens.OnSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                } else Spacer(Modifier.weight(1f))
                            }
                        }
                    }

                    // Later today
                    if (laterGames.isNotEmpty()) {
                        item(key = "nl_hdr", contentType = "section_hdr") {
                            Text("Later today", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurfaceVariant)
                        }
                        items(laterGames.take(4), key = { "nl_${it.first.id}_${it.second.compositeKey}" }, contentType = { "later_row" }) { (def, g) ->
                            var focused by remember { mutableStateOf(false) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(TvTokens.RadiusMd))
                                    .background(TvTokens.SurfaceContainer)
                                    .border(
                                        if (focused) 2.dp else 1.dp,
                                        if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant,
                                        RoundedCornerShape(TvTokens.RadiusMd)
                                    )
                                    .tvFocusableClick(
                                        onClick = { focusedNetworkId = def.id },
                                        onFocusedChange = {
                                            focused = it
                                            if (it) focusedNetworkId = def.id
                                        }
                                    )
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(
                                        text = def.callsign,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TvTokens.OnSurface,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(TvTokens.RadiusSm))
                                            .background(TvTokens.SurfaceContainerHighest)
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                    Text(g.displayMatchup, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = TvTokens.OnSurface)
                                }
                                Text(g.formattedLocalStartTime(), style = TabularTextStyles.clock, fontSize = 12.sp, color = TvTokens.OnSurfaceVariant)
                            }
                        }
                    }

                    // Other networks
                    if (otherGroups.isNotEmpty()) {
                        item(key = "no_hdr", contentType = "section_hdr") {
                            Text("Other networks", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurfaceVariant)
                        }
                        items(otherGroups.take(6), key = { "no_${it.def.id}" }, contentType = { "other_net_row" }) { grp ->
                            var focused by remember { mutableStateOf(false) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(TvTokens.RadiusMd))
                                    .background(TvTokens.SurfaceContainer)
                                    .border(if (focused) 2.dp else 0.dp, if (focused) TvTokens.FocusRing else Color.Transparent, RoundedCornerShape(TvTokens.RadiusMd))
                                    .tvFocusableClick(
                                        onClick = {
                                            focusedNetworkId = grp.def.id
                                            val ch = grp.channels.firstOrNull()
                                            if (ch != null) onWatchChannel(ch, grp.channels.take(50), grp.def.name)
                                        },
                                        onFocusedChange = {
                                            focused = it
                                            if (it) focusedNetworkId = grp.def.id
                                        }
                                    )
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Text(grp.def.callsign, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface, modifier = Modifier.width(68.dp))
                                    Text(
                                        text = grp.liveGames.firstOrNull()?.displayMatchup ?: grp.channels.firstOrNull()?.name ?: "Live Sports",
                                        fontSize = 14.sp,
                                        color = TvTokens.OnSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "${grp.channels.size} channels",
                                    style = TabularTextStyles.clock,
                                    fontSize = 12.sp,
                                    color = TvTokens.OnSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatNetRange(p: EpgProgram): String {
    val s = Instant.ofEpochMilli(p.startEpochMillis).atZone(ZoneId.systemDefault()).format(TV_NET_CLOCK_FMT)
    val e = Instant.ofEpochMilli(p.endEpochMillis).atZone(ZoneId.systemDefault()).format(TV_NET_CLOCK_FMT)
    return "$s – $e"
}

private val TV_NET_CLOCK_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

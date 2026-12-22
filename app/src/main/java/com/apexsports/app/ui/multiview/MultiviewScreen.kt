package com.apexsports.app.ui.multiview

import android.content.res.Configuration
import android.net.Uri
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.apexsports.app.core.NetworkModule
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.MultiviewLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.UUID

private data class MultiviewSlot(
    val uid: String = UUID.randomUUID().toString().take(8),
    val channel: IptvChannel
)

@OptIn(UnstableApi::class)
@Composable
fun MultiviewScreen(
    initialChannel: IptvChannel?,
    secondaryInitialChannel: IptvChannel? = null,
    allChannels: List<IptvChannel>,
    maxProviderConnections: Int?,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val slots = remember {
        mutableStateListOf<MultiviewSlot>().apply {
            if (initialChannel != null) add(MultiviewSlot(channel = initialChannel))
            if (secondaryInitialChannel != null && secondaryInitialChannel.id != initialChannel?.id) {
                add(MultiviewSlot(channel = secondaryInitialChannel))
            }
        }
    }
    var activeAudioIndex by remember { mutableIntStateOf(0) }
    var layout by remember { mutableStateOf(MultiviewLayout.AUTO) }
    var pickingSlotIndex by remember { mutableStateOf<Int?>(null) } // null = closed, -1 = add new
    var slotActionIndex by remember { mutableStateOf<Int?>(null) } // TV OK action popup for a slot
    var pickerQuery by remember { mutableStateOf("") }
    var pickerPlaylistId by remember { mutableStateOf("__ALL__") }
    var filteredChannels by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }

    val availablePlaylists = remember(allChannels) {
        allChannels
            .groupBy { it.playlistId }
            .map { (id, list) ->
                Triple(id, list.firstOrNull()?.playlistName?.ifBlank { "Playlist" } ?: "Playlist", list.size)
            }
            .sortedBy { it.second.lowercase() }
    }

    // Proper Back navigation on both TV remotes and Mobile!
    BackHandler {
        when {
            slotActionIndex != null -> slotActionIndex = null
            pickingSlotIndex != null -> {
                pickingSlotIndex = null
                pickerQuery = ""
            }
            else -> onBack()
        }
    }

    // Off-UI-thread debounced channel filtering so 60k+ playlists stay silky smooth on Onn 4K TV boxes!
    LaunchedEffect(pickingSlotIndex, pickerQuery, pickerPlaylistId, allChannels) {
        if (pickingSlotIndex == null) return@LaunchedEffect
        if (pickerQuery.isNotBlank()) delay(140L)
        filteredChannels = withContext(Dispatchers.Default) {
            val byPlaylist = if (pickerPlaylistId == "__ALL__") allChannels
            else allChannels.filter { it.playlistId == pickerPlaylistId }
            if (pickerQuery.isBlank()) {
                byPlaylist.take(120)
            } else {
                val q = pickerQuery.trim().lowercase()
                byPlaylist.filter {
                    it.name.lowercase().contains(q) ||
                        it.groupTitle.lowercase().contains(q) ||
                        it.playlistName.lowercase().contains(q)
                }.take(120)
            }
        }
    }

    // Map of slot UID -> independent ExoPlayer so switching 1 stream never restarts the others
    // and adding the same channel twice never collides or leaks a hardware decoder!
    val players = remember { mutableMapOf<String, ExoPlayer>() }

    fun getOrCreatePlayerFor(slot: MultiviewSlot, isSecondary: Boolean): ExoPlayer {
        players[slot.uid]?.let { return it }
        val channel = slot.channel
        val trackSelector = DefaultTrackSelector(context).apply {
            if (isSecondary) {
                // Prefer <=720p on secondary streams to stay well within low-RAM TV decoder limits
                setParameters(buildUponParameters().setMaxVideoSize(1280, 720))
            }
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(2_000, 8_000, 1_000, 1_800)
            .build()
        val dataSourceFactory = OkHttpDataSource.Factory(NetworkModule.streamingOkHttpClient)
        val player = ExoPlayer.Builder(context)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setLoadControl(loadControl)
            .build()
            .apply {
                val lower = channel.streamUrl.lowercase()
                val mime = when {
                    lower.contains(".m3u8") -> MimeTypes.APPLICATION_M3U8
                    lower.contains(".ts") -> MimeTypes.VIDEO_MP2T
                    else -> null
                }
                setMediaItem(
                    MediaItem.Builder()
                        .setUri(Uri.parse(channel.streamUrl))
                        .apply { if (mime != null) setMimeType(mime) }
                        .build()
                )
                prepare()
                playWhenReady = true
            }
        players[slot.uid] = player
        return player
    }

    // Keep audio strictly on the selected slot
    LaunchedEffect(activeAudioIndex, slots.toList()) {
        slots.forEachIndexed { idx, slot ->
            players[slot.uid]?.volume = if (idx == activeAudioIndex) 1f else 0f
        }
    }

    DisposableEffect(Unit) {
        val activity = context as? android.app.Activity
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            players.values.forEach { runCatching { it.release() } }
            players.clear()
        }
    }

    fun removeSlotAt(idx: Int) {
        if (idx !in slots.indices) return
        val removed = slots.removeAt(idx)
        players.remove(removed.uid)?.release()
        if (activeAudioIndex >= slots.size) activeAudioIndex = (slots.size - 1).coerceAtLeast(0)
        slotActionIndex = null
    }

    fun handleTileOk(idx: Int) {
        if (idx == activeAudioIndex) {
            slotActionIndex = idx
        } else {
            activeAudioIndex = idx
        }
    }

    val overConnectionLimit = maxProviderConnections != null && slots.size > maxProviderConnections

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .safeDrawingPadding()
    ) {
        // Top floating-style toolbar with crisp D-pad focus highlights
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0E1015))
                .border(0.5.dp, Color.White.copy(alpha = 0.08f))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MvFocusPill(icon = Icons.AutoMirrored.Rounded.ArrowBack, label = "Exit", onClick = onBack)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Multiview (${slots.size}/4)",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp
                )
                Text(
                    text = if (overConnectionLimit) "Exceeds provider limit ($maxProviderConnections conn.)"
                    else "OK selects audio • OK again for Swap / Pause / Remove",
                    color = if (overConnectionLimit) Color(0xFFFFD60A) else Color(0xFF8E8E93),
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            MvFocusPill(icon = Icons.Rounded.GridView, label = layout.label) {
                val all = MultiviewLayout.entries
                layout = all[(all.indexOf(layout) + 1) % all.size]
            }
            if (slots.size < 4) {
                MvFocusPill(icon = Icons.Rounded.Add, label = "Add Stream", emphasized = true) {
                    pickingSlotIndex = -1
                }
            }
        }

        // Video Grid (landscape-aware AUTO layout so 2 streams sit SIDE_BY_SIDE on TV!)
        val borderDp = if (layout == MultiviewLayout.GRID_BORDERLESS) 0.dp else 2.dp
        val effectiveLayout = if (layout == MultiviewLayout.AUTO) {
            when {
                slots.size <= 1 -> MultiviewLayout.SIDE_BY_SIDE
                slots.size == 2 -> if (isLandscape) MultiviewLayout.SIDE_BY_SIDE else MultiviewLayout.STACKED
                else -> MultiviewLayout.GRID_BORDERED
            }
        } else layout

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                slots.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Add up to 4 live streams", color = Color(0xFFAEAEB2), fontSize = 15.sp)
                            MvFocusPill(icon = Icons.Rounded.Add, label = "Add Channel", emphasized = true) {
                                pickingSlotIndex = -1
                            }
                        }
                    }
                }

                effectiveLayout == MultiviewLayout.SIDE_BY_SIDE -> {
                    Row(Modifier.fillMaxSize()) {
                        slots.forEachIndexed { idx, slot ->
                            MultiviewTile(
                                slot = slot,
                                player = getOrCreatePlayerFor(slot, idx > 0),
                                hasAudio = idx == activeAudioIndex,
                                borderWidth = borderDp,
                                onOk = { handleTileOk(idx) },
                                onOpenMenu = { slotActionIndex = idx },
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                        }
                    }
                }

                effectiveLayout == MultiviewLayout.STACKED -> {
                    Column(Modifier.fillMaxSize()) {
                        slots.forEachIndexed { idx, slot ->
                            MultiviewTile(
                                slot = slot,
                                player = getOrCreatePlayerFor(slot, idx > 0),
                                hasAudio = idx == activeAudioIndex,
                                borderWidth = borderDp,
                                onOk = { handleTileOk(idx) },
                                onOpenMenu = { slotActionIndex = idx },
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            )
                        }
                    }
                }

                effectiveLayout == MultiviewLayout.FOCUS && slots.size >= 2 -> {
                    val safeMainIdx = activeAudioIndex.coerceIn(slots.indices)
                    val mainSlot = slots[safeMainIdx]
                    Column(Modifier.fillMaxSize()) {
                        MultiviewTile(
                            slot = mainSlot,
                            player = getOrCreatePlayerFor(mainSlot, false),
                            hasAudio = true,
                            borderWidth = borderDp,
                            onOk = { slotActionIndex = safeMainIdx },
                            onOpenMenu = { slotActionIndex = safeMainIdx },
                            modifier = Modifier.weight(2f).fillMaxWidth()
                        )
                        Row(Modifier.weight(1f).fillMaxWidth()) {
                            slots.forEachIndexed { idx, slot ->
                                if (idx != safeMainIdx) {
                                    MultiviewTile(
                                        slot = slot,
                                        player = getOrCreatePlayerFor(slot, true),
                                        hasAudio = false,
                                        borderWidth = borderDp,
                                        onOk = { activeAudioIndex = idx },
                                        onOpenMenu = { slotActionIndex = idx },
                                        modifier = Modifier.weight(1f).fillMaxHeight()
                                    )
                                }
                            }
                        }
                    }
                }

                else -> {
                    // 2x2 Grid
                    Column(Modifier.fillMaxSize()) {
                        val top = slots.take(2)
                        val bottom = slots.drop(2)
                        Row(Modifier.weight(1f).fillMaxWidth()) {
                            top.forEachIndexed { idx, slot ->
                                MultiviewTile(
                                    slot = slot,
                                    player = getOrCreatePlayerFor(slot, idx > 0),
                                    hasAudio = idx == activeAudioIndex,
                                    borderWidth = borderDp,
                                    onOk = { handleTileOk(idx) },
                                    onOpenMenu = { slotActionIndex = idx },
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                )
                            }
                        }
                        if (bottom.isNotEmpty()) {
                            Row(Modifier.weight(1f).fillMaxWidth()) {
                                bottom.forEachIndexed { i, slot ->
                                    val idx = i + 2
                                    MultiviewTile(
                                        slot = slot,
                                        player = getOrCreatePlayerFor(slot, true),
                                        hasAudio = idx == activeAudioIndex,
                                        borderWidth = borderDp,
                                        onOk = { handleTileOk(idx) },
                                        onOpenMenu = { slotActionIndex = idx },
                                        modifier = Modifier.weight(1f).fillMaxHeight()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // D-pad Action Popup Menu for a Selected Slot
            slotActionIndex?.takeIf { it in slots.indices }?.let { idx ->
                val targetSlot = slots[idx]
                val targetPlayer = players[targetSlot.uid]
                val isPaused = targetPlayer?.playWhenReady == false
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.58f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            slotActionIndex = null
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .width(340.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xF511151C))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = targetSlot.channel.name,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (targetSlot.channel.playlistName.isNotBlank()) {
                            Text(
                                text = targetSlot.channel.playlistName,
                                color = Color(0xFF60A5FA),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        MvMenuRow(Icons.Rounded.SwapHoriz, "Replace Channel") {
                            slotActionIndex = null
                            pickingSlotIndex = idx
                        }
                        MvMenuRow(
                            if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            if (isPaused) "Resume Stream" else "Pause Stream"
                        ) {
                            if (isPaused) targetPlayer?.play() else targetPlayer?.pause()
                            slotActionIndex = null
                        }
                        if (slots.size >= 2) {
                            MvMenuRow(Icons.Rounded.GridView, "Focus Layout (Make Main)") {
                                activeAudioIndex = idx
                                layout = MultiviewLayout.FOCUS
                                slotActionIndex = null
                            }
                        }
                        MvMenuRow(Icons.Rounded.Close, "Remove Slot", danger = true) {
                            removeSlotAt(idx)
                        }
                        MvMenuRow(Icons.AutoMirrored.Rounded.ArrowBack, "Cancel") {
                            slotActionIndex = null
                        }
                    }
                }
            }

            // Channel Picker Overlay with Playlist Switcher Pills & Legible TV Focus!
            if (pickingSlotIndex != null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xF70B0E14))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (pickingSlotIndex == -1) "Add Stream to Multiview" else "Replace Stream",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 19.sp,
                            modifier = Modifier.weight(1f)
                        )
                        MvFocusPill(icon = Icons.Rounded.Close, label = "Close") {
                            pickingSlotIndex = null
                            pickerQuery = ""
                        }
                    }

                    if (availablePlaylists.size > 1) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item(key = "mv_pl_all") {
                                MvPlaylistChip(
                                    label = "All (${allChannels.size})",
                                    selected = pickerPlaylistId == "__ALL__"
                                ) { pickerPlaylistId = "__ALL__" }
                            }
                            items(availablePlaylists, key = { "mv_pl_${it.first}" }) { (id, name, count) ->
                                MvPlaylistChip(
                                    label = "$name ($count)",
                                    selected = pickerPlaylistId == id
                                ) { pickerPlaylistId = id }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = pickerQuery,
                        onValueChange = { pickerQuery = it },
                        placeholder = { Text("Search channels...", color = Color(0xFF8E8E93)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Color(0xFF8E8E93)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color.White,
                            unfocusedBorderColor = Color(0xFF2C2C2E),
                            focusedContainerColor = Color(0xFF151921),
                            unfocusedContainerColor = Color(0xFF151921),
                            cursorColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                        itemsIndexed(filteredChannels, key = { idx, c -> "mv_${c.id}_$idx" }) { _, ch ->
                            MvChannelPickerRow(ch) {
                                val targetIdx = pickingSlotIndex ?: -1
                                if (targetIdx == -1 && slots.size < 4) {
                                    slots.add(MultiviewSlot(channel = ch))
                                } else if (targetIdx in slots.indices) {
                                    val old = slots[targetIdx]
                                    players.remove(old.uid)?.release()
                                    slots[targetIdx] = MultiviewSlot(channel = ch)
                                }
                                pickingSlotIndex = null
                                pickerQuery = ""
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MvFocusPill(
    icon: ImageVector,
    label: String,
    emphasized: Boolean = false,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> Color.White
        emphasized -> Color.White.copy(alpha = 0.24f)
        else -> Color.White.copy(alpha = 0.12f)
    }
    val fg = if (focused) Color.Black else Color.White
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(if (focused) 2.dp else 1.dp, if (focused) Color.White else Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, label, tint = fg, modifier = Modifier.size(16.dp))
        Text(label, color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun MvPlaylistChip(label: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> Color.White
        selected -> Color(0xFF38BDF8)
        else -> Color(0xFF1C1C1E)
    }
    val fg = if (focused || selected) Color.Black else Color.White
    Text(
        text = label,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = fg,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(if (focused) 2.dp else 0.dp, if (focused) Color.White else Color.Transparent, RoundedCornerShape(10.dp))
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}

@Composable
private fun MvMenuRow(icon: ImageVector, label: String, danger: Boolean = false, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val bg = if (focused) Color.White else Color.White.copy(alpha = 0.08f)
    val fg = when {
        focused -> Color.Black
        danger -> Color(0xFFFF5E54)
        else -> Color.White
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, label, tint = fg, modifier = Modifier.size(18.dp))
        Text(label, color = fg, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun MvChannelPickerRow(ch: IptvChannel, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val bg = if (focused) Color.White else Color(0xFF151921)
    val fg = if (focused) Color.Black else Color.White
    val sub = if (focused) Color.Black.copy(alpha = 0.72f) else Color(0xFF8E8E93)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(if (focused) 2.dp else 1.dp, if (focused) Color.White else Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(ch.name, color = fg, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (ch.playlistName.isNotBlank()) {
                    Text(
                        ch.playlistName,
                        color = if (focused) Color(0xFF0369A1) else Color(0xFF60A5FA),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(ch.groupTitle, color = sub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Icon(Icons.Rounded.PlayArrow, null, tint = fg)
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun MultiviewTile(
    slot: MultiviewSlot,
    player: ExoPlayer,
    hasAudio: Boolean,
    borderWidth: androidx.compose.ui.unit.Dp,
    onOk: () -> Unit,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val channel = slot.channel
    var focused by remember { mutableStateOf(false) }
    var tileError by remember(slot.uid) { mutableStateOf<String?>(null) }

    DisposableEffect(player, slot.uid) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                tileError = if (error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED) {
                    "Hardware decoder limit reached"
                } else {
                    "Stream error — press OK for options"
                }
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) tileError = null
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    val borderColor = when {
        focused -> Color.White
        hasAudio -> Color(0xFF30D158)
        else -> Color(0xFF2C2C2E)
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .border(width = if (focused) 3.dp else borderWidth, color = borderColor)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onOk)
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    this.player = player
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { view -> if (view.player !== player) view.player = player },
            onRelease = { view -> view.player = null },
            modifier = Modifier.fillMaxSize()
        )

        tileError?.let { errText ->
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 10.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xD91C1C1E))
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(errText, color = Color(0xFFFFD60A), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // Sleek bottom status strip showing active audio + playlist source + quick menu cue
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.62f))
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .align(Alignment.BottomCenter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (hasAudio) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                contentDescription = null,
                tint = if (hasAudio) Color(0xFF30D158) else Color(0xFF8E8E93),
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = channel.name,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (focused) {
                Text(
                    text = if (hasAudio) "OK: Menu" else "OK: Audio",
                    color = Color.Black,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color.White)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            } else {
                Text(
                    text = "Options",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 10.sp,
                    modifier = Modifier.clickable(onClick = onOpenMenu)
                )
            }
        }
    }
}

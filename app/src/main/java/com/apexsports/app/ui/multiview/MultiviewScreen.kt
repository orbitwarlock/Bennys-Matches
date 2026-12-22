package com.apexsports.app.ui.multiview

import android.net.Uri
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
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

@OptIn(UnstableApi::class)
@Composable
fun MultiviewScreen(
    initialChannel: IptvChannel?,
    allChannels: List<IptvChannel>,
    maxProviderConnections: Int?,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val slots = remember {
        mutableStateListOf<IptvChannel>().apply {
            if (initialChannel != null) add(initialChannel)
        }
    }
    var activeAudioIndex by remember { mutableIntStateOf(0) }
    var layout by remember { mutableStateOf(MultiviewLayout.AUTO) }
    var pickingSlotIndex by remember { mutableStateOf<Int?>(null) } // null = closed, -1 = add new
    var pickerQuery by remember { mutableStateOf("") }
    var pickerPlaylistId by remember { mutableStateOf("__ALL__") }

    val availablePlaylists = remember(allChannels) {
        allChannels
            .groupBy { it.playlistId }
            .map { (id, list) ->
                Triple(id, list.firstOrNull()?.playlistName?.ifBlank { "Playlist" } ?: "Playlist", list.size)
            }
            .sortedBy { it.second.lowercase() }
    }

    // Map of slot index -> independent ExoPlayer so switching 1 stream never restarts the others!
    val players = remember { mutableMapOf<String, ExoPlayer>() }

    fun getOrCreatePlayerFor(channel: IptvChannel, isSecondary: Boolean): ExoPlayer {
        players[channel.id]?.let { return it }
        val trackSelector = DefaultTrackSelector(context).apply {
            if (isSecondary) {
                // Prefer lower resolution (<=720p) on secondary streams to conserve RAM & decoder bandwidth
                setParameters(buildUponParameters().setMaxVideoSize(1280, 720))
            }
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(2_500, 12_000, 1_000, 2_000)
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
        players[channel.id] = player
        return player
    }

    // Keep audio strictly on the selected slot
    LaunchedEffect(activeAudioIndex, slots.toList()) {
        slots.forEachIndexed { idx, ch ->
            players[ch.id]?.volume = if (idx == activeAudioIndex) 1f else 0f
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

    val overConnectionLimit = maxProviderConnections != null && slots.size > maxProviderConnections

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .safeDrawingPadding()
    ) {
        // Top toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF111113))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Exit Multiview", tint = Color.White)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Multiview (${slots.size}/4)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                if (overConnectionLimit) {
                    Text(
                        "Warning: exceeds provider limit ($maxProviderConnections conn.)",
                        color = Color(0xFFFFD60A),
                        fontSize = 10.sp
                    )
                }
            }
            // Cycle layout
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF2C2C2E))
                    .clickable {
                        val all = MultiviewLayout.entries
                        layout = all[(all.indexOf(layout) + 1) % all.size]
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Rounded.GridView, null, tint = Color.White, modifier = Modifier.size(16.dp))
                Text(layout.label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            if (slots.size < 4) {
                IconButton(onClick = { pickingSlotIndex = -1 }) {
                    Icon(Icons.Rounded.Add, "Add stream", tint = Color.White)
                }
            }
        }

        // Video Grid
        val borderDp = if (layout == MultiviewLayout.GRID_BORDERLESS) 0.dp else 1.5.dp
        val effectiveLayout = if (layout == MultiviewLayout.AUTO) {
            when (slots.size) {
                1 -> MultiviewLayout.SIDE_BY_SIDE
                2 -> MultiviewLayout.STACKED
                else -> MultiviewLayout.GRID_BORDERED
            }
        } else layout

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                slots.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Add up to 4 live streams", color = Color(0xFFAEAEB2))
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White)
                                    .clickable { pickingSlotIndex = -1 }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Add, null, tint = Color.Black, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Channel", color = Color.Black, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                effectiveLayout == MultiviewLayout.SIDE_BY_SIDE -> {
                    Row(Modifier.fillMaxSize()) {
                        slots.forEachIndexed { idx, ch ->
                            MultiviewTile(
                                channel = ch,
                                player = getOrCreatePlayerFor(ch, idx > 0),
                                hasAudio = idx == activeAudioIndex,
                                borderWidth = borderDp,
                                onSelectAudio = { activeAudioIndex = idx },
                                onReplace = { pickingSlotIndex = idx },
                                onRemove = {
                                    players.remove(ch.id)?.release()
                                    slots.removeAt(idx)
                                    if (activeAudioIndex >= slots.size) activeAudioIndex = 0
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                        }
                    }
                }

                effectiveLayout == MultiviewLayout.STACKED -> {
                    Column(Modifier.fillMaxSize()) {
                        slots.forEachIndexed { idx, ch ->
                            MultiviewTile(
                                channel = ch,
                                player = getOrCreatePlayerFor(ch, idx > 0),
                                hasAudio = idx == activeAudioIndex,
                                borderWidth = borderDp,
                                onSelectAudio = { activeAudioIndex = idx },
                                onReplace = { pickingSlotIndex = idx },
                                onRemove = {
                                    players.remove(ch.id)?.release()
                                    slots.removeAt(idx)
                                    if (activeAudioIndex >= slots.size) activeAudioIndex = 0
                                },
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            )
                        }
                    }
                }

                effectiveLayout == MultiviewLayout.FOCUS && slots.size >= 2 -> {
                    Column(Modifier.fillMaxSize()) {
                        val mainCh = slots[activeAudioIndex.coerceIn(slots.indices)]
                        MultiviewTile(
                            channel = mainCh,
                            player = getOrCreatePlayerFor(mainCh, false),
                            hasAudio = true,
                            borderWidth = borderDp,
                            onSelectAudio = {},
                            onReplace = { pickingSlotIndex = activeAudioIndex },
                            onRemove = {
                                players.remove(mainCh.id)?.release()
                                slots.remove(mainCh)
                                activeAudioIndex = 0
                            },
                            modifier = Modifier.weight(2f).fillMaxWidth()
                        )
                        Row(Modifier.weight(1f).fillMaxWidth()) {
                            slots.forEachIndexed { idx, ch ->
                                if (idx != activeAudioIndex) {
                                    MultiviewTile(
                                        channel = ch,
                                        player = getOrCreatePlayerFor(ch, true),
                                        hasAudio = false,
                                        borderWidth = borderDp,
                                        onSelectAudio = { activeAudioIndex = idx },
                                        onReplace = { pickingSlotIndex = idx },
                                        onRemove = {
                                            players.remove(ch.id)?.release()
                                            slots.removeAt(idx)
                                            if (activeAudioIndex >= slots.size) activeAudioIndex = 0
                                        },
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
                            top.forEachIndexed { idx, ch ->
                                MultiviewTile(
                                    channel = ch,
                                    player = getOrCreatePlayerFor(ch, idx > 0),
                                    hasAudio = idx == activeAudioIndex,
                                    borderWidth = borderDp,
                                    onSelectAudio = { activeAudioIndex = idx },
                                    onReplace = { pickingSlotIndex = idx },
                                    onRemove = {
                                        players.remove(ch.id)?.release()
                                        slots.removeAt(idx)
                                        if (activeAudioIndex >= slots.size) activeAudioIndex = 0
                                    },
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                )
                            }
                        }
                        if (bottom.isNotEmpty()) {
                            Row(Modifier.weight(1f).fillMaxWidth()) {
                                bottom.forEachIndexed { i, ch ->
                                    val idx = i + 2
                                    MultiviewTile(
                                        channel = ch,
                                        player = getOrCreatePlayerFor(ch, true),
                                        hasAudio = idx == activeAudioIndex,
                                        borderWidth = borderDp,
                                        onSelectAudio = { activeAudioIndex = idx },
                                        onReplace = { pickingSlotIndex = idx },
                                        onRemove = {
                                            players.remove(ch.id)?.release()
                                            slots.removeAt(idx)
                                            if (activeAudioIndex >= slots.size) activeAudioIndex = 0
                                        },
                                        modifier = Modifier.weight(1f).fillMaxHeight()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Channel Picker Overlay with Playlist Switcher Pills!
            if (pickingSlotIndex != null) {
                val filtered = remember(pickerQuery, pickerPlaylistId, allChannels) {
                    val byPlaylist = if (pickerPlaylistId == "__ALL__") allChannels
                    else allChannels.filter { it.playlistId == pickerPlaylistId }
                    if (pickerQuery.isBlank()) byPlaylist.take(120)
                    else {
                        val q = pickerQuery.trim().lowercase()
                        byPlaylist.filter {
                            it.name.lowercase().contains(q) ||
                                it.groupTitle.lowercase().contains(q) ||
                                it.playlistName.lowercase().contains(q)
                        }.take(120)
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xF50B0B0D))
                        .padding(16.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (pickingSlotIndex == -1) "Add Stream" else "Replace Slot",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { pickingSlotIndex = null }) {
                            Icon(Icons.Rounded.Close, "Close", tint = Color.White)
                        }
                    }

                    // Easy Playlist Switcher Pills
                    if (availablePlaylists.size > 1) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(bottom = 8.dp)
                        ) {
                            item(key = "mv_pl_all") {
                                val sel = pickerPlaylistId == "__ALL__"
                                Text(
                                    text = "All (${allChannels.size})",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sel) Color.Black else Color.White,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (sel) Color(0xFF38BDF8) else Color(0xFF1C1C1E))
                                        .clickable { pickerPlaylistId = "__ALL__" }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                            items(availablePlaylists, key = { "mv_pl_${it.first}" }) { (id, name, count) ->
                                val sel = pickerPlaylistId == id
                                Text(
                                    text = "$name ($count)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sel) Color.Black else Color.White,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (sel) Color(0xFF38BDF8) else Color(0xFF1C1C1E))
                                        .clickable { pickerPlaylistId = id }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = pickerQuery,
                        onValueChange = { pickerQuery = it },
                        placeholder = { Text("Search channels...", color = Color(0xFF8E8E93)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Color(0xFF8E8E93)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        itemsIndexed(filtered, key = { idx, c -> "mv_${c.id}_$idx" }) { _, ch ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF1C1C1E))
                                    .clickable {
                                        val targetIdx = pickingSlotIndex ?: -1
                                        if (targetIdx == -1 && slots.size < 4) {
                                            slots.add(ch)
                                        } else if (targetIdx in slots.indices) {
                                            val old = slots[targetIdx]
                                            players.remove(old.id)?.release()
                                            slots[targetIdx] = ch
                                        }
                                        pickingSlotIndex = null
                                        pickerQuery = ""
                                    }
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ch.name, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (ch.playlistName.isNotBlank()) {
                                            Text(ch.playlistName, color = Color(0xFF60A5FA), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Text(ch.groupTitle, color = Color(0xFF8E8E93), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun MultiviewTile(
    channel: IptvChannel,
    player: ExoPlayer,
    hasAudio: Boolean,
    borderWidth: androidx.compose.ui.unit.Dp,
    onSelectAudio: () -> Unit,
    onReplace: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    var paused by remember(channel.id) { mutableStateOf(false) }
    var tileError by remember(channel.id) { mutableStateOf<String?>(null) }

    DisposableEffect(player, channel.id) {
        val listener = object : androidx.media3.common.Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                tileError = if (error.errorCode == androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_INIT_FAILED) {
                    "Hardware decoder limit reached"
                } else {
                    "Stream error (tap name to swap)"
                }
            }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == androidx.media3.common.Player.STATE_READY) tileError = null
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .border(
                width = borderWidth,
                color = if (hasAudio) Color(0xFF30D158) else Color(0xFF2C2C2E)
            )
            .clickable(onClick = onSelectAudio)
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

        // Graceful decoder / stream error badge
        tileError?.let { errText ->
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 10.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xD91C1C1E))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(errText, color = Color(0xFFFFD60A), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // Overlay badge
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 6.dp, vertical = 4.dp)
                .align(Alignment.BottomCenter),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (hasAudio) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                contentDescription = null,
                tint = if (hasAudio) Color(0xFF30D158) else Color(0xFF8E8E93),
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = channel.name,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).clickable(onClick = onReplace)
            )
            Icon(
                imageVector = if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier
                    .size(18.dp)
                    .clickable {
                        paused = !paused
                        if (paused) player.pause() else player.play()
                    }
            )
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Remove",
                tint = Color(0xFFFF3B30),
                modifier = Modifier
                    .size(16.dp)
                    .clickable(onClick = onRemove)
            )
        }
    }
}

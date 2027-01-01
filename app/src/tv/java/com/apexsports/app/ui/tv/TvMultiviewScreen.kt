package com.apexsports.app.ui.tv

import android.net.Uri
import android.app.ActivityManager
import android.content.Context
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.apexsports.app.domain.matcher.BroadcastMatcher
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.MultiviewLayout
import com.apexsports.app.ui.theme.ApexColors
import com.apexsports.app.ui.theme.TabularTextStyles
import com.apexsports.app.ui.theme.parseHexColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

private enum class TvMultiLayoutMode(val label: String) {
    FOCUS("1+3 Focus"),
    DUAL("Side-by-Side"),
    QUAD("2×2 Grid")
}

private data class TvMultiSlot(
    val uid: String = UUID.randomUUID().toString().take(8),
    val channel: IptvChannel,
    val backupQueue: List<IptvChannel> = emptyList(),
    val attemptIndex: Int = 0,
    val game: Game? = null
)

/**
 * Clean-sheet Android TV Multiview Room matching Mockup Tab 4 pixel-for-pixel:
 * - Header: Back • Multiview Room • N / M Provider Connections • [1+3 Focus | Side-by-Side | 2×2 Grid]
 * - Fullscreen hardware-accelerated ExoPlayer tiles with top-left channel pill, top-right AUDIO ON / Muted badge,
 *   bottom team-tinted scrim + matchup/score + quick Switch/Expand/Remove actions when focused
 * - OK on any live tile moves audio focus immediately WITHOUT restarting sibling streams
 * - Clean Live Games + Playlist-filtered Channel Picker overlay for empty or swapped slots
 */
@OptIn(UnstableApi::class)
@Composable
fun TvMultiviewScreen(
    initialChannel: IptvChannel?,
    secondaryInitialChannel: IptvChannel? = null,
    secondaryInitialGameId: String? = null,
    secondaryBackupQueue: List<IptvChannel> = emptyList(),
    allChannels: List<IptvChannel>,
    sharedChannelIndex: BroadcastMatcher.ChannelIndex? = null,
    liveGames: List<Game>,
    initialLayout: MultiviewLayout,
    maxProviderConnections: Int?,
    onLayoutChanged: (MultiviewLayout) -> Unit,
    onExpandToFullscreen: (IptvChannel, List<IptvChannel>, String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val initialMode = when (initialLayout) {
        MultiviewLayout.SIDE_BY_SIDE, MultiviewLayout.STACKED -> TvMultiLayoutMode.DUAL
        MultiviewLayout.GRID_BORDERED, MultiviewLayout.GRID_BORDERLESS -> TvMultiLayoutMode.QUAD
        else -> TvMultiLayoutMode.FOCUS
    }
    var mode by remember { mutableStateOf(initialMode) }
    var activeAudioIndex by remember { mutableIntStateOf(0) }
    var pickerTargetSlot by remember { mutableStateOf<Int?>(null) } // null = closed, -1 = add new
    var pickerTabLive by remember { mutableStateOf(liveGames.any { it.isLive }) }
    var pickerPlaylistId by remember { mutableStateOf("__ALL__") }

    val slots = remember {
        mutableStateListOf<TvMultiSlot>().apply {
            if (initialChannel != null) {
                val g = liveGames.firstOrNull { initialChannel.name.contains(it.awayTeam.abbreviation, ignoreCase = true) && initialChannel.name.contains(it.homeTeam.abbreviation, ignoreCase = true) }
                add(TvMultiSlot(channel = initialChannel, game = g))
            }
            if (secondaryInitialChannel != null && secondaryInitialChannel.id != initialChannel?.id) {
                val g = liveGames.firstOrNull { it.id == secondaryInitialGameId }
                add(TvMultiSlot(channel = secondaryInitialChannel, backupQueue = secondaryBackupQueue, game = g))
            }
        }
    }

    // Never build a 10k-50k channel index or group playlists synchronously on the Compose UI thread!
    // Reuses AppContainer's shared StateFlow snapshot when provided; otherwise builds off-main on Dispatchers.Default.
    var fallbackIndex by remember { mutableStateOf(BroadcastMatcher.buildIndex(emptyList())) }
    var playlists by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    LaunchedEffect(allChannels, sharedChannelIndex) {
        if (sharedChannelIndex == null) {
            fallbackIndex = withContext(Dispatchers.Default) { BroadcastMatcher.buildIndex(allChannels) }
        }
        playlists = withContext(Dispatchers.Default) {
            allChannels.groupBy { it.playlistId }
                .map { (id, list) -> id to (list.firstOrNull()?.playlistName?.ifBlank { "Playlist" } ?: "Playlist") }
                .sortedBy { it.second.lowercase() }
        }
    }
    val channelIndex = sharedChannelIndex ?: fallbackIndex

    // Respect provider limits and avoid decoder exhaustion on low-memory TV hardware.
    val lowMemoryDevice = remember(context) {
        (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice == true
    }
    val maxAllowed = minOf((maxProviderConnections ?: 4).coerceAtLeast(1), if (lowMemoryDevice) 2 else 4)
    val slotCap = if (mode == TvMultiLayoutMode.DUAL) 2 else 4
    val overLimit = slots.size > maxAllowed

    BackHandler {
        if (pickerTargetSlot != null) pickerTargetSlot = null else onBack()
    }

    Box(modifier = Modifier.fillMaxSize().background(TvTokens.Background)) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = TvTokens.GutterLg, vertical = TvTokens.GutterMd),
                verticalArrangement = Arrangement.spacedBy(TvTokens.GutterMd)
            ) {
                // Stitch Multiview Header: ‹ Multiview · N active streams | 2×2 Grid · 1+3 Focus · Audio: Pane N · Clock
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TvCornerPill("Multiview", icon = null, onClick = onBack)
                        Text(
                            text = "${slots.size} active stream${if (slots.size == 1) "" else "s"} · $maxAllowed max${if (lowMemoryDevice) " (device RAM)" else ""}",
                            style = TabularTextStyles.clock,
                            fontSize = 13.sp,
                            color = if (overLimit) TvTokens.Tertiary else TvTokens.OnSurfaceVariant
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TvStitchFilterPill("2×2 Grid", mode == TvMultiLayoutMode.QUAD) {
                            mode = TvMultiLayoutMode.QUAD
                            onLayoutChanged(MultiviewLayout.GRID_BORDERED)
                        }
                        TvStitchFilterPill("1+3 Focus", mode == TvMultiLayoutMode.FOCUS) {
                            mode = TvMultiLayoutMode.FOCUS
                            onLayoutChanged(MultiviewLayout.FOCUS)
                        }
                        TvStitchFilterPill("Side-by-Side", mode == TvMultiLayoutMode.DUAL) {
                            mode = TvMultiLayoutMode.DUAL
                            onLayoutChanged(MultiviewLayout.SIDE_BY_SIDE)
                        }
                        TvStatusScrimPill(
                            text = "Audio: Pane ${activeAudioIndex + 1}",
                            dotColor = TvTokens.Verified,
                            alpha = 1f
                        )
                        if (slots.size < minOf(slotCap, maxAllowed)) {
                            TvCornerPill("+ Add", primary = true) { pickerTargetSlot = -1 }
                        }
                    }
                }

                // Exact Mockup Layout Grids
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (mode) {
                        TvMultiLayoutMode.DUAL -> {
                            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                for (i in 0 until 2) {
                                    TvMultiSlotTile(
                                        index = i,
                                        slot = slots.getOrNull(i),
                                        isAudioActive = activeAudioIndex == i,
                                        cap720p = i > 0,
                                        context = context,
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                        onSelectAudio = { activeAudioIndex = i },
                                        onAddOrSwitch = {
                                            if (i < slots.size || slots.size < minOf(slotCap, maxAllowed)) {
                                                pickerTargetSlot = if (i < slots.size) i else -1
                                            }
                                        },
                                        onExpand = {
                                            slots.getOrNull(i)?.let { s ->
                                                onExpandToFullscreen(s.channel, s.backupQueue.ifEmpty { listOf(s.channel) }, s.game?.displayMatchup ?: s.channel.name)
                                            }
                                        },
                                        onRemove = {
                                            if (i < slots.size) {
                                                slots.removeAt(i)
                                                if (activeAudioIndex >= slots.size) activeAudioIndex = (slots.size - 1).coerceAtLeast(0)
                                            }
                                        },
                                        onStreamError = {
                                            slots.getOrNull(i)?.let { cur ->
                                                val nextIdx = cur.attemptIndex + 1
                                                if (nextIdx < cur.backupQueue.size) {
                                                    slots[i] = cur.copy(channel = cur.backupQueue[nextIdx], attemptIndex = nextIdx)
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        TvMultiLayoutMode.QUAD -> {
                            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                for (row in 0 until 2) {
                                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        for (col in 0 until 2) {
                                            val i = row * 2 + col
                                            TvMultiSlotTile(
                                                index = i,
                                                slot = slots.getOrNull(i),
                                                isAudioActive = activeAudioIndex == i,
                                                cap720p = i > 0,
                                                context = context,
                                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                                onSelectAudio = { activeAudioIndex = i },
                                                onAddOrSwitch = {
                                            if (i < slots.size || slots.size < minOf(slotCap, maxAllowed)) {
                                                pickerTargetSlot = if (i < slots.size) i else -1
                                            }
                                        },
                                                onExpand = {
                                                    slots.getOrNull(i)?.let { s ->
                                                        onExpandToFullscreen(s.channel, s.backupQueue.ifEmpty { listOf(s.channel) }, s.game?.displayMatchup ?: s.channel.name)
                                                    }
                                                },
                                                onRemove = {
                                                    if (i < slots.size) {
                                                        slots.removeAt(i)
                                                        if (activeAudioIndex >= slots.size) activeAudioIndex = (slots.size - 1).coerceAtLeast(0)
                                                    }
                                                },
                                                onStreamError = {
                                                    slots.getOrNull(i)?.let { cur ->
                                                        val nextIdx = cur.attemptIndex + 1
                                                        if (nextIdx < cur.backupQueue.size) {
                                                            slots[i] = cur.copy(channel = cur.backupQueue[nextIdx], attemptIndex = nextIdx)
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        TvMultiLayoutMode.FOCUS -> {
                            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                // Main 2/3 focus stream
                                TvMultiSlotTile(
                                    index = 0,
                                    slot = slots.getOrNull(0),
                                    isAudioActive = activeAudioIndex == 0,
                                    cap720p = false,
                                    context = context,
                                    modifier = Modifier.weight(0.66f).fillMaxHeight(),
                                    onSelectAudio = { activeAudioIndex = 0 },
                                    onAddOrSwitch = {
                                        if (slots.isNotEmpty() || slots.size < minOf(slotCap, maxAllowed)) {
                                            pickerTargetSlot = if (slots.isNotEmpty()) 0 else -1
                                        }
                                    },
                                    onExpand = {
                                        slots.getOrNull(0)?.let { s ->
                                            onExpandToFullscreen(s.channel, s.backupQueue.ifEmpty { listOf(s.channel) }, s.game?.displayMatchup ?: s.channel.name)
                                        }
                                    },
                                    onRemove = {
                                        if (slots.isNotEmpty()) {
                                            slots.removeAt(0)
                                            activeAudioIndex = 0
                                        }
                                    },
                                    onStreamError = {
                                        slots.getOrNull(0)?.let { cur ->
                                            val nextIdx = cur.attemptIndex + 1
                                            if (nextIdx < cur.backupQueue.size) {
                                                slots[0] = cur.copy(channel = cur.backupQueue[nextIdx], attemptIndex = nextIdx)
                                            }
                                        }
                                    }
                                )
                                // Right 1/3 vertical column of 3 secondary streams
                                Column(Modifier.weight(0.34f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    for (i in 1..3) {
                                        TvMultiSlotTile(
                                            index = i,
                                            slot = slots.getOrNull(i),
                                            isAudioActive = activeAudioIndex == i,
                                            cap720p = true,
                                            context = context,
                                            modifier = Modifier.weight(1f).fillMaxWidth(),
                                            onSelectAudio = { activeAudioIndex = i },
                                            onAddOrSwitch = {
                                            if (i < slots.size || slots.size < minOf(slotCap, maxAllowed)) {
                                                pickerTargetSlot = if (i < slots.size) i else -1
                                            }
                                        },
                                            onExpand = {
                                                slots.getOrNull(i)?.let { s ->
                                                    onExpandToFullscreen(s.channel, s.backupQueue.ifEmpty { listOf(s.channel) }, s.game?.displayMatchup ?: s.channel.name)
                                                }
                                            },
                                            onRemove = {
                                                if (i < slots.size) {
                                                    slots.removeAt(i)
                                                    if (activeAudioIndex >= slots.size) activeAudioIndex = (slots.size - 1).coerceAtLeast(0)
                                                }
                                            },
                                            onStreamError = {
                                                slots.getOrNull(i)?.let { cur ->
                                                    val nextIdx = cur.attemptIndex + 1
                                                    if (nextIdx < cur.backupQueue.size) {
                                                        slots[i] = cur.copy(channel = cur.backupQueue[nextIdx], attemptIndex = nextIdx)
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "OK on any stream moves audio focus · Switching a single slot keeps the other streams playing uninterrupted.",
                    fontSize = 11.5.sp,
                    color = Color.White.copy(alpha = 0.65f)
                )
            }

            // Clean-sheet Live Game / Channel Picker Overlay
            val targetIdx = pickerTargetSlot
            if (targetIdx != null) {
                TvMultiviewPickerOverlay(
                    liveGames = liveGames.filter { it.isLive || it.isUpcoming },
                    allChannels = allChannels,
                    playlists = playlists,
                    channelIndex = channelIndex,
                    pickerTabLive = pickerTabLive,
                    selectedPlaylistId = pickerPlaylistId,
                    onTabChange = { pickerTabLive = it },
                    onPlaylistChange = { pickerPlaylistId = it },
                    onPickChannel = { ch, backups, game ->
                        val newSlot = TvMultiSlot(channel = ch, backupQueue = backups, game = game)
                        if (targetIdx in slots.indices) {
                            slots[targetIdx] = newSlot
                        } else if (slots.size < minOf(slotCap, maxAllowed)) {
                            slots.add(newSlot)
                        }
                        pickerTargetSlot = null
                    },
                    onClose = { pickerTargetSlot = null }
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun TvMultiSlotTile(
    index: Int,
    slot: TvMultiSlot?,
    isAudioActive: Boolean,
    cap720p: Boolean,
    context: android.content.Context,
    modifier: Modifier = Modifier,
    onSelectAudio: () -> Unit,
    onAddOrSwitch: () -> Unit,
    onExpand: () -> Unit,
    onRemove: () -> Unit,
    onStreamError: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = remember { RoundedCornerShape(18.dp) }
    val fallbackTint = when (index % 4) {
        0 -> Color(0xFF552583)
        1 -> Color(0xFFEF0107)
        2 -> Color(0xFF203731)
        else -> Color(0xFF0038A8)
    }
    val tint = slot?.game?.awayTeam?.colorHex?.let { parseHexColor(it, fallbackTint) } ?: fallbackTint

    if (slot == null) {
        // Empty pane styled after Stitch Multiview card
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(TvTokens.RadiusXl))
                .background(
                    Brush.linearGradient(
                        listOf(darkenColor(tint, 0.55f), TvTokens.SurfaceContainerLow)
                    )
                )
                .border(
                    width = if (focused) 2.dp else 1.dp,
                    color = if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant,
                    shape = RoundedCornerShape(TvTokens.RadiusXl)
                )
                .tvFocusableClick(onClick = onAddOrSwitch, onFocusedChange = { focused = it })
                .padding(18.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    Icons.Rounded.Add,
                    contentDescription = "Add stream",
                    tint = if (focused) TvTokens.Primary else TvTokens.OnSurfaceVariant,
                    modifier = Modifier.size(30.dp)
                )
                Text(
                    text = "Add Stream",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = TvTokens.OnSurface
                )
                Text(
                    text = "Press OK to pick a live game or channel",
                    fontSize = 12.sp,
                    color = TvTokens.OnSurfaceVariant
                )
            }
        }
        return
    }

    // Active ExoPlayer tile (isolated per slot UID so switching another tile NEVER restarts this one!)
    val player = remember(slot.uid, slot.channel.streamUrl) {
        val trackSelector = DefaultTrackSelector(context).apply {
            if (cap720p) {
                setParameters(buildUponParameters().setMaxVideoSize(1280, 720))
            }
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(4_000, 12_000, 1_500, 2_500)
            .build()
        val dataSourceFactory = OkHttpDataSource.Factory(NetworkModule.streamingOkHttpClient)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
        ExoPlayer.Builder(context)
            .setTrackSelector(trackSelector)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
            .apply {
                val url = slot.channel.streamUrl
                val item = MediaItem.Builder()
                    .setUri(Uri.parse(url))
                    .apply {
                        if (url.contains(".m3u8", ignoreCase = true)) setMimeType(MimeTypes.APPLICATION_M3U8)
                    }
                    .build()
                setMediaItem(item)
                volume = if (isAudioActive) 1f else 0f
                playWhenReady = true
                addListener(object : Player.Listener {
                    override fun onPlayerError(error: PlaybackException) {
                        onStreamError()
                    }
                })
                prepare()
            }
    }

    LaunchedEffect(isAudioActive) {
        player.volume = if (isAudioActive) 1f else 0f
    }

    DisposableEffect(player) {
        onDispose { player.release() }
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(Color(0xFF090E18))
            .border(
                width = if (focused || isAudioActive) 2.5.dp else 1.dp,
                color = when {
                    focused -> Color.White
                    isAudioActive -> Color.White.copy(alpha = 0.85f)
                    else -> Color.White.copy(alpha = 0.16f)
                },
                shape = shape
            )
            .tvFocusableClick(onClick = onSelectAudio, onFocusedChange = { focused = it })
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    this.player = player
                }
            },
            update = { view ->
                if (view.player !== player) view.player = player
            },
            modifier = Modifier.fillMaxSize()
        )

        // Subtle top & bottom gradient scrims for crisp legibility over live video
        Box(
            Modifier
                .fillMaxWidth()
                .height(60.dp)
                .align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)))
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(78.dp)
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))))
        )

        // Top badges: Live clock pill (left) + Channel/4K pill (right) matching Stitch Multiview
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TvStatusScrimPill(
                text = slot.game?.let { "${it.league.label} · ${if (it.isLive) it.shortDetail else it.formattedLocalStartTime()}" } ?: "LIVE",
                dotColor = TvTokens.Live,
                alpha = 0.90f
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(TvTokens.RadiusFull))
                    .background(TvTokens.SurfaceContainerLowest.copy(alpha = 0.90f))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                if (isAudioActive) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = null,
                        tint = TvTokens.Verified,
                        modifier = Modifier.size(13.dp)
                    )
                }
                Text(
                    text = "${slot.channel.name.take(18)} · ${tvChannelQualityTag(slot.channel.name)}",
                    fontFamily = TvTokens.MonoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isAudioActive) TvTokens.Verified else TvTokens.OnSurface,
                    maxLines = 1
                )
            }
        }

        // Bottom metadata + compact action icons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = slot.game?.displayMatchup ?: slot.channel.name,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Black,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = slot.game?.let { g ->
                        if (g.isUpcoming) g.formattedLocalStartTime()
                        else "${g.awayTeam.score}–${g.homeTeam.score} · ${g.shortDetail.ifBlank { "Live" }}"
                    } ?: slot.channel.playlistName.ifBlank { "Live TV" },
                    style = TabularTextStyles.clock,
                    fontSize = 11.sp,
                    color = Color.White.copy(alpha = 0.82f),
                    maxLines = 1
                )
            }
            if (focused || isAudioActive) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    TvTileMiniBtn(Icons.Rounded.SwapHoriz, "Switch", onAddOrSwitch)
                    TvTileMiniBtn(Icons.Rounded.Fullscreen, "Expand", onExpand)
                    TvTileMiniBtn(Icons.Rounded.Close, "Remove", onRemove)
                }
            }
        }
    }
}

@Composable
private fun TvTileMiniBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (focused) Color.White else Color.Black.copy(alpha = 0.62f))
            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it }),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, desc, tint = if (focused) Color.Black else Color.White, modifier = Modifier.size(15.dp))
    }
}

@Composable
private fun TvMultiPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> ApexColors.PrimaryCta
        selected -> Color.White
        else -> Color.Black.copy(alpha = 0.45f)
    }
    val fg = if (focused || selected) Color(0xFF0A0E16) else Color.White.copy(alpha = 0.88f)
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .background(bg)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.16f),
                shape = RoundedCornerShape(22.dp)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 13.dp, vertical = 7.dp)
    ) {
        Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = fg, maxLines = 1)
    }
}

@Composable
private fun TvMultiviewPickerOverlay(
    liveGames: List<Game>,
    allChannels: List<IptvChannel>,
    playlists: List<Pair<String, String>>,
    channelIndex: BroadcastMatcher.ChannelIndex,
    pickerTabLive: Boolean,
    selectedPlaylistId: String,
    onTabChange: (Boolean) -> Unit,
    onPlaylistChange: (String) -> Unit,
    onPickChannel: (IptvChannel, List<IptvChannel>, Game?) -> Unit,
    onClose: () -> Unit
) {
    var filtered by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }
    LaunchedEffect(selectedPlaylistId, allChannels) {
        filtered = withContext(Dispatchers.Default) {
            val base = if (selectedPlaylistId == "__ALL__") allChannels
            else allChannels.filter { it.playlistId == selectedPlaylistId }
            base.take(120)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(36.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF0C121E))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Pick Stream", fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color.White)
                    TvMultiPill("Live Games (${liveGames.size})", selected = pickerTabLive) { onTabChange(true) }
                    TvMultiPill("Channels", selected = !pickerTabLive) { onTabChange(false) }
                }
                TvMultiPill("Close", selected = false, onClick = onClose)
            }

            if (!pickerTabLive) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { TvMultiPill("All Playlists", selected = selectedPlaylistId == "__ALL__") { onPlaylistChange("__ALL__") } }
                    items(playlists, key = { it.first }) { (id, name) ->
                        TvMultiPill(name, selected = selectedPlaylistId == id) { onPlaylistChange(id) }
                    }
                }
            }

            if (pickerTabLive) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                    itemsIndexed(liveGames.chunked(2), key = { i, r -> "mvg_${r.first().id}_$i" }) { _, row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (k in 0 until 2) {
                                val g = row.getOrNull(k)
                                if (g != null) {
                                    var focused by remember { mutableStateOf(false) }
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (focused) Color.White else Color.White.copy(alpha = 0.08f))
                                            .border(1.dp, if (focused) Color.White else Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                                            .tvFocusableClick(
                                                onClick = {
                                                    val matches = BroadcastMatcher.matchGameIndexed(g, channelIndex)
                                                    val best = matches.firstOrNull()?.channel
                                                    if (best != null) {
                                                        onPickChannel(best, matches.map { it.channel }, g)
                                                    }
                                                },
                                                onFocusedChange = { focused = it }
                                            )
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(g.displayMatchup, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = if (focused) Color.Black else Color.White)
                                            Text("${g.league.label} • ${if (g.isLive) g.shortDetail else g.formattedLocalStartTime()}", fontSize = 11.sp, color = if (focused) Color.Black.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.65f))
                                        }
                                        Text("+ Add", fontSize = 11.sp, fontWeight = FontWeight.Black, color = if (focused) Color.Black else ApexColors.PrimaryCta)
                                    }
                                } else Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                    itemsIndexed(filtered.chunked(2), key = { i, r -> "mvc_${r.first().id}_$i" }) { _, row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (k in 0 until 2) {
                                val ch = row.getOrNull(k)
                                if (ch != null) {
                                    var focused by remember { mutableStateOf(false) }
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (focused) Color.White else Color.White.copy(alpha = 0.08f))
                                            .border(1.dp, if (focused) Color.White else Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                                            .tvFocusableClick(
                                                onClick = { onPickChannel(ch, listOf(ch), null) },
                                                onFocusedChange = { focused = it }
                                            )
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        TvSmallLogo(ch.logoUrl, size = 28.dp, fallbackLabel = ch.name)
                                        Column(Modifier.weight(1f)) {
                                            Text(ch.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (focused) Color.Black else Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${ch.playlistName} • ${ch.groupTitle}", fontSize = 10.5.sp, color = if (focused) Color.Black.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                } else Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

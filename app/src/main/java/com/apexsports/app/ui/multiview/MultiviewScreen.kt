package com.apexsports.app.ui.multiview

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LiveTv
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
import androidx.media3.common.C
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
import com.apexsports.app.BuildConfig
import com.apexsports.app.core.NetworkModule
import com.apexsports.app.domain.matcher.BroadcastMatcher
import com.apexsports.app.domain.model.ChannelMatch
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.MultiviewLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.UUID

private data class MultiviewSlot(
    val uid: String = UUID.randomUUID().toString().take(8),
    val channel: IptvChannel,
    val backupQueue: List<IptvChannel> = emptyList(),
    val backupAttemptIndex: Int = 0,
    val gameId: String? = null,
    val audioOnly: Boolean = false
)

@OptIn(UnstableApi::class)
@Composable
fun MultiviewScreen(
    initialChannel: IptvChannel?,
    secondaryInitialChannel: IptvChannel? = null,
    secondaryInitialGameId: String? = null,
    secondaryBackupQueue: List<IptvChannel> = emptyList(),
    allChannels: List<IptvChannel>,
    liveGames: List<Game> = emptyList(),
    initialLayout: MultiviewLayout = MultiviewLayout.AUTO,
    onLayoutChanged: (MultiviewLayout) -> Unit = {},
    onExpandToFullscreen: ((IptvChannel, List<IptvChannel>, String) -> Unit)? = null,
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
                add(
                    MultiviewSlot(
                        channel = secondaryInitialChannel,
                        backupQueue = secondaryBackupQueue,
                        gameId = secondaryInitialGameId
                    )
                )
            }
        }
    }
    var activeAudioIndex by remember { mutableIntStateOf(0) }
    var layout by remember(initialLayout) { mutableStateOf(initialLayout) }
    var pickingSlotIndex by remember { mutableStateOf<Int?>(null) } // null = closed, -1 = add new
    var pickerTabIsLive by remember { mutableStateOf(liveGames.isNotEmpty()) }
    var slotActionIndex by remember { mutableStateOf<Int?>(null) }
    var pendingDecoderWarning by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pickerQuery by remember { mutableStateOf("") }
    var pickerPlaylistId by remember { mutableStateOf("__ALL__") }
    var filteredChannels by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }
    var liveMatchesMap by remember { mutableStateOf<Map<String, List<ChannelMatch>>>(emptyMap()) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val channelIndex = remember(allChannels) { BroadcastMatcher.buildIndex(allChannels) }

    val availablePlaylists = remember(allChannels) {
        allChannels
            .groupBy { it.playlistId }
            .map { (id, list) ->
                Triple(id, list.firstOrNull()?.playlistName?.ifBlank { "Playlist" } ?: "Playlist", list.size)
            }
            .sortedBy { it.second.lowercase() }
    }

    LaunchedEffect(statusBanner) {
        if (statusBanner != null) {
            delay(2_600L)
            statusBanner = null
        }
    }

    // Proper Back navigation on both TV remotes and Mobile!
    BackHandler {
        when {
            pendingDecoderWarning != null -> pendingDecoderWarning = null
            slotActionIndex != null -> slotActionIndex = null
            pickingSlotIndex != null -> {
                pickingSlotIndex = null
                pickerQuery = ""
            }
            else -> onBack()
        }
    }

    // Off-UI-thread matching for the Live Games picker tab
    LaunchedEffect(pickingSlotIndex, pickerTabIsLive, liveGames, channelIndex) {
        if (pickingSlotIndex == null || !pickerTabIsLive) return@LaunchedEffect
        if (channelIndex.isEmpty || liveGames.isEmpty()) {
            liveMatchesMap = emptyMap()
            return@LaunchedEffect
        }
        liveMatchesMap = withContext(Dispatchers.Default) {
            liveGames.filter { it.isLive || it.isUpcoming }
                .take(30)
                .associate { g -> g.id to BroadcastMatcher.matchGameIndexed(g, channelIndex) }
        }
    }

    // Off-UI-thread debounced channel filtering so 60k+ playlists stay silky smooth on Onn 4K TV boxes!
    LaunchedEffect(pickingSlotIndex, pickerTabIsLive, pickerQuery, pickerPlaylistId, allChannels) {
        if (pickingSlotIndex == null || pickerTabIsLive) return@LaunchedEffect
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

    val players = remember { mutableMapOf<String, ExoPlayer>() }
    val trackSelectors = remember { mutableMapOf<String, DefaultTrackSelector>() }

    fun getOrCreatePlayerFor(slot: MultiviewSlot, isSecondary: Boolean): ExoPlayer {
        players[slot.uid]?.let { return it }
        val channel = slot.channel
        val trackSelector = DefaultTrackSelector(context).apply {
            val builder = buildUponParameters()
            if (slot.audioOnly) {
                builder.setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            } else if (isSecondary) {
                // Prefer <=720p on secondary streams to stay well within low-RAM TV decoder limits
                builder.setMaxVideoSize(1280, 720)
            }
            setParameters(builder)
        }
        trackSelectors[slot.uid] = trackSelector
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

    fun releaseSlotPlayer(uid: String) {
        players.remove(uid)?.release()
        trackSelectors.remove(uid)
    }

    fun setSlotAudioOnly(idx: Int, audioOnly: Boolean) {
        if (idx !in slots.indices) return
        val slot = slots[idx]
        trackSelectors[slot.uid]?.let { sel ->
            sel.setParameters(
                sel.buildUponParameters().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, audioOnly)
            )
        }
        slots[idx] = slot.copy(audioOnly = audioOnly)
        statusBanner = if (audioOnly) "${slot.channel.name}: Audio Only" else "${slot.channel.name}: Video restored"
    }

    fun tryFailoverSlot(uid: String) {
        val idx = slots.indexOfFirst { it.uid == uid }
        if (idx < 0) return
        val slot = slots[idx]
        val nextIdx = slot.backupAttemptIndex + 1
        val candidates = slot.backupQueue.filter { it.id != slot.channel.id }
        val nextChannel = candidates.getOrNull(nextIdx - 1) ?: return
        releaseSlotPlayer(uid)
        slots[idx] = slot.copy(
            channel = nextChannel,
            backupAttemptIndex = nextIdx
        )
        statusBanner = "Failover → ${nextChannel.name}"
    }

    fun addOrReplaceSlotWithGuard(targetIdx: Int, newSlot: MultiviewSlot) {
        val applyAction = {
            if (targetIdx == -1 && slots.size < 4) {
                slots.add(newSlot)
            } else if (targetIdx in slots.indices) {
                val old = slots[targetIdx]
                releaseSlotPlayer(old.uid)
                slots[targetIdx] = newSlot
            }
            pickingSlotIndex = null
            pickerQuery = ""
        }
        // Hardware decoder guardrail on Android TV when adding a 3rd or 4th simultaneous video stream
        if (BuildConfig.IS_TV && targetIdx == -1 && slots.size >= 2) {
            pendingDecoderWarning = applyAction
        } else {
            applyAction()
        }
    }

    // Keep audio strictly on the selected slot
    LaunchedEffect(activeAudioIndex, slots.toList()) {
        slots.forEachIndexed { idx, slot ->
            players[slot.uid]?.volume = if (idx == activeAudioIndex) 1f else 0f
        }
    }

    DisposableEffect(Unit) {
        val activity = context as? android.app.Activity
        val window = activity?.window
        val originalOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val insetsController = if (!BuildConfig.IS_TV && window != null) {
            WindowCompat.getInsetsController(window, window.decorView).also {
                it.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                it.hide(WindowInsetsCompat.Type.systemBars())
            }
        } else null
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = originalOrientation
            players.values.forEach { runCatching { it.release() } }
            players.clear()
            trackSelectors.clear()
        }
    }

    fun removeSlotAt(idx: Int) {
        if (idx !in slots.indices) return
        val removed = slots.removeAt(idx)
        releaseSlotPlayer(removed.uid)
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

    val gamesById = remember(liveGames) { liveGames.associateBy { it.id } }
    val overConnectionLimit = maxProviderConnections != null && slots.size > maxProviderConnections
    var controlsVisible by remember { mutableStateOf(true) }
    var controlsTick by remember { mutableStateOf(0) }

    LaunchedEffect(BuildConfig.IS_TV, controlsVisible, controlsTick, slots.size, pickingSlotIndex, slotActionIndex) {
        if (!BuildConfig.IS_TV && controlsVisible && slots.isNotEmpty() && pickingSlotIndex == null && slotActionIndex == null) {
            delay(4_500L)
            controlsVisible = false
        }
    }

    val multiviewToolbar: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (BuildConfig.IS_TV) Color(0xFF0E1015) else Color(0xCC06120E))
                .border(0.5.dp, Color.White.copy(alpha = 0.12f))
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
                    text = statusBanner
                        ?: if (overConnectionLimit) "Exceeds provider limit ($maxProviderConnections conn.)"
                        else if (BuildConfig.IS_TV) "OK selects audio • OK again for Menu / Fullscreen / Audio Only"
                        else "Tap tile for audio • Tap again for menu",
                    color = when {
                        statusBanner != null -> Color(0xFF34D399)
                        overConnectionLimit -> Color(0xFFFFD60A)
                        else -> Color(0xFFB5C4BD)
                    },
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            MvFocusPill(icon = Icons.Rounded.GridView, label = layout.label) {
                val all = MultiviewLayout.entries
                val next = all[(all.indexOf(layout) + 1) % all.size]
                layout = next
                onLayoutChanged(next)
                controlsTick++
            }
            if (slots.size < 4) {
                MvFocusPill(icon = Icons.Rounded.Add, label = "Add", emphasized = true) {
                    pickerTabIsLive = liveGames.isNotEmpty()
                    pickingSlotIndex = -1
                    controlsTick++
                }
            }
        }
    }

    // 100% edge-to-edge container on mobile; docked toolbar on TV
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(if (BuildConfig.IS_TV) Modifier.safeDrawingPadding() else Modifier)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (BuildConfig.IS_TV) {
                multiviewToolbar()
            }

            // Video Grid (landscape-aware AUTO layout so 2 streams sit SIDE_BY_SIDE!)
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
                            MvFocusPill(icon = Icons.Rounded.Add, label = "Add Stream", emphasized = true) {
                                pickerTabIsLive = liveGames.isNotEmpty()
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
                                liveGame = slot.gameId?.let { gamesById[it] },
                                player = getOrCreatePlayerFor(slot, idx > 0),
                                hasAudio = idx == activeAudioIndex,
                                borderWidth = borderDp,
                                onOk = { handleTileOk(idx) },
                                onOpenMenu = { slotActionIndex = idx },
                                onAutoFailover = { tryFailoverSlot(slot.uid) },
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
                                liveGame = slot.gameId?.let { gamesById[it] },
                                player = getOrCreatePlayerFor(slot, idx > 0),
                                hasAudio = idx == activeAudioIndex,
                                borderWidth = borderDp,
                                onOk = { handleTileOk(idx) },
                                onOpenMenu = { slotActionIndex = idx },
                                onAutoFailover = { tryFailoverSlot(slot.uid) },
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
                            liveGame = mainSlot.gameId?.let { gamesById[it] },
                            player = getOrCreatePlayerFor(mainSlot, false),
                            hasAudio = true,
                            borderWidth = borderDp,
                            onOk = { slotActionIndex = safeMainIdx },
                            onOpenMenu = { slotActionIndex = safeMainIdx },
                            onAutoFailover = { tryFailoverSlot(mainSlot.uid) },
                            modifier = Modifier.weight(2f).fillMaxWidth()
                        )
                        Row(Modifier.weight(1f).fillMaxWidth()) {
                            slots.forEachIndexed { idx, slot ->
                                if (idx != safeMainIdx) {
                                    MultiviewTile(
                                        slot = slot,
                                        liveGame = slot.gameId?.let { gamesById[it] },
                                        player = getOrCreatePlayerFor(slot, true),
                                        hasAudio = false,
                                        borderWidth = borderDp,
                                        onOk = { activeAudioIndex = idx },
                                        onOpenMenu = { slotActionIndex = idx },
                                        onAutoFailover = { tryFailoverSlot(slot.uid) },
                                        modifier = Modifier.weight(1f).fillMaxHeight()
                                    )
                                }
                            }
                        }
                    }
                }

                else -> {
                    Column(Modifier.fillMaxSize()) {
                        val top = slots.take(2)
                        val bottom = slots.drop(2)
                        Row(Modifier.weight(1f).fillMaxWidth()) {
                            top.forEachIndexed { idx, slot ->
                                MultiviewTile(
                                    slot = slot,
                                    liveGame = slot.gameId?.let { gamesById[it] },
                                    player = getOrCreatePlayerFor(slot, idx > 0),
                                    hasAudio = idx == activeAudioIndex,
                                    borderWidth = borderDp,
                                    onOk = { handleTileOk(idx) },
                                    onOpenMenu = { slotActionIndex = idx },
                                    onAutoFailover = { tryFailoverSlot(slot.uid) },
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
                                        liveGame = slot.gameId?.let { gamesById[it] },
                                        player = getOrCreatePlayerFor(slot, true),
                                        hasAudio = idx == activeAudioIndex,
                                        borderWidth = borderDp,
                                        onOk = { handleTileOk(idx) },
                                        onOpenMenu = { slotActionIndex = idx },
                                        onAutoFailover = { tryFailoverSlot(slot.uid) },
                                        modifier = Modifier.weight(1f).fillMaxHeight()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Hardware Decoder Guardrail Warning (TV boxes adding 3rd or 4th stream)
            pendingDecoderWarning?.let { proceed ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .width(400.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xF511151C))
                            .border(1.dp, Color(0xFFFFD60A).copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Adding stream #${slots.size + 1}",
                            color = Color(0xFFFFD60A),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Many budget Android TV boxes (such as Onn 4K) only decode 2–3 smooth video streams at once. You can switch any tile to Audio Only from its OK menu if decoding slows down.",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 12.5.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MvFocusPill(Icons.Rounded.Add, "Add Anyway", emphasized = true) {
                                pendingDecoderWarning = null
                                proceed()
                            }
                            MvFocusPill(Icons.Rounded.Close, "Cancel") {
                                pendingDecoderWarning = null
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
                val linkedGame = targetSlot.gameId?.let { gamesById[it] }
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
                            .width(350.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xF511151C))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = linkedGame?.displayMatchup ?: targetSlot.channel.name,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = listOfNotNull(
                                targetSlot.channel.name,
                                targetSlot.channel.playlistName.takeIf { it.isNotBlank() }
                            ).joinToString(" • "),
                            color = Color(0xFF60A5FA),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        onExpandToFullscreen?.let { expand ->
                            MvMenuRow(Icons.Rounded.Fullscreen, "Expand to Fullscreen") {
                                val queue = (listOf(targetSlot.channel) + targetSlot.backupQueue).distinctBy { it.id }
                                val label = linkedGame?.displayMatchup ?: targetSlot.channel.name
                                slotActionIndex = null
                                expand(targetSlot.channel, queue, label)
                            }
                        }
                        MvMenuRow(Icons.Rounded.SwapHoriz, "Replace Channel / Game") {
                            slotActionIndex = null
                            pickerTabIsLive = liveGames.isNotEmpty()
                            pickingSlotIndex = idx
                        }
                        MvMenuRow(
                            if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            if (isPaused) "Resume Stream" else "Pause Stream"
                        ) {
                            if (isPaused) targetPlayer?.play() else targetPlayer?.pause()
                            slotActionIndex = null
                        }
                        MvMenuRow(
                            if (targetSlot.audioOnly) Icons.Rounded.LiveTv else Icons.AutoMirrored.Rounded.VolumeUp,
                            if (targetSlot.audioOnly) "Restore Video" else "Audio Only (Saves Decoder)"
                        ) {
                            setSlotAudioOnly(idx, !targetSlot.audioOnly)
                            slotActionIndex = null
                        }
                        if (slots.size >= 2) {
                            MvMenuRow(Icons.Rounded.GridView, "Focus Layout (Make Main)") {
                                activeAudioIndex = idx
                                layout = MultiviewLayout.FOCUS
                                onLayoutChanged(MultiviewLayout.FOCUS)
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

            // Channel & Live Games Picker Overlay!
            if (pickingSlotIndex != null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xF70B0E14))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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

                    // Live Games vs All Channels tabs
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MvPlaylistChip(
                            label = "Live Games (${liveGames.count { it.isLive }})",
                            selected = pickerTabIsLive
                        ) { pickerTabIsLive = true }
                        MvPlaylistChip(
                            label = "All Channels (${allChannels.size})",
                            selected = !pickerTabIsLive
                        ) { pickerTabIsLive = false }
                    }

                    if (pickerTabIsLive) {
                        val activeLive = remember(liveGames) { liveGames.filter { it.isLive || it.isUpcoming }.take(30) }
                        if (activeLive.isEmpty()) {
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Text("No live games loaded right now. Switch to All Channels.", color = Color(0xFF8E8E93))
                            }
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                                itemsIndexed(activeLive, key = { i, g -> "mvg_${g.compositeKey}_$i" }) { _, g ->
                                    val matches = liveMatchesMap[g.id].orEmpty()
                                    val best = matches.firstOrNull()
                                    MvLiveGamePickerRow(g, best?.channel?.name) {
                                        if (best != null) {
                                            addOrReplaceSlotWithGuard(
                                                targetIdx = pickingSlotIndex ?: -1,
                                                newSlot = MultiviewSlot(
                                                    channel = best.channel,
                                                    backupQueue = matches.map { it.channel },
                                                    gameId = g.id
                                                )
                                            )
                                        } else {
                                            statusBanner = "No matching IPTV channel for ${g.displayMatchup}"
                                        }
                                    }
                                }
                            }
                        }
                    } else {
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

                        val mvFocusManager = LocalFocusManager.current
                        val mvKeyboard = LocalSoftwareKeyboardController.current
                        OutlinedTextField(
                            value = pickerQuery,
                            onValueChange = { pickerQuery = it },
                            placeholder = { Text("Search channels...", color = Color(0xFF8E8E93)) },
                            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Color(0xFF8E8E93)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = {
                                mvKeyboard?.hide()
                                mvFocusManager.moveFocus(FocusDirection.Down)
                            }),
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    when (ev.key.nativeKeyCode) {
                                        android.view.KeyEvent.KEYCODE_DPAD_DOWN -> {
                                            mvKeyboard?.hide()
                                            mvFocusManager.moveFocus(FocusDirection.Down)
                                        }
                                        android.view.KeyEvent.KEYCODE_DPAD_UP -> {
                                            mvKeyboard?.hide()
                                            mvFocusManager.moveFocus(FocusDirection.Up)
                                        }
                                        else -> false
                                    }
                                }
                        )

                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                            itemsIndexed(filteredChannels, key = { idx, c -> "mv_${c.id}_$idx" }) { _, ch ->
                                MvChannelPickerRow(ch) {
                                    addOrReplaceSlotWithGuard(
                                        targetIdx = pickingSlotIndex ?: -1,
                                        newSlot = MultiviewSlot(channel = ch)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        // Mobile floating auto-hiding toolbar overlay (keeps 100% of phone screen edge-to-edge video!)
        if (!BuildConfig.IS_TV) {
            if (controlsVisible || slots.isEmpty()) {
                Box(modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth()) {
                    multiviewToolbar()
                }
            } else {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(18.dp))
                        .clickable {
                            controlsVisible = true
                            controlsTick++
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.GridView, null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Text("Controls", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun MvLiveGamePickerRow(game: Game, matchedChannelName: String?, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val bg = if (focused) Color.White else Color(0xFF151921)
    val fg = if (focused) Color.Black else Color.White
    val sub = if (focused) Color.Black.copy(alpha = 0.72f) else if (game.isLive) Color(0xFFFF6B4A) else Color(0xFF8E8E93)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(if (focused) 2.dp else 1.dp, if (focused) Color.White else Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (game.isUpcoming) game.displayMatchup else "${game.awayTeam.abbreviation} ${game.awayTeam.score} – ${game.homeTeam.score} ${game.homeTeam.abbreviation}",
                color = fg,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${game.league.label} • ${if (game.isLive) game.shortDetail else game.formattedLocalStartTime()}" +
                    (matchedChannelName?.let { " • $it" } ?: " • No channel match"),
                color = sub,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(Icons.Rounded.Add, null, tint = if (matchedChannelName != null) fg else fg.copy(alpha = 0.35f))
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
    liveGame: Game?,
    player: ExoPlayer,
    hasAudio: Boolean,
    borderWidth: androidx.compose.ui.unit.Dp,
    onOk: () -> Unit,
    onOpenMenu: () -> Unit,
    onAutoFailover: () -> Unit,
    modifier: Modifier = Modifier
) {
    val channel = slot.channel
    var focused by remember { mutableStateOf(false) }
    var tileError by remember(slot.uid, slot.channel.id) { mutableStateOf<String?>(null) }

    DisposableEffect(player, slot.uid, slot.channel.id) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED) {
                    tileError = "Decoder limit — open OK menu → Audio Only"
                } else {
                    if (slot.backupQueue.size > 1) {
                        onAutoFailover()
                    }
                    tileError = "Stream error — press OK for options"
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
        if (!slot.audioOnly) {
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
        } else {
            Box(Modifier.fillMaxSize().background(Color(0xFF0E141C)), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = Color(0xFF34D399), modifier = Modifier.size(30.dp))
                    Text("Audio Only", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Live Score Overlay Badge per tile (top-left) when linked to a game
        liveGame?.let { g ->
            val scoreText = if (g.isUpcoming) {
                "${g.awayTeam.abbreviation} @ ${g.homeTeam.abbreviation} • ${g.formattedLocalStartTime()}"
            } else {
                "${g.awayTeam.abbreviation} ${g.awayTeam.score} – ${g.homeTeam.score} ${g.homeTeam.abbreviation} • ${if (g.isLive) g.shortDetail else "Final"}"
            }
            Text(
                text = scoreText,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(0xC90B0E14))
                    .border(0.5.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(7.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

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

        // Sleek bottom status strip showing active audio + channel + OK cue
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

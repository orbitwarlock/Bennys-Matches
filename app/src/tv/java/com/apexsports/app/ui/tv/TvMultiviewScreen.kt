package com.apexsports.app.ui.tv

import android.app.ActivityManager
import android.content.Context
import android.graphics.Outline
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaCodecList
import android.net.Uri
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.apexsports.app.core.NetworkModule
import com.apexsports.app.core.isNonRetryableHttpStatus
import com.apexsports.app.core.resolveStreamMimeType
import com.apexsports.app.domain.matcher.BroadcastMatcher
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.MultiviewLayout
import com.apexsports.app.ui.theme.ApexColors
import com.apexsports.app.ui.theme.TabularTextStyles
import com.apexsports.app.ui.theme.parseHexColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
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

private enum class TvMultiTileHealth {
    CONNECTING,
    READY,
    RECONNECTING,
    ERROR
}

private data class TvMultiTileStatus(
    val health: TvMultiTileHealth = TvMultiTileHealth.CONNECTING,
    val message: String? = null
)

private data class TvMultiPlayerEntry(
    val player: ExoPlayer,
    val trackSelector: DefaultTrackSelector,
    var slot: TvMultiSlot,
    var boundUrl: String,
    var qualityProfileKey: String,
    var listener: Player.Listener
)

/**
 * Screen-owned Multiview ExoPlayer pool keyed by persistent [TvMultiSlot.uid].
 * Rearranging layouts, swapping another tile, or removing slot 0 never tears down
 * or restarts unaffected sibling streams.
 */
@OptIn(UnstableApi::class)
private class TvMultiviewPlayerPool(private val context: Context) {
    private val entries = LinkedHashMap<String, TvMultiPlayerEntry>()
    private val triedFallbackForChannel = HashMap<String, String>()
    val statuses = mutableStateMapOf<String, TvMultiTileStatus>()

    private val audioManager = context.getSystemService(AudioManager::class.java)
    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus = false
    private var ducked = false
    private var activeAudioUid: String? = null

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                hasAudioFocus = false
                applyVolumes()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                ducked = true
                applyVolumes()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasAudioFocus = true
                ducked = false
                applyVolumes()
            }
        }
    }

    private fun ensureAudioFocus() {
        if (hasAudioFocus) return
        val am = audioManager ?: return
        runCatching {
            val res = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                            .build()
                    )
                    .setOnAudioFocusChangeListener(audioFocusListener)
                    .build()
                    .also { audioFocusRequest = it }
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(audioFocusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
            }
            hasAudioFocus = res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun abandonAudioFocus() {
        hasAudioFocus = false
        ducked = false
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(audioFocusListener)
            }
        }
    }

    fun setActiveAudio(uid: String?) {
        activeAudioUid = uid
        if (uid != null && entries.isNotEmpty()) {
            ensureAudioFocus()
        }
        applyVolumes()
    }

    private fun applyVolumes() {
        val targetUid = activeAudioUid
        val activeVol = when {
            !hasAudioFocus -> 0f
            ducked -> 0.25f
            else -> 1f
        }
        entries.forEach { (uid, entry) ->
            entry.player.volume = if (uid == targetUid) activeVol else 0f
        }
    }

    fun getPlayer(uid: String): ExoPlayer? = entries[uid]?.player

    fun syncVisibleSlots(
        visibleSlots: List<TvMultiSlot>,
        mode: TvMultiLayoutMode,
        onAdvanceBackup: (String) -> Boolean
    ) {
        val visibleUids = visibleSlots.mapTo(HashSet()) { it.uid }
        // Release hidden or removed slots so decoders and RAM are never leaked.
        val toRelease = entries.keys.filterNot { it in visibleUids }
        toRelease.forEach { releaseUid(it) }

        if (visibleSlots.isEmpty()) {
            abandonAudioFocus()
            return
        }
        ensureAudioFocus()

        visibleSlots.forEachIndexed { visibleIndex, slot ->
            val profileKey = when {
                mode == TvMultiLayoutMode.FOCUS && visibleIndex > 0 -> "strip540"
                visibleIndex > 0 -> "sec720"
                else -> "primary"
            }
            val existing = entries[slot.uid]
            if (existing != null) {
                val channelChanged = existing.slot.channel.id != slot.channel.id
                existing.slot = slot
                if (existing.qualityProfileKey != profileKey) {
                    applyTrackPreference(existing.trackSelector, profileKey)
                    existing.qualityProfileKey = profileKey
                }
                if (existing.boundUrl != slot.channel.streamUrl) {
                    if (channelChanged) triedFallbackForChannel.remove(slot.uid)
                    // Replace media on the same ExoPlayer (no decoder teardown on switch/failover!)
                    existing.boundUrl = slot.channel.streamUrl
                    statuses[slot.uid] = TvMultiTileStatus(TvMultiTileHealth.RECONNECTING, "Switching feed…")
                    existing.player.setMediaItem(buildMultiMediaItem(slot.channel.streamUrl))
                    existing.player.prepare()
                    existing.player.playWhenReady = true
                }
            } else {
                createEntry(slot, profileKey, onAdvanceBackup)
            }
        }
        applyVolumes()
    }

    fun retrySlot(slot: TvMultiSlot) {
        val entry = entries[slot.uid] ?: return
        entry.slot = slot
        triedFallbackForChannel.remove(slot.uid)
        entry.boundUrl = slot.channel.streamUrl
        statuses[slot.uid] = TvMultiTileStatus(TvMultiTileHealth.RECONNECTING, "Retrying…")
        entry.player.setMediaItem(buildMultiMediaItem(slot.channel.streamUrl))
        entry.player.prepare()
        entry.player.playWhenReady = true
    }

    private fun createEntry(
        slot: TvMultiSlot,
        profileKey: String,
        onAdvanceBackup: (String) -> Boolean
    ) {
        val ts = DefaultTrackSelector(context).also { applyTrackPreference(it, profileKey) }
        // Note: Media3 buffer targets are loading policies, not hard RSS ceilings.
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(3_000, 10_000, 1_200, 2_000)
            .setTargetBufferBytes(6 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
        val renderersFactory = DefaultRenderersFactory(context).setEnableDecoderFallback(true)
        val dataSourceFactory = OkHttpDataSource.Factory(NetworkModule.streamingOkHttpClient)
        val loadErrorPolicy = object : DefaultLoadErrorHandlingPolicy(1) {
            override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
                val invalidHttp = loadErrorInfo.exception as? HttpDataSource.InvalidResponseCodeException
                if (invalidHttp != null && isNonRetryableHttpStatus(invalidHttp.responseCode)) {
                    return C.TIME_UNSET
                }
                return super.getRetryDelayMsFor(loadErrorInfo)
            }
        }
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(loadErrorPolicy)

        statuses[slot.uid] = TvMultiTileStatus(TvMultiTileHealth.CONNECTING, "Connecting…")

        val player = ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(ts)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()

        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_READY -> {
                        statuses[slot.uid] = TvMultiTileStatus(TvMultiTileHealth.READY, null)
                    }
                    Player.STATE_BUFFERING -> {
                        val prev = statuses[slot.uid]?.health
                        if (prev == TvMultiTileHealth.READY) {
                            statuses[slot.uid] = TvMultiTileStatus(TvMultiTileHealth.RECONNECTING, "Buffering…")
                        }
                    }
                    else -> Unit
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val currentEntry = entries[slot.uid] ?: return
                val activeSlot = currentEntry.slot
                val fallback = activeSlot.channel.fallbackStreamUrl
                val alreadyTriedKey = "${activeSlot.channel.id}::$fallback"
                if (!fallback.isNullOrBlank() && triedFallbackForChannel[slot.uid] != alreadyTriedKey) {
                    triedFallbackForChannel[slot.uid] = alreadyTriedKey
                    currentEntry.boundUrl = fallback
                    statuses[slot.uid] = TvMultiTileStatus(TvMultiTileHealth.RECONNECTING, "Trying backup format…")
                    currentEntry.player.setMediaItem(buildMultiMediaItem(fallback))
                    currentEntry.player.prepare()
                    currentEntry.player.playWhenReady = true
                    return
                }
                val advanced = onAdvanceBackup(slot.uid)
                if (advanced) {
                    statuses[slot.uid] = TvMultiTileStatus(TvMultiTileHealth.RECONNECTING, "Switching feed…")
                } else {
                    val msg = when (error.errorCode) {
                        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
                        PlaybackException.ERROR_CODE_DECODING_FAILED -> "Decoder limit reached"
                        else -> "Stream unavailable"
                    }
                    statuses[slot.uid] = TvMultiTileStatus(TvMultiTileHealth.ERROR, msg)
                }
            }
        }

        player.volume = if (slot.uid == activeAudioUid && hasAudioFocus) 1f else 0f
        player.playWhenReady = true
        player.addListener(listener)
        player.setMediaItem(buildMultiMediaItem(slot.channel.streamUrl))
        player.prepare()

        entries[slot.uid] = TvMultiPlayerEntry(
            player = player,
            trackSelector = ts,
            slot = slot,
            boundUrl = slot.channel.streamUrl,
            qualityProfileKey = profileKey,
            listener = listener
        )
    }

    private fun applyTrackPreference(ts: DefaultTrackSelector, profileKey: String) {
        // Track selection preferences only (not dynamic transcoding of single-bitrate IPTV feeds).
        val params = when (profileKey) {
            "strip540" -> ts.buildUponParameters()
                .setMaxVideoSize(960, 540)
                .setMaxVideoFrameRate(30)
                .build()
            "sec720" -> ts.buildUponParameters()
                .setMaxVideoSize(1280, 720)
                .setMaxVideoFrameRate(30)
                .build()
            else -> ts.buildUponParameters()
                .clearVideoSizeConstraints()
                .setMaxVideoFrameRate(Int.MAX_VALUE)
                .build()
        }
        ts.setParameters(params)
    }

    private fun releaseUid(uid: String) {
        val entry = entries.remove(uid) ?: return
        triedFallbackForChannel.remove(uid)
        statuses.remove(uid)
        runCatching {
            entry.player.removeListener(entry.listener)
            entry.player.stop()
            entry.player.release()
        }
    }

    fun releaseAll() {
        entries.keys.toList().forEach { releaseUid(it) }
        abandonAudioFocus()
    }
}

private fun buildMultiMediaItem(url: String): MediaItem {
    val mimeType = resolveStreamMimeType(url)
    return MediaItem.Builder()
        .setUri(Uri.parse(url))
        .apply {
            if (mimeType != null) setMimeType(mimeType)
        }
        .build()
}

private fun probeMultiviewHardwareCap(context: Context): Pair<Int, String?> {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val isLowRam = am?.isLowRamDevice == true
    val totalRamMb = am?.let {
        val info = ActivityManager.MemoryInfo()
        it.getMemoryInfo(info)
        info.totalMem / (1024L * 1024L)
    } ?: 0L
    val hwConstrainedRam = isLowRam || (totalRamMb in 1L..2_600L)

    val decoderInstances = runCatching {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        val avcMax = list.codecInfos
            .filter { !it.isEncoder && it.supportedTypes.any { t -> t.equals("video/avc", ignoreCase = true) } }
            .filter { info ->
                val name = info.name.lowercase()
                !name.startsWith("omx.google.") && !name.startsWith("c2.android.")
            }
            .maxOfOrNull { info ->
                runCatching { info.getCapabilitiesForType("video/avc").maxSupportedInstances }.getOrDefault(0)
            } ?: 0
        avcMax
    }.getOrDefault(0)

    val hwCap = when {
        decoderInstances in 1..2 -> decoderInstances
        decoderInstances >= 3 -> minOf(4, decoderInstances)
        else -> if (hwConstrainedRam) 2 else 4
    }
    return when {
        hwConstrainedRam -> minOf(2, hwCap) to "device RAM"
        hwCap < 4 -> hwCap to "decoder limit"
        else -> 4 to null
    }
}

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
    var pickerTargetSlot by remember { mutableStateOf<Int?>(null) } // null = closed, -1 = add new
    var pickerTabLive by remember { mutableStateOf(liveGames.any { it.isLive }) }
    var pickerPlaylistId by remember { mutableStateOf("__ALL__") }
    var limitNotice by remember { mutableStateOf<String?>(null) }

    val slots = remember {
        mutableStateListOf<TvMultiSlot>().apply {
            if (initialChannel != null) {
                val g = findMatchingGameForLabel(initialChannel.name, liveGames)
                add(TvMultiSlot(channel = initialChannel, game = g))
            }
            if (secondaryInitialChannel != null && secondaryInitialChannel.id != initialChannel?.id) {
                val g = liveGames.firstOrNull { it.id == secondaryInitialGameId }
                add(TvMultiSlot(channel = secondaryInitialChannel, backupQueue = secondaryBackupQueue, game = g))
            }
        }
    }
    var activeAudioUid by remember { mutableStateOf<String?>(slots.firstOrNull()?.uid) }
    val playerPool = remember(context) { TvMultiviewPlayerPool(context) }

    DisposableEffect(playerPool) {
        onDispose { playerPool.releaseAll() }
    }

    LaunchedEffect(limitNotice) {
        if (limitNotice != null) {
            kotlinx.coroutines.delay(2_600L)
            limitNotice = null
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

    // Respect provider limits and avoid decoder/RAM exhaustion on 2 GB TV hardware (e.g. Onn 4K defaults to 2 active streams).
    val (deviceCap, capReason) = remember(context) { probeMultiviewHardwareCap(context) }
    val providerCap = (maxProviderConnections ?: deviceCap).coerceAtLeast(1)
    val maxAllowed = minOf(providerCap, deviceCap)
    val slotCap = if (mode == TvMultiLayoutMode.DUAL) 2 else 4
    val effectiveCap = minOf(slotCap, maxAllowed)
    val visibleSlots = slots.take(effectiveCap)
    val parkedCount = (slots.size - visibleSlots.size).coerceAtLeast(0)
    val overLimit = slots.size > maxAllowed

    // Keep audio UID valid for visible panes only.
    LaunchedEffect(visibleSlots, activeAudioUid) {
        val nextUid = when {
            visibleSlots.isEmpty() -> null
            activeAudioUid != null && visibleSlots.any { it.uid == activeAudioUid } -> activeAudioUid
            else -> visibleSlots.first().uid
        }
        if (nextUid != activeAudioUid) activeAudioUid = nextUid
        playerPool.setActiveAudio(nextUid)
    }

    // Sync screen-owned ExoPlayers whenever the visible slot list or mode changes.
    val visibleSyncKey = visibleSlots.map { it.uid to it.channel.streamUrl }
    LaunchedEffect(visibleSyncKey, mode) {
        playerPool.syncVisibleSlots(visibleSlots, mode) { failedUid ->
            val idx = slots.indexOfFirst { it.uid == failedUid }
            if (idx < 0) return@syncVisibleSlots false
            val cur = slots[idx]
            val nextIdx = cur.attemptIndex + 1
            if (nextIdx < cur.backupQueue.size) {
                slots[idx] = cur.copy(channel = cur.backupQueue[nextIdx], attemptIndex = nextIdx)
                true
            } else {
                false
            }
        }
    }

    val activeAudioPaneNum = visibleSlots.indexOfFirst { it.uid == activeAudioUid }.takeIf { it >= 0 }?.plus(1) ?: 1

    val removeSlotAt: (Int) -> Unit = { idx ->
        if (idx in slots.indices) {
            val removed = slots.removeAt(idx)
            if (activeAudioUid == removed.uid) {
                activeAudioUid = slots.firstOrNull()?.uid
            }
        }
    }

    val addOrSwitchAt: (Int) -> Unit = { idx ->
        if (idx < slots.size) {
            pickerTargetSlot = idx
        } else if (slots.size < effectiveCap) {
            pickerTargetSlot = -1
        } else {
            limitNotice = if (slots.size >= maxAllowed && capReason != null) {
                "Limit: $maxAllowed simultaneous streams ($capReason)"
            } else {
                "Maximum $effectiveCap active streams in ${mode.label}"
            }
        }
    }

    val expandSlotAt: (Int) -> Unit = { idx ->
        slots.getOrNull(idx)?.let { s ->
            onExpandToFullscreen(
                s.channel,
                s.backupQueue.ifEmpty { listOf(s.channel) },
                s.game?.displayMatchup ?: s.channel.name
            )
        }
    }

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
                // Stitch Multiview Header: ‹ Multiview · N active streams | 2×2 Grid · 1+3 Focus · Audio: Pane N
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
                        val countLabel = buildString {
                            append("${visibleSlots.size} active stream${if (visibleSlots.size == 1) "" else "s"}")
                            if (parkedCount > 0) append(" ($parkedCount paused)")
                            append(" · $maxAllowed max")
                            if (capReason != null) append(" ($capReason)")
                        }
                        Text(
                            text = limitNotice ?: countLabel,
                            style = TabularTextStyles.clock,
                            fontSize = 13.sp,
                            color = if (overLimit || limitNotice != null) TvTokens.Tertiary else TvTokens.OnSurfaceVariant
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
                            text = "Audio: Pane $activeAudioPaneNum",
                            dotColor = TvTokens.Verified,
                            alpha = 1f
                        )
                        if (visibleSlots.size < effectiveCap) {
                            TvCornerPill("+ Add", primary = true) { pickerTargetSlot = -1 }
                        }
                    }
                }

                // Exact Mockup Layout Grids (backed by screen-owned TvMultiviewPlayerPool keyed by slot.uid)
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when (mode) {
                        TvMultiLayoutMode.DUAL -> {
                            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                for (i in 0 until 2) {
                                    val slot = visibleSlots.getOrNull(i)
                                    key(slot?.uid ?: "empty_dual_$i") {
                                        TvMultiSlotTile(
                                            index = i,
                                            slot = slot,
                                            player = slot?.let { playerPool.getPlayer(it.uid) },
                                            tileStatus = slot?.let { playerPool.statuses[it.uid] },
                                            isAudioActive = slot != null && activeAudioUid == slot.uid,
                                            limitMessage = if (slot == null && i >= maxAllowed) {
                                                "Max $maxAllowed active stream${if (maxAllowed == 1) "" else "s"}${capReason?.let { " ($it)" }.orEmpty()}"
                                            } else null,
                                            modifier = Modifier.weight(1f).fillMaxHeight(),
                                            onSelectAudio = { slot?.let { activeAudioUid = it.uid } },
                                            onAddOrSwitch = { addOrSwitchAt(i) },
                                            onExpand = { expandSlotAt(i) },
                                            onRemove = { removeSlotAt(i) },
                                            onRetry = { slot?.let { playerPool.retrySlot(it) } }
                                        )
                                    }
                                }
                            }
                        }

                        TvMultiLayoutMode.QUAD -> {
                            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                for (row in 0 until 2) {
                                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        for (col in 0 until 2) {
                                            val i = row * 2 + col
                                            val slot = visibleSlots.getOrNull(i)
                                            key(slot?.uid ?: "empty_quad_$i") {
                                                TvMultiSlotTile(
                                                    index = i,
                                                    slot = slot,
                                                    player = slot?.let { playerPool.getPlayer(it.uid) },
                                                    tileStatus = slot?.let { playerPool.statuses[it.uid] },
                                                    isAudioActive = slot != null && activeAudioUid == slot.uid,
                                                    limitMessage = if (slot == null && i >= maxAllowed) {
                                                        "Max $maxAllowed active stream${if (maxAllowed == 1) "" else "s"}${capReason?.let { " ($it)" }.orEmpty()}"
                                                    } else null,
                                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                                    onSelectAudio = { slot?.let { activeAudioUid = it.uid } },
                                                    onAddOrSwitch = { addOrSwitchAt(i) },
                                                    onExpand = { expandSlotAt(i) },
                                                    onRemove = { removeSlotAt(i) },
                                                    onRetry = { slot?.let { playerPool.retrySlot(it) } }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        TvMultiLayoutMode.FOCUS -> {
                            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                // Main 2/3 focus stream
                                val mainSlot = visibleSlots.getOrNull(0)
                                key(mainSlot?.uid ?: "empty_focus_0") {
                                    TvMultiSlotTile(
                                        index = 0,
                                        slot = mainSlot,
                                        player = mainSlot?.let { playerPool.getPlayer(it.uid) },
                                        tileStatus = mainSlot?.let { playerPool.statuses[it.uid] },
                                        isAudioActive = mainSlot != null && activeAudioUid == mainSlot.uid,
                                        limitMessage = null,
                                        modifier = Modifier.weight(0.66f).fillMaxHeight(),
                                        onSelectAudio = { mainSlot?.let { activeAudioUid = it.uid } },
                                        onAddOrSwitch = { addOrSwitchAt(0) },
                                        onExpand = { expandSlotAt(0) },
                                        onRemove = { removeSlotAt(0) },
                                        onRetry = { mainSlot?.let { playerPool.retrySlot(it) } }
                                    )
                                }
                                // Right 1/3 vertical column of 3 secondary streams
                                Column(Modifier.weight(0.34f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    for (i in 1..3) {
                                        val slot = visibleSlots.getOrNull(i)
                                        key(slot?.uid ?: "empty_focus_$i") {
                                            TvMultiSlotTile(
                                                index = i,
                                                slot = slot,
                                                player = slot?.let { playerPool.getPlayer(it.uid) },
                                                tileStatus = slot?.let { playerPool.statuses[it.uid] },
                                                isAudioActive = slot != null && activeAudioUid == slot.uid,
                                                limitMessage = if (slot == null && i >= maxAllowed) {
                                                    "Max $maxAllowed active${capReason?.let { " ($it)" }.orEmpty()}"
                                                } else null,
                                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                                onSelectAudio = { slot?.let { activeAudioUid = it.uid } },
                                                onAddOrSwitch = { addOrSwitchAt(i) },
                                                onExpand = { expandSlotAt(i) },
                                                onRemove = { removeSlotAt(i) },
                                                onRetry = { slot?.let { playerPool.retrySlot(it) } }
                                            )
                                        }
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
                val eligibleGames = remember(liveGames) { liveGames.filter { it.isLive || it.isUpcoming } }
                TvMultiviewPickerOverlay(
                    liveGames = eligibleGames,
                    allChannels = allChannels,
                    playlists = playlists,
                    channelIndex = channelIndex,
                    pickerTabLive = pickerTabLive,
                    selectedPlaylistId = pickerPlaylistId,
                    onTabChange = { pickerTabLive = it },
                    onPlaylistChange = { pickerPlaylistId = it },
                    onPickChannel = { ch, backups, game ->
                        if (targetIdx in slots.indices) {
                            val existing = slots[targetIdx]
                            // Keep slot UID so the existing ExoPlayer swaps URL without decoder teardown.
                            slots[targetIdx] = existing.copy(
                                channel = ch,
                                backupQueue = backups,
                                attemptIndex = 0,
                                game = game
                            )
                        } else if (slots.size < effectiveCap) {
                            val newSlot = TvMultiSlot(channel = ch, backupQueue = backups, game = game)
                            slots.add(newSlot)
                            if (activeAudioUid == null) activeAudioUid = newSlot.uid
                        } else {
                            limitNotice = "Limit: $effectiveCap active streams"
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
    player: ExoPlayer?,
    tileStatus: TvMultiTileStatus?,
    isAudioActive: Boolean,
    limitMessage: String?,
    modifier: Modifier = Modifier,
    onSelectAudio: () -> Unit,
    onAddOrSwitch: () -> Unit,
    onExpand: () -> Unit,
    onRemove: () -> Unit,
    onRetry: () -> Unit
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
        val blocked = limitMessage != null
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
                    contentDescription = if (blocked) "Stream limit reached" else "Add stream",
                    tint = if (blocked) TvTokens.Tertiary else if (focused) TvTokens.Primary else TvTokens.OnSurfaceVariant,
                    modifier = Modifier.size(30.dp)
                )
                Text(
                    text = if (blocked) limitMessage.orEmpty() else "Add Stream",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (blocked) TvTokens.Tertiary else TvTokens.OnSurface
                )
                Text(
                    text = if (blocked) "Remove a stream to free a decoder slot" else "Press OK to pick a live game or channel",
                    fontSize = 12.sp,
                    color = TvTokens.OnSurfaceVariant
                )
            }
        }
        return
    }

    val radiusPx = with(androidx.compose.ui.platform.LocalDensity.current) { 18.dp.toPx() }

    Box(
        modifier = modifier
            .clip(shape)
            .background(Color(0xFF090E18))
            .border(
                width = if (focused || isAudioActive) 2.5.dp else 1.dp,
                color = when {
                    focused -> Color.White
                    isAudioActive -> TvTokens.Verified
                    else -> Color.White.copy(alpha = 0.16f)
                },
                shape = shape
            )
            .tvFocusableClick(
                onClick = {
                    if (tileStatus?.health == TvMultiTileHealth.ERROR) onRetry()
                    else onSelectAudio()
                },
                onFocusedChange = { focused = it }
            )
    ) {
        if (player != null) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        keepScreenOn = true
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        outlineProvider = object : ViewOutlineProvider() {
                            override fun getOutline(view: View, outline: Outline) {
                                outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
                            }
                        }
                        clipToOutline = true
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        this.player = player
                    }
                },
                update = { view ->
                    if (view.player !== player) view.player = player
                    if (!view.keepScreenOn) view.keepScreenOn = true
                },
                onRelease = { view ->
                    view.player = null
                },
                modifier = Modifier.fillMaxSize()
            )
        }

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

        // Unobtrusive stream status badge when connecting, reconnecting, or errored (never a blank black box!)
        if (tileStatus != null && tileStatus.health != TvMultiTileHealth.READY && !tileStatus.message.isNullOrBlank()) {
            val isErr = tileStatus.health == TvMultiTileHealth.ERROR
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xD80B0F18))
                    .border(1.dp, if (isErr) TvTokens.Live.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = tileStatus.message,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isErr) TvTokens.Live else Color.White
                )
                if (isErr) {
                    Text(
                        text = "Press OK to retry or Switch",
                        fontSize = 10.5.sp,
                        color = Color.White.copy(alpha = 0.75f)
                    )
                }
            }
        }

        // Top badges: Live clock pill (left) + unmistakable Audio / Channel pill (right)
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
                    .background(if (isAudioActive) TvTokens.Verified.copy(alpha = 0.92f) else TvTokens.SurfaceContainerLowest.copy(alpha = 0.90f))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Icon(
                    imageVector = if (isAudioActive) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                    contentDescription = if (isAudioActive) "Audio on" else "Muted",
                    tint = if (isAudioActive) Color(0xFF06150C) else TvTokens.OnSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = if (isAudioActive) "AUDIO ON" else "${slot.channel.name.take(16)} · ${tvChannelQualityTag(slot.channel.name)}",
                    fontFamily = TvTokens.MonoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isAudioActive) Color(0xFF06150C) else TvTokens.OnSurface,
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
    var matchingGameId by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val gameRows = remember(liveGames) { liveGames.chunked(2) }
    val channelRows = remember(filtered) { filtered.chunked(2) }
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
                    items(gameRows, key = { r -> "mvg_${r.first().compositeKey}" }, contentType = { "mv_game_row" }) { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (k in 0 until 2) {
                                val g = row.getOrNull(k)
                                if (g != null) {
                                    var focused by remember { mutableStateOf(false) }
                                    val isMatching = matchingGameId == g.compositeKey
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (focused) Color.White else Color.White.copy(alpha = 0.08f))
                                            .border(1.dp, if (focused) Color.White else Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                                            .tvFocusableClick(
                                                onClick = {
                                                    if (matchingGameId != null) return@tvFocusableClick
                                                    matchingGameId = g.compositeKey
                                                    scope.launch {
                                                        val matches = withContext(Dispatchers.Default) {
                                                            BroadcastMatcher.matchGameIndexed(g, channelIndex)
                                                        }
                                                        matchingGameId = null
                                                        val best = matches.firstOrNull()?.channel
                                                        if (best != null) {
                                                            onPickChannel(best, matches.map { it.channel }, g)
                                                        }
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
                                        Text(if (isMatching) "…" else "+ Add", fontSize = 11.sp, fontWeight = FontWeight.Black, color = if (focused) Color.Black else ApexColors.PrimaryCta)
                                    }
                                } else Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                    items(channelRows, key = { r -> "mvc_${r.first().id}" }, contentType = { "mv_ch_row" }) { row ->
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

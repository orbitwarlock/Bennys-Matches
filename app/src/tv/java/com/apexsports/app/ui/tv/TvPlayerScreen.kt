package com.apexsports.app.ui.tv

import android.os.SystemClock
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsScore
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.apexsports.app.core.PlaybackManager
import com.apexsports.app.core.resolveStreamMimeType
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.League
import com.apexsports.app.ui.theme.ApexColors
import com.apexsports.app.ui.theme.TabularTextStyles
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private enum class TvPlayerDrawer {
    NONE,
    CHANNELS,
    LIVE_SCORES,
    RECENT,
    AUDIO,
    GAME_STATS,
    VIDEO_STATS,
    WEB_REMOTE,
    MORE
}

private data class AudioTrackOption(
    val label: String,
    val selected: Boolean,
    val groupIndex: Int,
    val trackIndex: Int
)

/**
 * Isolated snapshot holder for 1s playback timeline/telemetry polling so ticks ONLY
 * recompose scrubber, timestamp, spec badge, and Video Stats leaves — never the player root.
 */
@Stable
private class PlayerTimelineState {
    var positionMs by mutableLongStateOf(0L)
    var durationMs by mutableLongStateOf(0L)
    var bufferedMs by mutableLongStateOf(0L)
    var videoFormat by mutableStateOf<Format?>(null)
    var audioFormat by mutableStateOf<Format?>(null)
}

private fun extractAudioOptions(tracks: Tracks): List<AudioTrackOption> {
    val list = mutableListOf<AudioTrackOption>()
    tracks.groups.forEachIndexed { gIdx, grp ->
        if (grp.type == C.TRACK_TYPE_AUDIO) {
            for (tIdx in 0 until grp.length) {
                val fmt = grp.getTrackFormat(tIdx)
                val lang = fmt.language?.let { Locale(it).displayLanguage }?.takeIf { it.isNotBlank() }
                    ?: "Track ${list.size + 1}"
                val chLabel = when (fmt.channelCount) {
                    1 -> "Mono"
                    2 -> "Stereo"
                    6 -> "5.1"
                    8 -> "7.1"
                    else -> ""
                }
                val codec = shortAudioCodec(fmt.sampleMimeType)
                val label = listOfNotNull(
                    fmt.label?.takeIf { it.isNotBlank() } ?: lang,
                    chLabel.takeIf { it.isNotBlank() },
                    codec.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                list.add(AudioTrackOption(label, grp.isTrackSelected(tIdx), gIdx, tIdx))
            }
        }
    }
    return list
}

/**
 * Full-featured 10-foot Android TV player modeled after the user's 7 reference screenshots:
 * - High-contrast solid-white D-pad focus highlight on EVERY button & drawer row
 * - Reliable replay seeking (-30s / -10s / +10s / +30s + timeline bar + Xtream timeshift URL jump fallback!)
 * - Up opens Live Scores; Score Ticker is accessible from the More menu
 * - Bottom OSD with metadata pills (1080p, codec, audio), timeline bar, action pills & full shortcut legend
 * - Right-side translucent drawers: Channels, Live Scores (with OK action menu), Recent, Audio, Game Stats, Video Stats, Web Remote QR
 */
@OptIn(UnstableApi::class)
@Composable
fun TvPlayerScreen(
    playbackManager: PlaybackManager,
    liveGames: List<Game>,
    favoriteTeamKeys: Set<String> = emptySet(),
    recentChannels: List<IptvChannel> = emptyList(),
    webRemoteUrl: String = "",
    onRecordRecentChannel: (IptvChannel) -> Unit = {},
    onPickLiveGame: (Game) -> Unit,
    onOpenLiveGameMultiview: (Game) -> Unit = onPickLiveGame,
    onBack: () -> Unit,
    onOpenMultiview: () -> Unit
) {
    val state by playbackManager.state.collectAsStateWithLifecycle()
    val player = remember { playbackManager.getOrCreatePlayer() }
    val rootFocus = remember { FocusRequester() }
    val primaryOsdFocus = remember { FocusRequester() }
    val seekBarFocus = remember { FocusRequester() }
    val filmstripFirstFocus = remember { FocusRequester() }
    val drawerFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()

    var showOsd by remember { mutableStateOf(true) }
    var activeDrawer by remember { mutableStateOf(TvPlayerDrawer.NONE) }
    var showTicker by remember { mutableStateOf(false) }
    var showFilmstrip by remember { mutableStateOf(false) }
    var filmstripOpenedOverOsd by remember { mutableStateOf(false) }
    var wasFilmstripVisible by remember { mutableStateOf(false) }
    var lastChannel by remember { mutableStateOf<IptvChannel?>(null) }
    var currentChannelTrack by remember { mutableStateOf<IptvChannel?>(null) }
    var actionMenuGame by remember { mutableStateOf<Game?>(null) }
    var statsFocusGame by remember { mutableStateOf<Game?>(null) }
    var resizeMode by remember { mutableStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var seekToast by remember { mutableStateOf<String?>(null) }
    // Conflated interaction signal resets the 7s OSD timer with ZERO root recompositions on D-pad presses.
    val interactionEvents = remember { Channel<Unit>(Channel.CONFLATED) }
    var wasOsdVisible by remember { mutableStateOf(false) }
    var wasDrawerOpen by remember { mutableStateOf(TvPlayerDrawer.NONE) }
    var seekBarFocused by remember { mutableStateOf(false) }
    var pendingSeekMs by remember { mutableLongStateOf(-1L) }
    var pendingSeekLabel by remember { mutableStateOf("") }
    var consecutiveSeekCount by remember { mutableLongStateOf(0L) }
    var lastSeekKeyMs by remember { mutableLongStateOf(0L) }

    val timeline = remember { PlayerTimelineState() }
    var audioOptions by remember { mutableStateOf<List<AudioTrackOption>>(emptyList()) }
    var replayUrlOffsetSec by remember { mutableLongStateOf(0L) }

    // Update audio tracks strictly on ExoPlayer track-change events instead of 1s polling.
    DisposableEffect(player) {
        audioOptions = extractAudioOptions(player.currentTracks)
        val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                audioOptions = extractAudioOptions(tracks)
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // Track previous channel for → Last Channel instant swap
    LaunchedEffect(state.currentChannel?.id) {
        val cur = state.currentChannel
        if (cur != null) {
            if (currentChannelTrack != null && currentChannelTrack!!.id != cur.id) {
                lastChannel = currentChannelTrack
            }
            currentChannelTrack = cur
            replayUrlOffsetSec = 0L
            onRecordRecentChannel(cur)
        }
    }

    LaunchedEffect(Unit) {
        playbackManager.onEnterPlayerScreen()
    }

    DisposableEffect(Unit) {
        onDispose { playbackManager.onLeavePlayerScreen() }
    }

    // Focus ONLY on open/close transitions so scrolling through OSD options NEVER jumps back to Play/Pause!
    LaunchedEffect(showOsd, showFilmstrip, activeDrawer) {
        withFrameNanos { }
        withFrameNanos { }
        if (activeDrawer != TvPlayerDrawer.NONE && activeDrawer != wasDrawerOpen) {
            runCatching { drawerFocus.requestFocus() }
        } else if (showFilmstrip && !wasFilmstripVisible && activeDrawer == TvPlayerDrawer.NONE) {
            runCatching { filmstripFirstFocus.requestFocus() }
        } else if (showOsd && !showFilmstrip && activeDrawer == TvPlayerDrawer.NONE && (!wasOsdVisible || wasDrawerOpen != TvPlayerDrawer.NONE || wasFilmstripVisible)) {
            val target = if (wasFilmstripVisible) seekBarFocus else primaryOsdFocus
            runCatching { target.requestFocus() }
        } else if (!showOsd && !showFilmstrip && activeDrawer == TvPlayerDrawer.NONE) {
            runCatching { rootFocus.requestFocus() }
        }
        wasOsdVisible = showOsd
        wasFilmstripVisible = showFilmstrip
        wasDrawerOpen = activeDrawer
    }

    // Auto-clear brief seek / action toast
    LaunchedEffect(seekToast) {
        if (seekToast != null) {
            delay(2_000L)
            seekToast = null
        }
    }

    // Auto-hide OSD only after 7s of NO D-pad input (never hides/jumps while scrolling options, scrubbing, or browsing live games!)
    LaunchedEffect(showOsd, showFilmstrip, activeDrawer, state.isPlaying, state.errorMessage, actionMenuGame, seekBarFocused) {
        if (showOsd && !showFilmstrip && activeDrawer == TvPlayerDrawer.NONE && actionMenuGame == null && !seekBarFocused && state.isPlaying && state.errorMessage == null) {
            interactionEvents.tryReceive()
            while (true) {
                val interacted = withTimeoutOrNull(7_000L) { interactionEvents.receive() }
                if (interacted == null) {
                    showOsd = false
                    break
                }
            }
        }
    }

    // Poll ExoPlayer ONLY when OSD / Filmstrip / Video Stats are visible (zero recompositions during fullscreen video!)
    LaunchedEffect(showOsd, showFilmstrip, activeDrawer, state.currentChannel?.id) {
        val needsPolling = showOsd || showFilmstrip || activeDrawer == TvPlayerDrawer.VIDEO_STATS
        if (!needsPolling) return@LaunchedEffect
        while (true) {
            timeline.positionMs = player.currentPosition.coerceAtLeast(0L)
            timeline.durationMs = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
            timeline.bufferedMs = player.bufferedPosition.coerceAtLeast(0L)
            timeline.videoFormat = player.videoFormat
            timeline.audioFormat = player.audioFormat
            delay(1_000L)
        }
    }

    val unsupportedSeekMessage: () -> String = {
        if (state.isReplay) "Seeking unavailable for this replay source"
        else "This live stream does not support seeking"
    }

    // Smart accelerated Replay Seek: checks capability upfront, previews immediately, and commits ONE debounced seek
    // so rapid D-pad presses scrub smoothly without restarting or thrashing the stream!
    val commitSeekTarget: (Long) -> Unit = { targetMs ->
        val safeTarget = targetMs.coerceAtLeast(0L)
        val liveDur = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: timeline.durationMs
        val clamped = if (liveDur > 0L) safeTarget.coerceAtMost(liveDur) else safeTarget
        val seekable = player.isCurrentMediaItemSeekable && liveDur > 0L
        if (seekable) {
            playbackManager.seekTo(clamped)
            timeline.positionMs = clamped
            seekToast = "Jumped to ${formatTimeMs(clamped)}"
        } else {
            val deltaSec = (clamped - timeline.positionMs) / 1000L
            val shiftedUrl = if (deltaSec != 0L) shiftXtreamTimeshiftUrl(state.activeUrl, deltaSec) else null
            if (shiftedUrl != null && state.currentChannel != null) {
                replayUrlOffsetSec = (replayUrlOffsetSec + deltaSec).coerceAtLeast(0L)
                playbackManager.playChannel(
                    channel = state.currentChannel!!.copy(streamUrl = shiftedUrl, fallbackStreamUrl = null),
                    queue = state.queue,
                    queueLabel = state.queueLabel,
                    isReplay = true,
                    resetTriedSet = true,
                    bannerMessage = "Jumped ${if (deltaSec > 0) "+" else ""}${deltaSec}s"
                )
            } else {
                seekToast = unsupportedSeekMessage()
            }
        }
        pendingSeekMs = -1L
        pendingSeekLabel = ""
        consecutiveSeekCount = 0L
    }

    val performFastScrub: (Int) -> Unit = { direction ->
        val liveDur = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: timeline.durationMs
        val canDirectSeek = player.isCurrentMediaItemSeekable && liveDur > 0L
        val canTimeshiftSeek = shiftXtreamTimeshiftUrl(state.activeUrl, direction * 15L) != null
        if (!canDirectSeek && !canTimeshiftSeek) {
            seekToast = unsupportedSeekMessage()
            showOsd = true
            interactionEvents.trySend(Unit)
        } else {
            val now = SystemClock.elapsedRealtime()
            consecutiveSeekCount = if (now - lastSeekKeyMs < 450L) consecutiveSeekCount + 1L else 1L
            lastSeekKeyMs = now
            val stepMs = when {
                consecutiveSeekCount >= 8L -> 60_000L
                consecutiveSeekCount >= 4L -> 30_000L
                else -> 15_000L
            }
            val base = if (pendingSeekMs >= 0L) pendingSeekMs else timeline.positionMs
            val next = (base + direction * stepMs).coerceAtLeast(0L)
            pendingSeekMs = if (liveDur > 0L) next.coerceAtMost(liveDur) else next
            val sign = if (direction > 0) "+" else "-"
            pendingSeekLabel = "$sign${stepMs / 1000}s"
            showOsd = true
            interactionEvents.trySend(Unit)
        }
    }

    // Auto-commit fast scrub 400ms after the user stops holding/tapping Left or Right
    LaunchedEffect(pendingSeekMs) {
        if (pendingSeekMs >= 0L) {
            delay(400L)
            commitSeekTarget(pendingSeekMs)
        }
    }

    val performReplaySeek: (Long) -> Unit = { deltaMs ->
        val base = if (pendingSeekMs >= 0L) pendingSeekMs else timeline.positionMs
        commitSeekTarget(base + deltaMs)
        showOsd = true
        interactionEvents.trySend(Unit)
    }

    val matchedGameForStats = remember(statsFocusGame, liveGames, state.queueLabel) {
        statsFocusGame ?: findMatchingGameForLabel(state.queueLabel, liveGames)
    }

    val liveOnlyCarousel = remember(liveGames, favoriteTeamKeys) {
        val base = liveGames.filter { it.isLive }.ifEmpty { liveGames.take(10) }
        base.sortedByDescending { it.hasFavoriteTeam(favoriteTeamKeys) }
    }

    BackHandler {
        when {
            actionMenuGame != null -> actionMenuGame = null
            activeDrawer != TvPlayerDrawer.NONE -> {
                activeDrawer = TvPlayerDrawer.NONE
            }
            pendingSeekMs >= 0L -> {
                pendingSeekMs = -1L
                pendingSeekLabel = ""
                consecutiveSeekCount = 0L
            }
            showFilmstrip -> {
                showFilmstrip = false
                if (!filmstripOpenedOverOsd) showOsd = false
            }
            showOsd -> {
                showOsd = false
            }
            else -> onBack()
        }
    }

    val formatTag = if (resolveStreamMimeType(state.activeUrl) == MimeTypes.APPLICATION_M3U8) "HLS" else "TS"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                interactionEvents.trySend(Unit)
                val code = ev.key.nativeKeyCode

                // Up opens Live Scores immediately instead of delaying 320ms to
                // distinguish double-presses (unreliable with some TV remotes).
                if (code == KeyEvent.KEYCODE_DPAD_UP && !showOsd && activeDrawer == TvPlayerDrawer.NONE) {
                    activeDrawer = TvPlayerDrawer.LIVE_SCORES
                    return@onPreviewKeyEvent true
                }

                // When the Seek Bar is highlighted, Left/Right scrubs fast & OK commits immediately!
                if (seekBarFocused && (showOsd || showFilmstrip) && activeDrawer == TvPlayerDrawer.NONE) {
                    when (code) {
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            performFastScrub(-1)
                            return@onPreviewKeyEvent true
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            performFastScrub(1)
                            return@onPreviewKeyEvent true
                        }
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER -> {
                            if (pendingSeekMs >= 0L) commitSeekTarget(pendingSeekMs)
                            else playbackManager.togglePlayPause()
                            return@onPreviewKeyEvent true
                        }
                    }
                }

                when (code) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        playbackManager.togglePlayPause()
                        showOsd = true
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        performReplaySeek(30_000L)
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_REWIND -> {
                        performReplaySeek(-30_000L)
                        true
                    }
                    KeyEvent.KEYCODE_CHANNEL_UP -> {
                        playbackManager.skipNext(manual = true)
                        showOsd = true
                        true
                    }
                    KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                        playbackManager.skipPrevious()
                        showOsd = true
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        when {
                            activeDrawer != TvPlayerDrawer.NONE -> false
                            !showOsd && !showFilmstrip -> {
                                if (liveOnlyCarousel.isNotEmpty()) {
                                    filmstripOpenedOverOsd = false
                                    showFilmstrip = true
                                } else {
                                    activeDrawer = TvPlayerDrawer.CHANNELS
                                }
                                true
                            }
                            showOsd && !showFilmstrip && seekBarFocused -> {
                                if (liveOnlyCarousel.isNotEmpty()) {
                                    filmstripOpenedOverOsd = true
                                    showFilmstrip = true
                                } else {
                                    activeDrawer = TvPlayerDrawer.CHANNELS
                                }
                                true
                            }
                            else -> false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (!showOsd && activeDrawer == TvPlayerDrawer.NONE) {
                            if (state.isReplay) performReplaySeek(-10_000L)
                            else activeDrawer = TvPlayerDrawer.RECENT
                            true
                        } else false
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (!showOsd && activeDrawer == TvPlayerDrawer.NONE) {
                            if (state.isReplay) performReplaySeek(10_000L)
                            else {
                                val prev = lastChannel
                                if (prev != null) {
                                    playbackManager.playChannel(prev, state.queue, state.queueLabel, resetTriedSet = true)
                                    seekToast = "Switched to ${prev.name}"
                                } else {
                                    activeDrawer = TvPlayerDrawer.LIVE_SCORES
                                }
                            }
                            true
                        } else false
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER -> {
                        if (!showOsd && activeDrawer == TvPlayerDrawer.NONE) {
                            showOsd = true
                            true
                        } else false
                    }
                    else -> false
                }
            }
    ) {
        // Hardware-accelerated video surface
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    keepScreenOn = true
                    this.resizeMode = resizeMode
                    this.player = player
                }
            },
            update = { view ->
                if (view.player !== player) view.player = player
                if (view.resizeMode != resizeMode) view.resizeMode = resizeMode
            },
            onRelease = { view ->
                view.player = null
            },
            modifier = Modifier.fillMaxSize()
        )

        // Clean ScoreBox Top Row: ONLY shows floating score ticker when ↑↑ toggled ON (full unobstructed video!)
        AnimatedVisibility(
            visible = showTicker && liveGames.isNotEmpty(),
            enter = fadeIn(TvMotion.toastEnterSpec()),
            exit = fadeOut(TvMotion.toastExitSpec()),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp)
        ) {
            TvLiveScoreTicker(games = liveGames)
        }

        // Buffering indicator
        if (state.isBuffering && state.errorMessage == null) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 3.dp,
                modifier = Modifier.align(Alignment.Center).size(44.dp)
            )
        }

        // Brief toast / failover banner
        val toastMsg = seekToast ?: state.failoverBanner
        if (toastMsg != null) {
            Text(
                text = toastMsg,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = if (showTicker) 48.dp else 20.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xDD11151B))
                    .border(1.dp, ApexColors.WarningAmber, RoundedCornerShape(10.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        // Playback Error Overlay
        state.errorMessage?.let { err ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xEE14181F))
                    .border(1.dp, ApexColors.LiveRed.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Stream Error", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = ApexColors.LiveRed)
                Text(err, fontSize = 13.sp, color = Color.White.copy(alpha = 0.9f))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvOsdPill("Retry", Icons.Rounded.Refresh) { playbackManager.retryCurrent() }
                    if (state.queue.size > 1) {
                        TvOsdPill("Next Channel", Icons.Rounded.FastForward) { playbackManager.skipNext(manual = true) }
                    }
                    TvOsdPill("Back", null) { onBack() }
                }
            }
        }

        // EXACT ScoreBoxTV Bottom Player Overlay + Slide-Up "Live games · N" Carousel
        val activeGame = matchedGameForStats

        AnimatedVisibility(
            visible = (showOsd || showFilmstrip) && activeDrawer == TvPlayerDrawer.NONE,
            enter = fadeIn(TvMotion.modalEnterSpec()),
            exit = fadeOut(TvMotion.modalExitSpec()),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.18f to Color(0xCC0A0C12),
                            1.0f to Color(0xF5080A0F)
                        )
                    )
                    .padding(horizontal = 26.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Row 1: Crisp light Score Pill (left) + Hints & Clock (right)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (activeGame != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFFE8ECF4))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            TvSmallLogo(activeGame.awayTeam.logoUrl, size = 16.dp, fallbackLabel = activeGame.awayTeam.abbreviation)
                            Text(
                                text = if (activeGame.isUpcoming) activeGame.awayTeam.abbreviation
                                else "${activeGame.awayTeam.abbreviation} ${activeGame.awayTeam.score}",
                                style = TabularTextStyles.clock,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF11131B)
                            )
                            Text("·", color = Color(0xFF64748B), fontWeight = FontWeight.Bold)
                            TvSmallLogo(activeGame.homeTeam.logoUrl, size = 16.dp, fallbackLabel = activeGame.homeTeam.abbreviation)
                            Text(
                                text = if (activeGame.isUpcoming) activeGame.homeTeam.abbreviation
                                else "${activeGame.homeTeam.abbreviation} ${activeGame.homeTeam.score}",
                                style = TabularTextStyles.clock,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                color = Color(0xFF11131B)
                            )
                            Text(
                                text = if (activeGame.isLive) activeGame.shortDetail else if (activeGame.isFinal) "Final" else activeGame.formattedLocalStartTime(),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF334155)
                            )
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = if (seekBarFocused) "◄► Seek • OK Jump • ↓ Live games • Back cancel"
                            else if (showFilmstrip) "◄► Browse live games • OK Switch • ↑ Scrubber"
                            else "▲ Jump back or ahead  •  ↓ Scrubber / Live games",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.80f)
                        )
                        Text(
                            text = if (state.isReplay) "Catch-up" else "Live",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (state.isReplay) Color.White.copy(alpha = 0.72f) else TvTokens.Live
                        )
                        TvClockText(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                // Row 2: White circular Pause button + bold channel name | 3 expanding right-side icon pills!
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f).padding(end = 16.dp)
                    ) {
                        var pauseFocused by remember { mutableStateOf(false) }
                        val pauseInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .border(if (pauseFocused) 2.5.dp else 0.dp, if (pauseFocused) TvTokens.Primary else Color.Transparent, CircleShape)
                                .focusRequester(primaryOsdFocus)
                                .focusProperties { down = seekBarFocus }
                                .onFocusChanged { pauseFocused = it.isFocused }
                                .clickable(interactionSource = pauseInteraction, indication = null) { playbackManager.togglePlayPause() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = Color(0xFF0B0D14),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Text(
                            text = state.currentChannel?.name ?: state.queueLabel.ifBlank { "Live TV" },
                            fontSize = 21.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // 3 right-side compact pills that expand with white fill + tooltip label when focused!
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        ScoreBoxExpandingIconPill(
                            icon = Icons.Rounded.SwapHoriz,
                            compactLabel = "${state.queue.size}",
                            expandedLabel = "Other feeds ${state.queue.size}",
                            modifier = Modifier.focusProperties { down = seekBarFocus },
                            onClick = { activeDrawer = TvPlayerDrawer.CHANNELS }
                        )
                        ScoreBoxExpandingIconPill(
                            icon = Icons.Rounded.GridView,
                            compactLabel = "",
                            expandedLabel = "Multiview",
                            modifier = Modifier.focusProperties { down = seekBarFocus },
                            onClick = onOpenMultiview
                        )
                        ScoreBoxExpandingIconPill(
                            icon = Icons.Rounded.GraphicEq,
                            compactLabel = "CC",
                            expandedLabel = "Audio & CC",
                            modifier = Modifier.focusProperties { down = seekBarFocus },
                            onClick = { activeDrawer = TvPlayerDrawer.AUDIO }
                        )
                    }
                }

                // Row 3: Full-width seek/progress bar isolated so 1s timeline polling only recomposes this leaf!
                TvPlayerScrubberRow(
                    timeline = timeline,
                    isReplay = state.isReplay,
                    pendingSeekMs = pendingSeekMs,
                    pendingSeekLabel = pendingSeekLabel,
                    seekBarFocused = seekBarFocused,
                    seekBarFocus = seekBarFocus,
                    downFocusTarget = if (showFilmstrip && liveOnlyCarousel.isNotEmpty()) filmstripFirstFocus else null,
                    onFocusChanged = { seekBarFocused = it },
                    onClick = {
                        if (pendingSeekMs >= 0L) commitSeekTarget(pendingSeekMs)
                        else if (state.isReplay) playbackManager.togglePlayPause()
                    }
                )

                // Row 4: Timestamps + Metadata (left) | Cyan "1080P · 60 FPS" (right)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = listOfNotNull(
                                state.currentChannel?.playlistName?.takeIf { it.isNotBlank() },
                                state.currentChannel?.groupTitle?.takeIf { it.isNotBlank() }
                            ).joinToString(" | ").ifBlank { "Live Sports" },
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = state.queueLabel.ifBlank { state.currentChannel?.name ?: "" },
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.80f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        TvPlayerTimestampText(
                            timeline = timeline,
                            isReplay = state.isReplay,
                            pendingSeekMs = pendingSeekMs,
                            replayUrlOffsetSec = replayUrlOffsetSec
                        )
                    }
                    TvPlayerSpecTag(
                        timeline = timeline,
                        channelName = state.currentChannel?.name.orEmpty()
                    )
                }

                // Row 5: Slide-up "Live games · N" Carousel (replaces "Recently watched" per user request!)
                if (showFilmstrip && liveOnlyCarousel.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Live games · ${liveOnlyCarousel.size}",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "• All sports",
                                fontSize = 11.5.sp,
                                color = Color.White.copy(alpha = 0.68f)
                            )
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            itemsIndexed(liveOnlyCarousel, key = { _, it -> "sblg_${it.compositeKey}" }) { idx, lg ->
                                ScoreBoxPlayerLiveGameCard(
                                    game = lg,
                                    modifier = (if (idx == 0) Modifier.focusRequester(filmstripFirstFocus) else Modifier)
                                        .focusProperties {
                                            up = seekBarFocus
                                        },
                                    onClick = {
                                        showFilmstrip = false
                                        onPickLiveGame(lg)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Stitch Quick Switch Slide-Over Drawer (left-docked over live video peek!)
        AnimatedVisibility(
            visible = activeDrawer != TvPlayerDrawer.NONE,
            enter = fadeIn(TvMotion.drawerOpenSpec()),
            exit = fadeOut(TvMotion.drawerCloseSpec()),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .width(460.dp)
        ) {
            val drawerTitle = when (activeDrawer) {
                TvPlayerDrawer.CHANNELS -> "Matched Feeds"
                TvPlayerDrawer.LIVE_SCORES -> "Quick Switch"
                TvPlayerDrawer.RECENT -> "Recent"
                TvPlayerDrawer.AUDIO -> "Audio Tracks"
                TvPlayerDrawer.GAME_STATS -> "Game Stats"
                TvPlayerDrawer.VIDEO_STATS -> "Video Stats"
                TvPlayerDrawer.WEB_REMOTE -> "Web Remote"
                TvPlayerDrawer.MORE -> "More Controls"
                TvPlayerDrawer.NONE -> ""
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TvTokens.SurfaceContainerLow.copy(alpha = 0.96f))
                    .border(1.dp, TvTokens.OutlineVariant)
                    .padding(horizontal = 24.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TvCornerPill(
                                label = "Back",
                                modifier = Modifier.focusRequester(drawerFocus)
                            ) { activeDrawer = TvPlayerDrawer.NONE }
                            Text(drawerTitle, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                        }
                        val liveCount = remember(liveGames) { liveGames.count { it.isLive } }
                        TvStatusScrimPill(
                            text = "$liveCount live now",
                            dotColor = TvTokens.Live,
                            alpha = 1f
                        )
                    }

                    // Clean tabbed switcher bar (Live · Streams · Recent · Stats)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TvStitchFilterPill("All Live", activeDrawer == TvPlayerDrawer.LIVE_SCORES) { activeDrawer = TvPlayerDrawer.LIVE_SCORES }
                        TvStitchFilterPill("Feeds", activeDrawer == TvPlayerDrawer.CHANNELS) { activeDrawer = TvPlayerDrawer.CHANNELS }
                        TvStitchFilterPill("Recent", activeDrawer == TvPlayerDrawer.RECENT) { activeDrawer = TvPlayerDrawer.RECENT }
                        TvStitchFilterPill("Stats", activeDrawer == TvPlayerDrawer.GAME_STATS) { activeDrawer = TvPlayerDrawer.GAME_STATS }
                    }

                    val drawerFavGames = remember(activeDrawer, liveGames, favoriteTeamKeys) {
                        if (activeDrawer == TvPlayerDrawer.LIVE_SCORES) {
                            liveGames.filter { it.hasFavoriteTeam(favoriteTeamKeys) }
                        } else emptyList()
                    }
                    val drawerGroupedLive = remember(activeDrawer, liveGames, favoriteTeamKeys) {
                        if (activeDrawer == TvPlayerDrawer.LIVE_SCORES) {
                            liveGames
                                .filterNot { it.hasFavoriteTeam(favoriteTeamKeys) }
                                .filter { it.isLive || it.isUpcoming }
                                .groupBy { it.league }
                        } else emptyMap()
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 12.dp)
                    ) {
                    when (activeDrawer) {
                        TvPlayerDrawer.CHANNELS -> {
                            itemsIndexed(state.queue, key = { i, ch -> "dch_${ch.id}_$i" }) { _, ch ->
                                val isWatching = ch.id == state.currentChannel?.id
                                TvDrawerChannelCard(
                                    channel = ch,
                                    isWatching = isWatching,
                                    onClick = {
                                        playbackManager.playChannel(
                                            channel = ch,
                                            queue = state.queue,
                                            queueLabel = state.queueLabel,
                                            isReplay = state.isReplay,
                                            resetTriedSet = true
                                        )
                                        activeDrawer = TvPlayerDrawer.NONE
                                        showOsd = false
                                    }
                                )
                            }
                        }

                        TvPlayerDrawer.RECENT -> {
                            if (recentChannels.isEmpty()) {
                                item { Text("No recent channels yet.", color = Color.White.copy(alpha = 0.65f), fontSize = 13.sp) }
                            } else {
                                itemsIndexed(recentChannels, key = { i, ch -> "drec_${ch.id}_$i" }) { _, ch ->
                                    TvDrawerChannelCard(
                                        channel = ch,
                                        isWatching = ch.id == state.currentChannel?.id,
                                        onClick = {
                                            playbackManager.playChannel(ch, state.queue, ch.name, resetTriedSet = true)
                                            activeDrawer = TvPlayerDrawer.NONE
                                            showOsd = false
                                        }
                                    )
                                }
                            }
                        }

                        TvPlayerDrawer.LIVE_SCORES -> {
                            val favGames = drawerFavGames
                            val groupedLive = drawerGroupedLive
                            if (favGames.isNotEmpty()) {
                                item {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Icon(Icons.Rounded.Star, null, tint = ApexColors.WarningAmber, modifier = Modifier.size(14.dp))
                                        Text("Favorites", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    }
                                }
                                itemsIndexed(favGames, key = { i, g -> "dlf_${g.compositeKey}_$i" }) { _, g ->
                                    TvDrawerGameCard(
                                        game = g,
                                        isFavorite = true,
                                        isWatching = labelMatchesGameBothTeams(state.queueLabel, g),
                                        onClick = { actionMenuGame = g }
                                    )
                                }
                            }
                            groupedLive.forEach { (league, games) ->
                                item(key = "dlhdr_${league.id}") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            TvSmallLogo(league.cdnLogoUrl, size = 16.dp)
                                            Text(league.label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                        }
                                        val lc = games.count { it.isLive }
                                        if (lc > 0) Text("$lc live", fontSize = 11.sp, color = Color(0xFFFF6B4A), fontWeight = FontWeight.Bold)
                                    }
                                }
                                itemsIndexed(games, key = { i, g -> "dlg_${g.compositeKey}_$i" }) { _, g ->
                                    TvDrawerGameCard(
                                        game = g,
                                        isFavorite = false,
                                        isWatching = labelMatchesGameBothTeams(state.queueLabel, g),
                                        onClick = { actionMenuGame = g }
                                    )
                                }
                            }
                        }

                        TvPlayerDrawer.AUDIO -> {
                            if (audioOptions.isEmpty()) {
                                item { Text("Only one audio track available on this stream.", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp) }
                            } else {
                                itemsIndexed(audioOptions, key = { i, _ -> "aud_$i" }) { _, opt ->
                                    TvSettingsRow(
                                        title = opt.label,
                                        trailing = if (opt.selected) "Active" else "Select",
                                        onClick = {
                                            val grp = player.currentTracks.groups.getOrNull(opt.groupIndex)
                                            if (grp != null) {
                                                player.trackSelectionParameters = player.trackSelectionParameters
                                                    .buildUpon()
                                                    .setOverrideForType(TrackSelectionOverride(grp.mediaTrackGroup, opt.trackIndex))
                                                    .build()
                                                seekToast = "Audio: ${opt.label}"
                                                activeDrawer = TvPlayerDrawer.NONE
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        TvPlayerDrawer.GAME_STATS -> {
                            val g = matchedGameForStats
                            if (g == null) {
                                item { Text("No ESPN game stats linked to this channel. Pick a game from Live Scores to view stats.", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp) }
                            } else {
                                item {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color.White.copy(alpha = 0.08f))
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(g.leagueSubtitle ?: g.league.label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextSecondary)
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                TvSmallLogo(g.awayTeam.logoUrl, size = 28.dp)
                                                Text(g.awayTeam.shortDisplayName, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                            }
                                            Text(g.awayTeam.score, style = TabularTextStyles.scoreLarge, fontSize = 24.sp, color = Color.White)
                                        }
                                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                TvSmallLogo(g.homeTeam.logoUrl, size = 28.dp)
                                                Text(g.homeTeam.shortDisplayName, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                            }
                                            Text(g.homeTeam.score, style = TabularTextStyles.scoreLarge, fontSize = 24.sp, color = Color.White)
                                        }
                                        Text(
                                            text = if (g.isLive) g.shortDetail else if (g.isFinal) "Final" else g.formattedLocalStartTime(),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (g.isLive) Color(0xFFFF6B4A) else ApexColors.TextSecondary
                                        )
                                    }
                                }
                                if (g.broadcasts.isNotEmpty()) {
                                    item { TvInfoRow("Broadcast", g.broadcasts.joinToString(", ")) }
                                }
                                g.venue?.takeIf { it.isNotBlank() }?.let { v ->
                                    item { TvInfoRow("Venue", v) }
                                }
                                g.awayTeam.record?.let { r -> item { TvInfoRow("${g.awayTeam.abbreviation} Record", r) } }
                                g.homeTeam.record?.let { r -> item { TvInfoRow("${g.homeTeam.abbreviation} Record", r) } }
                            }
                        }

                        TvPlayerDrawer.VIDEO_STATS -> {
                            item {
                                TvPlayerVideoStatsRows(
                                    timeline = timeline,
                                    channelName = state.currentChannel?.name ?: "—",
                                    playlistName = state.currentChannel?.playlistName?.ifBlank { "Default" } ?: "—",
                                    formatTag = formatTag,
                                    streamStartupMs = state.streamStartupMs,
                                    failoverAttempts = state.failoverAttempts,
                                    bufferingEvents = state.bufferingEvents,
                                    playbackErrors = state.playbackErrors,
                                    isSeekable = player.isCurrentMediaItemSeekable
                                )
                            }
                        }

                        TvPlayerDrawer.WEB_REMOTE -> {
                            item {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                                ) {
                                    TvQrCodeCard(data = webRemoteUrl, size = 180.dp)
                                    Text(
                                        text = "Scan with your phone to switch games & channels remotely.",
                                        fontSize = 13.sp,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                    Text(webRemoteUrl, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ApexColors.AccentBlue)
                                }
                            }
                        }

                        TvPlayerDrawer.MORE -> {
                            item {
                                TvSettingsRow("Game Stats", subtitle = "Box score, broadcast & venue", icon = Icons.Rounded.SportsScore) {
                                    activeDrawer = TvPlayerDrawer.GAME_STATS
                                }
                            }
                            item {
                                TvSettingsRow(
                                    title = "Score Ticker",
                                    subtitle = "Show or hide the scoreboard at the top",
                                    trailing = if (showTicker) "On" else "Off",
                                    icon = Icons.Rounded.LiveTv
                                ) {
                                    showTicker = !showTicker
                                    activeDrawer = TvPlayerDrawer.NONE
                                }
                            }
                            item {
                                TvSettingsRow("Video Stats", subtitle = "Resolution, codec, bitrate & buffer", icon = Icons.Rounded.Info) {
                                    activeDrawer = TvPlayerDrawer.VIDEO_STATS
                                }
                            }
                            if (webRemoteUrl.isNotBlank()) {
                                item {
                                    TvSettingsRow("Web Remote", subtitle = "Scan QR to control from phone", icon = Icons.Rounded.QrCode2) {
                                        activeDrawer = TvPlayerDrawer.WEB_REMOTE
                                    }
                                }
                            }
                            if (state.currentChannel?.fallbackStreamUrl != null) {
                                item {
                                    TvSettingsRow("Switch TS / HLS", subtitle = "Try alternate stream format", icon = Icons.Rounded.SwapHoriz) {
                                        playbackManager.toggleStreamFormat()
                                        activeDrawer = TvPlayerDrawer.NONE
                                    }
                                }
                            }
                            item {
                                TvSettingsRow("Restart Stream", subtitle = "Reconnect current feed", icon = Icons.Rounded.Refresh) {
                                    playbackManager.reloadStream()
                                    activeDrawer = TvPlayerDrawer.NONE
                                    showOsd = false
                                }
                            }
                        }

                        TvPlayerDrawer.NONE -> Unit
                    }
                    }
                }
                // Stitch Quick Switch Drawer Footer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.dp, Color.Transparent)
                        .padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "D-pad ▲ ▼ Browse · OK Switch · ◀ Close",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TvTokens.OnSurfaceVariant
                    )
                    Text(
                        text = "Close →",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TvTokens.Primary,
                        modifier = Modifier.tvFocusableClick(onClick = { activeDrawer = TvPlayerDrawer.NONE })
                    )
                }
            }
        }

        // Screenshot #3: Inline Quick-Action Popup when selecting a game inside Live Scores!
        actionMenuGame?.let { g ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .width(360.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xF5141920))
                        .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(18.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(g.displayMatchup, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    TvSettingsRow("Watch / View Channels") {
                        actionMenuGame = null
                        activeDrawer = TvPlayerDrawer.NONE
                        showOsd = false
                        onPickLiveGame(g)
                    }
                    TvSettingsRow("View Game Stats") {
                        statsFocusGame = g
                        actionMenuGame = null
                        activeDrawer = TvPlayerDrawer.GAME_STATS
                    }
                    TvSettingsRow("Play in Multiview") {
                        actionMenuGame = null
                        activeDrawer = TvPlayerDrawer.NONE
                        onOpenLiveGameMultiview(g)
                    }
                    TvSettingsRow("Cancel") { actionMenuGame = null }
                }
            }
        }
    }
}

/** Clean-sheet rounded-pill live score ticker matching Mockup Tab 6. */
@Composable
private fun TvLiveScoreTicker(games: List<Game>, modifier: Modifier = Modifier) {
    val liveFirst = remember(games) {
        games.filter { it.isLive }.ifEmpty { games }.take(10)
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xB80B101A))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("● TICKER", fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color(0xFFF87171))
        liveFirst.forEachIndexed { idx, g ->
            Text(
                text = if (g.isUpcoming) "${g.awayTeam.abbreviation} vs ${g.homeTeam.abbreviation} · ${g.formattedLocalStartTime()}"
                else "${g.awayTeam.abbreviation} ${g.awayTeam.score}–${g.homeTeam.score} ${g.homeTeam.abbreviation} · ${if (g.isLive) g.shortDetail else "Final"}",
                style = TabularTextStyles.clock,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1
            )
            if (idx < liveFirst.lastIndex) {
                Text("|", fontSize = 11.sp, color = Color.White.copy(alpha = 0.28f))
            }
        }
    }
}

@Composable
private fun TvTopGlassChip(label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    Text(
        text = label,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = if (focused) Color.Black else Color.White,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (focused) Color.White else Color(0xB00B101A))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.16f),
                shape = RoundedCornerShape(20.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

@Composable
private fun TvFilmstripCard(
    game: Game,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (focused) Color(0xE8131B28) else Color(0xBA0B101A))
            .border(
                width = if (focused) 2.5.dp else 1.dp,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(12.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Text(
            text = "${game.awayTeam.abbreviation} ${game.awayTeam.score}–${game.homeTeam.score} ${game.homeTeam.abbreviation}",
            style = TabularTextStyles.clock,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false).padding(end = 6.dp)
        )
        Text(
            text = game.shortDetail.ifBlank { "LIVE" },
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFFCA5A5),
            maxLines = 1
        )
    }
}

/** Bold, unmistakable D-pad focus highlight pill matching Mockup Tab 6. */
@Composable
private fun TvOsdPill(
    label: String,
    icon: ImageVector?,
    isPrimaryDefault: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val bg = when {
        focused -> Color.White
        isPrimaryDefault -> Color.White.copy(alpha = 0.92f)
        else -> Color.White.copy(alpha = 0.11f)
    }
    val fg = if (focused || isPrimaryDefault) Color(0xFF0A0E16) else Color.White
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(bg)
            .border(
                width = if (focused) 2.5.dp else 0.75.dp,
                color = if (focused) ApexColors.PrimaryCta else Color.White.copy(alpha = 0.16f),
                shape = RoundedCornerShape(22.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (icon != null) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(14.dp))
        }
        Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = fg, maxLines = 1)
    }
}

@Composable
private fun TvDrawerTab(label: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val bg = when {
        focused -> Color.White
        selected -> Color.White.copy(alpha = 0.22f)
        else -> Color.White.copy(alpha = 0.06f)
    }
    val fg = if (focused) Color.Black else if (selected) Color.White else Color.White.copy(alpha = 0.7f)
    Text(
        text = label,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Bold,
        color = fg,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, if (focused) Color.White else if (selected) Color.White.copy(alpha = 0.35f) else Color.Transparent, RoundedCornerShape(10.dp))
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp)
    )
}

@Composable
private fun TvKeycapHint(keyLabel: String, actionLabel: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = keyLabel,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            modifier = Modifier
                .clip(RoundedCornerShape(5.dp))
                .background(Color.White.copy(alpha = 0.14f))
                .border(0.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(5.dp))
                .padding(horizontal = 5.dp, vertical = 2.dp)
        )
        Text(
            text = actionLabel,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White.copy(alpha = 0.65f)
        )
    }
}

private fun parseTeamHex(hex: String?): Color? {
    val clean = hex?.trim()?.removePrefix("#")?.takeIf { it.length == 6 } ?: return null
    return runCatching {
        Color(android.graphics.Color.parseColor("#$clean"))
    }.getOrNull()
}

@Composable
private fun TvMiniHintButton(label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    Text(
        text = label,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = if (focused) Color.Black else Color.White.copy(alpha = 0.72f),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (focused) Color.White else Color.Transparent)
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp)
    )
}

@Composable
private fun TvDrawerChannelCard(
    channel: IptvChannel,
    isWatching: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = if (focused) Color.White else Color.White.copy(alpha = 0.08f)
    val fg = if (focused) Color.Black else Color.White
    val sub = if (focused) Color.Black.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.65f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, if (focused) Color.White else Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TvSmallLogo(channel.logoUrl, size = 30.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(channel.name, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(channel.playlistName.takeIf { it.isNotBlank() }, channel.groupTitle).joinToString(" • "),
                fontSize = 11.sp, color = sub, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        if (isWatching) {
            Text(
                text = "WATCHING",
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFFFF5A3D)
            )
        } else {
            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(Color(0xFF30D158)))
        }
    }
}

@Composable
private fun TvDrawerGameCard(
    game: Game,
    isFavorite: Boolean,
    isWatching: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = if (focused) Color.White else Color.White.copy(alpha = 0.08f)
    val fg = if (focused) Color.Black else Color.White
    val sub = if (focused) Color.Black.copy(alpha = 0.72f) else if (game.isLive) Color(0xFFFF6B4A) else Color.White.copy(alpha = 0.65f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, if (focused) Color.White else Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TvSmallLogo(game.awayTeam.logoUrl, size = 18.dp)
                Text(game.awayTeam.shortDisplayName, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (!game.isUpcoming) Text(game.awayTeam.score, style = TabularTextStyles.clock, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = fg)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TvSmallLogo(game.homeTeam.logoUrl, size = 18.dp)
                Text(game.homeTeam.shortDisplayName, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (!game.isUpcoming) Text(game.homeTeam.score, style = TabularTextStyles.clock, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = fg)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            if (isWatching) {
                Text("WATCHING", fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFFFF5A3D))
            } else if (isFavorite) {
                Icon(Icons.Rounded.Star, null, tint = ApexColors.WarningAmber, modifier = Modifier.size(12.dp))
            }
            Text(
                text = if (game.isLive) game.shortDetail else if (game.isFinal) "Final" else game.formattedLocalStartTime(),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = sub
            )
        }
    }
}

@Composable
private fun TvMetaChip(text: String) {
    Text(
        text = text,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        color = Color.White.copy(alpha = 0.9f),
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(Color.White.copy(alpha = 0.16f))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

private fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Composable
private fun TvPlayerScrubberRow(
    timeline: PlayerTimelineState,
    isReplay: Boolean,
    pendingSeekMs: Long,
    pendingSeekLabel: String,
    seekBarFocused: Boolean,
    seekBarFocus: FocusRequester,
    downFocusTarget: FocusRequester?,
    onFocusChanged: (Boolean) -> Unit,
    onClick: () -> Unit
) {
    val seekBarInteraction = remember { MutableInteractionSource() }
    val scrubHighlighted = seekBarFocused || pendingSeekMs >= 0L
    val durationMs = timeline.durationMs
    val positionMs = timeline.positionMs
    val bufferedMs = timeline.bufferedMs
    val displayPosMs = if (pendingSeekMs >= 0L) pendingSeekMs else positionMs
    val progress = if (durationMs > 0L) (displayPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    else if (isReplay) 0.35f else 1f
    val bufferedProgress = if (durationMs > 0L) (bufferedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .focusRequester(seekBarFocus)
            .focusProperties {
                if (downFocusTarget != null) {
                    down = downFocusTarget
                }
            }
            .onFocusChanged { onFocusChanged(it.isFocused) }
            .clickable(interactionSource = seekBarInteraction, indication = null, onClick = onClick)
    ) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val trackPadH = 10.dp
        val trackWidthPx = with(density) { (maxWidth - trackPadH * 2).coerceAtLeast(1.dp).toPx() }
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val trackPadPx = with(density) { trackPadH.toPx() }
        val trackHeight = if (scrubHighlighted) 7.dp else 3.5.dp
        val thumbHaloSize = 26.dp
        val thumbSize = if (scrubHighlighted) 18.dp else 9.dp
        val thumbCenterPx = trackWidthPx * progress
        val thumbSizePx = with(density) { thumbSize.toPx() }
        val haloSizePx = with(density) { thumbHaloSize.toPx() }
        val thumbLeftPx = (thumbCenterPx - thumbSizePx / 2f).coerceIn(0f, (trackWidthPx - thumbSizePx).coerceAtLeast(0f)).roundToInt()
        val haloLeftPx = (thumbCenterPx - haloSizePx / 2f).coerceIn(0f, (trackWidthPx - haloSizePx).coerceAtLeast(0f)).roundToInt()

        if (scrubHighlighted) {
            val estBubbleWPx = with(density) { 166.dp.toPx() }
            val bubbleOffsetPx = (thumbCenterPx - estBubbleWPx / 2f + trackPadPx)
                .coerceIn(0f, (maxWidthPx - estBubbleWPx).coerceAtLeast(0f))
                .roundToInt()
            val tipText = when {
                pendingSeekMs >= 0L && isReplay -> "Catch-up ${formatTimeMs(pendingSeekMs)} $pendingSeekLabel"
                pendingSeekMs >= 0L -> "${formatTimeMs(pendingSeekMs)} $pendingSeekLabel"
                isReplay -> "Catch-up ${formatTimeMs(displayPosMs)} • ◄►"
                else -> "● Live Edge • ◄►"
            }
            Text(
                text = tipText,
                style = TabularTextStyles.clock,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TvTokens.OnPrimaryContainer,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset(x = bubbleOffsetPx, y = 0) }
                    .clip(RoundedCornerShape(6.dp))
                    .background(TvTokens.PrimaryContainer)
                    .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .height(26.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(if (scrubHighlighted) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                .border(
                    width = if (scrubHighlighted) 1.5.dp else 0.dp,
                    color = if (scrubHighlighted) Color.White.copy(alpha = 0.90f) else Color.Transparent,
                    shape = RoundedCornerShape(13.dp)
                )
                .padding(horizontal = trackPadH),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(Modifier.fillMaxWidth().height(trackHeight).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.24f)))
            if (bufferedProgress > progress) {
                Box(Modifier.fillMaxWidth(bufferedProgress).height(trackHeight).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.34f)))
            }
            Box(Modifier.fillMaxWidth(progress).height(trackHeight).clip(RoundedCornerShape(4.dp)).background(Color(0xFFEF4444)))
            if (scrubHighlighted) {
                Box(
                    Modifier
                        .offset { IntOffset(x = haloLeftPx, y = 0) }
                        .size(thumbHaloSize)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.28f))
                )
            }
            Box(
                Modifier
                    .offset { IntOffset(x = thumbLeftPx, y = 0) }
                    .size(thumbSize)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(
                        width = if (scrubHighlighted) 3.dp else 0.dp,
                        color = if (scrubHighlighted) Color(0xFFEF4444) else Color.Transparent,
                        shape = CircleShape
                    )
            )
        }
    }
}

@Composable
private fun TvPlayerTimestampText(
    timeline: PlayerTimelineState,
    isReplay: Boolean,
    pendingSeekMs: Long,
    replayUrlOffsetSec: Long
) {
    val durationMs = timeline.durationMs
    if (isReplay || durationMs > 0L) {
        val displayPosMs = if (pendingSeekMs >= 0L) pendingSeekMs else timeline.positionMs
        Text(
            text = "${formatTimeMs(displayPosMs + replayUrlOffsetSec * 1000L)}  /  ${if (durationMs > 0L) formatTimeMs(durationMs) else "--:--"}",
            style = TabularTextStyles.clock,
            fontSize = 11.sp,
            color = Color.White.copy(alpha = 0.65f)
        )
    }
}

@Composable
private fun TvPlayerSpecTag(
    timeline: PlayerTimelineState,
    channelName: String
) {
    val vf = timeline.videoFormat
    val resBadge = vf?.height?.takeIf { it > 0 }?.let { "${it}p" }
    val fpsLabel = vf?.frameRate?.takeIf { it > 0f }?.let { "${it.toInt()} FPS" }
    val cyanSpec = listOfNotNull(
        resBadge ?: tvChannelQualityTag(channelName),
        fpsLabel ?: "60 FPS"
    ).joinToString(" · ")
    Text(
        text = cyanSpec,
        fontFamily = TvTokens.MonoFamily,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF38BDF8)
    )
}

@Composable
private fun TvPlayerVideoStatsRows(
    timeline: PlayerTimelineState,
    channelName: String,
    playlistName: String,
    formatTag: String,
    streamStartupMs: Long?,
    failoverAttempts: Int,
    bufferingEvents: Int,
    playbackErrors: Int,
    isSeekable: Boolean
) {
    val vf = timeline.videoFormat
    val af = timeline.audioFormat
    val resBadge = vf?.height?.takeIf { it > 0 }?.let { "${it}p" }
    val vCodecBadge = shortVideoCodec(vf?.sampleMimeType)
    val aCodecBadge = buildString {
        val c = shortAudioCodec(af?.sampleMimeType)
        if (c.isNotBlank()) append(c)
        val ch = when (af?.channelCount) {
            2 -> "Stereo"
            6 -> "5.1"
            else -> ""
        }
        if (ch.isNotBlank()) {
            if (isNotEmpty()) append(" ")
            append(ch)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TvInfoRow("Channel", channelName)
        TvInfoRow("Playlist", playlistName)
        TvInfoRow("Format", formatTag)
        TvInfoRow("Resolution", resBadge ?: "Auto")
        TvInfoRow("Video Codec", vCodecBadge.ifBlank { "—" })
        TvInfoRow("Frame Rate", vf?.frameRate?.takeIf { it > 0f }?.let { "${"%.1f".format(it)} fps" } ?: "—")
        TvInfoRow("Audio", aCodecBadge.ifBlank { "—" })
        TvInfoRow("Bitrate", vf?.bitrate?.takeIf { it > 0 }?.let { "${it / 1000} kbps" } ?: "—")
        TvInfoRow("Stream startup", streamStartupMs?.let { "${it} ms" } ?: "Measuring…")
        TvInfoRow("Recovery attempts", failoverAttempts.toString())
        TvInfoRow("Rebuffer events", bufferingEvents.toString())
        TvInfoRow("Playback errors", playbackErrors.toString())
        TvInfoRow("Buffered", "${(timeline.bufferedMs - timeline.positionMs).coerceAtLeast(0L) / 1000L}s")
        TvInfoRow("Seekable", if (isSeekable) "Yes" else "Timeshift URL")
    }
}

private fun containsWholeToken(haystack: String, token: String): Boolean {
    val clean = token.trim()
    if (clean.isEmpty() || haystack.isEmpty()) return false
    var fromIdx = 0
    while (fromIdx <= haystack.length - clean.length) {
        val idx = haystack.indexOf(clean, startIndex = fromIdx, ignoreCase = true)
        if (idx < 0) return false
        val beforeOk = idx == 0 || !haystack[idx - 1].isLetterOrDigit()
        val endIdx = idx + clean.length
        val afterOk = endIdx >= haystack.length || !haystack[endIdx].isLetterOrDigit()
        if (beforeOk && afterOk) return true
        fromIdx = idx + 1
    }
    return false
}

internal fun labelMatchesGameBothTeams(label: String, game: Game): Boolean {
    val awayHit = containsWholeToken(label, game.awayTeam.abbreviation) ||
        containsWholeToken(label, game.awayTeam.shortDisplayName)
    val homeHit = containsWholeToken(label, game.homeTeam.abbreviation) ||
        containsWholeToken(label, game.homeTeam.shortDisplayName)
    return awayHit && homeHit
}

internal fun findMatchingGameForLabel(label: String, games: List<Game>): Game? {
    if (label.isBlank() || games.isEmpty()) return null
    // Prefer exact two-team matches first so short abbreviations like "LA"/"NO"/"KC" never collide.
    games.firstOrNull { labelMatchesGameBothTeams(label, it) }?.let { return it }
    // Fallback: match a full shortDisplayName (>= 4 chars) on either away or home team.
    return games.firstOrNull { g ->
        (g.awayTeam.shortDisplayName.length >= 4 && containsWholeToken(label, g.awayTeam.shortDisplayName)) ||
            (g.homeTeam.shortDisplayName.length >= 4 && containsWholeToken(label, g.homeTeam.shortDisplayName))
    }
}

private fun shortVideoCodec(mime: String?): String = when (mime?.lowercase()) {
    "video/avc" -> "H.264"
    "video/hevc" -> "HEVC"
    "video/av01" -> "AV1"
    "video/mp2t" -> "MPEG-2"
    else -> ""
}

private fun shortAudioCodec(mime: String?): String = when (mime?.lowercase()) {
    "audio/mp4a-latm" -> "AAC"
    "audio/ac3" -> "AC3"
    "audio/eac3" -> "EAC3"
    "audio/mpeg" -> "MP2/MP3"
    "audio/opus" -> "Opus"
    else -> ""
}

/**
 * Shift the timestamp inside an Xtream catch-up URL, preserving the server scheme,
 * host, port and any query parameters. Returning only the matched /timeshift path
 * (the previous behavior) resulted in an invalid relative URL and broken replay seeking.
 */
private val XTREAM_TIMESHIFT_REGEX = Regex("""(/timeshift/[^/?#]+/[^/?#]+/\d+/)(\d{4}-\d{2}-\d{2}:\d{2}-\d{2})(/[^/?#]+)""")
private val XTREAM_TIMESHIFT_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd:HH-mm")

internal fun shiftXtreamTimeshiftUrl(url: String, deltaSeconds: Long): String? {
    val match = XTREAM_TIMESHIFT_REGEX.find(url) ?: return null
    val dt = runCatching { LocalDateTime.parse(match.groupValues[2], XTREAM_TIMESHIFT_FMT) }.getOrNull() ?: return null
    val shifted = dt.plusSeconds(deltaSeconds)
    return url.replaceRange(match.range, match.groupValues[1] + shifted.format(XTREAM_TIMESHIFT_FMT) + match.groupValues[3])
}

/**
 * Exact ScoreBoxTV right-side pill button that expands into a bright white pill with label on D-pad focus
 * (`Other feeds 10`, `Multiview`, `Audio & CC`).
 */
@Composable
private fun ScoreBoxExpandingIconPill(
    icon: ImageVector,
    compactLabel: String,
    expandedLabel: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val bg = if (focused) Color.White else Color.White.copy(alpha = 0.14f)
    val fg = if (focused) Color(0xFF0B0D14) else Color.White
    Row(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(TvTokens.RadiusFull))
            .background(bg)
            .border(1.dp, if (focused) Color.White else Color.White.copy(alpha = 0.18f), RoundedCornerShape(TvTokens.RadiusFull))
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = if (focused) 14.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, expandedLabel, tint = fg, modifier = Modifier.size(16.dp))
        val text = if (focused) expandedLabel else compactLabel
        if (text.isNotBlank()) {
            Text(text, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1)
        }
    }
}

/**
 * Exact ScoreBoxTV slide-up carousel card inside the Video Player — populated with OTHER LIVE GAMES
 * (replaces "Recently watched" per user request!).
 */
@Composable
private fun ScoreBoxPlayerLiveGameCard(
    game: Game,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val interaction = remember { MutableInteractionSource() }
    val awayWon = !game.isUpcoming && (game.awayTeam.score.toIntOrNull() ?: 0) > (game.homeTeam.score.toIntOrNull() ?: 0)
    val homeWon = !game.isUpcoming && (game.homeTeam.score.toIntOrNull() ?: 0) > (game.awayTeam.score.toIntOrNull() ?: 0)
    Column(
        modifier = Modifier.width(194.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF1A1E2B))
                .border(
                    width = if (focused) 2.5.dp else 1.dp,
                    color = if (focused) Color.White else Color.White.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp)
                )
                .onFocusChanged { focused = it.isFocused }
                .clickable(interactionSource = interaction, indication = null, onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (game.isLive) "● ${game.shortDetail.ifBlank { "Live" }}" else if (game.isFinal) "Final" else game.formattedLocalStartTime(),
                    style = TabularTextStyles.clock,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (game.isLive) TvTokens.Live else Color.White.copy(alpha = 0.78f),
                    maxLines = 1
                )
                Text(
                    text = game.league.label.uppercase(),
                    fontFamily = TvTokens.MonoFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF38BDF8),
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0x2838BDF8))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TvSmallLogo(game.awayTeam.logoUrl, size = 16.dp, fallbackLabel = game.awayTeam.abbreviation)
                Spacer(Modifier.width(6.dp))
                Text(game.awayTeam.shortDisplayName, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (!game.isUpcoming) {
                    Text(
                        text = "${game.awayTeam.score}${if (awayWon) " ◂" else ""}",
                        style = TabularTextStyles.clock,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TvSmallLogo(game.homeTeam.logoUrl, size = 16.dp, fallbackLabel = game.homeTeam.abbreviation)
                Spacer(Modifier.width(6.dp))
                Text(game.homeTeam.shortDisplayName, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (!game.isUpcoming) {
                    Text(
                        text = "${game.homeTeam.score}${if (homeWon) " ◂" else ""}",
                        style = TabularTextStyles.clock,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
        Text(
            text = game.broadcasts.firstOrNull().orEmpty().ifBlank { game.displayMatchup },
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${game.league.label} · Tap to switch",
            fontSize = 9.5.sp,
            color = Color.White.copy(alpha = 0.65f),
            maxLines = 1
        )
    }
}

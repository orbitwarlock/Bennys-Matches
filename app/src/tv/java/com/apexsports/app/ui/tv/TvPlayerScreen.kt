package com.apexsports.app.ui.tv

import android.net.Uri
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.apexsports.app.core.PlaybackManager
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.League
import com.apexsports.app.ui.theme.ApexColors
import com.apexsports.app.ui.theme.TabularTextStyles
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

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
 * Full-featured 10-foot Android TV player modeled after the user's 7 reference screenshots:
 * - High-contrast solid-white D-pad focus highlight on EVERY button & drawer row
 * - Reliable replay seeking (-30s / -10s / +10s / +30s + timeline bar + Xtream timeshift URL jump fallback!)
 * - Double-Up (↑↑) Live Score Ticker across the top of the screen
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
    val drawerFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()

    var showOsd by remember { mutableStateOf(true) }
    var activeDrawer by remember { mutableStateOf(TvPlayerDrawer.NONE) }
    var showTicker by remember { mutableStateOf(false) }
    var showFilmstrip by remember { mutableStateOf(false) }
    var pendingUpJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var lastChannel by remember { mutableStateOf<IptvChannel?>(null) }
    var currentChannelTrack by remember { mutableStateOf<IptvChannel?>(null) }
    var actionMenuGame by remember { mutableStateOf<Game?>(null) }
    var statsFocusGame by remember { mutableStateOf<Game?>(null) }
    var resizeMode by remember { mutableStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var seekToast by remember { mutableStateOf<String?>(null) }
    var interactionTick by remember { mutableLongStateOf(0L) }
    var wasOsdVisible by remember { mutableStateOf(false) }
    var wasDrawerOpen by remember { mutableStateOf(TvPlayerDrawer.NONE) }
    var seekBarFocused by remember { mutableStateOf(false) }
    var pendingSeekMs by remember { mutableLongStateOf(-1L) }
    var pendingSeekLabel by remember { mutableStateOf("") }
    var consecutiveSeekCount by remember { mutableLongStateOf(0L) }
    var lastSeekKeyMs by remember { mutableLongStateOf(0L) }

    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var bufferedMs by remember { mutableLongStateOf(0L) }
    var videoFormat by remember { mutableStateOf<Format?>(null) }
    var audioFormat by remember { mutableStateOf<Format?>(null) }
    var audioOptions by remember { mutableStateOf<List<AudioTrackOption>>(emptyList()) }
    var replayUrlOffsetSec by remember { mutableLongStateOf(0L) }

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
    LaunchedEffect(showOsd, activeDrawer) {
        withFrameNanos { }
        withFrameNanos { }
        if (activeDrawer != TvPlayerDrawer.NONE && activeDrawer != wasDrawerOpen) {
            runCatching { drawerFocus.requestFocus() }
        } else if (showOsd && activeDrawer == TvPlayerDrawer.NONE && (!wasOsdVisible || wasDrawerOpen != TvPlayerDrawer.NONE)) {
            runCatching { primaryOsdFocus.requestFocus() }
        } else if (!showOsd && activeDrawer == TvPlayerDrawer.NONE) {
            runCatching { rootFocus.requestFocus() }
        }
        wasOsdVisible = showOsd
        wasDrawerOpen = activeDrawer
    }

    // Auto-clear brief seek / action toast
    LaunchedEffect(seekToast) {
        if (seekToast != null) {
            delay(2_000L)
            seekToast = null
        }
    }

    // Auto-hide OSD only after 7s of NO D-pad input (never hides/jumps while scrolling options!)
    LaunchedEffect(showOsd, activeDrawer, state.isPlaying, state.errorMessage, actionMenuGame, interactionTick, seekBarFocused) {
        if (showOsd && activeDrawer == TvPlayerDrawer.NONE && actionMenuGame == null && !seekBarFocused && state.isPlaying && state.errorMessage == null) {
            delay(7_000L)
            showOsd = false
        }
    }

    // Refresh live position, duration, video/audio format & tracks once per second while OSD or Video Stats visible
    LaunchedEffect(showOsd, activeDrawer, state.currentChannel?.id) {
        while (true) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
            durationMs = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
            bufferedMs = player.bufferedPosition.coerceAtLeast(0L)
            videoFormat = player.videoFormat
            audioFormat = player.audioFormat
            if (activeDrawer == TvPlayerDrawer.AUDIO) {
                val list = mutableListOf<AudioTrackOption>()
                val groups = player.currentTracks.groups
                groups.forEachIndexed { gIdx, grp ->
                    if (grp.type == C.TRACK_TYPE_AUDIO) {
                        for (tIdx in 0 until grp.length) {
                            val fmt = grp.getTrackFormat(tIdx)
                            val lang = fmt.language?.let { Locale(it).displayLanguage }?.takeIf { it.isNotBlank() } ?: "Track ${list.size + 1}"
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
                audioOptions = list
            }
            delay(1_000L)
        }
    }

    // Smart accelerated Replay Seek: updates preview immediately; commits ONE debounced seek
    // so rapid D-pad presses scrub super fast without restarting or thrashing the stream!
    val commitSeekTarget: (Long) -> Unit = { targetMs ->
        val safeTarget = targetMs.coerceAtLeast(0L)
        val clamped = if (durationMs > 0L) safeTarget.coerceAtMost(durationMs) else safeTarget
        val seekable = player.isCurrentMediaItemSeekable && durationMs > 0L
        if (seekable) {
            playbackManager.seekTo(clamped)
            positionMs = clamped
            seekToast = "Jumped to ${formatTimeMs(clamped)}"
        } else {
            val deltaSec = (clamped - positionMs) / 1000L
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
                playbackManager.seekTo(clamped)
            }
        }
        pendingSeekMs = -1L
        pendingSeekLabel = ""
        consecutiveSeekCount = 0L
    }

    val performFastScrub: (Int) -> Unit = { direction ->
        val now = System.currentTimeMillis()
        consecutiveSeekCount = if (now - lastSeekKeyMs < 450L) consecutiveSeekCount + 1L else 1L
        lastSeekKeyMs = now
        val stepMs = when {
            consecutiveSeekCount >= 8L -> 60_000L
            consecutiveSeekCount >= 4L -> 30_000L
            else -> 15_000L
        }
        val base = if (pendingSeekMs >= 0L) pendingSeekMs else positionMs
        val next = (base + direction * stepMs).coerceAtLeast(0L)
        pendingSeekMs = if (durationMs > 0L) next.coerceAtMost(durationMs) else next
        val sign = if (direction > 0) "+" else "-"
        pendingSeekLabel = "$sign${stepMs / 1000}s"
        showOsd = true
        interactionTick++
    }

    // Auto-commit fast scrub 650ms after the user stops holding/tapping Left or Right
    LaunchedEffect(pendingSeekMs) {
        if (pendingSeekMs >= 0L) {
            delay(650L)
            commitSeekTarget(pendingSeekMs)
        }
    }

    val performReplaySeek: (Long) -> Unit = { deltaMs ->
        val base = if (pendingSeekMs >= 0L) pendingSeekMs else positionMs
        commitSeekTarget(base + deltaMs)
        showOsd = true
        interactionTick++
    }

    val matchedGameForStats = remember(statsFocusGame, liveGames, state.queueLabel) {
        statsFocusGame ?: liveGames.firstOrNull { g ->
            state.queueLabel.contains(g.awayTeam.abbreviation, true) ||
                state.queueLabel.contains(g.homeTeam.abbreviation, true) ||
                state.queueLabel.contains(g.awayTeam.shortDisplayName, true)
        }
    }

    BackHandler {
        when {
            actionMenuGame != null -> actionMenuGame = null
            activeDrawer != TvPlayerDrawer.NONE -> {
                activeDrawer = TvPlayerDrawer.NONE
            }
            showFilmstrip -> {
                showFilmstrip = false
            }
            showOsd -> {
                showOsd = false
            }
            else -> onBack()
        }
    }

    val formatTag = if (state.activeUrl.lowercase().contains(".m3u8")) "HLS" else "TS"
    val resBadge = videoFormat?.height?.takeIf { it > 0 }?.let { "${it}p" }
    val vCodecBadge = shortVideoCodec(videoFormat?.sampleMimeType)
    val aCodecBadge = buildString {
        val c = shortAudioCodec(audioFormat?.sampleMimeType)
        if (c.isNotBlank()) append(c)
        val ch = when (audioFormat?.channelCount) {
            2 -> "Stereo"
            6 -> "5.1"
            else -> ""
        }
        if (ch.isNotBlank()) {
            if (isNotEmpty()) append(" ")
            append(ch)
        }
    }

    // Channel badge text (e.g. "SP 60" or playlist initials)
    val channelBadge = remember(state.currentChannel?.name) {
        val words = state.currentChannel?.name.orEmpty()
            .replace(Regex("[^A-Za-z0-9 ]"), " ")
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
        when {
            words.size >= 2 -> "${words[0].take(2).uppercase()} ${words[1].take(2).uppercase()}"
            words.isNotEmpty() -> words[0].take(4).uppercase()
            else -> "TV"
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                interactionTick++
                val code = ev.key.nativeKeyCode

                // Distinguish double-Up (↑↑ -> Ticker ONLY) from single-Up (↑ -> Live Scores) with a 320ms window!
                if (code == KeyEvent.KEYCODE_DPAD_UP && !showOsd && activeDrawer == TvPlayerDrawer.NONE) {
                    if (pendingUpJob?.isActive == true) {
                        pendingUpJob?.cancel()
                        pendingUpJob = null
                        showTicker = !showTicker
                        seekToast = if (showTicker) "Score Ticker ON (↑↑ to hide)" else "Score Ticker OFF"
                        return@onPreviewKeyEvent true
                    }
                    pendingUpJob = scope.launch {
                        delay(320L)
                        pendingUpJob = null
                        if (!showOsd && activeDrawer == TvPlayerDrawer.NONE) {
                            activeDrawer = TvPlayerDrawer.LIVE_SCORES
                        }
                    }
                    return@onPreviewKeyEvent true
                }

                // When the Seek Bar is highlighted, Left/Right scrubs fast & OK commits immediately!
                if (seekBarFocused && showOsd && activeDrawer == TvPlayerDrawer.NONE) {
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
                        if (!showOsd && activeDrawer == TvPlayerDrawer.NONE) {
                            if (liveGames.any { it.isLive }) {
                                showFilmstrip = !showFilmstrip
                            } else {
                                activeDrawer = TvPlayerDrawer.CHANNELS
                            }
                            true
                        } else false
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
                view.resizeMode = resizeMode
            },
            modifier = Modifier.fillMaxSize()
        )

        // Stitch Video Player Top Overlay: ‹ Back · Channel Spec Pill | Compact Live Score Bug · Clock
        AnimatedVisibility(
            visible = showTicker || showOsd || showFilmstrip,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(120)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = TvTokens.PageMargin, vertical = TvTokens.GutterLg)
        ) {
            val activeGame = matchedGameForStats
            val topFpsLabel = videoFormat?.frameRate?.takeIf { it > 0f }?.let { "${it.toInt()} FPS" }
            val specMono = listOfNotNull(
                resBadge ?: tvChannelQualityTag(state.currentChannel?.name.orEmpty()),
                topFpsLabel ?: "60 FPS"
            ).joinToString(" · ")
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TvCornerPill("Back", onClick = onBack)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(TvTokens.RadiusFull))
                            .background(TvTokens.SurfaceContainerLowest.copy(alpha = 0.90f))
                            .border(1.dp, TvTokens.OutlineVariant, RoundedCornerShape(TvTokens.RadiusFull))
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = state.currentChannel?.name ?: "Live TV",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TvTokens.OnSurface,
                            maxLines = 1
                        )
                        Text(
                            text = "$specMono ✓",
                            fontFamily = TvTokens.MonoFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TvTokens.Verified
                        )
                        Text(
                            text = formatTag,
                            fontFamily = TvTokens.MonoFamily,
                            fontSize = 11.sp,
                            color = TvTokens.OnSurfaceVariant
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (showTicker && liveGames.isNotEmpty()) {
                        TvLiveScoreTicker(games = liveGames, modifier = Modifier.padding(end = 6.dp))
                    } else if (activeGame != null) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(TvTokens.RadiusFull))
                                .background(TvTokens.SurfaceContainerLowest.copy(alpha = 0.90f))
                                .border(1.dp, TvTokens.OutlineVariant, RoundedCornerShape(TvTokens.RadiusFull))
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (activeGame.isLive) TvLiveDot(size = 7.dp)
                            Text(
                                text = if (activeGame.isLive) activeGame.shortDetail else activeGame.formattedLocalStartTime(),
                                style = TabularTextStyles.clock,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TvTokens.OnSurface
                            )
                            Text(
                                text = if (activeGame.isUpcoming) activeGame.displayMatchup
                                else "${activeGame.awayTeam.shortDisplayName} ${activeGame.awayTeam.score} — ${activeGame.homeTeam.score} ${activeGame.homeTeam.shortDisplayName}",
                                style = TabularTextStyles.clock,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = TvTokens.OnSurface
                            )
                        }
                    }
                    TvTopGlassChip(label = if (showTicker) "Hide Ticker" else "Ticker") { showTicker = !showTicker }
                    TvTopGlassChip(label = "Quick Switch") { activeDrawer = TvPlayerDrawer.LIVE_SCORES }
                }
            }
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

        // Floating glass-dock OSD with 2-tier controls, team-tinted accent, buffered seek bar & keycap hints
        val fpsLabel = videoFormat?.frameRate?.takeIf { it > 0f }?.let { "${it.toInt()}fps" }
        val qualityTier = when {
            (videoFormat?.height ?: 0) >= 2000 -> "4K"
            (videoFormat?.height ?: 0) >= 1000 -> "FHD"
            (videoFormat?.height ?: 0) >= 700 -> "HD"
            (videoFormat?.height ?: 0) > 0 -> "SD"
            else -> null
        }
        val metaLine = remember(state.currentChannel, formatTag, resBadge, fpsLabel, vCodecBadge, aCodecBadge) {
            listOfNotNull(
                state.currentChannel?.name,
                state.currentChannel?.playlistName?.takeIf { it.isNotBlank() },
                resBadge,
                fpsLabel,
                vCodecBadge.takeIf { it.isNotBlank() },
                aCodecBadge.takeIf { it.isNotBlank() },
                formatTag
            ).joinToString(" • ")
        }
        val teamAccentColor = remember(matchedGameForStats) {
            parseTeamHex(matchedGameForStats?.homeTeam?.colorHex)
                ?: parseTeamHex(matchedGameForStats?.awayTeam?.colorHex)
                ?: Color.White
        }

        // Exact Clean-Sheet Mockup Filmstrip + Ultra-Sleek Single-Row Bottom Glass Ribbon
        val liveOnlyFilmstrip = remember(liveGames) { liveGames.filter { it.isLive } }
        val bottomPad = when {
            showOsd && state.isReplay -> 148.dp
            showOsd -> 98.dp
            else -> 20.dp
        }
        AnimatedVisibility(
            visible = showFilmstrip && activeDrawer == TvPlayerDrawer.NONE && liveOnlyFilmstrip.isNotEmpty(),
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(120)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = bottomPad)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "SURF OTHER LIVE GAMES (↓)",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.1.sp,
                    color = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                if (liveOnlyFilmstrip.size <= 4) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        liveOnlyFilmstrip.forEach { lg ->
                            TvFilmstripCard(
                                game = lg,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    showFilmstrip = false
                                    onPickLiveGame(lg)
                                }
                            )
                        }
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(liveOnlyFilmstrip, key = { "fs_${it.compositeKey}" }) { lg ->
                            TvFilmstripCard(
                                game = lg,
                                modifier = Modifier.width(210.dp),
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

        AnimatedVisibility(
            visible = showOsd && activeDrawer == TvPlayerDrawer.NONE,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(130)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            val displayPosMs = if (pendingSeekMs >= 0L) pendingSeekMs else positionMs
            val progress = if (durationMs > 0L) (displayPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            else if (state.isReplay) 0.5f else 1f
            val bufferedFraction = if (durationMs > 0L) (bufferedMs.toFloat() / durationMs.toFloat()).coerceIn(progress, 1f)
            else progress
            val ribbonMeta = remember(state.currentChannel, formatTag, resBadge, fpsLabel) {
                listOfNotNull(
                    state.currentChannel?.name,
                    state.currentChannel?.playlistName?.takeIf { it.isNotBlank() },
                    if (state.isReplay) "Replay Seek Ready" else "Auto Failover On"
                ).joinToString(" • ")
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(TvTokens.RadiusXl))
                    .background(TvTokens.SurfaceContainerLowest.copy(alpha = 0.92f))
                    .border(1.dp, TvTokens.OutlineVariant, RoundedCornerShape(TvTokens.RadiusXl))
                    .padding(horizontal = 22.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Show seek bar inside the ribbon on replays (or while actively scrubbing)
                if (state.isReplay || seekBarFocused) {
                    val seekBarInteraction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (seekBarFocused) Color.White.copy(alpha = 0.10f) else Color.Transparent)
                            .border(
                                width = if (seekBarFocused) 1.5.dp else 0.dp,
                                color = if (seekBarFocused) Color.White.copy(alpha = 0.85f) else Color.Transparent,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .onFocusChanged { seekBarFocused = it.isFocused }
                            .clickable(interactionSource = seekBarInteraction, indication = null) {
                                if (pendingSeekMs >= 0L) commitSeekTarget(pendingSeekMs)
                                else playbackManager.togglePlayPause()
                            }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = formatTimeMs(displayPosMs + (replayUrlOffsetSec * 1000L)),
                            style = TabularTextStyles.clock,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        BoxWithConstraints(
                            modifier = Modifier.weight(1f).height(if (seekBarFocused) 20.dp else 14.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            val trackWidth = maxWidth
                            val trackHeight = if (seekBarFocused) 5.dp else 3.5.dp
                            val thumbSize = if (seekBarFocused) 14.dp else 10.dp
                            val thumbOffsetX = ((trackWidth - thumbSize) * progress).coerceAtLeast(0.dp)

                            Box(Modifier.fillMaxWidth().height(trackHeight).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.18f)))
                            Box(Modifier.fillMaxWidth(bufferedFraction).height(trackHeight).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.34f)))
                            Box(Modifier.fillMaxWidth(progress).height(trackHeight).clip(RoundedCornerShape(3.dp)).background(if (seekBarFocused) Color(0xFFFF3B30) else ApexColors.PrimaryCta))
                            Box(
                                Modifier
                                    .offset(x = thumbOffsetX)
                                    .size(thumbSize)
                                    .clip(CircleShape)
                                    .background(Color.White)
                            )
                            if (pendingSeekMs >= 0L) {
                                val bubbleOffsetX = (thumbOffsetX - 36.dp).coerceIn(0.dp, (trackWidth - 96.dp).coerceAtLeast(0.dp))
                                Text(
                                    text = "${formatTimeMs(pendingSeekMs)} $pendingSeekLabel",
                                    style = TabularTextStyles.clock,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.Black,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .offset(x = bubbleOffsetX, y = (-28).dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(Color.White)
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Text(
                            text = if (durationMs > 0L) formatTimeMs(durationMs) else "--:--",
                            style = TabularTextStyles.clock,
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                }

                // Stitch Video Player Action Pills Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TvCornerPill(
                            label = if (state.isPlaying) "Pause" else "Play",
                            icon = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            primary = true,
                            modifier = Modifier.focusRequester(primaryOsdFocus)
                        ) { playbackManager.togglePlayPause() }
                        if (state.isReplay) {
                            TvCornerPill("15s back", Icons.Rounded.FastRewind) { performReplaySeek(-15_000L) }
                        }
                        TvCornerPill("Add to Multiview", Icons.Rounded.GridView) { onOpenMultiview() }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TvCornerPill("Audio & CC", Icons.Rounded.GraphicEq) { activeDrawer = TvPlayerDrawer.AUDIO }
                        TvCornerPill(
                            label = if (showTicker) "Ticker: On" else "Quick Switch",
                            icon = Icons.Rounded.SwapHoriz
                        ) { activeDrawer = TvPlayerDrawer.LIVE_SCORES }
                        TvCornerPill("More", Icons.Rounded.MoreHoriz) { activeDrawer = TvPlayerDrawer.MORE }
                    }
                }

                // Stitch Quick-Switch 4-card Alternate Feeds Strip inside bottom dock
                if (state.queue.size > 1) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Switch stream · ${state.queue.size} matched feeds for ${state.queueLabel}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TvTokens.OnSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "All ${state.queue.size} channels →",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TvTokens.Primary,
                                modifier = Modifier.tvFocusableClick(onClick = { activeDrawer = TvPlayerDrawer.CHANNELS })
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            state.queue.take(4).forEachIndexed { idx, ch ->
                                val isNow = ch.id == state.currentChannel?.id
                                var cf by remember { mutableStateOf(false) }
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(TvTokens.RadiusMd))
                                        .background(TvTokens.SurfaceContainer)
                                        .border(
                                            if (cf || isNow) 2.dp else 1.dp,
                                            if (cf) TvTokens.FocusRing else if (isNow) TvTokens.Primary else TvTokens.OutlineVariant,
                                            RoundedCornerShape(TvTokens.RadiusMd)
                                        )
                                        .tvFocusableClick(
                                            onClick = {
                                                playbackManager.playChannel(ch, state.queue, state.queueLabel, isReplay = state.isReplay, resetTriedSet = true)
                                            },
                                            onFocusedChange = { cf = it }
                                        )
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                                        Text(ch.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = if (isNow) "Playing now · Top pick" else ch.groupTitle.ifBlank { "Backup feed" },
                                            fontSize = 11.sp,
                                            color = TvTokens.OnSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = tvChannelQualityTag(ch.name),
                                        fontFamily = TvTokens.MonoFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isNow) TvTokens.Verified else TvTokens.OnSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Stitch Quick Switch Slide-Over Drawer (left-docked over live video peek!)
        AnimatedVisibility(
            visible = activeDrawer != TvPlayerDrawer.NONE,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(140)),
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
                        TvStatusScrimPill(
                            text = "${liveGames.count { it.isLive }} live now",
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
                            val favGames = liveGames.filter { it.hasFavoriteTeam(favoriteTeamKeys) }
                            val groupedLive = liveGames
                                .filterNot { it.hasFavoriteTeam(favoriteTeamKeys) }
                                .filter { it.isLive || it.isUpcoming }
                                .groupBy { it.league }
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
                                        isWatching = state.queueLabel.contains(g.awayTeam.abbreviation, true) && state.queueLabel.contains(g.homeTeam.abbreviation, true),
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
                                        isWatching = state.queueLabel.contains(g.awayTeam.abbreviation, true) && state.queueLabel.contains(g.homeTeam.abbreviation, true),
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
                            item { TvInfoRow("Channel", state.currentChannel?.name ?: "—") }
                            item { TvInfoRow("Playlist", state.currentChannel?.playlistName?.ifBlank { "Default" } ?: "—") }
                            item { TvInfoRow("Format", formatTag) }
                            item { TvInfoRow("Resolution", resBadge ?: "Auto") }
                            item { TvInfoRow("Video Codec", vCodecBadge.ifBlank { "—" }) }
                            item { TvInfoRow("Frame Rate", videoFormat?.frameRate?.takeIf { it > 0f }?.let { "${"%.1f".format(it)} fps" } ?: "—") }
                            item { TvInfoRow("Audio", aCodecBadge.ifBlank { "—" }) }
                            item { TvInfoRow("Bitrate", videoFormat?.bitrate?.takeIf { it > 0 }?.let { "${it / 1000} kbps" } ?: "—") }
                            item { TvInfoRow("Buffered", "${(bufferedMs - positionMs).coerceAtLeast(0L) / 1000L}s") }
                            item { TvInfoRow("Seekable", if (player.isCurrentMediaItemSeekable) "Yes" else "Timeshift URL") }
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
                                    subtitle = "Live scoreboard strip along top edge (↑↑)",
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

/** Shifts Xtream `/timeshift/{u}/{p}/{dur}/{yyyy-MM-dd:HH-mm}/{id}.ext` URL by deltaSeconds. */
private fun shiftXtreamTimeshiftUrl(url: String, deltaSeconds: Long): String? {
    val regex = Regex("""(/timeshift/[^/]+/[^/]+/\d+/)(\d{4}-\d{2}-\d{2}:\d{2}-\d{2})(/[^/]+)$""")
    val match = regex.find(url) ?: return null
    val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd:HH-mm")
    val dt = runCatching { LocalDateTime.parse(match.groupValues[2], fmt) }.getOrNull() ?: return null
    val shifted = dt.plusSeconds(deltaSeconds)
    return match.groupValues[1] + shifted.format(fmt) + match.groupValues[3]
}

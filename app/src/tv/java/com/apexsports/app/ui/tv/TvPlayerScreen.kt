package com.apexsports.app.ui.tv

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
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
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.apexsports.app.core.PlaybackManager
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.ui.theme.ApexColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class TvPlayerDrawer {
    NONE,
    MATCHED_CHANNELS,
    LIVE_GAMES
}

/**
 * Dedicated 10-foot Android TV video player built exclusively for D-pad remotes
 * (zero phone touch-gesture overhead, instant hardware rendering on Onn 4K boxes).
 *
 * Remote shortcuts when OSD & drawers are hidden:
 * - OK / Enter / Play-Pause: show OSD (or toggle Play/Pause when OSD is visible)
 * - Up: open Live Games overlay right over the playing video
 * - Down: open Matched Channels switcher for this game
 * - Left / Right: seek -10s / +10s on replays, or previous / next channel on live TV
 * - Back: dismiss drawer -> hide OSD -> exit player
 */
@OptIn(UnstableApi::class)
@Composable
fun TvPlayerScreen(
    playbackManager: PlaybackManager,
    liveGames: List<Game>,
    onPickLiveGame: (Game) -> Unit,
    onBack: () -> Unit,
    onOpenMultiview: () -> Unit
) {
    val state by playbackManager.state.collectAsStateWithLifecycle()
    val player = remember { playbackManager.getOrCreatePlayer() }
    val rootFocus = remember { FocusRequester() }

    var showOsd by remember { mutableStateOf(true) }
    var activeDrawer by remember { mutableStateOf(TvPlayerDrawer.NONE) }
    var resizeMode by remember { mutableStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        playbackManager.onEnterPlayerScreen()
        runCatching { rootFocus.requestFocus() }
    }

    DisposableEffect(Unit) {
        onDispose { playbackManager.onLeavePlayerScreen() }
    }

    // Auto-hide OSD after 5s of playback when no drawer is open
    LaunchedEffect(showOsd, activeDrawer, state.isPlaying, state.errorMessage) {
        if (showOsd && activeDrawer == TvPlayerDrawer.NONE && state.isPlaying && state.errorMessage == null) {
            delay(5_000L)
            showOsd = false
        }
    }

    // Track replay progress once per second only when OSD is shown
    LaunchedEffect(showOsd, state.isReplay) {
        if (state.isReplay && showOsd) {
            while (true) {
                positionMs = player.currentPosition.coerceAtLeast(0L)
                durationMs = player.duration.coerceAtLeast(0L)
                delay(1_000L)
            }
        }
    }

    BackHandler {
        when {
            activeDrawer != TvPlayerDrawer.NONE -> {
                activeDrawer = TvPlayerDrawer.NONE
                runCatching { rootFocus.requestFocus() }
            }
            showOsd -> {
                showOsd = false
                runCatching { rootFocus.requestFocus() }
            }
            else -> onBack()
        }
    }

    val liveOnlyGames = remember(liveGames) { liveGames.filter { it.isLive } }
    val formatTag = if (state.activeUrl.lowercase().contains(".m3u8")) "HLS" else "TS"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (ev.key.nativeKeyCode) {
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        playbackManager.togglePlayPause()
                        showOsd = true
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
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        if (!showOsd && activeDrawer == TvPlayerDrawer.NONE) {
                            activeDrawer = TvPlayerDrawer.LIVE_GAMES
                            showOsd = true
                            true
                        } else false
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (!showOsd && activeDrawer == TvPlayerDrawer.NONE) {
                            activeDrawer = TvPlayerDrawer.MATCHED_CHANNELS
                            showOsd = true
                            true
                        } else false
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (!showOsd && activeDrawer == TvPlayerDrawer.NONE) {
                            if (state.isReplay) playbackManager.seekBy(-10_000L)
                            else playbackManager.skipPrevious()
                            showOsd = true
                            true
                        } else false
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (!showOsd && activeDrawer == TvPlayerDrawer.NONE) {
                            if (state.isReplay) playbackManager.seekBy(10_000L)
                            else playbackManager.skipNext(manual = true)
                            showOsd = true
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
        // Hardware-accelerated ExoPlayer Surface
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

        // Buffering indicator
        if (state.isBuffering && state.errorMessage == null) {
            Box(modifier = Modifier.align(Alignment.Center)) {
                CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(44.dp)
                )
            }
        }

        // Failover toast banner
        state.failoverBanner?.let { banner ->
            Text(
                text = banner,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 20.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.8f))
                    .border(1.dp, ApexColors.WarningAmber, RoundedCornerShape(10.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        // Error card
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
                    TvOsdButton("Retry") { playbackManager.retryCurrent() }
                    if (state.queue.size > 1) {
                        TvOsdButton("Next Channel") { playbackManager.skipNext(manual = true) }
                    }
                    TvOsdButton("Back") { onBack() }
                }
            }
        }

        // Minimal 10-foot OSD overlay
        if (showOsd) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopStart)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.82f), Color.Transparent)))
                    .padding(horizontal = 24.dp, vertical = 18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.currentChannel?.name ?: "No Channel",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = listOfNotNull(
                            state.queueLabel.takeIf { it.isNotBlank() },
                            state.currentChannel?.playlistName?.takeIf { it.isNotBlank() },
                            formatTag,
                            if (state.isReplay) "REPLAY" else "LIVE"
                        ).joinToString(" â€¢ ")
                        Text(text = meta, fontSize = 12.sp, color = Color.White.copy(alpha = 0.78f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TvOsdButton("â— Live (${liveOnlyGames.size})") {
                            activeDrawer = if (activeDrawer == TvPlayerDrawer.LIVE_GAMES) TvPlayerDrawer.NONE else TvPlayerDrawer.LIVE_GAMES
                        }
                        TvOsdButton("Channels (${state.queue.size})") {
                            activeDrawer = if (activeDrawer == TvPlayerDrawer.MATCHED_CHANNELS) TvPlayerDrawer.NONE else TvPlayerDrawer.MATCHED_CHANNELS
                        }
                        TvOsdButton("Multiview") { onOpenMultiview() }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f))))
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (state.isReplay && durationMs > 0L) {
                    Slider(
                        value = (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                        onValueChange = { frac ->
                            val target = (frac * durationMs).toLong()
                            positionMs = target
                            playbackManager.seekTo(target)
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = ApexColors.LiveRed,
                            inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TvOsdButton("â† Back") { onBack() }
                    TvOsdButton(if (state.isPlaying) "Pause" else "Play") { playbackManager.togglePlayPause() }
                    if (state.queue.size > 1) {
                        TvOsdButton("Prev") { playbackManager.skipPrevious() }
                        TvOsdButton("Next") { playbackManager.skipNext(manual = true) }
                    }
                    TvOsdButton("Reload") { playbackManager.reloadStream() }
                    if (state.currentChannel?.fallbackStreamUrl != null) {
                        TvOsdButton("Switch TS/HLS") { playbackManager.toggleStreamFormat() }
                    }
                    TvOsdButton(
                        when (resizeMode) {
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Zoom"
                            AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Stretch"
                            else -> "Fit"
                        }
                    ) {
                        resizeMode = when (resizeMode) {
                            AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = "â†‘ Live Games â€¢ â†“ Channels â€¢ Back to hide",
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.65f)
                    )
                }
            }
        }

        // Right-side translucent drawer for Live Games or Matched Channels
        if (activeDrawer != TvPlayerDrawer.NONE) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(340.dp)
                    .background(Color(0xEE10141B))
                    .border(1.dp, Color.White.copy(alpha = 0.14f))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (activeDrawer == TvPlayerDrawer.LIVE_GAMES) "Live Games" else "Matched Channels",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    TvOsdButton("Close") { activeDrawer = TvPlayerDrawer.NONE }
                }

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 12.dp)
                ) {
                    if (activeDrawer == TvPlayerDrawer.MATCHED_CHANNELS) {
                        itemsIndexed(state.queue, key = { i, ch -> "tvp_ch_${ch.id}_$i" }) { _, ch ->
                            val isCurrent = ch.id == state.currentChannel?.id
                            TvSettingsRow(
                                title = ch.name,
                                subtitle = "${ch.playlistName} â€¢ ${ch.groupTitle}",
                                trailing = if (isCurrent) "PLAYING" else "Watch",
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
                    } else {
                        if (liveOnlyGames.isEmpty()) {
                            item {
                                Text("No live games right now.", fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f))
                            }
                        } else {
                            itemsIndexed(liveOnlyGames, key = { i, g -> "tvp_lg_${g.compositeKey}_$i" }) { _, game ->
                                TvSettingsRow(
                                    title = "${game.awayTeam.shortDisplayName} ${game.awayTeam.score} â€“ ${game.homeTeam.score} ${game.homeTeam.shortDisplayName}",
                                    subtitle = "${game.leagueSubtitle ?: game.league.label} â€¢ ${game.shortDetail}",
                                    trailing = "Watch",
                                    onClick = {
                                        onPickLiveGame(game)
                                        activeDrawer = TvPlayerDrawer.NONE
                                        showOsd = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvOsdButton(
    label: String,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Text(
        text = label,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = if (focused) Color.Black else Color.White,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (focused) Color.White else Color.White.copy(alpha = 0.16f))
            .border(1.dp, if (focused) Color.White else Color.White.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}

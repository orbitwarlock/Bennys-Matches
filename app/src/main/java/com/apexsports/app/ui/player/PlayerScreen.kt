package com.apexsports.app.ui.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.util.Rational
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.apexsports.app.ApexSportsApp
import com.apexsports.app.core.PlaybackManager
import com.apexsports.app.domain.matcher.BroadcastMatcher
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.League
import com.apexsports.app.ui.components.LiveBadge
import com.apexsports.app.ui.components.PulsingLiveDot
import com.apexsports.app.ui.components.TeamLogo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    playbackManager: PlaybackManager,
    allChannels: List<IptvChannel>,
    onBack: () -> Unit,
    onOpenMultiview: (IptvChannel?) -> Unit = {}
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val configuration = LocalConfiguration.current
    val state by playbackManager.state.collectAsStateWithLifecycle()

    val channel = state.currentChannel
    val exoPlayer = remember(playbackManager) { playbackManager.getOrCreatePlayer() }

    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var showChannelChooser by remember { mutableStateOf(false) }
    var showSettingsPanel by remember { mutableStateOf(false) }
    var showLiveGamesOverlay by remember { mutableStateOf(false) }
    var liveGamesList by remember { mutableStateOf<List<Game>>(emptyList()) }
    var todayGamesList by remember { mutableStateOf<List<Game>>(emptyList()) }
    var liveOverlayShowAllToday by remember { mutableStateOf(false) }
    var liveGamesLoading by remember { mutableStateOf(false) }
    var liveOverlayLeague by remember { mutableStateOf(League.ALL) }
    var favoriteKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showAllInChooser by remember { mutableStateOf(false) }

    val container = remember(context) { (context.applicationContext as ApexSportsApp).container }
    val channelIndex = remember(allChannels) { BroadcastMatcher.buildIndex(allChannels) }

    // Back button closes any open overlay before leaving the player
    BackHandler(enabled = showLiveGamesOverlay || showChannelChooser || showSettingsPanel) {
        when {
            showLiveGamesOverlay -> showLiveGamesOverlay = false
            showChannelChooser -> showChannelChooser = false
            showSettingsPanel -> showSettingsPanel = false
        }
    }

    // Load live + today's games immediately from cache, then refresh silently on top of playing video
    LaunchedEffect(showLiveGamesOverlay) {
        if (!showLiveGamesOverlay) return@LaunchedEffect
        liveGamesLoading = liveGamesList.isEmpty() && todayGamesList.isEmpty()
        val favs = runCatching { container.settingsRepository.favoriteTeams.first().map { it.key }.toSet() }.getOrDefault(emptySet())
        favoriteKeys = favs
        val order = runCatching { container.settingsRepository.leagueOrder.first() }.getOrDefault(League.selectableLeagues)
        val hidden = runCatching { container.settingsRepository.hiddenLeagues.first() }.getOrDefault(emptySet())
        val visible = order.filter { it !in hidden && it != League.ALL && it != League.SOCCER_ALL }
        val activeVisible = visible.ifEmpty { League.selectableLeagues }

        fun sortGames(list: List<Game>): List<Game> =
            list.filter { it.isLive || it.isUpcoming }
                .sortedWith(
                    compareByDescending<Game> { it.hasFavoriteTeam(favs) }
                        .thenByDescending { it.isLive }
                        .thenBy { it.startEpochMillis }
                )

        if (todayGamesList.isEmpty()) {
            val cached = sortGames(container.espnRepository.loadInstantCachedGames().filter { it.league in activeVisible })
            if (cached.isNotEmpty()) {
                todayGamesList = cached
                liveGamesList = cached.filter { it.isLive }
                if (liveGamesList.isEmpty()) liveOverlayShowAllToday = true
                liveGamesLoading = false
            }
        }
        val todayParam = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
        val fresh = runCatching {
            container.espnRepository.fetchScoreboard(League.ALL, todayParam, activeVisible, forceRefresh = false).games
        }.getOrDefault(emptyList())
        if (fresh.isNotEmpty()) {
            val sorted = sortGames(fresh)
            todayGamesList = sorted
            liveGamesList = sorted.filter { it.isLive }
            if (liveGamesList.isEmpty()) liveOverlayShowAllToday = true
        }
        liveGamesLoading = false
    }
    var chooserSearch by remember { mutableStateOf("") }
    var controlsLocked by remember { mutableStateOf(false) }
    var showStats by remember { mutableStateOf(false) }
    var sleepMinutes by remember { mutableIntStateOf(0) }
    var gestureHudText by remember { mutableStateOf<String?>(null) }

    // Replay timeline scrubber state
    var positionMs by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    var durationMs by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    var isDraggingScrubber by remember { mutableStateOf(false) }
    var dragFraction by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }

    LaunchedEffect(exoPlayer, state.isReplay) {
        while (true) {
            if (!isDraggingScrubber) {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                durationMs = exoPlayer.duration.takeIf { it > 0L } ?: 0L
            }
            delay(500L)
        }
    }

    val audioManager = remember(context) { context.getSystemService(AudioManager::class.java) }

    val resizeModes = remember {
        listOf(
            AspectRatioFrameLayout.RESIZE_MODE_FIT to "FIT",
            AspectRatioFrameLayout.RESIZE_MODE_ZOOM to "ZOOM",
            AspectRatioFrameLayout.RESIZE_MODE_FILL to "FILL"
        )
    }
    var resizeModeIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(sleepMinutes) {
        if (sleepMinutes > 0) {
            delay(sleepMinutes * 60_000L)
            playbackManager.stop()
            onBack()
        }
    }

    LaunchedEffect(gestureHudText) {
        if (gestureHudText != null) {
            delay(1_200L)
            gestureHudText = null
        }
    }

    DisposableEffect(activity, playbackManager) {
        playbackManager.onEnterPlayerScreen()
        val window = activity?.window
        val originalOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val insetsController = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        insetsController?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insetsController?.hide(WindowInsetsCompat.Type.systemBars())
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR

        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = originalOrientation
            playbackManager.onLeavePlayerScreen()
        }
    }

    LaunchedEffect(controlsVisible, interactionTick, state.isPlaying, state.errorMessage, showChannelChooser, showSettingsPanel, showLiveGamesOverlay) {
        if (controlsVisible && state.isPlaying && state.errorMessage == null && !showChannelChooser && !showSettingsPanel && !showLiveGamesOverlay) {
            delay(4_500L)
            controlsVisible = false
        }
    }

    val currentFormatLabel = remember(state.activeUrl) {
        when {
            state.activeUrl.contains(".m3u8", ignoreCase = true) -> "HLS"
            state.activeUrl.contains(".mpd", ignoreCase = true) -> "DASH"
            state.activeUrl.contains(".ts", ignoreCase = true) -> "MPEG-TS"
            else -> "LIVE"
        }
    }

    // By default show ONLY the matched/queued channels for this sporting event!
    val chooserChannels = remember(showAllInChooser, chooserSearch, state.queue, allChannels) {
        val base = if (!showAllInChooser && state.queue.isNotEmpty()) state.queue else allChannels
        if (chooserSearch.isBlank()) {
            base.take(150)
        } else {
            val q = chooserSearch.trim().lowercase()
            base.filter {
                it.name.lowercase().contains(q) ||
                    it.groupTitle.lowercase().contains(q) ||
                    it.playlistName.lowercase().contains(q)
            }.take(100)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(controlsLocked, showChannelChooser, showSettingsPanel) {
                detectTapGestures(
                    onTap = {
                        when {
                            showChannelChooser -> showChannelChooser = false
                            showSettingsPanel -> showSettingsPanel = false
                            else -> {
                                controlsVisible = !controlsVisible
                                interactionTick++
                            }
                        }
                    },
                    onDoubleTap = { offset ->
                        if (controlsLocked) return@detectTapGestures
                        val deltaMs = if (offset.x < size.width / 2f) -10_000L else 10_000L
                        val nextPos = (exoPlayer.currentPosition + deltaMs).coerceAtLeast(0L)
                        exoPlayer.seekTo(nextPos)
                        gestureHudText = if (deltaMs < 0) "−10s" else "+10s"
                    }
                )
            }
            .pointerInput(controlsLocked) {
                detectVerticalDragGestures { change, dragAmount ->
                    if (controlsLocked || showChannelChooser || showSettingsPanel || showLiveGamesOverlay) return@detectVerticalDragGestures
                    if (change.position.x < size.width / 2f) {
                        val win = activity?.window ?: return@detectVerticalDragGestures
                        val lp = win.attributes
                        val cur = if (lp.screenBrightness < 0f) 0.5f else lp.screenBrightness
                        val next = (cur - dragAmount / 600f).coerceIn(0.05f, 1f)
                        lp.screenBrightness = next
                        win.attributes = lp
                        gestureHudText = "Brightness ${(next * 100).toInt()}%"
                    } else if (audioManager != null) {
                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                        val step = if (dragAmount < -18f) 1 else if (dragAmount > 18f) -1 else 0
                        if (step != 0) {
                            val next = (curVol + step).coerceIn(0, maxVol)
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
                            gestureHudText = "Volume ${((next.toFloat() / maxVol.coerceAtLeast(1)) * 100).toInt()}%"
                        }
                    }
                }
            }
    ) {
        // Video Surface
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    player = exoPlayer
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    resizeMode = resizeModes[resizeModeIndex].first
                    keepScreenOn = true
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
                view.resizeMode = resizeModes[resizeModeIndex].first
            },
            onRelease = { view ->
                view.player = null
            },
            modifier = Modifier.fillMaxSize()
        )

        gestureHudText?.let { hud ->
            Text(
                text = hud,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            )
        }

        if (showStats && channel != null) {
            val videoFormat = exoPlayer.videoFormat
            val resLabel = if (videoFormat != null && videoFormat.width > 0) {
                "${videoFormat.width}×${videoFormat.height}"
            } else "Pending"
            val qLabel = when {
                (videoFormat?.height ?: 0) >= 2000 -> "4K"
                (videoFormat?.height ?: 0) >= 1000 -> "FHD"
                (videoFormat?.height ?: 0) >= 700 -> "HD"
                (videoFormat?.height ?: 0) > 0 -> "SD"
                else -> currentFormatLabel
            }
            val fps = videoFormat?.frameRate?.takeIf { it > 0 }?.let { "${it.toInt()} fps" } ?: "—"
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .safeDrawingPadding()
                    .padding(top = 74.dp, start = 16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.80f))
                    .border(1.dp, Color(0xFF3A3A3C), RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Text("STREAM STATS", color = Color(0xFF30D158), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Text("Quality: $qLabel ($resLabel @ $fps)", color = Color.White, fontSize = 12.sp)
                Text("Playlist: ${channel.playlistName.ifBlank { "IPTV" }} • $currentFormatLabel", color = Color(0xFFAEAEB2), fontSize = 11.sp)
            }
        }

        if (state.isBuffering && state.errorMessage == null) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 3.dp,
                modifier = Modifier.size(44.dp).align(Alignment.Center)
            )
        }

        AnimatedVisibility(
            visible = !state.failoverBanner.isNullOrBlank(),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 68.dp, start = 16.dp, end = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xE61C1C1E))
                    .border(1.dp, Color(0x55FF9F0A), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.SwapHoriz, null, tint = Color(0xFFFFD60A), modifier = Modifier.size(16.dp))
                Text(state.failoverBanner.orEmpty(), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        // Error State
        state.errorMessage?.let { message ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 28.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xF01C1C1E))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Rounded.ErrorOutline, null, tint = Color(0xFFFF3B30), modifier = Modifier.size(38.dp))
                Spacer(modifier = Modifier.height(10.dp))
                Text("Stream Unavailable", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Text(message, color = Color(0xFFAEAEB2), fontSize = 13.sp, textAlign = TextAlign.Center)
                Spacer(modifier = Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { playbackManager.reloadStream() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reload", fontWeight = FontWeight.Bold)
                    }
                    if (state.hasNextInQueue) {
                        OutlinedButton(onClick = { playbackManager.skipNext(manual = true) }, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFF48484A))) {
                            Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Next", color = Color.White)
                        }
                    }
                    OutlinedButton(onClick = { showAllInChooser = false; showChannelChooser = true }, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFF48484A))) {
                        Text("Matched", color = Color.White)
                    }
                }
            }
        }

        // Clean, uncluttered Overlay Controls
        AnimatedVisibility(
            visible = controlsVisible && !showChannelChooser && !showSettingsPanel && !showLiveGamesOverlay,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (controlsLocked) {
                    IconButton(
                        onClick = { controlsLocked = false; interactionTick++ },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .safeDrawingPadding()
                            .padding(bottom = 24.dp)
                            .size(50.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.7f))
                    ) {
                        Icon(Icons.Rounded.LockOpen, "Unlock controls", tint = Color.White)
                    }
                    return@Box
                }

                // Top Bar: Back | Channel + Playlist Source Pill | Matched | Settings Gear
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.88f), Color.Transparent)))
                        .safeDrawingPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(40.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f))
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White)
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = channel?.name ?: "Live Channel",
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (state.isReplay) Color(0xFFFFD60A) else Color(0xFFFF3B30))
                            )
                            val caption = listOfNotNull(
                                if (state.isReplay) "REPLAY" else "LIVE",
                                channel?.playlistName?.takeIf { it.isNotBlank() },
                                currentFormatLabel
                            ).joinToString(" • ")
                            Text(
                                text = caption,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFD1D1D6),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Other Live Games Overlay Button (Mobile + Android TV!)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x38FF3B30))
                            .border(1.dp, Color(0x66FF3B30), RoundedCornerShape(10.dp))
                            .clickable {
                                showLiveGamesOverlay = true
                                interactionTick++
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        PulsingLiveDot(size = 5.dp)
                        Text(
                            text = "Live",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    // Matched Channels Drawer Button
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.18f))
                            .clickable {
                                showAllInChooser = false
                                showChannelChooser = true
                                interactionTick++
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.List, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Text(
                            text = if (state.queue.size > 1) "Matched (${state.queue.size})" else "Feeds",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    // Clean Settings Gear Button
                    IconButton(
                        onClick = { showSettingsPanel = true; interactionTick++ },
                        modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.18f))
                    ) {
                        Icon(Icons.Rounded.Settings, "Player settings", tint = Color.White, modifier = Modifier.size(19.dp))
                    }
                }

                // Center: Prev | Play/Pause | Next
                if (state.errorMessage == null) {
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(26.dp)
                    ) {
                        if (state.hasPrevInQueue) {
                            IconButton(
                                onClick = { playbackManager.skipPrevious(); interactionTick++ },
                                modifier = Modifier.size(50.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                            ) {
                                Icon(Icons.Rounded.SkipPrevious, "Previous feed", tint = Color.White, modifier = Modifier.size(28.dp))
                            }
                        }
                        if (!state.isBuffering) {
                            IconButton(
                                onClick = { playbackManager.togglePlayPause(); interactionTick++ },
                                modifier = Modifier.size(68.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f))
                            ) {
                                Icon(
                                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (state.isPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(38.dp)
                                )
                            }
                        }
                        if (state.hasNextInQueue) {
                            IconButton(
                                onClick = { playbackManager.skipNext(manual = true); interactionTick++ },
                                modifier = Modifier.size(50.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                            ) {
                                Icon(Icons.Rounded.SkipNext, "Next feed", tint = Color.White, modifier = Modifier.size(28.dp))
                            }
                        }
                    }
                }

                // Floating Bottom Glass Dock (scrubber w/ floating preview bubble + balanced icon-first bar)
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .safeDrawingPadding()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xDE0B0E14))
                        .border(1.dp, Color.White.copy(alpha = 0.11f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    val showScrubber = state.isReplay || (durationMs > 30_000L && exoPlayer.isCurrentMediaItemSeekable)
                    if (showScrubber) {
                        val effectiveDuration = durationMs.coerceAtLeast(1L)
                        val sliderValue = if (isDraggingScrubber) dragFraction
                        else (positionMs.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f)
                        val previewMs = if (isDraggingScrubber) (dragFraction * effectiveDuration).toLong() else positionMs

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = { playbackManager.seekBy(-10_000L); interactionTick++ },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.Replay10, "Back 10s", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            Text(
                                text = formatDurationMs(previewMs),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            BoxWithConstraints(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Slider(
                                    value = sliderValue,
                                    onValueChange = { frac ->
                                        isDraggingScrubber = true
                                        dragFraction = frac
                                        interactionTick++
                                    },
                                    onValueChangeFinished = {
                                        val targetMs = (dragFraction * effectiveDuration).toLong()
                                        playbackManager.seekTo(targetMs)
                                        positionMs = targetMs
                                        isDraggingScrubber = false
                                        interactionTick++
                                    },
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color.White,
                                        activeTrackColor = Color(0xFFFF3B30),
                                        inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (isDraggingScrubber) {
                                    val bubbleOffset = ((maxWidth - 62.dp) * sliderValue).coerceAtLeast(0.dp)
                                    Text(
                                        text = formatDurationMs(previewMs),
                                        color = Color.Black,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .offset(x = bubbleOffset, y = (-24).dp)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(Color.White)
                                            .padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (durationMs > 0L) formatDurationMs(durationMs) else "--:--",
                                color = Color(0xFFAEAEB2),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            IconButton(
                                onClick = { playbackManager.seekBy(30_000L); interactionTick++ },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.Forward30, "Forward 30s", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { playbackManager.reloadStream(); interactionTick++ },
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.12f))
                            ) {
                                Icon(Icons.Rounded.Refresh, "Reload", tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                            Row(
                                modifier = Modifier
                                    .height(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0x38FF3B30))
                                    .border(1.dp, Color(0x66FF3B30), RoundedCornerShape(10.dp))
                                    .clickable {
                                        showLiveGamesOverlay = true
                                        interactionTick++
                                    }
                                    .padding(horizontal = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PulsingLiveDot(size = 5.dp)
                                Text("Live Games", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                            IconButton(
                                onClick = { onOpenMultiview(channel); interactionTick++ },
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.12f))
                            ) {
                                Icon(Icons.Rounded.GridView, "Multiview", tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            BottomPill(Icons.Rounded.AspectRatio, resizeModes[resizeModeIndex].second) {
                                resizeModeIndex = (resizeModeIndex + 1) % resizeModes.size
                                interactionTick++
                            }
                            IconButton(
                                onClick = {
                                    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                                    activity?.requestedOrientation = if (isLandscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                                    else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                    interactionTick++
                                },
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.12f))
                            ) {
                                Icon(Icons.Rounded.ScreenRotation, "Rotate", tint = Color.White, modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
            }
        }

        // Slide-over Player Settings Panel (Easy, clearly labeled!)
        AnimatedVisibility(
            visible = showSettingsPanel,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(290.dp)
                    .background(Color(0xF5121215))
                    .safeDrawingPadding()
                    .padding(16.dp)
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {},
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Player Settings", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { showSettingsPanel = false }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, "Close", tint = Color.White)
                    }
                }
                channel?.let {
                    Text(
                        text = "Playing from: ${it.playlistName.ifBlank { "IPTV" }}",
                        color = Color(0xFF60A5FA),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                HorizontalDivider(color = Color(0xFF2C2C2E))

                SettingsDrawerRow(Icons.Rounded.Refresh, "Reload Stream", currentFormatLabel) {
                    playbackManager.reloadStream()
                    showSettingsPanel = false
                }
                if (!channel?.fallbackStreamUrl.isNullOrBlank()) {
                    SettingsDrawerRow(Icons.Rounded.SwapHoriz, "Switch Format", if (currentFormatLabel == "HLS") "Try MPEG-TS" else "Try HLS") {
                        playbackManager.toggleStreamFormat()
                        showSettingsPanel = false
                    }
                }
                SettingsDrawerRow(Icons.Rounded.AspectRatio, "Video Aspect", resizeModes[resizeModeIndex].second) {
                    resizeModeIndex = (resizeModeIndex + 1) % resizeModes.size
                }
                SettingsDrawerRow(Icons.Rounded.Info, "Stream Stats Overlay", if (showStats) "On" else "Off") {
                    showStats = !showStats
                }
                SettingsDrawerRow(Icons.Rounded.Timer, "Sleep Timer", if (sleepMinutes == 0) "Off" else "${sleepMinutes} min") {
                    val opts = listOf(0, 15, 30, 60, 90)
                    sleepMinutes = opts[(opts.indexOf(sleepMinutes) + 1) % opts.size]
                }
                SettingsDrawerRow(Icons.Rounded.GridView, "Open Multiview", "Up to 4 streams") {
                    showSettingsPanel = false
                    onOpenMultiview(channel)
                }
                SettingsDrawerRow(Icons.Rounded.PictureInPictureAlt, "Picture-in-Picture", "Floating window") {
                    showSettingsPanel = false
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
                        runCatching {
                            val params = PictureInPictureParams.Builder()
                                .setAspectRatio(Rational(16, 9))
                                .build()
                            activity.enterPictureInPictureMode(params)
                        }
                    }
                }
                SettingsDrawerRow(Icons.Rounded.Subtitles, "Captions / Subtitles", "Toggle CC") {
                    val params = exoPlayer.trackSelectionParameters
                    val textDisabled = params.disabledTrackTypes.contains(androidx.media3.common.C.TRACK_TYPE_TEXT)
                    exoPlayer.trackSelectionParameters = params.buildUpon()
                        .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, !textDisabled)
                        .build()
                    gestureHudText = if (textDisabled) "Subtitles ON" else "Subtitles OFF"
                }
                SettingsDrawerRow(Icons.AutoMirrored.Rounded.OpenInNew, "Open in VLC", "External player") {
                    val url = state.activeUrl.ifBlank { channel?.streamUrl.orEmpty() }
                    if (url.isNotBlank()) {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(Uri.parse(url), "video/*")
                                    setPackage("org.videolan.vlc")
                                    putExtra("title", channel?.name ?: "Bennys Matches")
                                }
                            )
                        }.onFailure { gestureHudText = "VLC app not installed" }
                    }
                    showSettingsPanel = false
                }
                SettingsDrawerRow(Icons.Rounded.Lock, "Lock Controls", "Prevent stray taps") {
                    controlsLocked = true
                    showSettingsPanel = false
                    controlsVisible = false
                }
            }
        }

        // Slide-over Matched Channels Drawer (defaults strictly to Matched Event Feeds!)
        AnimatedVisibility(
            visible = showChannelChooser,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(320.dp)
                    .background(Color(0xF5111113))
                    .safeDrawingPadding()
                    .padding(14.dp)
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {}
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (showAllInChooser) "All Channels" else state.queueLabel,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (showAllInChooser) "${allChannels.size} channels"
                            else "${state.queue.size} matched feeds for this event",
                            color = Color(0xFF8E8E93),
                            fontSize = 11.sp
                        )
                    }
                    IconButton(onClick = { showChannelChooser = false }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, "Close chooser", tint = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (showAllInChooser) {
                    OutlinedTextField(
                        value = chooserSearch,
                        onValueChange = { chooserSearch = it },
                        placeholder = { Text("Search all channels...", color = Color(0xFF636366), fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Color(0xFF8E8E93), modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF48484A),
                            unfocusedBorderColor = Color(0xFF2C2C2E),
                            focusedContainerColor = Color(0xFF1C1C1E),
                            unfocusedContainerColor = Color(0xFF1C1C1E),
                            cursorColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(chooserChannels, key = { idx, item -> "c_${item.id}_$idx" }) { _, item ->
                        val isActive = item.id == channel?.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isActive) Color(0x33FF3B30) else Color(0xFF1C1C1E))
                                .border(1.dp, if (isActive) Color(0xFFFF3B30) else Color(0xFF2C2C2E), RoundedCornerShape(10.dp))
                                .clickable {
                                    val newQueue = if (showAllInChooser) allChannels else state.queue
                                    val newLabel = if (showAllInChooser) "All Channels" else state.queueLabel
                                    playbackManager.playChannel(
                                        channel = item,
                                        queue = newQueue,
                                        queueLabel = newLabel,
                                        isEventMatchedQueue = !showAllInChooser,
                                        resetTriedSet = true
                                    )
                                    showChannelChooser = false
                                }
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isActive) Icons.Rounded.PlayArrow else Icons.Rounded.Tv,
                                contentDescription = null,
                                tint = if (isActive) Color(0xFFFF3B30) else Color(0xFF8E8E93),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.name, color = Color.White, fontSize = 13.sp, fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (item.playlistName.isNotBlank()) {
                                        Text(item.playlistName, color = Color(0xFF60A5FA), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                    Text(item.groupTitle, color = Color(0xFF8E8E93), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = { showAllInChooser = !showAllInChooser; chooserSearch = "" },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, Color(0xFF3A3A3C)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (showAllInChooser) "Back to Matched Feeds (${state.queue.size})" else "Browse All Playlist Channels",
                        color = Color.White,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // Translucent "Live & Today's Games" Overlay directly on top of the playing video (Mobile)
        AnimatedVisibility(
            visible = showLiveGamesOverlay,
            enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { -it }) + fadeOut(),
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            val sourceGames = if (liveOverlayShowAllToday) todayGamesList else liveGamesList
            val activeLeagues = remember(sourceGames) {
                listOf(League.ALL) + sourceGames.map { it.league }.distinct()
            }
            val visibleLive = remember(sourceGames, liveOverlayLeague) {
                if (liveOverlayLeague == League.ALL) sourceGames
                else sourceGames.filter { it.league == liveOverlayLeague }
            }
            var matchedMap by remember { mutableStateOf<Map<String, List<com.apexsports.app.domain.model.ChannelMatch>>>(emptyMap()) }
            LaunchedEffect(visibleLive, channelIndex) {
                if (channelIndex.isEmpty || visibleLive.isEmpty()) {
                    matchedMap = emptyMap()
                } else {
                    matchedMap = withContext(Dispatchers.Default) {
                        visibleLive.associate { g -> g.id to BroadcastMatcher.matchGameIndexed(g, channelIndex) }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(340.dp)
                    .background(Color(0xEB0B0E14))
                    .border(1.dp, Color.White.copy(alpha = 0.10f))
                    .safeDrawingPadding()
                    .padding(14.dp)
                    .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {}
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PulsingLiveDot(size = 6.dp)
                        Text(
                            text = if (liveOverlayShowAllToday) "Today (${todayGamesList.size})" else "Live (${liveGamesList.size})",
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = { showLiveGamesOverlay = false }) {
                        Icon(Icons.Rounded.Close, "Close live games", tint = Color.White)
                    }
                }

                // Live Now / Today toggle pills
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 6.dp)
                ) {
                    Text(
                        text = "Live Now (${liveGamesList.size})",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (!liveOverlayShowAllToday) Color.Black else Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (!liveOverlayShowAllToday) Color.White else Color.White.copy(alpha = 0.12f))
                            .clickable { liveOverlayShowAllToday = false; liveOverlayLeague = League.ALL }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                    Text(
                        text = "Today (${todayGamesList.size})",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (liveOverlayShowAllToday) Color.Black else Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (liveOverlayShowAllToday) Color.White else Color.White.copy(alpha = 0.12f))
                            .clickable { liveOverlayShowAllToday = true; liveOverlayLeague = League.ALL }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                if (activeLeagues.size > 2) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        itemsIndexed(activeLeagues, key = { i, lg -> "ovlg_${lg.id}_$i" }) { _, lg ->
                            val sel = lg == liveOverlayLeague
                            Text(
                                text = lg.label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (sel) Color.Black else Color.White,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (sel) Color.White else Color.White.copy(alpha = 0.14f))
                                    .clickable { liveOverlayLeague = lg }
                                    .padding(horizontal = 11.dp, vertical = 5.dp)
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(6.dp))
                }

                if (liveGamesLoading && visibleLive.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                    }
                } else if (visibleLive.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (liveOverlayShowAllToday) "No games found for today."
                            else "No live games right now.\nTap Today above to see upcoming matchups.",
                            color = Color(0xFFAEAEB2),
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(visibleLive, key = { i, g -> "ovg_${g.compositeKey}_$i" }) { _, game ->
                            val matches = matchedMap[game.id].orEmpty()
                            val best = matches.firstOrNull()
                            val isFav = game.hasFavoriteTeam(favoriteKeys)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xCC1C1C1E))
                                    .border(
                                        1.dp,
                                        if (isFav) Color(0x66FFD60A) else Color.White.copy(alpha = 0.10f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        if (best != null) {
                                            playbackManager.playChannel(
                                                channel = best.channel,
                                                queue = matches.map { it.channel },
                                                queueLabel = game.displayMatchup,
                                                resetTriedSet = true
                                            )
                                            showLiveGamesOverlay = false
                                        }
                                    }
                                    .padding(11.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (game.isLive) {
                                            "${game.leagueSubtitle ?: game.league.label} • ${game.shortDetail.ifBlank { "Live" }}"
                                        } else {
                                            "${game.leagueSubtitle ?: game.league.label} • ${game.formattedLocalStartTime()}"
                                        },
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (game.isLive) Color(0xFFFF453A) else Color(0xFFAEAEB2),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (best != null) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = "▶ ${best.matchedBroadcast}",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF30D158),
                                                maxLines = 1
                                            )
                                        }
                                    } else {
                                        Text("No match", fontSize = 10.sp, color = Color(0xFF8E8E93))
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.weight(1f)) {
                                        TeamLogo(game.awayTeam.logoUrl, game.awayTeam.abbreviation, game.awayTeam.colorHex, size = 20.dp)
                                        Text(
                                            text = game.awayTeam.shortDisplayName.ifBlank { game.awayTeam.abbreviation },
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (!game.isUpcoming) {
                                        Text(game.awayTeam.score, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.weight(1f)) {
                                        TeamLogo(game.homeTeam.logoUrl, game.homeTeam.abbreviation, game.homeTeam.colorHex, size = 20.dp)
                                        Text(
                                            text = game.homeTeam.shortDisplayName.ifBlank { game.homeTeam.abbreviation },
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (!game.isUpcoming) {
                                        Text(game.homeTeam.score, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomPill(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.16f))
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(16.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

@Composable
private fun SettingsDrawerRow(icon: ImageVector, title: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF1C1C1E))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(19.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text(value, color = Color(0xFF8E8E93), fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

private fun formatDurationMs(ms: Long): String {
    val totalSeconds = (ms / 1_000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%02d:%02d".format(minutes, seconds)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

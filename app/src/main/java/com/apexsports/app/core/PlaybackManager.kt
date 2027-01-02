package com.apexsports.app.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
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
import com.apexsports.app.data.repository.SettingsRepository
import com.apexsports.app.domain.model.AdaptiveQualityCap
import com.apexsports.app.domain.model.BufferProfile
import com.apexsports.app.domain.model.IptvChannel
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlaybackUiState(
    val currentChannel: IptvChannel? = null,
    val queue: List<IptvChannel> = emptyList(),
    val queueLabel: String = "Channels",
    val isEventMatchedQueue: Boolean = false,
    val isReplay: Boolean = false,
    val activeUrl: String = "",
    val usingFallbackFormat: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val errorMessage: String? = null,
    val failoverBanner: String? = null,
    val autoFailoverEnabled: Boolean = true,
    val stallTimeoutSeconds: Int = 10,
    val backgroundPlayEnabled: Boolean = false,
    val isInBackgroundService: Boolean = false,
    val triedChannelIds: Set<String> = emptySet(),
    val streamStartupMs: Long? = null,
    val failoverAttempts: Int = 0,
    val bufferingEvents: Int = 0,
    val playbackErrors: Int = 0
) {
    val currentIndexInQueue: Int
        get() = currentChannel?.let { cur -> queue.indexOfFirst { it.id == cur.id } } ?: -1

    val hasNextInQueue: Boolean
        get() = queue.size > 1 && currentIndexInQueue >= 0

    val hasPrevInQueue: Boolean
        get() = queue.size > 1 && currentIndexInQueue >= 0
}

@OptIn(UnstableApi::class)
class PlaybackManager(
    private val context: Context,
    private val settingsRepository: SettingsRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    /**
     * Lightweight per-channel reliability score fed into BroadcastMatcher:
     * positive = played smoothly recently, negative = errored/froze recently.
     */
    private val _channelHealthScores = MutableStateFlow<Map<String, Int>>(emptyMap())
    val channelHealthScores: StateFlow<Map<String, Int>> = _channelHealthScores.asStateFlow()

    private var exoPlayer: ExoPlayer? = null
    private var trackSelector: DefaultTrackSelector? = null
    private var currentQualityCap: AdaptiveQualityCap = AdaptiveQualityCap.FULL
    private var currentBufferProfile: BufferProfile = BufferProfile.BALANCED
    private var builtBufferProfile: BufferProfile? = null
    private var watchdogJob: Job? = null
    private var bannerClearJob: Job? = null
    private var healthPersistJob: Job? = null
    private var healthScoresDirty = false
    private var triedFallbackForCurrent = false
    private var streamPreparedAtMs = 0L
    private var lastObservedPosition = -1L
    private var stagnantSeconds = 0
    private var healthySeconds = 0
    private var recordedHealthyForCurrent = false
    private var userManuallyPaused = false
    private var needsSurfaceReload = false
    private var lastReloadRequestMs = 0L
    private var lastSkipRequestMs = 0L
    private var hasAudioFocus = false
    private var noisyReceiverRegistered = false
    private var audioFocusRequest: AudioFocusRequest? = null
    private val audioManager by lazy { context.getSystemService(AudioManager::class.java) }

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                exoPlayer?.pause()
                userManuallyPaused = true
            }
        }
    }

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { change ->
        val p = exoPlayer ?: return@OnAudioFocusChangeListener
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasAudioFocus = false
                userManuallyPaused = true
                if (p.isPlaying) p.pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                hasAudioFocus = false
                if (p.isPlaying) p.pause()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                p.volume = 0.25f
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasAudioFocus = true
                p.volume = 1f
                if (!userManuallyPaused && _state.value.currentChannel != null && _state.value.errorMessage == null) {
                    p.play()
                }
            }
        }
    }

    /**
     * Reference count prevents an exiting PlayerScreen's onDispose (during Compose
     * navigation transitions) from stopping or backgrounding a newly entered PlayerScreen.
     */
    private var activePlayerScreenCount = 0

    init {
        scope.launch {
            settingsRepository.autoFailoverEnabled.collect { enabled ->
                _state.update { it.copy(autoFailoverEnabled = enabled) }
            }
        }
        scope.launch {
            settingsRepository.stallTimeoutSeconds.collect { seconds ->
                _state.update { it.copy(stallTimeoutSeconds = seconds) }
            }
        }
        scope.launch {
            settingsRepository.backgroundPlayEnabled.collect { enabled ->
                _state.update { it.copy(backgroundPlayEnabled = enabled) }
                if (!enabled && _state.value.isInBackgroundService) {
                    stopBackgroundService()
                }
            }
        }
        scope.launch {
            settingsRepository.channelHealthScores.collect { persisted ->
                if (_channelHealthScores.value.isEmpty() && persisted.isNotEmpty()) {
                    _channelHealthScores.value = persisted
                }
            }
        }
        scope.launch {
            settingsRepository.adaptiveQualityCap.collect { cap ->
                currentQualityCap = cap
                applyQualityCap(cap)
            }
        }
        scope.launch {
            settingsRepository.bufferProfile.collect { profile ->
                currentBufferProfile = profile
            }
        }
    }

    private fun applyQualityCap(cap: AdaptiveQualityCap) {
        val ts = trackSelector ?: return
        val maxH = cap.maxHeight
        val maxW = when (cap) {
            AdaptiveQualityCap.P720 -> 1280
            AdaptiveQualityCap.P1080 -> 1920
            AdaptiveQualityCap.FULL -> Int.MAX_VALUE
        }
        ts.setParameters(
            ts.buildUponParameters().setMaxVideoSize(maxW, maxH)
        )
    }

    fun getOrCreatePlayer(): ExoPlayer {
        exoPlayer?.let { return it }

        val isTv = com.apexsports.app.BuildConfig.IS_TV
        val profile = currentBufferProfile
        builtBufferProfile = profile

        val (connectSec, readSec) = when (profile) {
            BufferProfile.LIGHT -> 8L to 15L
            BufferProfile.BALANCED -> 15L to 30L
            BufferProfile.DEEP -> 15L to 35L
        }
        val dataSourceFactory = OkHttpDataSource.Factory(
            NetworkModule.buildStreamingClient(connectSec, readSec)
        )
        val minRetryCount = if (profile == BufferProfile.LIGHT) 1 else 2
        val loadErrorPolicy = object : DefaultLoadErrorHandlingPolicy(minRetryCount) {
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

        // Note: Media3 buffer targets are allocation/loading policies, not strict total RSS ceilings.
        val loadControl = if (isTv) {
            val playbackMs = when (profile) {
                BufferProfile.LIGHT -> 900
                BufferProfile.BALANCED -> 1_200
                BufferProfile.DEEP -> 2_000
            }
            val minMs = minOf(profile.minMs, profile.maxMs)
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(minMs, profile.maxMs, playbackMs, playbackMs + 800)
                .setTargetBufferBytes(bufferTargetBytesFor(profile, isTv = true))
                .setPrioritizeTimeOverSizeThresholds(false)
                .build()
        } else {
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(profile.minMs, profile.maxMs, profile.playbackMs, profile.playbackMs + 1_000)
                .build()
        }

        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)

        val ts = DefaultTrackSelector(context).also {
            trackSelector = it
            it.setParameters(
                it.buildUponParameters().setMaxVideoSize(
                    when (currentQualityCap) {
                        AdaptiveQualityCap.P720 -> 1280
                        AdaptiveQualityCap.P1080 -> 1920
                        AdaptiveQualityCap.FULL -> Int.MAX_VALUE
                    },
                    currentQualityCap.maxHeight
                )
            )
        }
        return ExoPlayer.Builder(context, renderersFactory)
            .setTrackSelector(ts)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .build()
            .apply {
                playWhenReady = true
                addListener(playerListener)
                exoPlayer = this
            }
    }

    private fun recreatePlayerForBufferProfileIfNeeded() {
        if (exoPlayer == null || builtBufferProfile == currentBufferProfile) return
        exoPlayer?.removeListener(playerListener)
        exoPlayer?.stop()
        exoPlayer?.release()
        exoPlayer = null
        trackSelector = null
    }

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            _state.update {
                it.copy(
                    isBuffering = buffering,
                    bufferingEvents = if (buffering && !it.isBuffering && it.streamStartupMs != null) {
                        it.bufferingEvents + 1
                    } else it.bufferingEvents,
                    errorMessage = if (playbackState == Player.STATE_READY) null else it.errorMessage,
                    streamStartupMs = if (playbackState == Player.STATE_READY && it.streamStartupMs == null && streamPreparedAtMs > 0L) {
                        (SystemClock.elapsedRealtime() - streamPreparedAtMs).coerceAtLeast(0L)
                    } else it.streamStartupMs
                )
            }
            if (playbackState == Player.STATE_READY) {
                stagnantSeconds = 0
                updateServiceNotificationIfRunning()
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            updateServiceNotificationIfRunning()
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update { it.copy(playbackErrors = it.playbackErrors + 1) }
            _state.value.currentChannel?.id?.let { recordChannelHealth(it, delta = -18) }
            handleStreamFailure(formatPlaybackError(error))
        }
    }

    fun playChannel(
        channel: IptvChannel,
        queue: List<IptvChannel> = emptyList(),
        queueLabel: String = "Channels",
        isEventMatchedQueue: Boolean = false,
        isReplay: Boolean = false,
        resetTriedSet: Boolean = true,
        bannerMessage: String? = null
    ) {
        val currentState = _state.value
        val existingPlayer = exoPlayer
        val isSameChannel = currentState.currentChannel?.id == channel.id &&
            existingPlayer != null &&
            currentState.errorMessage == null &&
            bannerMessage == null &&
            resetTriedSet

        if (isSameChannel) {
            if (queue.isNotEmpty()) {
                _state.update {
                    it.copy(
                        queue = queue,
                        queueLabel = queueLabel,
                        isEventMatchedQueue = isEventMatchedQueue,
                        isReplay = isReplay
                    )
                }
            }
            userManuallyPaused = false
            // If already playing smoothly in background, keep it alive without re-opening HTTP socket!
            if (existingPlayer.playbackState == Player.STATE_READY && existingPlayer.playWhenReady && existingPlayer.isPlaying) {
                startWatchdog()
            } else {
                reloadStreamInternal(currentState.activeUrl.ifBlank { channel.streamUrl })
            }
            return
        }

        val effectiveQueue = when {
            queue.isNotEmpty() -> queue
            currentState.queue.any { it.id == channel.id } -> currentState.queue
            else -> listOf(channel)
        }

        triedFallbackForCurrent = false
        lastObservedPosition = -1L
        stagnantSeconds = 0
        healthySeconds = 0
        recordedHealthyForCurrent = false
        userManuallyPaused = false
        needsSurfaceReload = false

        val triedIds = if (resetTriedSet) setOf(channel.id) else currentState.triedChannelIds + channel.id
        _state.update {
            it.copy(
                currentChannel = channel,
                queue = effectiveQueue,
                queueLabel = queueLabel,
                isEventMatchedQueue = isEventMatchedQueue || currentState.isEventMatchedQueue && queue.isEmpty(),
                isReplay = isReplay,
                activeUrl = channel.streamUrl,
                usingFallbackFormat = false,
                isBuffering = true,
                errorMessage = null,
                streamStartupMs = null,
                failoverAttempts = if (resetTriedSet) 0 else currentState.failoverAttempts + 1,
                bufferingEvents = if (resetTriedSet) 0 else currentState.bufferingEvents,
                playbackErrors = if (resetTriedSet) 0 else currentState.playbackErrors,
                triedChannelIds = triedIds
            )
        }

        if (bannerMessage != null) {
            showBanner(bannerMessage)
        }

        recreatePlayerForBufferProfileIfNeeded()
        prepareStream(channel.streamUrl)
        startWatchdog()
        updateServiceNotificationIfRunning()
    }

    fun seekTo(positionMs: Long) {
        val player = exoPlayer ?: return
        val maxDur = player.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
        player.seekTo(positionMs.coerceIn(0L, maxDur))
        lastObservedPosition = -1L
        stagnantSeconds = 0
    }

    fun seekBy(deltaMs: Long) {
        val player = exoPlayer ?: return
        seekTo(player.currentPosition + deltaMs)
    }

    /**
     * Cleanly resets and re-prepares the live stream (never calls seekToDefaultPosition on
     * unseekable MPEG-TS IPTV streams, which previously froze playback after backing out).
     */
    fun reloadStream() {
        val now = SystemClock.elapsedRealtime()
        // Debounce rapid double-taps so we don't hammer Xtream connection limits
        if (now - lastReloadRequestMs < 500L) return
        lastReloadRequestMs = now
        val channel = _state.value.currentChannel ?: return
        val url = _state.value.activeUrl.ifBlank { channel.streamUrl }
        userManuallyPaused = false
        triedFallbackForCurrent = false
        reloadStreamInternal(url)
    }

    private fun reloadStreamInternal(url: String) {
        lastObservedPosition = -1L
        stagnantSeconds = 0
        needsSurfaceReload = false
        streamPreparedAtMs = SystemClock.elapsedRealtime()
        _state.update {
            it.copy(
                activeUrl = url,
                isBuffering = true,
                streamStartupMs = null,
                errorMessage = null
            )
        }
        val player = getOrCreatePlayer()
        runCatching { player.stop() }
        player.setMediaItem(buildMediaItem(url))
        player.prepare()
        player.playWhenReady = true
        startWatchdog()
        updateServiceNotificationIfRunning()
    }

    private fun ensurePlayerResumed(player: ExoPlayer, fallbackUrl: String) {
        val url = _state.value.activeUrl.ifBlank { fallbackUrl }
        if (needsSurfaceReload || player.playbackState == Player.STATE_IDLE ||
            player.playbackState == Player.STATE_ENDED || !player.isPlaying
        ) {
            reloadStreamInternal(url)
        } else {
            player.playWhenReady = true
            player.play()
        }
    }

    fun retryCurrent() {
        val channel = _state.value.currentChannel ?: return
        triedFallbackForCurrent = false
        lastObservedPosition = -1L
        stagnantSeconds = 0
        healthySeconds = 0
        recordedHealthyForCurrent = false
        userManuallyPaused = false
        _state.update {
            it.copy(
                errorMessage = null,
                isBuffering = true,
                triedChannelIds = setOf(channel.id)
            )
        }
        prepareStream(_state.value.activeUrl.ifBlank { channel.streamUrl })
        startWatchdog()
    }

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        if (player.isPlaying) {
            userManuallyPaused = true
            player.pause()
        } else {
            userManuallyPaused = false
            ensurePlayerResumed(player, _state.value.activeUrl)
        }
        updateServiceNotificationIfRunning()
    }

    fun toggleStreamFormat() {
        val cur = _state.value
        val channel = cur.currentChannel ?: return
        val fallback = channel.fallbackStreamUrl ?: return
        val nextUsingFallback = !cur.usingFallbackFormat
        val nextUrl = if (nextUsingFallback) fallback else channel.streamUrl
        lastObservedPosition = -1L
        stagnantSeconds = 0
        healthySeconds = 0
        recordedHealthyForCurrent = false
        userManuallyPaused = false
        _state.update {
            it.copy(
                usingFallbackFormat = nextUsingFallback,
                activeUrl = nextUrl,
                isBuffering = true,
                streamStartupMs = null,
                errorMessage = null
            )
        }
        prepareStream(nextUrl)
        startWatchdog()
        showBanner("Switched to ${if (resolveStreamMimeType(nextUrl) == MimeTypes.APPLICATION_M3U8) "HLS (.m3u8)" else "MPEG-TS (.ts)"}")
    }

    fun skipNext(manual: Boolean = true) {
        if (manual) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastSkipRequestMs < 150L) return
            lastSkipRequestMs = now
        }
        val cur = _state.value
        if (cur.queue.size <= 1) return
        val currentIdx = cur.currentIndexInQueue
        val nextIdx = if (currentIdx < 0) 0 else (currentIdx + 1) % cur.queue.size
        playChannel(
            channel = cur.queue[nextIdx],
            queue = cur.queue,
            queueLabel = cur.queueLabel,
            resetTriedSet = manual,
            bannerMessage = if (manual) null else "Switching to ${cur.queue[nextIdx].name}"
        )
    }

    fun skipPrevious() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastSkipRequestMs < 150L) return
        lastSkipRequestMs = now
        val cur = _state.value
        if (cur.queue.size <= 1) return
        val currentIdx = cur.currentIndexInQueue
        val prevIdx = if (currentIdx <= 0) cur.queue.lastIndex else currentIdx - 1
        playChannel(
            channel = cur.queue[prevIdx],
            queue = cur.queue,
            queueLabel = cur.queueLabel,
            resetTriedSet = true
        )
    }

    fun onEnterPlayerScreen() {
        activePlayerScreenCount++
        stopBackgroundService()
        val cur = _state.value
        val player = exoPlayer
        // Only reload if actually idle/errored/stopped; keep smooth background stream alive!
        if (player != null && cur.currentChannel != null && cur.errorMessage == null && !userManuallyPaused) {
            if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED ||
                (!player.isPlaying && player.playbackState != Player.STATE_BUFFERING)
            ) {
                reloadStreamInternal(cur.activeUrl.ifBlank { cur.currentChannel.streamUrl })
            } else {
                needsSurfaceReload = false
                player.playWhenReady = true
                player.play()
                startWatchdog()
            }
        }
    }

    fun onLeavePlayerScreen() {
        activePlayerScreenCount = (activePlayerScreenCount - 1).coerceAtLeast(0)
        if (activePlayerScreenCount > 0) return

        val cur = _state.value
        if (cur.backgroundPlayEnabled && cur.currentChannel != null && cur.errorMessage == null && (cur.isPlaying || cur.isBuffering)) {
            needsSurfaceReload = true
            startBackgroundService()
        } else if (!cur.backgroundPlayEnabled) {
            stop()
        }
    }

    fun stop() {
        watchdogJob?.cancel()
        watchdogJob = null
        bannerClearJob?.cancel()
        exoPlayer?.removeListener(playerListener)
        exoPlayer?.stop()
        exoPlayer?.release()
        exoPlayer = null
        trackSelector = null
        builtBufferProfile = null
        flushChannelHealthIfDirty()
        releaseAudioFocusAndNoisyReceiver()
        userManuallyPaused = false
        stopBackgroundService()
        _state.update {
            it.copy(
                currentChannel = null,
                isPlaying = false,
                isBuffering = false,
                errorMessage = null,
                failoverBanner = null,
                isInBackgroundService = false,
                triedChannelIds = emptySet()
            )
        }
    }

    private fun prepareStream(url: String) {
        streamPreparedAtMs = SystemClock.elapsedRealtime()
        requestAudioFocusAndNoisyReceiver()
        val player = getOrCreatePlayer()
        val mediaItem = buildMediaItem(url)
        player.setMediaItem(mediaItem)
        player.prepare()
        player.playWhenReady = true
    }

    private fun requestAudioFocusAndNoisyReceiver() {
        if (!hasAudioFocus) {
            runCatching {
                val am = audioManager ?: return@runCatching
                val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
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
                hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            }
        }
        if (!noisyReceiverRegistered) {
            runCatching {
                context.registerReceiver(becomingNoisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
                noisyReceiverRegistered = true
            }
        }
    }

    private fun releaseAudioFocusAndNoisyReceiver() {
        hasAudioFocus = false
        runCatching {
            val am = audioManager ?: return@runCatching
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(audioFocusListener)
            }
        }
        if (noisyReceiverRegistered) {
            runCatching { context.unregisterReceiver(becomingNoisyReceiver) }
            noisyReceiverRegistered = false
        }
    }

    private fun handleStreamFailure(reason: String) {
        val cur = _state.value
        val channel = cur.currentChannel ?: return

        val fallbackUrl = channel.fallbackStreamUrl
        if (!triedFallbackForCurrent && !fallbackUrl.isNullOrBlank()) {
            triedFallbackForCurrent = true
            val extLabel = if (resolveStreamMimeType(fallbackUrl) == MimeTypes.APPLICATION_M3U8) ".m3u8" else ".ts"
            _state.update {
                it.copy(
                    activeUrl = fallbackUrl,
                    usingFallbackFormat = true,
                    isBuffering = true,
                    streamStartupMs = null,
                    failoverAttempts = cur.failoverAttempts + 1,
                    errorMessage = null
                )
            }
            stagnantSeconds = 0
            lastObservedPosition = -1L
            showBanner("Retrying ${channel.name} with $extLabel...")
            prepareStream(fallbackUrl)
            return
        }

        if (cur.autoFailoverEnabled && cur.queue.size > 1) {
            val currentIdx = cur.currentIndexInQueue.coerceAtLeast(0)
            val orderedCandidates = (1 until cur.queue.size).map { offset ->
                cur.queue[(currentIdx + offset) % cur.queue.size]
            }
            val nextChannel = chooseReliableFailoverChannel(
                orderedCandidates,
                cur.triedChannelIds,
                _channelHealthScores.value
            )
            if (nextChannel != null) {
                playChannel(
                    channel = nextChannel,
                    queue = cur.queue,
                    queueLabel = cur.queueLabel,
                    isReplay = cur.isReplay,
                    isEventMatchedQueue = cur.isEventMatchedQueue,
                    resetTriedSet = false,
                    bannerMessage = "Frozen/offline — failing over to ${nextChannel.name}"
                )
                return
            }
        }

        watchdogJob?.cancel()
        _state.update {
            it.copy(
                isBuffering = false,
                errorMessage = reason
            )
        }
    }

    private fun startWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = scope.launch {
            while (isActive) {
                delay(1_000L)
                val player = exoPlayer ?: continue
                val cur = _state.value
                val channel = cur.currentChannel ?: continue
                if (cur.errorMessage != null || userManuallyPaused || !player.playWhenReady) {
                    stagnantSeconds = 0
                    healthySeconds = 0
                    continue
                }

                val pos = player.currentPosition
                val isAdvancing = player.playbackState == Player.STATE_READY &&
                    lastObservedPosition >= 0L &&
                    pos > lastObservedPosition

                if (isAdvancing) {
                    stagnantSeconds = 0
                    healthySeconds++
                    if (!recordedHealthyForCurrent && healthySeconds >= 5) {
                        recordedHealthyForCurrent = true
                        recordChannelHealth(channel.id, delta = 6)
                    }
                } else {
                    val stuckBuffering = player.playbackState == Player.STATE_BUFFERING
                    val stuckPosition = player.playbackState == Player.STATE_READY &&
                        lastObservedPosition >= 0L &&
                        pos == lastObservedPosition
                    if (stuckBuffering || stuckPosition) {
                        stagnantSeconds++
                        healthySeconds = 0
                    }
                }
                lastObservedPosition = pos

                if (cur.autoFailoverEnabled && cur.stallTimeoutSeconds > 0 &&
                    stagnantSeconds >= cur.stallTimeoutSeconds) {
                    stagnantSeconds = 0
                    recordChannelHealth(channel.id, delta = -15)
                    handleStreamFailure("Stream stopped responding (timed out after ${cur.stallTimeoutSeconds}s).")
                }
            }
        }
    }

    private fun recordChannelHealth(channelId: String, delta: Int) {
        val current = _channelHealthScores.value
        val nextScore = ((current[channelId] ?: 0) + delta).coerceIn(-45, 24)
        if (current[channelId] == nextScore) return
        val updated = HashMap(current).apply {
            put(channelId, nextScore)
            if (size > MAX_HEALTH_SCORE_ENTRIES) {
                val excess = size - MAX_HEALTH_SCORE_ENTRIES
                entries.sortedBy { kotlin.math.abs(it.value) }
                    .take(excess)
                    .map { it.key }
                    .forEach { remove(it) }
            }
        }
        _channelHealthScores.value = updated
        healthScoresDirty = true
        healthPersistJob?.cancel()
        healthPersistJob = scope.launch {
            delay(5_000L)
            if (healthScoresDirty) {
                healthScoresDirty = false
                settingsRepository.saveChannelHealthScores(_channelHealthScores.value)
            }
        }
    }

    private fun flushChannelHealthIfDirty() {
        healthPersistJob?.cancel()
        if (!healthScoresDirty) return
        healthScoresDirty = false
        val snapshot = _channelHealthScores.value
        scope.launch {
            settingsRepository.saveChannelHealthScores(snapshot)
        }
    }

    private fun showBanner(message: String) {
        bannerClearJob?.cancel()
        _state.update { it.copy(failoverBanner = message) }
        bannerClearJob = scope.launch {
            delay(4_000L)
            _state.update { it.copy(failoverBanner = null) }
        }
    }

    private fun startBackgroundService() {
        val intent = Intent(context, BackgroundPlaybackService::class.java).apply {
            action = BackgroundPlaybackService.ACTION_START
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
            _state.update { it.copy(isInBackgroundService = true) }
        }
    }

    private fun updateServiceNotificationIfRunning() {
        if (!_state.value.isInBackgroundService) return
        val intent = Intent(context, BackgroundPlaybackService::class.java).apply {
            action = BackgroundPlaybackService.ACTION_UPDATE
        }
        runCatching { context.startService(intent) }
    }

    private fun stopBackgroundService() {
        if (!_state.value.isInBackgroundService) return
        val intent = Intent(context, BackgroundPlaybackService::class.java).apply {
            action = BackgroundPlaybackService.ACTION_DETACH
        }
        runCatching { context.startService(intent) }
        _state.update { it.copy(isInBackgroundService = false) }
    }

    private fun buildMediaItem(url: String, isReplay: Boolean = _state.value.isReplay): MediaItem {
        val mimeType = resolveStreamMimeType(url)
        return MediaItem.Builder()
            .setUri(Uri.parse(url))
            .apply {
                if (mimeType != null) setMimeType(mimeType)
                if (!isReplay) {
                    setLiveConfiguration(
                        MediaItem.LiveConfiguration.Builder()
                            .setMaxPlaybackSpeed(1.02f)
                            .build()
                    )
                }
            }
            .build()
    }

    private fun formatPlaybackError(error: PlaybackException): String {
        val httpCode = (error.cause as? HttpDataSource.InvalidResponseCodeException)?.responseCode
        return when {
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                "Network connection failed. Check your connection and try again."

            httpCode == 401 || httpCode == 403 ->
                "Stream authorization rejected (HTTP $httpCode). Check provider credentials."

            httpCode == 404 || httpCode == 410 ->
                "This feed is currently offline or unavailable (HTTP $httpCode)."

            httpCode == 429 || httpCode == 503 ->
                "IPTV server busy or connection limit reached (HTTP $httpCode)."

            error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
                "The IPTV server rejected this stream (check credentials or active connection limit)."

            error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED ->
                "Video decoder error on this device. Try another feed or lower quality cap."

            error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
                error.errorCode == PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ->
                "Unsupported stream format. Try switching between .ts and .m3u8."

            else -> error.localizedMessage ?: "Playback failed (code ${error.errorCode})."
        }
    }

    private companion object {
        const val MAX_HEALTH_SCORE_ENTRIES = 200
    }
}

/**
 * Resolve stream MIME type strictly from URL path extension and explicit format query params
 * so hostnames or tokens containing ".ts"/".m3u8" never trigger false format hints.
 */
internal fun resolveStreamMimeType(url: String): String? {
    val withoutFragment = url.substringBefore('#')
    val path = withoutFragment.substringBefore('?').lowercase(Locale.ROOT)
    val query = withoutFragment.substringAfter('?', "").lowercase(Locale.ROOT)
    when {
        path.endsWith(".m3u8") -> return MimeTypes.APPLICATION_M3U8
        path.endsWith(".mpd") -> return MimeTypes.APPLICATION_MPD
        path.endsWith(".ts") || path.endsWith(".m2ts") -> return MimeTypes.VIDEO_MP2T
    }
    if (query.isNotEmpty()) {
        for (pair in query.split('&')) {
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val key = pair.substring(0, eq)
            val value = pair.substring(eq + 1)
            if (key == "output" || key == "type" || key == "format" || key == "extension") {
                when (value) {
                    "m3u8", "hls" -> return MimeTypes.APPLICATION_M3U8
                    "mpd", "dash" -> return MimeTypes.APPLICATION_MPD
                    "ts", "mpegts", "m2ts" -> return MimeTypes.VIDEO_MP2T
                }
            }
        }
    }
    return null
}

internal fun isNonRetryableHttpStatus(statusCode: Int): Boolean =
    statusCode == 401 || statusCode == 403 || statusCode == 404 || statusCode == 410

internal fun bufferTargetBytesFor(profile: BufferProfile, isTv: Boolean): Int {
    if (!isTv) return C.LENGTH_UNSET
    return when (profile) {
        BufferProfile.LIGHT -> 8 * 1024 * 1024
        BufferProfile.BALANCED -> 12 * 1024 * 1024
        BufferProfile.DEEP -> 18 * 1024 * 1024
    }
}


/**
 * Auto-failover only: trust observed reliability before language, then preserve
 * the channel-matcher queue order for equal scores. Manual switching is unchanged.
 */
internal fun chooseReliableFailoverChannel(
    candidates: List<IptvChannel>,
    triedIds: Set<String>,
    healthScores: Map<String, Int>
): IptvChannel? = candidates.asSequence()
    .filterNot { it.id in triedIds }
    .toList()
    .sortedWith(
        compareByDescending<IptvChannel> { healthScores[it.id] ?: 0 }
            .thenByDescending {
                when (it.language.lowercase()) {
                    "en", "eng", "english" -> 2
                    "es", "spa", "spanish" -> 1
                    else -> 0
                }
            }
    ).firstOrNull()

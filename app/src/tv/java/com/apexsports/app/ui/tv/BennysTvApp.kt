package com.apexsports.app.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexsports.app.ui.theme.ApexColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apexsports.app.core.AppContainer
import com.apexsports.app.core.TvWebServer
import com.apexsports.app.domain.matcher.BroadcastMatcher
import com.apexsports.app.domain.model.ContinueWatchingItem
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.League
import com.apexsports.app.ui.channels.ChannelsViewModel
import com.apexsports.app.ui.components.MatchupBottomSheet
import com.apexsports.app.ui.components.UpdateAvailableDialog
import com.apexsports.app.ui.multiview.MultiviewScreen
import com.apexsports.app.ui.scores.ScoresViewModel
import kotlinx.coroutines.launch

/**
 * Dedicated 10-foot Android TV root composable matching all user reference screenshots.
 * Hosts TvWebServer on port 8765 while active so QR Setup (/setup), Web Remote (/watch),
 * and mobile "Send to Android TV" (/api/pair/transfer) all work seamlessly.
 */
@Composable
fun BennysTvApp(container: AppContainer) {
    val scope = rememberCoroutineScope()
    var activeDestination by remember { mutableStateOf<TvDestination>(TvDestination.Home) }
    var isPlayerOpen by remember { mutableStateOf(false) }
    var isMultiviewOpen by remember { mutableStateOf(false) }
    var multiviewPrimaryChannel by remember { mutableStateOf<IptvChannel?>(null) }
    var multiviewSecondaryChannel by remember { mutableStateOf<IptvChannel?>(null) }
    var multiviewSecondaryGameId by remember { mutableStateOf<String?>(null) }
    var multiviewSecondaryBackups by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }
    val savedMultiviewLayout by container.settingsRepository.multiviewLayout.collectAsStateWithLifecycle(
        initialValue = com.apexsports.app.domain.model.MultiviewLayout.AUTO
    )
    var selectedGame by remember { mutableStateOf<Game?>(null) }
    var statsGame by remember { mutableStateOf<Game?>(null) }
    var lastWebEvent by remember { mutableStateOf<String?>(null) }
    var tvToastMessage by remember { mutableStateOf<String?>(null) }
    var recentTvChannels by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }

    LaunchedEffect(tvToastMessage) {
        if (tvToastMessage != null) {
            delay(7_000L)
            tvToastMessage = null
        }
    }

    val playbackState by container.playbackManager.state.collectAsStateWithLifecycle()
    val allChannels by container.iptvRepository.channels.collectAsStateWithLifecycle()
    val leagueOrder by container.settingsRepository.leagueOrder.collectAsStateWithLifecycle(League.concreteLeagues)
    val hiddenLeagues by container.settingsRepository.hiddenLeagues.collectAsStateWithLifecycle(emptySet())
    val pinnedLeagues = remember(leagueOrder, hiddenLeagues) {
        leagueOrder.filter { it !in hiddenLeagues && it != League.ALL && it != League.SOCCER_ALL }
    }

    val scoresVm: ScoresViewModel = viewModel(
        factory = tvFactory {
            ScoresViewModel(
                espnRepository = container.espnRepository,
                iptvRepository = container.iptvRepository,
                settingsRepository = container.settingsRepository,
                playbackManager = container.playbackManager,
                gameAlertTracker = container.gameAlertTracker
            )
        }
    )
    val channelsVm: ChannelsViewModel = viewModel(
        factory = tvFactory {
            ChannelsViewModel(
                iptvRepository = container.iptvRepository,
                settingsRepository = container.settingsRepository,
                database = container.database
            )
        }
    )
    val scoresState by scoresVm.uiState.collectAsStateWithLifecycle()

    val openPlayer: (IptvChannel, List<IptvChannel>, String, Boolean) -> Unit = { ch, q, label, isReplay ->
        scope.launch {
            container.settingsRepository.pushContinueWatching(
                ContinueWatchingItem(
                    channelId = ch.id,
                    channelName = ch.name,
                    eventTitle = label,
                    playlistName = ch.playlistName,
                    timestampMillis = System.currentTimeMillis()
                )
            )
        }
        container.playbackManager.playChannel(
            channel = ch,
            queue = q,
            queueLabel = label,
            isReplay = isReplay,
            resetTriedSet = true
        )
        isPlayerOpen = true
    }

    // Always-on lightweight local HTTP server for QR Setup, Web Remote & mobile Send to TV
    val tvWebServer = remember(container) {
        TvWebServer(
            container = container,
            onPlayChannelOnTv = { compositeKey ->
                scope.launch {
                    runCatching {
                        val game = (scoresState.games + withContext(Dispatchers.IO) {
                            container.espnRepository.loadInstantCachedGames()
                        }).firstOrNull { it.compositeKey == compositeKey } ?: return@launch
                        val bestAndQueue = withContext(Dispatchers.Default) {
                            val idx = BroadcastMatcher.buildIndex(container.iptvRepository.channels.value)
                            val matches = BroadcastMatcher.matchGameIndexed(game, idx)
                            matches
                        }
                        val best = bestAndQueue.firstOrNull()
                        if (best != null) {
                            openPlayer(best.channel, bestAndQueue.map { it.channel }, game.displayMatchup, false)
                        } else {
                            tvToastMessage = "No matching IPTV channel found for ${game.displayMatchup}"
                        }
                    }.onFailure { err ->
                        tvToastMessage = "Remote playback error: ${err.localizedMessage}"
                    }
                }
            },
            onPlaySpecificChannelOnTv = { channelId, compositeKey, matchupLabel ->
                scope.launch {
                    runCatching {
                        val chosen = container.iptvRepository.channels.value.firstOrNull { it.id == channelId }
                        if (chosen == null) {
                            tvToastMessage = "Selected channel is no longer available."
                            return@launch
                        }
                        val game = (scoresState.games + withContext(Dispatchers.IO) {
                            container.espnRepository.loadInstantCachedGames()
                        }).firstOrNull { it.compositeKey == compositeKey }
                        val queue = if (game != null) {
                            withContext(Dispatchers.Default) {
                                val idx = BroadcastMatcher.buildIndex(container.iptvRepository.channels.value)
                                BroadcastMatcher.matchGameIndexed(game, idx).map { it.channel }
                            }.ifEmpty { listOf(chosen) }
                        } else {
                            listOf(chosen)
                        }
                        openPlayer(chosen, queue, matchupLabel.ifBlank { game?.displayMatchup ?: chosen.name }, false)
                    }.onFailure { err ->
                        tvToastMessage = "Remote playback error: ${err.localizedMessage}"
                    }
                }
            },
            onGetLiveGames = { scoresState.games },
            onConfigChanged = { msg ->
                lastWebEvent = msg
                tvToastMessage = msg
            }
        )
    }

    DisposableEffect(tvWebServer) {
        tvWebServer.start()
        onDispose { tvWebServer.stop() }
    }

    val openCurrentPlayer: (() -> Unit)? = playbackState.currentChannel?.let {
        { isPlayerOpen = true }
    }

    when {
        statsGame != null -> {
            val sg = statsGame!!
            val sgMatches = scoresState.matchedByGameId[sg.id].orEmpty()
            TvStatsScreen(
                game = sg,
                espnRepository = container.espnRepository,
                hasMatchedChannel = sgMatches.isNotEmpty(),
                onWatch = sgMatches.firstOrNull()?.let { best ->
                    {
                        statsGame = null
                        openPlayer(best.channel, sgMatches.map { it.channel }, sg.displayMatchup, sg.isFinal)
                    }
                },
                onBack = { statsGame = null }
            )
        }

        isPlayerOpen -> {
            TvPlayerScreen(
                playbackManager = container.playbackManager,
                liveGames = scoresState.games,
                favoriteTeamKeys = scoresState.favoriteTeamKeys,
                recentChannels = recentTvChannels,
                webRemoteUrl = tvWebServer.watchUrl,
                onRecordRecentChannel = { ch ->
                    recentTvChannels = (listOf(ch) + recentTvChannels.filterNot { it.id == ch.id }).take(12)
                },
                onPickLiveGame = { game ->
                    scope.launch {
                        val matches = withContext(Dispatchers.Default) {
                            val cached = scoresState.matchedByGameId[game.id]
                            if (!cached.isNullOrEmpty()) cached
                            else BroadcastMatcher.matchGameIndexed(
                                game,
                                BroadcastMatcher.buildIndex(container.iptvRepository.channels.value)
                            )
                        }
                        matches.firstOrNull()?.let { best ->
                            openPlayer(best.channel, matches.map { it.channel }, game.displayMatchup, false)
                        } ?: run {
                            tvToastMessage = "No matching IPTV channel found for ${game.displayMatchup}"
                        }
                    }
                },
                onOpenLiveGameMultiview = { game ->
                    scope.launch {
                        val currentPlaying = playbackState.currentChannel
                        val matches = withContext(Dispatchers.Default) {
                            val cached = scoresState.matchedByGameId[game.id]
                            if (!cached.isNullOrEmpty()) cached
                            else BroadcastMatcher.matchGameIndexed(
                                game,
                                BroadcastMatcher.buildIndex(container.iptvRepository.channels.value)
                            )
                        }
                        val second = matches.firstOrNull()?.channel
                        // Release single-player decoder & connection BEFORE opening Multiview!
                        container.playbackManager.stop()
                        multiviewPrimaryChannel = currentPlaying ?: second
                        multiviewSecondaryChannel = if (currentPlaying != null) second else null
                        multiviewSecondaryGameId = if (currentPlaying != null) game.id else null
                        multiviewSecondaryBackups = matches.map { it.channel }
                        isPlayerOpen = false
                        isMultiviewOpen = true
                    }
                },
                onBack = { isPlayerOpen = false },
                onOpenMultiview = {
                    multiviewPrimaryChannel = playbackState.currentChannel
                    multiviewSecondaryChannel = null
                    // Release single-player decoder & connection BEFORE opening Multiview!
                    container.playbackManager.stop()
                    isPlayerOpen = false
                    isMultiviewOpen = true
                }
            )
        }

        isMultiviewOpen -> {
            MultiviewScreen(
                initialChannel = multiviewPrimaryChannel,
                secondaryInitialChannel = multiviewSecondaryChannel,
                secondaryInitialGameId = multiviewSecondaryGameId,
                secondaryBackupQueue = multiviewSecondaryBackups,
                allChannels = allChannels,
                liveGames = scoresState.games,
                initialLayout = savedMultiviewLayout,
                onLayoutChanged = { layout -> scope.launch { container.settingsRepository.setMultiviewLayout(layout) } },
                onExpandToFullscreen = { ch, q, label ->
                    isMultiviewOpen = false
                    multiviewPrimaryChannel = null
                    multiviewSecondaryChannel = null
                    multiviewSecondaryGameId = null
                    multiviewSecondaryBackups = emptyList()
                    openPlayer(ch, q, label, false)
                },
                maxProviderConnections = container.iptvRepository.getMaxActiveConnectionsAllowed(),
                onBack = {
                    isMultiviewOpen = false
                    multiviewPrimaryChannel = null
                    multiviewSecondaryChannel = null
                    multiviewSecondaryGameId = null
                    multiviewSecondaryBackups = emptyList()
                }
            )
        }

        else -> {
            // Back button on any non-Home TV tab returns to Home cleanly instead of exiting the app
            BackHandler(enabled = activeDestination != TvDestination.Home && activeDestination != TvDestination.Settings) {
                activeDestination = TvDestination.Home
            }
            TvBackdrop {
                Box(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        TvSidebar(
                            active = activeDestination,
                            pinnedLeagues = pinnedLeagues,
                            liveCountsByLeague = scoresState.liveCountsByLeague,
                            onSelect = { dest ->
                                if (dest == TvDestination.Multiview) {
                                    multiviewPrimaryChannel = playbackState.currentChannel
                                    multiviewSecondaryChannel = null
                                    container.playbackManager.stop()
                                    isMultiviewOpen = true
                                } else {
                                    activeDestination = dest
                                }
                            }
                        )

                        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                            when (activeDestination) {
                                TvDestination.LiveTv -> TvLiveTvScreen(
                                    viewModel = channelsVm,
                                    onWatchChannel = { ch, q, label -> openPlayer(ch, q, label, false) }
                                )

                                TvDestination.Settings -> TvSettingsScreen(
                                    container = container,
                                    tvWebServer = tvWebServer,
                                    lastWebEvent = lastWebEvent,
                                    onOpenLiveTv = { activeDestination = TvDestination.LiveTv },
                                    onOpenPlayer = openCurrentPlayer
                                )

                                else -> TvHomeScreen(
                                    destination = activeDestination,
                                    scoresViewModel = scoresVm,
                                    container = container,
                                    onSelectDestination = { activeDestination = it },
                                    onOpenGame = { selectedGame = it },
                                    onWatchChannel = openPlayer,
                                    onOpenLiveTv = { activeDestination = TvDestination.LiveTv },
                                    onOpenPlayer = openCurrentPlayer
                                )
                            }
                        }
                    }

                    // Global floating confirmation toast visible on EVERY TV screen for QR setup & Send to TV!
                    tvToastMessage?.let { toast ->
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 18.dp, start = 24.dp, end = 24.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(ApexColors.SuccessGreenSoft)
                                .border(1.5.dp, ApexColors.SuccessGreen, RoundedCornerShape(14.dp))
                                .padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = ApexColors.SuccessGreen,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = toast,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = ApexColors.TextPrimary
                            )
                        }
                    }
                }
            }
        }
    }

    // Automatic Update / Later popup on TV (no need to dig into Settings!)
    UpdateAvailableDialog()

    selectedGame?.let { game ->
        val matches = scoresState.matchedByGameId[game.id].orEmpty()
        MatchupBottomSheet(
            game = game,
            matchedChannels = matches,
            allChannels = allChannels,
            favoriteTeamKeys = scoresState.favoriteTeamKeys,
            onToggleFavoriteTeam = scoresVm::toggleFavoriteTeam,
            onTogglePinChannel = { broadcast, chId, pinned ->
                if (pinned) scoresVm.unpinBroadcastChannel(broadcast)
                else scoresVm.pinBroadcastChannel(broadcast, chId)
            },
            onDismiss = { selectedGame = null },
            onWatchChannel = { ch, q, label ->
                selectedGame = null
                openPlayer(ch, q, label, false)
            },
            onWatchReplay = { ch, q, label ->
                selectedGame = null
                openPlayer(ch, q, label, true)
            },
            onOpenSettings = {
                selectedGame = null
                activeDestination = TvDestination.Settings
            },
            onOpenStats = {
                selectedGame = null
                statsGame = game
            }
        )
    }
}

@Suppress("UNCHECKED_CAST")
private fun <T : ViewModel> tvFactory(create: () -> T): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        override fun <VM : ViewModel> create(modelClass: Class<VM>): VM = create() as VM
    }

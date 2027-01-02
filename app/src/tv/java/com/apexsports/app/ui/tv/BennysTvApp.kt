package com.apexsports.app.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apexsports.app.core.AppContainer
import com.apexsports.app.core.TvWebServer
import com.apexsports.app.domain.matcher.BroadcastMatcher
import com.apexsports.app.domain.model.ContinueWatchingItem
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.MultiviewLayout
import com.apexsports.app.domain.model.SpoilerSettings
import com.apexsports.app.ui.channels.ChannelsViewModel
import com.apexsports.app.ui.components.UpdateAvailableDialog
import com.apexsports.app.ui.scores.ScoresViewModel
import com.apexsports.app.ui.theme.ApexColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Clean-sheet 10-foot Android TV root composable:
 * - Floating Top Pill Dock (Tonight • Channels • Replays • Multiview • Settings) reclaiming ~180dp of canvas
 * - Zero-Keyboard QR Onboarding on first launch when no playlists are configured
 * - Full-screen Broadcast Game Hub (replaces mobile MatchupBottomSheet)
 * - Always-on TvWebServer on port 8765 for QR Setup (/setup), Web Remote (/watch) & Send to TV
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun BennysTvApp(container: AppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeDestination by remember { mutableStateOf<TvDestination>(TvDestination.Home) }
    var isPlayerOpen by remember { mutableStateOf(false) }
    var isMultiviewOpen by remember { mutableStateOf(false) }
    var multiviewPrimaryChannel by remember { mutableStateOf<IptvChannel?>(null) }
    var multiviewSecondaryChannel by remember { mutableStateOf<IptvChannel?>(null) }
    var multiviewSecondaryGameId by remember { mutableStateOf<String?>(null) }
    var multiviewSecondaryBackups by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }
    var selectedGame by remember { mutableStateOf<Game?>(null) }
    var statsGame by remember { mutableStateOf<Game?>(null) }
    var statsFocusAway by remember { mutableStateOf(true) }
    var selectedNetworkId by remember { mutableStateOf<String?>(null) }
    var isNavDrawerOpen by remember { mutableStateOf(false) }
    var lastDrawerCloseMs by remember { mutableStateOf(0L) }
    var lastDirKeyCode by remember { mutableStateOf(-1) }
    val focusManager = LocalFocusManager.current
    var screenEnteredAtMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var drawerReturnTick by remember { mutableStateOf(0) }
    val screenEntryFocus = remember { FocusRequester() }
    val contentFocusMemory = remember { FocusRequester() }
    var contentHasFocus by remember { mutableStateOf(false) }
    var drawerOriginDestination by remember { mutableStateOf<TvDestination?>(null) }
    // Matchup is a distinct surface; its rail must share the same drawer owner.
    val eventContentFocus = remember { FocusRequester() }
    val eventEntryFocus = remember { FocusRequester() }
    var eventHasFocus by remember { mutableStateOf(false) }
    var eventDrawerReturnTick by remember { mutableStateOf(0) }
    var eventDrawerOriginGameId by remember { mutableStateOf<String?>(null) }
    var eventRailDirection by remember { mutableStateOf(-1) }
    var lastWebEvent by remember { mutableStateOf<String?>(null) }
    var tvToastMessage by remember { mutableStateOf<String?>(null) }
    var recentTvChannels by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }
    var dismissedOnboarding by remember { mutableStateOf(false) }
    val favoriteTeamsList by container.settingsRepository.favoriteTeams.collectAsStateWithLifecycle(emptyList())
    val hiddenLeaguesSet by container.settingsRepository.hiddenLeagues.collectAsStateWithLifecycle(emptySet())
    val leagueOrderList by container.settingsRepository.leagueOrder.collectAsStateWithLifecycle(
        com.apexsports.app.domain.model.League.concreteLeagues
    )

    val savedMultiviewLayout by container.settingsRepository.multiviewLayout.collectAsStateWithLifecycle(
        initialValue = MultiviewLayout.AUTO
    )
    val spoilers by container.settingsRepository.spoilerSettings.collectAsStateWithLifecycle(
        initialValue = SpoilerSettings()
    )
    val playlists by container.iptvRepository.playlists.collectAsStateWithLifecycle()
    val playbackState by container.playbackManager.state.collectAsStateWithLifecycle()
    // Remember which game was last opened so returning from Hub/Stats/Player keeps focus ownership clean
    val sharedChannelIndex by container.channelIndexFlow.collectAsStateWithLifecycle()

    val allChannels by container.iptvRepository.channels.collectAsStateWithLifecycle()
    LaunchedEffect(tvToastMessage) {
        if (tvToastMessage != null) {
            delay(7_000L)
            tvToastMessage = null
        }
    }

    val scoresVm: ScoresViewModel = viewModel(
        factory = tvFactory {
            ScoresViewModel(
                espnRepository = container.espnRepository,
                iptvRepository = container.iptvRepository,
                settingsRepository = container.settingsRepository,
                playbackManager = container.playbackManager,
                gameAlertTracker = container.gameAlertTracker,
                sharedChannelIndexFlow = container.channelIndexFlow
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
    val lifecycleOwner = LocalLifecycleOwner.current

    // Keep live scores & Upcoming -> Live transitions fresh across Home, Games, Leagues, Networks & Search.
    // Pauses automatically while backgrounded or during fullscreen video/multiview playback.
    LaunchedEffect(lifecycleOwner, scoresState.refreshInterval, isPlayerOpen, isMultiviewOpen) {
        if (scoresState.refreshInterval == com.apexsports.app.domain.model.RefreshInterval.MANUAL) return@LaunchedEffect
        if (isPlayerOpen || isMultiviewOpen) return@LaunchedEffect
        val intervalMs = scoresState.refreshInterval.seconds * 1_000L
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            scoresVm.pollIfNeeded()
            while (true) {
                delay(intervalMs)
                scoresVm.pollIfNeeded()
            }
        }
    }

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

    val watchBestForGame: (Game) -> Unit = { game ->
        scope.launch {
            val matches = withContext(Dispatchers.Default) {
                val cached = scoresState.matchedByGameId[game.id]
                if (!cached.isNullOrEmpty()) cached
                else BroadcastMatcher.matchGameIndexed(game, sharedChannelIndex)
            }
            val best = matches.firstOrNull()
            if (best != null) {
                openPlayer(best.channel, matches.map { it.channel }, game.displayMatchup, game.isFinal)
            } else {
                selectedGame = game
                tvToastMessage = "No auto-matched stream yet — pick a channel or check Live TV."
            }
        }
    }

    val openMultiviewForGame: (Game) -> Unit = { game ->
        scope.launch {
            val currentPlaying = playbackState.currentChannel
            val matches = withContext(Dispatchers.Default) {
                val cached = scoresState.matchedByGameId[game.id]
                if (!cached.isNullOrEmpty()) cached
                else BroadcastMatcher.matchGameIndexed(game, sharedChannelIndex)
            }
            val second = matches.firstOrNull()?.channel
            container.playbackManager.stop()
            multiviewPrimaryChannel = currentPlaying ?: second
            multiviewSecondaryChannel = if (currentPlaying != null) second else null
            multiviewSecondaryGameId = if (currentPlaying != null) game.id else null
            multiviewSecondaryBackups = matches.map { it.channel }
            selectedGame = null
            isPlayerOpen = false
            isMultiviewOpen = true
        }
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
                            BroadcastMatcher.matchGameIndexed(game, sharedChannelIndex)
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
                                BroadcastMatcher.matchGameIndexed(game, sharedChannelIndex).map { it.channel }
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
                scope.launch(Dispatchers.Main.immediate) {
                    lastWebEvent = msg
                    tvToastMessage = msg
                    if (container.iptvRepository.playlists.value.isNotEmpty()) {
                        dismissedOnboarding = true
                    }
                }
            }
        )
    }

    DisposableEffect(tvWebServer) {
        tvWebServer.start()
        val app = context.applicationContext as? com.apexsports.app.ApexSportsApp
        app?.onTvMemoryTrim = {
            TvNetworkCatalog.clearCache()
            TvSearchEngine.clearCache()
        }
        onDispose {
            app?.onTvMemoryTrim = null
            tvWebServer.stop()
        }
    }

    val openFavoriteTeamPage: (com.apexsports.app.domain.model.FavoriteTeam) -> Unit = { team ->
        selectedGame = null
        val hit = scoresState.games.firstOrNull { g ->
            g.awayTeam.favoriteKey(g.league) == team.key || g.homeTeam.favoriteKey(g.league) == team.key
        }
        if (hit != null) {
            statsFocusAway = hit.awayTeam.favoriteKey(hit.league) == team.key
            statsGame = hit
        } else {
            val lg = com.apexsports.app.domain.model.League.concreteLeagues.firstOrNull { it.id == team.leagueId }
            if (lg != null) {
                val placeholderTeam = com.apexsports.app.domain.model.TeamInfo(
                    id = team.teamId,
                    abbreviation = team.abbreviation,
                    displayName = team.displayName,
                    shortDisplayName = team.displayName.substringAfterLast(" ").ifBlank { team.displayName },
                    logoUrl = team.logoUrl,
                    colorHex = team.colorHex,
                    alternateColorHex = null,
                    score = "",
                    record = null,
                    isHome = true
                )
                statsFocusAway = false
                statsGame = Game(
                    id = "team_sched_${lg.id}_${team.teamId}",
                    league = lg,
                    state = com.apexsports.app.domain.model.GameState.PRE,
                    statusDetail = "Schedule",
                    shortDetail = "Schedule",
                    startTimeIso = null,
                    startEpochMillis = null,
                    homeTeam = placeholderTeam,
                    awayTeam = placeholderTeam.copy(isHome = false),
                    broadcasts = emptyList(),
                    venue = null
                )
            } else {
                activeDestination = TvDestination.AllLeagues
            }
        }
    }

    val openCurrentPlayer: (() -> Unit)? = playbackState.currentChannel?.let {
        { isPlayerOpen = true }
    }
    val enabledCount = playlists.count { it.isEnabled }
    val globalSpoilersHidden = spoilers.hideAllLiveScores && spoilers.hideCompletedScores

    when {
        selectedGame != null -> {
            val game = selectedGame!!
            val matches = scoresState.matchedByGameId[game.id].orEmpty()
            val isFav = game.hasFavoriteTeam(scoresState.favoriteTeamKeys)
            val hide = (game.isFinal && spoilers.hideCompletedScores) ||
                (game.isLive && spoilers.hideAllLiveScores) ||
                (game.isLive && isFav && spoilers.hideFavoriteLiveScores)
            val hubFollowedLeagues = remember(leagueOrderList, hiddenLeaguesSet) {
                leagueOrderList.filter { it !in hiddenLeaguesSet && it != com.apexsports.app.domain.model.League.SOCCER_ALL && it != com.apexsports.app.domain.model.League.ALL }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TvTokens.Background)
                    .onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown && ev.key.nativeKeyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT) {
                            // Only snapshot event focus while the drawer is closed; pressing Left
                            // again inside the open drawer must never overwrite the saved button.
                            if (!isNavDrawerOpen && eventHasFocus) {
                                runCatching { eventContentFocus.saveFocusedChild() }
                            }
                            eventRailDirection = android.view.KeyEvent.KEYCODE_DPAD_LEFT
                        } else if (ev.type == KeyEventType.KeyDown) {
                            eventRailDirection = ev.key.nativeKeyCode
                        }
                        false
                    }
            ) {
                LaunchedEffect(eventDrawerReturnTick) {
                    if (eventDrawerReturnTick > 0 && !isNavDrawerOpen && selectedGame?.id == eventDrawerOriginGameId) {
                        withFrameNanos { }
                        val restored = runCatching { eventContentFocus.restoreFocusedChild() }.getOrDefault(false)
                        if (!restored) {
                            val movedRight = runCatching { focusManager.moveFocus(FocusDirection.Right) }.getOrDefault(false)
                            if (!movedRight) {
                                runCatching { eventEntryFocus.requestFocus() }
                            }
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxSize()) {
                    // Reserved fixed 48dp gutter so expanding the single unified rail never reflows the Event Page.
                    Spacer(Modifier.width(TvTokens.SlimRailWidth))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .onFocusChanged { eventHasFocus = it.hasFocus }
                            .focusProperties {
                                enter = { if (isNavDrawerOpen) FocusRequester.Cancel else FocusRequester.Default }
                            }
                            .focusRequester(eventContentFocus)
                            .focusGroup()
                    ) {
                    TvGameHubScreen(
                        game = game,
                        matchedChannels = matches,
                        favoriteTeamKeys = scoresState.favoriteTeamKeys,
                        hideScores = hide,
                        container = container,
                        onToggleFavoriteTeam = scoresVm::toggleFavoriteTeam,
                        onTogglePinChannel = { broadcast, chId, pinned ->
                            if (pinned) scoresVm.unpinBroadcastChannel(broadcast)
                            else scoresVm.pinBroadcastChannel(broadcast, chId)
                        },
                        onWatchChannel = { ch, q, label ->
                            selectedGame = null
                            openPlayer(ch, q, label, false)
                        },
                        onWatchReplay = { ch, q, label ->
                            selectedGame = null
                            openPlayer(ch, q, label, true)
                        },
                        onOpenMultiview = { primary, q ->
                            container.playbackManager.stop()
                            multiviewPrimaryChannel = primary
                            multiviewSecondaryChannel = null
                            multiviewSecondaryBackups = q
                            selectedGame = null
                            isPlayerOpen = false
                            isMultiviewOpen = true
                        },
                        onBrowseAllChannels = {
                            selectedGame = null
                            activeDestination = TvDestination.LiveTv
                        },
                        onOpenTeamStats = { g, isAway ->
                            selectedGame = null
                            statsFocusAway = isAway
                            statsGame = g
                        },
                        onOpenNetwork = { netId ->
                            selectedGame = null
                            selectedNetworkId = netId
                            activeDestination = TvDestination.Networks
                        },
                        onBack = { selectedGame = null },
                        initialFocusRequester = eventEntryFocus
                    )
                    }
                }
                val closeEventDrawer: () -> Unit = {
                    eventRailDirection = -1
                    lastDrawerCloseMs = System.currentTimeMillis()
                    isNavDrawerOpen = false
                    eventDrawerReturnTick++
                }
                BackHandler(enabled = isNavDrawerOpen) { closeEventDrawer() }
                TvScoreBoxUnifiedRail(
                    expanded = isNavDrawerOpen,
                    active = activeDestination,
                    resumeChannelName = playbackState.currentChannel?.name,
                    favoriteTeams = favoriteTeamsList,
                    followedLeagues = hubFollowedLeagues,
                    totalChannelsCount = allChannels.size,
                    onOpenDrawer = {
                        if (!isNavDrawerOpen) {
                            eventDrawerOriginGameId = game.id
                            if (eventHasFocus) {
                                runCatching { eventContentFocus.saveFocusedChild() }
                            }
                            isNavDrawerOpen = true
                        }
                    },
                    onClose = closeEventDrawer,
                    onExitRight = {
                        eventRailDirection = -1
                        if (!runCatching { eventContentFocus.restoreFocusedChild() }.getOrDefault(false)) {
                            runCatching { eventEntryFocus.requestFocus() }
                        }
                    },
                    onResume = { closeEventDrawer(); selectedGame = null; openCurrentPlayer?.invoke() },
                    onSelect = { dest ->
                        closeEventDrawer()
                        selectedGame = null
                        if (dest == TvDestination.Multiview) {
                            multiviewPrimaryChannel = playbackState.currentChannel
                            multiviewSecondaryChannel = null
                            container.playbackManager.stop()
                            isMultiviewOpen = true
                        } else {
                            activeDestination = dest
                        }
                    },
                    onOpenTeam = { team ->
                        closeEventDrawer()
                        openFavoriteTeamPage(team)
                    },
                    onOpenLeague = { lg ->
                        closeEventDrawer()
                        selectedGame = null
                        activeDestination = TvDestination.LeagueView(lg)
                    }
                )
            }
        }

        statsGame != null -> {
            val sg = statsGame!!
            val sgMatches = scoresState.matchedByGameId[sg.id].orEmpty()
            val focusTeam = if (statsFocusAway) sg.awayTeam else sg.homeTeam
            val isFollowing = focusTeam.favoriteKey(sg.league) in scoresState.favoriteTeamKeys
            TvStatsScreen(
                game = sg,
                focusAwayTeam = statsFocusAway,
                espnRepository = container.espnRepository,
                allGames = scoresState.games,
                hasMatchedChannel = sgMatches.isNotEmpty(),
                isFollowing = isFollowing,
                onToggleFollow = { scoresVm.toggleFavoriteTeam(focusTeam.toFavoriteTeam(sg.league)) },
                onWatch = sgMatches.firstOrNull()?.let { best ->
                    {
                        statsGame = null
                        openPlayer(best.channel, sgMatches.map { it.channel }, sg.displayMatchup, sg.isFinal)
                    }
                },
                onOpenGame = { target ->
                    statsGame = null
                    selectedGame = target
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
                onPickLiveGame = watchBestForGame,
                onOpenLiveGameMultiview = openMultiviewForGame,
                onBack = { isPlayerOpen = false },
                onOpenMultiview = {
                    multiviewPrimaryChannel = playbackState.currentChannel
                    multiviewSecondaryChannel = null
                    container.playbackManager.stop()
                    isPlayerOpen = false
                    isMultiviewOpen = true
                }
            )
        }

        isMultiviewOpen -> {
            TvMultiviewScreen(
                initialChannel = multiviewPrimaryChannel,
                secondaryInitialChannel = multiviewSecondaryChannel,
                secondaryInitialGameId = multiviewSecondaryGameId,
                secondaryBackupQueue = multiviewSecondaryBackups,
                allChannels = allChannels,
                sharedChannelIndex = sharedChannelIndex,
                liveGames = scoresState.games,
                initialLayout = savedMultiviewLayout,
                maxProviderConnections = container.iptvRepository.getMaxActiveConnectionsAllowed(),
                onLayoutChanged = { layout -> scope.launch { container.settingsRepository.setMultiviewLayout(layout) } },
                onExpandToFullscreen = { ch, q, label ->
                    isMultiviewOpen = false
                    multiviewPrimaryChannel = null
                    multiviewSecondaryChannel = null
                    multiviewSecondaryGameId = null
                    multiviewSecondaryBackups = emptyList()
                    openPlayer(ch, q, label, false)
                },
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
            BackHandler(enabled = activeDestination != TvDestination.Home) {
                activeDestination = TvDestination.Home
            }
            val showOnboarding = playlists.isEmpty() && !dismissedOnboarding && activeDestination == TvDestination.Home

            val goToDest: (TvDestination) -> Unit = { dest ->
                if (dest == TvDestination.Multiview) {
                    multiviewPrimaryChannel = playbackState.currentChannel
                    multiviewSecondaryChannel = null
                    container.playbackManager.stop()
                    isMultiviewOpen = true
                } else {
                    activeDestination = dest
                }
            }
            val toggleSpoilersGlobal: () -> Unit = {
                scope.launch {
                    val next = !globalSpoilersHidden
                    container.settingsRepository.setSpoilerSettings(
                        spoilers.copy(
                            hideAllLiveScores = next,
                            hideCompletedScores = next,
                            hideReplayScores = if (next) true else spoilers.hideReplayScores
                        )
                    )
                }
            }

            val followedLeagues = remember(leagueOrderList, hiddenLeaguesSet) {
                leagueOrderList.filter { it !in hiddenLeaguesSet && it != com.apexsports.app.domain.model.League.SOCCER_ALL && it != com.apexsports.app.domain.model.League.ALL }
            }

            val openFavTeamFromRail: (com.apexsports.app.domain.model.FavoriteTeam) -> Unit = openFavoriteTeamPage

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TvTokens.Background)
                    .onPreviewKeyEvent { ev ->
                        if (ev.type == KeyEventType.KeyDown) {
                            when (val c = ev.key.nativeKeyCode) {
                                android.view.KeyEvent.KEYCODE_DPAD_LEFT -> {
                                    // Only snapshot content focus while the drawer is closed AND content
                                    // actually owns focus — pressing Left inside the rail must never clobber it.
                                    if (!isNavDrawerOpen && contentHasFocus) {
                                        runCatching { contentFocusMemory.saveFocusedChild() }
                                    }
                                    lastDirKeyCode = c
                                }
                                android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
                                android.view.KeyEvent.KEYCODE_DPAD_UP,
                                android.view.KeyEvent.KEYCODE_DPAD_DOWN -> lastDirKeyCode = c
                            }
                        }
                        false
                    }
            ) {
                LaunchedEffect(activeDestination) {
                    screenEnteredAtMs = System.currentTimeMillis()
                    lastDirKeyCode = -1
                }
                // On Home destinations, TvHomeScreen owns drawerReturnTick directly via lastFocusedCardRequester
                // so returning from the left nav ALWAYS puts the bright white focus ring on a real game card.
                val isHomeManagedDest = activeDestination == TvDestination.Home ||
                    activeDestination == TvDestination.LiveNow ||
                    activeDestination == TvDestination.Upcoming ||
                    activeDestination == TvDestination.MyTeams
                LaunchedEffect(drawerReturnTick) {
                    if (drawerReturnTick > 0 && !isNavDrawerOpen && !showOnboarding && !isHomeManagedDest) {
                        withFrameNanos { }
                        withFrameNanos { }
                        val restored = if (drawerOriginDestination == activeDestination) {
                            runCatching { contentFocusMemory.restoreFocusedChild() }.getOrDefault(false)
                        } else false
                        if (!restored) {
                            val movedRight = if (drawerOriginDestination == activeDestination) {
                                runCatching { focusManager.moveFocus(FocusDirection.Right) }.getOrDefault(false)
                            } else false
                            if (!movedRight) {
                                runCatching { screenEntryFocus.requestFocus() }
                            }
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxSize()) {
                    // Reserved fixed 48dp gutter so expanding the single unified rail never reflows screen content.
                    if (!showOnboarding) {
                        Spacer(Modifier.width(TvTokens.SlimRailWidth))
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .tvScreenReveal(
                                key = if (showOnboarding) "onboarding" else activeDestination::class.simpleName,
                                shiftDp = 12.dp
                            )
                            .onFocusChanged { contentHasFocus = it.hasFocus }
                            .focusProperties {
                                enter = { if (isNavDrawerOpen) FocusRequester.Cancel else FocusRequester.Default }
                            }
                            .focusRequester(contentFocusMemory)
                            .focusGroup()
                    ) {
                        when {
                            showOnboarding -> TvQrOnboardingScreen(
                                setupUrl = tvWebServer.setupUrl,
                                onAddManually = {
                                    dismissedOnboarding = true
                                    activeDestination = TvDestination.Settings
                                },
                                onSkip = { dismissedOnboarding = true }
                            )

                            activeDestination == TvDestination.AllLeagues -> TvGamesScheduleScreen(
                                scoresViewModel = scoresVm,
                                initialFocusRequester = screenEntryFocus,
                                onOpenGame = { selectedGame = it },
                                onOpenLeague = { lg -> activeDestination = TvDestination.LeagueView(lg) },
                                onBack = { activeDestination = TvDestination.Home }
                            )

                            activeDestination is TvDestination.LeagueView -> TvLeaguePageScreen(
                                league = (activeDestination as TvDestination.LeagueView).league,
                                games = scoresState.games,
                                favoriteTeamKeys = scoresState.favoriteTeamKeys,
                                initialFocusRequester = screenEntryFocus,
                                onRefresh = { scoresVm.refresh(showPullIndicator = true) },
                                onOpenGame = { selectedGame = it },
                                onBack = { activeDestination = TvDestination.Home }
                            )

                            activeDestination == TvDestination.LiveTv -> TvLiveTvScreen(
                                viewModel = channelsVm,
                                database = container.database,
                                initialFocusRequester = screenEntryFocus,
                                onOpenSearch = { activeDestination = TvDestination.Search },
                                onOpenNetworks = { netId ->
                                    selectedNetworkId = netId
                                    activeDestination = TvDestination.Networks
                                },
                                onManageChannels = { activeDestination = TvDestination.Settings },
                                onWatchChannel = { ch, q, label -> openPlayer(ch, q, label, false) },
                                onBack = { activeDestination = TvDestination.Home }
                            )

                            activeDestination == TvDestination.Networks -> TvNetworksScreen(
                                allChannels = allChannels,
                                games = scoresState.games,
                                database = container.database,
                                initialNetworkId = selectedNetworkId,
                                initialFocusRequester = screenEntryFocus,
                                onWatchChannel = { ch, q, label -> openPlayer(ch, q, label, false) },
                                onRefreshGames = { scoresVm.refresh(showPullIndicator = true) },
                                onBack = { activeDestination = TvDestination.Home }
                            )

                            activeDestination == TvDestination.Search -> {
                                val searchReplays by produceState(initialValue = emptyList<com.apexsports.app.domain.model.ReplayEventGroup>()) {
                                    value = container.replayRepository.getCachedReplaysAsync()
                                }
                                TvSearchScreen(
                                    games = scoresState.games,
                                    allChannels = allChannels,
                                    cachedReplays = searchReplays,
                                    favoriteTeamKeys = scoresState.favoriteTeamKeys,
                                    initialFocusRequester = screenEntryFocus,
                                    onOpenGame = { selectedGame = it },
                                    onWatchChannel = { ch, q, label -> openPlayer(ch, q, label, false) },
                                    onOpenNetwork = { netId ->
                                        selectedNetworkId = netId
                                        activeDestination = TvDestination.Networks
                                    },
                                    onBack = { activeDestination = TvDestination.Home }
                                )
                            }

                            activeDestination == TvDestination.Settings -> TvSettingsScreen(
                                container = container,
                                tvWebServer = tvWebServer,
                                lastWebEvent = lastWebEvent,
                                initialFocusRequester = screenEntryFocus,
                                onOpenLiveTv = { activeDestination = TvDestination.LiveTv },
                                onOpenPlayer = openCurrentPlayer,
                                onBack = { activeDestination = TvDestination.Home }
                            )

                            else -> TvHomeScreen(
                                destination = activeDestination,
                                scoresViewModel = scoresVm,
                                container = container,
                                activeChannelName = playbackState.currentChannel?.name,
                                spoilersHidden = globalSpoilersHidden,
                                recentChannels = recentTvChannels,
                                initialFocusRequester = screenEntryFocus,
                                drawerReturnTick = drawerReturnTick,
                                onSelectDestination = goToDest,
                                onOpenNowPlaying = openCurrentPlayer,
                                onToggleSpoilers = toggleSpoilersGlobal,
                                onOpenGame = { selectedGame = it },
                                onOpenTeamStats = { g, isAway ->
                                    statsFocusAway = isAway
                                    statsGame = g
                                },
                                onOpenNetwork = { netId ->
                                    selectedNetworkId = netId
                                    activeDestination = TvDestination.Networks
                                },
                                onWatchBestGame = watchBestForGame,
                                onOpenMultiviewGame = openMultiviewForGame,
                                onWatchChannel = openPlayer
                            )
                        }
                    }
                }

                // Single unified ScoreBox left navigation rail (expands smoothly in place, traps focus while open).
                val closeDrawer: () -> Unit = {
                    lastDirKeyCode = -1
                    lastDrawerCloseMs = System.currentTimeMillis()
                    isNavDrawerOpen = false
                    drawerReturnTick++
                }
                BackHandler(enabled = isNavDrawerOpen) { closeDrawer() }
                if (!showOnboarding) {
                    TvScoreBoxUnifiedRail(
                        expanded = isNavDrawerOpen,
                        active = activeDestination,
                        resumeChannelName = playbackState.currentChannel?.name,
                        favoriteTeams = favoriteTeamsList,
                        followedLeagues = followedLeagues,
                        totalChannelsCount = allChannels.size,
                        onOpenDrawer = {
                            if (!isNavDrawerOpen) {
                                drawerOriginDestination = activeDestination
                                if (contentHasFocus) {
                                    runCatching { contentFocusMemory.saveFocusedChild() }
                                }
                                isNavDrawerOpen = true
                            }
                        },
                        onClose = closeDrawer,
                        onExitRight = {
                            lastDirKeyCode = -1
                            val restored = runCatching { contentFocusMemory.restoreFocusedChild() }.getOrDefault(false)
                            if (!restored) runCatching { screenEntryFocus.requestFocus() }
                        },
                        onResume = { closeDrawer(); openCurrentPlayer?.invoke() },
                        onSelect = { dest -> closeDrawer(); goToDest(dest) },
                        onOpenTeam = { team ->
                            closeDrawer()
                            openFavTeamFromRail(team)
                        },
                        onOpenLeague = { lg ->
                            closeDrawer()
                            activeDestination = TvDestination.LeagueView(lg)
                        }
                    )
                }

                // Global floating confirmation toast visible on EVERY TV screen for QR setup & Send to TV
                var lastToastText by remember { mutableStateOf("") }
                if (tvToastMessage != null) lastToastText = tvToastMessage.orEmpty()
                AnimatedVisibility(
                    visible = tvToastMessage != null,
                    enter = fadeIn(TvMotion.toastEnterSpec()) + slideInVertically(TvMotion.toastEnterSpec()) { -it / 3 },
                    exit = fadeOut(TvMotion.toastExitSpec()) + slideOutVertically(TvMotion.toastExitSpec()) { -it / 4 },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 68.dp, start = 24.dp, end = 24.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(TvTokens.SurfaceContainerHigh)
                            .border(1.5.dp, TvTokens.Verified, RoundedCornerShape(14.dp))
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = TvTokens.Verified,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = lastToastText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TvTokens.OnSurface
                        )
                    }
                }
            }
        }
    }

    // Automatic Update / Later popup on TV
    UpdateAvailableDialog()
}

@Suppress("UNCHECKED_CAST")
private fun <T : ViewModel> tvFactory(create: () -> T): ViewModelProvider.Factory =
    object : ViewModelProvider.Factory {
        override fun <VM : ViewModel> create(modelClass: Class<VM>): VM = create() as VM
    }

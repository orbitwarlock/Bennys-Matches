package com.apexsports.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.apexsports.app.core.AppContainer
import com.apexsports.app.domain.matcher.BroadcastMatcher
import com.apexsports.app.domain.model.ContinueWatchingItem
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.ui.channels.ChannelsScreen
import com.apexsports.app.ui.channels.ChannelsViewModel
import com.apexsports.app.ui.components.EventDetailSheet
import com.apexsports.app.ui.components.PulsingLiveDot
import com.apexsports.app.ui.components.UpdateAvailableDialog
import com.apexsports.app.ui.multiview.MultiviewScreen
import com.apexsports.app.ui.player.PlayerScreen
import com.apexsports.app.ui.replays.ReplaysScreen
import com.apexsports.app.ui.scores.ScoresScreen
import com.apexsports.app.ui.scores.ScoresViewModel
import com.apexsports.app.ui.settings.SettingsScreen
import com.apexsports.app.ui.settings.SettingsViewModel
import com.apexsports.app.ui.theme.ApexColors
import com.apexsports.app.ui.theme.sportsTextureOverlay
import kotlinx.coroutines.launch

enum class TopDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    SCORES("scores", "Home", Icons.Rounded.Home),
    CHANNELS("channels", "Live TV", Icons.Rounded.LiveTv),
    REPLAYS("replays", "Replays", Icons.Rounded.History),
    MY_TEAMS("my_teams", "My Teams", Icons.Rounded.Star),
    SETTINGS("settings", "Settings", Icons.Rounded.Settings)
}

private const val PLAYER_ROUTE = "player"
private const val MULTIVIEW_ROUTE = "multiview"

@Composable
fun ApexNavGraph(
    container: AppContainer,
    initialShortcutRoute: String? = null
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = TopDestination.entries.any { it.route == currentRoute }
    val scope = rememberCoroutineScope()

    val playbackState by container.playbackManager.state.collectAsStateWithLifecycle()
    val allChannels by container.iptvRepository.channels.collectAsStateWithLifecycle()

    var multiviewSeedChannel by remember { mutableStateOf<IptvChannel?>(null) }
    var detailGame by remember { mutableStateOf<Game?>(null) }

    androidx.compose.runtime.LaunchedEffect(initialShortcutRoute) {
        when (initialShortcutRoute) {
            "replays" -> navController.navigate(TopDestination.REPLAYS.route) { launchSingleTop = true }
            "search" -> navController.navigate(TopDestination.SCORES.route) { launchSingleTop = true }
            "multiview" -> navController.navigate(MULTIVIEW_ROUTE) { launchSingleTop = true }
            "settings" -> navController.navigate(TopDestination.SETTINGS.route) { launchSingleTop = true }
        }
    }

    val openPlayer: (IptvChannel, List<IptvChannel>, String) -> Unit = { channel, queue, label ->
        scope.launch {
            container.settingsRepository.pushContinueWatching(
                ContinueWatchingItem(
                    channelId = channel.id,
                    channelName = channel.name,
                    eventTitle = label,
                    playlistName = channel.playlistName,
                    timestampMillis = System.currentTimeMillis()
                )
            )
        }
        container.playbackManager.playChannel(
            channel = channel,
            queue = queue,
            queueLabel = label,
            resetTriedSet = true
        )
        navController.navigate(PLAYER_ROUTE)
    }

    val navigateToTab: (TopDestination) -> Unit = { destination ->
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(ApexColors.TrueBlack),
        containerColor = ApexColors.TrueBlack,
        bottomBar = {
            if (showBottomBar) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ApexColors.TrueBlack.copy(alpha = 0.94f))
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    playbackState.currentChannel?.let { activeChannel ->
                        MiniNowPlayingBar(
                            channelName = activeChannel.name,
                            isPlaying = playbackState.isPlaying,
                            onExpand = { navController.navigate(PLAYER_ROUTE) },
                            onTogglePlay = { container.playbackManager.togglePlayPause() },
                            onStop = { container.playbackManager.stop() }
                        )
                    }
                    ApexBottomBar(
                        currentRoute = currentRoute,
                        onSelect = navigateToTab
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .sportsTextureOverlay(ApexColors.TextureStyle)
                .padding(if (showBottomBar) innerPadding else PaddingValues(0.dp))
        ) {
        NavHost(
            navController = navController,
            startDestination = TopDestination.SCORES.route,
            modifier = Modifier.fillMaxSize()
        ) {
            composable(TopDestination.SCORES.route) {
                val vm: ScoresViewModel = viewModel(
                    factory = simpleFactory {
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
                ScoresScreen(
                    viewModel = vm,
                    onWatchChannel = openPlayer,
                    onWatchReplay = { channel, queue, label ->
                        container.playbackManager.playChannel(
                            channel = channel,
                            queue = queue,
                            queueLabel = label,
                            isReplay = true,
                            resetTriedSet = true
                        )
                        navController.navigate(PLAYER_ROUTE)
                    },
                    onNavigateToSettings = { navigateToTab(TopDestination.SETTINGS) }
                )
            }

            composable(TopDestination.REPLAYS.route) {
                ReplaysScreen(
                    container = container,
                    onWatchReplay = { channel, queue, label ->
                        container.playbackManager.playChannel(
                            channel = channel,
                            queue = queue,
                            queueLabel = label,
                            isReplay = true,
                            resetTriedSet = true
                        )
                        navController.navigate(PLAYER_ROUTE)
                    }
                )
            }

            composable(TopDestination.CHANNELS.route) {
                val vm: ChannelsViewModel = viewModel(
                    factory = simpleFactory {
                        ChannelsViewModel(
                            iptvRepository = container.iptvRepository,
                            settingsRepository = container.settingsRepository,
                            database = container.database
                        )
                    }
                )
                ChannelsScreen(
                    viewModel = vm,
                    onWatchChannel = openPlayer,
                    onNavigateToSettings = { navigateToTab(TopDestination.SETTINGS) }
                )
            }

            composable(TopDestination.MY_TEAMS.route) {
                val vm: ScoresViewModel = viewModel(
                    factory = simpleFactory {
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
                androidx.compose.runtime.LaunchedEffect(Unit) { vm.showFavoritesOnly() }
                ScoresScreen(
                    viewModel = vm,
                    isMyTeamsTab = true,
                    onWatchChannel = openPlayer,
                    onWatchReplay = { channel, queue, label ->
                        container.playbackManager.playChannel(
                            channel = channel,
                            queue = queue,
                            queueLabel = label,
                            isReplay = true,
                            resetTriedSet = true
                        )
                        navController.navigate(PLAYER_ROUTE)
                    },
                    onNavigateToSettings = { navigateToTab(TopDestination.SETTINGS) }
                )
            }

            composable(TopDestination.SETTINGS.route) {
                val vm: SettingsViewModel = viewModel(
                    factory = simpleFactory {
                        SettingsViewModel(
                            iptvRepository = container.iptvRepository,
                            settingsRepository = container.settingsRepository
                        )
                    }
                )
                SettingsScreen(viewModel = vm)
            }

            composable(PLAYER_ROUTE) {
                PlayerScreen(
                    playbackManager = container.playbackManager,
                    allChannels = allChannels,
                    onBack = { navController.popBackStack() },
                    onOpenMultiview = { seed ->
                        multiviewSeedChannel = seed
                        // Stop single-stream ExoPlayer immediately so original video/audio never stays alive behind Multiview
                        container.playbackManager.stop()
                        navController.navigate(MULTIVIEW_ROUTE) {
                            popUpTo(PLAYER_ROUTE) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(MULTIVIEW_ROUTE) {
                val savedLayout by container.settingsRepository.multiviewLayout.collectAsStateWithLifecycle(
                    initialValue = com.apexsports.app.domain.model.MultiviewLayout.AUTO
                )
                MultiviewScreen(
                    initialChannel = multiviewSeedChannel,
                    allChannels = allChannels,
                    initialLayout = savedLayout,
                    onLayoutChanged = { layout -> scope.launch { container.settingsRepository.setMultiviewLayout(layout) } },
                    onExpandToFullscreen = { ch, q, label ->
                        navController.popBackStack()
                        openPlayer(ch, q, label)
                    },
                    maxProviderConnections = container.iptvRepository.getMaxActiveConnectionsAllowed(),
                    onBack = { navController.popBackStack() }
                )
            }
        }
        }
    }

    UpdateAvailableDialog()

    detailGame?.let { game ->
        EventDetailSheet(
            game = game,
            espnRepository = container.espnRepository,
            onDismiss = { detailGame = null }
        )
    }
}

@Composable
private fun MiniNowPlayingBar(
    channelName: String,
    isPlaying: Boolean,
    onExpand: () -> Unit,
    onTogglePlay: () -> Unit,
    onStop: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(ApexColors.CardSurface)
            .border(1.dp, ApexColors.PrimaryCta.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
            .clickable(onClick = onExpand)
            .padding(start = 14.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PulsingLiveDot(size = 5.dp)
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = channelName,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = ApexColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (isPlaying) "Playing in background • Tap to return" else "Paused",
                fontSize = 10.sp,
                color = ApexColors.TextSecondary,
                maxLines = 1
            )
        }
        IconButton(onClick = onTogglePlay, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = "Play/Pause",
                tint = ApexColors.TextPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
        IconButton(onClick = onStop, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Stop playback",
                tint = ApexColors.TextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun ApexBottomBar(
    currentRoute: String?,
    onSelect: (TopDestination) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .clip(RoundedCornerShape(30.dp))
            .background(ApexColors.CardSurface)
            .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(30.dp))
            .padding(horizontal = 5.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        TopDestination.entries.forEach { destination ->
            val selected = currentRoute == destination.route
            val tint = if (selected) ApexColors.OnPrimaryCta else ApexColors.TextSecondary
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .clip(RoundedCornerShape(25.dp))
                    .background(if (selected) ApexColors.PrimaryCta else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) { onSelect(destination) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = destination.icon,
                    contentDescription = destination.label,
                    tint = tint,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = destination.label,
                    fontSize = 9.5.sp,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                    color = tint,
                    maxLines = 1
                )
            }
        }
    }
}

private fun <T : ViewModel> simpleFactory(creator: () -> T): ViewModelProvider.Factory {
    return object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <VM : ViewModel> create(modelClass: Class<VM>): VM = creator() as VM
    }
}

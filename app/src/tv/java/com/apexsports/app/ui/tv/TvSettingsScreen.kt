package com.apexsports.app.ui.tv

import android.os.Environment
import android.os.StatFs
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsBaseball
import androidx.compose.material.icons.rounded.SportsBasketball
import androidx.compose.material.icons.rounded.SportsFootball
import androidx.compose.material.icons.rounded.SportsGolf
import androidx.compose.material.icons.rounded.SportsHockey
import androidx.compose.material.icons.rounded.SportsMma
import androidx.compose.material.icons.rounded.SportsMotorsports
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.SportsTennis
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexsports.app.core.AppContainer
import com.apexsports.app.core.AppUpdater
import com.apexsports.app.core.TvWebServer
import com.apexsports.app.domain.model.AdaptiveQualityCap
import com.apexsports.app.domain.model.AppThemeOption
import com.apexsports.app.domain.model.BufferProfile
import com.apexsports.app.domain.model.CategorySortMode
import com.apexsports.app.domain.model.League
import com.apexsports.app.domain.model.PlaylistRefreshSchedule
import com.apexsports.app.domain.model.PreferredRegion
import com.apexsports.app.domain.model.RefreshInterval
import com.apexsports.app.domain.model.SpoilerSettings
import com.apexsports.app.domain.model.StreamFormat
import com.apexsports.app.domain.model.TeamInfo
import com.apexsports.app.domain.model.VideoResizePreference
import com.apexsports.app.ui.components.eventCardBorderBrush
import com.apexsports.app.ui.components.eventCardSurfaceBackground
import com.apexsports.app.ui.theme.ApexColors
import com.apexsports.app.ui.theme.ApexPalettes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class TvSettingsSection(val title: String) {
    HUB("Settings"),
    ACCOUNT("Profile & IPTV Account"),
    ADD_PLAYLIST("Add Playlist & QR Setup"),
    RECEIVE("Receive from phone"),
    WEB_REMOTE("Web Remote"),
    APPEARANCE("Theme"),
    LEAGUES("Add League"),
    FAVORITES("Favorite Teams"),
    ADD_TEAM_LEAGUES("Add Team"),
    ADD_TEAM_PICK("Select Teams"),
    SCORES("Scores"),
    PLAYER("Player"),
    APIS("APIs & Integrations"),
    STORAGE("Storage & Updates"),
    DIAGNOSTICS("Errors & Crash Log")
}

@Composable
fun TvSettingsScreen(
    container: AppContainer,
    tvWebServer: TvWebServer,
    lastWebEvent: String?,
    initialFocusRequester: FocusRequester = remember { FocusRequester() },
    onOpenLiveTv: () -> Unit,
    onOpenPlayer: (() -> Unit)?,
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var section by remember { mutableStateOf(TvSettingsSection.HUB) }
    var lastHubPane by remember { mutableStateOf(ScoreBoxSettingsPane.FOLLOWING) }
    var teamPickLeague by remember { mutableStateOf(League.NFL) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val playlists by container.iptvRepository.playlists.collectAsStateWithLifecycle()
    val allChannels by container.iptvRepository.channels.collectAsStateWithLifecycle()
    val importProgress by container.iptvRepository.importProgress.collectAsStateWithLifecycle()
    var pendingDeletePlaylistId by remember { mutableStateOf<String?>(null) }
    val favorites by container.settingsRepository.favoriteTeams.collectAsStateWithLifecycle(emptyList())
    val favKeys = remember(favorites) { favorites.map { it.key }.toSet() }
    val theme by container.settingsRepository.appTheme.collectAsStateWithLifecycle(AppThemeOption.MIDNIGHT)
    val activeEventCardStyle by container.settingsRepository.eventCardStyle.collectAsStateWithLifecycle(
        initialValue = com.apexsports.app.domain.model.EventCardStyle.DIAGONAL
    )
    val hiddenLeagues by container.settingsRepository.hiddenLeagues.collectAsStateWithLifecycle(emptySet())
    val leagueOrder by container.settingsRepository.leagueOrder.collectAsStateWithLifecycle(League.concreteLeagues)
    val refreshInterval by container.settingsRepository.refreshInterval.collectAsStateWithLifecycle(RefreshInterval.SECONDS_30)
    val playlistSchedule by container.settingsRepository.playlistRefreshSchedule.collectAsStateWithLifecycle(PlaylistRefreshSchedule.DAILY)
    val groupByStatus by container.settingsRepository.groupScoresByStatus.collectAsStateWithLifecycle(true)
    val spoilers by container.settingsRepository.spoilerSettings.collectAsStateWithLifecycle(SpoilerSettings())
    val streamFormat by container.settingsRepository.preferredStreamFormat.collectAsStateWithLifecycle(StreamFormat.AUTO)
    val autoFailover by container.settingsRepository.autoFailoverEnabled.collectAsStateWithLifecycle(true)
    val stallTimeout by container.settingsRepository.stallTimeoutSeconds.collectAsStateWithLifecycle(12)
    val bufferProfile by container.settingsRepository.bufferProfile.collectAsStateWithLifecycle(BufferProfile.BALANCED)
    val region by container.settingsRepository.preferredRegion.collectAsStateWithLifecycle(PreferredRegion.US)
    val qualityCap by container.settingsRepository.adaptiveQualityCap.collectAsStateWithLifecycle(AdaptiveQualityCap.FULL)
    val resizePref by container.settingsRepository.videoResizePreference.collectAsStateWithLifecycle(VideoResizePreference.FIT)
    val categorySort by container.settingsRepository.categorySortMode.collectAsStateWithLifecycle(CategorySortMode.PLAYLIST_DEFAULT)

    val listState = rememberLazyListState()
    var lastHubSection by remember { mutableStateOf(TvSettingsSection.ACCOUNT) }
    var returningFromSubpage by remember { mutableStateOf(false) }
    val subPageBackFocus = remember { FocusRequester() }
    var pendingReorderFocus by remember { mutableStateOf<Pair<League, Boolean>?>(null) }
    val reorderRequesters = remember { mutableMapOf<Pair<League, Boolean>, FocusRequester>() }
    LaunchedEffect(pendingReorderFocus, leagueOrder, hiddenLeagues) {
        val reqKey = pendingReorderFocus ?: return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        runCatching { reorderRequesters[reqKey]?.requestFocus() }
        pendingReorderFocus = null
    }
    val hubOrder = remember {
        listOf(
            TvSettingsSection.ACCOUNT,
            TvSettingsSection.ADD_PLAYLIST,
            TvSettingsSection.RECEIVE,
            TvSettingsSection.WEB_REMOTE,
            TvSettingsSection.APPEARANCE,
            TvSettingsSection.LEAGUES,
            TvSettingsSection.FAVORITES,
            TvSettingsSection.SCORES,
            TvSettingsSection.PLAYER,
            TvSettingsSection.APIS,
            TvSettingsSection.STORAGE
        )
    }
    val hubFocusRequesters = remember {
        hubOrder.associateWith { FocusRequester() }
    }

    val openHubSection: (TvSettingsSection) -> Unit = { target ->
        lastHubSection = target
        returningFromSubpage = false
        section = target
    }

    val goBackInSettings: () -> Unit = {
        val next = when (section) {
            TvSettingsSection.ADD_TEAM_PICK -> TvSettingsSection.ADD_TEAM_LEAGUES
            TvSettingsSection.ADD_TEAM_LEAGUES -> TvSettingsSection.FAVORITES
            TvSettingsSection.ADD_PLAYLIST -> {
                if (lastHubSection == TvSettingsSection.ADD_PLAYLIST) TvSettingsSection.HUB
                else TvSettingsSection.ACCOUNT
            }
            TvSettingsSection.DIAGNOSTICS -> TvSettingsSection.STORAGE
            else -> TvSettingsSection.HUB
        }
        if (next == TvSettingsSection.HUB) {
            returningFromSubpage = true
        }
        section = next
    }

    // Focus ownership: TvScoreBoxSettingsHub owns HUB focus directly (including restoring lastHubPane);
    // this effect only manages sub-page entry focus so we never scroll/focus unattached legacy HUB nodes.
    LaunchedEffect(section) {
        pendingDeletePlaylistId = null
        if (section != TvSettingsSection.HUB) {
            listState.scrollToItem(0)
            withFrameNanos { }
            runCatching { subPageBackFocus.requestFocus() }
        } else {
            returningFromSubpage = false
        }
    }

    // Off-UI-thread storage stats (never walks cache folders on the UI thread!)
    data class TvStorageStats(
        val freeMb: Long = 0L,
        val totalGb: String = "—",
        val dbSizeKb: Long = 0L,
        val logoBytes: Long = 0L,
        val epgRows: Int = 0,
        val replayBytes: Long = 0L,
        val httpBytes: Long = 0L
    )
    var storageStats by remember { mutableStateOf(TvStorageStats()) }
    var storageRefreshTick by remember { mutableStateOf(0) }
    LaunchedEffect(section, storageRefreshTick) {
        if (section == TvSettingsSection.STORAGE) {
            storageStats = withContext(Dispatchers.IO) {
                val stat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
                val replayFile = File(context.filesDir, "replays_cache.json")
                TvStorageStats(
                    freeMb = stat?.let { it.availableBytes / (1024L * 1024L) } ?: 0L,
                    totalGb = stat?.let { "%.2f GB".format(it.totalBytes / (1024f * 1024f * 1024f)) } ?: "—",
                    dbSizeKb = runCatching { container.database.getDatabaseSizeBytes() / 1024L }.getOrDefault(0L),
                    logoBytes = folderSize(File(context.cacheDir, "image_cache")),
                    epgRows = runCatching { container.database.getEpgProgramCount() }.getOrDefault(0),
                    replayBytes = if (replayFile.exists()) replayFile.length() else 0L,
                    httpBytes = folderSize(File(context.cacheDir, "http_cache"))
                )
            }
        }
    }

    // Off-UI-thread channel summary stats computed ONLY when ACCOUNT pane is active (avoids 60k-channel scan on every Settings visit!)
    val isAccountSection = section == TvSettingsSection.ACCOUNT
    val channelStats by produceState(initialValue = 0 to 0, key1 = isAccountSection, key2 = allChannels) {
        if (!isAccountSection) return@produceState
        value = withContext(Dispatchers.Default) {
            val catchup = allChannels.count { it.supportsCatchup }
            val cats = allChannels.asSequence().map { it.groupTitle }.distinct().count()
            catchup to cats
        }
    }

    // Off-UI-thread team list for ADD_TEAM_PICK (true lazy list, zero ANR on large soccer leagues!)
    var pickTeams by remember(teamPickLeague) { mutableStateOf<List<TeamInfo>>(emptyList()) }
    var pickTeamsLoading by remember(teamPickLeague) { mutableStateOf(false) }
    var pickTeamsError by remember(teamPickLeague) { mutableStateOf<String?>(null) }
    var diagEntries by remember { mutableStateOf<List<com.apexsports.app.domain.model.DiagnosticEntry>>(emptyList()) }
    var diagRefreshTick by remember { mutableStateOf(0) }
    LaunchedEffect(section, diagRefreshTick) {
        if (section == TvSettingsSection.DIAGNOSTICS) {
            diagEntries = withContext(Dispatchers.IO) {
                runCatching { container.database.getDiagnostics(20) }.getOrDefault(emptyList())
            }
        }
    }
    LaunchedEffect(section, teamPickLeague) {
        if (section == TvSettingsSection.ADD_TEAM_PICK) {
            pickTeamsLoading = true
            pickTeamsError = null
            runCatching { container.espnRepository.fetchTeamsForLeague(teamPickLeague) }
                .onSuccess { pickTeams = it }
                .onFailure { pickTeamsError = "Could not load teams: ${it.localizedMessage}" }
            pickTeamsLoading = false
        }
    }

    LaunchedEffect(lastWebEvent) {
        if (!lastWebEvent.isNullOrBlank()) statusBanner = lastWebEvent
    }

    BackHandler(enabled = section != TvSettingsSection.HUB) {
        goBackInSettings()
    }

    // Exact ScoreBoxTV 3-pane Settings Hub matching Video 1 (Following, Providers, Display, Playback, System, Phone setup, APIs, About)
    if (section == TvSettingsSection.HUB) {
        BackHandler(onBack = onBack)
        val followedLeaguesList = remember(leagueOrder, hiddenLeagues) {
            leagueOrder.filter { it !in hiddenLeagues && it != League.SOCCER_ALL && it != League.ALL }
        }
        TvScoreBoxSettingsHub(
            playlists = playlists,
            importProgress = importProgress,
            favorites = favorites,
            followedLeagues = followedLeaguesList,
            theme = theme,
            streamFormat = streamFormat,
            autoFailover = autoFailover,
            stallTimeout = stallTimeout,
            region = region,
            spoilers = spoilers,
            tvWebServer = tvWebServer,
            initialPane = lastHubPane,
            initialFocusRequester = initialFocusRequester,
            statusBanner = statusBanner,
            onPaneChanged = { lastHubPane = it },
            onRefreshPlaylists = { scope.launch { container.iptvRepository.syncAllEnabledPlaylists(streamFormat) } },
            onToggleSpoilers = {
                scope.launch {
                    val next = !(spoilers.hideAllLiveScores && spoilers.hideCompletedScores)
                    container.settingsRepository.setSpoilerSettings(
                        spoilers.copy(hideAllLiveScores = next, hideCompletedScores = next, hideReplayScores = next)
                    )
                }
            },
            onSelectTheme = { opt -> scope.launch { container.settingsRepository.setAppTheme(opt) } },
            onCheckUpdates = {
                scope.launch {
                    statusBanner = "Checking GitHub for updates…"
                    val res = runCatching { AppUpdater.checkAndNotify(context) }.getOrNull()
                    statusBanner = when {
                        res == null -> "Could not check for updates right now."
                        res.updateAvailable && res.manifest != null -> "Update available: v${res.manifest.versionName}"
                        !res.error.isNullOrBlank() -> res.error
                        else -> "You're on the latest version!"
                    }
                }
            },
            onClearCaches = {
                scope.launch(Dispatchers.IO) {
                    runCatching {
                        File(context.cacheDir, "image_cache").deleteRecursively()
                        File(context.cacheDir, "http_cache").deleteRecursively()
                        File(context.filesDir, "replays_cache.json").delete()
                    }
                    withContext(Dispatchers.Main) {
                        statusBanner = "Cleared logo, HTTP, and replay caches."
                    }
                }
            },
            onOpenAccount = { lastHubPane = ScoreBoxSettingsPane.PROVIDERS; openHubSection(TvSettingsSection.ACCOUNT) },
            onOpenAddPlaylist = { lastHubPane = ScoreBoxSettingsPane.PROVIDERS; openHubSection(TvSettingsSection.ADD_PLAYLIST) },
            onOpenLeagues = { lastHubPane = ScoreBoxSettingsPane.FOLLOWING; openHubSection(TvSettingsSection.LEAGUES) },
            onOpenFavorites = { lastHubPane = ScoreBoxSettingsPane.FOLLOWING; openHubSection(TvSettingsSection.FAVORITES) },
            onOpenPlayerSettings = { lastHubPane = ScoreBoxSettingsPane.PLAYBACK; openHubSection(TvSettingsSection.PLAYER) },
            onOpenScoresSettings = { lastHubPane = ScoreBoxSettingsPane.PLAYBACK; openHubSection(TvSettingsSection.SCORES) },
            onOpenAppearance = { lastHubPane = ScoreBoxSettingsPane.DISPLAY; openHubSection(TvSettingsSection.APPEARANCE) },
            onOpenApis = { lastHubPane = ScoreBoxSettingsPane.APIS; openHubSection(TvSettingsSection.APIS) },
            onOpenStorage = { lastHubPane = ScoreBoxSettingsPane.SYSTEM; openHubSection(TvSettingsSection.STORAGE) },
            onOpenDiagnostics = { lastHubPane = ScoreBoxSettingsPane.SYSTEM; openHubSection(TvSettingsSection.DIAGNOSTICS) },
            onOpenWebRemote = { lastHubPane = ScoreBoxSettingsPane.PHONE_SETUP; openHubSection(TvSettingsSection.WEB_REMOTE) }
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize().background(TvTokens.Background).focusGroup()) {
        // Unified ScoreBoxTV Sub-page Header (replaces old TvTopBar + duplicate Back row!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TvTokens.SurfaceContainerLowest)
                .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                TvCornerPill(
                    label = "Back",
                    icon = Icons.Rounded.ChevronLeft,
                    modifier = Modifier.focusRequester(subPageBackFocus),
                    onClick = goBackInSettings
                )
                Column {
                    Text(
                        text = if (section == TvSettingsSection.ADD_TEAM_PICK) "${teamPickLeague.label} Teams" else section.title,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = TvTokens.OnSurface,
                        maxLines = 1
                    )
                    Text(
                        text = when (section) {
                            TvSettingsSection.FAVORITES -> "${favorites.size} followed · sorted first on Home"
                            TvSettingsSection.ADD_TEAM_LEAGUES -> "Pick a league to browse and follow teams"
                            TvSettingsSection.ADD_TEAM_PICK -> "Press OK to follow or unfollow any team"
                            TvSettingsSection.LEAGUES -> "Toggle leagues & reorder priority"
                            TvSettingsSection.APPEARANCE -> "Card layout and color themes"
                            TvSettingsSection.ACCOUNT -> "Manage IPTV playlists & guide sync"
                            TvSettingsSection.ADD_PLAYLIST -> "Scan QR from your phone or enter manually"
                            TvSettingsSection.APIS -> "External sports data integrations"
                            else -> "Benny's Matches Settings"
                        },
                        fontSize = 12.sp,
                        color = TvTokens.OnSurfaceVariant
                    )
                }
            }
            TvClockPill(alpha = 1f)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(TvTokens.OutlineVariant.copy(alpha = 0.5f)))

        if (importProgress.isActive) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(TvTokens.RadiusLg))
                    .background(TvTokens.SurfaceContainer)
                    .border(1.dp, TvTokens.Primary, RoundedCornerShape(TvTokens.RadiusLg))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = importProgress.label.ifBlank { "Updating…" },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = TvTokens.OnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    importProgress.percent?.let { pct ->
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "$pct%",
                            fontFamily = TvTokens.MonoFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TvTokens.Primary
                        )
                    }
                }
                val pct = importProgress.percent
                if (pct != null) {
                    LinearProgressIndicator(
                        progress = { pct / 100f },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(TvTokens.RadiusFull)),
                        color = TvTokens.PrimaryContainer,
                        trackColor = TvTokens.SurfaceContainerHighest
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(TvTokens.RadiusFull)),
                        color = TvTokens.PrimaryContainer,
                        trackColor = TvTokens.SurfaceContainerHighest
                    )
                }
                if (importProgress.detail.isNotBlank()) {
                    Text(
                        text = importProgress.detail,
                        fontSize = 11.sp,
                        color = TvTokens.OnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        statusBanner?.let { msg ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(TvTokens.RadiusMd))
                    .background(TvTokens.SurfaceContainer)
                    .border(1.dp, TvTokens.Verified.copy(alpha = 0.7f), RoundedCornerShape(TvTokens.RadiusMd))
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.CheckCircle, null, tint = TvTokens.Verified, modifier = Modifier.size(16.dp))
                Text(
                    text = msg,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TvTokens.OnSurface
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .tvScreenReveal(key = section, shiftDp = 8.dp),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (section) {
                TvSettingsSection.HUB -> {
                    val enabledPlaylists = playlists.filter { it.isEnabled }
                    val totalChannels = enabledPlaylists.sumOf { it.channelCount }
                    val avgEpg = enabledPlaylists.map { it.epgCoveragePercent }.filter { it > 0 }.average().takeIf { !it.isNaN() }?.toInt() ?: 0

                    // Top Playlist Health Banner Card (matching Mockup #7!)
                    item(key = "hub_banner") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(ApexColors.CardSurface)
                                .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(16.dp))
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(ApexColors.PrimaryCta.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.LiveTv, null, tint = ApexColors.PrimaryCta, modifier = Modifier.size(22.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (enabledPlaylists.isEmpty()) "No Playlists Connected"
                                        else "${enabledPlaylists.size} Playlist${if (enabledPlaylists.size == 1) "" else "s"} Connected",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = ApexColors.TextPrimary
                                    )
                                    Text(
                                        text = if (enabledPlaylists.isEmpty()) "Select Profile & IPTV Account below to connect"
                                        else "$totalChannels channels • EPG $avgEpg% • Smart Sync ON",
                                        fontSize = 12.sp,
                                        color = ApexColors.TextSecondary
                                    )
                                }
                                if (enabledPlaylists.isNotEmpty()) {
                                    var syncFocused by remember { mutableStateOf(false) }
                                    Text(
                                        text = "Sync Now",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (syncFocused) Color.Black else ApexColors.OnPrimaryCta,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(if (syncFocused) Color.White else ApexColors.PrimaryCta)
                                            .tvFocusableClick(
                                                onClick = {
                                                    scope.launch {
                                                        container.iptvRepository.syncAllEnabledPlaylists(streamFormat)
                                                    }
                                                },
                                                onFocusedChange = { syncFocused = it }
                                            )
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                    )
                                }
                            }
                            if (enabledPlaylists.isNotEmpty()) {
                                LinearProgressIndicator(
                                    progress = { (avgEpg / 100f).coerceIn(0.08f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                                    color = ApexColors.PrimaryCta,
                                    trackColor = ApexColors.SecondarySurface
                                )
                            }
                        }
                    }

                    // Clean-sheet 3×2 Visual Settings Hub Tiles (retaining EVERY single sub-screen!)
                    item(key = "hub_row_1") {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TvHubCard(
                                title = "Sources & QR Sync",
                                subtitle = if (playlists.isEmpty()) "No playlists yet • Scan QR or add manually" else "${enabledPlaylists.size} active • $totalChannels ch • EPG $avgEpg%",
                                icon = Icons.Rounded.AccountCircle,
                                modifier = Modifier.weight(1f).focusRequester(hubFocusRequesters.getValue(TvSettingsSection.ACCOUNT)),
                                onClick = { openHubSection(TvSettingsSection.ACCOUNT) }
                            )
                            TvHubCard(
                                title = "Set up with phone (QR)",
                                subtitle = "Xtream/M3U + leagues & teams in 60s",
                                icon = Icons.Rounded.QrCode2,
                                modifier = Modifier.weight(1f).focusRequester(hubFocusRequesters.getValue(TvSettingsSection.ADD_PLAYLIST)),
                                onClick = { openHubSection(TvSettingsSection.ADD_PLAYLIST) }
                            )
                            TvHubCard(
                                title = "Receive & Web Remote",
                                subtitle = "Pair code ${tvWebServer.pairingCode} • Phone remote",
                                icon = Icons.Rounded.CloudDownload,
                                modifier = Modifier.weight(1f).focusRequester(hubFocusRequesters.getValue(TvSettingsSection.RECEIVE)),
                                onClick = { openHubSection(TvSettingsSection.RECEIVE) }
                            )
                        }
                    }
                    item(key = "hub_row_2") {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TvHubCard(
                                title = "Sports & My Teams",
                                subtitle = "${leagueOrder.count { it !in hiddenLeagues && it != League.SOCCER_ALL }} leagues • ${favorites.size} favorite teams",
                                icon = Icons.Rounded.Star,
                                modifier = Modifier.weight(1f).focusRequester(hubFocusRequesters.getValue(TvSettingsSection.LEAGUES)),
                                onClick = { openHubSection(TvSettingsSection.LEAGUES) }
                            )
                            TvHubCard(
                                title = "Playback & Failover",
                                subtitle = "${streamFormat.label} • Failover ${if (autoFailover) "${stallTimeout}s" else "Off"} • ${region.label}",
                                icon = Icons.Rounded.PlayArrow,
                                modifier = Modifier.weight(1f).focusRequester(hubFocusRequesters.getValue(TvSettingsSection.PLAYER)),
                                onClick = { openHubSection(TvSettingsSection.PLAYER) }
                            )
                            TvHubCard(
                                title = "Scores & Spoilers",
                                subtitle = "Refresh ${refreshInterval.label} • ${if (spoilers.hideReplayScores) "Replay spoilers hidden" else "All shown"}",
                                icon = Icons.Rounded.LiveTv,
                                modifier = Modifier.weight(1f).focusRequester(hubFocusRequesters.getValue(TvSettingsSection.SCORES)),
                                onClick = { openHubSection(TvSettingsSection.SCORES) }
                            )
                        }
                    }
                    item(key = "hub_row_3") {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TvHubCard(
                                title = "Favorite Teams",
                                subtitle = if (favorites.isEmpty()) "Follow teams across all sports" else "${favorites.size} followed • Priority on Tonight",
                                icon = Icons.Rounded.Star,
                                modifier = Modifier.weight(1f).focusRequester(hubFocusRequesters.getValue(TvSettingsSection.FAVORITES)),
                                onClick = { openHubSection(TvSettingsSection.FAVORITES) }
                            )
                            TvHubCard(
                                title = "Data & APIs",
                                subtitle = buildString {
                                    append(if (container.secureStorage.getIckxToken().isNotBlank()) "ICKX ✓" else "ICKX")
                                    append(" • ")
                                    append(if (container.secureStorage.getBoxerbookApiKey().isNotBlank()) "Boxerbook ✓" else "Boxerbook")
                                    append(" • ")
                                    append(if (container.secureStorage.getTheSportsDbApiKey().isNotBlank()) "TSDB ✓" else "TSDB")
                                },
                                icon = Icons.Rounded.Sync,
                                modifier = Modifier.weight(1f).focusRequester(hubFocusRequesters.getValue(TvSettingsSection.APIS)),
                                onClick = { openHubSection(TvSettingsSection.APIS) }
                            )
                            TvHubCard(
                                title = "System & Updates",
                                subtitle = "Storage, diagnostics & OTA updates",
                                icon = Icons.Rounded.Storage,
                                modifier = Modifier.weight(1f).focusRequester(hubFocusRequesters.getValue(TvSettingsSection.STORAGE)),
                                onClick = { openHubSection(TvSettingsSection.STORAGE) }
                            )
                        }
                    }
                    item(key = "hub_row_4") {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TvHubCard(
                                title = "Web Remote",
                                subtitle = "Open remote control on your phone browser",
                                icon = Icons.Rounded.QrCode2,
                                modifier = Modifier.weight(1f).focusRequester(hubFocusRequesters.getValue(TvSettingsSection.WEB_REMOTE)),
                                onClick = { openHubSection(TvSettingsSection.WEB_REMOTE) }
                            )
                            TvHubCard(
                                title = "Appearance & Card Style",
                                subtitle = "${theme.label} • Event card styles",
                                icon = Icons.Rounded.Palette,
                                modifier = Modifier.weight(1f).focusRequester(hubFocusRequesters.getValue(TvSettingsSection.APPEARANCE)),
                                onClick = { openHubSection(TvSettingsSection.APPEARANCE) }
                            )
                            Spacer(Modifier.weight(1f))
                        }
                    }
                    // Bottom Full-Width Theme Preview Strip (all 7 color-filled pills right on Hub!)
                    item(key = "hub_theme_strip") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(ApexColors.CardSurface)
                                .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(16.dp))
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Theme", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextSecondary)
                                Text(
                                    text = "Category Sort: ${categorySort.label} (select to cycle)",
                                    fontSize = 11.sp,
                                    color = ApexColors.TextTertiary,
                                    modifier = Modifier.tvFocusableClick(onClick = {
                                        val next = if (categorySort == CategorySortMode.PLAYLIST_DEFAULT) CategorySortMode.ALPHABETICAL else CategorySortMode.PLAYLIST_DEFAULT
                                        scope.launch { container.settingsRepository.setCategorySortMode(next) }
                                    })
                                )
                            }
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AppThemeOption.entries.chunked(3).forEach { rowOpts ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowOpts.forEach { opt ->
                                            val pal = ApexPalettes.forOption(opt)
                                            var focused by remember { mutableStateOf(false) }
                                            val isActive = opt == theme
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(pal.background)
                                                    .border(
                                                        width = if (focused) 2.5.dp else if (isActive) 1.5.dp else 1.dp,
                                                        color = if (focused) Color.White else if (isActive) ApexColors.PrimaryCta else pal.hairlineBorder,
                                                        shape = RoundedCornerShape(10.dp)
                                                    )
                                                    .tvFocusableClick(
                                                        onClick = { scope.launch { container.settingsRepository.setAppTheme(opt) } },
                                                        onFocusedChange = { focused = it }
                                                    )
                                                    .padding(horizontal = 6.dp, vertical = 10.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = (if (isActive) "★ " else "") + opt.label.substringBefore(" "),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = pal.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Screenshots 1 & 9: Full Profile & IPTV Account stats + Update actions + Auto-Updates!
                TvSettingsSection.ACCOUNT -> {
                    item {
                        TvSettingsRow(
                            title = "+ Add Playlist / Set up with phone (QR)",
                            subtitle = "Scan QR code on your phone or enter Xtream / M3U on TV",
                            icon = Icons.Rounded.Add,
                            onClick = { section = TvSettingsSection.ADD_PLAYLIST }
                        )
                    }
                    val totalCatchup = channelStats.first
                    val catCount = channelStats.second
                    playlists.forEach { pl ->
                        item(key = "pl_hdr_${pl.id}") {
                            Text(
                                text = "IPTV ACCOUNT • ${pl.name.uppercase()}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = ApexColors.TextSecondary,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        item(key = "pl_name_${pl.id}") {
                            TvInfoRow(title = "Playlist Name", value = pl.name)
                        }
                        item(key = "pl_status_${pl.id}") {
                            TvSettingsRow(
                                title = "Status (Select to Toggle)",
                                trailing = if (pl.isEnabled) "Active" else "Disabled",
                                onClick = {
                                    scope.launch { container.iptvRepository.togglePlaylistEnabled(pl.id) }
                                }
                            )
                        }
                        item(key = "pl_ch_${pl.id}") {
                            val epgSuffix = if (pl.epgCoveragePercent > 0) " • EPG ${pl.epgCoveragePercent}%" else ""
                            TvInfoRow(title = "Channels", value = "${pl.channelCount}$epgSuffix")
                        }
                        if (!pl.expiresAt.isNullOrBlank()) {
                            item(key = "pl_exp_${pl.id}") {
                                TvInfoRow(title = "Expires", value = pl.expiresAt)
                            }
                        }
                        item(key = "pl_conn_${pl.id}") {
                            val active = pl.activeConnections ?: 0
                            val max = pl.maxConnections ?: 1
                            TvInfoRow(title = "Connections", value = "$active of $max")
                        }
                        if (pendingDeletePlaylistId == pl.id) {
                            item(key = "pl_del_confirm_${pl.id}") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        TvSettingsRow(
                                            title = "Confirm Delete \"${pl.name}\"",
                                            subtitle = "Removes channels & guide data from TV",
                                            icon = Icons.Rounded.DeleteOutline,
                                            trailing = "DELETE",
                                            onClick = {
                                                pendingDeletePlaylistId = null
                                                scope.launch {
                                                    container.iptvRepository.removePlaylist(pl.id)
                                                    statusBanner = "Deleted playlist \"${pl.name}\"."
                                                }
                                            }
                                        )
                                    }
                                    Box(modifier = Modifier.width(160.dp)) {
                                        TvSettingsRow(
                                            title = "Cancel",
                                            onClick = { pendingDeletePlaylistId = null }
                                        )
                                    }
                                }
                            }
                        } else {
                            item(key = "pl_del_${pl.id}") {
                                TvSettingsRow(
                                    title = "Delete Playlist",
                                    subtitle = "Remove \"${pl.name}\" and its channels from this TV",
                                    icon = Icons.Rounded.DeleteOutline,
                                    trailing = "Remove",
                                    onClick = { pendingDeletePlaylistId = pl.id }
                                )
                            }
                        }
                    }
                    item {
                        Text(
                            text = "PLAYLIST",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ApexColors.TextSecondary,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    item { TvInfoRow(title = "Live Channels", value = "${allChannels.size}") }
                    item { TvInfoRow(title = "With Catch-Up", value = "$totalCatchup") }
                    item { TvSettingsRow(title = "Categories", trailing = "$catCount shown", onClick = onOpenLiveTv) }
                    item {
                        val busy = importProgress.isActive
                        TvSettingsRow(
                            title = if (busy) "Updating… (${importProgress.percent ?: 0}%)" else "Update Playlist",
                            subtitle = "Refresh channel lists only",
                            icon = Icons.Rounded.Refresh,
                            onClick = {
                                if (busy) return@TvSettingsRow
                                statusBanner = "Updating playlists…"
                                scope.launch {
                                    val count = container.iptvRepository.syncAllEnabledPlaylists(
                                        preferredFormat = streamFormat,
                                        refreshEpgAfterImport = false
                                    )
                                    statusBanner = "Updated $count playlist(s)!"
                                }
                            }
                        )
                    }
                    item {
                        val busy = importProgress.isActive
                        TvSettingsRow(
                            title = if (busy) "Updating… (${importProgress.percent ?: 0}%)" else "Update EPG",
                            subtitle = "Refresh TV guides only",
                            icon = Icons.Rounded.Refresh,
                            onClick = {
                                if (busy) return@TvSettingsRow
                                statusBanner = "Updating TV guides…"
                                scope.launch {
                                    val count = container.iptvRepository.refreshAllEnabledGuides()
                                    statusBanner = "Updated $count TV guide(s)!"
                                }
                            }
                        )
                    }
                    item {
                        val busy = importProgress.isActive
                        TvSettingsRow(
                            title = if (busy) "Updating… (${importProgress.percent ?: 0}%)" else "Update Both (Playlist + EPG)",
                            subtitle = "Refresh channels and TV guides",
                            icon = Icons.Rounded.Sync,
                            onClick = {
                                if (busy) return@TvSettingsRow
                                statusBanner = "Updating playlists & EPG guides…"
                                scope.launch {
                                    val count = container.iptvRepository.syncAllEnabledPlaylists(
                                        preferredFormat = streamFormat,
                                        refreshEpgAfterImport = true
                                    )
                                    statusBanner = "Updated $count playlist(s) & guides!"
                                }
                            }
                        )
                    }
                    item {
                        Text(
                            text = "AUTOMATIC UPDATES",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ApexColors.TextSecondary,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    item {
                        TvSettingsRow(
                            title = "Playlist & TV Guide",
                            trailing = playlistSchedule.label,
                            onClick = {
                                val vals = PlaylistRefreshSchedule.entries
                                val next = vals[(vals.indexOf(playlistSchedule) + 1) % vals.size]
                                scope.launch { container.settingsRepository.setPlaylistRefreshSchedule(next) }
                            }
                        )
                    }
                }

                // Screenshot 7: QR Setup Wizard + Direct On-TV Xtream / M3U Form!
                TvSettingsSection.ADD_PLAYLIST -> {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                .background(TvTokens.SurfaceContainer)
                                .border(1.dp, TvTokens.OutlineVariant.copy(alpha = 0.6f), RoundedCornerShape(TvTokens.RadiusLg))
                                .padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            TvQrCodeCard(data = tvWebServer.setupUrl, size = 148.dp)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Set up with your phone", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                                Text(
                                    "Scan this QR code with your phone's camera (no app required!) to add Xtream or M3U credentials, then choose your favorite leagues and teams right from your phone.",
                                    fontSize = 13.sp,
                                    color = TvTokens.OnSurfaceVariant
                                )
                                Text(
                                    text = tvWebServer.setupUrl,
                                    fontFamily = TvTokens.MonoFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TvTokens.Primary
                                )
                            }
                        }
                    }
                    item {
                        TvDirectPlaylistForm(
                            container = container,
                            streamFormat = streamFormat,
                            onDone = { msg ->
                                statusBanner = msg
                                section = TvSettingsSection.ACCOUNT
                            }
                        )
                    }
                }

                // Mobile app "Send to Android TV" status screen
                TvSettingsSection.RECEIVE -> {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                .background(TvTokens.SurfaceContainer)
                                .border(1.dp, TvTokens.OutlineVariant.copy(alpha = 0.6f), RoundedCornerShape(TvTokens.RadiusLg))
                                .padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Receive from Benny's Matches mobile", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                            Text("On your phone: Settings → APIs, Backup & TV → Send to Android TV", fontSize = 13.sp, color = TvTokens.OnSurfaceVariant)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                                Column {
                                    Text("TV Address", fontSize = 11.sp, color = TvTokens.OnSurfaceVariant)
                                    Text(tvWebServer.baseUrl, fontFamily = TvTokens.MonoFamily, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = TvTokens.OnSurface)
                                }
                                Column {
                                    Text("Pairing Code", fontSize = 11.sp, color = TvTokens.OnSurfaceVariant)
                                    Text(tvWebServer.pairingCode, fontFamily = TvTokens.MonoFamily, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = TvTokens.Primary, letterSpacing = 4.sp)
                                }
                            }
                            Text(
                                "Always listening while this TV app is open. You can also just enter the IP without :8765!",
                                fontSize = 12.sp,
                                color = TvTokens.Verified
                            )
                            lastWebEvent?.let { evt ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(TvTokens.RadiusMd))
                                        .background(TvTokens.SurfaceContainerHigh)
                                        .border(1.dp, TvTokens.Verified, RoundedCornerShape(TvTokens.RadiusMd))
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, null, tint = TvTokens.Verified, modifier = Modifier.size(18.dp))
                                    Text(evt, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                                }
                            }
                        }
                    }
                }

                // Screenshot 10: Web Remote QR Screen
                TvSettingsSection.WEB_REMOTE -> {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                .background(TvTokens.SurfaceContainer)
                                .border(1.dp, TvTokens.Primary.copy(alpha = 0.65f), RoundedCornerShape(TvTokens.RadiusLg))
                                .padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(22.dp)
                        ) {
                            TvQrCodeCard(data = tvWebServer.watchUrl, size = 152.dp)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Pick a game on a separate device", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                                Text(
                                    "Scan with any phone, tablet, or laptop on the same Wi-Fi. Today's games appear right in the browser — tap Watch to play them here on your TV!",
                                    fontSize = 13.sp,
                                    color = TvTokens.OnSurfaceVariant
                                )
                                Text(tvWebServer.watchUrl, fontFamily = TvTokens.MonoFamily, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TvTokens.Primary)
                            }
                        }
                    }
                }

                // Theme Picker: FULL pill tinted with the theme's real colors (no little circle dot!)
                TvSettingsSection.APPEARANCE -> {
                    item(key = "tv_card_style_hdr") {
                        Text(
                            text = "EVENT CARD STYLE",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = ApexColors.TextSecondary,
                            modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
                        )
                    }
                    items(com.apexsports.app.domain.model.EventCardStyle.entries, key = { "tv_cs_${it.id}" }) { style ->
                        val isSel = style == activeEventCardStyle
                        var focused by remember { mutableStateOf(false) }
                        val previewAway = Color(0xFF552583)
                        val previewHome = Color(0xFF007A33)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .eventCardSurfaceBackground(
                                    style = style,
                                    awayTint = previewAway,
                                    homeTint = previewHome,
                                    cardSurface = ApexColors.CardSurface
                                )
                                .border(
                                    width = if (focused) 3.dp else if (isSel) 2.dp else 1.dp,
                                    brush = eventCardBorderBrush(
                                        style = style,
                                        awayTint = previewAway,
                                        homeTint = previewHome,
                                        isLive = false,
                                        isFocused = focused,
                                        defaultBorder = Color.White.copy(alpha = 0.22f)
                                    ),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .tvFocusableClick(
                                    onClick = { scope.launch { container.settingsRepository.setEventCardStyle(style) } },
                                    onFocusedChange = { focused = it }
                                )
                                .padding(horizontal = 20.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(style.label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                Text(style.subtitle, fontSize = 12.sp, color = Color.White.copy(alpha = 0.80f))
                            }
                            if (isSel) {
                                Text(
                                    text = "✓ Active",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.Black,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.White)
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    item(key = "tv_theme_hdr") {
                        Text(
                            text = "APP THEME",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = ApexColors.TextSecondary,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                        )
                    }
                    items(AppThemeOption.entries, key = { it.id }) { opt ->
                        val pal = ApexPalettes.forOption(opt)
                        var focused by remember { mutableStateOf(false) }
                        val pillGradient = remember(pal) {
                            androidx.compose.ui.graphics.Brush.horizontalGradient(
                                colors = listOf(pal.background, pal.cardSurface, pal.secondarySurface)
                            )
                        }
                        val borderColor = when {
                            focused -> Color.White
                            opt == theme -> pal.accentBlue
                            else -> pal.hairlineBorder
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(pillGradient)
                                .border(
                                    width = if (focused) 3.dp else if (opt == theme) 2.dp else 1.dp,
                                    color = borderColor,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .tvFocusableClick(
                                    onClick = { scope.launch { container.settingsRepository.setAppTheme(opt) } },
                                    onFocusedChange = { focused = it }
                                )
                                .padding(horizontal = 20.dp, vertical = 15.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = opt.label,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = pal.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = opt.subtitle,
                                    fontSize = 12.sp,
                                    color = pal.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (opt == theme) {
                                Text(
                                    text = "✓ Active",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (pal.isLight) Color.White else pal.background,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (pal.isLight) Color(0xFF111111) else pal.textPrimary)
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // Screenshot 8: Add League Logo Grid!
                TvSettingsSection.LEAGUES -> {
                    item {
                        Text(
                            "Select the leagues you follow — they appear vertically in the sidebar with live badges.",
                            fontSize = 12.sp,
                            color = ApexColors.TextSecondary
                        )
                    }
                    val selectableLeagues = leagueOrder.filter { it != League.SOCCER_ALL && it != League.ALL }
                    itemsIndexed(selectableLeagues.chunked(5), key = { i, _ -> "tvlggrid_$i" }) { _, rowLeagues ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (i in 0 until 5) {
                                val lg = rowLeagues.getOrNull(i)
                                if (lg != null) {
                                    val enabled = lg !in hiddenLeagues
                                    TvLeagueLogoTile(
                                        league = lg,
                                        badgeText = if (enabled) "★" else null,
                                        highlighted = enabled,
                                        onClick = { scope.launch { container.settingsRepository.toggleLeagueVisibility(lg) } },
                                        modifier = Modifier.weight(1f)
                                    )
                                } else Spacer(Modifier.weight(1f))
                            }
                        }
                    }

                    // Explicit Reorder Sidebar Leagues section (D-pad ↑ / ↓ pill buttons!)
                    val enabledInOrder = leagueOrder.filter { it !in hiddenLeagues && it != League.SOCCER_ALL && it != League.ALL }
                    if (enabledInOrder.size > 1) {
                        item(key = "tvlg_reorder_hdr") {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "REORDER SIDEBAR LEAGUES",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.7.sp,
                                color = ApexColors.PrimaryCta
                            )
                        }
                        itemsIndexed(enabledInOrder, key = { _, lg -> "tvlg_ord_${lg.id}" }) { idx, lg ->
                            val upReq = reorderRequesters.getOrPut(lg to true) { FocusRequester() }
                            val dnReq = reorderRequesters.getOrPut(lg to false) { FocusRequester() }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                    .background(TvTokens.SurfaceContainer)
                                    .border(1.dp, TvTokens.OutlineVariant.copy(alpha = 0.55f), RoundedCornerShape(TvTokens.RadiusLg))
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "${idx + 1}.",
                                    fontFamily = TvTokens.MonoFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TvTokens.OnSurfaceVariant,
                                    modifier = Modifier.width(24.dp)
                                )
                                TvSmallLogo(lg.cdnLogoUrl, size = 24.dp, fallbackLabel = lg.label)
                                Text(
                                    text = lg.label,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TvTokens.OnSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                if (idx > 0) {
                                    var upFocused by remember { mutableStateOf(false) }
                                    Row(
                                        modifier = Modifier
                                            .focusRequester(upReq)
                                            .tvFocusScale(upFocused, 1.05f)
                                            .clip(RoundedCornerShape(TvTokens.RadiusFull))
                                            .background(if (upFocused) TvTokens.FocusRing else TvTokens.SurfaceContainerHigh)
                                            .border(if (upFocused) 2.dp else 1.dp, if (upFocused) TvTokens.FocusRing else TvTokens.OutlineVariant, RoundedCornerShape(TvTokens.RadiusFull))
                                            .tvFocusableClick(
                                                onClick = {
                                                    val next = leagueOrder.toMutableList()
                                                    val curPos = next.indexOf(lg)
                                                    val prevPos = next.indexOf(enabledInOrder[idx - 1])
                                                    if (curPos >= 0 && prevPos >= 0) {
                                                        val willHitTop = idx == 1
                                                        java.util.Collections.swap(next, curPos, prevPos)
                                                        pendingReorderFocus = lg to !willHitTop
                                                        scope.launch { container.settingsRepository.setLeagueOrder(next) }
                                                    }
                                                },
                                                onFocusedChange = { upFocused = it }
                                            )
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(Icons.Rounded.ArrowUpward, "Move up", tint = if (upFocused) TvTokens.FocusRingText else TvTokens.OnSurface, modifier = Modifier.size(14.dp))
                                        Text("Up", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (upFocused) TvTokens.FocusRingText else TvTokens.OnSurface)
                                    }
                                }
                                if (idx < enabledInOrder.lastIndex) {
                                    var dnFocused by remember { mutableStateOf(false) }
                                    Row(
                                        modifier = Modifier
                                            .focusRequester(dnReq)
                                            .tvFocusScale(dnFocused, 1.05f)
                                            .clip(RoundedCornerShape(TvTokens.RadiusFull))
                                            .background(if (dnFocused) TvTokens.FocusRing else TvTokens.SurfaceContainerHigh)
                                            .border(if (dnFocused) 2.dp else 1.dp, if (dnFocused) TvTokens.FocusRing else TvTokens.OutlineVariant, RoundedCornerShape(TvTokens.RadiusFull))
                                            .tvFocusableClick(
                                                onClick = {
                                                    val next = leagueOrder.toMutableList()
                                                    val curPos = next.indexOf(lg)
                                                    val nextPos = next.indexOf(enabledInOrder[idx + 1])
                                                    if (curPos >= 0 && nextPos >= 0) {
                                                        val willHitBottom = idx == enabledInOrder.lastIndex - 1
                                                        java.util.Collections.swap(next, curPos, nextPos)
                                                        pendingReorderFocus = lg to willHitBottom
                                                        scope.launch { container.settingsRepository.setLeagueOrder(next) }
                                                    }
                                                },
                                                onFocusedChange = { dnFocused = it }
                                            )
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(Icons.Rounded.ArrowDownward, "Move down", tint = if (dnFocused) TvTokens.FocusRingText else TvTokens.OnSurface, modifier = Modifier.size(14.dp))
                                        Text("Down", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (dnFocused) TvTokens.FocusRingText else TvTokens.OnSurface)
                                    }
                                }
                            }
                        }
                    }
                }

                // Unified ScoreBoxTV Favorite Teams (2-column card grid + purple Add button)
                TvSettingsSection.FAVORITES -> {
                    item(key = "fav_add_row") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "YOUR FOLLOWED TEAMS (${favorites.size})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TvTokens.OnSurfaceVariant
                            )
                            TvCornerPill(
                                label = "Add team",
                                icon = Icons.Rounded.Add,
                                primary = true,
                                onClick = { section = TvSettingsSection.ADD_TEAM_LEAGUES }
                            )
                        }
                    }
                    if (favorites.isEmpty()) {
                        item(key = "fav_empty") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                    .background(TvTokens.SurfaceContainer)
                                    .border(1.dp, TvTokens.OutlineVariant.copy(alpha = 0.55f), RoundedCornerShape(TvTokens.RadiusLg))
                                    .padding(28.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No favorite teams yet — select Add team to follow your clubs.",
                                    color = TvTokens.OnSurfaceVariant,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    } else {
                        itemsIndexed(favorites.chunked(3), key = { idx, row -> "favrow_${row.first().key}_$idx" }) { _, rowFavs ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                for (i in 0 until 3) {
                                    val fav = rowFavs.getOrNull(i)
                                    if (fav != null) {
                                        var focused by remember { mutableStateOf(false) }
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .tvFocusScale(focused, 1.03f)
                                                .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                                .background(if (focused) TvTokens.SurfaceContainerHighest else TvTokens.SurfaceContainer)
                                                .border(
                                                    width = if (focused) 3.dp else 1.dp,
                                                    color = if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant.copy(alpha = 0.6f),
                                                    shape = RoundedCornerShape(TvTokens.RadiusLg)
                                                )
                                                .tvFocusableClick(
                                                    onClick = { scope.launch { container.settingsRepository.removeFavoriteTeam(fav.key) } },
                                                    onFocusedChange = { focused = it }
                                                )
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(42.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(TvTokens.SurfaceContainerHigh),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                TvSmallLogo(fav.logoUrl, size = 30.dp, fallbackLabel = fav.abbreviation)
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = fav.displayName,
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = TvTokens.OnSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = fav.leagueId.uppercase(),
                                                    fontFamily = TvTokens.MonoFamily,
                                                    fontSize = 10.5.sp,
                                                    color = TvTokens.Primary
                                                )
                                            }
                                            Text(
                                                text = if (focused) "Remove" else "★",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (focused) TvTokens.Error else TvTokens.Tertiary,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(TvTokens.RadiusFull))
                                                    .background(if (focused) TvTokens.ErrorContainer else Color.Transparent)
                                                    .padding(horizontal = if (focused) 8.dp else 2.dp, vertical = 3.dp)
                                            )
                                        }
                                    } else Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                // Unified ScoreBoxTV Add Team League Grid (with followed-team purple count badge!)
                TvSettingsSection.ADD_TEAM_LEAGUES -> {
                    val browseable = listOf(
                        League.NFL, League.NBA, League.MLB, League.NHL, League.LIGAMX, League.UCL,
                        League.EPL, League.BUNDESLIGA, League.SERIEA, League.LIGUE1, League.EFL_CHAMP, League.FA_CUP,
                        League.CARABAO, League.COPA_DEL_REY, League.WNBA, League.NCAAF, League.NCAAM, League.NCAAW,
                        League.MLS, League.LALIGA, League.UEL
                    )
                    itemsIndexed(browseable.chunked(5), key = { i, _ -> "addtm_$i" }) { _, rowLeagues ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            for (i in 0 until 5) {
                                val lg = rowLeagues.getOrNull(i)
                                if (lg != null) {
                                    val count = favorites.count { it.leagueId == lg.id }
                                    TvLeagueLogoTile(
                                        league = lg,
                                        badgeText = if (count > 0) "$count" else null,
                                        highlighted = count > 0,
                                        onClick = {
                                            teamPickLeague = lg
                                            section = TvSettingsSection.ADD_TEAM_PICK
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                } else Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }

                // Unified ScoreBoxTV 3-column Select Teams card grid!
                TvSettingsSection.ADD_TEAM_PICK -> {
                    if (pickTeamsLoading) {
                        item(key = "pick_loading") {
                            Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = TvTokens.PrimaryContainer, strokeWidth = 3.dp)
                            }
                        }
                    } else if (pickTeamsError != null) {
                        item(key = "pick_err") {
                            Text(pickTeamsError.orEmpty(), color = TvTokens.Error, fontSize = 13.sp)
                        }
                    } else if (pickTeams.isEmpty()) {
                        item(key = "pick_empty") {
                            Text("No teams returned for ${teamPickLeague.label}.", color = TvTokens.OnSurfaceVariant, fontSize = 13.sp)
                        }
                    } else {
                        itemsIndexed(pickTeams.chunked(3), key = { idx, row -> "pickrow_${teamPickLeague.id}_${row.first().id}_$idx" }) { _, rowTeams ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                for (i in 0 until 3) {
                                    val t = rowTeams.getOrNull(i)
                                    if (t != null) {
                                        val key = t.favoriteKey(teamPickLeague)
                                        val followed = key in favKeys
                                        var focused by remember { mutableStateOf(false) }
                                        val accent = remember(t.colorHex) {
                                            vividTeamColor(
                                                com.apexsports.app.ui.theme.parseHexColor(t.colorHex, TvTokens.PrimaryContainer),
                                                TvTokens.PrimaryContainer
                                            )
                                        }
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .tvFocusScale(focused, 1.035f)
                                                .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                                .background(
                                                    when {
                                                        focused -> TvTokens.SurfaceContainerHighest
                                                        followed -> TvTokens.SecondaryContainer
                                                        else -> TvTokens.SurfaceContainer
                                                    }
                                                )
                                                .border(
                                                    width = if (focused) 3.dp else if (followed) 1.5.dp else 1.dp,
                                                    color = when {
                                                        focused -> TvTokens.FocusRing
                                                        followed -> TvTokens.Primary
                                                        else -> TvTokens.OutlineVariant.copy(alpha = 0.55f)
                                                    },
                                                    shape = RoundedCornerShape(TvTokens.RadiusLg)
                                                )
                                                .tvFocusableClick(
                                                    onClick = {
                                                        scope.launch { container.settingsRepository.toggleFavoriteTeam(t.toFavoriteTeam(teamPickLeague)) }
                                                    },
                                                    onFocusedChange = { focused = it }
                                                )
                                                .padding(horizontal = 12.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            // Crisp team-color accent bar
                                            Box(
                                                modifier = Modifier
                                                    .width(4.dp)
                                                    .height(38.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(accent)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(42.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(TvTokens.SurfaceContainerHigh),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                TvSmallLogo(t.logoUrl, size = 30.dp, fallbackLabel = t.abbreviation)
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = t.displayName,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = TvTokens.OnSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = t.abbreviation,
                                                    fontFamily = TvTokens.MonoFamily,
                                                    fontSize = 10.5.sp,
                                                    color = TvTokens.OnSurfaceVariant
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(TvTokens.RadiusFull))
                                                    .background(
                                                        when {
                                                            followed -> TvTokens.PrimaryContainer
                                                            focused -> TvTokens.FocusRing
                                                            else -> TvTokens.SurfaceContainerHigh
                                                        }
                                                    )
                                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                                            ) {
                                                Text(
                                                    text = if (followed) "✓" else "+",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = when {
                                                        followed -> TvTokens.OnPrimaryContainer
                                                        focused -> TvTokens.FocusRingText
                                                        else -> TvTokens.OnSurfaceVariant
                                                    }
                                                )
                                            }
                                        }
                                    } else Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                // Screenshot 5: Scores Settings
                TvSettingsSection.SCORES -> {
                    item {
                        val on = spoilers.hideCompletedScores || spoilers.hideAllLiveScores
                        TvSettingsRow(
                            title = "Spoiler-Free Mode",
                            subtitle = "Hides scores on cards and game pages until revealed",
                            trailing = if (on) "On" else "Off",
                            onClick = {
                                val next = !on
                                scope.launch {
                                    container.settingsRepository.setSpoilerSettings(
                                        spoilers.copy(hideCompletedScores = next, hideAllLiveScores = next, hideReplayScores = next)
                                    )
                                }
                            }
                        )
                    }
                    item {
                        TvSettingsRow("Score Refresh", trailing = refreshInterval.label) {
                            val vals = RefreshInterval.entries
                            scope.launch { container.settingsRepository.setRefreshInterval(vals[(vals.indexOf(refreshInterval) + 1) % vals.size]) }
                        }
                    }
                    item {
                        TvSettingsRow("Group by Status", trailing = if (groupByStatus) "On" else "Off") {
                            scope.launch { container.settingsRepository.setGroupScoresByStatus(!groupByStatus) }
                        }
                    }
                    item {
                        TvSettingsRow("Hide Replay Scores", trailing = if (spoilers.hideReplayScores) "On" else "Off") {
                            scope.launch { container.settingsRepository.setSpoilerSettings(spoilers.copy(hideReplayScores = !spoilers.hideReplayScores)) }
                        }
                    }
                }

                TvSettingsSection.PLAYER -> {
                    item {
                        TvSettingsRow("Stream Format", trailing = streamFormat.label) {
                            val vals = StreamFormat.entries
                            scope.launch { container.settingsRepository.setPreferredStreamFormat(vals[(vals.indexOf(streamFormat) + 1) % vals.size]) }
                        }
                    }
                    item {
                        TvSettingsRow("Auto Failover", trailing = if (autoFailover) "On" else "Off") {
                            scope.launch { container.settingsRepository.setAutoFailoverEnabled(!autoFailover) }
                        }
                    }
                    item {
                        TvSettingsRow("Stall Timeout", trailing = "${stallTimeout}s") {
                            val opts = listOf(6, 12, 20, 30)
                            scope.launch { container.settingsRepository.setStallTimeoutSeconds(opts[(opts.indexOf(stallTimeout).coerceAtLeast(0) + 1) % opts.size]) }
                        }
                    }
                    item {
                        TvSettingsRow("Buffering Profile", trailing = bufferProfile.label) {
                            val vals = BufferProfile.entries
                            scope.launch { container.settingsRepository.setBufferProfile(vals[(vals.indexOf(bufferProfile) + 1) % vals.size]) }
                        }
                    }
                    item {
                        TvSettingsRow("Broadcast Region", trailing = region.label) {
                            val vals = PreferredRegion.entries
                            scope.launch { container.settingsRepository.setPreferredRegion(vals[(vals.indexOf(region) + 1) % vals.size]) }
                        }
                    }
                    item {
                        TvSettingsRow("Video Sizing", trailing = resizePref.label) {
                            val vals = VideoResizePreference.entries
                            scope.launch { container.settingsRepository.setVideoResizePreference(vals[(vals.indexOf(resizePref) + 1) % vals.size]) }
                        }
                    }
                    item {
                        TvSettingsRow("Max Quality (best for low-RAM TV boxes)", trailing = qualityCap.label) {
                            val vals = AdaptiveQualityCap.entries
                            scope.launch { container.settingsRepository.setAdaptiveQualityCap(vals[(vals.indexOf(qualityCap) + 1) % vals.size]) }
                        }
                    }
                }

                TvSettingsSection.APIS -> {
                    item(key = "api_ickx") {
                        var ickxInput by remember { mutableStateOf("") }
                        var hasIckxToken by remember { mutableStateOf(container.secureStorage.getIckxToken().isNotBlank()) }
                        var ickxStatus by remember {
                            mutableStateOf(if (hasIckxToken) "Connected (encrypted)" else "Not configured")
                        }
                        val ickxSaveFocus = remember { FocusRequester() }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("ICKX Sports API — $ickxStatus", color = ApexColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "Enriches live broadcasts, international channels, EPG listings & combat sports schedules.",
                                color = ApexColors.TextSecondary, fontSize = 11.5.sp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = ickxInput,
                                    onValueChange = { ickxInput = it },
                                    placeholder = { Text("Paste token or transfer from phone", color = ApexColors.TextTertiary) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { runCatching { ickxSaveFocus.requestFocus() } }),
                                    colors = tvFieldColors(),
                                    modifier = Modifier.weight(1f).tvTextFieldDpadEscape()
                                )
                                TvApiActionButton("Save", modifier = Modifier.focusRequester(ickxSaveFocus)) {
                                    scope.launch {
                                        ickxStatus = container.supplementarySportsClient.validateIckxToken(ickxInput).fold(
                                            onSuccess = { c ->
                                                ickxInput = ""
                                                hasIckxToken = container.secureStorage.getIckxToken().isNotBlank()
                                                "Connected ($c channels)"
                                            },
                                            onFailure = { "Error: ${it.localizedMessage}" }
                                        )
                                    }
                                }
                                if (hasIckxToken) {
                                    TvApiActionButton("Clear", danger = true) {
                                        container.secureStorage.clearIckxToken()
                                        hasIckxToken = false
                                        ickxStatus = "Disconnected"
                                    }
                                }
                            }
                        }
                    }
                    item(key = "api_boxerbook") {
                        var bbInput by remember { mutableStateOf("") }
                        var hasBbKey by remember { mutableStateOf(container.secureStorage.getBoxerbookApiKey().isNotBlank()) }
                        var bbStatus by remember {
                            mutableStateOf(
                                if (hasBbKey) "Connected (custom key encrypted)"
                                else "Open API v1 active (optional key)"
                            )
                        }
                        val bbSaveFocus = remember { FocusRequester() }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 14.dp)) {
                            Text("Boxerbook API — $bbStatus", color = ApexColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "Provides boxing fight dates, UTC start times, undercards, results & where_to_watch channels. Works free without a key; add an optional key for ID lookups & higher limits.",
                                color = ApexColors.TextSecondary, fontSize = 11.5.sp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = bbInput,
                                    onValueChange = { bbInput = it },
                                    placeholder = { Text("Optional Boxerbook API key", color = ApexColors.TextTertiary) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { runCatching { bbSaveFocus.requestFocus() } }),
                                    colors = tvFieldColors(),
                                    modifier = Modifier.weight(1f).tvTextFieldDpadEscape()
                                )
                                TvApiActionButton(
                                    label = if (bbInput.isBlank()) "Test" else "Save",
                                    modifier = Modifier.focusRequester(bbSaveFocus)
                                ) {
                                    scope.launch {
                                        bbStatus = container.supplementarySportsClient.validateBoxerbookApiKey(bbInput).fold(
                                            onSuccess = { msg ->
                                                bbInput = ""
                                                hasBbKey = container.secureStorage.getBoxerbookApiKey().isNotBlank()
                                                msg
                                            },
                                            onFailure = { "Error: ${it.localizedMessage}" }
                                        )
                                    }
                                }
                                if (hasBbKey) {
                                    TvApiActionButton("Clear", danger = true) {
                                        container.secureStorage.clearBoxerbookApiKey()
                                        hasBbKey = false
                                        bbStatus = "Open API v1 active (no key)"
                                    }
                                }
                            }
                        }
                    }
                    item(key = "api_tsdb") {
                        var tsdbInput by remember { mutableStateOf("") }
                        var hasTsdbKey by remember { mutableStateOf(container.secureStorage.getTheSportsDbApiKey().isNotBlank()) }
                        var tsdbStatus by remember {
                            mutableStateOf(
                                if (hasTsdbKey) "Connected (custom key encrypted)"
                                else "Free public key (3) active"
                            )
                        }
                        val tsdbSaveFocus = remember { FocusRequester() }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 14.dp)) {
                            Text("TheSportsDB API — $tsdbStatus", color = ApexColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "Fills missing TV broadcast networks on events when ESPN doesn't list them. Uses the free public key automatically; paste your own key for higher rate limits.",
                                color = ApexColors.TextSecondary, fontSize = 11.5.sp
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = tsdbInput,
                                    onValueChange = { tsdbInput = it },
                                    placeholder = { Text("Optional key (defaults to free key 3)", color = ApexColors.TextTertiary) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { runCatching { tsdbSaveFocus.requestFocus() } }),
                                    colors = tvFieldColors(),
                                    modifier = Modifier.weight(1f).tvTextFieldDpadEscape()
                                )
                                TvApiActionButton(
                                    label = if (tsdbInput.isBlank()) "Test Free" else "Save",
                                    modifier = Modifier.focusRequester(tsdbSaveFocus)
                                ) {
                                    scope.launch {
                                        val keyToTest = tsdbInput.ifBlank { "3" }
                                        tsdbStatus = container.supplementarySportsClient.validateTheSportsDbApiKey(keyToTest).fold(
                                            onSuccess = { msg ->
                                                tsdbInput = ""
                                                hasTsdbKey = container.secureStorage.getTheSportsDbApiKey().isNotBlank()
                                                msg
                                            },
                                            onFailure = { "Error: ${it.localizedMessage}" }
                                        )
                                    }
                                }
                                if (hasTsdbKey) {
                                    TvApiActionButton("Clear", danger = true) {
                                        container.secureStorage.clearTheSportsDbApiKey()
                                        hasTsdbKey = false
                                        tsdbStatus = "Free public key (3) active"
                                    }
                                }
                            }
                        }
                    }
                }

                // Screenshot 6: Real Storage Breakdown (computed asynchronously on Dispatchers.IO!)
                TvSettingsSection.STORAGE -> {
                    item { TvInfoRow("Android TV Storage", "${storageStats.freeMb} MB free of ${storageStats.totalGb}") }
                    item { TvInfoRow("Playlist & EPG Database", "${storageStats.dbSizeKb} KB") }
                    item {
                        TvSettingsRow("Team & League Logos", subtitle = "Select to clear", trailing = formatBytes(storageStats.logoBytes)) {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    runCatching { File(context.cacheDir, "image_cache").deleteRecursively() }
                                }
                                statusBanner = "Cleared logo cache."
                                storageRefreshTick++
                            }
                        }
                    }
                    item {
                        TvSettingsRow("TV Guide (EPG)", subtitle = "Select to clear", trailing = "${storageStats.epgRows} rows") {
                            scope.launch {
                                withContext(Dispatchers.IO) { container.database.clearEpgCache() }
                                statusBanner = "Cleared TV guide cache."
                                storageRefreshTick++
                            }
                        }
                    }
                    item {
                        TvSettingsRow("Replay Cache", subtitle = "Select to clear", trailing = formatBytes(storageStats.replayBytes)) {
                            scope.launch {
                                withContext(Dispatchers.IO) { container.replayRepository.invalidate() }
                                statusBanner = "Cleared replay cache."
                                storageRefreshTick++
                            }
                        }
                    }
                    item {
                        TvSettingsRow("Other Cache (HTTP)", subtitle = "Select to clear", trailing = formatBytes(storageStats.httpBytes)) {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    container.database.clearScheduleCache()
                                    runCatching { File(context.cacheDir, "http_cache").deleteRecursively() }
                                }
                                statusBanner = "Cleared HTTP & schedule cache."
                                storageRefreshTick++
                            }
                        }
                    }
                    item {
                        TvSettingsRow(
                            title = "Errors & Crash Log",
                            subtitle = "View recent redacted diagnostics & uncaught crash frames",
                            onClick = { section = TvSettingsSection.DIAGNOSTICS }
                        )
                    }
                    item {
                        var updateStatus by remember { mutableStateOf("v${com.apexsports.app.BuildConfig.VERSION_NAME} • Select to check & install") }
                        var updateManifest by remember { mutableStateOf<com.apexsports.app.domain.model.UpdateManifest?>(null) }
                        var downloadPct by remember { mutableStateOf<Int?>(null) }
                        val launchedUpdate by AppUpdater.availableUpdate.collectAsStateWithLifecycle()
                        LaunchedEffect(launchedUpdate) {
                            val m = launchedUpdate?.manifest
                            if (launchedUpdate?.updateAvailable == true && m != null) {
                                updateManifest = m
                                updateStatus = "Update v${m.versionName} ready! Select to download & install."
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            TvSettingsRow(
                                title = if (updateManifest != null) "Install Update v${updateManifest!!.versionName}" else "Check for Updates",
                                subtitle = downloadPct?.let { "Downloading… $it%" } ?: updateStatus,
                                icon = Icons.Rounded.Refresh
                            ) {
                                if (downloadPct != null) return@TvSettingsRow
                                val pending = updateManifest
                                if (pending != null) {
                                    scope.launch {
                                        downloadPct = 0
                                        val dl = AppUpdater.downloadVerifyAndPromptInstall(context, pending) { p ->
                                            downloadPct = (p * 100f).toInt().coerceIn(0, 100)
                                        }
                                        downloadPct = null
                                        updateStatus = dl.fold(
                                            onSuccess = { "Verified SHA-256! Opening Android installer…" },
                                            onFailure = { "Update failed: ${it.localizedMessage}" }
                                        )
                                    }
                                } else {
                                    scope.launch {
                                        updateStatus = "Checking GitHub…"
                                        val res = runCatching { AppUpdater.checkForUpdates() }.getOrNull()
                                        if (res == null) {
                                            updateStatus = "Check failed."
                                        } else if (res.error != null) {
                                            updateStatus = "Check failed: ${res.error}"
                                        } else if (res.updateAvailable && res.manifest != null) {
                                            updateManifest = res.manifest
                                            updateStatus = "Update v${res.manifest.versionName} available! Select again to install."
                                        } else {
                                            updateStatus = "Up to date (v${res.installedVersionName})"
                                        }
                                    }
                                }
                            }
                            downloadPct?.let { pct ->
                                LinearProgressIndicator(
                                    progress = { pct / 100f },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                    color = ApexColors.SuccessGreen,
                                    trackColor = ApexColors.SecondarySurface
                                )
                            }
                        }
                    }
                }

                TvSettingsSection.DIAGNOSTICS -> {
                    item {
                        TvSettingsRow(
                            title = "Clear Diagnostic Logs",
                            icon = Icons.Rounded.DeleteOutline,
                            onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) { container.database.clearDiagnostics() }
                                    diagRefreshTick++
                                    statusBanner = "Cleared diagnostic logs."
                                }
                            }
                        )
                    }
                    if (diagEntries.isEmpty()) {
                        item {
                            TvInfoRow("Status", "No errors or crashes recorded!")
                        }
                    } else {
                        items(diagEntries, key = { "diag_${it.id}" }) { entry ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(TvTokens.RadiusMd))
                                    .background(if (entry.isError) TvTokens.ErrorContainer.copy(alpha = 0.65f) else TvTokens.SurfaceContainer)
                                    .border(
                                        1.dp,
                                        if (entry.isError) TvTokens.Error.copy(alpha = 0.6f) else TvTokens.OutlineVariant.copy(alpha = 0.45f),
                                        RoundedCornerShape(TvTokens.RadiusMd)
                                    )
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                val ts = remember(entry.timestampMillis) {
                                    Instant.ofEpochMilli(entry.timestampMillis)
                                        .atZone(ZoneId.systemDefault())
                                        .format(DateTimeFormatter.ofPattern("MMM d, h:mm a"))
                                }
                                Text(
                                    text = "${entry.category} • $ts",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (entry.isError) TvTokens.Error else TvTokens.OnSurfaceVariant
                                )
                                Text(
                                    text = entry.message,
                                    fontSize = 12.sp,
                                    color = TvTokens.OnSurface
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
private fun TvDirectPlaylistForm(
    container: AppContainer,
    streamFormat: StreamFormat,
    onDone: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var isM3u by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("My IPTV") }
    var server by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var m3uUrl by remember { mutableStateOf("") }
    var epgUrl by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("OR ENTER THEM HERE", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextSecondary, modifier = Modifier.padding(top = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { TvSettingsRow("Xtream Codes", trailing = if (!isM3u) "✓" else null) { isM3u = false } }
            Box(Modifier.weight(1f)) { TvSettingsRow("M3U URL", trailing = if (isM3u) "✓" else null) { isM3u = true } }
        }
        OutlinedTextField(name, { name = it }, label = { Text("Playlist Name") }, singleLine = true, colors = tvFieldColors(), modifier = Modifier.fillMaxWidth().tvTextFieldDpadEscape())
        if (!isM3u) {
            OutlinedTextField(server, { server = it }, label = { Text("Server URL (http://example.com:8080)") }, singleLine = true, colors = tvFieldColors(), modifier = Modifier.fillMaxWidth().tvTextFieldDpadEscape())
            OutlinedTextField(user, { user = it }, label = { Text("Username") }, singleLine = true, colors = tvFieldColors(), modifier = Modifier.fillMaxWidth().tvTextFieldDpadEscape())
            OutlinedTextField(pass, { pass = it }, label = { Text("Password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, colors = tvFieldColors(), modifier = Modifier.fillMaxWidth().tvTextFieldDpadEscape())
        } else {
            OutlinedTextField(m3uUrl, { m3uUrl = it }, label = { Text("M3U / M3U8 URL") }, singleLine = true, colors = tvFieldColors(), modifier = Modifier.fillMaxWidth().tvTextFieldDpadEscape())
            OutlinedTextField(epgUrl, { epgUrl = it }, label = { Text("EPG URL (Optional)") }, singleLine = true, colors = tvFieldColors(), modifier = Modifier.fillMaxWidth().tvTextFieldDpadEscape())
        }
        error?.let { Text(it, color = ApexColors.LiveRed, fontSize = 12.sp) }
        TvSettingsRow(
            title = if (busy) "Connecting…" else "Connect",
            icon = Icons.Rounded.Check,
            onClick = {
                if (busy) return@TvSettingsRow
                busy = true
                error = null
                scope.launch {
                    val res = if (isM3u) {
                        container.iptvRepository.addOrUpdateM3uFromUrl(
                            playlistName = name.trim().ifBlank { "My IPTV" },
                            playlistUrlInput = m3uUrl.trim(),
                            epgUrlInput = epgUrl.trim()
                        )
                    } else {
                        container.iptvRepository.addOrUpdateXtreamPlaylist(
                            playlistName = name.trim().ifBlank { "My IPTV" },
                            serverInput = server.trim(),
                            username = user.trim(),
                            password = pass.trim(),
                            preferredFormat = streamFormat
                        )
                    }
                    busy = false
                    res.onSuccess { p -> onDone("Connected ${p.name} (${p.channelCount} channels)") }
                        .onFailure { e -> error = e.localizedMessage ?: "Connection failed" }
                }
            }
        )
    }
}

@Composable
private fun TvLeagueLogoTile(
    league: League,
    badgeText: String?,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> TvTokens.SurfaceContainerHighest
        highlighted -> TvTokens.SecondaryContainer
        else -> TvTokens.SurfaceContainer
    }
    Box(
        modifier = modifier
            .height(98.dp)
            .tvFocusScale(focused, 1.045f)
            .clip(RoundedCornerShape(TvTokens.RadiusLg))
            .background(bg)
            .border(
                width = if (focused) 3.dp else if (highlighted) 1.5.dp else 1.dp,
                color = when {
                    focused -> TvTokens.FocusRing
                    highlighted -> TvTokens.Primary
                    else -> TvTokens.OutlineVariant.copy(alpha = 0.6f)
                },
                shape = RoundedCornerShape(TvTokens.RadiusLg)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(10.dp)
    ) {
        if (!badgeText.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(TvTokens.PrimaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(badgeText, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = TvTokens.OnPrimaryContainer)
            }
        }
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            val fallbackIcon = when (league) {
                League.NFL, League.NCAAF -> Icons.Rounded.SportsFootball
                League.NBA, League.WNBA, League.NCAAM, League.NCAAW -> Icons.Rounded.SportsBasketball
                League.MLB -> Icons.Rounded.SportsBaseball
                League.NHL -> Icons.Rounded.SportsHockey
                League.PGA -> Icons.Rounded.SportsGolf
                League.ATP, League.WTA -> Icons.Rounded.SportsTennis
                League.UFC, League.BOXING -> Icons.Rounded.SportsMma
                League.F1 -> Icons.Rounded.SportsMotorsports
                else -> Icons.Rounded.SportsSoccer
            }
            TvSmallLogo(
                logoUrl = league.cdnLogoUrl,
                size = 38.dp,
                fallbackIcon = fallbackIcon,
                fallbackLabel = league.label
            )
            Text(
                text = league.label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = TvTokens.OnSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun TvHubCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = if (focused) Color.White else ApexColors.CardSurface
    val primary = if (focused) Color.Black else ApexColors.TextPrimary
    val secondary = if (focused) Color.Black.copy(alpha = 0.72f) else ApexColors.TextSecondary
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(
                width = if (focused) 2.5.dp else 1.dp,
                color = if (focused) Color.White else ApexColors.HairlineBorder,
                shape = RoundedCornerShape(14.dp)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (focused) Color.Black.copy(alpha = 0.1f) else ApexColors.PrimaryCta.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = if (focused) Color.Black else ApexColors.PrimaryCta, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, fontSize = 11.sp, color = secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("›", fontSize = 19.sp, color = secondary)
    }
}

@Composable
private fun TvApiActionButton(
    label: String,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> TvTokens.FocusRing
        danger -> TvTokens.ErrorContainer
        else -> TvTokens.PrimaryContainer
    }
    val fg = when {
        focused -> TvTokens.FocusRingText
        danger -> TvTokens.Error
        else -> TvTokens.OnPrimaryContainer
    }
    Text(
        text = label,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        color = fg,
        modifier = modifier
            .tvFocusScale(focused, 1.04f)
            .clip(RoundedCornerShape(TvTokens.RadiusMd))
            .background(bg)
            .border(
                width = if (focused) 2.5.dp else 1.dp,
                color = if (focused) TvTokens.FocusRing else if (danger) TvTokens.Error.copy(alpha = 0.6f) else TvTokens.Primary,
                shape = RoundedCornerShape(TvTokens.RadiusMd)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 16.dp, vertical = 14.dp)
    )
}

@Composable
private fun tvFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = TvTokens.FocusRing,
    unfocusedBorderColor = TvTokens.OutlineVariant,
    focusedTextColor = TvTokens.OnSurface,
    unfocusedTextColor = TvTokens.OnSurface,
    focusedContainerColor = TvTokens.SurfaceContainer,
    unfocusedContainerColor = TvTokens.SurfaceContainerLow
)

private fun folderSize(dir: File): Long {
    if (!dir.exists()) return 0L
    return runCatching { dir.walkTopDown().filter { it.isFile }.sumOf { it.length() } }.getOrDefault(0L)
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024f * 1024f))
    bytes >= 1024L -> "${bytes / 1024L} KB"
    else -> "$bytes B"
}

@Composable
private fun TvStitchSettingsNavRow(
    title: String,
    trailing: String,
    selected: Boolean = false,
    badgeGreen: Boolean = false,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        selected -> TvTokens.SurfaceContainerHighest
        focused -> TvTokens.SurfaceContainer
        else -> Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TvTokens.RadiusMd))
            .background(bg)
            .border(
                width = if (focused) 2.dp else if (selected) 1.dp else 0.dp,
                color = if (focused) TvTokens.FocusRing else if (selected) TvTokens.OutlineVariant else Color.Transparent,
                shape = RoundedCornerShape(TvTokens.RadiusMd)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected || focused) TvTokens.OnSurface else TvTokens.OnSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = trailing,
            fontFamily = TvTokens.MonoFamily,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (badgeGreen) TvTokens.Verified else TvTokens.Outline
        )
    }
}

@Composable
private fun TvStitchPrefCard(
    title: String,
    subtitle: String,
    value: String,
    modifier: Modifier = Modifier,
    valueGreen: Boolean = false,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(TvTokens.RadiusLg))
            .background(TvTokens.SurfaceContainer)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant,
                shape = RoundedCornerShape(TvTokens.RadiusLg)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface, maxLines = 1)
            Text(subtitle, fontSize = 12.5.sp, color = TvTokens.OnSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            text = value,
            fontFamily = TvTokens.MonoFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (valueGreen) TvTokens.Verified else TvTokens.Primary
        )
    }
}

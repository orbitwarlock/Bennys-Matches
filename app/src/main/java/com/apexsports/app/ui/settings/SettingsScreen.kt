package com.apexsports.app.ui.settings

import android.Manifest
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsBaseball
import androidx.compose.material.icons.rounded.SportsBasketball
import androidx.compose.material.icons.rounded.SportsFootball
import androidx.compose.material.icons.rounded.SportsGolf
import androidx.compose.material.icons.rounded.SportsHockey
import androidx.compose.material.icons.rounded.SportsMma
import androidx.compose.material.icons.rounded.SportsMotorsports
import androidx.compose.material.icons.rounded.SportsScore
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.SportsTennis
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexsports.app.ApexSportsApp
import com.apexsports.app.domain.model.AppThemeOption
import com.apexsports.app.domain.model.FavoriteTeam
import com.apexsports.app.domain.model.IptvSourceType
import com.apexsports.app.domain.model.League
import com.apexsports.app.domain.model.PlaylistProfile
import com.apexsports.app.domain.model.PreferredRegion
import com.apexsports.app.domain.model.RefreshInterval
import com.apexsports.app.domain.model.StreamFormat
import com.apexsports.app.domain.model.TeamInfo
import com.apexsports.app.ui.components.BennysBrandIcon
import com.apexsports.app.ui.components.eventCardBorderBrush
import com.apexsports.app.ui.components.eventCardSurfaceBackground
import com.apexsports.app.ui.components.TeamLogo
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.launch
import com.apexsports.app.ui.theme.ApexColors
import com.apexsports.app.ui.theme.ApexPalettes

private enum class SettingsCategory(
    val title: String,
    val icon: ImageVector
) {
    PLAYLISTS("Playlists & Guide", Icons.Rounded.LiveTv),
    LEAGUES("Leagues", Icons.Rounded.SportsScore),
    FAVORITES("Favorite Teams", Icons.Rounded.Star),
    PLAYBACK("Playback & Matching", Icons.Rounded.PlayCircleOutline),
    VPN("VPN (WireGuard)", Icons.Rounded.VpnKey),
    APPEARANCE("Themes & Spoilers", Icons.Rounded.Palette),
    INTEGRATIONS("APIs, Backup & TV", Icons.Rounded.CloudSync),
    SYSTEM("Storage, Logs & Updates", Icons.Rounded.Storage)
}

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val container = (context.applicationContext as ApexSportsApp).container
    val scope = rememberCoroutineScope()
    var activeCategory by remember { mutableStateOf<SettingsCategory?>(null) }
    var showVpnSheet by remember { mutableStateOf(false) }
    var showSoccerCatalog by remember { mutableStateOf(false) }
    val autoCheckStreamHealth by container.settingsRepository.autoCheckStreamHealth.collectAsStateWithLifecycle(true)
    var passwordVisible by remember { mutableStateOf(false) }
    val importProgress by container.iptvRepository.importProgress.collectAsStateWithLifecycle()
    var playlistPendingDelete by remember { mutableStateOf<PlaylistProfile?>(null) }

    // System back button/gesture returns to the Settings category hub instead of jumping to Scores!
    BackHandler(enabled = activeCategory != null) {
        activeCategory = null
    }

    val m3uFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val displayName = resolveDisplayName(context, uri)
            viewModel.importLocalM3u(uri, displayName)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ApexColors.TrueBlack),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header (Category Hub or Detail back header)
        item {
            if (activeCategory == null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BennysBrandIcon(size = 32.dp)
                        Text("Settings", style = MaterialTheme.typography.displayLarge)
                    }
                    Text(
                        text = "v${com.apexsports.app.BuildConfig.VERSION_NAME}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = ApexColors.TextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(ApexColors.CardSurface)
                            .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { activeCategory = null },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ApexColors.CardSurface)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to Settings",
                            tint = ApexColors.TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = activeCategory!!.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = ApexColors.TextPrimary
                    )
                }
            }
        }

        // Live playlist / EPG percentage progress bar (visible everywhere!)
        if (importProgress.isActive) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ApexColors.CardSurface)
                        .border(1.dp, ApexColors.AccentBlue.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = importProgress.label.ifBlank { "Updating…" },
                            style = MaterialTheme.typography.titleSmall,
                            color = ApexColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        importProgress.percent?.let { pct ->
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "$pct%",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = ApexColors.AccentBlue
                            )
                        }
                    }
                    val pct = importProgress.percent
                    if (pct != null) {
                        LinearProgressIndicator(
                            progress = { pct / 100f },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = ApexColors.SuccessGreen,
                            trackColor = ApexColors.SecondarySurface
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = ApexColors.AccentBlue,
                            trackColor = ApexColors.SecondarySurface
                        )
                    }
                    if (importProgress.detail.isNotBlank()) {
                        Text(
                            text = importProgress.detail,
                            style = MaterialTheme.typography.labelSmall,
                            color = ApexColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Status / Error Banner (visible everywhere)
        if (!state.statusMessage.isNullOrBlank() || !state.errorMessage.isNullOrBlank()) {
            item {
                val isError = !state.errorMessage.isNullOrBlank()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isError) ApexColors.LiveRedSoft else ApexColors.SuccessGreenSoft)
                        .border(
                            1.dp,
                            if (isError) ApexColors.LiveRed.copy(alpha = 0.4f)
                            else ApexColors.SuccessGreen.copy(alpha = 0.4f),
                            RoundedCornerShape(14.dp)
                        )
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = if (isError) ApexColors.LiveRed else ApexColors.SuccessGreen,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = state.errorMessage ?: state.statusMessage.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ApexColors.TextPrimary
                    )
                }
            }
        }

        // --- HUB VIEW (Status Banner + Grouped Gold-Icon Cards + Inline Theme Swatches!) ---
        if (activeCategory == null) {
            val enabledPlaylists = state.playlists.filter { it.isEnabled }
            val totalChannels = enabledPlaylists.sumOf { it.channelCount }
            val avgEpg = enabledPlaylists.map { it.epgCoveragePercent }.filter { it > 0 }.average().takeIf { !it.isNaN() }?.toInt() ?: 0
            val visibleLeagueCount = state.leagueOrder.count { it !in state.hiddenLeagues && it != League.SOCCER_ALL }

            item(key = "hub_playlist_banner") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ApexColors.CardSurface)
                        .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ApexColors.PrimaryCta.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.LiveTv, null, tint = ApexColors.PrimaryCta, modifier = Modifier.size(21.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (enabledPlaylists.isEmpty()) "No Playlists Connected"
                                else "${enabledPlaylists.size} Playlist${if (enabledPlaylists.size == 1) "" else "s"} Connected",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = ApexColors.TextPrimary
                            )
                            Text(
                                text = if (enabledPlaylists.isEmpty()) "Tap Playlists & Guide to add Xtream or M3U"
                                else "$totalChannels ch • EPG $avgEpg% • Smart Sync ON",
                                style = MaterialTheme.typography.labelSmall,
                                color = ApexColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (enabledPlaylists.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(ApexColors.PrimaryCta)
                                    .clickable {
                                        scope.launch {
                                            container.iptvRepository.syncAllEnabledPlaylists(state.preferredStreamFormat)
                                        }
                                    }
                                    .padding(horizontal = 13.dp, vertical = 7.dp)
                            ) {
                                Text("Sync Now", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = ApexColors.OnPrimaryCta)
                            }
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

            val summaries = mapOf(
                SettingsCategory.PLAYLISTS to if (state.playlists.isEmpty()) "Add Xtream Codes or M3U playlist"
                else "Xtream Codes, M3U URLs, EPG & auto-sync",
                SettingsCategory.LEAGUES to "$visibleLeagueCount enabled • Reorder & hide",
                SettingsCategory.FAVORITES to if (state.favoriteTeams.isEmpty()) "Browse & follow teams across leagues"
                else "${state.favoriteTeams.size} teams followed",
                SettingsCategory.PLAYBACK to "Failover ${if (state.autoFailoverEnabled) "${state.stallTimeoutSeconds}s" else "Off"} • ${state.preferredStreamFormat.label} • ${state.preferredRegion.label}",
                SettingsCategory.VPN to if (container.secureStorage.getWireGuardConfig().isBlank()) "Import WireGuard (.conf) file" else "Saved: ${container.secureStorage.getWireGuardConfigName().ifBlank { "wireguard.conf" }}",
                SettingsCategory.APPEARANCE to "${state.appTheme.label} theme • Spoiler protection",
                SettingsCategory.INTEGRATIONS to "ICKX • Boxerbook • TheSportsDB • TV",
                SettingsCategory.SYSTEM to "Cache sizes, logs & OTA updates"
            )

            items(SettingsCategory.entries, key = { it.name }) { category ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(ApexColors.CardSurface)
                        .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(16.dp))
                        .clickable {
                            if (category == SettingsCategory.VPN) showVpnSheet = true
                            else activeCategory = category
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(ApexColors.PrimaryCta.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = category.icon,
                                contentDescription = null,
                                tint = ApexColors.PrimaryCta,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = category.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = ApexColors.TextPrimary
                            )
                            Text(
                                text = summaries[category].orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = ApexColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = ApexColors.TextTertiary
                        )
                    }
                    // Inline quick theme & event card style switcher pills right inside Themes & Spoilers card!
                    if (category == SettingsCategory.APPEARANCE) {
                        val activeCardStyle by container.settingsRepository.eventCardStyle.collectAsStateWithLifecycle(
                            initialValue = com.apexsports.app.domain.model.EventCardStyle.DIAGONAL
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(com.apexsports.app.domain.model.EventCardStyle.entries, key = { "hubcs_${it.id}" }) { cs ->
                                val sel = cs == activeCardStyle
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .eventCardSurfaceBackground(
                                            style = cs,
                                            awayTint = Color(0xFF552583),
                                            homeTint = Color(0xFF007A33),
                                            cardSurface = ApexColors.SecondarySurface
                                        )
                                        .border(
                                            width = if (sel) 2.dp else 1.dp,
                                            color = if (sel) Color.White else Color.White.copy(alpha = 0.22f),
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable {
                                            scope.launch { container.settingsRepository.setEventCardStyle(cs) }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = cs.label.substringBefore(" "),
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(AppThemeOption.entries, key = { "hubth_${it.id}" }) { opt ->
                                val pal = ApexPalettes.forOption(opt)
                                val sel = opt == state.appTheme
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.clickable { viewModel.setAppTheme(opt) }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(60.dp)
                                            .height(22.dp)
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(pal.background)
                                            .border(
                                                width = if (sel) 2.dp else 1.dp,
                                                color = if (sel) ApexColors.PrimaryCta else ApexColors.HairlineBorder,
                                                shape = RoundedCornerShape(11.dp)
                                            )
                                    )
                                    Text(
                                        text = opt.label.substringBefore(" "),
                                        fontSize = 9.5.sp,
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                        color = if (sel) ApexColors.PrimaryCta else ApexColors.TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(ApexColors.CardSurface)
                        .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Info, null, tint = ApexColors.TextSecondary, modifier = Modifier.size(18.dp).padding(top = 2.dp))
                    Text(
                        text = "No streams or IPTV playlists are pre-loaded. Connect your own authorized Xtream Codes or M3U source under Playlists & Guide.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ApexColors.TextSecondary
                    )
                }
            }
        } else {
            // --- CATEGORY DETAIL VIEWS ---
            when (activeCategory!!) {
                SettingsCategory.PLAYLISTS -> {
                    if (state.playlists.isNotEmpty()) {
                        item {
                            SettingsCard(title = "CONNECTED PLAYLISTS (${state.playlists.size})") {
                                state.playlists.forEachIndexed { index, playlist ->
                                    PlaylistRowCard(
                                        profile = playlist,
                                        isBusy = state.isSubmitting,
                                        canMoveUp = index > 0,
                                        canMoveDown = index < state.playlists.lastIndex,
                                        onMoveUp = { viewModel.movePlaylistUp(playlist.id) },
                                        onMoveDown = { viewModel.movePlaylistDown(playlist.id) },
                                        onToggleEnabled = { viewModel.togglePlaylistEnabled(playlist.id) },
                                        onSync = { viewModel.syncPlaylist(playlist.id) },
                                        onRemove = { playlistPendingDelete = playlist }
                                    )
                                    if (index < state.playlists.lastIndex) {
                                        HorizontalDivider(thickness = 0.5.dp, color = ApexColors.HairlineBorder)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        SettingsCard(
                            title = if (state.playlists.isEmpty()) "CONNECT IPTV SOURCE" else "ADD ANOTHER PLAYLIST"
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ApexColors.TrueBlack)
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                LoginTab.entries.forEach { tab ->
                                    val selected = tab == state.selectedTab
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(if (selected) ApexColors.SecondarySurface else ApexColors.TrueBlack)
                                            .clickable { viewModel.selectTab(tab) }
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = tab.label,
                                            fontSize = 13.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) ApexColors.TextPrimary else ApexColors.TextSecondary
                                        )
                                    }
                                }
                            }

                            ApexTextField(
                                value = state.playlistName,
                                onValueChange = viewModel::updatePlaylistName,
                                label = "Playlist Name (Optional)",
                                placeholder = "e.g., Main Sports, Backup Feed"
                            )

                            when (state.selectedTab) {
                                LoginTab.XTREAM -> {
                                    ApexTextField(state.serverUrl, viewModel::updateServerUrl, "Server URL", "http://provider.example.com:8080", KeyboardType.Uri)
                                    ApexTextField(state.username, viewModel::updateUsername, "Username", "Enter username")
                                    OutlinedTextField(
                                        value = state.password,
                                        onValueChange = viewModel::updatePassword,
                                        label = { Text("Password") },
                                        placeholder = { Text("Enter password", color = ApexColors.TextTertiary) },
                                        singleLine = true,
                                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                        trailingIcon = {
                                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                                Icon(
                                                    if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                    "Toggle password",
                                                    tint = ApexColors.TextSecondary
                                                )
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = apexFieldColors(),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        onClick = viewModel::addXtreamPlaylist,
                                        enabled = !state.isSubmitting,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ApexColors.TextPrimary,
                                            contentColor = ApexColors.TrueBlack,
                                            disabledContainerColor = ApexColors.TertiarySurface
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().height(48.dp)
                                    ) {
                                        if (state.isSubmitting) {
                                            CircularProgressIndicator(color = ApexColors.TrueBlack, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                        } else {
                                            Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Add Xtream Playlist", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                LoginTab.M3U -> {
                                    ApexTextField(state.m3uUrl, viewModel::updateM3uUrl, "M3U / M3U8 Playlist URL", "https://example.com/playlist.m3u8", KeyboardType.Uri)
                                    ApexTextField(state.m3uEpgUrl, viewModel::updateM3uEpgUrl, "Playlist Guide / EPG URL (Optional)", "https://example.com/epg.xml.gz", KeyboardType.Uri)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(
                                            onClick = viewModel::addM3uUrlPlaylist,
                                            enabled = !state.isSubmitting,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = ApexColors.TextPrimary,
                                                contentColor = ApexColors.TrueBlack,
                                                disabledContainerColor = ApexColors.TertiarySurface
                                            ),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f).height(48.dp)
                                        ) {
                                            if (state.isSubmitting) {
                                                CircularProgressIndicator(color = ApexColors.TrueBlack, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                            } else {
                                                Text("Add URL", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                m3uFileLauncher.launch(arrayOf("audio/x-mpegurl", "application/vnd.apple.mpegurl", "text/plain", "*/*"))
                                            },
                                            enabled = !state.isSubmitting,
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, ApexColors.TertiarySurface),
                                            modifier = Modifier.weight(1f).height(48.dp)
                                        ) {
                                            Icon(Icons.Rounded.FolderOpen, null, tint = ApexColors.TextPrimary, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Local .m3u", color = ApexColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item { AdvancedSettingsSections(container, AdvancedSectionGroup.DISCOVERY) }
                }

                SettingsCategory.LEAGUES -> {
                    item {
                        OutlinedButton(
                            onClick = { showSoccerCatalog = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Browse Full ESPN Soccer Catalog")
                        }
                    }

                    item {
                        SettingsCard(
                            title = "LEAGUES & ORDER",
                            trailingAction = {
                                Text(
                                    text = "Reset",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ApexColors.AccentBlue,
                                    modifier = Modifier.clickable { viewModel.resetLeagues() }
                                )
                            }
                        ) {
                            val selectableLeagues = remember(state.leagueOrder) {
                                state.leagueOrder.filter { it != League.SOCCER_ALL }
                            }
                            selectableLeagues.forEachIndexed { index, league ->
                                val isVisible = league !in state.hiddenLeagues
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    LeagueLogoIcon(league = league, size = 28.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = league.label,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isVisible) ApexColors.TextPrimary else ApexColors.TextTertiary
                                        )
                                        Text(league.fullName, style = MaterialTheme.typography.labelSmall, color = ApexColors.TextSecondary)
                                    }
                                    IconButton(onClick = { viewModel.moveLeagueUp(league) }, enabled = index > 0, modifier = Modifier.size(34.dp)) {
                                        Icon(Icons.Rounded.ArrowUpward, "Move up", tint = if (index > 0) ApexColors.TextPrimary else ApexColors.TextTertiary.copy(alpha = 0.35f), modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { viewModel.moveLeagueDown(league) }, enabled = index < selectableLeagues.lastIndex, modifier = Modifier.size(34.dp)) {
                                        Icon(Icons.Rounded.ArrowDownward, "Move down", tint = if (index < selectableLeagues.lastIndex) ApexColors.TextPrimary else ApexColors.TextTertiary.copy(alpha = 0.35f), modifier = Modifier.size(18.dp))
                                    }
                                    Switch(
                                        checked = isVisible,
                                        onCheckedChange = { viewModel.toggleLeagueVisibility(league) },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = ApexColors.TrueBlack,
                                            checkedTrackColor = ApexColors.TextPrimary,
                                            uncheckedThumbColor = ApexColors.TextSecondary,
                                            uncheckedTrackColor = ApexColors.SecondarySurface
                                        )
                                    )
                                }
                                if (index < selectableLeagues.lastIndex) {
                                    HorizontalDivider(thickness = 0.5.dp, color = ApexColors.HairlineBorder)
                                }
                            }
                        }
                    }
                }

                SettingsCategory.FAVORITES -> {
                    if (state.favoriteTeams.isNotEmpty()) {
                        item {
                            SettingsCard(title = "FOLLOWING (${state.favoriteTeams.size})") {
                                state.favoriteTeams.forEachIndexed { index, fav ->
                                    FavoriteTeamRow(team = fav, onRemove = { viewModel.removeFavoriteTeam(fav.key) })
                                    if (index < state.favoriteTeams.lastIndex) {
                                        HorizontalDivider(thickness = 0.5.dp, color = ApexColors.HairlineBorder)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        AddFavoriteTeamsCard(
                            espnRepository = container.espnRepository,
                            followedKeys = state.favoriteTeams.map { it.key }.toSet(),
                            onToggleTeam = { fav ->
                                scope.launch { container.settingsRepository.toggleFavoriteTeam(fav) }
                            }
                        )
                    }
                }

                SettingsCategory.PLAYBACK -> {
                    item {
                        SettingsCard(title = "PLAYBACK & FAILOVER") {
                            ToggleRow(
                                title = "Auto Failover",
                                subtitle = "Switch to the next backup channel if a stream freezes or fails.",
                                checked = state.autoFailoverEnabled,
                                onCheckedChange = viewModel::setAutoFailoverEnabled
                            )
                            if (state.autoFailoverEnabled) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Stall Timeout", style = MaterialTheme.typography.labelLarge, color = ApexColors.TextPrimary)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(6, 12, 20, 30).forEach { seconds ->
                                            SegmentedChoiceChip("${seconds}s", state.stallTimeoutSeconds == seconds, { viewModel.setStallTimeoutSeconds(seconds) }, Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = ApexColors.HairlineBorder)
                            ToggleRow(
                                title = "Auto-Check Stream Signal",
                                subtitle = "Probe matched channels on the Watch sheet (On Air vs No Signal). Caps at 2 checks at once.",
                                checked = autoCheckStreamHealth,
                                onCheckedChange = { enabled ->
                                    scope.launch { container.settingsRepository.setAutoCheckStreamHealth(enabled) }
                                }
                            )
                            HorizontalDivider(thickness = 0.5.dp, color = ApexColors.HairlineBorder)
                            ToggleRow(
                                title = "Background Play",
                                subtitle = "Keep live audio playing when leaving the player.",
                                checked = state.backgroundPlayEnabled,
                                onCheckedChange = { enabled ->
                                    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                    viewModel.setBackgroundPlayEnabled(enabled)
                                }
                            )
                            HorizontalDivider(thickness = 0.5.dp, color = ApexColors.HairlineBorder)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Live Score Refresh", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = ApexColors.TextPrimary)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    RefreshInterval.entries.forEach { interval ->
                                        SegmentedChoiceChip(interval.label, interval == state.refreshInterval, { viewModel.setRefreshInterval(interval) }, Modifier.weight(1f))
                                    }
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Stream Format", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = ApexColors.TextPrimary)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    StreamFormat.entries.forEach { format ->
                                        SegmentedChoiceChip(format.label, format == state.preferredStreamFormat, { viewModel.setPreferredStreamFormat(format) }, Modifier.weight(1f))
                                    }
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Preferred Broadcast Region", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = ApexColors.TextPrimary)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    PreferredRegion.entries.forEach { region ->
                                        SegmentedChoiceChip(region.label, region == state.preferredRegion, { viewModel.setPreferredRegion(region) }, Modifier.weight(1f))
                                    }
                                }
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = ApexColors.HairlineBorder)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Channel Learning & Health", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = ApexColors.TextPrimary)
                                    Text("${state.pinnedChannelCount} pinned • ${state.trackedHealthCount} health scores", style = MaterialTheme.typography.labelSmall, color = ApexColors.TextSecondary)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = viewModel::clearPinnedChannels, enabled = state.pinnedChannelCount > 0, shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 10.dp), modifier = Modifier.height(34.dp)) {
                                        Text("Unpin", fontSize = 11.sp)
                                    }
                                    OutlinedButton(onClick = viewModel::clearHealthScores, enabled = state.trackedHealthCount > 0, shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 10.dp), modifier = Modifier.height(34.dp)) {
                                        Text("Reset", fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.VPN -> Unit

                SettingsCategory.APPEARANCE -> {
                    item {
                        SettingsCard(title = "APP THEME") {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                items(AppThemeOption.entries, key = { it.id }) { option ->
                                    val palette = ApexPalettes.forOption(option)
                                    val selected = option == state.appTheme
                                    Column(
                                        modifier = Modifier
                                            .width(112.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(palette.cardSurface)
                                            .border(if (selected) 2.dp else 1.dp, if (selected) ApexColors.TextPrimary else ApexColors.HairlineBorder, RoundedCornerShape(12.dp))
                                            .clickable { viewModel.setAppTheme(option) }
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Box(Modifier.size(16.dp).clip(CircleShape).background(palette.background).border(1.dp, palette.textSecondary.copy(alpha = 0.4f), CircleShape))
                                            Box(Modifier.size(12.dp).clip(CircleShape).background(palette.swatchPreview).border(0.5.dp, Color.Gray.copy(alpha = 0.4f), CircleShape))
                                        }
                                        Text(option.label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                                        Text(option.subtitle, fontSize = 10.sp, color = palette.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                    item {
                        val currentCardStyle by container.settingsRepository.eventCardStyle.collectAsStateWithLifecycle(
                            initialValue = com.apexsports.app.domain.model.EventCardStyle.DIAGONAL
                        )
                        val previewAway = Color(0xFF552583)
                        val previewHome = Color(0xFF007A33)
                        SettingsCard(title = "EVENT CARD STYLE") {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                items(com.apexsports.app.domain.model.EventCardStyle.entries, key = { "cs_${it.id}" }) { style ->
                                    val selected = style == currentCardStyle
                                    Column(
                                        modifier = Modifier
                                            .width(132.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(ApexColors.CardSurface)
                                            .border(
                                                if (selected) 2.dp else 1.dp,
                                                if (selected) ApexColors.TextPrimary else ApexColors.HairlineBorder,
                                                RoundedCornerShape(12.dp)
                                            )
                                            .clickable {
                                                scope.launch { container.settingsRepository.setEventCardStyle(style) }
                                            }
                                            .padding(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(40.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .eventCardSurfaceBackground(
                                                    style = style,
                                                    awayTint = previewAway,
                                                    homeTint = previewHome,
                                                    cardSurface = ApexColors.SecondarySurface
                                                )
                                                .border(
                                                    width = if (style == com.apexsports.app.domain.model.EventCardStyle.GLOW_FRAME) 1.5.dp else 0.75.dp,
                                                    brush = eventCardBorderBrush(
                                                        style = style,
                                                        awayTint = previewAway,
                                                        homeTint = previewHome,
                                                        isLive = false,
                                                        isFocused = false,
                                                        defaultBorder = Color.White.copy(alpha = 0.2f)
                                                    ),
                                                    shape = RoundedCornerShape(8.dp)
                                                )
                                                .padding(horizontal = 8.dp),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            Text("LAL  108 – 104  BOS", fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                                        }
                                        Text(style.label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ApexColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(style.subtitle, fontSize = 9.5.sp, color = ApexColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                    item {
                        val groupScoresByStatus by container.settingsRepository.groupScoresByStatus.collectAsStateWithLifecycle(initialValue = true)
                        SettingsCard(title = "SCORES LAYOUT") {
                            ToggleRow(
                                title = "Group by Status",
                                subtitle = "Show Following, Live Now, Upcoming, and collapsible Final sections instead of one flat list.",
                                checked = groupScoresByStatus,
                                onCheckedChange = { enabled ->
                                    scope.launch { container.settingsRepository.setGroupScoresByStatus(enabled) }
                                }
                            )
                        }
                    }
                    item { AdvancedSettingsSections(container, AdvancedSectionGroup.SPOILERS) }
                }

                SettingsCategory.INTEGRATIONS -> {
                    item { AdvancedSettingsSections(container, AdvancedSectionGroup.INTEGRATIONS) }
                }

                SettingsCategory.SYSTEM -> {
                    item { AdvancedSettingsSections(container, AdvancedSectionGroup.SYSTEM) }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showSoccerCatalog) {
        com.apexsports.app.ui.components.SoccerCatalogSheet(
            espnRepository = container.espnRepository,
            hiddenLeagues = state.hiddenLeagues,
            onToggleBuiltInLeague = viewModel::toggleLeagueVisibility,
            onDismiss = { showSoccerCatalog = false }
        )
    }

    playlistPendingDelete?.let { pl ->
        AlertDialog(
            onDismissRequest = { playlistPendingDelete = null },
            containerColor = ApexColors.CardSurface,
            titleContentColor = ApexColors.TextPrimary,
            textContentColor = ApexColors.TextSecondary,
            title = { Text("Delete \"${pl.name}\"?", fontWeight = FontWeight.Bold) },
            text = {
                Text("This removes its ${pl.channelCount} channels and guide data from Benny's Matches. You can re-add it anytime.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.removePlaylist(pl.id)
                        playlistPendingDelete = null
                    }
                ) {
                    Text("Delete", color = ApexColors.LiveRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { playlistPendingDelete = null }) {
                    Text("Cancel", color = ApexColors.TextPrimary)
                }
            }
        )
    }

    if (showVpnSheet) {
        VpnSettingsSheet(
            secureStorage = container.secureStorage,
            onDismiss = { showVpnSheet = false }
        )
    }
}

@Composable
private fun AddFavoriteTeamsCard(
    espnRepository: com.apexsports.app.data.repository.EspnRepository,
    followedKeys: Set<String>,
    onToggleTeam: (FavoriteTeam) -> Unit
) {
    val browseableLeagues = remember {
        listOf(
            League.NFL, League.NBA, League.MLB, League.NHL,
            League.EPL, League.LALIGA, League.LIGAMX, League.MLS,
            League.EFL_CHAMP, League.UCL, League.BUNDESLIGA,
            League.SERIEA, League.LIGUE1, League.NCAAF, League.NCAAM, League.NCAAW, League.WNBA
        )
    }
    var selectedLeague by remember { mutableStateOf(League.NFL) }
    var searchQuery by remember { mutableStateOf("") }
    var teams by remember { mutableStateOf<List<TeamInfo>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(selectedLeague) {
        isLoading = true
        teams = espnRepository.fetchTeamsForLeague(selectedLeague)
        isLoading = false
    }

    val filteredTeams = remember(teams, searchQuery) {
        if (searchQuery.isBlank()) teams
        else {
            val q = searchQuery.trim().lowercase()
            teams.filter {
                it.displayName.lowercase().contains(q) ||
                    it.shortDisplayName.lowercase().contains(q) ||
                    it.abbreviation.lowercase().contains(q)
            }
        }
    }

    SettingsCard(title = "ADD FAVORITE TEAMS") {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(browseableLeagues, key = { it.id }) { lg ->
                val sel = lg == selectedLeague
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (sel) ApexColors.TextPrimary else ApexColors.TrueBlack)
                        .border(1.dp, if (sel) ApexColors.TextPrimary else ApexColors.HairlineBorder, RoundedCornerShape(18.dp))
                        .clickable {
                            selectedLeague = lg
                            searchQuery = ""
                        }
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LeagueLogoIcon(league = lg, size = 18.dp)
                    Text(
                        text = lg.label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (sel) ApexColors.TrueBlack else ApexColors.TextSecondary
                    )
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search ${selectedLeague.label} teams…", color = ApexColors.TextTertiary, fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = ApexColors.TextSecondary, modifier = Modifier.size(18.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ApexColors.TextPrimary,
                unfocusedBorderColor = ApexColors.TertiarySurface,
                focusedTextColor = ApexColors.TextPrimary,
                unfocusedTextColor = ApexColors.TextPrimary,
                focusedContainerColor = ApexColors.TrueBlack,
                unfocusedContainerColor = ApexColors.TrueBlack
            ),
            modifier = Modifier.fillMaxWidth()
        )

        if (isLoading) {
            Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ApexColors.TextPrimary, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
            }
        } else if (filteredTeams.isEmpty()) {
            Text(
                text = if (searchQuery.isBlank()) "No teams loaded for ${selectedLeague.label}. Check connection and try again."
                else "No teams matched \"$searchQuery\".",
                style = MaterialTheme.typography.bodyMedium,
                color = ApexColors.TextSecondary,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                filteredTeams.forEachIndexed { idx, team ->
                    val key = team.favoriteKey(selectedLeague)
                    val isFollowed = key in followedKeys
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TeamLogo(
                            logoUrl = team.logoUrl,
                            abbreviation = team.abbreviation,
                            teamColorHex = team.colorHex,
                            size = 30.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = team.displayName,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ApexColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${selectedLeague.label} • ${team.abbreviation}",
                                fontSize = 11.sp,
                                color = ApexColors.TextSecondary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (isFollowed) ApexColors.WarningAmber.copy(alpha = 0.2f)
                                    else ApexColors.SecondarySurface
                                )
                                .border(
                                    1.dp,
                                    if (isFollowed) ApexColors.WarningAmber else ApexColors.HairlineBorder,
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable { onToggleTeam(team.toFavoriteTeam(selectedLeague)) }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = null,
                                    tint = if (isFollowed) ApexColors.WarningAmber else ApexColors.TextSecondary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (isFollowed) "Following" else "Follow",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isFollowed) ApexColors.WarningAmber else ApexColors.TextPrimary
                                )
                            }
                        }
                    }
                    if (idx < filteredTeams.lastIndex) {
                        HorizontalDivider(thickness = 0.5.dp, color = ApexColors.HairlineBorder)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    trailingAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ApexColors.CardSurface)
            .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = ApexColors.TextSecondary)
            trailingAction?.invoke()
        }
        content()
    }
}

@Composable
private fun PlaylistRowCard(
    profile: PlaylistProfile,
    isBusy: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggleEnabled: () -> Unit,
    onSync: () -> Unit,
    onRemove: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(profile.name, style = MaterialTheme.typography.titleMedium, color = ApexColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = when (profile.sourceType) {
                            IptvSourceType.XTREAM -> "XTREAM"
                            IptvSourceType.M3U_URL -> "M3U"
                            IptvSourceType.M3U_FILE -> "FILE"
                            IptvSourceType.NONE -> ""
                        },
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (profile.isEnabled) ApexColors.SuccessGreen else ApexColors.TextTertiary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (profile.isEnabled) ApexColors.SuccessGreenSoft else ApexColors.SecondarySurface)
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
                val meta = buildList {
                    add("${profile.channelCount} ch")
                    add("${profile.categoryCount} grp")
                    if (profile.epgCoveragePercent > 0) add("EPG ${profile.epgCoveragePercent}%")
                    profile.expiresAt?.let { add("Exp $it") }
                }.joinToString(" • ")
                Text(meta, style = MaterialTheme.typography.labelSmall, color = ApexColors.TextSecondary)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (canMoveUp || canMoveDown) {
                    IconButton(onClick = onMoveUp, enabled = canMoveUp, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.ArrowUpward, "Higher priority", tint = if (canMoveUp) ApexColors.TextPrimary else ApexColors.TextTertiary.copy(alpha = 0.35f), modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onMoveDown, enabled = canMoveDown, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.ArrowDownward, "Lower priority", tint = if (canMoveDown) ApexColors.TextPrimary else ApexColors.TextTertiary.copy(alpha = 0.35f), modifier = Modifier.size(16.dp))
                    }
                }
                Switch(
                    checked = profile.isEnabled,
                    onCheckedChange = { onToggleEnabled() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ApexColors.TrueBlack,
                        checkedTrackColor = ApexColors.SuccessGreen,
                        uncheckedThumbColor = ApexColors.TextSecondary,
                        uncheckedTrackColor = ApexColors.SecondarySurface
                    )
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (profile.sourceType != IptvSourceType.M3U_FILE) {
                OutlinedButton(onClick = onSync, enabled = !isBusy, shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 10.dp), modifier = Modifier.height(34.dp)) {
                    Icon(Icons.Rounded.Refresh, null, tint = ApexColors.TextPrimary, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Sync", fontSize = 12.sp)
                }
            }
            OutlinedButton(
                onClick = onRemove,
                enabled = !isBusy,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
                border = BorderStroke(1.dp, ApexColors.LiveRed.copy(alpha = 0.45f)),
                modifier = Modifier.height(34.dp)
            ) {
                Icon(Icons.Rounded.DeleteOutline, null, tint = ApexColors.LiveRed, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Remove", fontSize = 12.sp, color = ApexColors.LiveRed)
            }
        }
    }
}

@Composable
private fun LeagueLogoIcon(
    league: League,
    size: androidx.compose.ui.unit.Dp
) {
    val context = LocalContext.current
    val logoUrl = league.cdnLogoUrl
    var failed by remember(logoUrl) { mutableStateOf(false) }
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
    if (logoUrl.isNullOrBlank() || failed) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(ApexColors.SecondarySurface),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = fallbackIcon,
                contentDescription = league.label,
                tint = ApexColors.TextPrimary,
                modifier = Modifier.size(size * 0.65f)
            )
        }
    } else {
        val request = remember(logoUrl, context) {
            ImageRequest.Builder(context)
                .data(logoUrl)
                .size(64)
                .crossfade(false)
                .build()
        }
        AsyncImage(
            model = request,
            contentDescription = league.label,
            modifier = Modifier.size(size),
            onError = { failed = true }
        )
    }
}

@Composable
private fun FavoriteTeamRow(team: FavoriteTeam, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TeamLogo(team.logoUrl, team.abbreviation, team.colorHex, size = 32.dp)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(team.displayName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = ApexColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(League.fromId(team.leagueId)?.fullName ?: team.leagueId.uppercase(), style = MaterialTheme.typography.labelSmall, color = ApexColors.TextSecondary)
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Rounded.Close, "Remove favorite", tint = ApexColors.TextSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = ApexColors.TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = ApexColors.TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ApexColors.TrueBlack,
                checkedTrackColor = ApexColors.TextPrimary,
                uncheckedThumbColor = ApexColors.TextSecondary,
                uncheckedTrackColor = ApexColors.SecondarySurface
            )
        )
    }
}

@Composable
private fun SegmentedChoiceChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) ApexColors.TextPrimary else ApexColors.TrueBlack)
            .border(1.dp, if (selected) ApexColors.TextPrimary else ApexColors.HairlineBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (selected) ApexColors.TrueBlack else ApexColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ApexTextField(value: String, onValueChange: (String) -> Unit, label: String, placeholder: String, keyboardType: KeyboardType = KeyboardType.Text) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(placeholder, color = ApexColors.TextTertiary) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(12.dp),
        colors = apexFieldColors(),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun apexFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = ApexColors.TextPrimary,
    unfocusedBorderColor = ApexColors.HairlineBorder,
    focusedContainerColor = ApexColors.TrueBlack,
    unfocusedContainerColor = ApexColors.TrueBlack,
    focusedLabelColor = ApexColors.TextPrimary,
    unfocusedLabelColor = ApexColors.TextSecondary,
    cursorColor = ApexColors.TextPrimary
)

private fun resolveDisplayName(context: Context, uri: Uri): String {
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (nameIndex >= 0 && cursor.moveToFirst()) cursor.getString(nameIndex)?.let { return it }
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "playlist.m3u"
}

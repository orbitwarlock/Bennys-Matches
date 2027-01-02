package com.apexsports.app.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexsports.app.BuildConfig
import com.apexsports.app.core.TvWebServer
import com.apexsports.app.domain.model.AppThemeOption
import com.apexsports.app.domain.model.FavoriteTeam
import com.apexsports.app.data.repository.ImportProgress
import com.apexsports.app.domain.model.PlaylistProfile
import com.apexsports.app.domain.model.League
import com.apexsports.app.domain.model.PreferredRegion
import com.apexsports.app.domain.model.SpoilerSettings
import com.apexsports.app.domain.model.StreamFormat
import com.apexsports.app.ui.theme.ApexPalettes
import com.apexsports.app.ui.theme.TabularTextStyles
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal enum class ScoreBoxSettingsPane(val label: String, val icon: ImageVector) {
    FOLLOWING("Following", Icons.Rounded.FavoriteBorder),
    PROVIDERS("Providers", Icons.Rounded.Apps),
    DISPLAY("Display", Icons.Rounded.Palette),
    PLAYBACK("Playback", Icons.Rounded.PlayArrow),
    SYSTEM("System", Icons.Rounded.Storage),
    PHONE_SETUP("Phone setup", Icons.Rounded.QrCode2),
    APIS("APIs", Icons.Rounded.Sync),
    ABOUT("About", Icons.Rounded.Info)
}

/**
 * Exact ScoreBoxTV 3-pane Settings Hub matching Video 1 (00:02 – 00:07):
 * - Left Settings sub-menu (white pill = focused, purple pill = selected while browsing right pane!)
 * - Strict D-pad focus locking so Down/Up move cleanly through every category and NEVER leak to the slim rail!
 * - Right pane switches live across Following, Providers, Display, Playback, System, Phone setup, APIs & About
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun TvScoreBoxSettingsHub(
    playlists: List<PlaylistProfile>,
    importProgress: ImportProgress,
    favorites: List<FavoriteTeam>,
    followedLeagues: List<League>,
    theme: AppThemeOption,
    streamFormat: StreamFormat,
    autoFailover: Boolean,
    stallTimeout: Int,
    region: PreferredRegion,
    spoilers: SpoilerSettings,
    tvWebServer: TvWebServer,
    initialPane: ScoreBoxSettingsPane = ScoreBoxSettingsPane.FOLLOWING,
    initialFocusRequester: FocusRequester = remember { FocusRequester() },
    statusBanner: String? = null,
    onPaneChanged: (ScoreBoxSettingsPane) -> Unit = {},
    onRefreshPlaylists: () -> Unit,
    onToggleSpoilers: () -> Unit,
    onSelectTheme: (AppThemeOption) -> Unit,
    onCheckUpdates: () -> Unit,
    onClearCaches: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenAddPlaylist: () -> Unit,
    onOpenLeagues: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenPlayerSettings: () -> Unit,
    onOpenScoresSettings: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenApis: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenWebRemote: () -> Unit
) {
    val context = LocalContext.current
    var activePane by remember { mutableStateOf(initialPane) }
    val followedNetIds = remember { TvPrefs.getFollowedNetworks(context) }
    val enabledPlaylists = remember(playlists) { playlists.filter { it.isEnabled } }
    val totalChannels = remember(enabledPlaylists) { enabledPlaylists.sumOf { it.channelCount } }
    val clockLabel = remember { Instant.now().atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a")) }

    val panes = ScoreBoxSettingsPane.entries
    val paneRequesters = remember { panes.associateWith { FocusRequester() } }
    val rightPaneListState = rememberLazyListState()
    val rightPaneFirstFocus = remember { FocusRequester() }
    var rightPaneFocusTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        withFrameNanos { }
        runCatching { paneRequesters[activePane]?.requestFocus() }
    }

    // Move focus into the right pane ONLY after Compose finishes mounting the new pane's items!
    // (Calling requestFocus() synchronously inside onClick focused the unmounting pane and dropped the cursor.)
    LaunchedEffect(rightPaneFocusTick) {
        if (rightPaneFocusTick > 0) {
            rightPaneListState.scrollToItem(0)
            withFrameNanos { }
            withFrameNanos { }
            runCatching { rightPaneFirstFocus.requestFocus() }
        }
    }

    Row(modifier = Modifier.fillMaxSize().background(TvTokens.Background)) {
        // LEFT: Settings Sub-Menu (~23% width) with strict focus lock so Down/Up never escape to the slim rail!
        Column(
            modifier = Modifier
                .width(214.dp)
                .fillMaxHeight()
                .background(TvTokens.SurfaceContainerLowest)
                .focusGroup()
                .padding(horizontal = 14.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = "Settings",
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                color = TvTokens.OnSurface,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            )
            panes.forEachIndexed { idx, pane ->
                var focused by remember { mutableStateOf(false) }
                val isSelected = activePane == pane
                val bg = when {
                    focused -> TvTokens.FocusRing
                    isSelected -> TvTokens.PrimaryContainer
                    else -> Color.Transparent
                }
                val fg = when {
                    focused -> TvTokens.FocusRingText
                    isSelected -> TvTokens.OnPrimaryContainer
                    else -> TvTokens.OnSurfaceVariant
                }
                val prevReq = panes.getOrNull(idx - 1)?.let { paneRequesters[it] }
                val nextReq = panes.getOrNull(idx + 1)?.let { paneRequesters[it] }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .tvFocusScale(focused, 1.03f)
                        .clip(RoundedCornerShape(TvTokens.RadiusMd))
                        .background(bg)
                        .border(
                            width = if (focused) 2.5.dp else 0.dp,
                            color = if (focused) TvTokens.FocusRing else Color.Transparent,
                            shape = RoundedCornerShape(TvTokens.RadiusMd)
                        )
                        .focusRequester(paneRequesters.getValue(pane))
                        .then(if (pane == activePane) Modifier.focusRequester(initialFocusRequester) else Modifier)
                        .focusProperties {
                            up = prevReq ?: FocusRequester.Cancel
                            down = nextReq ?: FocusRequester.Cancel
                            right = rightPaneFirstFocus
                        }
                        .tvFocusableClick(
                            onClick = {
                                activePane = pane
                                onPaneChanged(pane)
                                rightPaneFocusTick++
                            },
                            onFocusedChange = { focused = it }
                            // Only OK changes panes; passing over an item cannot rebuild content.
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(pane.icon, pane.label, tint = fg, modifier = Modifier.size(18.dp))
                    Text(
                        text = pane.label,
                        fontSize = 14.sp,
                        fontWeight = if (isSelected || focused) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = fg
                    )
                }
            }
        }

        // Hairline divider
        Box(Modifier.width(1.dp).fillMaxHeight().background(TvTokens.OutlineVariant.copy(alpha = 0.5f)))

        // RIGHT: Dynamic Settings Pane Content (Left returns cleanly to the active Settings category!)
        val activeLeftReq = paneRequesters.getValue(activePane)
        LazyColumn(
            state = rightPaneListState,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(TvTokens.Background)
                .focusGroup()
                .focusProperties { left = activeLeftReq },
            contentPadding = PaddingValues(horizontal = 30.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Pane Header + Clock
            item(key = "pane_hdr") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(activePane.label, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                        Text(
                            text = when (activePane) {
                                ScoreBoxSettingsPane.FOLLOWING -> "What shows up on Home\n${followedLeagues.size} leagues · ${favorites.size} teams · ${followedNetIds.size} networks"
                                ScoreBoxSettingsPane.PROVIDERS -> "Where channels come from\n%,d channels".format(totalChannels)
                                ScoreBoxSettingsPane.DISPLAY -> "Theme, colors and event card style"
                                ScoreBoxSettingsPane.PLAYBACK -> "Stream engine, failover & region"
                                ScoreBoxSettingsPane.SYSTEM -> "Backup · updates · reset"
                                ScoreBoxSettingsPane.PHONE_SETUP -> "Scan a QR code from your phone"
                                ScoreBoxSettingsPane.APIS -> "ICKX, Boxerbook & TheSportsDB"
                                ScoreBoxSettingsPane.ABOUT -> "Benny's Matches TV"
                            },
                            fontSize = 12.5.sp,
                            color = TvTokens.OnSurfaceVariant
                        )
                    }
                    Text(clockLabel, style = TabularTextStyles.clock, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TvTokens.OnSurface)
                }
            }

            if (importProgress.isActive) {
                item(key = "pane_sync_prog") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(TvTokens.RadiusLg))
                            .background(TvTokens.SurfaceContainer)
                            .border(1.dp, TvTokens.Primary, RoundedCornerShape(TvTokens.RadiusLg))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(importProgress.label.ifBlank { "Refreshing playlists…" }, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                            importProgress.percent?.let { Text("$it%", fontFamily = TvTokens.MonoFamily, fontSize = 12.sp, color = TvTokens.Primary) }
                        }
                        LinearProgressIndicator(
                            progress = { (importProgress.percent ?: 50) / 100f },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(TvTokens.RadiusFull)),
                            color = TvTokens.PrimaryContainer,
                            trackColor = TvTokens.SurfaceContainerHighest
                        )
                    }
                }
            }

            if (!statusBanner.isNullOrBlank()) {
                item(key = "pane_status_banner") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(TvTokens.RadiusMd))
                            .background(TvTokens.SurfaceContainer)
                            .border(1.dp, TvTokens.Verified.copy(alpha = 0.7f), RoundedCornerShape(TvTokens.RadiusMd))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(statusBanner, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = TvTokens.OnSurface)
                    }
                }
            }

            when (activePane) {
                ScoreBoxSettingsPane.FOLLOWING -> {
                    item(key = "f_teams") {
                        SbFollowingRow(
                            title = "Your teams",
                            subtitle = "${favorites.size} followed",
                            logoUrls = favorites.take(6).map { it.logoUrl },
                            overflowCount = (favorites.size - 6).coerceAtLeast(0),
                            modifier = Modifier.focusRequester(rightPaneFirstFocus),
                            onClick = onOpenFavorites
                        )
                    }
                    item(key = "f_leagues") {
                        SbFollowingRow(
                            title = "Your leagues",
                            subtitle = "${followedLeagues.size} followed",
                            logoUrls = followedLeagues.take(6).map { it.cdnLogoUrl },
                            overflowCount = (followedLeagues.size - 6).coerceAtLeast(0),
                            onClick = onOpenLeagues
                        )
                    }
                    item(key = "f_nets") {
                        val previewNets = TvNetworkCatalog.ALL.filter { it.id in followedNetIds }
                        SbFollowingBadgeRow(
                            title = "Your networks",
                            subtitle = "${followedNetIds.size} followed",
                            badges = previewNets.take(6).map { it.callsign },
                            overflowCount = (previewNets.size - 6).coerceAtLeast(0),
                            onClick = onOpenLeagues
                        )
                    }
                    item(key = "f_market") {
                        SbSettingsActionRow(
                            title = "Your market",
                            subtitle = "Picks suggested networks for your leagues.",
                            trailing = "Auto - ${region.label}",
                            onClick = onOpenPlayerSettings
                        )
                    }
                    item(key = "f_spoilers") {
                        SbSettingsActionRow(
                            title = "Spoiler protection",
                            subtitle = "Hide live & replay scores until you tap Peek.",
                            trailing = if (spoilers.hideAllLiveScores || spoilers.hideReplayScores) "On" else "Off",
                            onClick = onOpenScoresSettings
                        )
                    }
                }

                ScoreBoxSettingsPane.PROVIDERS -> {
                    if (playlists.isEmpty()) {
                        item {
                            SbSettingsActionRow(
                                title = "No provider added yet",
                                subtitle = "Add an Xtream Codes or M3U playlist to unlock live matching.",
                                trailing = "Add",
                                modifier = Modifier.focusRequester(rightPaneFirstFocus),
                                onClick = onOpenAddPlaylist
                            )
                        }
                    } else {
                        items(playlists, key = { "prov_${it.id}" }) { pl ->
                            var focused by remember { mutableStateOf(false) }
                            val isFirst = pl.id == playlists.first().id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (isFirst) Modifier.focusRequester(rightPaneFirstFocus) else Modifier)
                                    .tvFocusScale(focused, 1.015f)
                                    .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                    .background(if (focused) TvTokens.SurfaceContainerHighest else TvTokens.SurfaceContainer)
                                    .border(if (focused) 3.dp else 1.dp, if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant.copy(alpha = 0.6f), RoundedCornerShape(TvTokens.RadiusLg))
                                    .tvFocusableClick(onClick = onOpenAccount, onFocusedChange = { focused = it })
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(TvTokens.PrimaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(pl.name.take(2).uppercase(), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = TvTokens.OnPrimaryContainer)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pl.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface, maxLines = 1)
                                    Text(
                                        text = "%,d channels · EPG %d%%".format(pl.channelCount, pl.epgCoveragePercent),
                                        style = TabularTextStyles.clock,
                                        fontSize = 12.sp,
                                        color = TvTokens.OnSurfaceVariant
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(if (pl.isEnabled) TvTokens.Verified else TvTokens.Outline))
                                    Text(if (pl.isEnabled) "Active" else "Off", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = TvTokens.OnSurface)
                                    Icon(Icons.Rounded.ChevronRight, null, tint = TvTokens.OnSurfaceVariant, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    item(key = "prov_btns") {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TvCornerPill("Add provider", Icons.Rounded.Add, primary = true, onClick = onOpenAddPlaylist)
                            TvCornerPill("Refresh playlists", Icons.Rounded.Refresh, onClick = onRefreshPlaylists)
                        }
                    }
                    item(key = "prov_note") {
                        Text(
                            text = "Benny's Matches plays only the playlist you provide; bring content you're entitled to access.",
                            fontSize = 11.5.sp,
                            color = TvTokens.OnSurfaceVariant.copy(alpha = 0.72f),
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }

                ScoreBoxSettingsPane.DISPLAY -> {
                    item(key = "disp_themes") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Theme preview", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurfaceVariant)
                            AppThemeOption.entries.chunked(3).forEachIndexed { rIdx, rowOpts ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    rowOpts.forEachIndexed { cIdx, opt ->
                                        val pal = ApexPalettes.forOption(opt)
                                        var focused by remember { mutableStateOf(false) }
                                        val isActive = opt == theme
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .then(if (rIdx == 0 && cIdx == 0) Modifier.focusRequester(rightPaneFirstFocus) else Modifier)
                                                .tvFocusScale(focused, 1.035f)
                                                .clip(RoundedCornerShape(TvTokens.RadiusMd))
                                                .background(pal.background)
                                                .border(
                                                    width = if (focused) 3.dp else if (isActive) 2.dp else 1.dp,
                                                    color = if (focused) TvTokens.FocusRing else if (isActive) TvTokens.Primary else pal.hairlineBorder,
                                                    shape = RoundedCornerShape(TvTokens.RadiusMd)
                                                )
                                                .tvFocusableClick(onClick = { onSelectTheme(opt) }, onFocusedChange = { focused = it })
                                                .padding(vertical = 12.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = (if (isActive) "✓ " else "") + opt.label.substringBefore(" "),
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = pal.textPrimary
                                            )
                                        }
                                    }
                                    repeat(3 - rowOpts.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                    item(key = "disp_appearance") {
                        SbSettingsActionRow(
                            title = "Appearance & card styles",
                            subtitle = "Diagonal split, glow frame, side bars & full theme controls",
                            trailing = theme.label.substringBefore(" "),
                            onClick = onOpenAppearance
                        )
                    }
                }

                ScoreBoxSettingsPane.PLAYBACK -> {
                    item(key = "pb_format") { SbSettingsActionRow("Stream format", "Preferred live playback format", streamFormat.label, onOpenPlayerSettings, modifier = Modifier.focusRequester(rightPaneFirstFocus)) }
                    item(key = "pb_failover") { SbSettingsActionRow("Auto failover", "Automatically switch backup feeds on stall", if (autoFailover) "On · ${stallTimeout}s" else "Off", onOpenPlayerSettings) }
                    item(key = "pb_scores") { SbSettingsActionRow("Scores & refresh", "Auto refresh interval & grouping", "Open", onOpenScoresSettings) }
                }

                ScoreBoxSettingsPane.SYSTEM -> {
                    item(key = "sys_spoilers") {
                        SbSettingsActionRow(
                            title = "Hide scores (Spoiler-free)",
                            subtitle = "Masks live and final scores across Home & Replays.",
                            trailing = if (spoilers.hideAllLiveScores && spoilers.hideCompletedScores) "ON" else "OFF",
                            accentTrailing = spoilers.hideAllLiveScores && spoilers.hideCompletedScores,
                            modifier = Modifier.focusRequester(rightPaneFirstFocus),
                            onClick = onToggleSpoilers
                        )
                    }
                    item(key = "sys_storage") {
                        SbSettingsActionRow("Storage & updates", "Cache sizes, EPG database & OTA updates", "Open", onOpenStorage)
                    }
                    item(key = "sys_diag") {
                        SbSettingsActionRow("Errors & crash log", "Inspect diagnostics on this TV", "Open", onOpenDiagnostics)
                    }
                    // Video 1 Red-outlined Danger Zone Card!
                    item(key = "sys_danger") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                .background(TvTokens.ErrorContainer.copy(alpha = 0.45f))
                                .border(1.dp, TvTokens.Error.copy(alpha = 0.8f), RoundedCornerShape(TvTokens.RadiusLg))
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Warning, null, tint = TvTokens.Error, modifier = Modifier.size(18.dp))
                                Text("Danger zone", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TvTokens.Error)
                            }
                            Text(
                                text = "Clear cached logos, EPG guide rows, and replay cache to reclaim storage on low-memory boxes.",
                                fontSize = 12.5.sp,
                                color = TvTokens.OnSurfaceVariant
                            )
                            var rf by remember { mutableStateOf(false) }
                            Text(
                                text = "Clear caches",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (rf) TvTokens.FocusRingText else Color.White,
                                modifier = Modifier
                                    .tvFocusScale(rf, 1.04f)
                                    .clip(RoundedCornerShape(TvTokens.RadiusMd))
                                    .background(if (rf) TvTokens.FocusRing else Color(0xFFDC2626))
                                    .border(if (rf) 3.dp else 0.dp, TvTokens.FocusRing, RoundedCornerShape(TvTokens.RadiusMd))
                                    .tvFocusableClick(onClick = onClearCaches, onFocusedChange = { rf = it })
                                    .padding(horizontal = 16.dp, vertical = 9.dp)
                            )
                        }
                    }
                }

                ScoreBoxSettingsPane.PHONE_SETUP -> {
                    item(key = "phone_qr") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                .background(TvTokens.SurfaceContainer)
                                .border(1.dp, TvTokens.OutlineVariant, RoundedCornerShape(TvTokens.RadiusLg))
                                .padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            TvQrCodeCard(data = tvWebServer.setupUrl, size = 148.dp)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Set up from your phone", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                                Text(tvWebServer.setupUrl, fontFamily = TvTokens.MonoFamily, fontSize = 13.sp, color = TvTokens.Primary)
                                Text("Pairing code: ${tvWebServer.pairingCode}", fontSize = 13.sp, color = TvTokens.OnSurfaceVariant)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TvCornerPill("Add Playlist QR", primary = true, modifier = Modifier.focusRequester(rightPaneFirstFocus), onClick = onOpenAddPlaylist)
                                    TvCornerPill("Web Remote", onClick = onOpenWebRemote)
                                }
                            }
                        }
                    }
                }

                ScoreBoxSettingsPane.APIS -> {
                    item(key = "apis_keys") { SbSettingsActionRow("API Keys & Integrations", "Configure ICKX, Boxerbook & TheSportsDB keys", "Open", onOpenApis, modifier = Modifier.focusRequester(rightPaneFirstFocus)) }
                }

                ScoreBoxSettingsPane.ABOUT -> {
                    item(key = "about_ver") { SbSettingsActionRow("Version", "Benny's Matches TV (Android TV)", "v${BuildConfig.VERSION_NAME}", onCheckUpdates, modifier = Modifier.focusRequester(rightPaneFirstFocus)) }
                    item(key = "about_upd") { TvCornerPill("Check for updates", Icons.Rounded.Refresh, primary = true, onClick = onCheckUpdates) }
                }
            }
        }
    }
}

@Composable
private fun SbFollowingRow(
    title: String,
    subtitle: String,
    logoUrls: List<String?>,
    overflowCount: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .tvFocusScale(focused, 1.015f)
            .clip(RoundedCornerShape(TvTokens.RadiusLg))
            .background(if (focused) TvTokens.SurfaceContainerHighest else TvTokens.SurfaceContainer)
            .border(if (focused) 3.dp else 1.dp, if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant.copy(alpha = 0.55f), RoundedCornerShape(TvTokens.RadiusLg))
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
            Text(subtitle, fontSize = 12.sp, color = TvTokens.OnSurfaceVariant)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            logoUrls.forEach { url ->
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(TvTokens.SurfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    TvSmallLogo(url, size = 22.dp)
                }
            }
            if (overflowCount > 0) {
                Text(
                    text = "+$overflowCount",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = TvTokens.OnSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(TvTokens.SurfaceContainerHighest)
                        .padding(horizontal = 7.dp, vertical = 5.dp)
                )
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = TvTokens.OnSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SbFollowingBadgeRow(
    title: String,
    subtitle: String,
    badges: List<String>,
    overflowCount: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .tvFocusScale(focused, 1.015f)
            .clip(RoundedCornerShape(TvTokens.RadiusLg))
            .background(if (focused) TvTokens.SurfaceContainerHighest else TvTokens.SurfaceContainer)
            .border(if (focused) 3.dp else 1.dp, if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant.copy(alpha = 0.55f), RoundedCornerShape(TvTokens.RadiusLg))
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
            Text(subtitle, fontSize = 12.sp, color = TvTokens.OnSurfaceVariant)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            badges.forEach { cs ->
                Box(
                    modifier = Modifier
                        .height(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(TvTokens.SurfaceContainerHigh)
                        .padding(horizontal = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(cs, fontFamily = TvTokens.MonoFamily, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                }
            }
            if (overflowCount > 0) {
                Text(
                    text = "+$overflowCount",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = TvTokens.OnSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(TvTokens.SurfaceContainerHighest)
                        .padding(horizontal = 7.dp, vertical = 5.dp)
                )
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = TvTokens.OnSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SbSettingsActionRow(
    title: String,
    subtitle: String,
    trailing: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentTrailing: Boolean = false
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .tvFocusScale(focused, 1.015f)
            .clip(RoundedCornerShape(TvTokens.RadiusLg))
            .background(if (focused) TvTokens.SurfaceContainerHighest else TvTokens.SurfaceContainer)
            .border(if (focused) 3.dp else 1.dp, if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant.copy(alpha = 0.55f), RoundedCornerShape(TvTokens.RadiusLg))
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
            Text(subtitle, fontSize = 12.sp, color = TvTokens.OnSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = trailing,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (accentTrailing) TvTokens.Primary else TvTokens.OnSurfaceVariant
            )
            Icon(Icons.Rounded.ChevronRight, null, tint = TvTokens.OnSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}

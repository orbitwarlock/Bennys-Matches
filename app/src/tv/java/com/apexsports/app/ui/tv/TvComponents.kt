package com.apexsports.app.ui.tv

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.temporal.ChronoUnit
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.apexsports.app.core.QrCodeEncoder
import com.apexsports.app.domain.model.EventCardStyle
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.League
import com.apexsports.app.ui.components.BennysBrandIcon
import com.apexsports.app.ui.components.eventCardBorderBrush
import com.apexsports.app.ui.components.eventCardSurfaceBackground
import com.apexsports.app.ui.theme.ApexColors
import com.apexsports.app.ui.theme.LocalEventCardStyle
import com.apexsports.app.ui.theme.sportsTextureOverlay
import com.apexsports.app.ui.theme.TabularTextStyles
import com.apexsports.app.ui.theme.parseHexColor
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Low-overhead TV section routes matching the 3 reference screenshots.
 */
sealed class TvDestination(val id: String, val label: String) {
    data object Home : TvDestination("home", "Home")
    data object LiveNow : TvDestination("live", "Live Now")
    data object Upcoming : TvDestination("upcoming", "Upcoming")
    data object MyTeams : TvDestination("my_teams", "My Teams")
    data object Replays : TvDestination("replays", "Replays")
    data object AllLeagues : TvDestination("all_leagues", "All Leagues")
    data class LeagueView(val league: League) : TvDestination("league_${league.id}", league.label)
    data object LiveTv : TvDestination("live_tv", "Channels")
    data object Networks : TvDestination("networks", "Networks")
    data object Search : TvDestination("search", "Search")
    data object Multiview : TvDestination("multiview", "Multiview")
    data object Settings : TvDestination("settings", "Settings")
}

/**
 * Zero-blur, GPU-cheap gradient backdrop respecting ALL mobile themes while evoking
 * the sleek steel-blue / atmospheric depth of the TV reference screenshots.
 */
@Composable
fun TvBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val base = ApexColors.TrueBlack
    val card = ApexColors.CardSurface
    val secondary = ApexColors.SecondarySurface
    val brush = remember(base, card, secondary) {
        Brush.verticalGradient(
            colors = listOf(
                secondary.copy(alpha = 0.55f).blendOver(card),
                base,
                base.copy(alpha = 0.88f).blendOver(Color.Black)
            )
        )
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(brush)
            .sportsTextureOverlay(ApexColors.TextureStyle)
    ) {
        content()
    }
}

private fun Color.blendOver(bg: Color): Color {
    val a = this.alpha
    return Color(
        red = this.red * a + bg.red * (1f - a),
        green = this.green * a + bg.green * (1f - a),
        blue = this.blue * a + bg.blue * (1f - a),
        alpha = 1f
    )
}

/**
 * Single-focus-stop D-pad clickable modifier for Android TV.
 * Compose's `.clickable(...)` is natively focusable and fires `onClick` EXACTLY ONCE on
 * DPAD_CENTER / Enter / NumPadEnter / tap — eliminating the previous double-focus-stop
 * and double-click bugs caused by stacking manual `.onKeyEvent` + `.focusable()`.
 */
@Composable
fun Modifier.tvTextFieldDpadEscape(): Modifier {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    return this.onPreviewKeyEvent { ev ->
        if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when (ev.key.nativeKeyCode) {
            android.view.KeyEvent.KEYCODE_DPAD_DOWN -> {
                keyboard?.hide()
                focusManager.moveFocus(FocusDirection.Down)
            }
            android.view.KeyEvent.KEYCODE_DPAD_UP -> {
                keyboard?.hide()
                focusManager.moveFocus(FocusDirection.Up)
            }
            else -> false
        }
    }
}

@Composable
fun Modifier.tvFocusableClick(
    onClick: () -> Unit,
    onFocusedChange: (Boolean) -> Unit = {}
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    return this
        .onFocusChanged { onFocusedChange(it.isFocused) }
        .clickable(interactionSource = interaction, indication = null, onClick = onClick)
}

/**
 * Clean-sheet floating top navigation dock (replaces permanent left sidebar to reclaim ~180dp
 * of horizontal widescreen canvas on 1080p & 4K TVs).
 */
@Composable
fun TvTopPillDock(
    active: TvDestination,
    syncedPlaylistCount: Int,
    activeChannelName: String?,
    spoilersHidden: Boolean,
    showSearchButton: Boolean = true,
    isSearchOpen: Boolean = false,
    onSelect: (TvDestination) -> Unit,
    onOpenNowPlaying: (() -> Unit)? = null,
    onToggleSearch: (() -> Unit)? = null,
    onToggleSpoilers: () -> Unit,
    modifier: Modifier = Modifier
) {
    var nowLabel by remember {
        mutableStateOf(Instant.now().atZone(ZoneId.systemDefault()).format(TV_DOCK_CLOCK_FMT))
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowLabel = Instant.now().atZone(ZoneId.systemDefault()).format(TV_DOCK_CLOCK_FMT)
        }
    }

    val isTonightTab = active == TvDestination.Home ||
        active == TvDestination.LiveNow ||
        active == TvDestination.Upcoming ||
        active == TvDestination.MyTeams ||
        active == TvDestination.AllLeagues ||
        active is TvDestination.LeagueView

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: Brand mark OR clickable Now Playing chip
        if (!activeChannelName.isNullOrBlank() && onOpenNowPlaying != null) {
            var npFocused by remember { mutableStateOf(false) }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .background(if (npFocused) Color.White else ApexColors.SuccessGreenSoft)
                    .border(
                        width = if (npFocused) 2.dp else 1.dp,
                        color = if (npFocused) Color.White else ApexColors.SuccessGreen.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(22.dp)
                    )
                    .tvFocusableClick(onClick = onOpenNowPlaying, onFocusedChange = { npFocused = it })
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(ApexColors.SuccessGreen))
                BennysBrandIcon(size = 20.dp)
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    Text(
                        text = "NOW PLAYING",
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (npFocused) Color.Black.copy(alpha = 0.65f) else ApexColors.SuccessGreen,
                        maxLines = 1
                    )
                    Text(
                        text = activeChannelName.take(18),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (npFocused) Color.Black else ApexColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                BennysBrandIcon(size = 30.dp)
                Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                    Text(
                        text = "Benny's Matches",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = ApexColors.TextPrimary,
                        maxLines = 1
                    )
                    Text(
                        text = if (syncedPlaylistCount <= 0) "No playlist synced"
                        else "$syncedPlaylistCount playlist${if (syncedPlaylistCount == 1) "" else "s"} synced",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ApexColors.TextSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        // Center: Floating Glass Pill Dock
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(28.dp))
                .background(ApexColors.TrueBlack.copy(alpha = 0.68f))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(28.dp))
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TvDockPill("Tonight", isTonightTab) { onSelect(TvDestination.Home) }
            TvDockPill("Channels", active == TvDestination.LiveTv) { onSelect(TvDestination.LiveTv) }
            TvDockPill("Replays", active == TvDestination.Replays) { onSelect(TvDestination.Replays) }
            TvDockPill("Multiview", active == TvDestination.Multiview) { onSelect(TvDestination.Multiview) }
            TvDockPill("Settings", active == TvDestination.Settings) { onSelect(TvDestination.Settings) }
        }

        // Right: Search + Spoiler Shield + Clock
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (showSearchButton && onToggleSearch != null) {
                var searchFocused by remember { mutableStateOf(false) }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                searchFocused -> Color.White
                                isSearchOpen -> ApexColors.PrimaryCta
                                else -> ApexColors.TrueBlack.copy(alpha = 0.66f)
                            }
                        )
                        .border(
                            width = if (searchFocused) 2.dp else 1.dp,
                            color = if (searchFocused) Color.White else Color.White.copy(alpha = 0.14f),
                            shape = CircleShape
                        )
                        .tvFocusableClick(onClick = onToggleSearch, onFocusedChange = { searchFocused = it }),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSearchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = "Search",
                        tint = if (searchFocused || isSearchOpen) Color.Black else ApexColors.TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            var spFocused by remember { mutableStateOf(false) }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        when {
                            spFocused -> Color.White
                            spoilersHidden -> ApexColors.WarningAmber.copy(alpha = 0.24f)
                            else -> ApexColors.TrueBlack.copy(alpha = 0.66f)
                        }
                    )
                    .border(
                        width = if (spFocused) 2.dp else 1.dp,
                        color = if (spFocused) Color.White else if (spoilersHidden) ApexColors.WarningAmber else Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(18.dp)
                    )
                    .tvFocusableClick(onClick = onToggleSpoilers, onFocusedChange = { spFocused = it })
                    .padding(horizontal = 11.dp)
            ) {
                Icon(
                    imageVector = if (spoilersHidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = "Toggle spoilers",
                    tint = if (spFocused) Color.Black else if (spoilersHidden) ApexColors.WarningAmber else ApexColors.TextPrimary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (spoilersHidden) "Hidden" else "Scores",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (spFocused) Color.Black else if (spoilersHidden) ApexColors.WarningAmber else ApexColors.TextPrimary
                )
            }
            Text(
                text = nowLabel,
                style = TabularTextStyles.clock,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = ApexColors.TextPrimary.copy(alpha = 0.92f),
                modifier = Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(ApexColors.TrueBlack.copy(alpha = 0.66f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun TvDockPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> ApexColors.PrimaryCta
        selected -> Color.White
        else -> Color.Transparent
    }
    val fg = when {
        focused -> ApexColors.OnPrimaryCta
        selected -> Color(0xFF090D14)
        else -> ApexColors.TextPrimary.copy(alpha = 0.85f)
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .background(bg)
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) Color.White else Color.Transparent,
                shape = RoundedCornerShape(22.dp)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected || focused) FontWeight.ExtraBold else FontWeight.SemiBold,
            color = fg,
            maxLines = 1
        )
    }
}

/**
 * Clean-sheet split-screen Zero-Keyboard QR Onboarding shown on first launch when no playlists
 * are connected yet. Users can scan from their phone OR add manually / browse scores.
 */
@Composable
fun TvQrOnboardingScreen(
    setupUrl: String,
    onAddManually: () -> Unit,
    onSkip: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 48.dp, vertical = 28.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(42.dp)
    ) {
        Column(
            modifier = Modifier.weight(1.25f),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "ZERO-KEYBOARD SETUP",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.6.sp,
                color = ApexColors.PrimaryCta
            )
            Text(
                text = "Set up your entire TV in 60 seconds from your phone.",
                fontSize = 32.sp,
                lineHeight = 38.sp,
                fontWeight = FontWeight.Black,
                color = ApexColors.TextPrimary
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TvOnboardStep("1", "Scan the QR code with your phone camera")
                TvOnboardStep("2", "Paste your Xtream Codes or M3U playlist")
                TvOnboardStep("3", "Pick your leagues & favorite teams — TV updates live")
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                var manualFocused by remember { mutableStateOf(false) }
                Text(
                    text = "Add Manually on TV",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (manualFocused) Color.Black else ApexColors.OnPrimaryCta,
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(if (manualFocused) Color.White else ApexColors.PrimaryCta)
                        .border(if (manualFocused) 2.dp else 0.dp, Color.White, RoundedCornerShape(24.dp))
                        .tvFocusableClick(onClick = onAddManually, onFocusedChange = { manualFocused = it })
                        .padding(horizontal = 20.dp, vertical = 11.dp)
                )
                var skipFocused by remember { mutableStateOf(false) }
                Text(
                    text = "Browse Scores First",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (skipFocused) Color.Black else ApexColors.TextPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(if (skipFocused) Color.White else ApexColors.CardSurface.copy(alpha = 0.8f))
                        .border(1.dp, if (skipFocused) Color.White else ApexColors.HairlineBorder, RoundedCornerShape(24.dp))
                        .tvFocusableClick(onClick = onSkip, onFocusedChange = { skipFocused = it })
                        .padding(horizontal = 20.dp, vertical = 11.dp)
                )
            }
        }
        Column(
            modifier = Modifier.weight(0.75f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.White)
                    .padding(14.dp)
            ) {
                TvQrCodeCard(data = setupUrl, size = 196.dp)
            }
            Text(
                text = setupUrl,
                style = TabularTextStyles.clock,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = ApexColors.TextSecondary
            )
            Text(
                text = "Waiting for scan…",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = ApexColors.PrimaryCta
            )
        }
    }
}

@Composable
private fun TvOnboardStep(num: String, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(ApexColors.PrimaryCta.copy(alpha = 0.2f))
                .border(1.dp, ApexColors.PrimaryCta.copy(alpha = 0.6f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(num, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = ApexColors.PrimaryCta)
        }
        Text(text, fontSize = 14.sp, color = ApexColors.TextPrimary.copy(alpha = 0.88f))
    }
}

/**
 * Persistent left navigation sidebar (retained for fallback compatibility).
 */
@Composable
fun TvSidebar(
    active: TvDestination,
    pinnedLeagues: List<League>,
    liveCountsByLeague: Map<League, Int> = emptyMap(),
    onSelect: (TvDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(196.dp)
            .fillMaxHeight()
            .background(ApexColors.TrueBlack.copy(alpha = 0.72f))
            .padding(horizontal = 12.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Branding header: Option 17 icon + Benny's Matches
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            BennysBrandIcon(size = 28.dp)
            Text(
                text = "Benny's",
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                color = ApexColors.TextPrimary,
                maxLines = 1
            )
        }
        Spacer(modifier = Modifier.height(6.dp))

        // Single unified scrollable LazyColumn so the ENTIRE left sidebar scrolls up & down
        // (Multiview, Live TV & Settings scroll too instead of staying pinned over leagues!)
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            item(key = "nav_home") {
                TvNavPill("Home", Icons.Rounded.Home, active == TvDestination.Home) { onSelect(TvDestination.Home) }
            }
            item(key = "nav_live") {
                TvNavPill("Live Now", null, active == TvDestination.LiveNow, showLiveDot = true) { onSelect(TvDestination.LiveNow) }
            }
            item(key = "nav_replays") {
                TvNavPill("Replays", Icons.Rounded.History, active == TvDestination.Replays) { onSelect(TvDestination.Replays) }
            }
            item(key = "nav_alllg") {
                TvNavPill("All Leagues", Icons.Rounded.GridView, active == TvDestination.AllLeagues) { onSelect(TvDestination.AllLeagues) }
            }
            items(pinnedLeagues, key = { "nav_lg_${it.id}" }) { league ->
                val isSelected = active == TvDestination.LeagueView(league)
                val hasLive = (liveCountsByLeague[league] ?: 0) > 0
                TvNavPill(
                    label = league.label,
                    icon = null,
                    selected = isSelected,
                    leagueLogoUrl = league.cdnLogoUrl,
                    badgeText = league.label.take(3).uppercase(),
                    showLivePill = hasLive
                ) { onSelect(TvDestination.LeagueView(league)) }
            }
            item(key = "nav_div") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp, horizontal = 4.dp)
                        .height(1.dp)
                        .background(ApexColors.HairlineBorder.copy(alpha = 0.5f))
                )
            }
            item(key = "nav_multiview") {
                TvNavPill("Multiview", Icons.Rounded.GridView, active == TvDestination.Multiview) { onSelect(TvDestination.Multiview) }
            }
            item(key = "nav_livetv") {
                TvNavPill("Live TV", Icons.Rounded.LiveTv, active == TvDestination.LiveTv) { onSelect(TvDestination.LiveTv) }
            }
            item(key = "nav_settings") {
                TvNavPill("Settings", Icons.Rounded.Settings, active == TvDestination.Settings) { onSelect(TvDestination.Settings) }
            }
        }
    }
}

@Composable
private fun TvNavPill(
    label: String,
    icon: ImageVector?,
    selected: Boolean,
    showLiveDot: Boolean = false,
    leagueLogoUrl: String? = null,
    badgeText: String? = null,
    showLivePill: Boolean = false,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> ApexColors.TextPrimary
        selected -> ApexColors.SecondarySurface.copy(alpha = 0.95f)
        else -> ApexColors.CardSurface.copy(alpha = 0.58f)
    }
    val fg = if (focused) ApexColors.TrueBlack else ApexColors.TextPrimary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(
                width = if (selected && !focused) 1.dp else 0.dp,
                color = if (selected && !focused) ApexColors.TextPrimary.copy(alpha = 0.35f) else Color.Transparent,
                shape = RoundedCornerShape(10.dp)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when {
            showLiveDot -> Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (focused) ApexColors.LiveRed else ApexColors.TextPrimary)
            )
            !leagueLogoUrl.isNullOrBlank() -> TvSmallLogo(
                logoUrl = leagueLogoUrl,
                size = 20.dp,
                fallbackLabel = badgeText
            )
            icon != null -> Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp))
            badgeText != null -> Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (focused) ApexColors.TrueBlack.copy(alpha = 0.14f) else ApexColors.TrueBlack.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = badgeText.take(2),
                    fontSize = 8.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = fg
                )
            }
        }
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (showLivePill) {
            Text(
                text = "LIVE",
                fontSize = 8.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.4.sp,
                color = Color.White,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFFE53935))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
    }
}

private val TV_QR_BITMAP_CACHE = LruCache<String, ImageBitmap>(8)

/**
 * Pure-Kotlin scannable QR Code card encoded off-main and cached as a single crisp ImageBitmap
 * (zero main-thread Reed-Solomon work and 1 draw call instead of ~700 drawRects).
 */
@Composable
fun TvQrCodeCard(
    data: String,
    size: Dp = 148.dp,
    modifier: Modifier = Modifier
) {
    val qrBitmap by produceState<ImageBitmap?>(initialValue = TV_QR_BITMAP_CACHE.get(data), key1 = data) {
        TV_QR_BITMAP_CACHE.get(data)?.let {
            value = it
            return@produceState
        }
        value = withContext(Dispatchers.Default) {
            runCatching {
                val matrix = QrCodeEncoder.encode(data)
                val count = matrix.size
                val pixels = IntArray(count * count)
                val black = android.graphics.Color.BLACK
                val white = android.graphics.Color.WHITE
                for (y in 0 until count) {
                    val row = matrix[y]
                    val rowOffset = y * count
                    for (x in 0 until count) {
                        pixels[rowOffset + x] = if (row[x]) black else white
                    }
                }
                Bitmap.createBitmap(pixels, count, count, Bitmap.Config.ARGB_8888)
                    .asImageBitmap()
                    .also { TV_QR_BITMAP_CACHE.put(data, it) }
            }.getOrNull()
        }
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        val bmp = qrBitmap
        if (bmp != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawImage(
                    image = bmp,
                    dstSize = IntSize(this.size.width.toInt().coerceAtLeast(1), this.size.height.toInt().coerceAtLeast(1)),
                    filterQuality = FilterQuality.None
                )
            }
        }
    }
}

/**
 * Compact top header strip matching the 3 screenshots.
 */
@Composable
fun TvTopBar(
    title: String,
    icon: ImageVector? = null,
    lastUpdatedMillis: Long?,
    onRefresh: (() -> Unit)?,
    onOpenLiveTv: () -> Unit,
    onOpenPlayer: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    var nowLabel by remember {
        mutableStateOf(Instant.now().atZone(ZoneId.systemDefault()).format(TV_CLOCK_FMT))
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowLabel = Instant.now().atZone(ZoneId.systemDefault()).format(TV_CLOCK_FMT)
        }
    }
    val updatedLabel = remember(lastUpdatedMillis, nowLabel) {
        lastUpdatedMillis?.let {
            Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(TV_CLOCK_FMT)
        } ?: nowLabel
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (icon != null) {
                Icon(icon, null, tint = ApexColors.TextPrimary.copy(alpha = 0.85f), modifier = Modifier.size(22.dp))
            }
            Text(
                text = title,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = ApexColors.TextPrimary,
                maxLines = 1
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Updated $updatedLabel",
                fontSize = 11.sp,
                color = ApexColors.TextSecondary
            )
            if (onRefresh != null) {
                TvTopActionChip("↻", onClick = onRefresh)
            }
            TvTopActionChip("Live TV", onClick = onOpenLiveTv)
            if (onOpenPlayer != null) {
                TvTopActionChip("▷ Player", onClick = onOpenPlayer)
            }
            Text(
                text = nowLabel,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = ApexColors.TextPrimary.copy(alpha = 0.9f)
            )
        }
    }
}

@Composable
private fun TvTopActionChip(label: String, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Text(
        text = label,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = if (focused) ApexColors.TrueBlack else ApexColors.TextPrimary,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (focused) ApexColors.TextPrimary else Color.Transparent)
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

/**
 * Low-memory TV Game Card matching screenshot #3 (Home / Live Now / My Teams).
 * Uses Coil downsampling (64x64px) so dozens of logos stay tiny in RAM on Onn 4K boxes.
 */
@Composable
fun TvGameCard(
    game: Game,
    isFavorite: Boolean,
    hideScores: Boolean,
    hasMatchedChannel: Boolean,
    feedCount: Int = 0,
    awayIsFavorite: Boolean = false,
    homeIsFavorite: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val cardStyle = LocalEventCardStyle.current
    val cardSurface = ApexColors.CardSurface
    val awayTint = remember(game.awayTeam.colorHex) { parseHexColor(game.awayTeam.colorHex, Color(0xFF1E4E82)) }
    val homeTint = remember(game.homeTeam.colorHex, cardSurface) { parseHexColor(game.homeTeam.colorHex, cardSurface) }
    val shape = remember { RoundedCornerShape(16.dp) }
    val borderBrush = eventCardBorderBrush(
        style = cardStyle,
        awayTint = awayTint,
        homeTint = homeTint,
        isLive = game.isLive,
        isFocused = focused,
        defaultBorder = Color.White.copy(alpha = 0.16f)
    )
    val borderWidth = if (focused) 2.5.dp else if (cardStyle == EventCardStyle.GLOW_FRAME) 2.dp else 1.dp
    // Fixes previous bug where the ★ was hardcoded onto the away team even when following the home team!
    val showAwayStar = awayIsFavorite || (isFavorite && !homeIsFavorite)
    val showHomeStar = homeIsFavorite

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .eventCardSurfaceBackground(
                style = cardStyle,
                awayTint = awayTint,
                homeTint = homeTint,
                cardSurface = cardSurface
            )
            .border(
                width = borderWidth,
                brush = borderBrush,
                shape = shape
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 14.dp, vertical = 11.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // Top micro-row: League pill + status/clock
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = (game.leagueSubtitle ?: game.league.label).uppercase(),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .border(0.5.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (game.isLive) {
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(ApexColors.LiveRed))
                    }
                    Text(
                        text = when {
                            game.isLive -> game.shortDetail.ifBlank { "Live" }
                            game.isFinal -> game.shortDetail.ifBlank { "Final" }
                            else -> game.formattedLocalStartTime()
                        },
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (game.isLive) Color(0xFFFF8A80) else ApexColors.TextPrimary.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            TvTeamLine(
                logoUrl = game.awayTeam.logoUrl,
                name = game.awayTeam.shortDisplayName.ifBlank { game.awayTeam.displayName },
                isFavorite = showAwayStar,
                score = if (game.isUpcoming) null else if (hideScores) "••" else game.awayTeam.score,
                accentBarColor = if (cardStyle == EventCardStyle.SIDE_BARS) awayTint else null
            )
            TvTeamLine(
                logoUrl = game.homeTeam.logoUrl,
                name = game.homeTeam.shortDisplayName.ifBlank { game.homeTeam.displayName },
                isFavorite = showHomeStar,
                score = if (game.isUpcoming) null else if (hideScores) "••" else game.homeTeam.score,
                accentBarColor = if (cardStyle == EventCardStyle.SIDE_BARS) homeTint else null
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 1.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        feedCount > 0 -> "$feedCount stream${if (feedCount == 1) "" else "s"} ready"
                        hasMatchedChannel -> "Stream ready"
                        game.isFinal -> "Tap for replay"
                        else -> game.broadcasts.firstOrNull().orEmpty().ifBlank { "Tap for hub" }
                    },
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ApexColors.TextPrimary.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                val showReplayPill = game.isFinal
                val highlightPill = hasMatchedChannel || showReplayPill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            when {
                                focused && highlightPill -> Color.White
                                highlightPill && !showReplayPill -> ApexColors.PrimaryCta
                                showReplayPill -> Color.Black.copy(alpha = 0.42f)
                                else -> Color.Black.copy(alpha = 0.25f)
                            }
                        )
                        .border(
                            0.75.dp,
                            if (highlightPill && !showReplayPill) Color.Transparent else Color.White.copy(alpha = 0.2f),
                            RoundedCornerShape(14.dp)
                        )
                        .padding(horizontal = 10.dp, vertical = 3.5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    val pillFg = when {
                        focused && highlightPill -> Color.Black
                        highlightPill && !showReplayPill -> ApexColors.OnPrimaryCta
                        else -> Color.White
                    }
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = pillFg,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = when {
                            showReplayPill -> "Replay"
                            hasMatchedChannel -> "Watch"
                            else -> "Hub"
                        },
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = pillFg
                    )
                }
            }
        }
    }
}

@Composable
private fun TvTeamLine(
    logoUrl: String?,
    name: String,
    isFavorite: Boolean,
    score: String?,
    accentBarColor: Color? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (accentBarColor != null) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(20.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accentBarColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        TvSmallLogo(logoUrl = logoUrl, size = 22.dp)
        Spacer(modifier = Modifier.width(8.dp))
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = name,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = ApexColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (isFavorite) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(Icons.Rounded.Star, null, tint = ApexColors.WarningAmber, modifier = Modifier.size(12.dp))
            }
        }
        if (score != null) {
            Spacer(modifier = Modifier.width(6.dp))
            Box(modifier = Modifier.widthIn(min = 32.dp), contentAlignment = Alignment.CenterEnd) {
                Text(
                    text = score,
                    style = TabularTextStyles.scoreLarge,
                    fontSize = 17.sp,
                    color = ApexColors.TextPrimary,
                    textAlign = TextAlign.End,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Downsampled RGB_565 stadium / matchup backdrop loader tuned for Onn 4K TV boxes.
 * Falls back silently (renders nothing) when missing or offline so gradients shine through.
 */
@Composable
fun TvBackdropPhoto(
    imageUrl: String?,
    alpha: Float = 0.42f,
    modifier: Modifier = Modifier
) {
    if (imageUrl.isNullOrBlank()) return
    val context = LocalContext.current
    var failed by remember(imageUrl) { mutableStateOf(false) }
    if (failed) return
    val request = remember(imageUrl, context) {
        ImageRequest.Builder(context)
            .data(imageUrl)
            .memoryCacheKey("bg_$imageUrl")
            .diskCacheKey("bg_$imageUrl")
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .size(640, 360)
            .precision(Precision.INEXACT)
            .allowRgb565(true)
            .crossfade(false)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        alpha = alpha,
        onError = { failed = true },
        modifier = modifier
    )
}

/**
 * Downsampled 48x48 RGB_565 logo loader with crisp sport icon fallback
 * so NO league tile or sidebar pill ever appears blank (even offline or on 404).
 */
@Composable
fun TvSmallLogo(
    logoUrl: String?,
    size: Dp = 24.dp,
    fallbackIcon: ImageVector? = null,
    fallbackLabel: String? = null
) {
    val context = LocalContext.current
    var failed by remember(logoUrl) { mutableStateOf(false) }
    if (logoUrl.isNullOrBlank() || failed) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(ApexColors.SecondarySurface.copy(alpha = 0.85f)),
            contentAlignment = Alignment.Center
        ) {
            when {
                fallbackIcon != null -> Icon(
                    imageVector = fallbackIcon,
                    contentDescription = null,
                    tint = ApexColors.TextPrimary.copy(alpha = 0.9f),
                    modifier = Modifier.size(size * 0.6f)
                )
                !fallbackLabel.isNullOrBlank() -> Text(
                    text = fallbackLabel.take(2).uppercase(),
                    fontSize = 8.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = ApexColors.TextPrimary
                )
            }
        }
    } else {
        // Density-aware reusable HD buckets (96 / 160 / 256 / 384 px) with ARGB_8888 + High filter quality
        // so ESPN 500×500 PNGs render razor-sharp on 1080p & 4K TVs while sharing Coil memory cache!
        val density = LocalDensity.current
        val targetPx = with(density) { size.roundToPx() }
        val bucketPx = when {
            targetPx <= 32 -> 48
            targetPx <= 64 -> 96
            targetPx <= 128 -> 192
            targetPx <= 256 -> 320
            else -> 512
        }
        val request = remember(logoUrl, context, bucketPx) {
            ImageRequest.Builder(context)
                .data(logoUrl)
                .memoryCacheKey("${logoUrl}_hq_$bucketPx")
                .diskCacheKey(logoUrl)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .size(bucketPx, bucketPx)
                .scale(Scale.FIT)
                .precision(Precision.EXACT)
                .allowRgb565(false)
                .crossfade(false)
                .build()
        }
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            filterQuality = if (bucketPx <= 96) FilterQuality.Medium else FilterQuality.High,
            onError = { failed = true },
            modifier = Modifier.size(size)
        )
    }
}

/**
 * Team logo crest inside a dark translucent circular badge with a subtle white rim
 * so team-colored logos (e.g., red Raptors crest on a red Raptors panel) always stay
 * crisp and readable on every team color split and every app theme.
 */
@Composable
fun TvTeamLogoBadge(
    logoUrl: String?,
    size: Dp,
    fallbackLabel: String? = null,
    modifier: Modifier = Modifier
) {
    val innerPad = if (size <= 32.dp) 3.dp else (size * 0.14f).coerceAtLeast(4.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(0xB80E111A))
            .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
            .padding(innerPad),
        contentAlignment = Alignment.Center
    ) {
        TvSmallLogo(
            logoUrl = logoUrl,
            size = (size - innerPad * 2).coerceAtLeast(12.dp),
            fallbackLabel = fallbackLabel
        )
    }
}

/**
 * Clean stacked Settings row matching the unified ScoreBoxTV design system
 * (solid white fill + dark text + crisp scale zoom when D-pad focused!).
 */
@Composable
fun TvSettingsRow(
    title: String,
    subtitle: String? = null,
    trailing: String? = null,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = if (focused) TvTokens.FocusRing else TvTokens.SurfaceContainer
    val primary = if (focused) TvTokens.FocusRingText else TvTokens.OnSurface
    val secondary = if (focused) TvTokens.FocusRingText.copy(alpha = 0.72f) else TvTokens.OnSurfaceVariant

    Row(
        modifier = modifier
            .fillMaxWidth()
            .tvFocusScale(focused, 1.015f)
            .clip(RoundedCornerShape(TvTokens.RadiusLg))
            .background(bg)
            .border(
                width = if (focused) 2.5.dp else 1.dp,
                color = if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(TvTokens.RadiusLg)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, tint = if (focused) TvTokens.FocusRingText else TvTokens.Primary, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 11.5.sp,
                    color = secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (!trailing.isNullOrBlank()) {
            Text(
                text = trailing,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (focused) TvTokens.FocusRingText else TvTokens.Primary,
                modifier = Modifier.padding(end = 8.dp)
            )
        }
        Text("›", fontSize = 20.sp, fontWeight = FontWeight.Light, color = secondary)
    }
}

/**
 * Non-focusable read-only key/value row styled to match ScoreBoxTV Settings.
 */
@Composable
fun TvInfoRow(
    title: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TvTokens.RadiusLg))
            .background(TvTokens.SurfaceContainerLow)
            .border(1.dp, TvTokens.OutlineVariant.copy(alpha = 0.45f), RoundedCornerShape(TvTokens.RadiusLg))
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = TvTokens.OnSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = TvTokens.OnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Lifecycle-aware minute-aligned clock leaf composable so ticking clocks NEVER recompose
 * parent screens. Pauses automatically when the Activity is stopped.
 */
@Composable
private fun rememberTvClockText(): String {
    val lifecycleOwner = LocalLifecycleOwner.current
    var label by remember {
        mutableStateOf(Instant.now().atZone(ZoneId.systemDefault()).format(TV_CLOCK_FMT))
    }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val nowZoned = Instant.now().atZone(ZoneId.systemDefault())
                label = nowZoned.format(TV_CLOCK_FMT)
                val nextMinute = nowZoned.truncatedTo(ChronoUnit.MINUTES).plusMinutes(1)
                val waitMs = java.time.Duration.between(nowZoned, nextMinute).toMillis().coerceIn(1_000L, 60_500L)
                delay(waitMs)
            }
        }
    }
    return label
}

@Composable
fun TvClockText(
    fontSize: TextUnit = 14.sp,
    fontWeight: FontWeight = FontWeight.SemiBold,
    color: Color = TvTokens.OnSurface,
    modifier: Modifier = Modifier
) {
    Text(
        text = rememberTvClockText(),
        style = TabularTextStyles.clock,
        fontSize = fontSize,
        fontWeight = fontWeight,
        color = color,
        maxLines = 1,
        modifier = modifier
    )
}

/**
 * Consistent, calm loading/empty state panel used across Home, Replays, Search, and Live TV.
 * Avoids heavy shimmer loops across cards so low-RAM TV GPUs stay idle when nothing is animating.
 */
@Composable
fun TvStatePanel(
    message: String,
    isLoading: Boolean,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 24.dp)
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    color = TvTokens.PrimaryContainer,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = message,
                color = TvTokens.OnSurfaceVariant,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun TvClockPill(
    alpha: Float = 1f,
    modifier: Modifier = Modifier
) {
    TvStatusScrimPill(text = rememberTvClockText(), alpha = alpha, modifier = modifier)
}

private val TV_CLOCK_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")
private val TV_DOCK_CLOCK_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm")

package com.apexsports.app.ui.tv

import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexsports.app.domain.model.FavoriteTeam
import com.apexsports.app.domain.model.League
import com.apexsports.app.ui.components.BennysBrandIcon
import com.apexsports.app.ui.theme.TabularTextStyles

/**
 * Exact ScoreBoxTV persistent slim left icon rail (`48dp` wide) matching Videos 0, 1 & 2.
 * Pressing OK on the menu button (or navigating to the rail header) opens the full slide-over drawer
 * with Resume, Search, Home, Games, Networks, Channels, Replays, Multiview, Settings, Your teams,
 * Your leagues & channel count footer!
 */
@Composable
fun TvScoreBoxSlimRail(
    active: TvDestination,
    hasResume: Boolean,
    favoriteTeams: List<FavoriteTeam> = emptyList(),
    followedLeagues: List<League> = emptyList(),
    onOpenDrawer: () -> Unit,
    onAutoExpandOnLeft: () -> Unit = onOpenDrawer,
    onExitRight: () -> Unit = {},
    onResume: () -> Unit,
    onSelect: (TvDestination) -> Unit,
    onOpenTeam: (FavoriteTeam) -> Unit = {},
    onOpenLeague: (League) -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(TvTokens.SlimRailWidth)
            .fillMaxHeight()
            .background(TvTokens.RailBackground)
            .onFocusChanged { if (it.hasFocus) onAutoExpandOnLeft() }
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) {
                    false
                } else when (ev.key.nativeKeyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        // If the slim rail already owns focus, Left should always
                        // expand navigation rather than leave the remote stranded.
                        onOpenDrawer()
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        // Right is explicitly routed back to the owning screen.
                        onExitRight()
                        true
                    }
                    else -> false
                }
            }
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // Clean brand icon at top (click opens drawer; focusing opens ONLY on intentional Left press!)
        var brandFocused by remember { mutableStateOf(false) }
        Box(
            modifier = Modifier
                .size(34.dp)
                .tvFocusScale(brandFocused, 1.08f)
                .clip(RoundedCornerShape(10.dp))
                .background(if (brandFocused) TvTokens.FocusRing else Color.Transparent)
                .border(if (brandFocused) 2.dp else 0.dp, TvTokens.FocusRing, RoundedCornerShape(10.dp))
                .tvFocusableClick(
                    onClick = onOpenDrawer,
                    onFocusedChange = {
                        brandFocused = it
                        if (it) onAutoExpandOnLeft()
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            BennysBrandIcon(size = 26.dp)
        }
        if (hasResume) {
            TvSlimIconBtn(Icons.Rounded.PlayArrow, "Resume", false, tintOverride = TvTokens.Primary, onFocused = onAutoExpandOnLeft, onClick = onResume)
        }
        Spacer(Modifier.height(2.dp))
        TvSlimIconBtn(Icons.Rounded.Search, "Search", active == TvDestination.Search, onFocused = onAutoExpandOnLeft) { onSelect(TvDestination.Search) }
        TvSlimIconBtn(Icons.Rounded.Home, "Home", active == TvDestination.Home, onFocused = onAutoExpandOnLeft) { onSelect(TvDestination.Home) }
        TvSlimIconBtn(Icons.Rounded.CalendarMonth, "Games", active == TvDestination.AllLeagues || active is TvDestination.LeagueView || active == TvDestination.LiveNow || active == TvDestination.Upcoming, onFocused = onAutoExpandOnLeft) {
            onSelect(TvDestination.AllLeagues)
        }
        TvSlimIconBtn(Icons.Rounded.Tv, "Networks", active == TvDestination.Networks, onFocused = onAutoExpandOnLeft) { onSelect(TvDestination.Networks) }
        TvSlimIconBtn(Icons.Rounded.LiveTv, "Channels", active == TvDestination.LiveTv, onFocused = onAutoExpandOnLeft) { onSelect(TvDestination.LiveTv) }
        TvSlimIconBtn(Icons.Rounded.History, "Replays", active == TvDestination.Replays, onFocused = onAutoExpandOnLeft) { onSelect(TvDestination.Replays) }
        TvSlimIconBtn(Icons.Rounded.GridView, "Multiview", active == TvDestination.Multiview, onFocused = onAutoExpandOnLeft) { onSelect(TvDestination.Multiview) }
        TvSlimIconBtn(Icons.Rounded.Settings, "Settings", active == TvDestination.Settings, onFocused = onAutoExpandOnLeft) { onSelect(TvDestination.Settings) }

        if (favoriteTeams.isNotEmpty() || followedLeagues.isNotEmpty()) {
            HorizontalDivider(
                thickness = 0.75.dp,
                color = TvTokens.OutlineVariant.copy(alpha = 0.4f),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
            LazyColumn(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                items(favoriteTeams.take(6), key = { "slmt_${it.key}" }, contentType = { "slim_team" }) { team ->
                    var focused by remember { mutableStateOf(false) }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .tvFocusScale(focused, 1.08f)
                            .clip(CircleShape)
                            .background(if (focused) TvTokens.FocusRing else TvTokens.SurfaceContainerHigh.copy(alpha = 0.65f))
                            .border(if (focused) 2.dp else 0.dp, TvTokens.FocusRing, CircleShape)
                            .tvFocusableClick(onClick = { onOpenTeam(team) }, onFocusedChange = { focused = it }),
                        contentAlignment = Alignment.Center
                    ) {
                        TvSmallLogo(team.logoUrl, size = 20.dp, fallbackLabel = team.abbreviation)
                    }
                }
                items(followedLeagues.take(4), key = { "slml_${it.id}" }, contentType = { "slim_lg" }) { lg ->
                    var focused by remember { mutableStateOf(false) }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .tvFocusScale(focused, 1.08f)
                            .clip(CircleShape)
                            .background(if (focused) TvTokens.FocusRing else TvTokens.SurfaceContainerHigh.copy(alpha = 0.65f))
                            .border(if (focused) 2.dp else 0.dp, TvTokens.FocusRing, CircleShape)
                            .tvFocusableClick(onClick = { onOpenLeague(lg) }, onFocusedChange = { focused = it }),
                        contentAlignment = Alignment.Center
                    ) {
                        TvSmallLogo(lg.cdnLogoUrl, size = 20.dp, fallbackLabel = lg.label)
                    }
                }
            }
        } else {
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun TvSlimIconBtn(
    icon: ImageVector,
    desc: String,
    selected: Boolean,
    tintOverride: Color? = null,
    onFocused: () -> Unit = {},
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> TvTokens.FocusRing
        selected -> TvTokens.SurfaceContainerHighest
        else -> Color.Transparent
    }
    val fg = when {
        focused -> Color(0xFF0B0D14)
        tintOverride != null -> tintOverride
        selected -> TvTokens.OnSurface
        else -> TvTokens.OnSurfaceVariant.copy(alpha = 0.85f)
    }
    Box(
        modifier = Modifier
            .size(34.dp)
            .tvFocusScale(focused, 1.08f)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .tvFocusableClick(
                onClick = onClick,
                onFocusedChange = {
                    focused = it
                    if (it) onFocused()
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, desc, tint = fg, modifier = Modifier.size(19.dp))
    }
}

private val DrawerEaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * Animated ScoreBoxTV expanded slide-over sidebar drawer:
 * - Smooth GPU slide + alpha fade on open (220ms) and close (160ms)
 * - Scrim cross-fades cleanly without touching layout
 * - Auto-focuses the active nav item immediately on open so Up/Down ALWAYS work, and Right/Back closes cleanly!
 */
@Composable
fun TvScoreBoxExpandedDrawerOverlay(
    visible: Boolean,
    active: TvDestination,
    resumeChannelName: String?,
    favoriteTeams: List<FavoriteTeam>,
    followedLeagues: List<League>,
    totalChannelsCount: Int,
    onClose: () -> Unit,
    onResume: () -> Unit,
    onSelect: (TvDestination) -> Unit,
    onOpenTeam: (FavoriteTeam) -> Unit,
    onOpenLeague: (League) -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        // Scrim fade (click-only, never traps D-pad focus)
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(180, easing = DrawerEaseOut)),
            exit = fadeOut(tween(150, easing = FastOutLinearInEasing))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.50f))
                    // Pointer-only dismissal: a clickable scrim becomes a D-pad focus stop
                    // and can steal focus from the drawer or underlying screen.
                    .pointerInput(onClose) {
                        detectTapGestures(onTap = { onClose() })
                    }
            )
        }

        // Drawer panel slide + fade
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(
                initialOffsetX = { -it },
                animationSpec = tween(durationMillis = 220, easing = DrawerEaseOut)
            ) + fadeIn(tween(170, easing = DrawerEaseOut)),
            exit = slideOutHorizontally(
                targetOffsetX = { -it },
                animationSpec = tween(durationMillis = 160, easing = FastOutLinearInEasing)
            ) + fadeOut(tween(140, easing = FastOutLinearInEasing))
        ) {
            TvScoreBoxExpandedDrawer(
                active = active,
                resumeChannelName = resumeChannelName,
                favoriteTeams = favoriteTeams,
                followedLeagues = followedLeagues,
                totalChannelsCount = totalChannelsCount,
                onClose = onClose,
                onResume = onResume,
                onSelect = onSelect,
                onOpenTeam = onOpenTeam,
                onOpenLeague = onOpenLeague
            )
        }
    }
}

@Composable
fun TvScoreBoxExpandedDrawer(
    active: TvDestination,
    resumeChannelName: String?,
    favoriteTeams: List<FavoriteTeam>,
    followedLeagues: List<League>,
    totalChannelsCount: Int,
    onClose: () -> Unit,
    onResume: () -> Unit,
    onSelect: (TvDestination) -> Unit,
    onOpenTeam: (FavoriteTeam) -> Unit,
    onOpenLeague: (League) -> Unit
) {
    val initialFocus = remember { FocusRequester() }
    val drawerListState = rememberLazyListState()
    // A LazyColumn may not have composed the selected entry yet; scroll it into
    // view before requesting focus instead of silently losing the D-pad target.
    val selectedNavIndex = when (active) {
        TvDestination.Search -> 0
        TvDestination.Home, TvDestination.LiveNow, TvDestination.Upcoming, TvDestination.MyTeams -> 1
        TvDestination.AllLeagues, is TvDestination.LeagueView -> 2
        TvDestination.Networks -> 3
        TvDestination.LiveTv -> 4
        TvDestination.Replays -> 5
        TvDestination.Multiview -> 6
        TvDestination.Settings -> 7
        else -> 1
    } + if (resumeChannelName.isNullOrBlank()) 0 else 1
    LaunchedEffect(selectedNavIndex) {
        // Scroll only when the destination is not already visible, avoiding the
        // jump-to-top animation caused by unconditional scrollToItem on drawer open.
        val visible = drawerListState.layoutInfo.visibleItemsInfo.any { it.index == selectedNavIndex }
        if (!visible) drawerListState.scrollToItem(selectedNavIndex)
        withFrameNanos { }
        withFrameNanos { }
        runCatching { initialFocus.requestFocus() }
    }

    Column(
        modifier = Modifier
            .width(TvTokens.ExpandedRailWidth)
            .fillMaxHeight()
            .background(Color(0xFA0E1018))
            .border(1.dp, TvTokens.OutlineVariant.copy(alpha = 0.45f))
            .focusGroup()
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown && ev.key.nativeKeyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    onClose()
                    true
                } else false
            }
            .padding(horizontal = 14.dp, vertical = 16.dp)
    ) {
            // Brand header: "Benny's" + yellow "Matches" pill
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(TvTokens.PrimaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    BennysBrandIcon(size = 24.dp)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Benny's", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = TvTokens.OnSurface)
                    Text(
                        text = "Matches",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFF11131B),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFFFACC15))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            LazyColumn(
                state = drawerListState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (!resumeChannelName.isNullOrBlank()) {
                    item(key = "dr_resume") {
                        TvDrawerNavItem(
                            label = "Resume",
                            subtitle = resumeChannelName,
                            icon = Icons.Rounded.PlayArrow,
                            selected = false,
                            onClick = { onClose(); onResume() }
                        )
                    }
                }
                item(key = "dr_search") {
                    TvDrawerNavItem(
                        "Search",
                        icon = Icons.Rounded.Search,
                        selected = active == TvDestination.Search,
                        modifier = if (active == TvDestination.Search) Modifier.focusRequester(initialFocus) else Modifier
                    ) { onClose(); onSelect(TvDestination.Search) }
                }
                item(key = "dr_home") {
                    TvDrawerNavItem(
                        "Home",
                        icon = Icons.Rounded.Home,
                        selected = active == TvDestination.Home,
                        modifier = if (active == TvDestination.Home || active == TvDestination.LiveNow || active == TvDestination.Upcoming || active == TvDestination.MyTeams) Modifier.focusRequester(initialFocus) else Modifier
                    ) { onClose(); onSelect(TvDestination.Home) }
                }
                item(key = "dr_games") {
                    TvDrawerNavItem(
                        "Games",
                        icon = Icons.Rounded.CalendarMonth,
                        selected = active == TvDestination.AllLeagues || active is TvDestination.LeagueView,
                        modifier = if (active == TvDestination.AllLeagues || active is TvDestination.LeagueView) Modifier.focusRequester(initialFocus) else Modifier
                    ) { onClose(); onSelect(TvDestination.AllLeagues) }
                }
                item(key = "dr_networks") {
                    TvDrawerNavItem(
                        "Networks",
                        icon = Icons.Rounded.Tv,
                        selected = active == TvDestination.Networks,
                        modifier = if (active == TvDestination.Networks) Modifier.focusRequester(initialFocus) else Modifier
                    ) { onClose(); onSelect(TvDestination.Networks) }
                }
                item(key = "dr_channels") {
                    TvDrawerNavItem(
                        "Channels",
                        icon = Icons.Rounded.LiveTv,
                        selected = active == TvDestination.LiveTv,
                        modifier = if (active == TvDestination.LiveTv) Modifier.focusRequester(initialFocus) else Modifier
                    ) { onClose(); onSelect(TvDestination.LiveTv) }
                }
                item(key = "dr_replays") {
                    TvDrawerNavItem(
                        "Replays",
                        icon = Icons.Rounded.History,
                        selected = active == TvDestination.Replays,
                        modifier = if (active == TvDestination.Replays) Modifier.focusRequester(initialFocus) else Modifier
                    ) { onClose(); onSelect(TvDestination.Replays) }
                }
                item(key = "dr_multi") {
                    TvDrawerNavItem(
                        "Multiview",
                        icon = Icons.Rounded.GridView,
                        selected = active == TvDestination.Multiview,
                        modifier = if (active == TvDestination.Multiview) Modifier.focusRequester(initialFocus) else Modifier
                    ) { onClose(); onSelect(TvDestination.Multiview) }
                }
                item(key = "dr_settings") {
                    TvDrawerNavItem(
                        "Settings",
                        icon = Icons.Rounded.Settings,
                        selected = active == TvDestination.Settings,
                        modifier = if (active == TvDestination.Settings) Modifier.focusRequester(initialFocus) else Modifier
                    ) { onClose(); onSelect(TvDestination.Settings) }
                }

                if (favoriteTeams.isNotEmpty()) {
                    item(key = "dr_teams_hdr") {
                        Column(Modifier.padding(top = 12.dp, bottom = 4.dp)) {
                            HorizontalDivider(thickness = 0.75.dp, color = TvTokens.OutlineVariant.copy(alpha = 0.5f))
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Your teams",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TvTokens.OnSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                        }
                    }
                    items(favoriteTeams.take(8), key = { "drt_${it.key}" }) { team ->
                        var focused by remember { mutableStateOf(false) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (focused) TvTokens.FocusRing else Color.Transparent)
                                .tvFocusableClick(
                                    onClick = { onClose(); onOpenTeam(team) },
                                    onFocusedChange = { focused = it }
                                )
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TvSmallLogo(team.logoUrl, size = 20.dp, fallbackLabel = team.abbreviation)
                            Text(
                                text = team.displayName.substringAfterLast(" ").ifBlank { team.displayName },
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (focused) Color(0xFF0B0D14) else TvTokens.OnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (followedLeagues.isNotEmpty()) {
                    item(key = "dr_lg_hdr") {
                        Column(Modifier.padding(top = 12.dp, bottom = 4.dp)) {
                            HorizontalDivider(thickness = 0.75.dp, color = TvTokens.OutlineVariant.copy(alpha = 0.5f))
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Your leagues",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TvTokens.OnSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                        }
                    }
                    items(followedLeagues.take(8), key = { "drl_${it.id}" }) { lg ->
                        var focused by remember { mutableStateOf(false) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (focused) TvTokens.FocusRing else Color.Transparent)
                                .tvFocusableClick(
                                    onClick = { onClose(); onOpenLeague(lg) },
                                    onFocusedChange = { focused = it }
                                )
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TvSmallLogo(lg.cdnLogoUrl, size = 20.dp, fallbackLabel = lg.label)
                            Text(
                                text = lg.label,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (focused) Color(0xFF0B0D14) else TvTokens.OnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 0.75.dp, color = TvTokens.OutlineVariant.copy(alpha = 0.5f))
            Text(
                text = "%,d channels".format(totalChannelsCount),
                style = TabularTextStyles.clock,
                fontSize = 11.5.sp,
                color = TvTokens.OnSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
            )
    }
}

@Composable
private fun TvDrawerNavItem(
    label: String,
    subtitle: String? = null,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> TvTokens.FocusRing
        selected -> TvTokens.SurfaceContainerHighest
        else -> Color.Transparent
    }
    val fg = if (focused) Color(0xFF0B0D14) else TvTokens.OnSurface
    Row(
        modifier = modifier
            .fillMaxWidth()
            .tvFocusScale(focused, 1.02f)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) TvTokens.FocusRing else Color.Transparent,
                shape = RoundedCornerShape(10.dp)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, label, tint = fg, modifier = Modifier.size(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.SemiBold,
                color = fg,
                maxLines = 1
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 10.5.sp,
                    color = if (focused) Color(0xFF0B0D14).copy(alpha = 0.65f) else TvTokens.OnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

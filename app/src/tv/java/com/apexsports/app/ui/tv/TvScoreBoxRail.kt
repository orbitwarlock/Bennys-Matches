package com.apexsports.app.ui.tv

import android.view.KeyEvent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexsports.app.domain.model.FavoriteTeam
import com.apexsports.app.domain.model.League
import com.apexsports.app.ui.components.BennysBrandIcon
import com.apexsports.app.ui.theme.TabularTextStyles

private val DrawerEaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * Single unified ScoreBox-style left navigation rail/drawer.
 *
 * Collapsed (`48dp`) and expanded (`236dp`) share the EXACT same composable,
 * themed background (`TvTokens.RailBackground`), `LazyColumn`, scroll position,
 * item ordering, and icon geometry (every icon center stays anchored at `x = 24dp`).
 *
 * Focus safety:
 * - While `expanded == true`, `focusProperties { exit = { FocusRequester.Cancel } }`
 *   prevents Compose 2D search from escaping behind the drawer.
 * - `DPAD_UP` at the first item (`Resume` or `Search`) and `DPAD_DOWN` at the
 *   last focusable item are explicitly consumed so focus never jumps out of the rail.
 * - `DPAD_RIGHT` collapses the drawer and hands focus back to the underlying screen.
 * - The brand header is pointer-only so `Search` (or `Resume`) is always the true top D-pad item.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TvScoreBoxUnifiedRail(
    expanded: Boolean,
    active: TvDestination,
    resumeChannelName: String?,
    favoriteTeams: List<FavoriteTeam>,
    followedLeagues: List<League>,
    totalChannelsCount: Int,
    onOpenDrawer: () -> Unit,
    onAutoExpandOnLeft: () -> Unit = onOpenDrawer,
    onClose: () -> Unit,
    onExitRight: () -> Unit,
    onResume: () -> Unit,
    onSelect: (TvDestination) -> Unit,
    onOpenTeam: (FavoriteTeam) -> Unit,
    onOpenLeague: (League) -> Unit,
    modifier: Modifier = Modifier
) {
    val expandProgress by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (expanded) 210 else 160,
            easing = DrawerEaseOut
        ),
        label = "tv_rail_expand"
    )
    val labelAlpha = ((expandProgress - 0.12f) / 0.88f).coerceIn(0f, 1f)
    val showExpandedChrome = expanded || expandProgress > 0.02f
    val railWidth = TvTokens.SlimRailWidth +
        (TvTokens.ExpandedRailWidth - TvTokens.SlimRailWidth) * expandProgress

    val listState = rememberLazyListState()
    val activeItemFocus = remember { FocusRequester() }
    var focusedItemIndex by remember { mutableIntStateOf(-1) }

    val hasResume = !resumeChannelName.isNullOrBlank()
    val shownTeams = remember(favoriteTeams) { favoriteTeams.take(8) }
    val shownLeagues = remember(followedLeagues) { followedLeagues.take(8) }

    val navBase = if (hasResume) 1 else 0
    val teamsBase = navBase + 8
    val leaguesBase = teamsBase + shownTeams.size
    val lastFocusableIndex = (leaguesBase + shownLeagues.size - 1).coerceAtLeast(navBase + 7)

    // Scroll index inside LazyColumn (accounts for non-focusable section headers).
    val selectedLazyIndex = when (active) {
        TvDestination.Search -> navBase + 0
        TvDestination.Home, TvDestination.LiveNow, TvDestination.Upcoming, TvDestination.MyTeams -> navBase + 1
        TvDestination.AllLeagues, is TvDestination.LeagueView -> navBase + 2
        TvDestination.Networks -> navBase + 3
        TvDestination.LiveTv -> navBase + 4
        TvDestination.Replays -> navBase + 5
        TvDestination.Multiview -> navBase + 6
        TvDestination.Settings -> navBase + 7
        else -> navBase + 1
    }

    LaunchedEffect(expanded) {
        if (expanded) {
            val isVisible = listState.layoutInfo.visibleItemsInfo.any { it.index == selectedLazyIndex }
            if (!isVisible) {
                listState.scrollToItem(selectedLazyIndex)
            }
            withFrameNanos { }
            withFrameNanos { }
            runCatching { activeItemFocus.requestFocus() }
        }
    }

    val handleItemFocus: (Int, Boolean) -> Unit = { idx, isFocused ->
        if (isFocused) {
            focusedItemIndex = idx
            if (!expanded) onAutoExpandOnLeft()
        } else if (focusedItemIndex == idx) {
            focusedItemIndex = -1
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Pointer-only scrim that fades in as the single rail widens (never a D-pad focus stop).
        if (showExpandedChrome) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.50f * expandProgress))
                    .pointerInput(onClose) {
                        detectTapGestures(onTap = { if (expanded) onClose() })
                    }
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(railWidth)
                .fillMaxHeight()
                .background(
                    TvTokens.RailBackground.copy(
                        alpha = 1f - (0.03f * expandProgress)
                    )
                )
                .border(
                    width = if (expandProgress > 0.02f) 1.dp else 0.dp,
                    color = TvTokens.OutlineVariant.copy(alpha = 0.45f * expandProgress),
                    shape = RoundedCornerShape(0.dp)
                )
                .clipToBounds()
                .focusProperties {
                    exit = {
                        if (expanded) FocusRequester.Cancel else FocusRequester.Default
                    }
                }
                .focusGroup()
                .onFocusChanged { state ->
                    if (state.hasFocus && !expanded) {
                        onAutoExpandOnLeft()
                    }
                }
                .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) {
                        false
                    } else when (ev.key.nativeKeyCode) {
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            if (expanded) onClose() else onExitRight()
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            if (!expanded) {
                                onOpenDrawer()
                            }
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_UP -> {
                            if (focusedItemIndex <= 0) {
                                if (expanded && focusedItemIndex < 0) {
                                    runCatching { activeItemFocus.requestFocus() }
                                }
                                true
                            } else {
                                false
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            if (focusedItemIndex >= lastFocusableIndex) {
                                true
                            } else if (expanded && focusedItemIndex < 0) {
                                runCatching { activeItemFocus.requestFocus() }
                                true
                            } else {
                                false
                            }
                        }
                        else -> false
                    }
                }
                .padding(horizontal = 7.dp, vertical = 12.dp)
        ) {
            // Brand header (pointer-only toggle so Search/Resume is always the top D-pad stop).
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .pointerInput(expanded, onOpenDrawer, onClose) {
                        detectTapGestures(onTap = { if (expanded) onClose() else onOpenDrawer() })
                    }
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (showExpandedChrome) TvTokens.PrimaryContainer.copy(alpha = expandProgress) else Color.Transparent),
                    contentAlignment = Alignment.Center
                ) {
                    BennysBrandIcon(size = 24.dp)
                }
                if (showExpandedChrome) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .padding(start = 10.dp)
                            .graphicsLayer { alpha = labelAlpha }
                    ) {
                        Text(
                            text = "Benny's",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TvTokens.OnSurface,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "Matches",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            color = Color(0xFF11131B),
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFFFACC15))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Single shared LazyColumn for BOTH collapsed and expanded states.
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (hasResume) {
                    item(key = "nav_resume") {
                        TvUnifiedNavItem(
                            label = "Resume",
                            subtitle = resumeChannelName,
                            icon = Icons.Rounded.PlayArrow,
                            selected = false,
                            tintOverride = TvTokens.Primary,
                            labelAlpha = labelAlpha,
                            showLabel = showExpandedChrome,
                            onFocusedChange = { handleItemFocus(0, it) },
                            onClick = { onClose(); onResume() }
                        )
                    }
                }
                item(key = "nav_search") {
                    TvUnifiedNavItem(
                        label = "Search",
                        icon = Icons.Rounded.Search,
                        selected = active == TvDestination.Search,
                        labelAlpha = labelAlpha,
                        showLabel = showExpandedChrome,
                        modifier = if (active == TvDestination.Search) Modifier.focusRequester(activeItemFocus) else Modifier,
                        onFocusedChange = { handleItemFocus(navBase + 0, it) },
                        onClick = { onClose(); onSelect(TvDestination.Search) }
                    )
                }
                item(key = "nav_home") {
                    val isHomeGroup = active == TvDestination.Home ||
                        active == TvDestination.LiveNow ||
                        active == TvDestination.Upcoming ||
                        active == TvDestination.MyTeams
                    TvUnifiedNavItem(
                        label = "Home",
                        icon = Icons.Rounded.Home,
                        selected = active == TvDestination.Home,
                        labelAlpha = labelAlpha,
                        showLabel = showExpandedChrome,
                        modifier = if (isHomeGroup) Modifier.focusRequester(activeItemFocus) else Modifier,
                        onFocusedChange = { handleItemFocus(navBase + 1, it) },
                        onClick = { onClose(); onSelect(TvDestination.Home) }
                    )
                }
                item(key = "nav_games") {
                    val isGamesGroup = active == TvDestination.AllLeagues || active is TvDestination.LeagueView
                    TvUnifiedNavItem(
                        label = "Games",
                        icon = Icons.Rounded.CalendarMonth,
                        selected = isGamesGroup,
                        labelAlpha = labelAlpha,
                        showLabel = showExpandedChrome,
                        modifier = if (isGamesGroup) Modifier.focusRequester(activeItemFocus) else Modifier,
                        onFocusedChange = { handleItemFocus(navBase + 2, it) },
                        onClick = { onClose(); onSelect(TvDestination.AllLeagues) }
                    )
                }
                item(key = "nav_networks") {
                    TvUnifiedNavItem(
                        label = "Networks",
                        icon = Icons.Rounded.Tv,
                        selected = active == TvDestination.Networks,
                        labelAlpha = labelAlpha,
                        showLabel = showExpandedChrome,
                        modifier = if (active == TvDestination.Networks) Modifier.focusRequester(activeItemFocus) else Modifier,
                        onFocusedChange = { handleItemFocus(navBase + 3, it) },
                        onClick = { onClose(); onSelect(TvDestination.Networks) }
                    )
                }
                item(key = "nav_channels") {
                    TvUnifiedNavItem(
                        label = "Channels",
                        icon = Icons.Rounded.LiveTv,
                        selected = active == TvDestination.LiveTv,
                        labelAlpha = labelAlpha,
                        showLabel = showExpandedChrome,
                        modifier = if (active == TvDestination.LiveTv) Modifier.focusRequester(activeItemFocus) else Modifier,
                        onFocusedChange = { handleItemFocus(navBase + 4, it) },
                        onClick = { onClose(); onSelect(TvDestination.LiveTv) }
                    )
                }
                item(key = "nav_replays") {
                    TvUnifiedNavItem(
                        label = "Replays",
                        icon = Icons.Rounded.History,
                        selected = active == TvDestination.Replays,
                        labelAlpha = labelAlpha,
                        showLabel = showExpandedChrome,
                        modifier = if (active == TvDestination.Replays) Modifier.focusRequester(activeItemFocus) else Modifier,
                        onFocusedChange = { handleItemFocus(navBase + 5, it) },
                        onClick = { onClose(); onSelect(TvDestination.Replays) }
                    )
                }
                item(key = "nav_multi") {
                    TvUnifiedNavItem(
                        label = "Multiview",
                        icon = Icons.Rounded.GridView,
                        selected = active == TvDestination.Multiview,
                        labelAlpha = labelAlpha,
                        showLabel = showExpandedChrome,
                        modifier = if (active == TvDestination.Multiview) Modifier.focusRequester(activeItemFocus) else Modifier,
                        onFocusedChange = { handleItemFocus(navBase + 6, it) },
                        onClick = { onClose(); onSelect(TvDestination.Multiview) }
                    )
                }
                item(key = "nav_settings") {
                    TvUnifiedNavItem(
                        label = "Settings",
                        icon = Icons.Rounded.Settings,
                        selected = active == TvDestination.Settings,
                        labelAlpha = labelAlpha,
                        showLabel = showExpandedChrome,
                        modifier = if (active == TvDestination.Settings) Modifier.focusRequester(activeItemFocus) else Modifier,
                        onFocusedChange = { handleItemFocus(navBase + 7, it) },
                        onClick = { onClose(); onSelect(TvDestination.Settings) }
                    )
                }

                if (shownTeams.isNotEmpty()) {
                    item(key = "nav_teams_hdr") {
                        Column(modifier = Modifier.padding(top = 8.dp, bottom = 3.dp)) {
                            HorizontalDivider(
                                thickness = 0.75.dp,
                                color = TvTokens.OutlineVariant.copy(alpha = 0.45f),
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            if (showExpandedChrome) {
                                Text(
                                    text = "Your teams",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TvTokens.OnSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .padding(start = 8.dp, top = 7.dp, bottom = 2.dp)
                                        .graphicsLayer { alpha = labelAlpha }
                                )
                            }
                        }
                    }
                    itemsIndexed(shownTeams, key = { _, team -> "navt_${team.key}" }, contentType = { _, _ -> "nav_team" }) { i, team ->
                        TvUnifiedLogoItem(
                            label = team.displayName.substringAfterLast(" ").ifBlank { team.displayName },
                            logoUrl = team.logoUrl,
                            fallbackLabel = team.abbreviation,
                            labelAlpha = labelAlpha,
                            showLabel = showExpandedChrome,
                            onFocusedChange = { handleItemFocus(teamsBase + i, it) },
                            onClick = { onClose(); onOpenTeam(team) }
                        )
                    }
                }

                if (shownLeagues.isNotEmpty()) {
                    item(key = "nav_lg_hdr") {
                        Column(modifier = Modifier.padding(top = 8.dp, bottom = 3.dp)) {
                            HorizontalDivider(
                                thickness = 0.75.dp,
                                color = TvTokens.OutlineVariant.copy(alpha = 0.45f),
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            if (showExpandedChrome) {
                                Text(
                                    text = "Your leagues",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TvTokens.OnSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .padding(start = 8.dp, top = 7.dp, bottom = 2.dp)
                                        .graphicsLayer { alpha = labelAlpha }
                                )
                            }
                        }
                    }
                    itemsIndexed(shownLeagues, key = { _, lg -> "navl_${lg.id}" }, contentType = { _, _ -> "nav_lg" }) { i, lg ->
                        TvUnifiedLogoItem(
                            label = lg.label,
                            logoUrl = lg.cdnLogoUrl,
                            fallbackLabel = lg.label,
                            labelAlpha = labelAlpha,
                            showLabel = showExpandedChrome,
                            onFocusedChange = { handleItemFocus(leaguesBase + i, it) },
                            onClick = { onClose(); onOpenLeague(lg) }
                        )
                    }
                }
            }

            if (showExpandedChrome) {
                HorizontalDivider(
                    thickness = 0.75.dp,
                    color = TvTokens.OutlineVariant.copy(alpha = 0.45f * expandProgress)
                )
                Text(
                    text = "%,d channels".format(totalChannelsCount),
                    style = TabularTextStyles.clock,
                    fontSize = 11.5.sp,
                    color = TvTokens.OnSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                        .graphicsLayer { alpha = labelAlpha }
                )
            }
        }
    }
}

@Composable
private fun TvUnifiedNavItem(
    label: String,
    subtitle: String? = null,
    icon: ImageVector,
    selected: Boolean,
    tintOverride: Color? = null,
    labelAlpha: Float,
    showLabel: Boolean,
    modifier: Modifier = Modifier,
    onFocusedChange: (Boolean) -> Unit,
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
        else -> TvTokens.OnSurfaceVariant.copy(alpha = 0.88f)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(if (!subtitle.isNullOrBlank() && showLabel) 44.dp else 36.dp)
            .tvFocusScale(focused, 1.02f)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) TvTokens.FocusRing else Color.Transparent,
                shape = RoundedCornerShape(10.dp)
            )
            .tvFocusableClick(
                onClick = onClick,
                onFocusedChange = {
                    focused = it
                    onFocusedChange(it)
                }
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Fixed 34dp leading slot keeps every icon center locked at x = 24dp collapsed & expanded.
        Box(
            modifier = Modifier
                .width(34.dp)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, label, tint = fg, modifier = Modifier.size(19.dp))
        }
        if (showLabel) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 6.dp, end = 10.dp)
                    .graphicsLayer { alpha = labelAlpha }
            ) {
                Text(
                    text = label,
                    fontSize = 14.sp,
                    fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.SemiBold,
                    color = fg,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 10.5.sp,
                        color = if (focused) Color(0xFF0B0D14).copy(alpha = 0.65f) else TvTokens.OnSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun TvUnifiedLogoItem(
    label: String,
    logoUrl: String?,
    fallbackLabel: String,
    labelAlpha: Float,
    showLabel: Boolean,
    onFocusedChange: (Boolean) -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = if (focused) TvTokens.FocusRing else Color.Transparent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .tvFocusableClick(
                onClick = onClick,
                onFocusedChange = {
                    focused = it
                    onFocusedChange(it)
                }
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(34.dp)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            TvSmallLogo(logoUrl, size = 20.dp, fallbackLabel = fallbackLabel)
        }
        if (showLabel) {
            Text(
                text = label,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (focused) Color(0xFF0B0D14) else TvTokens.OnSurface,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 6.dp, end = 10.dp)
                    .graphicsLayer { alpha = labelAlpha }
            )
        }
    }
}

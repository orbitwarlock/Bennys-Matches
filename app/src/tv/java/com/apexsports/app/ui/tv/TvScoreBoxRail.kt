package com.apexsports.app.ui.tv

import android.view.KeyEvent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexsports.app.domain.model.FavoriteTeam
import com.apexsports.app.domain.model.League
import com.apexsports.app.ui.components.BennysBrandIcon
import com.apexsports.app.ui.theme.TabularTextStyles

private val DrawerEaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val RailItemLeadingWidth = 34.dp
private val RailItemCornerRadius = 10.dp

/**
 * Single unified ScoreBox-style left navigation rail/drawer tuned for locked 60fps on Onn 4K TV.
 *
 * Performance design:
 * - Measured ONCE at fixed `ExpandedRailWidth` (`236dp`) — zero per-frame width/layout animation.
 * - `Animatable` progress (`0f..1f`) is NEVER read during composition or layout; only inside
 *   `drawWithContent` (right-edge `clipRect` + border), `drawBehind` (morphing pill background),
 *   and `graphicsLayer` (scrim & label alpha). Zero recompositions per animation frame!
 * - `layout` reports `48dp` when collapsed so the outer container never overlaps screen content.
 * - Collapsed and expanded share the exact same themed `TvTokens.RailBackground`, `LazyColumn`,
 *   scroll position, item ordering, and icon anchor (`x = 24dp`).
 *
 * Focus safety:
 * - `allowEnterFromContent` prevents stray Up/Down moves on Home from accidentally hitting the rail.
 * - While `expanded == true`, `exit = Cancel` + clamped Up/Down edges keep focus strictly inside
 *   the rail until `DPAD_RIGHT` or `Back` closes it.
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
    onClose: () -> Unit,
    onExitRight: () -> Unit,
    onResume: () -> Unit,
    onSelect: (TvDestination) -> Unit,
    onOpenTeam: (FavoriteTeam) -> Unit,
    onOpenLeague: (League) -> Unit,
    modifier: Modifier = Modifier
) {
    // Pure Draw/Layer animation state: never read in composition or layout!
    val expandAnim = remember { Animatable(if (expanded) 1f else 0f) }
    val progressProvider: () -> Float = remember(expandAnim) { { expandAnim.value } }
    // Synchronous ref (zero Compose frame lag!) flipped inside focusProperties.enter when DPAD_LEFT crosses into the rail.
    val pendingLeftOpen = remember { booleanArrayOf(false) }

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
            runCatching { activeItemFocus.requestFocus() }
        }
        expandAnim.animateTo(
            targetValue = if (expanded) 1f else 0f,
            animationSpec = tween(
                durationMillis = if (expanded) 170 else 130,
                easing = DrawerEaseOut
            )
        )
    }

    val handleItemFocus: (Int, Boolean) -> Unit = remember(expanded, onOpenDrawer) {
        { idx, isFocused ->
            if (isFocused) {
                focusedItemIndex = idx
                if (!expanded && pendingLeftOpen[0]) {
                    pendingLeftOpen[0] = false
                    onOpenDrawer()
                }
            } else if (focusedItemIndex == idx) {
                focusedItemIndex = -1
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Always-mounted GPU-only scrim: 0ms cost at alpha 0f, zero recomposition per frame.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progressProvider() * 0.50f }
                .background(Color.Black)
                .then(
                    if (expanded) {
                        Modifier.pointerInput(onClose) {
                            detectTapGestures(onTap = { onClose() })
                        }
                    } else {
                        Modifier
                    }
                )
        )

        // Outer layout reports 48dp when collapsed and 236dp when expanded, while the inner
        // panel stays measured ONCE at 236dp and smoothly clips in the Draw phase.
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .layout { measurable, constraints ->
                    val expandedPx = TvTokens.ExpandedRailWidth.roundToPx()
                    val slimPx = TvTokens.SlimRailWidth.roundToPx()
                    val placeable = measurable.measure(
                        constraints.copy(minWidth = expandedPx, maxWidth = expandedPx)
                    )
                    val reportedWidth = if (expanded) expandedPx else slimPx
                    layout(reportedWidth, placeable.height) {
                        placeable.placeRelative(0, 0)
                    }
                }
        ) {
            Column(
                modifier = Modifier
                    .width(TvTokens.ExpandedRailWidth)
                    .fillMaxHeight()
                    .drawWithContent {
                        val p = progressProvider()
                        val slimPx = TvTokens.SlimRailWidth.toPx()
                        val visibleRight = slimPx + (size.width - slimPx) * p
                        clipRect(left = 0f, top = 0f, right = visibleRight, bottom = size.height) {
                            this@drawWithContent.drawContent()
                        }
                        if (p > 0.01f) {
                            val strokeW = 1.dp.toPx()
                            drawLine(
                                color = TvTokens.OutlineVariant.copy(alpha = 0.45f * p),
                                start = Offset(visibleRight - strokeW * 0.5f, 0f),
                                end = Offset(visibleRight - strokeW * 0.5f, size.height),
                                strokeWidth = strokeW
                            )
                        }
                    }
                    .background(TvTokens.RailBackground)
                    .focusProperties {
                        enter = { direction ->
                            if (expanded) {
                                FocusRequester.Default
                            } else if (direction == FocusDirection.Left) {
                                // Synchronous same-frame check: FIRST Left press always enters & opens the rail immediately!
                                pendingLeftOpen[0] = true
                                FocusRequester.Default
                            } else {
                                FocusRequester.Cancel
                            }
                        }
                        exit = {
                            if (expanded) FocusRequester.Cancel else FocusRequester.Default
                        }
                    }
                    .focusGroup()
                    .onFocusChanged { state ->
                        if (state.hasFocus && !expanded && pendingLeftOpen[0]) {
                            pendingLeftOpen[0] = false
                            onOpenDrawer()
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
                                if (!expanded) onOpenDrawer()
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
                            .drawBehind {
                                val p = progressProvider()
                                if (p > 0.01f) {
                                    drawRoundRect(
                                        color = TvTokens.PrimaryContainer.copy(alpha = p),
                                        cornerRadius = CornerRadius(9.dp.toPx(), 9.dp.toPx())
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        BennysBrandIcon(size = 24.dp)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .padding(start = 10.dp)
                            .graphicsLayer {
                                alpha = ((progressProvider() - 0.08f) / 0.92f).coerceIn(0f, 1f)
                            }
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
                                progressProvider = progressProvider,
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
                            progressProvider = progressProvider,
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
                            progressProvider = progressProvider,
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
                            progressProvider = progressProvider,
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
                            progressProvider = progressProvider,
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
                            progressProvider = progressProvider,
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
                            progressProvider = progressProvider,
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
                            progressProvider = progressProvider,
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
                            progressProvider = progressProvider,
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
                                Text(
                                    text = "Your teams",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TvTokens.OnSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .padding(start = 8.dp, top = 7.dp, bottom = 2.dp)
                                        .graphicsLayer {
                                            alpha = ((progressProvider() - 0.08f) / 0.92f).coerceIn(0f, 1f)
                                        }
                                )
                            }
                        }
                        itemsIndexed(shownTeams, key = { _, team -> "navt_${team.key}" }, contentType = { _, _ -> "nav_team" }) { i, team ->
                            TvUnifiedLogoItem(
                                label = team.displayName.substringAfterLast(" ").ifBlank { team.displayName },
                                logoUrl = team.logoUrl,
                                fallbackLabel = team.abbreviation,
                                progressProvider = progressProvider,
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
                                Text(
                                    text = "Your leagues",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TvTokens.OnSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .padding(start = 8.dp, top = 7.dp, bottom = 2.dp)
                                        .graphicsLayer {
                                            alpha = ((progressProvider() - 0.08f) / 0.92f).coerceIn(0f, 1f)
                                        }
                                )
                            }
                        }
                        itemsIndexed(shownLeagues, key = { _, lg -> "navl_${lg.id}" }, contentType = { _, _ -> "nav_lg" }) { i, lg ->
                            TvUnifiedLogoItem(
                                label = lg.label,
                                logoUrl = lg.cdnLogoUrl,
                                fallbackLabel = lg.label,
                                progressProvider = progressProvider,
                                onFocusedChange = { handleItemFocus(leaguesBase + i, it) },
                                onClick = { onClose(); onOpenLeague(lg) }
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.graphicsLayer {
                        alpha = ((progressProvider() - 0.08f) / 0.92f).coerceIn(0f, 1f)
                    }
                ) {
                    HorizontalDivider(
                        thickness = 0.75.dp,
                        color = TvTokens.OutlineVariant.copy(alpha = 0.45f)
                    )
                    Text(
                        text = "%,d channels".format(totalChannelsCount),
                        style = TabularTextStyles.clock,
                        fontSize = 11.5.sp,
                        color = TvTokens.OnSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                    )
                }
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
    progressProvider: () -> Float,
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
        focused -> TvTokens.FocusRingText
        tintOverride != null -> tintOverride
        selected -> TvTokens.OnSurface
        else -> TvTokens.OnSurfaceVariant.copy(alpha = 0.88f)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(if (!subtitle.isNullOrBlank()) 42.dp else 36.dp)
            .drawBehind {
                if (bg != Color.Transparent) {
                    val p = progressProvider()
                    val collapsedW = RailItemLeadingWidth.toPx()
                    val pillW = collapsedW + (size.width - collapsedW) * p
                    val radius = RailItemCornerRadius.toPx()
                    drawRoundRect(
                        color = bg,
                        topLeft = Offset.Zero,
                        size = Size(pillW, size.height),
                        cornerRadius = CornerRadius(radius, radius)
                    )
                    if (focused) {
                        val stroke = 2.dp.toPx()
                        drawRoundRect(
                            color = TvTokens.FocusRing,
                            topLeft = Offset(stroke * 0.5f, stroke * 0.5f),
                            size = Size(pillW - stroke, size.height - stroke),
                            cornerRadius = CornerRadius(radius, radius),
                            style = Stroke(width = stroke)
                        )
                    }
                }
            }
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
                .width(RailItemLeadingWidth)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, label, tint = fg, modifier = Modifier.size(19.dp))
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 6.dp, end = 10.dp)
                .graphicsLayer {
                    alpha = ((progressProvider() - 0.08f) / 0.92f).coerceIn(0f, 1f)
                }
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
                    color = if (focused) TvTokens.FocusRingText.copy(alpha = 0.72f) else TvTokens.OnSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun TvUnifiedLogoItem(
    label: String,
    logoUrl: String?,
    fallbackLabel: String,
    progressProvider: () -> Float,
    onFocusedChange: (Boolean) -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .drawBehind {
                if (focused) {
                    val p = progressProvider()
                    val collapsedW = RailItemLeadingWidth.toPx()
                    val pillW = collapsedW + (size.width - collapsedW) * p
                    val radius = RailItemCornerRadius.toPx()
                    drawRoundRect(
                        color = TvTokens.FocusRing,
                        topLeft = Offset.Zero,
                        size = Size(pillW, size.height),
                        cornerRadius = CornerRadius(radius, radius)
                    )
                }
            }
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
                .width(RailItemLeadingWidth)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            TvSmallLogo(logoUrl, size = 20.dp, fallbackLabel = fallbackLabel)
        }
        Text(
            text = label,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (focused) TvTokens.FocusRingText else TvTokens.OnSurface,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = 6.dp, end = 10.dp)
                .graphicsLayer {
                    alpha = ((progressProvider() - 0.08f) / 0.92f).coerceIn(0f, 1f)
                }
        )
    }
}

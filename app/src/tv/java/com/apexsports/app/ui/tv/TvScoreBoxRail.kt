package com.apexsports.app.ui.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        TvSlimIconBtn(Icons.Rounded.Menu, "Open menu", false, onClick = onOpenDrawer)
        if (hasResume) {
            TvSlimIconBtn(Icons.Rounded.PlayArrow, "Resume", false, tintOverride = TvTokens.Primary, onClick = onResume)
        }
        Spacer(Modifier.height(2.dp))
        TvSlimIconBtn(Icons.Rounded.Search, "Search", active == TvDestination.Search) { onSelect(TvDestination.Search) }
        TvSlimIconBtn(Icons.Rounded.Home, "Home", active == TvDestination.Home) { onSelect(TvDestination.Home) }
        TvSlimIconBtn(Icons.Rounded.CalendarMonth, "Games", active == TvDestination.AllLeagues || active is TvDestination.LeagueView || active == TvDestination.LiveNow || active == TvDestination.Upcoming) {
            onSelect(TvDestination.AllLeagues)
        }
        TvSlimIconBtn(Icons.Rounded.Tv, "Networks", active == TvDestination.Networks) { onSelect(TvDestination.Networks) }
        TvSlimIconBtn(Icons.Rounded.LiveTv, "Channels", active == TvDestination.LiveTv) { onSelect(TvDestination.LiveTv) }
        TvSlimIconBtn(Icons.Rounded.History, "Replays", active == TvDestination.Replays) { onSelect(TvDestination.Replays) }
        TvSlimIconBtn(Icons.Rounded.GridView, "Multiview", active == TvDestination.Multiview) { onSelect(TvDestination.Multiview) }
        TvSlimIconBtn(Icons.Rounded.Settings, "Settings", active == TvDestination.Settings) { onSelect(TvDestination.Settings) }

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
                items(favoriteTeams.take(6), key = { "slmt_${it.key}" }) { team ->
                    var focused by remember { mutableStateOf(false) }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (focused) TvTokens.FocusRing else TvTokens.SurfaceContainerHigh.copy(alpha = 0.65f))
                            .border(if (focused) 2.dp else 0.dp, TvTokens.FocusRing, CircleShape)
                            .tvFocusableClick(onClick = { onOpenTeam(team) }, onFocusedChange = { focused = it }),
                        contentAlignment = Alignment.Center
                    ) {
                        TvSmallLogo(team.logoUrl, size = 20.dp, fallbackLabel = team.abbreviation)
                    }
                }
                items(followedLeagues.take(4), key = { "slml_${it.id}" }) { lg ->
                    var focused by remember { mutableStateOf(false) }
                    Box(
                        modifier = Modifier
                            .size(30.dp)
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
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it }),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, desc, tint = fg, modifier = Modifier.size(19.dp))
    }
}

/**
 * Exact ScoreBoxTV expanded slide-over sidebar drawer (Video 1: 00:01 – 00:02).
 */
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
    Row(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .width(TvTokens.ExpandedRailWidth)
                .fillMaxHeight()
                .background(Color(0xFA0E1018))
                .border(1.dp, TvTokens.OutlineVariant.copy(alpha = 0.45f))
                .padding(horizontal = 14.dp, vertical = 16.dp)
        ) {
            // Brand header ("Score Box" style -> "Benny's Matches")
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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Benny's", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = TvTokens.OnSurface)
                    Text(
                        text = "TV",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFF11131B),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFFFACC15))
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            LazyColumn(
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
                    TvDrawerNavItem("Search", icon = Icons.Rounded.Search, selected = active == TvDestination.Search) {
                        onClose(); onSelect(TvDestination.Search)
                    }
                }
                item(key = "dr_home") {
                    TvDrawerNavItem("Home", icon = Icons.Rounded.Home, selected = active == TvDestination.Home) {
                        onClose(); onSelect(TvDestination.Home)
                    }
                }
                item(key = "dr_games") {
                    TvDrawerNavItem("Games", icon = Icons.Rounded.CalendarMonth, selected = active == TvDestination.AllLeagues) {
                        onClose(); onSelect(TvDestination.AllLeagues)
                    }
                }
                item(key = "dr_networks") {
                    TvDrawerNavItem("Networks", icon = Icons.Rounded.Tv, selected = active == TvDestination.Networks) {
                        onClose(); onSelect(TvDestination.Networks)
                    }
                }
                item(key = "dr_channels") {
                    TvDrawerNavItem("Channels", icon = Icons.Rounded.LiveTv, selected = active == TvDestination.LiveTv) {
                        onClose(); onSelect(TvDestination.LiveTv)
                    }
                }
                item(key = "dr_replays") {
                    TvDrawerNavItem("Replays", icon = Icons.Rounded.History, selected = active == TvDestination.Replays) {
                        onClose(); onSelect(TvDestination.Replays)
                    }
                }
                item(key = "dr_multi") {
                    TvDrawerNavItem("Multiview", icon = Icons.Rounded.GridView, selected = active == TvDestination.Multiview) {
                        onClose(); onSelect(TvDestination.Multiview)
                    }
                }
                item(key = "dr_settings") {
                    TvDrawerNavItem("Settings", icon = Icons.Rounded.Settings, selected = active == TvDestination.Settings) {
                        onClose(); onSelect(TvDestination.Settings)
                    }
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

        // Scrim area to dismiss drawer on click
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(Color.Black.copy(alpha = 0.45f))
                .tvFocusableClick(onClick = onClose)
        )
    }
}

@Composable
private fun TvDrawerNavItem(
    label: String,
    subtitle: String? = null,
    icon: ImageVector,
    selected: Boolean,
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
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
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

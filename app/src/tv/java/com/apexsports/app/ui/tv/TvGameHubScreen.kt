package com.apexsports.app.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexsports.app.core.AppContainer
import com.apexsports.app.data.iptv.StreamHealthProber
import com.apexsports.app.data.iptv.StreamProbeStatus
import com.apexsports.app.domain.model.ChannelMatch
import com.apexsports.app.domain.model.EventDetail
import com.apexsports.app.domain.model.FavoriteTeam
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.ReplayCandidate
import com.apexsports.app.domain.model.TeamInfo
import com.apexsports.app.domain.model.TeamStatComparison
import com.apexsports.app.ui.theme.ApexColors
import com.apexsports.app.ui.theme.TabularTextStyles
import com.apexsports.app.ui.theme.parseHexColor
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore

private enum class GameHubTab(val label: String) {
    STREAMS("Streams"),
    STATS("Team Stats"),
    PLAYS("Play-by-Play"),
    STANDINGS("Standings")
}

/**
 * Full-screen clean-sheet Broadcast Game Hub for Android TV.
 * Replaces the narrow mobile bottom sheet with a dedicated 10-foot experience featuring:
 * - Atmospheric radial team-color header with logos, clock, score & spoiler shield support
 * - Auto-focused "Watch Best" button + Multiview + optional on-demand Health Check + Follow
 * - Tabs: Streams (ranked channels + live health badges), Team Stats, Play-by-Play, Standings
 * - Automatic replay lookup when viewing completed events
 */
@Composable
fun TvGameHubScreen(
    game: Game,
    matchedChannels: List<ChannelMatch>,
    favoriteTeamKeys: Set<String>,
    hideScores: Boolean,
    container: AppContainer,
    onToggleFavoriteTeam: (FavoriteTeam) -> Unit,
    onTogglePinChannel: (String, String, Boolean) -> Unit,
    onWatchChannel: (IptvChannel, List<IptvChannel>, String) -> Unit,
    onWatchReplay: (IptvChannel, List<IptvChannel>, String) -> Unit,
    onOpenMultiview: (IptvChannel, List<IptvChannel>) -> Unit,
    onBrowseAllChannels: () -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val watchFocus = remember { FocusRequester() }
    var activeTab by remember { mutableStateOf(GameHubTab.STREAMS) }
    var detail by remember(game.compositeKey) { mutableStateOf<EventDetail?>(null) }
    var detailLoading by remember(game.compositeKey) { mutableStateOf(false) }
    var replays by remember(game.compositeKey) { mutableStateOf<List<ReplayCandidate>>(emptyList()) }
    var replaysLoading by remember(game.compositeKey) { mutableStateOf(game.isFinal) }
    var healthChecking by remember { mutableStateOf(false) }
    val healthResults = remember(game.compositeKey) { mutableStateMapOf<String, StreamProbeStatus>() }
    var backdropUrl by remember(game.compositeKey) { mutableStateOf<String?>(null) }

    BackHandler(onBack = onBack)

    LaunchedEffect(game.compositeKey) {
        runCatching { watchFocus.requestFocus() }
        launch {
            backdropUrl = runCatching { container.espnRepository.fetchEventBackdropUrl(game) }.getOrNull()
        }
        if (game.isFinal) {
            replaysLoading = true
            replays = runCatching { container.replayRepository.findReplaysForGame(game) }.getOrDefault(emptyList())
            replaysLoading = false
        }
    }

    LaunchedEffect(activeTab, game.compositeKey) {
        if (activeTab != GameHubTab.STREAMS && detail == null && !detailLoading) {
            detailLoading = true
            detail = runCatching { container.espnRepository.fetchEventDetail(game) }.getOrNull()
            detailLoading = false
        }
    }

    val awayColor = remember(game.awayTeam.colorHex) { parseHexColor(game.awayTeam.colorHex, Color(0xFF552583)) }
    val homeColor = remember(game.homeTeam.colorHex) { parseHexColor(game.homeTeam.colorHex, Color(0xFF1D428A)) }
    val awayFav = game.awayTeam.favoriteKey(game.league) in favoriteTeamKeys
    val homeFav = game.homeTeam.favoriteKey(game.league) in favoriteTeamKeys
    val anyFav = awayFav || homeFav

    val runHealthCheck: () -> Unit = {
        if (!healthChecking && matchedChannels.isNotEmpty()) {
            healthChecking = true
            scope.launch {
                val sem = Semaphore(2)
                matchedChannels.take(12).forEach { m ->
                    healthResults[m.channel.id] = StreamProbeStatus.Checking
                    val res = runCatching {
                        StreamHealthProber.probe(m.channel.streamUrl, semaphore = sem)
                    }.getOrElse { StreamProbeStatus.NoSignal("Error") }
                    healthResults[m.channel.id] = res
                }
                healthChecking = false
            }
        }
    }

    val hubBg = remember(awayColor, homeColor) {
        Brush.linearGradient(
            listOf(
                awayColor.copy(alpha = 0.42f),
                Color(0xFF090D16),
                homeColor.copy(alpha = 0.36f)
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF06090F))
            .background(hubBg)
    ) {
        TvBackdropPhoto(
            imageUrl = backdropUrl,
            alpha = 0.30f,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0x8806090F),
                            Color(0xCC06090F),
                            Color(0xF206090F)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Header Band
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TvHubPill(label = "← Back", onClick = onBack)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (game.isLive) Color(0xFFE53935) else Color.Black.copy(alpha = 0.48f))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            if (game.isLive) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(Color.White))
                            }
                            Text(
                                text = when {
                                    game.isLive -> "LIVE • ${game.shortDetail.ifBlank { "In Progress" }}"
                                    game.isFinal -> "FINAL • ${game.shortDetail.ifBlank { "Ended" }}"
                                    else -> game.formattedLocalStartTime()
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                        Text(
                            text = listOfNotNull(
                                game.leagueSubtitle ?: game.league.label,
                                game.venue?.takeIf { it.isNotBlank() },
                                game.broadcasts.take(3).joinToString(" · ").takeIf { it.isNotBlank() }
                            ).joinToString("  •  "),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Matchup headline
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        TvSmallLogo(game.awayTeam.logoUrl, size = 44.dp, fallbackLabel = game.awayTeam.abbreviation)
                        Text(
                            text = game.awayTeam.shortDisplayName.ifBlank { game.awayTeam.displayName },
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (awayFav) Icon(Icons.Rounded.Star, null, tint = ApexColors.WarningAmber, modifier = Modifier.size(18.dp))
                        Text(
                            text = when {
                                game.isUpcoming -> "vs"
                                hideScores -> "••  –  ••"
                                else -> "${game.awayTeam.score}  –  ${game.homeTeam.score}"
                            },
                            style = TabularTextStyles.scoreSheet,
                            fontSize = if (game.isUpcoming) 20.sp else 32.sp,
                            fontWeight = FontWeight.Black,
                            color = ApexColors.PrimaryCta
                        )
                        Text(
                            text = game.homeTeam.shortDisplayName.ifBlank { game.homeTeam.displayName },
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (homeFav) Icon(Icons.Rounded.Star, null, tint = ApexColors.WarningAmber, modifier = Modifier.size(18.dp))
                        TvSmallLogo(game.homeTeam.logoUrl, size = 44.dp, fallbackLabel = game.homeTeam.abbreviation)
                    }
                }

                Spacer(Modifier.width(16.dp))

                // Primary 10-foot Actions (Watch Best auto-focused!)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val bestLive = matchedChannels.firstOrNull()
                    val bestReplay = replays.firstOrNull()
                    if (game.isFinal && bestReplay != null) {
                        val replayQ = replays.map { it.channel.copy(streamUrl = it.replayUrl, fallbackStreamUrl = null) }
                        TvHubPill(
                            label = "Watch Replay",
                            icon = Icons.Rounded.PlayArrow,
                            isPrimary = true,
                            modifier = Modifier.focusRequester(watchFocus)
                        ) {
                            onWatchReplay(replayQ.first(), replayQ, "Replay: ${game.displayMatchup}")
                        }
                    } else if (bestLive != null) {
                        TvHubPill(
                            label = "Watch Best",
                            icon = Icons.Rounded.PlayArrow,
                            isPrimary = true,
                            modifier = Modifier.focusRequester(watchFocus)
                        ) {
                            onWatchChannel(bestLive.channel, matchedChannels.map { it.channel }, game.displayMatchup)
                        }
                    } else {
                        TvHubPill(
                            label = "Browse Live TV",
                            icon = Icons.Rounded.PlayArrow,
                            isPrimary = true,
                            modifier = Modifier.focusRequester(watchFocus),
                            onClick = onBrowseAllChannels
                        )
                    }
                    if (bestLive != null && !game.isFinal) {
                        TvHubPill(label = "Multiview", icon = Icons.Rounded.GridView) {
                            onOpenMultiview(bestLive.channel, matchedChannels.map { it.channel })
                        }
                    }
                    if (!game.isFinal && matchedChannels.isNotEmpty()) {
                        TvHubPill(
                            label = if (healthChecking) "Checking…" else "Check Health",
                            icon = Icons.Rounded.Bolt,
                            accentText = ApexColors.WarningAmber,
                            onClick = runHealthCheck
                        )
                    }
                    TvHubPill(
                        label = if (anyFav) "Following" else "Follow",
                        icon = Icons.Rounded.Star,
                        accentText = if (anyFav) ApexColors.WarningAmber else Color.White
                    ) {
                        onToggleFavoriteTeam((if (homeFav && !awayFav) game.homeTeam else game.awayTeam).toFavoriteTeam(game.league))
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = Color.White.copy(alpha = 0.14f))

            // Sub-tabs
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GameHubTab.entries.forEach { tab ->
                    val label = when (tab) {
                        GameHubTab.STREAMS -> if (game.isFinal) "Replays & Streams (${replays.size + matchedChannels.size})" else "Streams (${matchedChannels.size})"
                        else -> tab.label
                    }
                    val selected = activeTab == tab
                    var focused by remember { mutableStateOf(false) }
                    Text(
                        text = label,
                        fontSize = 12.5.sp,
                        fontWeight = if (selected || focused) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = if (selected || focused) Color.Black else Color.White.copy(alpha = 0.85f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .background(
                                when {
                                    focused -> ApexColors.PrimaryCta
                                    selected -> Color.White
                                    else -> Color.Black.copy(alpha = 0.42f)
                                }
                            )
                            .border(
                                1.dp,
                                if (focused) Color.White else Color.White.copy(alpha = 0.16f),
                                RoundedCornerShape(22.dp)
                            )
                            .tvFocusableClick(onClick = { activeTab = tab }, onFocusedChange = { focused = it })
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }

            // Tab Content
            when (activeTab) {
                GameHubTab.STREAMS -> {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        if (game.isFinal) {
                            item(key = "hub_rep_hdr") {
                                Text(
                                    text = if (replaysLoading) "SEARCHING ARCHIVES…" else "REPLAY ARCHIVES (${replays.size})",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.sp,
                                    color = ApexColors.PrimaryCta
                                )
                            }
                            if (replays.isEmpty() && !replaysLoading) {
                                item(key = "hub_rep_empty") {
                                    Text(
                                        text = "No catch-up archives matched this completed event yet.",
                                        fontSize = 13.sp,
                                        color = Color.White.copy(alpha = 0.7f)
                                    )
                                }
                            } else {
                                itemsIndexed(replays.chunked(2), key = { i, _ -> "hrep_$i" }) { _, row ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        for (idx in 0 until 2) {
                                            val r = row.getOrNull(idx)
                                            if (r != null) {
                                                TvHubReplayCard(
                                                    candidate = r,
                                                    modifier = Modifier.weight(1f),
                                                    onClick = {
                                                        val q = replays.map { it.channel.copy(streamUrl = it.replayUrl, fallbackStreamUrl = null) }
                                                        val chosen = r.channel.copy(streamUrl = r.replayUrl, fallbackStreamUrl = null)
                                                        onWatchReplay(chosen, q, "Replay: ${game.displayMatchup}")
                                                    }
                                                )
                                            } else Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }

                        if (game.bouts.isNotEmpty()) {
                            item(key = "hub_bouts_hdr") {
                                Text(
                                    text = "FIGHT CARD (${game.bouts.size} BOUTS)",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.sp,
                                    color = ApexColors.PrimaryCta
                                )
                            }
                            items(game.bouts.take(10), key = { "bout_${it.id}" }) { bout ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.Black.copy(alpha = 0.38f))
                                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("${bout.redCorner} vs ${bout.blueCorner}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                        Text(
                                            listOfNotNull(bout.cardSegment, bout.weightClass, bout.scheduledRounds?.let { "$it rds" }).joinToString(" • "),
                                            fontSize = 11.sp,
                                            color = Color.White.copy(alpha = 0.65f)
                                        )
                                    }
                                    Text(
                                        text = if (hideScores && !bout.result.isNullOrBlank()) "Hidden" else (bout.result ?: bout.startTimeLabel.orEmpty()),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ApexColors.PrimaryCta
                                    )
                                }
                            }
                        }

                        if (matchedChannels.isNotEmpty()) {
                            item(key = "hub_ch_hdr") {
                                Text(
                                    text = "MATCHED LIVE CHANNELS (${matchedChannels.size})",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.sp,
                                    color = Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.padding(top = if (game.isFinal) 8.dp else 0.dp)
                                )
                            }
                            itemsIndexed(matchedChannels.chunked(2), key = { i, _ -> "hm_$i" }) { _, row ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    for (idx in 0 until 2) {
                                        val m = row.getOrNull(idx)
                                        if (m != null) {
                                            TvHubStreamCard(
                                                match = m,
                                                health = healthResults[m.channel.id],
                                                modifier = Modifier.weight(1f),
                                                onClick = {
                                                    onWatchChannel(m.channel, matchedChannels.map { it.channel }, game.displayMatchup)
                                                },
                                                onTogglePin = {
                                                    onTogglePinChannel(m.matchedBroadcast, m.channel.id, m.isPinned)
                                                }
                                            )
                                        } else Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        } else if (!game.isFinal) {
                            item(key = "hub_ch_empty") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color.Black.copy(alpha = 0.42f))
                                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "No automatic matches found for this event. Use Browse Live TV to pick a channel manually.",
                                        fontSize = 13.5.sp,
                                        color = Color.White.copy(alpha = 0.75f)
                                    )
                                }
                            }
                        }
                    }
                }

                GameHubTab.STATS -> {
                    if (detailLoading) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                        }
                    } else {
                        val stats = detail?.statComparisons.orEmpty()
                        if (stats.isEmpty()) {
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Text("No team stats published yet for this matchup.", color = Color.White.copy(alpha = 0.7f))
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(bottom = 24.dp)
                            ) {
                                items(stats, key = { it.label }) { stat ->
                                    TvHubStatBar(stat = stat, awayColor = awayColor, homeColor = homeColor)
                                }
                            }
                        }
                    }
                }

                GameHubTab.PLAYS -> {
                    if (detailLoading) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                        }
                    } else {
                        val plays = detail?.playByPlay.orEmpty()
                        if (plays.isEmpty()) {
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Text("No play-by-play feed available yet.", color = Color.White.copy(alpha = 0.7f))
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(bottom = 24.dp)
                            ) {
                                items(plays, key = { it.id }) { p ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (p.isScoringPlay) ApexColors.PrimaryCta.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.4f))
                                            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(14.dp))
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = listOfNotNull(p.period.takeIf { it.isNotBlank() }, p.clock.takeIf { it.isNotBlank() }).joinToString(" • "),
                                            style = TabularTextStyles.clock,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (p.isScoringPlay) ApexColors.PrimaryCta else Color.White.copy(alpha = 0.65f),
                                            modifier = Modifier.width(88.dp)
                                        )
                                        Text(
                                            text = p.text,
                                            fontSize = 13.sp,
                                            fontWeight = if (p.isScoringPlay) FontWeight.Bold else FontWeight.Normal,
                                            color = Color.White,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                GameHubTab.STANDINGS -> {
                    if (detailLoading) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                        }
                    } else {
                        val standings = detail?.standings.orEmpty()
                        if (standings.isEmpty()) {
                            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                Text("No standings available for ${game.league.label}.", color = Color.White.copy(alpha = 0.7f))
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color.Black.copy(alpha = 0.44f))
                                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp)),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                standings.groupBy { it.groupName }.forEach { (groupName, rows) ->
                                    item(key = "hg_$groupName") {
                                        Text(
                                            text = groupName.uppercase(),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = ApexColors.PrimaryCta,
                                            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                                        )
                                    }
                                    items(rows, key = { "hs_${it.groupName}_${it.teamId}" }) { row ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (row.isHighlighted) ApexColors.PrimaryCta.copy(alpha = 0.22f) else Color.Transparent)
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Text("${row.rank}", style = TabularTextStyles.clock, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.width(24.dp))
                                            TvSmallLogo(row.logoUrl, size = 22.dp)
                                            Text(row.name, fontSize = 13.5.sp, fontWeight = if (row.isHighlighted) FontWeight.ExtraBold else FontWeight.SemiBold, color = Color.White, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(row.statsSummary, style = TabularTextStyles.clock, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.8f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvHubStreamCard(
    match: ChannelMatch,
    health: StreamProbeStatus?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onTogglePin: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val statusText = when (health) {
        is StreamProbeStatus.OnAir -> "On Air"
        is StreamProbeStatus.NoSignal -> "Offline"
        is StreamProbeStatus.Checking -> "Checking"
        StreamProbeStatus.Unchecked, null -> if (match.isPinned) "Pinned" else "${match.score}"
    }
    val statusColor = when (health) {
        is StreamProbeStatus.OnAir -> Color(0xFF4ADE80)
        is StreamProbeStatus.NoSignal -> Color(0xFFF87171)
        is StreamProbeStatus.Checking -> ApexColors.WarningAmber
        StreamProbeStatus.Unchecked, null -> ApexColors.PrimaryCta
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (focused) Color.White else Color.Black.copy(alpha = 0.44f))
            .border(
                width = if (focused) 2.5.dp else 1.dp,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(16.dp)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TvSmallLogo(match.channel.logoUrl, size = 34.dp, fallbackLabel = match.channel.name)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = match.channel.name,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (focused) Color.Black else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                match.qualityTag?.takeIf { it.isNotBlank() }?.let { q ->
                    Text(
                        text = q,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (focused) Color.White else ApexColors.PrimaryCta,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (focused) Color.Black else Color.White.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = listOfNotNull(
                    match.channel.playlistName.takeIf { it.isNotBlank() },
                    match.matchReason ?: match.matchedBroadcast
                ).joinToString(" • "),
                fontSize = 11.5.sp,
                color = if (focused) Color.Black.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.68f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = statusText,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (focused) Color.Black else statusColor,
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(if (focused) Color.Black.copy(alpha = 0.1f) else statusColor.copy(alpha = 0.16f))
                .border(0.75.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                .padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun TvHubReplayCard(
    candidate: ReplayCandidate,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (focused) Color.White else Color.Black.copy(alpha = 0.44f))
            .border(
                width = if (focused) 2.5.dp else 1.dp,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(16.dp)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TvSmallLogo(candidate.channel.logoUrl, size = 34.dp, fallbackLabel = candidate.channel.name)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = candidate.channel.name,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (focused) Color.Black else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${candidate.channel.playlistName} • ${candidate.programTitle}",
                fontSize = 11.sp,
                color = if (focused) Color.Black.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.68f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = if (candidate.isConfirmed) "CONFIRMED" else "TIME-BASED",
            fontSize = 9.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = if (candidate.isConfirmed) Color(0xFF4ADE80) else ApexColors.WarningAmber,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background((if (candidate.isConfirmed) Color(0xFF4ADE80) else ApexColors.WarningAmber).copy(alpha = 0.16f))
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun TvHubStatBar(stat: TeamStatComparison, awayColor: Color, homeColor: Color) {
    val aVal = stat.awayValue.trim().removeSuffix("%").substringBefore("/").toFloatOrNull() ?: 0f
    val hVal = stat.homeValue.trim().removeSuffix("%").substringBefore("/").toFloatOrNull() ?: 0f
    val total = (aVal + hVal).takeIf { it > 0f } ?: 1f
    val aFrac = (aVal / total).coerceIn(0.06f, 0.94f)
    val hFrac = (hVal / total).coerceIn(0.06f, 0.94f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = 0.42f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stat.awayValue, style = TabularTextStyles.clock, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            Text(stat.label.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.72f), textAlign = TextAlign.Center)
            Text(stat.homeValue, style = TabularTextStyles.clock, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.CenterEnd) {
                Box(Modifier.fillMaxWidth(aFrac).height(7.dp).clip(RoundedCornerShape(4.dp)).background(awayColor))
            }
            Box(Modifier.weight(1f).height(7.dp).clip(RoundedCornerShape(4.dp)).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.CenterStart) {
                Box(Modifier.fillMaxWidth(hFrac).height(7.dp).clip(RoundedCornerShape(4.dp)).background(homeColor))
            }
        }
    }
}

@Composable
private fun TvHubPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    isPrimary: Boolean = false,
    accentText: Color = Color.White,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        focused -> Color.White
        isPrimary -> ApexColors.PrimaryCta
        else -> Color.Black.copy(alpha = 0.45f)
    }
    val fg = when {
        focused -> Color.Black
        isPrimary -> ApexColors.OnPrimaryCta
        else -> accentText
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(bg)
            .border(
                width = if (focused) 2.5.dp else 1.dp,
                color = if (focused) Color.White else if (isPrimary) ApexColors.PrimaryCta else Color.White.copy(alpha = 0.18f),
                shape = RoundedCornerShape(24.dp)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (icon != null) Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp))
        Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = fg, maxLines = 1)
    }
}

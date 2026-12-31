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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexsports.app.core.AppContainer
import com.apexsports.app.data.iptv.StreamHealthProber
import com.apexsports.app.data.iptv.StreamProbeStatus
import com.apexsports.app.domain.model.ChannelMatch
import com.apexsports.app.domain.model.EpgProgram
import com.apexsports.app.domain.model.FavoriteTeam
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.ReplayCandidate
import com.apexsports.app.ui.theme.TabularTextStyles
import com.apexsports.app.ui.theme.parseHexColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Exact Stitch spec implementation for `Matchup` (`benny_s_matches_matchup/code.html`):
 * - 12-col split:
 *   - Left 4 cols: Vertical diagonal team-split column (`172deg`) with `‹ Home` pill, Away team
 *     (`City · Stats ›`, name, Follow star, big logo/code, giant score), center `● LEAGUE · clock` pill,
 *     Home team (logo/code, giant score, `City · Stats ›`, name, venue, Follow star).
 *   - Right 8 cols (`#11131B`): Header (`On <broadcasts>   N matched`, `Refresh games`, clock),
 *     `All channels` dropdown pill + `Scan quality` pill (runs StreamHealthProber!),
 *     6-col Market Filter Tiles (`Watch now`, Home market, Away market, National networks, By name),
 *     Reason line + `<Network> page →`, and two-line EPG channel rows with `4K · 60 FPS ✓` mono badges.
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
    onOpenTeamStats: (Game, Boolean) -> Unit,
    onOpenNetwork: (String) -> Unit,
    onBrowseAllChannels: () -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val watchFocus = remember { FocusRequester() }
    var clockLabel by remember {
        mutableStateOf(Instant.now().atZone(ZoneId.systemDefault()).format(TV_MATCH_CLOCK_FMT))
    }
    var replays by remember(game.compositeKey) { mutableStateOf<List<ReplayCandidate>>(emptyList()) }
    var healthChecking by remember { mutableStateOf(false) }
    val healthResults = remember(game.compositeKey) { mutableStateMapOf<String, StreamProbeStatus>() }
    val epgNowMap = remember(game.compositeKey) { mutableStateMapOf<String, EpgProgram>() }
    var selectedBucketId by remember(game.compositeKey) { mutableStateOf<String?>(null) }

    val buckets = remember(game.compositeKey, matchedChannels) {
        TvNetworkCatalog.buildMarketBuckets(game, matchedChannels)
    }
    val activeBucket = remember(buckets, selectedBucketId) {
        if (selectedBucketId == null) null else buckets.firstOrNull { it.id == selectedBucketId }
    }
    val displayedMatches = activeBucket?.matches ?: matchedChannels

    BackHandler(onBack = onBack)

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            clockLabel = Instant.now().atZone(ZoneId.systemDefault()).format(TV_MATCH_CLOCK_FMT)
        }
    }

    LaunchedEffect(game.compositeKey, matchedChannels) {
        runCatching { watchFocus.requestFocus() }
        if (game.isFinal) {
            replays = runCatching { container.replayRepository.findReplaysForGame(game) }.getOrDefault(emptyList())
        }
        val tvgIds = matchedChannels.mapNotNull { it.channel.tvgId?.lowercase()?.takeIf { s -> s.isNotBlank() } }.toSet()
        if (tvgIds.isNotEmpty()) {
            val found = withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                runCatching { container.database.getProgramsForTvgIds(tvgIds, now - 3 * 3600_000L, now + 3600_000L) }.getOrDefault(emptyList())
            }
            val now = System.currentTimeMillis()
            found.filter { it.startEpochMillis <= now && it.endEpochMillis >= now }
                .forEach { p -> epgNowMap[p.channelTvgId.lowercase()] = p }
        }
    }

    val runHealthCheck: () -> Unit = {
        if (!healthChecking && displayedMatches.isNotEmpty()) {
            healthChecking = true
            scope.launch {
                val sem = Semaphore(2)
                displayedMatches.take(12).forEach { m ->
                    healthResults[m.channel.id] = StreamProbeStatus.Checking
                    val res = runCatching {
                        StreamHealthProber.probe(m.channel.streamUrl, semaphore = sem)
                    }.getOrElse { StreamProbeStatus.NoSignal("Offline") }
                    healthResults[m.channel.id] = res
                }
                healthChecking = false
            }
        }
    }

    val awayColor = remember(game.awayTeam.colorHex) { darkenColor(parseHexColor(game.awayTeam.colorHex, Color(0xFF005A9C)), 0.88f) }
    val homeColor = remember(game.homeTeam.colorHex) { darkenColor(parseHexColor(game.homeTeam.colorHex, Color(0xFF0C2340)), 0.82f) }
    val awayFav = game.awayTeam.favoriteKey(game.league) in favoriteTeamKeys
    val homeFav = game.homeTeam.favoriteKey(game.league) in favoriteTeamKeys
    val awayCity = game.awayTeam.displayName.substringBeforeLast(" ", "").ifBlank { game.league.label }
    val homeCity = game.homeTeam.displayName.substringBeforeLast(" ", "").ifBlank { game.league.label }
    val awayShort = game.awayTeam.shortDisplayName.ifBlank { game.awayTeam.displayName }
    val homeShort = game.homeTeam.shortDisplayName.ifBlank { game.homeTeam.displayName }

    val primaryNetworkName = remember(game.broadcasts, matchedChannels) {
        game.broadcasts.firstOrNull()
            ?: matchedChannels.firstOrNull()?.matchedBroadcast
            ?: "Network"
    }
    val primaryNetDef = remember(primaryNetworkName) { TvNetworkCatalog.inferNetworkForBroadcast(primaryNetworkName) }
    val broadcastsHeadline = remember(game.broadcasts) {
        when {
            game.broadcasts.isEmpty() -> "Matched channels"
            game.broadcasts.size <= 2 -> "On ${game.broadcasts.joinToString(", ")}"
            else -> "On ${game.broadcasts.take(2).joinToString(", ")} and ${game.broadcasts.size - 2} more"
        }
    }

    Row(modifier = Modifier.fillMaxSize().background(TvTokens.Background)) {
        // LEFT 4 COLS: Vertical diagonal team-split matchup column
        Box(modifier = Modifier.weight(4f).fillMaxHeight()) {
            TvDiagonalSplitBackground(
                awayColor = awayColor,
                homeColor = homeColor,
                diagonalRatio = 0.045f,
                verticalSplit = true,
                modifier = Modifier.matchParentSize()
            )
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Back Home pill
                TvCornerPill("Home", Icons.Rounded.ChevronLeft, onClick = onBack)

                // Away team block
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        var af by remember { mutableStateOf(false) }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .border(if (af) 2.dp else 0.dp, if (af) TvTokens.FocusRing else Color.Transparent, RoundedCornerShape(12.dp))
                                .tvFocusableClick(onClick = { onOpenTeamStats(game, true) }, onFocusedChange = { af = it })
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Text("$awayCity · Stats ›", fontSize = 13.sp, color = TvTokens.OnSurface.copy(alpha = 0.88f))
                            Text(
                                text = awayShort,
                                fontSize = 36.sp,
                                lineHeight = 40.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = TvTokens.OnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TvFollowPill(awayFav) { onToggleFavoriteTeam(game.awayTeam.toFavoriteTeam(game.league)) }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TvSmallLogo(game.awayTeam.logoUrl, size = 56.dp, fallbackLabel = game.awayTeam.abbreviation)
                        Text(
                            text = when {
                                game.isUpcoming -> ""
                                hideScores -> "••"
                                else -> game.awayTeam.score
                            },
                            style = TabularTextStyles.scoreSheet,
                            fontSize = 64.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TvTokens.OnSurface
                        )
                    }
                }

                // Center clock pill
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TvStatusScrimPill(
                        text = when {
                            game.isLive -> "${game.league.label} · ${game.shortDetail.ifBlank { "Live" }}"
                            game.isFinal -> "${game.league.label} · Final"
                            else -> "${game.league.label} · ${game.formattedLocalStartTime()}"
                        },
                        dotColor = if (game.isLive) TvTokens.Live else null,
                        alpha = 0.90f
                    )
                }

                // Home team block
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TvSmallLogo(game.homeTeam.logoUrl, size = 56.dp, fallbackLabel = game.homeTeam.abbreviation)
                        Text(
                            text = when {
                                game.isUpcoming -> ""
                                hideScores -> "••"
                                else -> game.homeTeam.score
                            },
                            style = TabularTextStyles.scoreSheet,
                            fontSize = 64.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = TvTokens.OnSurface
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        var hf by remember { mutableStateOf(false) }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .border(if (hf) 2.dp else 0.dp, if (hf) TvTokens.FocusRing else Color.Transparent, RoundedCornerShape(12.dp))
                                .tvFocusableClick(onClick = { onOpenTeamStats(game, false) }, onFocusedChange = { hf = it })
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Text("$homeCity · Stats ›", fontSize = 13.sp, color = TvTokens.OnSurface.copy(alpha = 0.88f))
                            Text(
                                text = homeShort,
                                fontSize = 36.sp,
                                lineHeight = 40.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = TvTokens.OnSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            game.venue?.takeIf { it.isNotBlank() }?.let { v ->
                                Text(v, fontSize = 13.sp, color = TvTokens.OnSurface.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        TvFollowPill(homeFav) { onToggleFavoriteTeam(game.homeTeam.toFavoriteTeam(game.league)) }
                    }
                }
            }
        }

        // RIGHT 8 COLS: Matched Channels, Market Buckets & Quality Scan
        Column(
            modifier = Modifier
                .weight(8f)
                .fillMaxHeight()
                .background(TvTokens.Background)
                .padding(horizontal = TvTokens.GutterXl, vertical = TvTokens.GutterLg),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = broadcastsHeadline,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        color = TvTokens.OnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "${matchedChannels.size + replays.size} matched",
                        style = TabularTextStyles.clock,
                        fontSize = 13.sp,
                        color = TvTokens.OnSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (matchedChannels.isNotEmpty() && !game.isFinal) {
                        TvCornerPill("Multiview") {
                            onOpenMultiview(matchedChannels.first().channel, matchedChannels.map { it.channel })
                        }
                    }
                    TvStatusScrimPill(clockLabel, alpha = 1f)
                }
            }

            // Filter & Quality Scan row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TvStitchFilterPill(
                    label = if (selectedBucketId == null) "All channels (${matchedChannels.size})" else "Show all channels",
                    selected = selectedBucketId == null
                ) { selectedBucketId = null }
                TvCornerPill(
                    label = if (healthChecking) "Scanning…" else "Scan quality",
                    icon = Icons.Rounded.Speed,
                    iconTint = TvTokens.Verified,
                    onClick = runHealthCheck
                )
            }

            // 6-col Market Filter Tiles (Watch now + Home/Away/National/By name)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Tile 1: Watch now
                var wf by remember { mutableStateOf(false) }
                val bestReplay = replays.firstOrNull()
                val bestLive = displayedMatches.firstOrNull() ?: matchedChannels.firstOrNull()
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(74.dp)
                        .clip(RoundedCornerShape(TvTokens.RadiusMd))
                        .background(TvTokens.SurfaceContainerHigh)
                        .border(if (wf) 2.dp else 1.dp, if (wf) TvTokens.FocusRing else TvTokens.OutlineVariant, RoundedCornerShape(TvTokens.RadiusMd))
                        .focusRequester(watchFocus)
                        .tvFocusableClick(
                            onClick = {
                                when {
                                    game.isFinal && bestReplay != null -> {
                                        val q = replays.map { it.channel.copy(streamUrl = it.replayUrl, fallbackStreamUrl = null) }
                                        onWatchReplay(q.first(), q, "Replay: ${game.displayMatchup}")
                                    }
                                    bestLive != null -> onWatchChannel(bestLive.channel, displayedMatches.map { it.channel }, game.displayMatchup)
                                    else -> onBrowseAllChannels()
                                }
                            },
                            onFocusedChange = { wf = it }
                        )
                        .padding(10.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = TvTokens.Verified, modifier = Modifier.size(22.dp))
                    Text(
                        text = if (game.isFinal && bestReplay != null) "Watch replay" else if (bestLive != null) "Watch now" else "Live TV",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TvTokens.OnSurface,
                        maxLines = 1
                    )
                }

                // Up to 5 Market Bucket Tiles
                buckets.take(5).forEach { bucket ->
                    val isSel = selectedBucketId == bucket.id
                    var bf by remember { mutableStateOf(false) }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(74.dp)
                            .clip(RoundedCornerShape(TvTokens.RadiusMd))
                            .background(if (isSel) TvTokens.SecondaryContainer else TvTokens.SurfaceContainerHigh)
                            .border(
                                if (bf) 2.dp else 1.dp,
                                if (bf) TvTokens.FocusRing else if (isSel) TvTokens.Primary else TvTokens.OutlineVariant,
                                RoundedCornerShape(TvTokens.RadiusMd)
                            )
                            .tvFocusableClick(
                                onClick = { selectedBucketId = if (isSel) null else bucket.id },
                                onFocusedChange = { bf = it }
                            )
                            .padding(10.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = bucket.title,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TvTokens.OnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(bucket.subtitle, fontSize = 11.sp, color = TvTokens.OnSurfaceVariant, maxLines = 1)
                            Text("${bucket.matches.size}", fontFamily = TvTokens.MonoFamily, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                        }
                    }
                }
                val pad = (5 - buckets.size.coerceAtMost(5)).coerceAtLeast(0)
                repeat(pad) { Spacer(Modifier.weight(1f)) }
            }

            // Reason & Network Page Jump Link
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (game.broadcasts.isNotEmpty()) "● The league names $primaryNetworkName"
                    else "● Matched automatically from your playlists",
                    fontSize = 13.sp,
                    color = TvTokens.OnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (primaryNetDef != null) {
                    TvStitchFilterPill("${primaryNetDef.name} page →", false) {
                        onOpenNetwork(primaryNetDef.id)
                    }
                }
            }

            // Two-line Matched Channel List (+ Replay Archives when Final)
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                if (game.isFinal && replays.isNotEmpty()) {
                    itemsIndexed(replays, key = { i, r -> "mrep_${r.channel.id}_$i" }) { _, r ->
                        TvStitchReplayRow(r) {
                            val q = replays.map { it.channel.copy(streamUrl = it.replayUrl, fallbackStreamUrl = null) }
                            val chosen = r.channel.copy(streamUrl = r.replayUrl, fallbackStreamUrl = null)
                            onWatchReplay(chosen, q, "Replay: ${game.displayMatchup}")
                        }
                    }
                }
                if (displayedMatches.isNotEmpty()) {
                    itemsIndexed(displayedMatches, key = { i, m -> "mch_${m.channel.id}_$i" }) { idx, m ->
                        val epg = m.channel.tvgId?.lowercase()?.let { epgNowMap[it] }
                        TvStitchMatchChannelRow(
                            match = m,
                            isTopPick = idx == 0,
                            epg = epg,
                            health = healthResults[m.channel.id],
                            onClick = { onWatchChannel(m.channel, displayedMatches.map { it.channel }, game.displayMatchup) }
                        )
                    }
                } else if (replays.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                .background(TvTokens.SurfaceContainer)
                                .border(1.dp, TvTokens.OutlineVariant, RoundedCornerShape(TvTokens.RadiusLg))
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("No matched channels yet. Try browsing Channels or syncing your playlist.", color = TvTokens.OnSurfaceVariant, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvStitchMatchChannelRow(
    match: ChannelMatch,
    isTopPick: Boolean,
    epg: EpgProgram?,
    health: StreamProbeStatus?,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val progFraction = remember(epg) {
        epg?.let { p ->
            val dur = (p.endEpochMillis - p.startEpochMillis).coerceAtLeast(1L)
            val elapsed = (System.currentTimeMillis() - p.startEpochMillis).coerceIn(0L, dur)
            (elapsed.toFloat() / dur.toFloat()).coerceIn(0.05f, 1f)
        } ?: 0.5f
    }
    val subLine = remember(isTopPick, match, epg) {
        buildList {
            if (isTopPick) add("Top pick")
            if (match.channel.groupTitle.isNotBlank()) add(match.channel.groupTitle)
            if (epg != null) {
                add(epg.title)
                val s = Instant.ofEpochMilli(epg.startEpochMillis).atZone(ZoneId.systemDefault()).format(TV_MATCH_CLOCK_FMT)
                val e = Instant.ofEpochMilli(epg.endEpochMillis).atZone(ZoneId.systemDefault()).format(TV_MATCH_CLOCK_FMT)
                add("$s – $e")
            } else {
                add(match.matchReason ?: match.matchedBroadcast)
            }
        }.joinToString(" · ")
    }
    val badgeText = when (health) {
        is StreamProbeStatus.OnAir -> "${tvChannelQualityMono(match.channel.name)} ✓"
        is StreamProbeStatus.NoSignal -> "Offline"
        is StreamProbeStatus.Checking -> "Scanning…"
        StreamProbeStatus.Unchecked, null -> tvChannelQualityMono(match.channel.name)
    }
    val badgeColor = when (health) {
        is StreamProbeStatus.OnAir -> TvTokens.Verified
        is StreamProbeStatus.NoSignal -> TvTokens.Live
        is StreamProbeStatus.Checking -> TvTokens.Tertiary
        StreamProbeStatus.Unchecked, null -> TvTokens.Verified
    }
    val callsign = remember(match.channel.name) {
        match.channel.name.replace(Regex("[^A-Za-z0-9 ]"), " ").trim()
            .split(Regex("\\s+")).filter { it.length >= 2 }.firstOrNull()?.take(4)?.uppercase() ?: "TV"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TvTokens.RadiusLg))
            .background(TvTokens.SurfaceContainer)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) TvTokens.FocusRing else TvTokens.OutlineVariant.copy(alpha = 0.7f),
                shape = RoundedCornerShape(TvTokens.RadiusLg)
            )
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it })
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .width(52.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(TvTokens.RadiusSm))
                .background(TvTokens.SurfaceContainerHighest),
            contentAlignment = Alignment.Center
        ) {
            Text(callsign, fontFamily = TvTokens.MonoFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface, maxLines = 1)
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(match.channel.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subLine, fontSize = 12.5.sp, color = TvTokens.OnSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(TvTokens.RadiusFull))
                    .background(TvTokens.SurfaceContainerHighest)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progFraction)
                        .height(4.dp)
                        .clip(RoundedCornerShape(TvTokens.RadiusFull))
                        .background(if (isTopPick || focused) TvTokens.Primary else TvTokens.Outline)
                )
            }
        }
        Text(
            text = badgeText,
            fontFamily = TvTokens.MonoFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = badgeColor
        )
    }
}

@Composable
private fun TvStitchReplayRow(candidate: ReplayCandidate, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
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
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        TvSmallLogo(candidate.channel.logoUrl, size = 34.dp, fallbackLabel = candidate.channel.name)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(candidate.channel.name, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${candidate.channel.playlistName} · ${candidate.programTitle}", fontSize = 12.5.sp, color = TvTokens.OnSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            text = if (candidate.isConfirmed) "REPLAY ✓" else "TIME-BASED",
            fontFamily = TvTokens.MonoFamily,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = if (candidate.isConfirmed) TvTokens.Verified else TvTokens.Tertiary
        )
    }
}

private val TV_MATCH_CLOCK_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

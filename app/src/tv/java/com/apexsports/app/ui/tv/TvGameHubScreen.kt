package com.apexsports.app.ui.tv

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Exact ScoreBoxTV Matchup / "Watch it again" / "Where to watch" split screen matching Video 2:
 * - Left (~34%): Vivid vertical diagonal team-color split with records, names, crests, scores & center league badge
 * - Right (~66%): Header + counts, filters + Scan quality, Purple "Watch again"/"Watch now" tile +
 *   market/network tiles, dynamic list swapping cleanly as you focus between Watch again & network tiles,
 *   plus "Watch the highlights" (YouTube) and "Watch from the start" (Catch-up ✓) cards!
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
    onBack: () -> Unit,
    initialFocusRequester: FocusRequester = remember { FocusRequester() }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val primaryFocus = initialFocusRequester
    var replays by remember(game.compositeKey) { mutableStateOf<List<ReplayCandidate>>(emptyList()) }
    var findingReplays by remember(game.compositeKey) { mutableStateOf(game.isFinal) }
    var catchupOnly by remember(game.compositeKey) { mutableStateOf(game.isFinal) }
    var healthChecking by remember { mutableStateOf(false) }
    var probeJob by remember(game.compositeKey) { mutableStateOf<Job?>(null) }
    val healthResults = remember(game.compositeKey) { mutableStateMapOf<String, StreamProbeStatus>() }
    androidx.compose.runtime.DisposableEffect(game.compositeKey) {
        onDispose { probeJob?.cancel() }
    }
    var epgNowMap by remember(game.compositeKey) { mutableStateOf<Map<String, EpgProgram>>(emptyMap()) }
    // Debounce focused bucket tile so scrubbing rapidly across tiles doesn't rebuild the match list per key press
    var focusedTileId by remember(game.compositeKey) { mutableStateOf<String?>(null) }
    var activeTileId by remember(game.compositeKey) { mutableStateOf<String?>(null) }
    LaunchedEffect(focusedTileId) {
        delay(110L)
        activeTileId = focusedTileId
    }

    var buckets by remember(game.compositeKey) {
        mutableStateOf(
            if (matchedChannels.size <= 40) TvNetworkCatalog.buildMarketBuckets(game, matchedChannels)
            else emptyList()
        )
    }
    LaunchedEffect(game.compositeKey, matchedChannels) {
        if (matchedChannels.size > 40) {
            buckets = withContext(Dispatchers.Default) {
                TvNetworkCatalog.buildMarketBuckets(game, matchedChannels)
            }
        } else {
            buckets = TvNetworkCatalog.buildMarketBuckets(game, matchedChannels)
        }
    }
    val activeBucket = remember(buckets, activeTileId) {
        activeTileId?.let { id -> buckets.firstOrNull { it.id == id } }
    }
    val displayedMatches = activeBucket?.matches ?: matchedChannels
    val matchListState = rememberLazyListState()
    LaunchedEffect(activeTileId, catchupOnly) { matchListState.scrollToItem(0) }

    BackHandler(onBack = onBack)

    // Score/EPG and matched-channel updates must not steal remote focus while browsing.
    LaunchedEffect(game.compositeKey) {
        withFrameNanos { }
        runCatching { primaryFocus.requestFocus() }
    }

    LaunchedEffect(game.compositeKey) {
        if (game.isFinal) {
            findingReplays = true
            replays = runCatching { container.replayRepository.findReplaysForGame(game) }.getOrDefault(emptyList())
            findingReplays = false
        }
    }

    LaunchedEffect(game.compositeKey, matchedChannels) {
        if (matchedChannels.isEmpty()) return@LaunchedEffect
        val resolved = withContext(Dispatchers.IO) {
            val tvgIds = matchedChannels.asSequence()
                .mapNotNull { it.channel.tvgId?.lowercase()?.takeIf { s -> s.isNotBlank() } }
                .distinct()
                .take(100)
                .toSet()
            if (tvgIds.isEmpty()) return@withContext emptyMap<String, EpgProgram>()
            val now = System.currentTimeMillis()
            val found = runCatching {
                container.database.getProgramsForTvgIds(tvgIds, now - 6 * 3600_000L, now + 3600_000L)
            }.getOrDefault(emptyList())
            val out = HashMap<String, EpgProgram>(found.size)
            for (p in found) {
                val key = p.channelTvgId.lowercase()
                if (p.startEpochMillis <= now && p.endEpochMillis >= now) out[key] = p
                else if (key !in out) out[key] = p
            }
            out
        }
        if (resolved.isNotEmpty()) epgNowMap = resolved
    }

    val runHealthCheck: () -> Unit = {
        if (!healthChecking && displayedMatches.isNotEmpty()) {
            probeJob?.cancel()
            healthChecking = true
            val targets = displayedMatches.take(12).map { it.channel }
            probeJob = scope.launch {
                try {
                    probeStreamsBounded(
                        channels = targets,
                        maxConcurrency = 2,
                        perStreamTimeoutMs = 8_000L,
                        onStatus = { id, status -> healthResults[id] = status },
                        prober = { url, sem -> StreamHealthProber.probe(url, semaphore = sem) }
                    )
                } finally {
                    healthChecking = false
                }
            }
        }
    }

    val openHighlightsYouTube: () -> Unit = {
        runCatching {
            val q = URLEncoder.encode("${game.awayTeam.displayName} vs ${game.homeTeam.displayName} highlights", "UTF-8")
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$q"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    val awayColor = remember(game.awayTeam.colorHex) {
        vividTeamColor(parseHexColor(game.awayTeam.colorHex, Color(0xFF0E63BE)), Color(0xFF0E63BE))
    }
    val homeColor = remember(game.homeTeam.colorHex) {
        vividTeamColor(parseHexColor(game.homeTeam.colorHex, Color(0xFFD91E26)), Color(0xFFD91E26))
    }
    val awayFg = contrastTextOn(awayColor)
    val homeFg = contrastTextOn(homeColor)
    val awayFav = game.awayTeam.favoriteKey(game.league) in favoriteTeamKeys
    val homeFav = game.homeTeam.favoriteKey(game.league) in favoriteTeamKeys
    val confirmedReplays = replays.count { it.isConfirmed }
    val selectedNetDef = remember(activeBucket, game.broadcasts) {
        val hint = activeBucket?.title ?: game.broadcasts.firstOrNull().orEmpty()
        TvNetworkCatalog.inferNetworkForBroadcast(hint)
    }

    Row(modifier = Modifier.fillMaxSize().background(TvTokens.Background)) {
        // LEFT ~34%: Vivid Vertical Diagonal Matchup Column (Video 2 exact!)
        Box(modifier = Modifier.weight(3.5f).fillMaxHeight()) {
            TvDiagonalSplitBackground(
                awayColor = awayColor,
                homeColor = homeColor,
                diagonalRatio = 0.04f,
                verticalSplit = true,
                modifier = Modifier.matchParentSize()
            )
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top away team
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(game.awayTeam.record.orEmpty(), style = TabularTextStyles.record, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = awayFg.copy(alpha = 0.85f))
                        TvCornerPill("Home", Icons.Rounded.ChevronLeft, onClick = onBack)
                    }
                    var awayNameFocused by remember { mutableStateOf(false) }
                    var awayFavFocused by remember { mutableStateOf(false) }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = game.awayTeam.shortDisplayName.ifBlank { game.awayTeam.displayName },
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Black,
                            color = if (awayNameFocused) TvTokens.FocusRingText else awayFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (awayNameFocused) TvTokens.FocusRing else Color.Transparent)
                                .tvFocusableClick(onClick = { onOpenTeamStats(game, true) }, onFocusedChange = { awayNameFocused = it })
                                .padding(horizontal = if (awayNameFocused) 8.dp else 0.dp)
                        )
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(if (awayFavFocused) TvTokens.FocusRing else Color.Transparent)
                                .tvFocusableClick(
                                    onClick = { onToggleFavoriteTeam(game.awayTeam.toFavoriteTeam(game.league)) },
                                    onFocusedChange = { awayFavFocused = it }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (awayFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Favorite",
                                tint = when {
                                    awayFavFocused -> Color(0xFFE11D48)
                                    awayFav -> Color(0xFFFF6B81)
                                    else -> awayFg.copy(alpha = 0.72f)
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        TvTeamLogoBadge(game.awayTeam.logoUrl, size = 72.dp, fallbackLabel = game.awayTeam.abbreviation)
                        if (!game.isUpcoming) {
                            Text(
                                text = if (hideScores) "••" else game.awayTeam.score,
                                style = TabularTextStyles.scoreSheet,
                                fontSize = 68.sp,
                                fontWeight = FontWeight.Bold,
                                color = awayFg
                            )
                        }
                    }
                }

                // Centered League Badge on the diagonal seam
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xEE181B28))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                    ) {
                        TvSmallLogo(game.league.cdnLogoUrl, size = 28.dp, fallbackLabel = game.league.label)
                        Spacer(Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            if (game.isLive) TvLiveDot(size = 6.dp)
                            Text(
                                text = when {
                                    game.isLive -> game.shortDetail.ifBlank { "Live" }
                                    game.isFinal -> "Final"
                                    else -> game.formattedLocalStartTime()
                                },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }

                // Bottom home team
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        if (!game.isUpcoming) {
                            Text(
                                text = if (hideScores) "••" else game.homeTeam.score,
                                style = TabularTextStyles.scoreSheet,
                                fontSize = 68.sp,
                                fontWeight = FontWeight.Bold,
                                color = homeFg
                            )
                        } else Spacer(Modifier.width(1.dp))
                        Text(game.homeTeam.record.orEmpty(), style = TabularTextStyles.record, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = homeFg.copy(alpha = 0.85f))
                    }
                    var homeNameFocused by remember { mutableStateOf(false) }
                    var homeFavFocused by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = game.homeTeam.shortDisplayName.ifBlank { game.homeTeam.displayName },
                                    fontSize = 30.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (homeNameFocused) TvTokens.FocusRingText else homeFg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (homeNameFocused) TvTokens.FocusRing else Color.Transparent)
                                        .tvFocusableClick(onClick = { onOpenTeamStats(game, false) }, onFocusedChange = { homeNameFocused = it })
                                        .padding(horizontal = if (homeNameFocused) 8.dp else 0.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(if (homeFavFocused) TvTokens.FocusRing else Color.Transparent)
                                        .tvFocusableClick(
                                            onClick = { onToggleFavoriteTeam(game.homeTeam.toFavoriteTeam(game.league)) },
                                            onFocusedChange = { homeFavFocused = it }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (homeFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = "Favorite",
                                        tint = when {
                                            homeFavFocused -> Color(0xFFE11D48)
                                            homeFav -> Color(0xFFFF6B81)
                                            else -> homeFg.copy(alpha = 0.72f)
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            game.venue?.takeIf { it.isNotBlank() }?.let { v ->
                                Text(v, fontSize = 12.sp, color = homeFg.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        TvTeamLogoBadge(game.homeTeam.logoUrl, size = 72.dp, fallbackLabel = game.homeTeam.abbreviation)
                    }
                }
            }
        }

        // RIGHT ~66%: "Watch it again" / "Where to watch" Panel (Video 2 exact!)
        Column(
            modifier = Modifier
                .weight(6.5f)
                .fillMaxHeight()
                .background(TvTokens.Background)
                .padding(horizontal = 24.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f).padding(end = 10.dp)
                ) {
                    Text(
                        text = if (game.isFinal) "Watch it again" else "Where to watch",
                        fontSize = 23.sp,
                        fontWeight = FontWeight.Bold,
                        color = TvTokens.OnSurface
                    )
                    val countsLabel = buildString {
                        append("${matchedChannels.size + replays.size} matched")
                        if (game.isFinal) append(" · $confirmedReplays confirmed")
                    }
                    Text(
                        text = if (findingReplays) "Finding channels…" else countsLabel,
                        style = TabularTextStyles.clock,
                        fontSize = 12.5.sp,
                        color = TvTokens.OnSurfaceVariant,
                        maxLines = 1
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (matchedChannels.isNotEmpty() && !game.isFinal) {
                        TvCornerPill("Multiview") { onOpenMultiview(matchedChannels.first().channel, matchedChannels.map { it.channel }) }
                    }
                    TvClockPill(alpha = 1f)
                }
            }

            // Filter Bar + Scan quality
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TvStitchFilterPill("All (${matchedChannels.size})", activeTileId == null) { focusedTileId = null; activeTileId = null }
                    if (game.isFinal) {
                        TvStitchFilterPill("Catch-up only", catchupOnly) { catchupOnly = !catchupOnly }
                    }
                }
                TvCornerPill(
                    label = if (healthChecking) "Scanning…" else "Scan quality",
                    icon = Icons.Rounded.Speed,
                    iconTint = TvTokens.Verified,
                    onClick = runHealthCheck
                )
            }

            // Action Tile Row (Bright ScoreBox Purple primary tile + network/market tiles!)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                item(key = "tile_primary") {
                    var focused by remember { mutableStateOf(false) }
                    val isSelected = activeTileId == null
                    val bestReplay = replays.firstOrNull()
                    val bestLive = matchedChannels.firstOrNull()
                    val primaryTileActive = isSelected || focused
                    val primaryTileFg = if (primaryTileActive) TvTokens.OnPrimaryContainer else TvTokens.OnSurface
                    Column(
                        modifier = Modifier
                            .width(126.dp)
                            .height(92.dp)
                            .clip(RoundedCornerShape(TvTokens.RadiusLg))
                            .background(if (primaryTileActive) TvTokens.PrimaryContainer else TvTokens.SurfaceContainerHigh)
                            .border(
                                if (focused) 3.dp else 1.dp,
                                if (focused) TvTokens.FocusRing else if (isSelected) TvTokens.Primary else TvTokens.OutlineVariant,
                                RoundedCornerShape(TvTokens.RadiusLg)
                            )
                            .focusRequester(primaryFocus)
                            .tvFocusableClick(
                                onClick = {
                                    activeTileId = null
                                    when {
                                        game.isFinal && bestReplay != null -> {
                                            val q = replays.map { it.channel.copy(streamUrl = it.replayUrl, fallbackStreamUrl = null) }
                                            onWatchReplay(q.first(), q, "Replay: ${game.displayMatchup}")
                                        }
                                        bestLive != null && !game.isFinal -> {
                                            onWatchChannel(bestLive.channel, matchedChannels.map { it.channel }, game.displayMatchup)
                                        }
                                    }
                                },
                                onFocusedChange = {
                                    focused = it
                                    if (it) focusedTileId = null
                                }
                            )
                            .padding(12.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayCircle,
                            contentDescription = null,
                            tint = primaryTileFg,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = if (game.isFinal) "Watch again" else "Watch now",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryTileFg
                        )
                    }
                }

                items(buckets, key = { "bkt_${it.id}" }) { bucket ->
                    var focused by remember { mutableStateOf(false) }
                    val isSelected = activeTileId == bucket.id
                    val bucketFg = if (isSelected) TvTokens.OnSecondaryContainer else TvTokens.OnSurface
                    Column(
                        modifier = Modifier
                            .width(142.dp)
                            .height(92.dp)
                            .clip(RoundedCornerShape(TvTokens.RadiusLg))
                            .background(if (isSelected) TvTokens.SecondaryContainer else TvTokens.SurfaceContainerHigh)
                            .border(
                                if (focused) 3.dp else 1.dp,
                                if (focused) TvTokens.FocusRing else if (isSelected) TvTokens.Primary else TvTokens.OutlineVariant,
                                RoundedCornerShape(TvTokens.RadiusLg)
                            )
                            .tvFocusableClick(
                                onClick = { focusedTileId = bucket.id; activeTileId = bucket.id },
                                onFocusedChange = {
                                    focused = it
                                    if (it) focusedTileId = bucket.id
                                }
                            )
                            .padding(12.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = bucket.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = bucketFg,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(bucket.subtitle, fontSize = 11.sp, color = TvTokens.OnSurfaceVariant)
                            Text("${bucket.matches.size}", fontFamily = TvTokens.MonoFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = bucketFg)
                        }
                    }
                }
            }

            // Context bar: "N channel(s) have the whole game" + purple "Network page →" pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = when {
                        activeBucket != null -> "${activeBucket.matches.size} channel${if (activeBucket.matches.size == 1) "" else "s"} in ${activeBucket.title}"
                        game.isFinal && replays.isNotEmpty() -> "${replays.size} catch-up archive${if (replays.size == 1) "" else "s"} ready"
                        game.broadcasts.isNotEmpty() -> "The league lists ${game.broadcasts.first()}"
                        else -> "Matched automatically from your playlists"
                    },
                    fontSize = 13.sp,
                    color = TvTokens.OnSurfaceVariant
                )
                if (selectedNetDef != null) {
                    TvCornerPill(
                        label = "${selectedNetDef.name} page",
                        icon = Icons.Rounded.ArrowForward,
                        primary = true,
                        onClick = { onOpenNetwork(selectedNetDef.id) }
                    )
                }
            }

            // Option Cards List (swaps cleanly when focusing Watch again vs a network tile!)
            LazyColumn(
                state = matchListState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                if (game.isFinal && activeTileId == null) {
                    // Video 2 Card 1: "Watch the highlights" (opens YouTube!)
                    item(key = "sb_highlights", contentType = "highlights") {
                        var hf by remember { mutableStateOf(false) }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                .background(TvTokens.SurfaceContainer)
                                .border(if (hf) 2.5.dp else 1.dp, if (hf) TvTokens.FocusRing else TvTokens.OutlineVariant, RoundedCornerShape(TvTokens.RadiusLg))
                                .tvFocusableClick(onClick = openHighlightsYouTube, onFocusedChange = { hf = it })
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(64.dp)) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(28.dp))
                                Text("Highlights", fontSize = 10.sp, color = TvTokens.OnSurfaceVariant)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Watch the highlights", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                                Text("Opens in YouTube", fontSize = 12.5.sp, color = TvTokens.OnSurfaceVariant)
                            }
                            Icon(Icons.Rounded.ArrowForward, null, tint = TvTokens.OnSurfaceVariant, modifier = Modifier.size(20.dp))
                        }
                    }

                    // Video 2 Card 2+: "Watch from the start" (real catch-up replays!)
                    if (replays.isNotEmpty()) {
                        itemsIndexed(
                            items = replays,
                            key = { _, r -> "sbrp_${r.channel.playlistId}_${r.channel.id}_${r.replayUrl.hashCode()}" },
                            contentType = { _, _ -> "replay_row" }
                        ) { idx, r ->
                            var rf by remember { mutableStateOf(false) }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                    .background(TvTokens.SurfaceContainer)
                                    .border(if (rf) 2.5.dp else 1.dp, if (rf) TvTokens.FocusRing else TvTokens.OutlineVariant, RoundedCornerShape(TvTokens.RadiusLg))
                                    .tvFocusableClick(
                                        onClick = {
                                            val q = replays.map { it.channel.copy(streamUrl = it.replayUrl, fallbackStreamUrl = null) }
                                            val chosen = r.channel.copy(streamUrl = r.replayUrl, fallbackStreamUrl = null)
                                            onWatchReplay(chosen, q, "Replay: ${game.displayMatchup}")
                                        },
                                        onFocusedChange = { rf = it }
                                    )
                                    .padding(horizontal = 18.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(64.dp)) {
                                        Icon(Icons.Rounded.History, null, tint = TvTokens.Primary, modifier = Modifier.size(28.dp))
                                        Text(if (idx == 0) "Top pick" else "Replay", fontSize = 10.sp, color = TvTokens.Primary, fontWeight = FontWeight.Bold)
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("Watch from the start", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                                        Text("${r.channel.name} · ${r.channel.playlistName}", fontSize = 12.5.sp, color = TvTokens.OnSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(r.programTitle, fontSize = 12.5.sp, color = TvTokens.OnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Icon(Icons.Rounded.CheckCircle, null, tint = TvTokens.Primary, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = if (r.isConfirmed) "Catch-up" else "Est.",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TvTokens.Primary
                                        )
                                    }
                                }
                                game.venue?.takeIf { it.isNotBlank() }?.let { v ->
                                    Text(
                                        text = "${game.awayTeam.displayName} vs ${game.homeTeam.displayName} at $v.",
                                        fontSize = 12.sp,
                                        color = TvTokens.OnSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                val listToShow = if (game.isFinal && catchupOnly && activeTileId == null) emptyList() else displayedMatches
                if (listToShow.isNotEmpty()) {
                    itemsIndexed(
                        items = listToShow,
                        key = { _, m -> "sbm_${m.channel.playlistId}_${m.channel.id}" },
                        contentType = { _, _ -> "match_row" }
                    ) { idx, m ->
                        val epg = m.channel.tvgId?.lowercase()?.let { epgNowMap[it] }
                        val health = healthResults[m.channel.id]
                        var cf by remember { mutableStateOf(false) }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                .background(TvTokens.SurfaceContainer)
                                .border(if (cf) 2.5.dp else 1.dp, if (cf) TvTokens.FocusRing else TvTokens.OutlineVariant, RoundedCornerShape(TvTokens.RadiusLg))
                                .tvFocusableClick(
                                    onClick = { onWatchChannel(m.channel, listToShow.map { it.channel }, game.displayMatchup) },
                                    onFocusedChange = { cf = it }
                                )
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                TvSmallLogo(m.channel.logoUrl, size = 38.dp, fallbackLabel = m.channel.name)
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(m.channel.name, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = buildString {
                                            if (idx == 0) append("Top pick · ")
                                            append(m.channel.playlistName.ifBlank { m.channel.groupTitle })
                                        },
                                        fontSize = 12.sp,
                                        color = TvTokens.OnSurfaceVariant
                                    )
                                    Text(
                                        text = epg?.title ?: m.matchReason ?: m.matchedBroadcast,
                                        fontSize = 12.5.sp,
                                        color = TvTokens.OnSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = when (health) {
                                        is StreamProbeStatus.OnAir -> "${tvChannelQualityMono(m.channel.name)} ✓"
                                        is StreamProbeStatus.NoSignal -> "Offline"
                                        is StreamProbeStatus.Checking -> "Scanning…"
                                        StreamProbeStatus.Unchecked, null -> tvChannelQualityMono(m.channel.name)
                                    },
                                    fontFamily = TvTokens.MonoFamily,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (health is StreamProbeStatus.NoSignal) TvTokens.Live else TvTokens.Verified
                                )
                            }
                            epg?.description?.takeIf { it.isNotBlank() }?.let { desc ->
                                Text(desc, fontSize = 12.sp, color = TvTokens.OnSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                } else if (!game.isFinal && matchedChannels.isEmpty()) {
                    item(key = "sb_empty_matches", contentType = "empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                .background(TvTokens.SurfaceContainer)
                                .border(1.dp, TvTokens.OutlineVariant, RoundedCornerShape(TvTokens.RadiusLg))
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("No matched channels yet. Try browsing Channels or syncing your playlist.", color = TvTokens.OnSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

private val SB_M_CLOCK_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

/**
 * Provider-friendly bounded-concurrency stream health prober (max 2 in-flight probes by default).
 * Launches concurrent child coroutines capped by [Semaphore], enforces [perStreamTimeoutMs] per stream,
 * and propagates cancellation cleanly when the user leaves the Game Hub.
 */
internal suspend fun probeStreamsBounded(
    channels: List<IptvChannel>,
    maxConcurrency: Int = 2,
    perStreamTimeoutMs: Long = 8_000L,
    onStatus: (String, StreamProbeStatus) -> Unit,
    prober: suspend (url: String, semaphore: Semaphore) -> StreamProbeStatus
) = coroutineScope {
    val sem = Semaphore(maxConcurrency.coerceAtLeast(1))
    channels.forEach { ch -> onStatus(ch.id, StreamProbeStatus.Checking) }
    channels.map { ch ->
        async {
            val res = runCatching {
                withTimeoutOrNull(perStreamTimeoutMs) {
                    prober(ch.streamUrl, sem)
                } ?: StreamProbeStatus.NoSignal("Timeout")
            }.getOrElse { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                StreamProbeStatus.NoSignal("Offline")
            }
            onStatus(ch.id, res)
        }
    }.awaitAll()
}

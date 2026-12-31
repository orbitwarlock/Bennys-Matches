package com.apexsports.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import com.apexsports.app.ApexSportsApp
import com.apexsports.app.data.iptv.StreamHealthProber
import com.apexsports.app.data.iptv.StreamProbeStatus
import com.apexsports.app.domain.matcher.BroadcastMatcher
import com.apexsports.app.domain.model.ChannelMatch
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.ReplayCandidate
import com.apexsports.app.ui.theme.ApexColors
import com.apexsports.app.ui.theme.TabularTextStyles
import com.apexsports.app.ui.theme.parseHexColor
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore

/**
 * Sleek team-gradient Watch & Stream Health Check overlay for mobile.
 * Probes matched IPTV channels with strict low concurrency, pinning "On Air" streams
 * at the top with corner ribbons and separating unreachable feeds into "No Signal".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchChannelsSheet(
    game: Game,
    matchedChannels: List<ChannelMatch>,
    allChannels: List<IptvChannel>,
    onTogglePinChannel: (broadcast: String, channelId: String, currentlyPinned: Boolean) -> Unit = { _, _, _ -> },
    onDismiss: () -> Unit,
    onWatchChannel: (IptvChannel, List<IptvChannel>, String) -> Unit,
    onWatchReplay: ((IptvChannel, List<IptvChannel>, String) -> Unit)? = null,
    onOpenSettings: () -> Unit
) {
    val ctx = LocalContext.current
    val container = remember(ctx) { (ctx.applicationContext as ApexSportsApp).container }
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val autoCheckEnabled by container.settingsRepository.autoCheckStreamHealth.collectAsStateWithLifecycle(true)
    val playerState by container.playbackManager.state.collectAsStateWithLifecycle()

    var showManualSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var probeBatchVersion by remember { mutableStateOf(0) }
    var probeAllRequested by remember { mutableStateOf(false) }
    val statusMap = remember(game.compositeKey) { mutableStateMapOf<String, StreamProbeStatus>() }

    // Safe concurrency: 1 while actively playing video or on strict 1-conn lines, else max 2
    val maxConn = remember { container.iptvRepository.getMaxActiveConnectionsAllowed() }
    val probeConcurrency = if (playerState.currentChannel != null || (maxConn != null && maxConn <= 1)) 1 else 2
    val semaphore = remember(probeConcurrency) { Semaphore(probeConcurrency) }

    // Replay discovery for completed games
    var replayCandidates by remember(game.compositeKey) { mutableStateOf<List<ReplayCandidate>>(emptyList()) }
    var isSearchingReplays by remember(game.compositeKey) { mutableStateOf(game.isFinal && allChannels.isNotEmpty()) }
    var replayFromKickoff by remember(game.compositeKey) { mutableStateOf(true) }

    LaunchedEffect(game.compositeKey, game.isFinal, allChannels.isNotEmpty()) {
        if (game.isFinal && allChannels.isNotEmpty()) {
            isSearchingReplays = true
            replayCandidates = runCatching { container.replayRepository.findReplaysForGame(game) }.getOrDefault(emptyList())
            isSearchingReplays = false
        }
    }

    // Seed cache statuses immediately on open
    LaunchedEffect(matchedChannels) {
        matchedChannels.forEach { m ->
            val cached = StreamHealthProber.getCached(m.channel.streamUrl)
            if (cached != null) statusMap[m.channel.streamUrl] = cached
        }
    }

    // Auto-probe top 12 matched channels (or all on "Check All")
    LaunchedEffect(game.compositeKey, matchedChannels, autoCheckEnabled, probeBatchVersion, probeAllRequested) {
        if (game.isFinal || matchedChannels.isEmpty()) return@LaunchedEffect
        if (!autoCheckEnabled && probeBatchVersion == 0 && !probeAllRequested) return@LaunchedEffect

        val targets = if (probeAllRequested) matchedChannels else matchedChannels.take(12)
        val force = probeBatchVersion > 0
        targets.forEach { m ->
            val url = m.channel.streamUrl
            if (force || statusMap[url] == null || statusMap[url] == StreamProbeStatus.Unchecked) {
                statusMap[url] = StreamProbeStatus.Checking
            }
        }
        coroutineScope {
            targets.map { match ->
                async {
                    val url = match.channel.streamUrl
                    val res = StreamHealthProber.probe(
                        url = url,
                        semaphore = semaphore,
                        forceRefresh = force
                    )
                    statusMap[url] = res
                }
            }.awaitAll()
        }
    }

    DisposableEffect(Unit) {
        onDispose { statusMap.clear() }
    }

    val retrySingle: (IptvChannel) -> Unit = { ch ->
        val url = ch.streamUrl
        StreamHealthProber.clearCacheFor(url)
        statusMap[url] = StreamProbeStatus.Checking
        scope.launch {
            statusMap[url] = StreamHealthProber.probe(url = url, semaphore = semaphore, forceRefresh = true)
        }
    }

    val awayTint = parseHexColor(game.awayTeam.colorHex, Color(0xFF1E3A5F))
    val homeTint = parseHexColor(game.homeTeam.colorHex, Color(0xFF8E6D1F))
    val sheetBgBrush = Brush.verticalGradient(
        0.0f to Color(0xFF0A141D),
        0.65f to Color(0xFF080D12),
        1.0f to Color(0xFF05080B)
    )
    val sheetGlowBrush = Brush.horizontalGradient(
        0.0f to awayTint.copy(alpha = 0.42f),
        0.48f to awayTint.copy(alpha = 0.14f),
        1.0f to homeTint.copy(alpha = 0.52f)
    )

    val startLabel = when {
        game.isLive -> game.shortDetail.ifBlank { "LIVE" }
        game.isFinal -> game.shortDetail.ifBlank { "FINAL" }
        else -> game.formattedLocalStartTime()
    }

    val matchedQueue = remember(matchedChannels) { matchedChannels.map { it.channel } }
    val manualResults = remember(searchQuery, allChannels) {
        if (searchQuery.isBlank()) allChannels.take(30)
        else {
            val q = searchQuery.trim().lowercase()
            allChannels.filter {
                it.name.lowercase().contains(q) ||
                    it.groupTitle.lowercase().contains(q) ||
                    it.tvgName?.lowercase()?.contains(q) == true
            }.take(30)
        }
    }

    val onAirOrPending = matchedChannels.filter { statusMap[it.channel.streamUrl] !is StreamProbeStatus.NoSignal }
    val noSignalList = matchedChannels.filter { statusMap[it.channel.streamUrl] is StreamProbeStatus.NoSignal }
    val checkingCount = matchedChannels.count { statusMap[it.channel.streamUrl] is StreamProbeStatus.Checking }
    val onAirCount = matchedChannels.count { statusMap[it.channel.streamUrl] is StreamProbeStatus.OnAir }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = Color(0xFF0A1219),
        contentColor = Color.White,
        dragHandle = null
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(sheetBgBrush)
                .background(sheetGlowBrush)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                // Drag Handle
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(40.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.35f))
                    )
                }

                // Header: Away Logo | Matchup + Time | Home Logo
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TeamLogo(
                        logoUrl = game.awayTeam.logoUrl,
                        abbreviation = game.awayTeam.abbreviation,
                        teamColorHex = game.awayTeam.colorHex,
                        size = 40.dp
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "${game.awayTeam.shortDisplayName} @ ${game.homeTeam.shortDisplayName}",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (checkingCount > 0) {
                                "$startLabel  •  Checking $checkingCount…"
                            } else if (onAirCount > 0 || noSignalList.isNotEmpty()) {
                                "$startLabel  •  $onAirCount On Air"
                            } else startLabel,
                            style = TabularTextStyles.clock,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }
                    TeamLogo(
                        logoUrl = game.homeTeam.logoUrl,
                        abbreviation = game.homeTeam.abbreviation,
                        teamColorHex = game.homeTeam.colorHex,
                        size = 40.dp
                    )
                }

                // Subtle action pills when channels exist
                if (allChannels.isNotEmpty() && !game.isFinal) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (matchedChannels.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color.Black.copy(alpha = 0.36f))
                                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                                    .clickable {
                                        probeAllRequested = true
                                        probeBatchVersion++
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Rounded.Refresh, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = if (matchedChannels.size > 12 && !probeAllRequested) "Check All (${matchedChannels.size})" else "Re-check Signal",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (showManualSearch) Color.White else Color.Black.copy(alpha = 0.36f))
                                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                                .clickable { showManualSearch = !showManualSearch }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(
                                    Icons.Rounded.Search,
                                    null,
                                    tint = if (showManualSearch) Color.Black else Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (showManualSearch) "Back to Matches" else "Search Channels",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (showManualSearch) Color.Black else Color.White
                                )
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(12.dp))
                }

                when {
                    allChannels.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.Black.copy(alpha = 0.42f))
                                .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp))
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Rounded.Tv, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(30.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("No IPTV playlist connected", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Add an Xtream Codes line or M3U playlist in Settings to stream this game.",
                                fontSize = 12.5.sp,
                                color = Color.White.copy(alpha = 0.7f),
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(ApexColors.PrimaryCta)
                                    .clickable(onClick = onOpenSettings)
                                    .padding(vertical = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Settings, null, tint = ApexColors.OnPrimaryCta, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Manage Playlists", fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = ApexColors.OnPrimaryCta)
                            }
                        }
                    }

                    showManualSearch || (!game.isFinal && matchedChannels.isEmpty()) -> {
                        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search your IPTV channels…", color = Color.White.copy(alpha = 0.5f)) },
                                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Color.White.copy(alpha = 0.7f)) },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Rounded.Close, "Clear", tint = Color.White.copy(alpha = 0.7f))
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color.White.copy(alpha = 0.5f),
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.16f),
                                    focusedContainerColor = Color.Black.copy(alpha = 0.45f),
                                    unfocusedContainerColor = Color.Black.copy(alpha = 0.35f),
                                    cursorColor = Color.White
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                                verticalArrangement = Arrangement.spacedBy(9.dp),
                                contentPadding = PaddingValues(bottom = 12.dp)
                            ) {
                                itemsIndexed(manualResults, key = { idx, c -> "ms_${c.id}_$idx" }) { _, ch ->
                                    SleekHealthChannelCard(
                                        channel = ch,
                                        subtitle = if (ch.playlistName.isNotBlank()) "${ch.groupTitle} • ${ch.playlistName}" else ch.groupTitle,
                                        qualityTag = BroadcastMatcher.extractQualityTag(ch.name),
                                        probeStatus = statusMap[ch.streamUrl] ?: StreamProbeStatus.Unchecked,
                                        onPlay = {
                                            game.broadcasts.firstOrNull()?.let { b ->
                                                onTogglePinChannel(b, ch.id, false)
                                            }
                                            onWatchChannel(ch, manualResults, game.displayMatchup)
                                        },
                                        onRetry = { retrySingle(ch) }
                                    )
                                }
                            }
                        }
                    }

                    game.isFinal -> {
                        if (isSearchingReplays) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 28.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Searching replay archives…", fontSize = 13.5.sp, color = Color.White.copy(alpha = 0.85f))
                            }
                        } else if (replayCandidates.isNotEmpty()) {
                            val queue = remember(replayCandidates, replayFromKickoff) {
                                replayCandidates.map { cand ->
                                    val url = container.replayRepository.buildCatchupUrlForMode(
                                        cand, fromKickoff = replayFromKickoff, gameStartEpochMillis = game.startEpochMillis
                                    )
                                    cand.channel.copy(streamUrl = url, fallbackStreamUrl = null)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(true to "From kickoff", false to "Whole broadcast").forEach { (isKo, lbl) ->
                                    val sel = replayFromKickoff == isKo
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(if (sel) Color.White else Color.Black.copy(alpha = 0.38f))
                                            .clickable { replayFromKickoff = isKo }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = lbl,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (sel) Color.Black else Color.White.copy(alpha = 0.8f)
                                        )
                                    }
                                }
                            }
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(9.dp)
                            ) {
                                itemsIndexed(replayCandidates, key = { i, c -> "rp_${c.channel.id}_$i" }) { idx, cand ->
                                    SleekHealthChannelCard(
                                        channel = cand.channel,
                                        subtitle = cand.reason,
                                        qualityTag = if (cand.isConfirmed) "EPG" else BroadcastMatcher.extractQualityTag(cand.channel.name),
                                        probeStatus = if (cand.isConfirmed) StreamProbeStatus.OnAir else StreamProbeStatus.Unchecked,
                                        onPlay = {
                                            val chosen = queue[idx]
                                            val label = "Replay: ${game.displayMatchup}"
                                            if (onWatchReplay != null) onWatchReplay(chosen, queue, label)
                                            else onWatchChannel(chosen, queue, label)
                                        },
                                        onRetry = {}
                                    )
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    "No replay archive found for this finished game yet.",
                                    fontSize = 13.5.sp,
                                    color = Color.White.copy(alpha = 0.78f),
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(Color.White)
                                        .clickable { showManualSearch = true }
                                        .padding(horizontal = 18.dp, vertical = 10.dp)
                                ) {
                                    Text("Search Channels", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                                }
                            }
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            // On Air / Checking / Unchecked Channels (highest match rank first)
                            itemsIndexed(
                                items = onAirOrPending,
                                key = { idx, m -> "live_${m.channel.id}_$idx" }
                            ) { _, match ->
                                val sub = buildString {
                                    append(match.matchReason ?: "Starts $startLabel")
                                    if (match.channel.playlistName.isNotBlank()) {
                                        append(" • ${match.channel.playlistName}")
                                    }
                                }
                                SleekHealthChannelCard(
                                    channel = match.channel,
                                    subtitle = sub,
                                    qualityTag = match.qualityTag ?: BroadcastMatcher.extractQualityTag(match.channel.name),
                                    probeStatus = statusMap[match.channel.streamUrl] ?: StreamProbeStatus.Unchecked,
                                    onPlay = {
                                        onWatchChannel(match.channel, matchedQueue, game.displayMatchup)
                                    },
                                    onRetry = { retrySingle(match.channel) }
                                )
                            }

                            // Separated "No Signal" section
                            if (noSignalList.isNotEmpty()) {
                                item(key = "no_signal_divider") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 10.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "No Signal",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White.copy(alpha = 0.72f)
                                        )
                                        HorizontalDivider(
                                            modifier = Modifier.weight(1f),
                                            color = Color.White.copy(alpha = 0.14f)
                                        )
                                    }
                                }
                                itemsIndexed(
                                    items = noSignalList,
                                    key = { idx, m -> "ns_${m.channel.id}_$idx" }
                                ) { _, match ->
                                    val probe = statusMap[match.channel.streamUrl] as? StreamProbeStatus.NoSignal
                                    val sub = buildString {
                                        append("Starts $startLabel")
                                        if (!probe?.reason.isNullOrBlank()) append(" • ${probe?.reason}")
                                    }
                                    SleekHealthChannelCard(
                                        channel = match.channel,
                                        subtitle = sub,
                                        qualityTag = match.qualityTag ?: BroadcastMatcher.extractQualityTag(match.channel.name),
                                        probeStatus = probe ?: StreamProbeStatus.NoSignal("Offline"),
                                        onPlay = {
                                            // Still let user force-try opening the stream manually
                                            onWatchChannel(match.channel, matchedQueue, game.displayMatchup)
                                        },
                                        onRetry = { retrySingle(match.channel) }
                                    )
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
private fun SleekHealthChannelCard(
    channel: IptvChannel,
    subtitle: String,
    qualityTag: String?,
    probeStatus: StreamProbeStatus,
    onPlay: () -> Unit,
    onRetry: () -> Unit
) {
    val isNoSignal = probeStatus is StreamProbeStatus.NoSignal
    val cardAlpha = if (isNoSignal) 0.72f else 1f
    val qualityBg = when (qualityTag?.uppercase()) {
        "4K", "UHD" -> Color(0xFFF6DC90)
        "FHD", "1080P" -> Color(0xFF0A7AFF)
        "EPG" -> Color(0xFF1FA94B)
        else -> Color(0xFF1FA94B)
    }
    val qualityFg = if (qualityTag?.uppercase() in setOf("4K", "UHD")) Color(0xFF111111) else Color.White

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(cardAlpha)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black.copy(alpha = if (isNoSignal) 0.50f else 0.40f))
            .border(
                width = 1.dp,
                color = if (isNoSignal) Color(0xFF8C3B3B).copy(alpha = 0.35f) else Color.White.copy(alpha = 0.10f),
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onPlay)
    ) {
        // Flush top-right corner status ribbon matching reference design
        when (probeStatus) {
            StreamProbeStatus.OnAir -> {
                Text(
                    text = "On Air",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(RoundedCornerShape(bottomStart = 8.dp, topEnd = 16.dp))
                        .background(Color(0xFF1F8F3D))
                        .padding(horizontal = 9.dp, vertical = 2.dp)
                )
            }
            StreamProbeStatus.Checking -> {
                Text(
                    text = "Checking",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFF6DC90),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(RoundedCornerShape(bottomStart = 8.dp, topEnd = 16.dp))
                        .background(Color(0xFF6B5318))
                        .padding(horizontal = 9.dp, vertical = 2.dp)
                )
            }
            is StreamProbeStatus.NoSignal -> {
                Text(
                    text = "No Signal",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFFFCFCB),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(RoundedCornerShape(bottomStart = 8.dp, topEnd = 16.dp))
                        .background(Color(0xFF70312C))
                        .padding(horizontal = 9.dp, vertical = 2.dp)
                )
            }
            StreamProbeStatus.Unchecked -> Unit
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Rounded square logo tile + overlapping bottom-right quality badge
            Box(modifier = Modifier.size(width = 56.dp, height = 52.dp)) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .align(Alignment.CenterStart)
                        .clip(RoundedCornerShape(11.dp))
                        .background(Color.White.copy(alpha = 0.08f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (!channel.logoUrl.isNullOrBlank()) {
                        SubcomposeAsyncImage(
                            model = channel.logoUrl,
                            contentDescription = channel.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(44.dp).padding(4.dp),
                            error = {
                                Icon(Icons.Rounded.Tv, null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(22.dp))
                            }
                        )
                    } else {
                        Icon(Icons.Rounded.Tv, null, tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(22.dp))
                    }
                }
                if (!qualityTag.isNullOrBlank()) {
                    Text(
                        text = qualityTag.uppercase(),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = qualityFg,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .clip(RoundedCornerShape(5.dp))
                            .background(qualityBg)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            // Title + subtitle
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp)
                    .padding(top = if (probeStatus != StreamProbeStatus.Unchecked) 4.dp else 0.dp)
            ) {
                Text(
                    text = channel.name,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.68f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Crisp white circular Play button OR circular Retry button for No Signal
            if (isNoSignal) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .padding(top = 4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .clickable(onClick = onRetry),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Retry signal check",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .padding(top = 4.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = onPlay),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play ${channel.name}",
                        tint = Color(0xFF111111),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

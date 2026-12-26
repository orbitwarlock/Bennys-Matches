package com.apexsports.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.apexsports.app.domain.matcher.BroadcastMatcher
import com.apexsports.app.domain.model.ChannelMatch
import com.apexsports.app.domain.model.FavoriteTeam
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.ui.theme.ApexColors
import com.apexsports.app.ui.theme.TabularTextStyles
import com.apexsports.app.ui.theme.parseHexColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchupBottomSheet(
    game: Game,
    matchedChannels: List<ChannelMatch>,
    allChannels: List<IptvChannel>,
    favoriteTeamKeys: Set<String>,
    onToggleFavoriteTeam: (FavoriteTeam) -> Unit,
    onTogglePinChannel: (broadcast: String, channelId: String, currentlyPinned: Boolean) -> Unit = { _, _, _ -> },
    onDismiss: () -> Unit,
    onWatchChannel: (IptvChannel, List<IptvChannel>, String) -> Unit,
    onWatchReplay: ((IptvChannel, List<IptvChannel>, String) -> Unit)? = null,
    onOpenStats: (() -> Unit)? = null,
    onOpenSettings: () -> Unit
) {
    val ctx = LocalContext.current
    val appContainer = remember(ctx) { (ctx.applicationContext as com.apexsports.app.ApexSportsApp).container }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val primaryActionFocus = remember { FocusRequester() }
    var searchQuery by remember { mutableStateOf("") }
    var showManualSearch by remember { mutableStateOf(false) }

    // Individual-game Replay discovery when game.isFinal
    var replayCandidates by remember(game.compositeKey) {
        mutableStateOf<List<com.apexsports.app.domain.model.ReplayCandidate>>(emptyList())
    }
    var isSearchingReplays by remember(game.compositeKey) { mutableStateOf(game.isFinal && allChannels.isNotEmpty()) }
    var replayFromKickoff by remember(game.compositeKey) { mutableStateOf(true) }

    LaunchedEffect(game.compositeKey, game.isFinal, allChannels.isNotEmpty()) {
        if (game.isFinal && allChannels.isNotEmpty()) {
            isSearchingReplays = true
            replayCandidates = runCatching {
                appContainer.replayRepository.findReplaysForGame(game)
            }.getOrDefault(emptyList())
            isSearchingReplays = false
        }
    }

    // On Android TV (and keyboard navigation), land initial focus straight on the Watch/Replay button — NOT the favorite star!
    LaunchedEffect(game.compositeKey, matchedChannels.isNotEmpty(), replayCandidates.isNotEmpty(), isSearchingReplays) {
        withFrameNanos { }
        withFrameNanos { }
        runCatching { primaryActionFocus.requestFocus() }
    }

    val awayTint = parseHexColor(game.awayTeam.colorHex, ApexColors.SecondarySurface)
    val homeTint = parseHexColor(game.homeTeam.colorHex, ApexColors.SecondarySurface)

    val awayFavKey = game.awayTeam.favoriteKey(game.league)
    val homeFavKey = game.homeTeam.favoriteKey(game.league)
    val isAwayFav = awayFavKey in favoriteTeamKeys
    val isHomeFav = homeFavKey in favoriteTeamKeys

    val primaryMatch = matchedChannels.firstOrNull()
    val matchedQueue = remember(matchedChannels) { matchedChannels.map { it.channel } }
    val manualResults = remember(searchQuery, allChannels) {
        if (searchQuery.isBlank()) {
            allChannels.take(30)
        } else {
            val q = searchQuery.trim().lowercase()
            allChannels.filter {
                it.name.lowercase().contains(q) ||
                    it.groupTitle.lowercase().contains(q) ||
                    it.tvgName?.lowercase()?.contains(q) == true
            }.take(30)
        }
    }

    val sheetContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = if (com.apexsports.app.BuildConfig.IS_TV) 18.dp else 0.dp, bottom = 22.dp)
        ) {
            // Matchup header card with rich brighter team-color gradient and favorite star toggles
            val headerBgBrush = Brush.linearGradient(
                0.0f to awayTint.copy(alpha = 0.90f),
                0.5f to Color(
                    red = (awayTint.red + homeTint.red) * 0.42f,
                    green = (awayTint.green + homeTint.green) * 0.42f,
                    blue = (awayTint.blue + homeTint.blue) * 0.42f,
                    alpha = 0.88f
                ),
                1.0f to homeTint.copy(alpha = 0.90f)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ApexColors.CardSurface)
                    .background(headerBgBrush)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.14f), Color.Black.copy(alpha = 0.36f))
                        )
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = game.leagueSubtitle ?: game.league.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = ApexColors.TextSecondary
                    )
                    if (game.isLive) {
                        LiveBadge(label = game.shortDetail.ifBlank { "LIVE" })
                    } else if (game.isFinal) {
                        Text(
                            text = game.shortDetail.ifBlank { "FINAL" }.uppercase(),
                            style = TabularTextStyles.clock,
                            color = ApexColors.TextSecondary
                        )
                    } else {
                        Text(
                            text = game.formattedLocalStartTime(),
                            style = TabularTextStyles.clock,
                            color = ApexColors.TextPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Away team + Favorite star
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        TeamLogo(
                            logoUrl = game.awayTeam.logoUrl,
                            abbreviation = game.awayTeam.abbreviation,
                            teamColorHex = game.awayTeam.colorHex,
                            size = 48.dp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (game.league.isCombat) game.awayTeam.shortDisplayName else game.awayTeam.abbreviation,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = { onToggleFavoriteTeam(game.awayTeam.toFavoriteTeam(game.league)) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = if (isAwayFav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = "Favorite ${game.awayTeam.displayName}",
                                    tint = if (isAwayFav) ApexColors.WarningAmber else ApexColors.TextTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        game.awayTeam.record?.let {
                            Text(text = it, style = TabularTextStyles.record)
                        }
                    }

                    // Scores or VS
                    Box(
                        modifier = Modifier.padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (game.isUpcoming) {
                            Text(
                                text = if (game.league.isCombat) "VS" else "AT",
                                style = MaterialTheme.typography.labelMedium,
                                color = ApexColors.TextTertiary,
                                fontWeight = FontWeight.Bold
                            )
                        } else if (game.league.isCombat && game.isFinal) {
                            Text(
                                text = game.shortDetail.ifBlank { "FINAL" },
                                style = TabularTextStyles.clock,
                                color = ApexColors.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = game.awayTeam.score,
                                    style = TabularTextStyles.scoreSheet,
                                    color = if (game.isFinal && game.homeTeam.isWinner && !game.awayTeam.isWinner)
                                        ApexColors.TextSecondary else ApexColors.TextPrimary
                                )
                                Text(
                                    text = "–",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = ApexColors.TextTertiary
                                )
                                Text(
                                    text = game.homeTeam.score,
                                    style = TabularTextStyles.scoreSheet,
                                    color = if (game.isFinal && game.awayTeam.isWinner && !game.homeTeam.isWinner)
                                        ApexColors.TextSecondary else ApexColors.TextPrimary
                                )
                            }
                        }
                    }

                    // Home team + Favorite star
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        TeamLogo(
                            logoUrl = game.homeTeam.logoUrl,
                            abbreviation = game.homeTeam.abbreviation,
                            teamColorHex = game.homeTeam.colorHex,
                            size = 48.dp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = if (game.league.isCombat) game.homeTeam.shortDisplayName else game.homeTeam.abbreviation,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = { onToggleFavoriteTeam(game.homeTeam.toFavoriteTeam(game.league)) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = if (isHomeFav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = "Favorite ${game.homeTeam.displayName}",
                                    tint = if (isHomeFav) ApexColors.WarningAmber else ApexColors.TextTertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        game.homeTeam.record?.let {
                            Text(text = it, style = TabularTextStyles.record)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                val metaParts = buildList {
                    if (game.broadcasts.isNotEmpty()) {
                        add("TV: ${game.broadcasts.joinToString(", ")}")
                    }
                    game.venue?.takeIf { it.isNotBlank() }?.let { add(it) }
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString("  •  "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ApexColors.TextSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (onOpenStats != null) {
                Spacer(modifier = Modifier.height(10.dp))
                var statsBtnFocused by remember { mutableStateOf(false) }
                OutlinedButton(
                    onClick = onOpenStats,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        width = if (statsBtnFocused) 2.5.dp else 1.dp,
                        color = if (statsBtnFocused) Color.White else ApexColors.PrimaryCta.copy(alpha = 0.55f)
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (statsBtnFocused) Color.White else ApexColors.SecondarySurface,
                        contentColor = if (statsBtnFocused) Color.Black else ApexColors.TextPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .onFocusChanged { statsBtnFocused = it.isFocused }
                ) {
                    Text(
                        text = "Team Stats, Box Score & Standings",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (statsBtnFocused) Color.Black else ApexColors.TextPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            when {
                allChannels.isEmpty() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(ApexColors.SecondarySurface)
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tv,
                            contentDescription = null,
                            tint = ApexColors.TextSecondary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No IPTV playlist connected",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Add one or more Xtream Codes accounts or M3U playlists in Settings to stream this matchup.",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = onOpenSettings,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ApexColors.TextPrimary,
                                contentColor = ApexColors.TrueBlack
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(primaryActionFocus)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Manage Playlists", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                game.isFinal -> {
                    if (isSearchingReplays) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(ApexColors.SecondarySurface)
                                .padding(vertical = 18.dp, horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(
                                color = ApexColors.TextPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Searching replays for this game…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ApexColors.TextPrimary
                            )
                        }
                    } else if (replayCandidates.isNotEmpty()) {
                        val topReplay = replayCandidates.first()
                        val replayQueue = remember(replayCandidates, replayFromKickoff) {
                            replayCandidates.map { cand ->
                                val url = appContainer.replayRepository.buildCatchupUrlForMode(
                                    cand,
                                    fromKickoff = replayFromKickoff,
                                    gameStartEpochMillis = game.startEpochMillis
                                )
                                cand.channel.copy(streamUrl = url, fallbackStreamUrl = null)
                            }
                        }
                        val launchReplay: (com.apexsports.app.domain.model.ReplayCandidate, Int) -> Unit = { cand, idx ->
                            val chosen = replayQueue[idx]
                            val label = "Replay: ${game.displayMatchup}"
                            if (onWatchReplay != null) onWatchReplay(chosen, replayQueue, label)
                            else onWatchChannel(chosen, replayQueue, label)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(true to "From kickoff", false to "Whole broadcast").forEach { (isKickoff, title) ->
                                val sel = replayFromKickoff == isKickoff
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (sel) ApexColors.TextPrimary else ApexColors.SecondarySurface)
                                        .clickable { replayFromKickoff = isKickoff }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = title,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (sel) ApexColors.TrueBlack else ApexColors.TextSecondary
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = { launchReplay(topReplay, 0) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ApexColors.TextPrimary,
                                contentColor = ApexColors.TrueBlack
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .focusRequester(primaryActionFocus)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Replay on ${topReplay.channel.name}",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (replayCandidates.size > 1) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "REPLAY ARCHIVES (${replayCandidates.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = ApexColors.TextSecondary,
                                letterSpacing = 0.7.sp
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 180.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(replayCandidates, key = { idx, c -> "rp_${c.channel.id}_$idx" }) { idx, cand ->
                                    val sub = buildString {
                                        append(cand.reason)
                                        if (cand.channel.playlistName.isNotBlank()) append(" • ${cand.channel.playlistName}")
                                    }
                                    SheetChannelRow(
                                        channel = cand.channel,
                                        subtitle = sub,
                                        qualityTag = if (cand.isConfirmed) "EPG" else null,
                                        isPinned = false,
                                        onTogglePin = {},
                                        onClick = { launchReplay(cand, idx) }
                                    )
                                }
                            }
                        }

                        if (!com.apexsports.app.BuildConfig.IS_TV) {
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedButton(
                                onClick = { showManualSearch = !showManualSearch },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, ApexColors.TertiarySurface),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Search, null, tint = ApexColors.TextPrimary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(if (showManualSearch) "Hide Manual Search" else "Search Another Channel", color = ApexColors.TextPrimary)
                            }
                        }
                    } else {
                        Text(
                            text = "No replay archive found for this completed game yet. You can still search your IPTV channels manually:",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ApexColors.TextSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        if (primaryMatch != null) {
                            Button(
                                onClick = {
                                    onWatchChannel(
                                        primaryMatch.channel,
                                        matchedQueue,
                                        "${game.awayTeam.abbreviation} @ ${game.homeTeam.abbreviation}"
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ApexColors.TextPrimary,
                                    contentColor = ApexColors.TrueBlack
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .focusRequester(primaryActionFocus)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Open ${primaryMatch.channel.name}", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }

                primaryMatch != null -> {
                    var watchBtnFocused by remember { mutableStateOf(false) }
                    Button(
                        onClick = {
                            onWatchChannel(
                                primaryMatch.channel,
                                matchedQueue,
                                "${game.awayTeam.abbreviation} @ ${game.homeTeam.abbreviation}"
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (watchBtnFocused) Color.White else ApexColors.PrimaryCta,
                            contentColor = if (watchBtnFocused) Color.Black else ApexColors.OnPrimaryCta
                        ),
                        border = if (watchBtnFocused) BorderStroke(3.dp, Color.White) else null,
                        shape = RoundedCornerShape(28.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .focusRequester(primaryActionFocus)
                            .onFocusChanged { watchBtnFocused = it.isFocused }
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                val prefix = if (game.isLive) "Watch Live on" else "Watch on"
                                Text(
                                    text = "$prefix ${primaryMatch.channel.name}",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (matchedQueue.size > 1) {
                                Text(
                                    text = "Auto-picks best feed • ${matchedQueue.size} backups ready",
                                    fontSize = 10.sp,
                                    color = (if (watchBtnFocused) Color.Black else ApexColors.OnPrimaryCta).copy(alpha = 0.72f),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Live Timeshift: "Start from Beginning" when game is live & matched channel supports catch-up
                    if (game.isLive && primaryMatch.channel.supportsCatchup && game.startEpochMillis != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val ctx = androidx.compose.ui.platform.LocalContext.current
                        OutlinedButton(
                            onClick = {
                                val iptvRepo = (ctx.applicationContext as com.apexsports.app.ApexSportsApp).container.iptvRepository
                                val startUrl = iptvRepo.buildCatchupUrl(primaryMatch.channel, game.startEpochMillis, 180)
                                onWatchChannel(
                                    primaryMatch.channel.copy(streamUrl = startUrl, fallbackStreamUrl = null),
                                    listOf(primaryMatch.channel),
                                    "Start Over: ${game.displayMatchup}"
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ApexColors.AccentBlue.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Start from Beginning (Catch-up)", color = ApexColors.AccentBlue, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    if (matchedChannels.size > 1) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "MATCHING & BACKUP FEEDS (${matchedChannels.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = ApexColors.TextSecondary,
                            letterSpacing = 0.7.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            itemsIndexed(matchedChannels, key = { idx, m -> "m_${m.channel.id}_$idx" }) { _, match ->
                                val sub = buildString {
                                    append(match.matchReason ?: "Matches ${match.matchedBroadcast}")
                                    if (match.channel.playlistName.isNotBlank()) {
                                        append(" • ${match.channel.playlistName}")
                                    }
                                }
                                SheetChannelRow(
                                    channel = match.channel,
                                    subtitle = sub,
                                    qualityTag = match.qualityTag,
                                    isPinned = match.isPinned,
                                    onTogglePin = {
                                        onTogglePinChannel(
                                            match.matchedBroadcast,
                                            match.channel.id,
                                            match.isPinned
                                        )
                                    },
                                    onClick = {
                                        onWatchChannel(
                                            match.channel,
                                            matchedQueue,
                                            "${game.awayTeam.abbreviation} @ ${game.homeTeam.abbreviation}"
                                        )
                                    }
                                )
                            }
                        }
                    }

                    if (!com.apexsports.app.BuildConfig.IS_TV) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { showManualSearch = !showManualSearch },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, ApexColors.TertiarySurface),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = ApexColors.TextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (showManualSearch) "Hide Manual Search" else "Search Another Channel",
                                color = ApexColors.TextPrimary
                            )
                        }
                    }
                }

                else -> {
                    Text(
                        text = if (game.broadcasts.isEmpty()) {
                            "No broadcast network listed yet. Search your IPTV channels manually:"
                        } else {
                            "No automatic match found for ${game.broadcasts.joinToString(", ")}. Pick a channel manually:"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = ApexColors.TextSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }

            // On Android TV, never auto-show the search TextField inside the Event Card so the virtual keyboard never pops up!
            val showSearchBox = !com.apexsports.app.BuildConfig.IS_TV && allChannels.isNotEmpty() && (
                showManualSearch ||
                    (!game.isFinal && primaryMatch == null) ||
                    (game.isFinal && !isSearchingReplays && replayCandidates.isEmpty())
                )
            if (showSearchBox) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search channels...", color = ApexColors.TextTertiary) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = ApexColors.TextSecondary
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear",
                                    tint = ApexColors.TextSecondary
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ApexColors.TextPrimary,
                        unfocusedBorderColor = ApexColors.HairlineBorder,
                        focusedContainerColor = ApexColors.TrueBlack,
                        unfocusedContainerColor = ApexColors.TrueBlack,
                        cursorColor = ApexColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(manualResults, key = { idx, ch -> "r_${ch.id}_$idx" }) { _, channel ->
                        val sub = if (channel.playlistName.isNotBlank()) {
                            "${channel.groupTitle} • ${channel.playlistName}"
                        } else {
                            channel.groupTitle
                        }
                        SheetChannelRow(
                            channel = channel,
                            subtitle = sub,
                            qualityTag = BroadcastMatcher.extractQualityTag(channel.name),
                            isPinned = false,
                            onTogglePin = game.broadcasts.firstOrNull()?.let { primaryBroadcast ->
                                { onTogglePinChannel(primaryBroadcast, channel.id, false) }
                            },
                            onClick = {
                                // Learn user's manual channel pick for future games on this network!
                                game.broadcasts.firstOrNull()?.let { primaryBroadcast ->
                                    onTogglePinChannel(primaryBroadcast, channel.id, false)
                                }
                                onWatchChannel(channel, manualResults, "Channels")
                            }
                        )
                    }
                    if (manualResults.isEmpty()) {
                        item {
                            Text(
                                text = "No channels match \"$searchQuery\"",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ApexColors.TextTertiary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }

    // On Android TV, render inside a rock-solid centered Dialog (ZERO ModalBottomSheet jump/bounce when scrolling feeds!)
    if (com.apexsports.app.BuildConfig.IS_TV) {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .heightIn(max = 580.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(ApexColors.CardSurface)
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
            ) {
                sheetContent()
            }
        }
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = ApexColors.CardSurface,
            contentColor = ApexColors.TextPrimary,
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 12.dp, bottom = 8.dp)
                        .width(38.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(ApexColors.TertiarySurface)
                )
            }
        ) {
            sheetContent()
        }
    }
}

@Composable
private fun SheetChannelRow(
    channel: IptvChannel,
    subtitle: String,
    qualityTag: String?,
    isPinned: Boolean = false,
    onTogglePin: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    var rowFocused by remember { mutableStateOf(false) }
    val rowBg = if (rowFocused) Color.White.copy(alpha = 0.16f) else ApexColors.TrueBlack
    val rowBorder = if (rowFocused) Color.White else ApexColors.HairlineBorder
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(rowBg)
            .border(if (rowFocused) 2.5.dp else 1.dp, rowBorder, RoundedCornerShape(12.dp))
            .onFocusChanged { rowFocused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(ApexColors.SecondarySurface),
            contentAlignment = Alignment.Center
        ) {
            if (!channel.logoUrl.isNullOrBlank()) {
                SubcomposeAsyncImage(
                    model = channel.logoUrl,
                    contentDescription = channel.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(34.dp)
                        .padding(3.dp),
                    error = {
                        Icon(
                            imageVector = Icons.Rounded.Tv,
                            contentDescription = null,
                            tint = ApexColors.TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Tv,
                    contentDescription = null,
                    tint = ApexColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = channel.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = ApexColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isPinned) {
            Text(
                text = "PIN",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = ApexColors.WarningAmber,
                modifier = Modifier
                    .clip(RoundedCornerShape(5.dp))
                    .background(ApexColors.SecondarySurface)
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }

        if (!qualityTag.isNullOrBlank()) {
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = qualityTag,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = ApexColors.TextPrimary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(ApexColors.SecondarySurface)
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            )
        }

        if (onTogglePin != null) {
            IconButton(onClick = onTogglePin, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = if (isPinned) "Unpin channel" else "Pin for this network",
                    tint = if (isPinned) ApexColors.WarningAmber else ApexColors.TextTertiary,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else {
            Spacer(modifier = Modifier.width(6.dp))
        }
        Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = "Play",
            tint = ApexColors.TextPrimary,
            modifier = Modifier.size(20.dp)
        )
    }
}

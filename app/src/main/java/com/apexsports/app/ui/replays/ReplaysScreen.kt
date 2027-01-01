package com.apexsports.app.ui.replays

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import com.apexsports.app.ui.components.eventCardSurfaceBackground
import com.apexsports.app.ui.theme.LocalEventCardStyle
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexsports.app.core.AppContainer
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.League
import com.apexsports.app.domain.model.ReplayCandidate
import com.apexsports.app.domain.model.ReplayEventGroup
import com.apexsports.app.domain.model.SpoilerSettings
import com.apexsports.app.ui.components.BennysBrandIcon
import com.apexsports.app.ui.components.TeamLogo
import com.apexsports.app.ui.theme.ApexColors
import com.apexsports.app.ui.theme.TabularTextStyles
import com.apexsports.app.ui.theme.parseHexColor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class ReplaySportFilter(val label: String) {
    ALL("All"),
    SOCCER("Soccer"),
    FOOTBALL("Football"),
    BASKETBALL("Basketball"),
    HOCKEY("Hockey"),
    BASEBALL("Baseball"),
    BOXING("Boxing"),
    MMA("MMA"),
    MOTORSPORT("F1"),
    TENNIS("Tennis"),
    GOLF("Golf")
}

private fun League.toReplaySportFilter(): ReplaySportFilter = when (this) {
    League.NFL, League.NCAAF -> ReplaySportFilter.FOOTBALL
    League.NBA, League.WNBA, League.NCAAM, League.NCAAW -> ReplaySportFilter.BASKETBALL
    League.NHL -> ReplaySportFilter.HOCKEY
    League.MLB -> ReplaySportFilter.BASEBALL
    League.BOXING -> ReplaySportFilter.BOXING
    League.UFC -> ReplaySportFilter.MMA
    League.F1 -> ReplaySportFilter.MOTORSPORT
    League.ATP, League.WTA -> ReplaySportFilter.TENNIS
    League.PGA -> ReplaySportFilter.GOLF
    else -> ReplaySportFilter.SOCCER
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReplaysScreen(
    container: AppContainer,
    onWatchReplay: (IptvChannel, List<IptvChannel>, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val spoilers by container.settingsRepository.spoilerSettings.collectAsStateWithLifecycle(
        initialValue = SpoilerSettings()
    )
    val favoriteTeams by container.settingsRepository.favoriteTeams.collectAsStateWithLifecycle(
        initialValue = emptyList()
    )
    val favoriteKeys = remember(favoriteTeams) { favoriteTeams.map { it.key }.toSet() }

    // Paint cached replays instantaneously with 0ms spinner!
    var groups by remember { mutableStateOf(container.replayRepository.getCachedReplays()) }
    var isLoading by remember { mutableStateOf(groups.isEmpty()) }
    var isRescanning by remember { mutableStateOf(false) }

    var showAllScores by remember { mutableStateOf(false) }
    var revealedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedSport by remember { mutableStateOf(ReplaySportFilter.ALL) }
    var selectedLeague by remember { mutableStateOf<League?>(null) }
    var selectedGroupForSheet by remember { mutableStateOf<ReplayEventGroup?>(null) }

    fun scan(force: Boolean) {
        scope.launch {
            val order = container.settingsRepository.leagueOrder.first()
            val hidden = container.settingsRepository.hiddenLeagues.first()
            val visible = order.filter { it !in hidden && it != League.ALL }
            if (!force && container.replayRepository.hasValidCache(visible)) {
                groups = container.replayRepository.getCachedReplays()
                isLoading = false
                isRescanning = false
                return@launch
            }
            if (groups.isEmpty()) isLoading = true else isRescanning = true
            groups = container.replayRepository.getReplays(visible, forceRefresh = force)
            isLoading = false
            isRescanning = false
        }
    }

    LaunchedEffect(Unit) { scan(force = false) }

    val availableSports = remember(groups) {
        val present = groups.map { it.game.league.toReplaySportFilter() }.toSet()
        listOf(ReplaySportFilter.ALL) + ReplaySportFilter.entries.filter { it != ReplaySportFilter.ALL && it in present }
    }

    val leaguesInSelectedSport = remember(groups, selectedSport) {
        if (selectedSport == ReplaySportFilter.ALL) emptyList()
        else groups
            .filter { it.game.league.toReplaySportFilter() == selectedSport }
            .map { it.game.league }
            .distinct()
    }

    val filteredGroups = remember(groups, selectedSport, selectedLeague) {
        groups.filter { grp ->
            val sportOk = selectedSport == ReplaySportFilter.ALL || grp.game.league.toReplaySportFilter() == selectedSport
            val leagueOk = selectedLeague == null || grp.game.league == selectedLeague
            sportOk && leagueOk
        }
    }

    val globalScoresHidden = spoilers.hideReplayScores && !showAllScores

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ApexColors.TrueBlack)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BennysBrandIcon(size = 32.dp)
                    Text("Replays", style = MaterialTheme.typography.displayLarge)
                }
                Text(
                    text = "Cached • Auto-refreshes every 6 hours",
                    fontSize = 11.sp,
                    color = ApexColors.TextSecondary,
                    modifier = Modifier.padding(start = 42.dp)
                )
            }
            IconButton(
                onClick = { scan(force = true) },
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(ApexColors.CardSurface)
            ) {
                if (isRescanning) {
                    CircularProgressIndicator(
                        color = ApexColors.TextPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(Icons.Rounded.Refresh, "Rescan replays", tint = ApexColors.TextPrimary)
                }
            }
        }

        // Filter row: Show scores toggle + All + Sports chips (matching screenshot)
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "chip_toggle_scores") {
                val showing = !globalScoresHidden
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            if (showing) ApexColors.WarningAmber.copy(alpha = 0.2f)
                            else ApexColors.CardSurface
                        )
                        .border(
                            1.dp,
                            if (showing) ApexColors.WarningAmber else ApexColors.HairlineBorder,
                            RoundedCornerShape(20.dp)
                        )
                        .clickable {
                            showAllScores = !showAllScores
                            if (!showAllScores) revealedKeys = emptySet()
                        }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (showing) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = null,
                        tint = if (showing) ApexColors.WarningAmber else ApexColors.TextPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (showing) "Hide scores" else "Show scores",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (showing) ApexColors.WarningAmber else ApexColors.TextPrimary
                    )
                }
            }

            items(availableSports, key = { it.name }) { sport ->
                val selected = sport == selectedSport
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (selected) ApexColors.TextPrimary else ApexColors.CardSurface)
                        .border(
                            1.dp,
                            if (selected) ApexColors.TextPrimary else ApexColors.HairlineBorder,
                            RoundedCornerShape(20.dp)
                        )
                        .clickable {
                            selectedSport = sport
                            selectedLeague = null
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = sport.label,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) ApexColors.TrueBlack else ApexColors.TextSecondary
                    )
                }
            }
        }

        // Optional league sub-chips when a sport has multiple leagues (e.g. Soccer -> EPL, Bundesliga, La Liga)
        if (leaguesInSelectedSport.size > 1) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item(key = "subleague_all") {
                    val sel = selectedLeague == null
                    SmallFilterChip("All ${selectedSport.label}", sel) { selectedLeague = null }
                }
                items(leaguesInSelectedSport, key = { it.id }) { league ->
                    SmallFilterChip(league.label, selectedLeague == league) { selectedLeague = league }
                }
            }
        }

        // Subtle summary line
        if (!isLoading && filteredGroups.isNotEmpty()) {
            val withStreams = filteredGroups.count { it.candidates.isNotEmpty() }
            Text(
                text = buildString {
                    append("${filteredGroups.size} matches")
                    if (withStreams > 0) append(" • $withStreams with streams")
                    append(" • Newest first")
                    if (isRescanning) append(" • Refreshing…")
                },
                style = MaterialTheme.typography.labelSmall,
                color = ApexColors.TextSecondary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
        }

        when {
            isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(color = ApexColors.TextPrimary, strokeWidth = 2.5.dp)
                    Text(
                        "Scanning archived broadcasts…",
                        style = MaterialTheme.typography.labelSmall,
                        color = ApexColors.TextSecondary
                    )
                }
            }

            filteredGroups.isEmpty() -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(Icons.Rounded.History, null, tint = ApexColors.TextTertiary, modifier = Modifier.size(44.dp))
                Spacer(modifier = Modifier.height(10.dp))
                Text("No completed games found", style = MaterialTheme.typography.titleMedium, color = ApexColors.TextPrimary)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Connect a catch-up capable IPTV playlist and sync your XMLTV guide to discover archived broadcasts.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ApexColors.TextSecondary,
                    textAlign = TextAlign.Center
                )
            }

            else -> LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(filteredGroups, key = { idx, grp -> "replay_${grp.game.compositeKey}_$idx" }) { _, group ->
                    val game = group.game
                    val isRevealed = game.compositeKey in revealedKeys
                    val hideScore = globalScoresHidden && !isRevealed
                    ReplayMatchCard(
                        group = group,
                        hideScore = hideScore,
                        canPeek = globalScoresHidden,
                        favoriteTeamKeys = favoriteKeys,
                        onTogglePeek = {
                            revealedKeys = if (isRevealed) revealedKeys - game.compositeKey
                            else revealedKeys + game.compositeKey
                        },
                        onOpen = { selectedGroupForSheet = group }
                    )
                }
            }
        }
    }

    val activeSheetGroup = selectedGroupForSheet
    if (activeSheetGroup != null) {
        val game = activeSheetGroup.game
        val isIndividuallyRevealed = game.compositeKey in revealedKeys
        val sheetHideScore = globalScoresHidden && !isIndividuallyRevealed

        ReplayDetailSheet(
            group = activeSheetGroup,
            hideScore = sheetHideScore,
            favoriteTeamKeys = favoriteKeys,
            onToggleScore = {
                revealedKeys = if (isIndividuallyRevealed) revealedKeys - game.compositeKey
                else revealedKeys + game.compositeKey
            },
            onDismiss = { selectedGroupForSheet = null },
            onPlayCandidate = { candidate, fromKickoff ->
                val ordered = listOf(candidate) + activeSheetGroup.candidates.filterNot { it.channel.id == candidate.channel.id }
                val queue = ordered.map { c ->
                    c.channel.copy(
                        streamUrl = container.replayRepository.buildCatchupUrlForMode(
                            candidate = c,
                            fromKickoff = fromKickoff,
                            gameStartEpochMillis = game.startEpochMillis
                        ),
                        fallbackStreamUrl = null
                    )
                }
                selectedGroupForSheet = null
                onWatchReplay(queue.first(), queue, "Replay: ${game.displayMatchup}")
            }
        )
    }
}

@Composable
private fun ReplayMatchCard(
    group: ReplayEventGroup,
    hideScore: Boolean,
    canPeek: Boolean = false,
    favoriteTeamKeys: Set<String>,
    onTogglePeek: () -> Unit = {},
    onOpen: () -> Unit
) {
    val game = group.game
    val cardStyle = LocalEventCardStyle.current
    val awayTint = parseHexColor(game.awayTeam.colorHex, ApexColors.SecondarySurface)
    val homeTint = parseHexColor(game.homeTeam.colorHex, ApexColors.SecondarySurface)
    val cardShape = RoundedCornerShape(18.dp)
    val hasConfirmed = group.candidates.any { it.isConfirmed }
    val streamCount = group.candidates.size

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .eventCardSurfaceBackground(
                style = cardStyle,
                awayTint = awayTint,
                homeTint = homeTint,
                cardSurface = ApexColors.CardSurface
            )
            .border(1.dp, Color.White.copy(alpha = 0.22f), cardShape)
            .clickable(onClick = onOpen)
            .padding(14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top row: League full name + "Aired today" / "Aired yesterday"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(awayTint)
                    )
                    Text(
                        text = game.leagueSubtitle ?: game.league.fullName,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ApexColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (canPeek) {
                        Text(
                            text = if (hideScore) "Peek" else "Hide",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black.copy(alpha = 0.42f))
                                .clickable(onClick = onTogglePeek)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = group.airedLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ApexColors.TextPrimary.copy(alpha = 0.88f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Away & Home team rows with crisp TeamLogos + optional score
            ReplayTeamLine(
                logoUrl = game.awayTeam.logoUrl,
                abbreviation = game.awayTeam.abbreviation,
                name = game.awayTeam.shortDisplayName.ifBlank { game.awayTeam.displayName },
                colorHex = game.awayTeam.colorHex,
                isFavorite = game.awayTeam.favoriteKey(game.league) in favoriteTeamKeys,
                score = if (hideScore) null else game.awayTeam.score
            )
            Spacer(modifier = Modifier.height(10.dp))
            ReplayTeamLine(
                logoUrl = game.homeTeam.logoUrl,
                abbreviation = game.homeTeam.abbreviation,
                name = game.homeTeam.shortDisplayName.ifBlank { game.homeTeam.displayName },
                colorHex = game.homeTeam.colorHex,
                isFavorite = game.homeTeam.favoriteKey(game.league) in favoriteTeamKeys,
                score = if (hideScore) null else game.homeTeam.score
            )

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(thickness = 0.5.dp, color = ApexColors.HairlineBorder.copy(alpha = 0.8f))
            Spacer(modifier = Modifier.height(12.dp))

            // Footer: stream count + Replay pill button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (streamCount > 0) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (hasConfirmed) ApexColors.SuccessGreen else ApexColors.WarningAmber)
                        )
                    }
                    Text(
                        text = when {
                            streamCount == 0 -> "No archive match"
                            streamCount == 1 -> "1 stream"
                            else -> "$streamCount streams"
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (streamCount > 0) ApexColors.TextPrimary.copy(alpha = 0.85f) else ApexColors.TextTertiary
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            if (streamCount > 0) ApexColors.TextPrimary else ApexColors.SecondarySurface
                        )
                        .clickable(onClick = onOpen)
                        .padding(horizontal = 18.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = if (streamCount > 0) "Replay" else "Details",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (streamCount > 0) ApexColors.TrueBlack else ApexColors.TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun ReplayTeamLine(
    logoUrl: String?,
    abbreviation: String,
    name: String,
    colorHex: String?,
    isFavorite: Boolean,
    score: String?
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TeamLogo(
            logoUrl = logoUrl,
            abbreviation = abbreviation,
            teamColorHex = colorHex,
            size = 32.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = ApexColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (isFavorite) {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = "Favorite team",
                    tint = ApexColors.WarningAmber,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        if (score != null) {
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier.widthIn(min = 44.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                Text(
                    text = score,
                    style = TabularTextStyles.scoreLarge,
                    color = ApexColors.TextPrimary,
                    textAlign = TextAlign.End,
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReplayDetailSheet(
    group: ReplayEventGroup,
    hideScore: Boolean,
    favoriteTeamKeys: Set<String>,
    onToggleScore: () -> Unit,
    onDismiss: () -> Unit,
    onPlayCandidate: (ReplayCandidate, Boolean) -> Unit
) {
    val game = group.game
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var fromKickoff by remember(game.compositeKey) { mutableStateOf(true) }

    val awayTint = parseHexColor(game.awayTeam.colorHex, ApexColors.SecondarySurface)
    val homeTint = parseHexColor(game.homeTeam.colorHex, ApexColors.SecondarySurface)
    val topCandidate = group.candidates.firstOrNull()
    val windowLabel = remember(topCandidate, game.startEpochMillis) {
        val startMs = topCandidate?.startEpochMillis ?: game.startEpochMillis
        val endMs = topCandidate?.endEpochMillis ?: game.startEpochMillis?.plus(2 * 3600_000L)
        if (startMs != null && endMs != null) {
            formatTimeWindow(startMs, endMs)
        } else {
            group.airedLabel
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ApexColors.TrueBlack,
        contentColor = ApexColors.TextPrimary,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(ApexColors.TextTertiary.copy(alpha = 0.6f))
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Sheet Header: League name + Close
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = game.leagueSubtitle ?: game.league.fullName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = ApexColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                TextButton(onClick = onDismiss) {
                    Text("Close", color = ApexColors.TextSecondary, fontWeight = FontWeight.SemiBold)
                }
            }

            // Hero Team-Color Gradient Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                awayTint.copy(alpha = 0.68f),
                                ApexColors.CardSurface.copy(alpha = 0.85f),
                                homeTint.copy(alpha = 0.68f)
                            )
                        )
                    )
                    .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = 22.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Away team
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TeamLogo(
                            logoUrl = game.awayTeam.logoUrl,
                            abbreviation = game.awayTeam.abbreviation,
                            teamColorHex = game.awayTeam.colorHex,
                            size = 56.dp
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = game.awayTeam.shortDisplayName.ifBlank { game.awayTeam.abbreviation },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (game.awayTeam.favoriteKey(game.league) in favoriteTeamKeys) {
                                Icon(Icons.Rounded.Star, null, tint = ApexColors.WarningAmber, modifier = Modifier.size(13.dp))
                            }
                        }
                    }

                    // Center FINAL + Score
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 8.dp)
                    ) {
                        Text(
                            text = "FINAL",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                        Text(
                            text = if (hideScore) "– : –" else "${game.awayTeam.score} : ${game.homeTeam.score}",
                            style = TabularTextStyles.scoreLarge,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }

                    // Home team
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TeamLogo(
                            logoUrl = game.homeTeam.logoUrl,
                            abbreviation = game.homeTeam.abbreviation,
                            teamColorHex = game.homeTeam.colorHex,
                            size = 56.dp
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = game.homeTeam.shortDisplayName.ifBlank { game.homeTeam.abbreviation },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (game.homeTeam.favoriteKey(game.league) in favoriteTeamKeys) {
                                Icon(Icons.Rounded.Star, null, tint = ApexColors.WarningAmber, modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                }
            }

            // Broadcast Window Subtitle
            Text(
                text = windowLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = ApexColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            // Show / Hide result button
            Button(
                onClick = onToggleScore,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ApexColors.SecondarySurface,
                    contentColor = ApexColors.TextPrimary
                )
            ) {
                Icon(
                    imageVector = if (hideScore) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (hideScore) "Show result" else "Hide result",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (topCandidate != null) {
                // Segmented Toggle: From kickoff | Whole broadcast
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ApexColors.CardSurface)
                        .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(14.dp))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SegmentedModeButton(
                        label = "From kickoff",
                        selected = fromKickoff,
                        onClick = { fromKickoff = true },
                        modifier = Modifier.weight(1f)
                    )
                    SegmentedModeButton(
                        label = "Whole broadcast",
                        selected = !fromKickoff,
                        onClick = { fromKickoff = false },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Primary Play Recording button
                Button(
                    onClick = { onPlayCandidate(topCandidate, fromKickoff) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ApexColors.TextPrimary,
                        contentColor = ApexColors.TrueBlack
                    )
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(22.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Play recording",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = if (fromKickoff) "Uses the scheduled start when it falls within the recording."
                    else "Plays the entire archived broadcast from the beginning.",
                    style = MaterialTheme.typography.labelSmall,
                    color = ApexColors.TextTertiary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(4.dp))

                // Archive list header
                Text(
                    text = "IN YOUR CHANNELS' ARCHIVE • ${group.candidates.size}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = ApexColors.TextSecondary,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )

                // Archive channels list (scrolls smoothly with the sheet)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    group.candidates.forEach { candidate ->
                        val ch = candidate.channel
                        val subtitle = buildString {
                            if (ch.playlistName.isNotBlank()) append(ch.playlistName).append(" • ")
                            append(formatTimeWindow(candidate.startEpochMillis, candidate.endEpochMillis))
                            if (ch.catchupDays > 0) append(" • ${ch.catchupDays}d archive")
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(ApexColors.CardSurface)
                                .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(14.dp))
                                .clickable { onPlayCandidate(candidate, fromKickoff) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = ch.name,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ApexColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = subtitle,
                                    fontSize = 11.sp,
                                    color = ApexColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = candidate.reason,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (candidate.isConfirmed) ApexColors.SuccessGreen else ApexColors.WarningAmber
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(ApexColors.TextPrimary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Play ${ch.name}",
                                    tint = ApexColors.TrueBlack,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(ApexColors.CardSurface)
                        .border(1.dp, ApexColors.HairlineBorder, RoundedCornerShape(14.dp))
                        .padding(18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No catch-up recordings matched yet.\nMake sure your playlist supports catch-up/timeshift and your XMLTV guide is synced.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ApexColors.TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun SegmentedModeButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) ApexColors.TextPrimary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) ApexColors.TrueBlack else ApexColors.TextSecondary
        )
    }
}

@Composable
private fun SmallFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) ApexColors.SecondarySurface else ApexColors.TrueBlack)
            .border(
                1.dp,
                if (selected) ApexColors.TextPrimary.copy(alpha = 0.5f) else ApexColors.HairlineBorder,
                RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) ApexColors.TextPrimary else ApexColors.TextSecondary
        )
    }
}

private fun formatTimeWindow(startMillis: Long, endMillis: Long): String {
    val zone = ZoneId.systemDefault()
    val startZdt = Instant.ofEpochMilli(startMillis).atZone(zone)
    val endZdt = Instant.ofEpochMilli(endMillis).atZone(zone)
    return "${DATE_SHORT_FMT.format(startZdt)} • ${TIME_SHORT_FMT.format(startZdt)} – ${TIME_SHORT_FMT.format(endZdt)}"
}

private val DATE_SHORT_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d")
private val TIME_SHORT_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

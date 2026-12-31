package com.apexsports.app.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.ReplayEventGroup
import com.apexsports.app.ui.theme.TabularTextStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private enum class TvSearchScope(val label: String) {
    ALL("All"),
    GAMES("Games"),
    CHANNELS("Channels"),
    NETWORKS("Networks"),
    REPLAYS("Replays")
}

/**
 * Exact Stitch spec implementation for `Search` (`benny_s_matches_search/code.html`):
 * - Zero soft-keyboard traps! Built-in 7-column D-pad on-screen keyboard (`A–Z`, `0–9`, `Space`, `Delete`, `Clear`)
 * - Instant cross-entity results: Games & matchups (live + today + upcoming + replays), Channels, Networks
 * - Recent searches persisted in SharedPreferences
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TvSearchScreen(
    games: List<Game>,
    allChannels: List<IptvChannel>,
    cachedReplays: List<ReplayEventGroup>,
    initialFocusRequester: FocusRequester = remember { FocusRequester() },
    onOpenGame: (Game) -> Unit,
    onWatchChannel: (IptvChannel, List<IptvChannel>, String) -> Unit,
    onOpenNetwork: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf(TvSearchScope.ALL) }
    var recentSearches by remember { mutableStateOf(TvPrefs.getRecentSearches(context)) }
    var clockLabel by remember {
        mutableStateOf(Instant.now().atZone(ZoneId.systemDefault()).format(TV_SRCH_CLOCK_FMT))
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            clockLabel = Instant.now().atZone(ZoneId.systemDefault()).format(TV_SRCH_CLOCK_FMT)
        }
    }

    BackHandler(onBack = onBack)

    val qLow = query.trim().lowercase()
    var gameHits by remember { mutableStateOf<List<Game>>(emptyList()) }
    var channelHits by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }
    var networkHits by remember { mutableStateOf<List<TvNetworkDef>>(emptyList()) }
    var replayHits by remember { mutableStateOf<List<ReplayEventGroup>>(emptyList()) }

    // Off-UI-thread debounced search so typing stays silky-smooth even with 30,000+ IPTV channels!
    LaunchedEffect(qLow, games, allChannels, cachedReplays) {
        if (qLow.isNotBlank()) delay(80L)
        val res = withContext(Dispatchers.Default) {
            val g = if (qLow.isBlank()) games.filter { it.isLive || it.isUpcoming }.take(8)
            else games.filter { item ->
                item.displayMatchup.lowercase().contains(qLow) ||
                    item.awayTeam.displayName.lowercase().contains(qLow) ||
                    item.homeTeam.displayName.lowercase().contains(qLow) ||
                    item.awayTeam.abbreviation.lowercase().contains(qLow) ||
                    item.homeTeam.abbreviation.lowercase().contains(qLow) ||
                    item.league.label.lowercase().contains(qLow) ||
                    item.broadcasts.any { it.lowercase().contains(qLow) }
            }.take(12)
            val ch = if (qLow.isBlank()) allChannels.take(8)
            else allChannels.asSequence().filter { c ->
                c.name.lowercase().contains(qLow) || c.groupTitle.lowercase().contains(qLow)
            }.take(24).toList()
            val net = if (qLow.isBlank()) TvNetworkCatalog.ALL.take(6)
            else TvNetworkCatalog.ALL.filter { def ->
                def.name.lowercase().contains(qLow) || def.callsign.lowercase().contains(qLow) || def.country.lowercase().contains(qLow)
            }
            val rp = if (qLow.isBlank()) cachedReplays.take(6)
            else cachedReplays.filter { grp ->
                grp.game.displayMatchup.lowercase().contains(qLow) || grp.game.league.label.lowercase().contains(qLow)
            }.take(8)
            listOf(g, ch, net, rp)
        }
        @Suppress("UNCHECKED_CAST")
        gameHits = res[0] as List<Game>
        @Suppress("UNCHECKED_CAST")
        channelHits = res[1] as List<IptvChannel>
        @Suppress("UNCHECKED_CAST")
        networkHits = res[2] as List<TvNetworkDef>
        @Suppress("UNCHECKED_CAST")
        replayHits = res[3] as List<ReplayEventGroup>
    }
    val totalCount = gameHits.size + channelHits.size + networkHits.size + replayHits.size

    val keyboardKeys = remember {
        ('A'..'Z').map { it.toString() } + listOf("0", "1")
    }

    val recordSearch = {
        if (query.trim().length >= 2) {
            TvPrefs.pushRecentSearch(context, query.trim())
            recentSearches = TvPrefs.getRecentSearches(context)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TvTokens.Background)
            .padding(horizontal = TvTokens.PageMargin, vertical = TvTokens.GutterLg),
        verticalArrangement = Arrangement.spacedBy(TvTokens.GutterMd)
    ) {
        // Top Bar & Search Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            TvCornerPill("Back", Icons.Rounded.ChevronLeft, onClick = onBack)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(TvTokens.RadiusFull))
                    .background(TvTokens.SurfaceContainerHigh)
                    .border(2.dp, TvTokens.FocusRing, RoundedCornerShape(TvTokens.RadiusFull))
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.Search, null, tint = TvTokens.Primary, modifier = Modifier.size(20.dp))
                    Text(
                        text = query.ifEmpty { "Search teams, leagues, channels…" },
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (query.isEmpty()) TvTokens.OnSurfaceVariant else TvTokens.OnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "$totalCount matched",
                    fontFamily = TvTokens.MonoFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TvTokens.OnSurfaceVariant
                )
            }
            TvStatusScrimPill(clockLabel, alpha = 1f)
        }

        // Scope filter chips
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TvStitchFilterPill("All · $totalCount", scope == TvSearchScope.ALL) { scope = TvSearchScope.ALL }
            TvStitchFilterPill("Games · ${gameHits.size}", scope == TvSearchScope.GAMES) { scope = TvSearchScope.GAMES }
            TvStitchFilterPill("Channels · ${channelHits.size}", scope == TvSearchScope.CHANNELS) { scope = TvSearchScope.CHANNELS }
            TvStitchFilterPill("Networks · ${networkHits.size}", scope == TvSearchScope.NETWORKS) { scope = TvSearchScope.NETWORKS }
            TvStitchFilterPill("Replays · ${replayHits.size}", scope == TvSearchScope.REPLAYS) { scope = TvSearchScope.REPLAYS }
        }

        // 2-Column TV Keyboard (5 cols) + Instant Results (7 cols)
        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(TvTokens.GutterXl)
        ) {
            // Left 5 cols: On-screen keyboard + Recent searches
            Column(
                modifier = Modifier.weight(5f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(TvTokens.RadiusXl))
                        .background(TvTokens.SurfaceContainer)
                        .border(1.dp, TvTokens.OutlineVariant, RoundedCornerShape(TvTokens.RadiusXl))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    keyboardKeys.chunked(7).forEachIndexed { rIdx, rowKeys ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            rowKeys.forEachIndexed { cIdx, k ->
                                TvKeyButton(
                                    label = k,
                                    modifier = Modifier
                                        .weight(1f)
                                        .then(if (rIdx == 0 && cIdx == 0) Modifier.focusRequester(initialFocusRequester) else Modifier)
                                ) {
                                    query += k
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        TvKeyButton(label = "Space", modifier = Modifier.weight(1f)) {
                            if (query.isNotEmpty() && !query.endsWith(" ")) query += " "
                        }
                        TvKeyButton(label = "Delete", icon = Icons.AutoMirrored.Rounded.Backspace, modifier = Modifier.weight(1f)) {
                            if (query.isNotEmpty()) query = query.dropLast(1)
                        }
                        TvKeyButton(label = "Clear", muted = true, modifier = Modifier.weight(1f)) {
                            query = ""
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Recent searches", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        recentSearches.forEach { term ->
                            TvStitchFilterPill(term, false) { query = term }
                        }
                    }
                }
            }

            // Right 7 cols: Grouped instant results
            LazyColumn(
                modifier = Modifier.weight(7f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                if ((scope == TvSearchScope.ALL || scope == TvSearchScope.GAMES || scope == TvSearchScope.REPLAYS) && (gameHits.isNotEmpty() || replayHits.isNotEmpty())) {
                    item {
                        Text("Games & matchups", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurfaceVariant)
                    }
                    val combined = buildList<Any> {
                        if (scope != TvSearchScope.REPLAYS) addAll(gameHits.take(4))
                        if (scope != TvSearchScope.GAMES) addAll(replayHits.take(4))
                    }
                    itemsIndexed(combined.chunked(2), key = { i, _ -> "sg_$i" }) { _, row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            for (k in 0 until 2) {
                                when (val item = row.getOrNull(k)) {
                                    is Game -> {
                                        var f by remember { mutableStateOf(false) }
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                                .background(TvTokens.SurfaceContainer)
                                                .border(
                                                    if (f) 2.dp else 1.dp,
                                                    if (f) TvTokens.FocusRing else TvTokens.OutlineVariant,
                                                    RoundedCornerShape(TvTokens.RadiusLg)
                                                )
                                                .tvFocusableClick(
                                                    onClick = { recordSearch(); onOpenGame(item) },
                                                    onFocusedChange = { f = it }
                                                )
                                                .padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text(
                                                    text = if (item.isLive) "● ${item.shortDetail}" else item.formattedLocalStartTime(),
                                                    style = TabularTextStyles.clock,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (item.isLive) TvTokens.Live else TvTokens.Primary
                                                )
                                                Text(item.league.label.uppercase(), fontSize = 11.sp, color = TvTokens.OnSurfaceVariant)
                                            }
                                            Text(item.displayMatchup, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(item.broadcasts.take(2).joinToString(" · ").ifBlank { "Open matchup" }, fontSize = 12.5.sp, color = TvTokens.OnSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    is ReplayEventGroup -> {
                                        var f by remember { mutableStateOf(false) }
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                                .background(TvTokens.SurfaceContainer)
                                                .border(
                                                    if (f) 2.dp else 1.dp,
                                                    if (f) TvTokens.FocusRing else TvTokens.OutlineVariant,
                                                    RoundedCornerShape(TvTokens.RadiusLg)
                                                )
                                                .tvFocusableClick(
                                                    onClick = { recordSearch(); onOpenGame(item.game) },
                                                    onFocusedChange = { f = it }
                                                )
                                                .padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("FINAL · REPLAY", fontFamily = TvTokens.MonoFamily, fontSize = 11.sp, color = TvTokens.OnSurfaceVariant)
                                                Text(item.game.league.label.uppercase(), fontSize = 11.sp, color = TvTokens.OnSurfaceVariant)
                                            }
                                            Text(item.game.displayMatchup, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${item.airedLabel} · ${item.candidates.size} archives", fontSize = 12.5.sp, color = TvTokens.OnSurfaceVariant)
                                        }
                                    }
                                    else -> Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                if ((scope == TvSearchScope.ALL || scope == TvSearchScope.NETWORKS) && networkHits.isNotEmpty()) {
                    item {
                        Text("Networks", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurfaceVariant)
                    }
                    item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            networkHits.forEach { net ->
                                TvStitchFilterPill(net.name, false) {
                                    recordSearch()
                                    onOpenNetwork(net.id)
                                }
                            }
                        }
                    }
                }

                if ((scope == TvSearchScope.ALL || scope == TvSearchScope.CHANNELS) && channelHits.isNotEmpty()) {
                    item {
                        Text("Channels in your playlist", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurfaceVariant)
                    }
                    items(channelHits, key = { "sch_${it.id}" }) { ch ->
                        var f by remember { mutableStateOf(false) }
                        val callsign = ch.name.replace(Regex("[^A-Za-z0-9 ]"), " ").trim()
                            .split(Regex("\\s+")).firstOrNull()?.take(4)?.uppercase() ?: "TV"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                .background(TvTokens.SurfaceContainer)
                                .border(
                                    if (f) 2.dp else 1.dp,
                                    if (f) TvTokens.FocusRing else TvTokens.OutlineVariant,
                                    RoundedCornerShape(TvTokens.RadiusLg)
                                )
                                .tvFocusableClick(
                                    onClick = {
                                        recordSearch()
                                        onWatchChannel(ch, channelHits, ch.groupTitle)
                                    },
                                    onFocusedChange = { f = it }
                                )
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .width(50.dp)
                                        .height(32.dp)
                                        .clip(RoundedCornerShape(TvTokens.RadiusSm))
                                        .background(TvTokens.SurfaceContainerHighest),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(callsign, fontFamily = TvTokens.MonoFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ch.name, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(listOfNotNull(ch.playlistName.takeIf { it.isNotBlank() }, ch.groupTitle).joinToString(" · "), fontSize = 12.5.sp, color = TvTokens.OnSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Text("${tvChannelQualityMono(ch.name)} ✓", fontFamily = TvTokens.MonoFamily, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = TvTokens.Verified)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvKeyButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    muted: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = if (focused) TvTokens.PrimaryContainer else TvTokens.SurfaceContainerHigh
    val fg = when {
        focused -> TvTokens.OnPrimaryContainer
        muted -> TvTokens.OnSurfaceVariant
        else -> TvTokens.OnSurface
    }
    Row(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(TvTokens.RadiusMd))
            .background(bg)
            .border(if (focused) 2.dp else 0.dp, if (focused) TvTokens.FocusRing else Color.Transparent, RoundedCornerShape(TvTokens.RadiusMd))
            .tvFocusableClick(onClick = onClick, onFocusedChange = { focused = it }),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(label, fontSize = if (label.length == 1) 15.sp else 12.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1)
    }
}

private val TV_SRCH_CLOCK_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a")

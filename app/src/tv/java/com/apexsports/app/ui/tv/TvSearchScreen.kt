package com.apexsports.app.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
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
    favoriteTeamKeys: Set<String> = emptySet(),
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

    LaunchedEffect(Unit) {
        withFrameNanos { }
        withFrameNanos { }
        runCatching { initialFocusRequester.requestFocus() }
    }

    BackHandler(onBack = onBack)

    val qLow = query.trim().lowercase()
    var searchIndex by remember { mutableStateOf(TvSearchEngine.buildChannelIndex(emptyList())) }
    var indexReady by remember { mutableStateOf(false) }
    var gameHits by remember { mutableStateOf<List<Game>>(emptyList()) }
    var channelHits by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }
    var networkHits by remember { mutableStateOf<List<TvNetworkDef>>(emptyList()) }
    var replayHits by remember { mutableStateOf<List<ReplayEventGroup>>(emptyList()) }

    // Reuse cached pre-normalized index when revisiting Search; invalidates automatically when playlist list changes.
    LaunchedEffect(allChannels) {
        searchIndex = withContext(Dispatchers.Default) {
            TvSearchEngine.getOrBuildChannelIndex(allChannels)
        }
        indexReady = true
    }

    // Off-UI-thread debounced search gated on indexReady so startup never runs twice!
    LaunchedEffect(qLow, games, searchIndex, indexReady, cachedReplays, favoriteTeamKeys) {
        if (!indexReady) return@LaunchedEffect
        if (qLow.isNotBlank()) delay(150L)
        val res = withContext(Dispatchers.Default) {
            TvSearchEngine.search(
                queryLower = qLow,
                games = games,
                channelIndex = searchIndex,
                networks = TvNetworkCatalog.ALL,
                replays = cachedReplays,
                favoriteTeamKeys = favoriteTeamKeys
            )
        }
        gameHits = res.games
        channelHits = res.channels
        networkHits = res.networks
        replayHits = res.replays
    }
    val totalCount = gameHits.size + channelHits.size + networkHits.size + replayHits.size

    // Complete A-Z + 0-9 (36 keys) laid out in a clean 6x6 even grid so remote D-pad moves predictably
    val keyboardKeys = remember { TvSearchEngine.KEYBOARD_KEYS }
    val filterAllFocus = remember { FocusRequester() }
    val resultsFirstFocus = remember { FocusRequester() }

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
            TvClockPill(alpha = 1f)
        }

        // Scope filter chips
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TvStitchFilterPill(
                label = "All · $totalCount",
                selected = scope == TvSearchScope.ALL,
                modifier = Modifier.focusRequester(filterAllFocus)
            ) { scope = TvSearchScope.ALL }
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
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(TvTokens.RadiusXl))
                        .background(TvTokens.SurfaceContainer)
                        .border(1.dp, TvTokens.OutlineVariant, RoundedCornerShape(TvTokens.RadiusXl))
                        .focusGroup()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val hasResults = totalCount > 0
                    val keyboardRows = remember(keyboardKeys) { keyboardKeys.chunked(TvSearchEngine.KEYBOARD_COLUMNS) }
                    keyboardRows.forEachIndexed { rIdx, rowKeys ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            rowKeys.forEachIndexed { cIdx, k ->
                                val isRightEdge = cIdx == rowKeys.lastIndex
                                TvKeyButton(
                                    label = k,
                                    modifier = Modifier
                                        .weight(1f)
                                        .then(if (rIdx == 0 && cIdx == 0) Modifier.focusRequester(initialFocusRequester) else Modifier)
                                        .then(
                                            if (rIdx == 0 || (isRightEdge && hasResults)) {
                                                Modifier.focusProperties {
                                                    if (rIdx == 0) up = filterAllFocus
                                                    if (isRightEdge && hasResults) right = resultsFirstFocus
                                                }
                                            } else Modifier
                                        )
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
                        TvKeyButton(
                            label = "Clear",
                            muted = true,
                            modifier = Modifier
                                .weight(1f)
                                .then(if (hasResults) Modifier.focusProperties { right = resultsFirstFocus } else Modifier)
                        ) {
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
            val combinedRows = remember(scope, gameHits, replayHits) {
                buildList<Any> {
                    if (scope != TvSearchScope.REPLAYS) addAll(gameHits.take(4))
                    if (scope != TvSearchScope.GAMES) addAll(replayHits.take(4))
                }.chunked(2)
            }
            LazyColumn(
                modifier = Modifier
                    .weight(7f)
                    .fillMaxHeight()
                    .tvScreenReveal(key = scope, shiftDp = 6.dp)
                    .focusGroup(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                if (!indexReady || totalCount == 0) {
                    item(key = "sr_state", contentType = "state_panel") {
                        TvStatePanel(
                            message = if (!indexReady) "Indexing channels…"
                            else if (query.isBlank()) "Type a team, league, network, or channel."
                            else "No results match \"${query.trim()}\".",
                            isLoading = !indexReady,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp)
                        )
                    }
                }
                val gamesOrReplaysVisible = (scope == TvSearchScope.ALL || scope == TvSearchScope.GAMES || scope == TvSearchScope.REPLAYS) && combinedRows.isNotEmpty()
                val networksOnlyFirst = !gamesOrReplaysVisible && (scope == TvSearchScope.ALL || scope == TvSearchScope.NETWORKS) && networkHits.isNotEmpty()
                val channelsOnlyFirst = !gamesOrReplaysVisible && !networksOnlyFirst && (scope == TvSearchScope.ALL || scope == TvSearchScope.CHANNELS) && channelHits.isNotEmpty()
                if (gamesOrReplaysVisible) {
                    item(key = "sr_hdr_games", contentType = "section_hdr") {
                        Text("Games & matchups", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurfaceVariant)
                    }
                    itemsIndexed(
                        items = combinedRows,
                        key = { _, row ->
                            when (val first = row.firstOrNull()) {
                                is Game -> "sg_g_${first.compositeKey}"
                                is ReplayEventGroup -> "sg_r_${first.game.compositeKey}"
                                else -> "sg_empty"
                            }
                        },
                        contentType = { _, _ -> "search_game_row" }
                    ) { rowIdx, row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            for (k in 0 until 2) {
                                val attachFirst = rowIdx == 0 && k == 0
                                when (val item = row.getOrNull(k)) {
                                    is Game -> {
                                        var f by remember { mutableStateOf(false) }
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .then(if (attachFirst) Modifier.focusRequester(resultsFirstFocus) else Modifier)
                                                .tvFocusScale(f, 1.025f)
                                                .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                                .background(if (f) TvTokens.SurfaceContainerHighest else TvTokens.SurfaceContainer)
                                                .border(
                                                    if (f) 2.5.dp else 1.dp,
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
                                                .then(if (attachFirst) Modifier.focusRequester(resultsFirstFocus) else Modifier)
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
                    item(key = "sr_hdr_nets", contentType = "section_hdr") {
                        Text("Networks", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurfaceVariant)
                    }
                    item(key = "sr_nets_flow", contentType = "net_flow") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            networkHits.forEachIndexed { idx, net ->
                                TvStitchFilterPill(
                                    label = net.name,
                                    selected = false,
                                    modifier = if (networksOnlyFirst && idx == 0) Modifier.focusRequester(resultsFirstFocus) else Modifier
                                ) {
                                    recordSearch()
                                    onOpenNetwork(net.id)
                                }
                            }
                        }
                    }
                }

                if ((scope == TvSearchScope.ALL || scope == TvSearchScope.CHANNELS) && channelHits.isNotEmpty()) {
                    item(key = "sr_hdr_chs", contentType = "section_hdr") {
                        Text("Channels in your playlist", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TvTokens.OnSurfaceVariant)
                    }
                    itemsIndexed(
                        items = channelHits,
                        key = { _, ch -> "sch_${ch.playlistId}_${ch.id}" },
                        contentType = { _, _ -> "channel_row" }
                    ) { idx, ch ->
                        var f by remember { mutableStateOf(false) }
                        val callsign = remember(ch.id, ch.name) {
                            ch.name.replace(TV_SRCH_NON_ALNUM_RX, " ").trim()
                                .split(TV_SRCH_WS_RX).firstOrNull()?.take(4)?.uppercase() ?: "TV"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (channelsOnlyFirst && idx == 0) Modifier.focusRequester(resultsFirstFocus) else Modifier)
                                .tvFocusScale(f, 1.015f)
                                .clip(RoundedCornerShape(TvTokens.RadiusLg))
                                .background(if (f) TvTokens.SurfaceContainerHighest else TvTokens.SurfaceContainer)
                                .border(
                                    if (f) 2.5.dp else 1.dp,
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
private val TV_SRCH_NON_ALNUM_RX = Regex("[^A-Za-z0-9 ]")
private val TV_SRCH_WS_RX = Regex("\\s+")

/**
 * Pure Kotlin search engine & pre-normalized channel index used by TvSearchScreen.
 * Pre-computes lowercase strings once per playlist update so typing never allocates
 * 30,000-50,000 lowercase Strings per keystroke, and exposes the complete A-Z + 0-9 grid.
 */
internal object TvSearchEngine {
    const val KEYBOARD_COLUMNS = 6
    val KEYBOARD_KEYS: List<String> = ('A'..'Z').map { it.toString() } + ('0'..'9').map { it.toString() }

    data class IndexedSearchChannel(
        val channel: IptvChannel,
        val lowerName: String,
        val lowerGroup: String
    )

    data class SearchResults(
        val games: List<Game>,
        val channels: List<IptvChannel>,
        val networks: List<TvNetworkDef>,
        val replays: List<ReplayEventGroup>
    )

    private data class CachedChannelIndex(
        val sourceRef: java.lang.ref.WeakReference<List<IptvChannel>>,
        val sourceSize: Int,
        val index: List<IndexedSearchChannel>
    )

    @Volatile private var cachedIndexRef: java.lang.ref.WeakReference<CachedChannelIndex>? = null

    fun clearCache() {
        cachedIndexRef = null
    }

    fun getOrBuildChannelIndex(channels: List<IptvChannel>): List<IndexedSearchChannel> {
        if (channels.isEmpty()) return emptyList()
        val cached = cachedIndexRef?.get()
        if (cached != null && cached.sourceSize == channels.size && cached.sourceRef.get() === channels) {
            return cached.index
        }
        val built = buildChannelIndex(channels)
        cachedIndexRef = java.lang.ref.WeakReference(
            CachedChannelIndex(java.lang.ref.WeakReference(channels), channels.size, built)
        )
        return built
    }

    fun buildChannelIndex(channels: List<IptvChannel>): List<IndexedSearchChannel> =
        ArrayList<IndexedSearchChannel>(channels.size).apply {
            for (ch in channels) {
                add(IndexedSearchChannel(ch, ch.name.lowercase(), ch.groupTitle.lowercase()))
            }
        }

    fun search(
        queryLower: String,
        games: List<Game>,
        channelIndex: List<IndexedSearchChannel>,
        networks: List<TvNetworkDef>,
        replays: List<ReplayEventGroup>,
        favoriteTeamKeys: Set<String> = emptySet()
    ): SearchResults {
        val g = if (queryLower.isBlank()) {
            games.filter { it.isLive || it.isUpcoming }
                .sortedWith(compareByDescending<Game> { it.isLive }
                    .thenByDescending { it.hasFavoriteTeam(favoriteTeamKeys) })
                .take(8)
        } else {
            games.asSequence().filter { item ->
                item.displayMatchup.lowercase().contains(queryLower) ||
                    item.awayTeam.displayName.lowercase().contains(queryLower) ||
                    item.homeTeam.displayName.lowercase().contains(queryLower) ||
                    item.awayTeam.abbreviation.lowercase().contains(queryLower) ||
                    item.homeTeam.abbreviation.lowercase().contains(queryLower) ||
                    item.league.label.lowercase().contains(queryLower) ||
                    item.broadcasts.any { it.lowercase().contains(queryLower) }
            }.sortedWith(compareByDescending<Game> { it.displayMatchup.equals(queryLower, ignoreCase = true) }
                .thenByDescending { it.isLive }
                .thenByDescending { it.hasFavoriteTeam(favoriteTeamKeys) }
                .thenByDescending { it.isUpcoming })
                .take(12).toList()
        }

        val ch = if (queryLower.isBlank()) {
            channelIndex.take(8).map { it.channel }
        } else {
            val out = ArrayList<IptvChannel>(24)
            for (entry in channelIndex) {
                if (entry.lowerName.contains(queryLower) || entry.lowerGroup.contains(queryLower)) {
                    out.add(entry.channel)
                    if (out.size >= 24) break
                }
            }
            out
        }

        val net = if (queryLower.isBlank()) {
            networks.take(6)
        } else {
            networks.filter { def ->
                def.name.lowercase().contains(queryLower) ||
                    def.callsign.lowercase().contains(queryLower) ||
                    def.country.lowercase().contains(queryLower)
            }
        }

        val rp = if (queryLower.isBlank()) {
            replays.take(6)
        } else {
            replays.asSequence().filter { grp ->
                grp.game.displayMatchup.lowercase().contains(queryLower) ||
                    grp.game.league.label.lowercase().contains(queryLower)
            }.take(8).toList()
        }

        return SearchResults(games = g, channels = ch, networks = net, replays = rp)
    }
}

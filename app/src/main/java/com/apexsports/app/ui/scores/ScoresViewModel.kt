package com.apexsports.app.ui.scores

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.apexsports.app.core.PlaybackManager
import com.apexsports.app.data.repository.EspnRepository
import com.apexsports.app.data.repository.IptvRepository
import com.apexsports.app.data.repository.SettingsRepository
import com.apexsports.app.domain.matcher.BroadcastMatcher
import com.apexsports.app.domain.model.ChannelMatch
import com.apexsports.app.domain.model.DateOption
import com.apexsports.app.domain.model.FavoriteTeam
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.League
import com.apexsports.app.domain.model.RefreshInterval
import com.apexsports.app.domain.model.SpoilerSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class ScoresUiState(
    val selectedLeague: League = League.ALL,
    val favoritesOnly: Boolean = false,
    val liveOnly: Boolean = false,
    val isSearchActive: Boolean = false,
    val searchQuery: String = "",
    val isSearchLoading: Boolean = false,
    val visibleLeagues: List<League> = League.concreteLeagues,
    val favoriteTeamKeys: Set<String> = emptySet(),
    val dateOptions: List<DateOption> = DateOption.defaultWindow(),
    val selectedDateIndex: Int = DateOption.defaultWindow().indexOfFirst { it.label == "Today" }.coerceAtLeast(0),
    val games: List<Game> = emptyList(),
    val liveCountsByLeague: Map<League, Int> = emptyMap(),
    val totalLiveCount: Int = 0,
    val matchedByGameId: Map<String, List<ChannelMatch>> = emptyMap(),
    val allChannels: List<IptvChannel> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val lastUpdatedEpochMillis: Long? = null,
    val refreshInterval: RefreshInterval = RefreshInterval.SECONDS_30,
    val groupByStatus: Boolean = true,
    val spoilerSettings: SpoilerSettings = SpoilerSettings(),
    val selectedGameForSheet: Game? = null
) {
    val selectedDate: DateOption get() = dateOptions[selectedDateIndex.coerceIn(dateOptions.indices)]
    val liveCount: Int get() = games.count { it.isLive }
    val hasActiveGames: Boolean get() = liveCount > 0 || totalLiveCount > 0
    val isTodaySelected: Boolean get() = selectedDate.date == LocalDate.now()
    val anyScoreHidden: Boolean get() = spoilerSettings.hideAllLiveScores || spoilerSettings.hideCompletedScores
}

class ScoresViewModel(
    private val espnRepository: EspnRepository,
    private val iptvRepository: IptvRepository,
    private val settingsRepository: SettingsRepository,
    private val playbackManager: PlaybackManager,
    private val gameAlertTracker: com.apexsports.app.core.GameAlertTracker? = null,
    sharedChannelIndexFlow: StateFlow<BroadcastMatcher.ChannelIndex>? = null
) : ViewModel() {

    private val _selectedLeague = MutableStateFlow(League.ALL)
    private val _favoritesOnly = MutableStateFlow(false)
    private val _liveOnly = MutableStateFlow(false)
    private val _isSearchActive = MutableStateFlow(false)
    private val _searchQuery = MutableStateFlow("")
    private val _isSearchLoading = MutableStateFlow(false)
    private val _searchPool = MutableStateFlow<List<Game>>(emptyList())
    private val _liveCountsByLeague = MutableStateFlow<Map<League, Int>>(emptyMap())
    private val _dateOptions = MutableStateFlow(DateOption.defaultWindow())
    private val _selectedDateIndex = MutableStateFlow(
        _dateOptions.value.indexOfFirst { it.label == "Today" }.coerceAtLeast(0)
    )
    private val _games = MutableStateFlow<List<Game>>(emptyList())
    private val _isLoading = MutableStateFlow(true)
    private val _isRefreshing = MutableStateFlow(false)
    private val _errorMessage = MutableStateFlow<String?>(null)
    private val _lastUpdated = MutableStateFlow<Long?>(null)
    private val _selectedGame = MutableStateFlow<Game?>(null)
    private var fetchJob: Job? = null
    private var fetchSeq = 0L
    @Volatile private var initialFetchCompleted = false

    private val visibleLeaguesFlow = combine(
        settingsRepository.leagueOrder,
        settingsRepository.hiddenLeagues
    ) { order, hidden ->
        val visible = order.filter { it !in hidden && it != League.ALL && it != League.SOCCER_ALL }
        visible.ifEmpty { League.selectableLeagues }
    }

    private val favoriteKeysFlow = combine(
        settingsRepository.favoriteTeams
    ) { (list) -> list.map { it.key }.toSet() }

    private val channelIndexFlow = sharedChannelIndexFlow ?: iptvRepository.channels
        .map { BroadcastMatcher.buildIndex(it) }
        .flowOn(Dispatchers.Default)

    private val matchContextFlow = combine(
        settingsRepository.preferredRegion,
        iptvRepository.playlists,
        settingsRepository.pinnedBroadcastChannels,
        playbackManager.channelHealthScores
    ) { region, playlists, pinned, health ->
        val priorityMap = playlists.filter { it.isEnabled }
            .mapIndexed { idx, profile -> profile.id to idx }
            .toMap()
        BroadcastMatcher.MatchContext(
            preferredRegion = region,
            playlistPriorityById = priorityMap,
            pinnedByNetwork = pinned,
            healthScores = health
        )
    }

    private val matchesFlow = combine(_games, _searchPool, _isSearchActive, channelIndexFlow, matchContextFlow) { games, pool, searching, index, ctx ->
        if (index.isEmpty) {
            emptyMap()
        } else {
            val targetGames = if (searching && pool.isNotEmpty()) (games + pool).distinctBy { it.compositeKey } else games
            if (targetGames.isEmpty()) emptyMap()
            else targetGames.associate { game ->
                game.id to BroadcastMatcher.matchGameIndexed(game, index, ctx)
            }
        }
    }.flowOn(Dispatchers.Default)

    private data class FilterTuple(
        val league: League,
        val favoritesOnly: Boolean,
        val liveOnly: Boolean,
        val visibleLeagues: List<League>,
        val favKeys: Set<String>
    )

    private data class DisplayTuple(
        val interval: RefreshInterval,
        val groupByStatus: Boolean,
        val spoilers: SpoilerSettings,
        val selectedGame: Game?,
        val liveCounts: Map<League, Int>
    )

    private data class StatusTuple(
        val loading: Boolean,
        val refreshing: Boolean,
        val error: String?,
        val updated: Long?
    )

    private data class SearchTuple(
        val active: Boolean,
        val query: String,
        val loading: Boolean,
        val pool: List<Game>
    )

    private val searchTupleFlow = combine(_isSearchActive, _searchQuery, _isSearchLoading, _searchPool) { a, q, l, p ->
        SearchTuple(a, q, l, p)
    }

    val uiState: StateFlow<ScoresUiState> = combine(
        combine(_selectedLeague, _favoritesOnly, _liveOnly, visibleLeaguesFlow, favoriteKeysFlow) { l, fav, live, vis, keys ->
            FilterTuple(l, fav, live, vis, keys)
        },
        combine(_dateOptions, _selectedDateIndex, searchTupleFlow) { opts, idx, s -> Triple(opts, idx, s) },
        combine(_games, matchesFlow, iptvRepository.channels) { g, m, c -> Triple(g, m, c) },
        combine(_isLoading, _isRefreshing, _errorMessage, _lastUpdated) { l, r, e, u ->
            StatusTuple(l, r, e, u)
        },
        combine(
            settingsRepository.refreshInterval,
            settingsRepository.groupScoresByStatus,
            settingsRepository.spoilerSettings,
            _selectedGame,
            _liveCountsByLeague
        ) { interval, grouped, spoilers, sel, counts ->
            DisplayTuple(interval, grouped, spoilers, sel, counts)
        }
    ) { filters, (dateOptions, dateIndex, search), (rawGames, matches, channels), status, display ->
        val effectiveLeague = if (filters.league != League.ALL && filters.league !in filters.visibleLeagues) {
            League.ALL
        } else {
            filters.league
        }

        val visibleSet = filters.visibleLeagues.toSet()
        val targetDate = dateOptions[dateIndex.coerceIn(dateOptions.indices)].date
        val today = LocalDate.now()
        val isToday = targetDate == today
        val zone = ZoneId.systemDefault()

        val filteredGames = if (search.active && search.query.trim().isNotEmpty()) {
            val q = search.query.trim().lowercase()
            val minDate = today.minusDays(1)
            val maxDate = today.plusDays(7)
            val combinedPool = (rawGames + search.pool).distinctBy { it.compositeKey }
            combinedPool.filter { game ->
                val gameLocalDate = game.startEpochMillis?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
                val inWindow = game.isLive || gameLocalDate == null || (!gameLocalDate.isBefore(minDate) && !gameLocalDate.isAfter(maxDate))
                if (!inWindow) return@filter false
                game.awayTeam.displayName.lowercase().contains(q) ||
                    game.awayTeam.shortDisplayName.lowercase().contains(q) ||
                    game.awayTeam.abbreviation.lowercase().contains(q) ||
                    game.homeTeam.displayName.lowercase().contains(q) ||
                    game.homeTeam.shortDisplayName.lowercase().contains(q) ||
                    game.homeTeam.abbreviation.lowercase().contains(q) ||
                    game.league.label.lowercase().contains(q) ||
                    game.league.fullName.lowercase().contains(q) ||
                    game.eventTitle?.lowercase()?.contains(q) == true ||
                    game.bouts.any { it.redCorner.lowercase().contains(q) || it.blueCorner.lowercase().contains(q) }
            }.sortedWith(
                compareBy<Game> {
                    when {
                        it.isLive -> 0
                        it.isUpcoming -> 1
                        else -> 2
                    }
                }.thenBy { it.startEpochMillis ?: Long.MAX_VALUE }
            )
        } else {
            rawGames.filter { game ->
                val leagueMatch = effectiveLeague == League.ALL || game.league == effectiveLeague
                val leagueVisible = game.league in visibleSet
                val favOk = !filters.favoritesOnly || game.hasFavoriteTeam(filters.favKeys)
                val liveOk = !filters.liveOnly || game.isLive
                val gameLocalDate = game.startEpochMillis?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
                // Keep games scheduled on the selected local day (plus live games when viewing Today)
                val dayOk = (isToday && game.isLive) || gameLocalDate == null || gameLocalDate == targetDate
                leagueMatch && leagueVisible && favOk && liveOk && dayOk
            }.sortedWith(
                compareBy<Game> { it.startEpochMillis ?: Long.MAX_VALUE }
                    .thenBy { it.league.ordinal }
                    .thenBy { it.displayMatchup }
            )
        }

        val freshSelectedGame = display.selectedGame?.let { sel ->
            (rawGames + search.pool).firstOrNull { it.id == sel.id && it.league == sel.league } ?: sel
        }
        val visibleLiveCounts = display.liveCounts.filterKeys { it in visibleSet }
        val totalLive = visibleLiveCounts.values.sum()

        ScoresUiState(
            selectedLeague = effectiveLeague,
            favoritesOnly = filters.favoritesOnly,
            liveOnly = filters.liveOnly,
            isSearchActive = search.active,
            searchQuery = search.query,
            isSearchLoading = search.loading,
            visibleLeagues = filters.visibleLeagues,
            favoriteTeamKeys = filters.favKeys,
            dateOptions = dateOptions,
            selectedDateIndex = dateIndex,
            games = filteredGames,
            liveCountsByLeague = visibleLiveCounts,
            totalLiveCount = totalLive,
            matchedByGameId = matches,
            allChannels = channels,
            isLoading = status.loading,
            isRefreshing = status.refreshing,
            errorMessage = status.error,
            lastUpdatedEpochMillis = status.updated,
            refreshInterval = display.interval,
            groupByStatus = display.groupByStatus,
            spoilerSettings = display.spoilers,
            selectedGameForSheet = freshSelectedGame
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ScoresUiState()
    )

    init {
        // Paint cached SQLite games instantaneously while refreshing silently in background
        viewModelScope.launch {
            try {
                val cached = espnRepository.loadInstantCachedGames()
                if (cached.isNotEmpty() && _games.value.isEmpty()) {
                    _games.value = cached
                    _isLoading.value = false
                }
                fetchGames(forceRefresh = false, showPullIndicator = false)
            } finally {
                initialFetchCompleted = true
            }
        }
    }

    fun selectLeague(league: League) {
        if (!_favoritesOnly.value && !_liveOnly.value && _selectedLeague.value == league) return
        _favoritesOnly.value = false
        _liveOnly.value = false
        _selectedLeague.value = league
        fetchGames(forceRefresh = false, showPullIndicator = false)
    }

    fun showLiveOnly() {
        if (_liveOnly.value && !_favoritesOnly.value && _selectedLeague.value == League.ALL) return
        _liveOnly.value = true
        _favoritesOnly.value = false
        _selectedLeague.value = League.ALL
        fetchGames(forceRefresh = false, showPullIndicator = false)
    }

    fun showFavoritesOnly() {
        if (_favoritesOnly.value && !_liveOnly.value && _selectedLeague.value == League.ALL) return
        _favoritesOnly.value = true
        _liveOnly.value = false
        _selectedLeague.value = League.ALL
        fetchGames(forceRefresh = false, showPullIndicator = false)
    }

    fun selectLiveOnly() {
        if (_liveOnly.value) {
            // Tapping Live again toggles back to ALL
            selectLeague(League.ALL)
            return
        }
        _liveOnly.value = true
        _favoritesOnly.value = false
        _selectedLeague.value = League.ALL
        fetchGames(forceRefresh = false, showPullIndicator = false)
    }

    fun selectFavoritesOnly() {
        if (_favoritesOnly.value) {
            selectLeague(League.ALL)
            return
        }
        _favoritesOnly.value = true
        _liveOnly.value = false
        _selectedLeague.value = League.ALL
        fetchGames(forceRefresh = false, showPullIndicator = false)
    }

    fun selectDate(index: Int) {
        val options = _dateOptions.value
        if (index !in options.indices || index == _selectedDateIndex.value) return
        _selectedDateIndex.value = index
        // Reset live-only filter if switching away from Today
        if (options[index].date != LocalDate.now() && _liveOnly.value) {
            _liveOnly.value = false
        }
        _liveCountsByLeague.value = emptyMap()
        fetchGames(forceRefresh = false, showPullIndicator = false)
    }

    fun setSearchActive(active: Boolean) {
        _isSearchActive.value = active
        if (!active) {
            _searchQuery.value = ""
            return
        }
        // Warm Yesterday, Today, and Upcoming (+3 days) once so typing "lak" returns instant results!
        viewModelScope.launch {
            _isSearchLoading.value = true
            val visibleLeagues = visibleLeaguesFlow.first()
            val today = LocalDate.now()
            val cachedInstant = espnRepository.loadInstantCachedGames()
            val minDate = today.minusDays(1)
            val maxDate = today.plusDays(7)
            val zone = ZoneId.systemDefault()
            val recentCached = cachedInstant.filter { g ->
                val d = g.startEpochMillis?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
                g.isLive || d == null || (!d.isBefore(minDate) && !d.isAfter(maxDate))
            }
            if (recentCached.isNotEmpty() && _searchPool.value.isEmpty()) {
                _searchPool.value = recentCached
            }

            val fetched = coroutineScope {
                val dates = (-1L..3L).map { today.plusDays(it).format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE) }
                dates.map { dateStr ->
                    async {
                        espnRepository.fetchScoreboard(League.ALL, dateStr, visibleLeagues, forceRefresh = false).games
                    }
                }.awaitAll().flatten()
            }
            if (fetched.isNotEmpty()) {
                _searchPool.value = (fetched + recentCached).distinctBy { it.compositeKey }
            }
            _isSearchLoading.value = false
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleQuickSpoilers() {
        viewModelScope.launch {
            val current = settingsRepository.spoilerSettings.first()
            val shouldHide = !(current.hideAllLiveScores || current.hideCompletedScores)
            settingsRepository.setSpoilerSettings(
                current.copy(
                    hideAllLiveScores = shouldHide,
                    hideCompletedScores = shouldHide
                )
            )
        }
    }

    fun toggleFavoriteTeam(team: FavoriteTeam) {
        viewModelScope.launch {
            settingsRepository.toggleFavoriteTeam(team)
        }
    }

    fun pinBroadcastChannel(broadcastName: String, channelId: String) {
        val key = BroadcastMatcher.normalize(broadcastName, preservePlus = true)
        if (key.isBlank()) return
        viewModelScope.launch {
            settingsRepository.pinBroadcastChannel(key, channelId)
        }
    }

    fun unpinBroadcastChannel(broadcastName: String) {
        val key = BroadcastMatcher.normalize(broadcastName, preservePlus = true)
        if (key.isBlank()) return
        viewModelScope.launch {
            settingsRepository.unpinBroadcastChannel(key)
        }
    }

    fun refresh(showPullIndicator: Boolean = true) {
        fetchGames(forceRefresh = true, showPullIndicator = showPullIndicator)
    }

    fun pollIfNeeded(nowEpochMillis: Long = System.currentTimeMillis()) {
        if (!initialFetchCompleted || fetchJob?.isActive == true) return
        val state = uiState.value
        if (shouldPollScores(state, nowEpochMillis)) {
            fetchGames(forceRefresh = true, showPullIndicator = false, silent = true)
        }
    }

    internal companion object {
        const val KICKOFF_WINDOW_MS = 5 * 60_000L
        const val IDLE_STALE_MS = 2 * 60_000L

        fun shouldPollScores(state: ScoresUiState, nowEpochMillis: Long = System.currentTimeMillis()): Boolean {
            if (state.refreshInterval == RefreshInterval.MANUAL) return false
            if (!state.isTodaySelected) return false
            if (state.hasActiveGames) return true
            val kickoffImminentOrPassed = state.games.any { g ->
                g.isUpcoming && g.startEpochMillis != null && g.startEpochMillis <= nowEpochMillis + KICKOFF_WINDOW_MS
            }
            if (kickoffImminentOrPassed) return true
            val lastUpdated = state.lastUpdatedEpochMillis ?: return true
            return nowEpochMillis - lastUpdated >= IDLE_STALE_MS
        }
    }

    fun openGameSheet(game: Game) {
        _selectedGame.value = game
    }

    fun dismissGameSheet() {
        _selectedGame.value = null
    }

    private fun fetchGames(
        forceRefresh: Boolean,
        showPullIndicator: Boolean,
        silent: Boolean = false
    ) {
        if (silent && fetchJob?.isActive == true) return
        if (!silent) {
            fetchJob?.cancel()
        }
        val requestId = ++fetchSeq
        fetchJob = viewModelScope.launch {
            val league = if (_favoritesOnly.value || _liveOnly.value) League.ALL else _selectedLeague.value
            val dateOption = _dateOptions.value.getOrNull(_selectedDateIndex.value)
            // Always pass explicit YYYYMMDD so ESPN returns that exact day instead of mixed slates!
            val dateParam = dateOption?.espnParam

            if (!silent) {
                if (showPullIndicator) {
                    _isRefreshing.value = true
                } else if (_games.value.isEmpty() || !forceRefresh) {
                    _isLoading.value = true
                }
            }

            val visibleLeagues = visibleLeaguesFlow.first()
            val result = espnRepository.fetchScoreboard(
                league = league,
                dateParam = dateParam,
                visibleLeagues = visibleLeagues,
                forceRefresh = forceRefresh
            )

            // Ignore stale responses if the user switched league or date meanwhile
            if (requestId != fetchSeq) return@launch

            // Keep live counts per league up to date for league chip badges & Live (N) pill
            if (league == League.ALL) {
                _liveCountsByLeague.value = result.games
                    .filter { it.isLive }
                    .groupingBy { it.league }
                    .eachCount()
            } else {
                val updated = _liveCountsByLeague.value.toMutableMap()
                val cnt = result.games.count { it.isLive }
                if (cnt > 0) updated[league] = cnt else updated.remove(league)
                _liveCountsByLeague.value = updated
            }

            // Fire smart game alerts (followed starting, OT, close late game, final)
            if (result.games.isNotEmpty() && gameAlertTracker != null) {
                val notifSettings = settingsRepository.notificationSettings.first()
                val favKeys = favoriteKeysFlow.first()
                gameAlertTracker.inspectGames(result.games, favKeys, notifSettings)
            }

            _games.update { result.games }
            _lastUpdated.value = result.updatedAtEpochMillis
            _errorMessage.value = result.errorMessage
            _isLoading.value = false
            _isRefreshing.value = false
        }
    }
}

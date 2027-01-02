package com.apexsports.app.ui.channels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.apexsports.app.data.local.MatchdayDatabase
import com.apexsports.app.data.repository.IptvRepository
import com.apexsports.app.data.repository.SettingsRepository
import com.apexsports.app.domain.model.CategorySortMode
import com.apexsports.app.domain.model.EpgProgram
import com.apexsports.app.domain.model.IptvCategory
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.PlaylistProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ChannelsUiState(
    val allChannelsCount: Int = 0,
    val enabledPlaylists: List<PlaylistProfile> = emptyList(),
    val selectedPlaylistId: String = PLAYLIST_ALL,
    val categoriesForActivePlaylist: List<IptvCategory> = emptyList(),
    val categorySortMode: CategorySortMode = CategorySortMode.PLAYLIST_DEFAULT,
    val selectedCategory: String = CATEGORY_ALL,
    val searchQuery: String = "",
    val favoriteIds: Set<String> = emptySet(),
    val ppvCount: Int = 0,
    val ppvDiscoveryEnabled: Boolean = true,
    val filteredChannels: List<IptvChannel> = emptyList(),
    val currentProgramsByTvgId: Map<String, EpgProgram> = emptyMap(),
    val displayLimit: Int = 250
) {
    val visibleChannels: List<IptvChannel>
        get() = filteredChannels.take(displayLimit)
    val hasMore: Boolean
        get() = filteredChannels.size > displayLimit
    val activePlaylistName: String
        get() = if (selectedPlaylistId == PLAYLIST_ALL) "All Playlists"
        else enabledPlaylists.firstOrNull { it.id == selectedPlaylistId }?.name ?: "Playlist"

    companion object {
        const val PLAYLIST_ALL = "__ALL_PLAYLISTS__"
        const val CATEGORY_ALL = "__ALL__"
        const val CATEGORY_FAVORITES = "__FAVORITES__"
        const val CATEGORY_PPV = "__PPV__"
    }
}

@OptIn(FlowPreview::class)
class ChannelsViewModel(
    private val iptvRepository: IptvRepository,
    private val settingsRepository: SettingsRepository,
    private val database: MatchdayDatabase? = null
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _debouncedQuery = _searchQuery.debounce(150L)
    private val _selectedPlaylistId = MutableStateFlow(ChannelsUiState.PLAYLIST_ALL)
    private val _selectedCategory = MutableStateFlow(ChannelsUiState.CATEGORY_ALL)
    private val _displayLimit = MutableStateFlow(250)
    private val _currentEpg = MutableStateFlow<Map<String, EpgProgram>>(emptyMap())
    private val _customPredicate = MutableStateFlow<Pair<String, (IptvChannel) -> Boolean>?>(null)

    init {
        if (database != null) {
            viewModelScope.launch {
                iptvRepository.playlistVersion.collect {
                    _currentEpg.value = withContext(Dispatchers.IO) {
                        runCatching { database.getCurrentProgramsByTvgId() }.getOrDefault(emptyMap())
                    }
                }
            }
        }
    }

    private data class FilterState(
        val query: String,
        val playlistId: String,
        val category: String,
        val sortMode: CategorySortMode,
        val predicate: Pair<String, (IptvChannel) -> Boolean>?
    )

    private val filterFlow = combine(
        _debouncedQuery,
        _selectedPlaylistId,
        _selectedCategory,
        settingsRepository.categorySortMode,
        _customPredicate
    ) { q, plId, cat, sortMode, predicate -> FilterState(q, plId, cat, sortMode, predicate) }

    private val computedFlow = combine(
        iptvRepository.channels,
        iptvRepository.playlists,
        settingsRepository.favoriteChannelIds,
        settingsRepository.ppvDiscoveryEnabled,
        filterFlow
    ) { channels, playlists, favIds, ppvEnabled, filter ->
        val enabledPlaylists = playlists.filter { it.isEnabled }
        val effectivePlaylistId = if (filter.playlistId != ChannelsUiState.PLAYLIST_ALL &&
            enabledPlaylists.none { it.id == filter.playlistId }
        ) {
            ChannelsUiState.PLAYLIST_ALL
        } else filter.playlistId

        val playlistScoped = if (effectivePlaylistId == ChannelsUiState.PLAYLIST_ALL) {
            channels
        } else {
            channels.filter { it.playlistId == effectivePlaylistId }
        }

        // Build categories per playlist (respecting enabled playlist order)
        val orderedPlaylistIds = enabledPlaylists.map { it.id }
        val byPlaylist = LinkedHashMap<String, LinkedHashMap<String, Pair<Int, Boolean>>>()
        var ppvTotal = 0
        for (ch in playlistScoped) {
            val g = ch.groupTitle.ifBlank { "Uncategorized" }
            val pMap = byPlaylist.getOrPut(ch.playlistId) { LinkedHashMap() }
            val existing = pMap[g]
            if (existing == null) {
                pMap[g] = 1 to ch.isPpv
            } else {
                pMap[g] = (existing.first + 1) to (existing.second || ch.isPpv)
            }
            if (ch.isPpv) ppvTotal++
        }

        val mergedOrdered = LinkedHashMap<String, Pair<Int, Boolean>>()
        val sortedPlaylistKeys = buildList {
            orderedPlaylistIds.forEach { if (it in byPlaylist) add(it) }
            byPlaylist.keys.forEach { if (it !in orderedPlaylistIds) add(it) }
        }
        for (plId in sortedPlaylistKeys) {
            val entries = byPlaylist[plId]?.entries.orEmpty()
            val orderedEntries = when (filter.sortMode) {
                CategorySortMode.PLAYLIST_DEFAULT -> entries.toList() // exact provider order
                CategorySortMode.ALPHABETICAL -> entries.sortedBy { it.key.lowercase() }
            }
            for ((catName, meta) in orderedEntries) {
                val prev = mergedOrdered[catName]
                if (prev == null) {
                    mergedOrdered[catName] = meta
                } else {
                    mergedOrdered[catName] = (prev.first + meta.first) to (prev.second || meta.second)
                }
            }
        }
        val categories = mergedOrdered.entries
            .map { (name, meta) -> IptvCategory(id = name, name = name, channelCount = meta.first, isPpv = meta.second) }

        val effectiveCategory = if (filter.category !in setOf(
                ChannelsUiState.CATEGORY_ALL,
                ChannelsUiState.CATEGORY_FAVORITES,
                ChannelsUiState.CATEGORY_PPV
            ) && categories.none { it.name == filter.category }
        ) {
            ChannelsUiState.CATEGORY_ALL
        } else filter.category

        val q = filter.query.trim().lowercase()
        val extraPredicate = filter.predicate?.second
        val filtered = playlistScoped.filter { ch ->
            if (extraPredicate != null && !extraPredicate(ch)) return@filter false
            val catOk = when (effectiveCategory) {
                ChannelsUiState.CATEGORY_ALL -> true
                ChannelsUiState.CATEGORY_FAVORITES -> ch.id in favIds
                ChannelsUiState.CATEGORY_PPV -> ch.isPpv
                else -> ch.groupTitle == effectiveCategory
            }
            if (!catOk) return@filter false
            if (q.isEmpty()) return@filter true
            ch.name.lowercase().contains(q) ||
                ch.groupTitle.lowercase().contains(q) ||
                ch.playlistName.lowercase().contains(q)
        }

        ChannelsUiState(
            allChannelsCount = channels.size,
            enabledPlaylists = enabledPlaylists,
            selectedPlaylistId = effectivePlaylistId,
            categoriesForActivePlaylist = categories,
            categorySortMode = filter.sortMode,
            selectedCategory = effectiveCategory,
            searchQuery = filter.query,
            favoriteIds = favIds,
            ppvCount = ppvTotal,
            ppvDiscoveryEnabled = ppvEnabled,
            filteredChannels = filtered
        )
    }.flowOn(Dispatchers.Default)

    val uiState: StateFlow<ChannelsUiState> = combine(
        computedFlow,
        _searchQuery,
        _currentEpg,
        _displayLimit
    ) { state, liveQuery, epg, limit ->
        state.copy(searchQuery = liveQuery, currentProgramsByTvgId = epg, displayLimit = limit)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ChannelsUiState()
    )

    fun updateSearch(query: String) {
        _searchQuery.value = query
        _displayLimit.value = 250
    }

    fun selectPlaylist(playlistId: String) {
        _selectedPlaylistId.value = playlistId
        _selectedCategory.value = ChannelsUiState.CATEGORY_ALL
        _displayLimit.value = 250
    }

    fun selectCategory(categoryKey: String) {
        _selectedCategory.value = categoryKey
        _displayLimit.value = 250
    }

    fun loadMore() {
        _displayLimit.value += 250
    }

    /** Optional off-main full-playlist filter (e.g., TV "Your networks") applied before pagination. */
    fun setChannelPredicate(id: String?, predicate: ((IptvChannel) -> Boolean)?) {
        _customPredicate.value = if (id != null && predicate != null) id to predicate else null
        _displayLimit.value = 250
    }

    fun setCategorySortMode(mode: CategorySortMode) {
        viewModelScope.launch {
            settingsRepository.setCategorySortMode(mode)
        }
    }

    fun toggleFavorite(channelId: String) {
        viewModelScope.launch {
            settingsRepository.toggleFavoriteChannel(channelId)
        }
    }
}

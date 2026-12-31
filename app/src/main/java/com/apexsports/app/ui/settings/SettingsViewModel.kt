package com.apexsports.app.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.apexsports.app.data.repository.IptvRepository
import com.apexsports.app.data.repository.SettingsRepository
import com.apexsports.app.domain.model.AppThemeOption
import com.apexsports.app.domain.model.FavoriteTeam
import com.apexsports.app.domain.model.League
import com.apexsports.app.domain.model.PlaylistProfile
import com.apexsports.app.domain.model.PreferredRegion
import com.apexsports.app.domain.model.RefreshInterval
import com.apexsports.app.domain.model.StreamFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LoginTab(val label: String) {
    XTREAM("Xtream Codes"),
    M3U("M3U Playlist")
}

data class SettingsUiState(
    val selectedTab: LoginTab = LoginTab.XTREAM,
    val playlistName: String = "",
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val m3uUrl: String = "",
    val m3uEpgUrl: String = "",
    val selectedLocalFileName: String? = null,
    val isSubmitting: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val playlists: List<PlaylistProfile> = emptyList(),
    val refreshInterval: RefreshInterval = RefreshInterval.SECONDS_30,
    val preferredStreamFormat: StreamFormat = StreamFormat.TS,
    val preferredRegion: PreferredRegion = PreferredRegion.US,
    val appTheme: AppThemeOption = AppThemeOption.MIDNIGHT,
    val autoFailoverEnabled: Boolean = true,
    val stallTimeoutSeconds: Int = 10,
    val backgroundPlayEnabled: Boolean = false,
    val leagueOrder: List<League> = League.concreteLeagues,
    val hiddenLeagues: Set<League> = emptySet(),
    val favoriteTeams: List<FavoriteTeam> = emptyList(),
    val pinnedChannelCount: Int = 0,
    val trackedHealthCount: Int = 0
)

class SettingsViewModel(
    private val iptvRepository: IptvRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private data class FormInputs(
        val selectedTab: LoginTab = LoginTab.XTREAM,
        val playlistName: String = "",
        val serverUrl: String = "",
        val username: String = "",
        val password: String = "",
        val m3uUrl: String = "",
        val m3uEpgUrl: String = "",
        val selectedLocalFileName: String? = null
    )

    private data class OperationStatus(
        val isSubmitting: Boolean = false,
        val statusMessage: String? = null,
        val errorMessage: String? = null
    )

    private data class PlaybackPrefs(
        val refresh: RefreshInterval = RefreshInterval.SECONDS_30,
        val format: StreamFormat = StreamFormat.TS,
        val region: PreferredRegion = PreferredRegion.US,
        val theme: AppThemeOption = AppThemeOption.MIDNIGHT,
        val autoFailover: Boolean = true,
        val stallTimeout: Int = 10,
        val backgroundPlay: Boolean = false
    )

    private data class LeagueAndMatchPrefs(
        val order: List<League> = League.concreteLeagues,
        val hidden: Set<League> = emptySet(),
        val favoriteTeams: List<FavoriteTeam> = emptyList(),
        val pinnedCount: Int = 0,
        val healthCount: Int = 0
    )

    private val _inputs = MutableStateFlow(FormInputs())
    private val _status = MutableStateFlow(OperationStatus())

    private val playbackPrefsFlow = combine(
        combine(
            settingsRepository.refreshInterval,
            settingsRepository.preferredStreamFormat,
            settingsRepository.preferredRegion,
            settingsRepository.appTheme
        ) { refresh, format, region, theme -> listOf(refresh, format, region, theme) },
        combine(
            settingsRepository.autoFailoverEnabled,
            settingsRepository.stallTimeoutSeconds,
            settingsRepository.backgroundPlayEnabled
        ) { failover, stall, bg -> Triple(failover, stall, bg) }
    ) { first, (failover, stall, bg) ->
        PlaybackPrefs(
            refresh = first[0] as RefreshInterval,
            format = first[1] as StreamFormat,
            region = first[2] as PreferredRegion,
            theme = first[3] as AppThemeOption,
            autoFailover = failover,
            stallTimeout = stall,
            backgroundPlay = bg
        )
    }

    private val leagueAndMatchFlow = combine(
        combine(
            settingsRepository.leagueOrder,
            settingsRepository.hiddenLeagues,
            settingsRepository.favoriteTeams
        ) { order, hidden, favs -> Triple(order, hidden, favs) },
        combine(
            settingsRepository.pinnedBroadcastChannels,
            settingsRepository.channelHealthScores
        ) { pinned, health -> pinned.size to health.size }
    ) { (order, hidden, favs), (pinnedCount, healthCount) ->
        LeagueAndMatchPrefs(order, hidden, favs, pinnedCount, healthCount)
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        _inputs,
        _status,
        iptvRepository.playlists,
        playbackPrefsFlow,
        leagueAndMatchFlow
    ) { inputs, status, playlists, prefs, extra ->
        SettingsUiState(
            selectedTab = inputs.selectedTab,
            playlistName = inputs.playlistName,
            serverUrl = inputs.serverUrl,
            username = inputs.username,
            password = inputs.password,
            m3uUrl = inputs.m3uUrl,
            m3uEpgUrl = inputs.m3uEpgUrl,
            selectedLocalFileName = inputs.selectedLocalFileName,
            isSubmitting = status.isSubmitting,
            statusMessage = status.statusMessage,
            errorMessage = status.errorMessage,
            playlists = playlists,
            refreshInterval = prefs.refresh,
            preferredStreamFormat = prefs.format,
            preferredRegion = prefs.region,
            appTheme = prefs.theme,
            autoFailoverEnabled = prefs.autoFailover,
            stallTimeoutSeconds = prefs.stallTimeout,
            backgroundPlayEnabled = prefs.backgroundPlay,
            leagueOrder = extra.order,
            hiddenLeagues = extra.hidden,
            favoriteTeams = extra.favoriteTeams,
            pinnedChannelCount = extra.pinnedCount,
            trackedHealthCount = extra.healthCount
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState()
    )

    fun selectTab(tab: LoginTab) {
        _inputs.value = _inputs.value.copy(selectedTab = tab)
        clearMessages()
    }

    fun updatePlaylistName(value: String) {
        _inputs.value = _inputs.value.copy(playlistName = value)
    }

    fun updateServerUrl(value: String) {
        _inputs.value = _inputs.value.copy(serverUrl = value)
    }

    fun updateUsername(value: String) {
        _inputs.value = _inputs.value.copy(username = value)
    }

    fun updatePassword(value: String) {
        _inputs.value = _inputs.value.copy(password = value)
    }

    fun updateM3uUrl(value: String) {
        _inputs.value = _inputs.value.copy(m3uUrl = value)
    }

    fun updateM3uEpgUrl(value: String) {
        _inputs.value = _inputs.value.copy(m3uEpgUrl = value)
    }

    fun addXtreamPlaylist() {
        val inputs = _inputs.value
        viewModelScope.launch {
            _status.value = OperationStatus(isSubmitting = true)
            val result = iptvRepository.addOrUpdateXtreamPlaylist(
                playlistName = inputs.playlistName,
                serverInput = inputs.serverUrl,
                username = inputs.username,
                password = inputs.password,
                preferredFormat = uiState.value.preferredStreamFormat
            )
            result.onSuccess { profile ->
                _inputs.value = FormInputs(selectedTab = LoginTab.XTREAM)
                _status.value = OperationStatus(
                    statusMessage = "Added \"${profile.name}\" (${profile.channelCount} channels)."
                )
            }.onFailure { err ->
                _status.value = OperationStatus(
                    errorMessage = err.localizedMessage ?: "Failed to authenticate with Xtream server."
                )
            }
        }
    }

    fun addM3uUrlPlaylist() {
        val inputs = _inputs.value
        viewModelScope.launch {
            _status.value = OperationStatus(isSubmitting = true)
            val result = iptvRepository.addOrUpdateM3uFromUrl(
                playlistName = inputs.playlistName,
                playlistUrlInput = inputs.m3uUrl,
                epgUrlInput = inputs.m3uEpgUrl
            )
            result.onSuccess { profile ->
                _inputs.value = FormInputs(selectedTab = LoginTab.M3U)
                _status.value = OperationStatus(
                    statusMessage = "Added \"${profile.name}\" (${profile.channelCount} channels)."
                )
            }.onFailure { err ->
                _status.value = OperationStatus(
                    errorMessage = err.localizedMessage ?: "Failed to download or parse M3U playlist."
                )
            }
        }
    }

    fun importLocalM3u(uri: Uri, fileName: String) {
        val inputs = _inputs.value
        _inputs.value = inputs.copy(selectedLocalFileName = fileName)
        viewModelScope.launch {
            _status.value = OperationStatus(isSubmitting = true)
            val result = iptvRepository.addM3uFromLocalUri(
                playlistName = inputs.playlistName,
                uri = uri,
                displayFileName = fileName,
                epgUrlInput = inputs.m3uEpgUrl
            )
            result.onSuccess { profile ->
                _inputs.value = FormInputs(selectedTab = LoginTab.M3U)
                _status.value = OperationStatus(
                    statusMessage = "Imported \"${profile.name}\" (${profile.channelCount} channels)."
                )
            }.onFailure { err ->
                _status.value = OperationStatus(
                    errorMessage = err.localizedMessage ?: "Failed to import local M3U file."
                )
            }
        }
    }

    fun syncPlaylist(playlistId: String) {
        viewModelScope.launch {
            _status.value = OperationStatus(isSubmitting = true)
            val result = iptvRepository.syncPlaylist(playlistId, uiState.value.preferredStreamFormat)
            result.onSuccess { profile ->
                _status.value = OperationStatus(
                    statusMessage = "Synced \"${profile.name}\" (${profile.channelCount} channels)."
                )
            }.onFailure { err ->
                _status.value = OperationStatus(
                    errorMessage = err.localizedMessage ?: "Sync failed."
                )
            }
        }
    }

    fun togglePlaylistEnabled(playlistId: String) {
        viewModelScope.launch { iptvRepository.togglePlaylistEnabled(playlistId) }
    }

    fun movePlaylistUp(playlistId: String) {
        viewModelScope.launch { iptvRepository.movePlaylist(playlistId, -1) }
    }

    fun movePlaylistDown(playlistId: String) {
        viewModelScope.launch { iptvRepository.movePlaylist(playlistId, +1) }
    }

    fun removePlaylist(playlistId: String) {
        viewModelScope.launch {
            iptvRepository.removePlaylist(playlistId)
            _status.value = OperationStatus(statusMessage = "Playlist removed.")
        }
    }

    fun setRefreshInterval(interval: RefreshInterval) {
        viewModelScope.launch { settingsRepository.setRefreshInterval(interval) }
    }

    fun setPreferredStreamFormat(format: StreamFormat) {
        viewModelScope.launch {
            settingsRepository.setPreferredStreamFormat(format)
            iptvRepository.applyPreferredStreamFormatToCurrentChannels(format)
        }
    }

    fun setPreferredRegion(region: PreferredRegion) {
        viewModelScope.launch { settingsRepository.setPreferredRegion(region) }
    }

    fun clearPinnedChannels() {
        viewModelScope.launch {
            settingsRepository.clearPinnedBroadcasts()
            _status.value = OperationStatus(statusMessage = "Cleared pinned channel overrides.")
        }
    }

    fun clearHealthScores() {
        viewModelScope.launch {
            settingsRepository.clearChannelHealthScores()
            _status.value = OperationStatus(statusMessage = "Reset stream reliability history.")
        }
    }

    fun setAppTheme(theme: AppThemeOption) {
        viewModelScope.launch { settingsRepository.setAppTheme(theme) }
    }

    fun setAutoFailoverEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoFailoverEnabled(enabled) }
    }

    fun setStallTimeoutSeconds(seconds: Int) {
        viewModelScope.launch { settingsRepository.setStallTimeoutSeconds(seconds) }
    }

    fun setBackgroundPlayEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setBackgroundPlayEnabled(enabled) }
    }

    fun toggleLeagueVisibility(league: League) {
        viewModelScope.launch { settingsRepository.toggleLeagueVisibility(league) }
    }

    fun moveLeagueUp(league: League) {
        val current = uiState.value.leagueOrder.toMutableList()
        val idx = current.indexOf(league)
        if (idx <= 0) return
        current.removeAt(idx)
        current.add(idx - 1, league)
        viewModelScope.launch { settingsRepository.setLeagueOrder(current) }
    }

    fun moveLeagueDown(league: League) {
        val current = uiState.value.leagueOrder.toMutableList()
        val idx = current.indexOf(league)
        if (idx < 0 || idx >= current.lastIndex) return
        current.removeAt(idx)
        current.add(idx + 1, league)
        viewModelScope.launch { settingsRepository.setLeagueOrder(current) }
    }

    fun resetLeagues() {
        viewModelScope.launch { settingsRepository.resetLeaguePreferences() }
    }

    fun removeFavoriteTeam(teamKey: String) {
        viewModelScope.launch { settingsRepository.removeFavoriteTeam(teamKey) }
    }

    private fun clearMessages() {
        _status.value = _status.value.copy(statusMessage = null, errorMessage = null)
    }
}

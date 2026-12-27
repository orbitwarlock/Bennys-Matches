package com.apexsports.app.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.apexsports.app.core.NetworkModule
import com.apexsports.app.domain.model.AdaptiveQualityCap
import com.apexsports.app.domain.model.AppThemeOption
import com.apexsports.app.domain.model.BufferProfile
import com.apexsports.app.domain.model.CategorySortMode
import com.apexsports.app.domain.model.ContinueWatchingItem
import com.apexsports.app.domain.model.FavoriteTeam
import com.apexsports.app.domain.model.League
import com.apexsports.app.domain.model.NotificationSettings
import com.apexsports.app.domain.model.PlaylistRefreshSchedule
import com.apexsports.app.domain.model.PreferredRegion
import com.apexsports.app.domain.model.RefreshInterval
import com.apexsports.app.domain.model.SpoilerSettings
import com.apexsports.app.domain.model.StallTimeoutOption
import com.apexsports.app.domain.model.StreamFormat
import com.apexsports.app.domain.model.UserAgentPreset
import com.apexsports.app.domain.model.VideoResizePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "apex_sports_settings"
)

class SettingsRepository(private val context: Context) {

    val refreshInterval: Flow<RefreshInterval> = context.settingsDataStore.data.map { prefs ->
        RefreshInterval.fromSeconds(prefs[KEY_REFRESH_SECONDS] ?: RefreshInterval.SECONDS_30.seconds)
    }

    val playlistRefreshSchedule: Flow<PlaylistRefreshSchedule> = context.settingsDataStore.data.map { prefs ->
        PlaylistRefreshSchedule.fromHours(prefs[KEY_PLAYLIST_REFRESH_HOURS] ?: PlaylistRefreshSchedule.DAILY.hours)
    }

    val preferredStreamFormat: Flow<StreamFormat> = context.settingsDataStore.data.map { prefs ->
        StreamFormat.fromExtension(prefs[KEY_STREAM_FORMAT])
    }

    val preferredRegion: Flow<PreferredRegion> = context.settingsDataStore.data.map { prefs ->
        PreferredRegion.fromCode(prefs[KEY_PREFERRED_REGION])
    }

    val quickWatchEnabled: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[KEY_QUICK_WATCH] ?: true
    }

    val autoCheckStreamHealth: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[KEY_AUTO_CHECK_STREAM_HEALTH] ?: true
    }

    val ppvDiscoveryEnabled: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[KEY_PPV_DISCOVERY] ?: true
    }

    val favoriteChannelIds: Flow<Set<String>> = context.settingsDataStore.data.map { prefs ->
        prefs[KEY_FAVORITE_CHANNELS] ?: emptySet()
    }

    val favoriteTeams: Flow<List<FavoriteTeam>> = context.settingsDataStore.data.map { prefs ->
        val raw = prefs[KEY_FAVORITE_TEAMS_JSON] ?: return@map emptyList()
        runCatching { NetworkModule.json.decodeFromString<List<FavoriteTeam>>(raw) }.getOrDefault(emptyList())
    }

    val pinnedBroadcastChannels: Flow<Map<String, String>> = context.settingsDataStore.data.map { prefs ->
        val raw = prefs[KEY_PINNED_BROADCASTS_JSON] ?: return@map emptyMap()
        runCatching { NetworkModule.json.decodeFromString<Map<String, String>>(raw) }.getOrDefault(emptyMap())
    }

    val channelHealthScores: Flow<Map<String, Int>> = context.settingsDataStore.data.map { prefs ->
        val raw = prefs[KEY_CHANNEL_HEALTH_JSON] ?: return@map emptyMap()
        runCatching { NetworkModule.json.decodeFromString<Map<String, Int>>(raw) }.getOrDefault(emptyMap())
    }

    val continueWatching: Flow<List<ContinueWatchingItem>> = context.settingsDataStore.data.map { prefs ->
        val raw = prefs[KEY_CONTINUE_WATCHING_JSON] ?: return@map emptyList()
        runCatching { NetworkModule.json.decodeFromString<List<ContinueWatchingItem>>(raw) }.getOrDefault(emptyList())
    }

    val spoilerSettings: Flow<SpoilerSettings> = context.settingsDataStore.data.map { prefs ->
        val raw = prefs[KEY_SPOILERS_JSON] ?: return@map SpoilerSettings()
        runCatching { NetworkModule.json.decodeFromString<SpoilerSettings>(raw) }.getOrDefault(SpoilerSettings())
    }

    val notificationSettings: Flow<NotificationSettings> = context.settingsDataStore.data.map { prefs ->
        val raw = prefs[KEY_NOTIFICATIONS_JSON] ?: return@map NotificationSettings()
        runCatching { NetworkModule.json.decodeFromString<NotificationSettings>(raw) }.getOrDefault(NotificationSettings())
    }

    val appTheme: Flow<AppThemeOption> = context.settingsDataStore.data.map { prefs ->
        AppThemeOption.fromId(prefs[KEY_APP_THEME])
    }

    val eventCardStyle: Flow<com.apexsports.app.domain.model.EventCardStyle> = context.settingsDataStore.data.map { prefs ->
        com.apexsports.app.domain.model.EventCardStyle.fromId(prefs[KEY_EVENT_CARD_STYLE])
    }

    val multiviewLayout: Flow<com.apexsports.app.domain.model.MultiviewLayout> = context.settingsDataStore.data.map { prefs ->
        val raw = prefs[KEY_MULTIVIEW_LAYOUT]
        com.apexsports.app.domain.model.MultiviewLayout.entries.firstOrNull { it.name == raw }
            ?: com.apexsports.app.domain.model.MultiviewLayout.AUTO
    }

    val autoFailoverEnabled: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[KEY_AUTO_FAILOVER] ?: true
    }

    val stallTimeoutSeconds: Flow<Int> = context.settingsDataStore.data.map { prefs ->
        prefs[KEY_STALL_TIMEOUT_SECONDS] ?: StallTimeoutOption.SEC_12.seconds
    }

    val backgroundPlayEnabled: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[KEY_BACKGROUND_PLAY] ?: false
    }

    val bufferProfile: Flow<BufferProfile> = context.settingsDataStore.data.map { prefs ->
        BufferProfile.fromName(prefs[KEY_BUFFER_PROFILE])
    }

    val rewindBufferSeconds: Flow<Int> = context.settingsDataStore.data.map { prefs ->
        prefs[KEY_REWIND_BUFFER_SECONDS] ?: 0
    }

    val adaptiveQualityCap: Flow<AdaptiveQualityCap> = context.settingsDataStore.data.map { prefs ->
        AdaptiveQualityCap.fromHeight(prefs[KEY_QUALITY_CAP] ?: Int.MAX_VALUE)
    }

    val videoResizePreference: Flow<VideoResizePreference> = context.settingsDataStore.data.map { prefs ->
        VideoResizePreference.fromName(prefs[KEY_VIDEO_RESIZE])
    }

    val userAgentPreset: Flow<UserAgentPreset> = context.settingsDataStore.data.map { prefs ->
        UserAgentPreset.fromName(prefs[KEY_USER_AGENT])
    }

    val controlTimeoutSeconds: Flow<Int> = context.settingsDataStore.data.map { prefs ->
        prefs[KEY_CONTROL_TIMEOUT_SECONDS] ?: 4
    }

    val leagueOrder: Flow<List<League>> = context.settingsDataStore.data.map { prefs ->
        val raw = prefs[KEY_LEAGUE_ORDER]
        val saved = raw?.split(",")?.mapNotNull { League.fromId(it.trim()) }
            ?.filter { it != League.ALL }
            ?: emptyList()
        saved + League.concreteLeagues.filter { it !in saved }
    }

    val hiddenLeagues: Flow<Set<League>> = context.settingsDataStore.data.map { prefs ->
        val rawSet = prefs[KEY_HIDDEN_LEAGUES]
        if (rawSet == null) {
            // Exact spec default selection: NBA, NFL, MLB, EPL, La Liga, Liga MX, MLS, EFL Championship, UCL
            League.concreteLeagues.filter { !it.defaultEnabled }.toSet()
        } else {
            rawSet.mapNotNull { League.fromId(it) }.filter { it != League.ALL }.toSet()
        }
    }

    val teamColorsEnabled: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[KEY_TEAM_COLORS] ?: true
    }

    val favoriteTeamPriorityEnabled: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[KEY_FAVORITE_PRIORITY] ?: true
    }

    val groupScoresByStatus: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[KEY_GROUP_SCORES_BY_STATUS] ?: true
    }

    val categorySortMode: Flow<CategorySortMode> = context.settingsDataStore.data.map { prefs ->
        CategorySortMode.fromName(prefs[KEY_CATEGORY_SORT_MODE])
    }

    val autoRemindersMinutes: Flow<Int> = context.settingsDataStore.data.map { prefs ->
        prefs[KEY_AUTO_REMINDER_MINUTES] ?: 0
    }

    suspend fun setRefreshInterval(interval: RefreshInterval) {
        context.settingsDataStore.edit { it[KEY_REFRESH_SECONDS] = interval.seconds }
    }

    suspend fun setPlaylistRefreshSchedule(schedule: PlaylistRefreshSchedule) {
        context.settingsDataStore.edit { it[KEY_PLAYLIST_REFRESH_HOURS] = schedule.hours }
    }

    suspend fun setPreferredStreamFormat(format: StreamFormat) {
        context.settingsDataStore.edit { it[KEY_STREAM_FORMAT] = format.extension }
    }

    suspend fun setPreferredRegion(region: PreferredRegion) {
        context.settingsDataStore.edit { it[KEY_PREFERRED_REGION] = region.code }
    }

    suspend fun setQuickWatchEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_QUICK_WATCH] = enabled }
    }

    suspend fun setPpvDiscoveryEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_PPV_DISCOVERY] = enabled }
    }

    suspend fun toggleFavoriteChannel(channelId: String) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[KEY_FAVORITE_CHANNELS]?.toMutableSet() ?: mutableSetOf()
            if (!current.add(channelId)) current.remove(channelId)
            prefs[KEY_FAVORITE_CHANNELS] = current
        }
    }

    suspend fun pinBroadcastChannel(normalizedNetwork: String, channelId: String) {
        if (normalizedNetwork.isBlank() || channelId.isBlank()) return
        context.settingsDataStore.edit { prefs ->
            val current = prefs[KEY_PINNED_BROADCASTS_JSON]?.let {
                runCatching { NetworkModule.json.decodeFromString<Map<String, String>>(it) }
                    .getOrDefault(emptyMap())
            }.orEmpty().toMutableMap()
            current[normalizedNetwork.lowercase()] = channelId
            prefs[KEY_PINNED_BROADCASTS_JSON] = NetworkModule.json.encodeToString(current)
        }
    }

    suspend fun unpinBroadcastChannel(normalizedNetwork: String) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[KEY_PINNED_BROADCASTS_JSON]?.let {
                runCatching { NetworkModule.json.decodeFromString<Map<String, String>>(it) }
                    .getOrDefault(emptyMap())
            }.orEmpty().toMutableMap()
            current.remove(normalizedNetwork.lowercase())
            prefs[KEY_PINNED_BROADCASTS_JSON] = NetworkModule.json.encodeToString(current)
        }
    }

    suspend fun clearPinnedBroadcasts() {
        context.settingsDataStore.edit { it.remove(KEY_PINNED_BROADCASTS_JSON) }
    }

    suspend fun saveChannelHealthScores(scores: Map<String, Int>) {
        val trimmed = if (scores.size > 200) {
            scores.entries.sortedByDescending { kotlin.math.abs(it.value) }.take(200)
                .associate { it.key to it.value }
        } else scores
        context.settingsDataStore.edit { it[KEY_CHANNEL_HEALTH_JSON] = NetworkModule.json.encodeToString(trimmed) }
    }

    suspend fun clearChannelHealthScores() {
        context.settingsDataStore.edit { it.remove(KEY_CHANNEL_HEALTH_JSON) }
    }

    suspend fun pushContinueWatching(item: ContinueWatchingItem) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[KEY_CONTINUE_WATCHING_JSON]?.let {
                runCatching { NetworkModule.json.decodeFromString<List<ContinueWatchingItem>>(it) }
                    .getOrDefault(emptyList())
            }.orEmpty().filterNot { it.channelId == item.channelId }.toMutableList()
            current.add(0, item)
            prefs[KEY_CONTINUE_WATCHING_JSON] = NetworkModule.json.encodeToString(current.take(10))
        }
    }

    suspend fun setSpoilerSettings(settings: SpoilerSettings) {
        context.settingsDataStore.edit { it[KEY_SPOILERS_JSON] = NetworkModule.json.encodeToString(settings) }
    }

    suspend fun setNotificationSettings(settings: NotificationSettings) {
        context.settingsDataStore.edit { it[KEY_NOTIFICATIONS_JSON] = NetworkModule.json.encodeToString(settings) }
    }

    suspend fun toggleFavoriteTeam(team: FavoriteTeam) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[KEY_FAVORITE_TEAMS_JSON]?.let {
                runCatching { NetworkModule.json.decodeFromString<List<FavoriteTeam>>(it) }
                    .getOrDefault(emptyList())
            }.orEmpty().toMutableList()
            val idx = current.indexOfFirst { it.key == team.key }
            if (idx >= 0) current.removeAt(idx) else current.add(0, team)
            prefs[KEY_FAVORITE_TEAMS_JSON] = NetworkModule.json.encodeToString(current)
        }
    }

    suspend fun removeFavoriteTeam(teamKey: String) {
        context.settingsDataStore.edit { prefs ->
            val current = prefs[KEY_FAVORITE_TEAMS_JSON]?.let {
                runCatching { NetworkModule.json.decodeFromString<List<FavoriteTeam>>(it) }
                    .getOrDefault(emptyList())
            }.orEmpty().filterNot { it.key == teamKey }
            prefs[KEY_FAVORITE_TEAMS_JSON] = NetworkModule.json.encodeToString(current)
        }
    }

    suspend fun replaceFavoriteTeams(teams: List<FavoriteTeam>) {
        context.settingsDataStore.edit { it[KEY_FAVORITE_TEAMS_JSON] = NetworkModule.json.encodeToString(teams) }
    }

    suspend fun setAppTheme(theme: AppThemeOption) {
        context.settingsDataStore.edit { it[KEY_APP_THEME] = theme.id }
    }

    suspend fun setEventCardStyle(style: com.apexsports.app.domain.model.EventCardStyle) {
        context.settingsDataStore.edit { it[KEY_EVENT_CARD_STYLE] = style.id }
    }

    suspend fun setMultiviewLayout(layout: com.apexsports.app.domain.model.MultiviewLayout) {
        context.settingsDataStore.edit { it[KEY_MULTIVIEW_LAYOUT] = layout.name }
    }

    suspend fun setAutoFailoverEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_AUTO_FAILOVER] = enabled }
    }

    suspend fun setStallTimeoutSeconds(seconds: Int) {
        context.settingsDataStore.edit { it[KEY_STALL_TIMEOUT_SECONDS] = seconds }
    }

    suspend fun setBackgroundPlayEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_BACKGROUND_PLAY] = enabled }
    }

    suspend fun setBufferProfile(profile: BufferProfile) {
        context.settingsDataStore.edit { it[KEY_BUFFER_PROFILE] = profile.name }
    }

    suspend fun setRewindBufferSeconds(seconds: Int) {
        context.settingsDataStore.edit { it[KEY_REWIND_BUFFER_SECONDS] = seconds }
    }

    suspend fun setAdaptiveQualityCap(cap: AdaptiveQualityCap) {
        context.settingsDataStore.edit { it[KEY_QUALITY_CAP] = cap.maxHeight }
    }

    suspend fun setVideoResizePreference(pref: VideoResizePreference) {
        context.settingsDataStore.edit { it[KEY_VIDEO_RESIZE] = pref.name }
    }

    suspend fun setUserAgentPreset(preset: UserAgentPreset) {
        context.settingsDataStore.edit { it[KEY_USER_AGENT] = preset.name }
    }

    suspend fun setControlTimeoutSeconds(seconds: Int) {
        context.settingsDataStore.edit { it[KEY_CONTROL_TIMEOUT_SECONDS] = seconds }
    }

    suspend fun setLeagueOrder(order: List<League>) {
        val cleaned = order.filter { it != League.ALL }.distinct()
        val full = cleaned + League.concreteLeagues.filter { it !in cleaned }
        context.settingsDataStore.edit { it[KEY_LEAGUE_ORDER] = full.joinToString(",") { l -> l.id } }
    }

    suspend fun setHiddenLeagues(hidden: Set<League>) {
        context.settingsDataStore.edit {
            it[KEY_HIDDEN_LEAGUES] = hidden.filter { l -> l != League.ALL }.map { l -> l.id }.toSet()
        }
    }

    suspend fun toggleLeagueVisibility(league: League) {
        if (league == League.ALL) return
        context.settingsDataStore.edit { prefs ->
            val current = (prefs[KEY_HIDDEN_LEAGUES]
                ?: League.concreteLeagues.filter { !it.defaultEnabled }.map { it.id }.toSet())
                .toMutableSet()
            if (!current.add(league.id)) current.remove(league.id)
            if (current.size >= League.concreteLeagues.size) current.remove(league.id)
            prefs[KEY_HIDDEN_LEAGUES] = current
        }
    }

    suspend fun setAllSoccerVisibility(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            val current = (prefs[KEY_HIDDEN_LEAGUES]
                ?: League.concreteLeagues.filter { !it.defaultEnabled }.map { it.id }.toSet())
                .toMutableSet()
            val soccerIds = League.soccerLeagues.map { it.id }
            if (enabled) current.removeAll(soccerIds.toSet()) else current.addAll(soccerIds)
            if (current.size >= League.concreteLeagues.size) {
                current.remove(League.NFL.id)
            }
            prefs[KEY_HIDDEN_LEAGUES] = current
        }
    }

    suspend fun resetLeaguePreferences() {
        context.settingsDataStore.edit {
            it.remove(KEY_LEAGUE_ORDER)
            it.remove(KEY_HIDDEN_LEAGUES)
        }
    }

    suspend fun setTeamColorsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_TEAM_COLORS] = enabled }
    }

    suspend fun setFavoriteTeamPriorityEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_FAVORITE_PRIORITY] = enabled }
    }

    suspend fun setGroupScoresByStatus(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_GROUP_SCORES_BY_STATUS] = enabled }
    }

    suspend fun setCategorySortMode(mode: CategorySortMode) {
        context.settingsDataStore.edit { it[KEY_CATEGORY_SORT_MODE] = mode.name }
    }

    suspend fun setAutoRemindersMinutes(minutes: Int) {
        context.settingsDataStore.edit { it[KEY_AUTO_REMINDER_MINUTES] = minutes }
    }

    suspend fun setAutoCheckStreamHealth(enabled: Boolean) {
        context.settingsDataStore.edit { it[KEY_AUTO_CHECK_STREAM_HEALTH] = enabled }
    }

    companion object {
        private val KEY_REFRESH_SECONDS = intPreferencesKey("refresh_interval_seconds")
        private val KEY_PLAYLIST_REFRESH_HOURS = intPreferencesKey("playlist_refresh_hours")
        private val KEY_STREAM_FORMAT = stringPreferencesKey("preferred_stream_format")
        private val KEY_PREFERRED_REGION = stringPreferencesKey("preferred_region_code")
        private val KEY_QUICK_WATCH = booleanPreferencesKey("quick_watch_enabled")
        private val KEY_PPV_DISCOVERY = booleanPreferencesKey("ppv_discovery_enabled")
        private val KEY_FAVORITE_CHANNELS = stringSetPreferencesKey("favorite_channel_ids")
        private val KEY_FAVORITE_TEAMS_JSON = stringPreferencesKey("favorite_teams_json")
        private val KEY_PINNED_BROADCASTS_JSON = stringPreferencesKey("pinned_broadcasts_json")
        private val KEY_CHANNEL_HEALTH_JSON = stringPreferencesKey("channel_health_json")
        private val KEY_CONTINUE_WATCHING_JSON = stringPreferencesKey("continue_watching_json")
        private val KEY_SPOILERS_JSON = stringPreferencesKey("spoilers_json")
        private val KEY_NOTIFICATIONS_JSON = stringPreferencesKey("notifications_json")
        private val KEY_APP_THEME = stringPreferencesKey("app_theme_id")
        private val KEY_EVENT_CARD_STYLE = stringPreferencesKey("event_card_style_id")
        private val KEY_MULTIVIEW_LAYOUT = stringPreferencesKey("multiview_layout")
        private val KEY_AUTO_FAILOVER = booleanPreferencesKey("auto_failover_enabled")
        private val KEY_STALL_TIMEOUT_SECONDS = intPreferencesKey("stall_timeout_seconds")
        private val KEY_BACKGROUND_PLAY = booleanPreferencesKey("background_play_enabled")
        private val KEY_BUFFER_PROFILE = stringPreferencesKey("buffer_profile")
        private val KEY_REWIND_BUFFER_SECONDS = intPreferencesKey("rewind_buffer_seconds")
        private val KEY_QUALITY_CAP = intPreferencesKey("adaptive_quality_cap")
        private val KEY_VIDEO_RESIZE = stringPreferencesKey("video_resize_pref")
        private val KEY_USER_AGENT = stringPreferencesKey("user_agent_preset")
        private val KEY_CONTROL_TIMEOUT_SECONDS = intPreferencesKey("control_timeout_seconds")
        private val KEY_LEAGUE_ORDER = stringPreferencesKey("league_order_csv")
        private val KEY_HIDDEN_LEAGUES = stringSetPreferencesKey("hidden_leagues_set")
        private val KEY_TEAM_COLORS = booleanPreferencesKey("team_colors_enabled")
        private val KEY_FAVORITE_PRIORITY = booleanPreferencesKey("favorite_priority_enabled")
        private val KEY_GROUP_SCORES_BY_STATUS = booleanPreferencesKey("group_scores_by_status")
        private val KEY_CATEGORY_SORT_MODE = stringPreferencesKey("category_sort_mode")
        private val KEY_AUTO_REMINDER_MINUTES = intPreferencesKey("auto_reminder_minutes")
        private val KEY_AUTO_CHECK_STREAM_HEALTH = booleanPreferencesKey("auto_check_stream_health")
    }
}

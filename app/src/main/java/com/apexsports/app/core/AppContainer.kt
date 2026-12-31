package com.apexsports.app.core

import android.content.Context
import com.apexsports.app.data.local.MatchdayDatabase
import com.apexsports.app.data.remote.SupplementarySportsClient
import com.apexsports.app.data.repository.EspnRepository
import com.apexsports.app.data.repository.IptvRepository
import com.apexsports.app.data.repository.ReplayRepository
import com.apexsports.app.data.repository.SettingsRepository
import com.apexsports.app.domain.matcher.BroadcastMatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val indexScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database: MatchdayDatabase by lazy { MatchdayDatabase(appContext) }
    val secureStorage: SecureStorage by lazy { SecureStorage(appContext) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(appContext) }
    val supplementarySportsClient: SupplementarySportsClient by lazy {
        SupplementarySportsClient(secureStorage, database)
    }
    val espnRepository: EspnRepository by lazy {
        EspnRepository(NetworkModule.espnApiService, database, supplementarySportsClient)
    }
    val iptvRepository: IptvRepository by lazy {
        IptvRepository(appContext, secureStorage, database)
    }
    val replayRepository: ReplayRepository by lazy {
        ReplayRepository(
            espnRepository = espnRepository,
            iptvRepository = iptvRepository,
            database = database,
            cacheFile = java.io.File(appContext.filesDir, "replays_cache.json")
        )
    }
    val reminderManager: ReminderManager by lazy {
        ReminderManager(appContext, database)
    }
    val gameAlertTracker: GameAlertTracker by lazy {
        GameAlertTracker(reminderManager)
    }
    val playbackManager: PlaybackManager by lazy {
        PlaybackManager(appContext, settingsRepository)
    }
    /**
     * Shared off-main BroadcastMatcher index built once per channel-list emission on Dispatchers.Default.
     * Prevents Home, Multiview, Player, and WebRemote from rebuilding identical 10k-50k channel indexes.
     */
    val channelIndexFlow: StateFlow<BroadcastMatcher.ChannelIndex> by lazy {
        iptvRepository.channels
            .map { list -> BroadcastMatcher.buildIndex(list) }
            .flowOn(Dispatchers.Default)
            .stateIn(
                scope = indexScope,
                started = SharingStarted.Lazily,
                initialValue = BroadcastMatcher.buildIndex(emptyList())
            )
    }
}

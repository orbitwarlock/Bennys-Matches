package com.apexsports.app.core

import android.content.Context
import com.apexsports.app.data.local.MatchdayDatabase
import com.apexsports.app.data.remote.SupplementarySportsClient
import com.apexsports.app.data.repository.EspnRepository
import com.apexsports.app.data.repository.IptvRepository
import com.apexsports.app.data.repository.ReplayRepository
import com.apexsports.app.data.repository.SettingsRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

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
    val channelIndexFlow: kotlinx.coroutines.flow.Flow<com.apexsports.app.domain.matcher.BroadcastMatcher.ChannelIndex> by lazy {
        kotlinx.coroutines.flow.flow {
            iptvRepository.channels.collect { list ->
                emit(com.apexsports.app.domain.matcher.BroadcastMatcher.buildIndex(list))
            }
        }
    }
}

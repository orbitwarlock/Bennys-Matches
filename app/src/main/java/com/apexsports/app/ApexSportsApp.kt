package com.apexsports.app

import android.app.Application
import android.content.ComponentCallbacks2
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.apexsports.app.core.AppContainer
import com.apexsports.app.core.NetworkModule
import com.apexsports.app.core.PlaylistRefreshJobService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ApexSportsApp : Application(), ImageLoaderFactory {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        NetworkModule.initDiskCache(this)
        container = AppContainer(this)
        installLocalCrashLogger()
        appScope.launch {
            container.iptvRepository.loadCachedPlaylists()
            val schedule = container.settingsRepository.playlistRefreshSchedule.first()
            PlaylistRefreshJobService.schedule(this@ApexSportsApp, schedule)
            // Automatically check GitHub Releases for a newer version on app launch
            runCatching { com.apexsports.app.core.AppUpdater.checkAndNotify(this@ApexSportsApp) }
        }
    }

    /**
     * Records uncaught crash summaries (strictly redacted) into the local SQLite diagnostics
     * table so users can inspect failures in Settings without USB debugging.
     */
    private fun installLocalCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val topFrame = throwable.stackTrace.firstOrNull()?.toString().orEmpty()
                val msg = "${throwable.javaClass.simpleName}: ${throwable.message.orEmpty()} @ $topFrame"
                container.database.logDiagnostic("Crash/${thread.name}", msg, isError = true)
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    /**
     * Global Coil cache tuned per device flavor:
     * - TV (`BuildConfig.IS_TV`): 10% RAM, RGB_565 (50% less bitmap memory), 30 MB disk cache for Onn 4K / 2 GB boxes.
     * - Mobile: 20% RAM, 80 MB disk cache for fast logo scrolling.
     */
    override fun newImageLoader(): ImageLoader {
        val isTv = BuildConfig.IS_TV
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(if (isTv) 0.16 else 0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(if (isTv) 64L * 1024L * 1024L else 80L * 1024L * 1024L)
                    .build()
            }
            // Keep ARGB_8888 globally so team & league logos stay razor-sharp (zero 16-bit banding);
            // large stadium backdrop photos still opt into allowRgb565(true) individually to save RAM.
            .allowRgb565(false)
            .respectCacheHeaders(false)
            .crossfade(false)
            .build()
    }

    /**
     * Aggressively trims Coil RAM cache when Android TV signals memory pressure
     * so low-RAM boxes (Onn 4K / 2 GB) don't kill the app mid-game.
     */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        val threshold = if (BuildConfig.IS_TV) {
            ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
        } else {
            ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        }
        if (level >= threshold) {
            runCatching { Coil.imageLoader(this).memoryCache?.clear() }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        runCatching { Coil.imageLoader(this).memoryCache?.clear() }
    }
}

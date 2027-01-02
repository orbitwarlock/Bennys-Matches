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

    /** Optional TV-only hook to release cached channel/network indexes under memory pressure. */
    @Volatile var onTvMemoryTrim: ((level: Int) -> Unit)? = null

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
     * - TV (`BuildConfig.IS_TV`): 16% RAM, ARGB_8888 logos (sharp crests), 64 MB disk cache.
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
     * Responds proportionally to memory pressure:
     * - TV: releases transient cached indexes on RUNNING_LOW, and clears Coil RAM cache on
     *   RUNNING_CRITICAL or background pressure so 2 GB boxes stay alive mid-game without
     *   wiping visible logos on minor pressure.
     * - Mobile: preserves existing RUNNING_CRITICAL threshold.
     */
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (BuildConfig.IS_TV) {
            if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
                runCatching { onTvMemoryTrim?.invoke(level) }
            }
            if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
                level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
            ) {
                runCatching { Coil.imageLoader(this).memoryCache?.clear() }
            }
        } else {
            if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
                runCatching { Coil.imageLoader(this).memoryCache?.clear() }
            }
        }
    }

    @Suppress("DEPRECATION")
    override fun onLowMemory() {
        super.onLowMemory()
        runCatching { onTvMemoryTrim?.invoke(ComponentCallbacks2.TRIM_MEMORY_COMPLETE) }
        runCatching { Coil.imageLoader(this).memoryCache?.clear() }
    }
}

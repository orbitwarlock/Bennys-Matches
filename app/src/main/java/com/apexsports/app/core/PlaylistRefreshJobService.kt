package com.apexsports.app.core

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.apexsports.app.ApexSportsApp
import com.apexsports.app.domain.model.PlaylistRefreshSchedule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class PlaylistRefreshJobService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters?): Boolean {
        val container = (application as ApexSportsApp).container
        scope.launch {
            var reschedule = false
            runCatching {
                // Never compete with active video playback or burn an extra IPTV connection!
                if (container.playbackManager.state.value.isPlaying) {
                    container.database.logDiagnostic("Scheduler", "Deferred background refresh while stream is playing.")
                    reschedule = true
                    return@runCatching
                }
                val schedule = container.settingsRepository.playlistRefreshSchedule.first()
                if (schedule == PlaylistRefreshSchedule.MANUAL || schedule.hours <= 0) {
                    return@runCatching
                }
                val format = container.settingsRepository.preferredStreamFormat.first()
                val notif = container.settingsRepository.notificationSettings.first()
                val playlists = container.iptvRepository.playlists.first().filter { it.isEnabled }
                val channelIntervalMs = schedule.hours * 3_600_000L
                val epgIntervalMs = minOf(channelIntervalMs, 12L * 3_600_000L)
                val summary = container.iptvRepository.syncStaleEnabledPlaylists(
                    preferredFormat = format,
                    channelIntervalMs = channelIntervalMs,
                    epgIntervalMs = epgIntervalMs
                )
                if (summary.failedCount > 0 && notif.playlistRefreshFailure) {
                    container.reminderManager.notifyAlert(
                        "playlist_refresh_fail",
                        "Playlist Refresh Issue",
                        "Updated ${summary.updatedCount} playlist(s); ${summary.failedCount} failed (${summary.skippedCount} already fresh)."
                    )
                }
                container.database.logDiagnostic(
                    "Scheduler",
                    "Smart refresh: ${summary.updatedCount} updated, ${summary.skippedCount} fresh/skipped, ${summary.epgOnlyCount} EPG-only, ${summary.failedCount} failed of ${playlists.size}."
                )
            }.onFailure { err ->
                container.database.logDiagnostic("Scheduler", "Background refresh failed: ${err.localizedMessage}", isError = true)
            }
            jobFinished(params, reschedule)
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean = true

    companion object {
        private const val JOB_ID = 7701

        fun schedule(context: Context, schedule: PlaylistRefreshSchedule) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            if (schedule == PlaylistRefreshSchedule.MANUAL || schedule.hours <= 0) {
                scheduler.cancel(JOB_ID)
                return
            }
            val periodMs = (schedule.hours * 3600_000L).coerceAtLeast(15 * 60_000L)
            // Keep existing pending job intact so opening the app does NOT reset the timer & trigger an immediate refresh!
            val existing = scheduler.getPendingJob(JOB_ID)
            if (existing != null && existing.intervalMillis == periodMs) {
                return
            }
            val info = JobInfo.Builder(JOB_ID, ComponentName(context, PlaylistRefreshJobService::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(periodMs)
                .setPersisted(false)
                .build()
            runCatching { scheduler.schedule(info) }
        }
    }
}

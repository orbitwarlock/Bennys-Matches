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
            runCatching {
                val format = container.settingsRepository.preferredStreamFormat.first()
                val notif = container.settingsRepository.notificationSettings.first()
                val playlists = container.iptvRepository.playlists.first().filter { it.isEnabled }
                val refreshed = container.iptvRepository.syncAllEnabledPlaylists(format)
                if (refreshed < playlists.size && notif.playlistRefreshFailure) {
                    container.reminderManager.notifyAlert(
                        "playlist_refresh_fail",
                        "Playlist Refresh Issue",
                        "Updated $refreshed of ${playlists.size} enabled playlists. Check Diagnostics."
                    )
                }
                container.database.logDiagnostic("Scheduler", "Background refresh finished ($refreshed/${playlists.size}).")
            }.onFailure { err ->
                container.database.logDiagnostic("Scheduler", "Background refresh failed: ${err.localizedMessage}", isError = true)
            }
            jobFinished(params, false)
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
            val periodMs = schedule.hours * 3600_000L
            val info = JobInfo.Builder(JOB_ID, ComponentName(context, PlaylistRefreshJobService::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(periodMs.coerceAtLeast(15 * 60_000L))
                .setPersisted(false)
                .build()
            runCatching { scheduler.schedule(info) }
        }
    }
}

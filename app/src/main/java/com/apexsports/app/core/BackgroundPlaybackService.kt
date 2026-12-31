package com.apexsports.app.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.apexsports.app.ApexSportsApp
import com.apexsports.app.MainActivity

class BackgroundPlaybackService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = (application as ApexSportsApp).container.playbackManager
        when (intent?.action) {
            ACTION_TOGGLE_PLAY -> {
                manager.togglePlayPause()
                notifyUpdated(manager)
            }

            ACTION_STOP -> {
                manager.stop()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }

            ACTION_DETACH -> {
                // Remove foreground notification ONLY â€” never stop active ExoPlayer!
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }

            ACTION_UPDATE -> {
                if (manager.state.value.currentChannel == null) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else {
                    notifyUpdated(manager)
                }
            }

            else -> {
                val notification = buildNotification(manager)
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                }.onFailure {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun notifyUpdated(manager: PlaybackManager) {
        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager?.notify(NOTIFICATION_ID, buildNotification(manager))
    }

    private fun buildNotification(manager: PlaybackManager): Notification {
        val state = manager.state.value
        val title = state.currentChannel?.name ?: "Bennys Matches Live"
        val subtitle = when {
            state.isBuffering -> "Buffering live stream..."
            state.isPlaying -> "Playing in background"
            else -> "Paused"
        }

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, BackgroundPlaybackService::class.java).apply { action = ACTION_TOGGLE_PLAY },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, BackgroundPlaybackService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setSmallIcon(com.apexsports.app.R.drawable.ic_stat_bennys_matches)
            .setContentIntent(openAppIntent)
            .setOngoing(state.isPlaying)
            .setOnlyAlertOnce(true)
            .addAction(
                Notification.Action.Builder(
                    null,
                    if (state.isPlaying) "Pause" else "Resume",
                    toggleIntent
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    null,
                    "Stop",
                    stopIntent
                ).build()
            )

        return builder.build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Live Stream Playback",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Controls for background live sports audio playback"
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "apex_background_playback"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "com.apexsports.app.action.START_BG"
        const val ACTION_UPDATE = "com.apexsports.app.action.UPDATE_BG"
        const val ACTION_TOGGLE_PLAY = "com.apexsports.app.action.TOGGLE_BG"
        const val ACTION_DETACH = "com.apexsports.app.action.DETACH_BG"
        const val ACTION_STOP = "com.apexsports.app.action.STOP_BG"
    }
}

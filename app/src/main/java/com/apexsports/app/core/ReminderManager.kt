package com.apexsports.app.core

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.apexsports.app.ApexSportsApp
import com.apexsports.app.MainActivity
import com.apexsports.app.data.local.MatchdayDatabase
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.ReminderItem

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "Game Starting Soon"
        val text = intent.getStringExtra(EXTRA_TEXT) ?: "Tap to watch live on Bennys Matches."
        val id = intent.getStringExtra(EXTRA_ID) ?: title
        val channelId = intent.getStringExtra(EXTRA_CHANNEL) ?: CHANNEL_GAMES

        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        ensureChannels(nm)

        val launch = PendingIntent.getActivity(
            context,
            id.hashCode(),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = Notification.Builder(context, channelId)
            .setSmallIcon(com.apexsports.app.R.drawable.ic_stat_bennys_matches)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(launch)
            .setAutoCancel(true)
            .build()

        runCatching { nm.notify(id.hashCode(), notification) }
    }

    companion object {
        const val CHANNEL_GAMES = "matchday_games"
        const val CHANNEL_ALERTS = "matchday_alerts"
        const val EXTRA_TITLE = "title"
        const val EXTRA_TEXT = "text"
        const val EXTRA_ID = "id"
        const val EXTRA_CHANNEL = "channel"

        fun ensureChannels(nm: NotificationManager) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_GAMES, "Game Reminders & Scores", NotificationManager.IMPORTANCE_HIGH)
                )
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_ALERTS, "Playlist & Subscription Alerts", NotificationManager.IMPORTANCE_DEFAULT)
                )
            }
        }
    }
}

class ReminderManager(
    private val context: Context,
    private val database: MatchdayDatabase
) {
    fun scheduleReminder(game: Game, minutesBefore: Int, isTeamAuto: Boolean = false): Boolean {
        val startMs = game.startEpochMillis ?: return false
        val triggerAt = startMs - minutesBefore * 60_000L
        if (triggerAt <= System.currentTimeMillis()) return false

        val id = "${game.league.id}_${game.id}"
        val item = ReminderItem(
            id = id,
            eventId = game.id,
            leagueId = game.league.id,
            title = game.displayMatchup,
            startEpochMillis = startMs,
            minutesBefore = minutesBefore,
            isTeamAuto = isTeamAuto
        )
        database.upsertReminder(item)

        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        val label = if (minutesBefore == 0) "Starting now" else "Starts in ${minutesBefore}m"
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(ReminderReceiver.EXTRA_ID, id)
            putExtra(ReminderReceiver.EXTRA_TITLE, "${game.league.label}: ${game.displayMatchup}")
            putExtra(ReminderReceiver.EXTRA_TEXT, "$label â€¢ Tap to Watch")
            putExtra(ReminderReceiver.EXTRA_CHANNEL, ReminderReceiver.CHANNEL_GAMES)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi) }
        return true
    }

    fun cancelReminder(reminderId: String) {
        database.deleteReminder(reminderId)
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            context,
            reminderId.hashCode(),
            Intent(context, ReminderReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching { am.cancel(pi) }
    }

    fun getAllReminders(): List<ReminderItem> = database.getAllReminders()

    fun notifyAlert(id: String, title: String, message: String) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        ReminderReceiver.ensureChannels(nm)
        val notification = Notification.Builder(context, ReminderReceiver.CHANNEL_ALERTS)
            .setSmallIcon(com.apexsports.app.R.drawable.ic_stat_bennys_matches)
            .setContentTitle(title)
            .setContentText(message)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(id.hashCode(), notification) }
    }
}

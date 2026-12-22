package com.apexsports.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.apexsports.app.ApexSportsApp
import com.apexsports.app.MainActivity
import com.apexsports.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MatchdayScoreWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        updateAll(context, appWidgetManager, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, MatchdayScoreWidget::class.java))
            updateAll(context, mgr, ids)
        }
    }

    private fun updateAll(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val app = context.applicationContext as ApexSportsApp
                val spoilers = app.container.settingsRepository.spoilerSettings.first()
                val favKeys = app.container.settingsRepository.favoriteTeams.first().map { it.key }.toSet()
                val games = app.container.database.searchCachedGames("", limit = 30)
                    .sortedWith(
                        compareByDescending<com.apexsports.app.domain.model.Game> { it.hasFavoriteTeam(favKeys) }
                            .thenByDescending { it.isLive }
                            .thenBy { it.startEpochMillis ?: Long.MAX_VALUE }
                    )
                    .take(4)

                val rowIds = listOf(R.id.widget_row_1, R.id.widget_row_2, R.id.widget_row_3, R.id.widget_row_4)
                val openIntent = PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val refreshIntent = PendingIntent.getBroadcast(
                    context,
                    1,
                    Intent(context, MatchdayScoreWidget::class.java).apply { action = ACTION_REFRESH },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                for (widgetId in ids) {
                    val views = RemoteViews(context.packageName, R.layout.widget_scores)
                    views.setOnClickPendingIntent(R.id.widget_root, openIntent)
                    views.setOnClickPendingIntent(R.id.widget_refresh, refreshIntent)

                    if (games.isEmpty()) {
                        views.setTextViewText(R.id.widget_row_1, "Open Bennys Matches to sync scores")
                        views.setViewVisibility(R.id.widget_row_1, View.VISIBLE)
                        rowIds.drop(1).forEach { views.setViewVisibility(it, View.GONE) }
                    } else {
                        rowIds.forEachIndexed { idx, rowId ->
                            val game = games.getOrNull(idx)
                            if (game == null) {
                                views.setViewVisibility(rowId, View.GONE)
                            } else {
                                val hideScore = (game.isFinal && spoilers.hideCompletedScores) ||
                                    (game.isLive && spoilers.hideAllLiveScores) ||
                                    (game.isLive && spoilers.hideFavoriteLiveScores && game.hasFavoriteTeam(favKeys))
                                val line = when {
                                    game.isUpcoming -> "${game.league.label}  ${game.awayTeam.abbreviation} @ ${game.homeTeam.abbreviation}  â€¢  ${game.formattedLocalStartTime()}"
                                    hideScore -> "${game.league.label}  ${game.awayTeam.abbreviation} vs ${game.homeTeam.abbreviation}  â€¢  Hidden"
                                    else -> "${game.league.label}  ${game.awayTeam.abbreviation} ${game.awayTeam.score} â€“ ${game.homeTeam.score} ${game.homeTeam.abbreviation}  â€¢  ${game.shortDetail}"
                                }
                                views.setTextViewText(rowId, line)
                                views.setViewVisibility(rowId, View.VISIBLE)
                                views.setOnClickPendingIntent(rowId, openIntent)
                            }
                        }
                    }
                    manager.updateAppWidget(widgetId, views)
                }
            }
            pending.finish()
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.apexsports.app.action.WIDGET_REFRESH"
    }
}

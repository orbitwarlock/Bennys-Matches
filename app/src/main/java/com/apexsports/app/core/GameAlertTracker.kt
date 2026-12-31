package com.apexsports.app.core

import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.NotificationSettings
import java.util.concurrent.ConcurrentHashMap

/**
 * Evaluates live scoreboard updates to emit deduplicated smart alerts
 * (followed games starting, overtime/extra time, close late games, final results).
 */
class GameAlertTracker(
    private val reminderManager: ReminderManager
) {
    private val sentAlertKeys = ConcurrentHashMap.newKeySet<String>()

    fun inspectGames(
        games: List<Game>,
        favoriteTeamKeys: Set<String>,
        settings: NotificationSettings
    ) {
        if (games.isEmpty()) return
        for (game in games) {
            val isFollowed = game.hasFavoriteTeam(favoriteTeamKeys)
            val detailLower = game.shortDetail.lowercase()

            if (isFollowed && game.isLive && settings.followedGameStarting) {
                val key = "start_${game.compositeKey}"
                if (sentAlertKeys.add(key)) {
                    reminderManager.notifyAlert(
                        key,
                        "${game.league.label}: ${game.displayMatchup}",
                        "Game is live now (${game.shortDetail})!"
                    )
                }
            }

            if (game.isLive && settings.overtime && (detailLower.contains("ot") || detailLower.contains("extra") || detailLower.contains("so"))) {
                val key = "ot_${game.compositeKey}"
                if (isFollowed && sentAlertKeys.add(key)) {
                    reminderManager.notifyAlert(
                        key,
                        "Overtime! ${game.displayMatchup}",
                        "${game.awayTeam.abbreviation} ${game.awayTeam.score} â€“ ${game.homeTeam.score} ${game.homeTeam.abbreviation} (${game.shortDetail})"
                    )
                }
            }

            if (isFollowed && game.isLive && settings.closeGames) {
                val a = game.awayTeam.score.toIntOrNull()
                val h = game.homeTeam.score.toIntOrNull()
                val isLate = detailLower.contains("q4") || detailLower.contains("4th") || detailLower.contains("3rd") || detailLower.contains("9th") || detailLower.contains("8")
                if (a != null && h != null && isLate && kotlin.math.abs(a - h) <= 3) {
                    val key = "close_${game.compositeKey}"
                    if (sentAlertKeys.add(key)) {
                        reminderManager.notifyAlert(
                            key,
                            "Close Game: ${game.displayMatchup}",
                            "$a â€“ $h (${game.shortDetail})"
                        )
                    }
                }
            }

            if (isFollowed && game.isFinal && settings.finalResults) {
                val key = "final_${game.compositeKey}"
                if (sentAlertKeys.add(key)) {
                    reminderManager.notifyAlert(
                        key,
                        "Final: ${game.displayMatchup}",
                        "${game.awayTeam.abbreviation} ${game.awayTeam.score} â€“ ${game.homeTeam.score} ${game.homeTeam.abbreviation}"
                    )
                }
            }
        }
    }
}

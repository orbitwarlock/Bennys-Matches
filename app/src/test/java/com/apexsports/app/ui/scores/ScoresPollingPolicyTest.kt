package com.apexsports.app.ui.scores

import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.GameState
import com.apexsports.app.domain.model.League
import com.apexsports.app.domain.model.RefreshInterval
import com.apexsports.app.domain.model.TeamInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoresPollingPolicyTest {

    private fun sampleTeam(id: String, name: String, abbr: String, isHome: Boolean): TeamInfo = TeamInfo(
        id = id,
        abbreviation = abbr,
        displayName = name,
        shortDisplayName = name,
        logoUrl = null,
        colorHex = null,
        alternateColorHex = null,
        score = "0",
        record = null,
        isHome = isHome
    )

    private fun sampleGame(state: GameState, startEpochMillis: Long): Game = Game(
        id = "g_${startEpochMillis}_${state.name}",
        league = League.NBA,
        state = state,
        statusDetail = state.name,
        shortDetail = state.name,
        startTimeIso = null,
        startEpochMillis = startEpochMillis,
        homeTeam = sampleTeam("h", "Home", "HME", isHome = true),
        awayTeam = sampleTeam("a", "Away", "AWY", isHome = false),
        broadcasts = emptyList(),
        venue = null
    )

    @Test
    fun `never polls when refresh interval is manual`() {
        val now = 1_700_000_000_000L
        val state = ScoresUiState(
            refreshInterval = RefreshInterval.MANUAL,
            totalLiveCount = 3,
            lastUpdatedEpochMillis = now - 600_000L
        )
        assertFalse(ScoresViewModel.shouldPollScores(state, now))
    }

    @Test
    fun `never polls when viewing a non-today date`() {
        val now = 1_700_000_000_000L
        val state = ScoresUiState(
            selectedDateIndex = 0, // Yesterday
            totalLiveCount = 2,
            lastUpdatedEpochMillis = now - 600_000L
        )
        assertFalse(ScoresViewModel.shouldPollScores(state, now))
    }

    @Test
    fun `polls when live games are active`() {
        val now = 1_700_000_000_000L
        val state = ScoresUiState(
            totalLiveCount = 1,
            lastUpdatedEpochMillis = now - 10_000L
        )
        assertTrue(ScoresViewModel.shouldPollScores(state, now))
    }

    @Test
    fun `polls when upcoming game is within kickoff window or past kickoff`() {
        val now = 1_700_000_000_000L
        val startingSoon = ScoresUiState(
            games = listOf(sampleGame(GameState.PRE, now + 3 * 60_000L)),
            totalLiveCount = 0,
            lastUpdatedEpochMillis = now - 10_000L
        )
        val pastKickoff = ScoresUiState(
            games = listOf(sampleGame(GameState.PRE, now - 2 * 60_000L)),
            totalLiveCount = 0,
            lastUpdatedEpochMillis = now - 10_000L
        )
        assertTrue(ScoresViewModel.shouldPollScores(startingSoon, now))
        assertTrue(ScoresViewModel.shouldPollScores(pastKickoff, now))
    }

    @Test
    fun `quiet slate skips polling while fresh and polls once stale`() {
        val now = 1_700_000_000_000L
        val farFutureGame = sampleGame(GameState.PRE, now + 3 * 3600_000L)
        val fresh = ScoresUiState(
            games = listOf(farFutureGame),
            totalLiveCount = 0,
            lastUpdatedEpochMillis = now - 30_000L
        )
        val stale = fresh.copy(lastUpdatedEpochMillis = now - ScoresViewModel.IDLE_STALE_MS)
        assertFalse(ScoresViewModel.shouldPollScores(fresh, now))
        assertTrue(ScoresViewModel.shouldPollScores(stale, now))
    }
}

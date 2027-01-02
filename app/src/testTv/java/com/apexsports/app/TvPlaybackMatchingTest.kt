package com.apexsports.app

import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.GameState
import com.apexsports.app.domain.model.League
import com.apexsports.app.domain.model.TeamInfo
import com.apexsports.app.ui.tv.findMatchingGameForLabel
import com.apexsports.app.ui.tv.labelMatchesGameBothTeams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvPlaybackMatchingTest {

    private fun sampleTeam(id: String, abbr: String, shortName: String, score: String, isHome: Boolean) = TeamInfo(
        id = id,
        abbreviation = abbr,
        displayName = shortName,
        shortDisplayName = shortName,
        logoUrl = null,
        colorHex = null,
        alternateColorHex = null,
        score = score,
        record = null,
        isHome = isHome
    )

    private fun sampleGame(
        id: String,
        awayAbbr: String,
        awayShort: String,
        homeAbbr: String,
        homeShort: String
    ) = Game(
        id = id,
        league = League.NBA,
        state = GameState.IN,
        statusDetail = "Q3 5:00",
        shortDetail = "5:00 - 3rd",
        startTimeIso = "2027-01-02T01:00:00Z",
        startEpochMillis = 1798851600000L,
        homeTeam = sampleTeam("${id}_h", homeAbbr, homeShort, "70", isHome = true),
        awayTeam = sampleTeam("${id}_a", awayAbbr, awayShort, "68", isHome = false),
        broadcasts = listOf("ESPN")
    )

    @Test
    fun shortAbbreviationsDoNotCollideInsideUnrelatedWords() {
        val laNo = sampleGame("g1", "LA", "Lakers", "NO", "Pelicans")
        val unrelated = "Playoffs Now - Orlando Magic vs Miami Heat"
        assertFalse(labelMatchesGameBothTeams(unrelated, laNo))
        assertNull(findMatchingGameForLabel(unrelated, listOf(laNo)))
    }

    @Test
    fun matchesHomeTeamShortDisplayNameAndPrefersTwoTeamHit() {
        val pelicansGame = sampleGame("g1", "DAL", "Mavericks", "NOP", "Pelicans")
        val rocketsGame = sampleGame("g2", "HOU", "Rockets", "LAL", "Lakers")
        assertEquals("g1", findMatchingGameForLabel("US: Pelicans Live Feed", listOf(rocketsGame, pelicansGame))?.id)
        assertEquals("g2", findMatchingGameForLabel("HOU vs LAL ESPN", listOf(pelicansGame, rocketsGame))?.id)
        assertTrue(labelMatchesGameBothTeams("Rockets @ Lakers HD", rocketsGame))
    }
}

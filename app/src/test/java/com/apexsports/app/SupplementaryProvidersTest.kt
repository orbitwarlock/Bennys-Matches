package com.apexsports.app

import com.apexsports.app.core.NetworkModule
import com.apexsports.app.data.remote.SupplementarySportsClient
import com.apexsports.app.domain.model.GameState
import com.apexsports.app.domain.model.League
import kotlinx.serialization.json.JsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class SupplementaryProvidersTest {

    @Test
    fun parsesXmltvAndIsoTimestamps() {
        val xmltv = SupplementarySportsClient.parseFlexibleTimestampMillis("20261212170000 +0000")
        assertNotNull(xmltv)
        assertEquals("2026-12-12T17:00:00Z", Instant.ofEpochMilli(xmltv!!).toString())

        val xmltvNoSpace = SupplementarySportsClient.parseFlexibleTimestampMillis("20261212170000+0000")
        assertEquals(xmltv, xmltvNoSpace)

        val iso = SupplementarySportsClient.parseFlexibleTimestampMillis("2026-12-13T20:30:00Z")
        assertNotNull(iso)
        assertEquals("2026-12-13T20:30:00Z", Instant.ofEpochMilli(iso!!).toString())

        val dateOnly = SupplementarySportsClient.parseFlexibleTimestampMillis("2026-12-13")
        assertNotNull(dateOnly)
        assertEquals("2026-12-13T00:00:00Z", Instant.ofEpochMilli(dateOnly!!).toString())

        assertNull(SupplementarySportsClient.parseFlexibleTimestampMillis(null))
        assertNull(SupplementarySportsClient.parseFlexibleTimestampMillis("   "))
    }

    @Test
    fun parsesIckxProgramsWithXmltvFields() {
        val json = """
            [
              {
                "program_title": "Live Premier League: Arsenal vs Chelsea",
                "program_desc": "Matchday coverage",
                "program_start": "20261220150000 +0000",
                "program_end": "20261220170000 +0000"
              },
              {
                "title": "College Basketball",
                "start": "2026-12-20T18:00:00Z",
                "end": "2026-12-20T20:00:00Z"
              }
            ]
        """.trimIndent()
        val arr = NetworkModule.json.parseToJsonElement(json) as JsonArray
        val programs = SupplementarySportsClient.parseIckxPrograms("espn2.us", arr)
        assertEquals(2, programs.size)
        assertEquals("espn2.us", programs[0].channelTvgId)
        assertTrue(programs[0].isLiveFlag)
        assertEquals("2026-12-20T15:00:00Z", Instant.ofEpochMilli(programs[0].startEpochMillis).toString())
        assertEquals("2026-12-20T17:00:00Z", Instant.ofEpochMilli(programs[0].endEpochMillis).toString())
        assertEquals("ickx", programs[0].sourcePlaylistId)
    }

    @Test
    fun parsesIckxEventsAndBroadcasts() {
        val json = """
            [
              {
                "id": "ev_101",
                "name": "Arsenal vs Chelsea",
                "sport_name": "soccer",
                "league_name": "Premier League",
                "start_time": "2026-12-20T16:30:00Z",
                "home_team": "Chelsea",
                "away_team": "Arsenal",
                "broadcasts": ["NBC", "Peacock", "Sky Sports"],
                "status": "Scheduled"
              }
            ]
        """.trimIndent()
        val arr = NetworkModule.json.parseToJsonElement(json) as JsonArray
        val games = SupplementarySportsClient.parseIckxEvents(arr)
        assertEquals(1, games.size)
        val g = games.single()
        assertEquals(League.EPL, g.league)
        assertEquals("ICKX", g.sourceProvider)
        assertEquals(listOf("NBC", "Peacock", "Sky Sports"), g.broadcasts)
    }

    @Test
    fun parsesBoxerbookScheduleAndResults() {
        val scheduleJson = """
            {
              "events": [
                {
                  "id": "card_55",
                  "title": "Joshua vs Dubois II",
                  "date": "2026-12-26T21:00:00Z",
                  "venue": "Wembley Stadium",
                  "where_to_watch": ["DAZN", "Sky Sports Box Office"],
                  "bouts": [
                    {
                      "id": "b1",
                      "fighter_a": "Anthony Joshua",
                      "fighter_b": "Daniel Dubois",
                      "fighter_a_record": "28-4",
                      "fighter_b_record": "22-2",
                      "division": "Heavyweight",
                      "rounds": 12,
                      "title_fight": true
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val root = NetworkModule.json.parseToJsonElement(scheduleJson)
        val scheduleGames = SupplementarySportsClient.parseBoxerbookGames(root, isResults = false)
        assertEquals(1, scheduleGames.size)
        val g = scheduleGames.single()
        assertEquals(League.BOXING, g.league)
        assertEquals(GameState.PRE, g.state)
        assertEquals("Boxerbook", g.sourceProvider)
        assertEquals(listOf("DAZN", "Sky Sports Box Office"), g.broadcasts)
        assertEquals(1, g.bouts.size)
        assertEquals("Anthony Joshua", g.bouts.first().redCorner)
        assertEquals("Daniel Dubois", g.bouts.first().blueCorner)
        assertTrue(g.isPpv)

        val resultGames = SupplementarySportsClient.parseBoxerbookGames(root, isResults = true)
        assertEquals(GameState.POST, resultGames.single().state)
    }
}

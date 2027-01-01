package com.apexsports.app.data.repository

import com.apexsports.app.domain.model.GameState
import com.apexsports.app.domain.model.League
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EspnTeamScheduleParserTest {

    @Test
    fun `parses object scores, string scores, logos array, past results and upcoming schedule`() {
        val raw = """
        {
          "team": {
            "id": "7",
            "displayName": "Denver Broncos",
            "recordSummary": "10-5",
            "standingSummary": "2nd in AFC West"
          },
          "events": [
            {
              "id": "evt_past_old",
              "date": "2026-12-14T21:05Z",
              "competitions": [{
                "venue": { "fullName": "Empower Field" },
                "broadcasts": [{ "names": ["CBS"] }],
                "status": { "type": { "state": "post", "shortDetail": "Final" } },
                "competitors": [
                  {
                    "id": "7",
                    "homeAway": "home",
                    "score": { "value": 24.0, "displayValue": "24" },
                    "winner": true,
                    "team": { "id": "7", "abbreviation": "DEN", "displayName": "Denver Broncos", "shortDisplayName": "Broncos", "color": "FB4F14", "logos": [{ "href": "https://cdn.example/den.png" }] }
                  },
                  {
                    "id": "12",
                    "homeAway": "away",
                    "score": { "value": 17.0, "displayValue": "17" },
                    "winner": false,
                    "team": { "id": "12", "abbreviation": "KC", "displayName": "Kansas City Chiefs", "shortDisplayName": "Chiefs", "color": "E31837", "logo": "https://cdn.example/kc.png" }
                  }
                ]
              }]
            },
            {
              "id": "evt_past_new",
              "date": "2026-12-28T01:15Z",
              "competitions": [{
                "status": { "type": { "state": "post", "shortDetail": "Final" } },
                "competitors": [
                  { "id": "7", "homeAway": "away", "score": "14", "team": { "id": "7", "abbreviation": "DEN", "displayName": "Denver Broncos" } },
                  { "id": "24", "homeAway": "home", "score": "20", "team": { "id": "24", "abbreviation": "LAC", "displayName": "Los Angeles Chargers" } }
                ]
              }]
            },
            {
              "id": "evt_up_later",
              "date": "2027-01-10T21:25Z",
              "competitions": [{
                "status": { "type": { "state": "pre", "shortDetail": "Sun 1/10 - 4:25 PM EST" } },
                "competitors": [
                  { "id": "7", "homeAway": "home", "team": { "id": "7", "abbreviation": "DEN", "displayName": "Denver Broncos" } },
                  { "id": "13", "homeAway": "away", "team": { "id": "13", "abbreviation": "LV", "displayName": "Las Vegas Raiders" } }
                ]
              }]
            },
            {
              "id": "evt_up_soon",
              "date": "2027-01-03T18:00Z",
              "competitions": [{
                "geoBroadcasts": [{ "media": { "shortName": "FOX" } }],
                "status": { "type": { "state": "pre", "shortDetail": "Sun 1/3 - 1:00 PM EST" } },
                "competitors": [
                  { "id": "7", "homeAway": "away", "team": { "id": "7", "abbreviation": "DEN", "displayName": "Denver Broncos" } },
                  { "id": "4", "homeAway": "home", "team": { "id": "4", "abbreviation": "CIN", "displayName": "Cincinnati Bengals" } }
                ]
              }]
            }
          ]
        }
        """.trimIndent()

        val root = Json.parseToJsonElement(raw).jsonObject
        val parsed = EspnRepository.parseTeamScheduleJson(root, League.NFL)

        assertEquals("10-5", parsed.recordSummary)
        assertEquals("2nd in AFC West", parsed.standingSummary)
        assertEquals(2, parsed.pastResults.size)
        assertEquals(2, parsed.upcomingGames.size)

        // Past results sorted newest first
        assertEquals("evt_past_new", parsed.pastResults[0].id)
        assertEquals("14", parsed.pastResults[0].awayTeam.score)
        assertEquals("20", parsed.pastResults[0].homeTeam.score)
        assertEquals("evt_past_old", parsed.pastResults[1].id)
        assertEquals("24", parsed.pastResults[1].homeTeam.score)
        assertEquals("17", parsed.pastResults[1].awayTeam.score)
        assertEquals("https://cdn.example/den.png", parsed.pastResults[1].homeTeam.logoUrl)
        assertEquals("CBS", parsed.pastResults[1].broadcasts.first())
        assertTrue(parsed.pastResults[1].homeTeam.isWinner)

        // Upcoming games sorted soonest first
        assertEquals("evt_up_soon", parsed.upcomingGames[0].id)
        assertEquals(GameState.PRE, parsed.upcomingGames[0].state)
        assertEquals("FOX", parsed.upcomingGames[0].broadcasts.first())
        assertEquals("evt_up_later", parsed.upcomingGames[1].id)
    }
}

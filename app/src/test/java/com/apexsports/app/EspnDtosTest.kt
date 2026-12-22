package com.apexsports.app

import com.apexsports.app.core.NetworkModule
import com.apexsports.app.data.remote.EspnScoreboardResponse
import com.apexsports.app.data.remote.asNumberStringOrNull
import com.apexsports.app.data.remote.asScoreString
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class EspnDtosTest {

    @Test
    fun decodesEplScoreboardWithNullOddsElement() {
        // Exact regression payload from the EPL screenshot: "odds":[null]
        val json = """
            {
              "leagues": [
                null,
                {"id": "700", "name": "English Premier League", "abbreviation": "ENG.1"}
              ],
              "events": [
                null,
                {
                  "id": "401662001",
                  "date": "2026-12-20T16:30Z",
                  "name": "Arsenal at Chelsea",
                  "status": {
                    "displayClock": "67'",
                    "period": 2,
                    "type": {
                      "state": "in",
                      "shortDetail": "67'"
                    }
                  },
                  "competitions": [
                    null,
                    {
                      "id": "401662001",
                      "competitors": [
                        null,
                        {
                          "id": "363",
                          "homeAway": "home",
                          "score": "2",
                          "winner": false,
                          "team": {
                            "id": "363",
                            "abbreviation": "CHE",
                            "displayName": "Chelsea",
                            "logos": [null, {"href": "https://a.espncdn.com/che.png"}]
                          },
                          "records": [null, {"type": "total", "summary": "10-3-4"}]
                        },
                        {
                          "id": "359",
                          "homeAway": "away",
                          "score": 1,
                          "team": {
                            "id": "359",
                            "abbreviation": "ARS",
                            "displayName": "Arsenal"
                          },
                          "records": [{"type": "total", "summary": "11-4-2"}]
                        }
                      ],
                      "broadcasts": [
                        null,
                        {"market": "national", "names": [null, "NBC", "Peacock"]}
                      ],
                      "geoBroadcasts": [
                        null,
                        {"media": {"shortName": "USA Net"}}
                      ],
                      "odds": [null],
                      "wasSuspended": false
                    }
                  ],
                  "weather": {
                    "displayValue": "Cloudy",
                    "temperature": 48.5
                  }
                }
              ]
            }
        """.trimIndent()

        val decoded = NetworkModule.json.decodeFromString<EspnScoreboardResponse>(json)
        assertEquals(2, decoded.events.size)
        val event = decoded.events.filterNotNull().single()
        assertEquals("401662001", event.id)
        val comp = event.competitions.filterNotNull().single()
        assertEquals(1, comp.odds.size)
        assertNull(comp.odds.first())

        val competitors = comp.competitors.filterNotNull()
        assertEquals(2, competitors.size)
        assertEquals("2", competitors[0].score.asScoreString())
        assertEquals("1", competitors[1].score.asScoreString())
        assertEquals("48.5", event.weather?.temperature.asNumberStringOrNull())
        assertEquals("2", event.status?.period.asNumberStringOrNull())
    }

    @Test
    fun decodesAthleteCompetitorAndNullArrays() {
        val json = """
            {
              "leagues": null,
              "events": [
                {
                  "id": null,
                  "competitions": [
                    {
                      "competitors": [
                        {
                          "id": "1234",
                          "score": {"displayValue": "6"},
                          "athlete": {
                            "id": "1234",
                            "displayName": "Carlos Alcaraz",
                            "shortName": "C. Alcaraz",
                            "flag": {"href": "https://a.espncdn.com/esp.png"}
                          }
                        }
                      ],
                      "odds": [null, {"details": "EVEN", "overUnder": "21.5"}],
                      "broadcasts": null,
                      "geoBroadcasts": null
                    }
                  ],
                  "weather": {"temperature": "72"}
                }
              ]
            }
        """.trimIndent()

        val decoded = NetworkModule.json.decodeFromString<EspnScoreboardResponse>(json)
        val event = decoded.events.filterNotNull().single()
        val comp = event.competitions.filterNotNull().single()
        val c = comp.competitors.filterNotNull().single()
        assertNotNull(c.athlete)
        assertEquals("Carlos Alcaraz", c.athlete?.displayName)
        assertEquals("6", c.score.asScoreString())
        assertEquals("21.5", comp.odds.filterNotNull().single().overUnder.asNumberStringOrNull())
        assertEquals("72", event.weather?.temperature.asNumberStringOrNull())
    }

    @Test
    fun scoreAndNumberHelpersHandleEdgeCases() {
        assertEquals("0", null.asScoreString())
        assertEquals("0", JsonNull.asScoreString())
        assertEquals("0", JsonPrimitive("").asScoreString())
        assertEquals("0", JsonPrimitive("null").asScoreString())
        assertEquals("3", JsonPrimitive(3).asScoreString())
        assertEquals("14", buildJsonObject { put("value", "14") }.asScoreString())
        assertEquals("21", buildJsonObject { put("displayValue", 21) }.asScoreString())

        assertNull(null.asNumberStringOrNull())
        assertNull(JsonNull.asNumberStringOrNull())
        assertNull(JsonPrimitive(" ").asNumberStringOrNull())
        assertEquals("45.5", JsonPrimitive(45.5).asNumberStringOrNull())
    }
}

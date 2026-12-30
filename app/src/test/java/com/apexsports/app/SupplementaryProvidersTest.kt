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

    @Test
    fun parsesLiveBoxerbookV1ScheduleSchemaWithDisplayOrderAndStartUtc() {
        val liveScheduleJson = """
            {
              "events": [
                {
                  "id": 11954,
                  "date": "2027-01-09",
                  "start_utc": "2027-01-10T03:00Z",
                  "venue": null,
                  "city": "San Juan",
                  "country": "PR",
                  "broadcasts": [
                    { "platform": "BOXING RAISE", "region": "JP", "url": null },
                    { "platform": "DAZN", "region": "worldwide", "url": null },
                    { "platform": "TNT Sports", "region": "US", "url": null },
                    { "platform": "truTV", "region": "US", "url": null }
                  ],
                  "bouts": [
                    {
                      "id": 200001,
                      "date": "2027-01-09",
                      "a": { "name": "Opener One", "record": null },
                      "b": { "name": "Opener Two", "record": null },
                      "display": ["a", "b"],
                      "division": "other",
                      "scheduled_rounds": 4,
                      "title_text": null
                    },
                    {
                      "id": 193262,
                      "date": "2027-01-09",
                      "start_utc": "2027-01-10T03:00Z",
                      "a": { "id": 30057, "name": "Skye Falzon", "record": "5-0-0" },
                      "b": { "id": 12343, "name": "Amanda Serrano", "record": "54-4-1" },
                      "display": ["b", "a"],
                      "division": "w_fea",
                      "scheduled_rounds": 12,
                      "title_text": "WBA and WBO women's featherweight titles",
                      "market": { "favourite": "b", "p_a": 0.0756 }
                    }
                  ]
                },
                {
                  "id": 23879,
                  "date": "2026-12-27",
                  "venue": null,
                  "city": "Lusaka",
                  "country": null,
                  "broadcasts": [],
                  "bouts": [
                    {
                      "id": 210161,
                      "date": "2026-12-27",
                      "a": { "name": "Hassan Tiamiyu", "record": null },
                      "b": { "name": "Jacques Tshikubu Muvuud", "record": null },
                      "display": ["a", "b"],
                      "division": "other",
                      "scheduled_rounds": null,
                      "title_text": null
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val root = NetworkModule.json.parseToJsonElement(liveScheduleJson)
        val games = SupplementarySportsClient.parseBoxerbookGames(root, isResults = false)
        assertEquals(2, games.size)

        // Timed title card: main event promoted over 4R opener, display=["b","a"] puts Amanda Serrano first!
        val serranoCard = games.first { it.id == "boxerbook_11954" }
        assertEquals("Amanda Serrano", serranoCard.homeTeam.displayName)
        assertEquals("Skye Falzon", serranoCard.awayTeam.displayName)
        assertEquals("54-4-1", serranoCard.homeTeam.record)
        assertEquals("5-0-0", serranoCard.awayTeam.record)
        assertEquals("Women's Featherweight", serranoCard.leagueSubtitle)
        assertEquals("2027-01-10T03:00:00Z", Instant.ofEpochMilli(serranoCard.startEpochMillis!!).toString())
        assertEquals(listOf("TNT Sports", "truTV", "DAZN", "BOXING RAISE"), serranoCard.broadcasts)
        assertEquals("Main Event", serranoCard.bouts.first().cardSegment)
        assertTrue(serranoCard.bouts.first().isTitleFight)

        // Date-only card: never creates fake midnight-UTC time or "TBD vs TBD"
        val dateOnlyCard = games.first { it.id == "boxerbook_23879" }
        assertEquals("Hassan Tiamiyu", dateOnlyCard.homeTeam.displayName)
        assertEquals("Jacques Tshikubu Muvuud", dateOnlyCard.awayTeam.displayName)
        assertNull(dateOnlyCard.startEpochMillis)
        assertEquals("2026-12-27", dateOnlyCard.startTimeIso)
        assertTrue(dateOnlyCard.formattedLocalStartTime().contains("Dec 27"))
    }

    @Test
    fun groupsLiveBoxerbookV1FlatResultsByEventId() {
        val resultsJson = """
            {
              "bouts": [
                {
                  "id": 194105,
                  "event_id": 12895,
                  "date": "2026-12-24",
                  "a": { "name": "Cédric Doumbé", "record": "1-0-0" },
                  "b": { "name": "Jake Paul", "record": "12-2-0" },
                  "display": ["b", "a"],
                  "winner": "a",
                  "method": "KO",
                  "round": 6,
                  "time": "2:59",
                  "division": "hea",
                  "title_text": "Title"
                },
                {
                  "id": 194106,
                  "event_id": 12895,
                  "date": "2026-12-24",
                  "a": { "name": "Under One", "record": null },
                  "b": { "name": "Under Two", "record": null },
                  "display": ["a", "b"],
                  "winner": "b",
                  "method": "UD",
                  "round": null,
                  "time": null,
                  "division": "wel",
                  "title_text": null
                }
              ]
            }
        """.trimIndent()

        val root = NetworkModule.json.parseToJsonElement(resultsJson)
        val games = SupplementarySportsClient.parseBoxerbookGames(root, isResults = true)
        assertEquals(1, games.size)
        val g = games.single()
        assertEquals("boxerbook_12895", g.id)
        assertEquals(GameState.POST, g.state)
        assertEquals(2, g.bouts.size)
        assertEquals("Jake Paul", g.homeTeam.displayName)
        assertEquals("Cédric Doumbé", g.awayTeam.displayName)
        assertTrue(g.statusDetail.contains("KO R6 2:59"))
        assertNull(g.startEpochMillis)
    }

    @Test
    fun parsesMinutePrecisionUtcTimestamp() {
        val ms = SupplementarySportsClient.parseFlexibleTimestampMillis("2027-01-10T03:00Z")
        assertNotNull(ms)
        assertEquals("2027-01-10T03:00:00Z", Instant.ofEpochMilli(ms!!).toString())
    }

    @Test
    fun cleansIckxNsStatusAndExtractsAlternateLogosAndSplitDateTime() {
        val json = """
            [
              {
                "id": "ix_77",
                "name": "Charlotte Hornets vs Atlanta Hawks",
                "sport_name": "basketball",
                "league_name": "NBA",
                "date": "2026-12-26",
                "time": "23:00:00Z",
                "status": "NS",
                "awayLogo": "https://cdn.example.com/cha.png",
                "homeLogo": "https://cdn.example.com/atl.png",
                "broadcasts": ["NBA TV"]
              },
              {
                "id": "ix_78",
                "name": "Indiana Pacers vs Utah Jazz",
                "sport_name": "basketball",
                "league_name": "NBA",
                "date": "2026-12-26",
                "status": "NS"
              }
            ]
        """.trimIndent()
        val arr = NetworkModule.json.parseToJsonElement(json) as JsonArray
        val games = SupplementarySportsClient.parseIckxEvents(arr)
        assertEquals(2, games.size)

        val timed = games[0]
        assertEquals("https://cdn.example.com/cha.png", timed.awayTeam.logoUrl)
        assertEquals("https://cdn.example.com/atl.png", timed.homeTeam.logoUrl)
        assertNotNull(timed.startEpochMillis)
        assertEquals("Scheduled", timed.shortDetail)

        val untimed = games[1]
        assertNull(untimed.startEpochMillis)
        assertEquals("TBA", untimed.shortDetail)
        assertEquals("Time TBA", untimed.statusDetail)
    }

    @Test
    fun parsesTheSportsDbEventTeamAndVenueArtwork() {
        assertEquals("123", SupplementarySportsClient.DEFAULT_TSDB_KEY)

        val eventJson = """
            {
              "event": [
                {
                  "strEvent": "Manchester United vs Arsenal",
                  "idVenue": "18332",
                  "strThumb": "https://r2.thesportsdb.com/images/media/event/thumb/match.jpg",
                  "strBanner": "https://r2.thesportsdb.com/images/media/event/banner/match.jpg"
                }
              ]
            }
        """.trimIndent()
        val parsedEvent = SupplementarySportsClient.parseEventArtworkJson(eventJson)
        assertEquals("https://r2.thesportsdb.com/images/media/event/thumb/match.jpg", parsedEvent.imageUrl)
        assertEquals("18332", parsedEvent.venueId)

        val teamJson = """
            {
              "teams": [
                {
                  "strTeam": "Arsenal",
                  "idVenue": "15528",
                  "strFanart1": "https://r2.thesportsdb.com/images/media/team/fanart/ars.jpg",
                  "strBanner": "https://r2.thesportsdb.com/images/media/team/banner/ars.jpg"
                }
              ]
            }
        """.trimIndent()
        val parsedTeam = SupplementarySportsClient.parseTeamArtworkJson(teamJson)
        assertEquals("https://r2.thesportsdb.com/images/media/team/fanart/ars.jpg", parsedTeam.fanartUrl)
        assertEquals("15528", parsedTeam.venueId)

        val venueJson = """
            {
              "venues": [
                {
                  "strVenue": "Emirates Stadium",
                  "strFanart1": "https://r2.thesportsdb.com/images/media/venue/fanart/emirates.jpg",
                  "strThumb": "https://r2.thesportsdb.com/images/media/venue/thumb/emirates.jpg"
                }
              ]
            }
        """.trimIndent()
        assertEquals(
            "https://r2.thesportsdb.com/images/media/venue/fanart/emirates.jpg",
            SupplementarySportsClient.parseVenuePhotoJson(venueJson)
        )
    }
}

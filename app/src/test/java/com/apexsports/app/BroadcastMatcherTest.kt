package com.apexsports.app

import com.apexsports.app.domain.matcher.BroadcastMatcher
import com.apexsports.app.domain.model.Game
import com.apexsports.app.domain.model.GameState
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.domain.model.League
import com.apexsports.app.domain.model.PreferredRegion
import com.apexsports.app.domain.model.TeamInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BroadcastMatcherTest {

    private fun channel(id: String, name: String, group: String = "US Sports"): IptvChannel =
        IptvChannel(
            id = id,
            name = name,
            streamUrl = "http://example.com/live/u/p/$id.ts",
            groupTitle = group
        )

    @Test
    fun `normalize strips region prefixes quality tags and separators`() {
        assertEquals("espn", BroadcastMatcher.normalize("US: | ESPN FHD 60fps"))
        assertEquals("tnt", BroadcastMatcher.normalize("UK - TNT 4K UHD"))
        assertEquals("fox sports 1", BroadcastMatcher.normalize("USA | Fox Sports 1 [HD]"))
        assertEquals("espn", BroadcastMatcher.normalize("USA: ESPN HD"))
        assertEquals("usa network", BroadcastMatcher.normalize("US: USA Network HD"))
        assertEquals("cbs sports network", BroadcastMatcher.normalize("US: CBS Sports Network (HEVC)"))
    }

    @Test
    fun `matches ESPN without falsely selecting ESPN2 or ESPNU`() {
        val channels = listOf(
            channel("1", "US: ESPN2 FHD"),
            channel("2", "US: ESPNU HD"),
            channel("3", "US: ESPN Deportes HD"),
            channel("4", "US: ESPN HD"),
            channel("5", "US: ESPN 4K UHD"),
            channel("6", "US: ESPNEWS HD")
        )

        val matches = BroadcastMatcher.matchChannels(listOf("ESPN"), channels)
        assertEquals("5", matches.first().channel.id)
        assertEquals(2, matches.size)
        assertTrue(matches.any { it.channel.id == "4" })
        assertFalse(matches.any { it.channel.id == "1" })
        assertFalse(matches.any { it.channel.id == "2" })
        assertFalse(matches.any { it.channel.id == "3" })
        assertFalse(matches.any { it.channel.id == "6" })
    }

    @Test
    fun `matches aliases FS1 and CBSSN and USA Net`() {
        val channels = listOf(
            channel("1", "US | Fox Sports 1 HD"),
            channel("2", "US | CBS Sports Network FHD"),
            channel("3", "US: USA Network HD"),
            channel("4", "US: FOX HD"),
            channel("5", "US: CBS HD")
        )

        assertEquals("1", BroadcastMatcher.matchChannels(listOf("FS1"), channels).first().channel.id)
        assertEquals("2", BroadcastMatcher.matchChannels(listOf("CBSSN"), channels).first().channel.id)
        assertEquals("3", BroadcastMatcher.matchChannels(listOf("USA Net"), channels).first().channel.id)
        assertEquals("4", BroadcastMatcher.matchChannels(listOf("FOX"), channels).first().channel.id)
        assertEquals("5", BroadcastMatcher.matchChannels(listOf("CBS"), channels).first().channel.id)
    }

    @Test
    fun `prefers higher quality feed when base network matches equally`() {
        val channels = listOf(
            channel("1", "US: TNT SD"),
            channel("2", "US: TNT HD"),
            channel("3", "US: TNT FHD"),
            channel("4", "US: TNT 4K")
        )

        val matches = BroadcastMatcher.matchChannels(listOf("TNT"), channels)
        assertEquals(listOf("4", "3", "2", "1"), matches.map { it.channel.id })
    }

    @Test
    fun `multiple broadcasts return combined ranked matches`() {
        val channels = listOf(
            channel("1", "US: ABC HD"),
            channel("2", "US: ESPN FHD"),
            channel("3", "US: NBA TV HD")
        )

        val matches = BroadcastMatcher.matchChannels(listOf("ABC", "ESPN"), channels)
        assertEquals(2, matches.size)
        assertEquals("2", matches.first().channel.id) // FHD ranks above HD
    }

    @Test
    fun `indexed matching scales smoothly for 10k channels and 100 games`() {
        val channels = (1..10_000).map { i ->
            val name = when (i % 50) {
                0 -> "US: | ESPN FHD 60fps #$i"
                1 -> "UK - TNT 4K #$i"
                2 -> "USA | Fox Sports 1 HD #$i"
                else -> "INT: General Entertainment Channel $i HD"
            }
            channel(i.toString(), name)
        }
        val start = System.currentTimeMillis()
        val index = BroadcastMatcher.buildIndex(channels)
        repeat(100) {
            val matches = BroadcastMatcher.matchChannelsIndexed(listOf("ESPN", "TNT", "FS1"), index)
            assertTrue(matches.isNotEmpty())
        }
        val elapsedMs = System.currentTimeMillis() - start
        assertTrue("Expected fast indexed matching, took ${elapsedMs}ms", elapsedMs < 5_000L)
    }

    @Test
    fun `prefix stripper handles repeated noise prefixes linearly`() {
        val pathological = "US: | UK - FHD: | HD - 4K: | VIP - ".repeat(40) + "ESPN HD"
        assertEquals("espn", BroadcastMatcher.normalize(pathological))
    }

    @Test
    fun `prefers US regular FOX feed over German FOX and Event Only`() {
        val game = Game(
            id = "g1",
            league = League.NFL,
            state = GameState.PRE,
            statusDetail = "10:00 AM",
            shortDetail = "10:00 AM",
            startTimeIso = null,
            startEpochMillis = null,
            awayTeam = TeamInfo("15", "MIA", "Miami Dolphins", "Dolphins", null, null, null, "0", "1-12", false),
            homeTeam = TeamInfo("9", "GB", "Green Bay Packers", "Packers", null, null, null, "0", "7-6", true),
            broadcasts = listOf("Fox")
        )
        val channels = listOf(
            channel("1", "US: Fox UHD (Event Only)", "US Sports"),
            channel("2", "De: Fox HD", "Germany"),
            channel("3", "US: FOX East", "US Sports"),
            channel("4", "US: FOX News HD", "News")
        )
        val index = BroadcastMatcher.buildIndex(channels)
        val matches = BroadcastMatcher.matchGameIndexed(
            game = game,
            index = index,
            context = BroadcastMatcher.MatchContext(preferredRegion = PreferredRegion.US, preferWestCoast = false)
        )
        assertEquals("3", matches.first().channel.id)
        assertTrue(matches.indexOfFirst { it.channel.id == "1" } < matches.indexOfFirst { it.channel.id == "2" })
        assertFalse(matches.any { it.channel.id == "4" })
    }

    @Test
    fun `matches dedicated team event PPV feeds above generic network`() {
        val game = Game(
            id = "g2",
            league = League.NBA,
            state = GameState.IN,
            statusDetail = "Q3 4:12",
            shortDetail = "Q3 4:12",
            startTimeIso = null,
            startEpochMillis = null,
            awayTeam = TeamInfo("13", "LAL", "Los Angeles Lakers", "Lakers", null, null, null, "80", "20-10", false),
            homeTeam = TeamInfo("2", "BOS", "Boston Celtics", "Celtics", null, null, null, "82", "22-8", true),
            broadcasts = listOf("Peacock")
        )
        val channels = listOf(
            channel("1", "US: ESPN HD", "US Sports"),
            channel("2", "NBA 04 | Lakers @ Celtics FHD", "NBA League Pass")
        )
        val matches = BroadcastMatcher.matchGameIndexed(game, BroadcastMatcher.buildIndex(channels))
        assertEquals("2", matches.first().channel.id)
        assertEquals("Event feed", matches.first().matchReason)
    }

    @Test
    fun `separates US TNT from UK TNT Sports and supports pinning and health`() {
        val nbaGame = Game(
            id = "g3",
            league = League.NBA,
            state = GameState.IN,
            statusDetail = "Q2",
            shortDetail = "Q2",
            startTimeIso = null,
            startEpochMillis = null,
            awayTeam = TeamInfo("1", "NYK", "New York Knicks", "Knicks", null, null, null, "40", null, false),
            homeTeam = TeamInfo("2", "MIA", "Miami Heat", "Heat", null, null, null, "42", null, true),
            broadcasts = listOf("TNT")
        )
        val channels = listOf(
            channel("us_tnt_flaky", "US: TNT 4K", "US Sports"),
            channel("us_tnt_good", "US: TNT HD", "US Sports"),
            channel("uk_tnt", "UK: TNT Sports 1 4K", "UK Sports"),
            channel("pinned", "My Reliable Sports Feed", "Custom")
        )
        val index = BroadcastMatcher.buildIndex(channels)
        val matchesWithHealth = BroadcastMatcher.matchGameIndexed(
            game = nbaGame,
            index = index,
            context = BroadcastMatcher.MatchContext(
                preferredRegion = PreferredRegion.US,
                healthScores = mapOf("us_tnt_flaky" to -20, "us_tnt_good" to 12)
            )
        )
        assertEquals("us_tnt_good", matchesWithHealth.first().channel.id)
        assertFalse(matchesWithHealth.any { it.channel.id == "uk_tnt" })

        val matchesPinned = BroadcastMatcher.matchGameIndexed(
            game = nbaGame,
            index = index,
            context = BroadcastMatcher.MatchContext(
                pinnedByNetwork = mapOf("tnt" to "pinned")
            )
        )
        assertEquals("pinned", matchesPinned.first().channel.id)
        assertTrue(matchesPinned.first().isPinned)
    }

    @Test
    fun `matches fuzzy typo and RSN Bally to FanDuel rebrand`() {
        val channels = listOf(
            channel("1", "US: FanDuel Sports Network West HD", "US Sports"),
            channel("2", "US: Parmount Plus HD", "US Sports")
        )
        val rsnGame = Game(
            id = "g4",
            league = League.MLB,
            state = GameState.PRE,
            statusDetail = "7:00 PM",
            shortDetail = "7:00 PM",
            startTimeIso = null,
            startEpochMillis = null,
            awayTeam = TeamInfo("1", "LAD", "Los Angeles Dodgers", "Dodgers", null, null, null, "0", null, false),
            homeTeam = TeamInfo("2", "SD", "San Diego Padres", "Padres", null, null, null, "0", null, true),
            broadcasts = listOf("Bally Sports")
        )
        assertEquals("1", BroadcastMatcher.matchGameIndexed(rsnGame, BroadcastMatcher.buildIndex(channels)).first().channel.id)

        val typoGame = rsnGame.copy(id = "g5", league = League.UCL, broadcasts = listOf("Paramount+"))
        assertEquals("2", BroadcastMatcher.matchGameIndexed(typoGame, BroadcastMatcher.buildIndex(channels)).first().channel.id)
    }

    @Test
    fun `matches boxing card by fighter names undercard bout and DAZN broadcaster`() {
        val boxingCard = Game(
            id = "boxerbook_11954",
            league = League.BOXING,
            state = GameState.PRE,
            statusDetail = "Scheduled",
            shortDetail = "Scheduled",
            startTimeIso = "2027-01-10T03:00Z",
            startEpochMillis = null,
            awayTeam = TeamInfo("skye falzon", "FAL", "Skye Falzon", "Skye Falzon", null, null, null, "0", "5-0-0", false),
            homeTeam = TeamInfo("amanda serrano", "SER", "Amanda Serrano", "Amanda Serrano", null, null, null, "0", "54-4-1", true),
            broadcasts = listOf("TNT Sports", "truTV", "DAZN"),
            sourceProvider = "Boxerbook",
            eventTitle = "Amanda Serrano vs Skye Falzon",
            bouts = listOf(
                com.apexsports.app.domain.model.BoutInfo("1", "Amanda Serrano", "Skye Falzon", isTitleFight = true, cardSegment = "Main Event"),
                com.apexsports.app.domain.model.BoutInfo("2", "Oscar Collazo", "Joey Canoy", cardSegment = "Main Card")
            )
        )
        val channels = listOf(
            channel("ppv_main", "PPV 01: Amanda Serrano vs Skye Falzon FHD", "Boxing PPV"),
            channel("ppv_under", "Boxing 02: Collazo vs Canoy HD", "Boxing"),
            channel("dazn_ch", "US: DAZN 1 HD", "Sports")
        )
        val matches = BroadcastMatcher.matchGameIndexed(boxingCard, BroadcastMatcher.buildIndex(channels))
        assertEquals("ppv_main", matches.first().channel.id)
        assertTrue(matches.any { it.channel.id == "ppv_under" && it.matchReason == "Undercard feed" })
        assertTrue(matches.any { it.channel.id == "dazn_ch" })
    }
}

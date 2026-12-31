package com.apexsports.app.core

import com.apexsports.app.domain.model.IptvChannel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlaybackFailoverRankingTest {
    private fun channel(id: String, lang: String = "unknown") =
        IptvChannel(id = id, name = id, streamUrl = "https://example.invalid/$id", language = lang)

    @Test fun reliableCandidateBeatsPreviouslyFailedEnglishStream() {
        val channels = listOf(channel("bad", "en"), channel("good", "es"), channel("unknown"))
        assertEquals("good", chooseReliableFailoverChannel(channels, emptySet(),
            mapOf("bad" to -25, "good" to 10, "unknown" to 0))?.id)
    }

    @Test fun englishThenSpanishThenOtherBreakHealthTies() {
        val channels = listOf(channel("other"), channel("es", "es"), channel("en", "en"))
        assertEquals("en", chooseReliableFailoverChannel(channels, emptySet(), emptyMap())?.id)
        assertEquals("es", chooseReliableFailoverChannel(channels, setOf("en"), emptyMap())?.id)
    }

    @Test fun triedCandidatesAreNeverSelectedAgain() {
        val channels = listOf(channel("one"), channel("two"))
        assertEquals("two", chooseReliableFailoverChannel(channels, setOf("one"), emptyMap())?.id)
        assertNull(chooseReliableFailoverChannel(channels, setOf("one", "two"), emptyMap()))
    }

    @Test fun equalScoresPreserveMatchingOrder() {
        val channels = listOf(channel("first"), channel("second"))
        assertEquals("first", chooseReliableFailoverChannel(channels, emptySet(), emptyMap())?.id)
    }
}

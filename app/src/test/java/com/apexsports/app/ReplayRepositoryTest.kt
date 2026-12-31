package com.apexsports.app

import com.apexsports.app.data.repository.ReplayRepository
import com.apexsports.app.domain.model.IptvSourceType
import com.apexsports.app.domain.model.PlaylistProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ReplayRepositoryTest {

    @Test
    fun normalizeText_handlesAsciiWhitespacePlusAndUnicode() {
        assertEquals("", ReplayRepository.normalizeText("   "))
        assertEquals("lakers vs celtics", ReplayRepository.normalizeText("  Lakers   vs.  Celtics! "))
        assertEquals("espn plus hd", ReplayRepository.normalizeText("ESPN+ HD"))
        assertEquals("a plus b", ReplayRepository.normalizeText("A+B"))
        assertEquals("atletico madrid vs barca", ReplayRepository.normalizeText("Atlético Madrid vs. Barça"))
        assertEquals("cedric doumbe vs jake paul", ReplayRepository.normalizeText("Cédric Doumbé vs Jake Paul"))
    }

    @Test
    fun buildPlaylistFingerprint_isStableAndSensitiveToSyncChanges() {
        val p1 = PlaylistProfile(
            id = "b",
            name = "Playlist B",
            sourceType = IptvSourceType.XTREAM,
            displayTitle = "B",
            isEnabled = true,
            channelCount = 1000,
            lastSyncedEpochMillis = 100L,
            lastEpgSyncedEpochMillis = 200L
        )
        val p2 = PlaylistProfile(
            id = "a",
            name = "Playlist A",
            sourceType = IptvSourceType.M3U_URL,
            displayTitle = "A",
            isEnabled = true,
            channelCount = 500,
            lastSyncedEpochMillis = 300L,
            lastEpgSyncedEpochMillis = 400L
        )
        val disabled = PlaylistProfile(
            id = "c",
            name = "Disabled",
            sourceType = IptvSourceType.M3U_URL,
            displayTitle = "C",
            isEnabled = false,
            channelCount = 9999,
            lastSyncedEpochMillis = 500L
        )

        assertEquals("none", ReplayRepository.buildPlaylistFingerprint(emptyList()))
        assertEquals("none", ReplayRepository.buildPlaylistFingerprint(listOf(disabled)))

        val fp1 = ReplayRepository.buildPlaylistFingerprint(listOf(p1, p2))
        val fp2 = ReplayRepository.buildPlaylistFingerprint(listOf(p2, p1, disabled))
        assertEquals(fp1, fp2)

        val fpEpgChanged = ReplayRepository.buildPlaylistFingerprint(listOf(p1.copy(lastEpgSyncedEpochMillis = 201L), p2))
        assertNotEquals(fp1, fpEpgChanged)

        val fpCountChanged = ReplayRepository.buildPlaylistFingerprint(listOf(p1.copy(channelCount = 1001), p2))
        assertNotEquals(fp1, fpCountChanged)
    }
}

package com.apexsports.app

import com.apexsports.app.core.QrCodeEncoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QrCodeEncoderTest {

    @Test
    fun encodesSetupUrlWithValidFinderAndTimingPatterns() {
        val url = "http://10.0.0.46:8765/setup"
        val m = QrCodeEncoder.encode(url)
        val n = m.size
        // Version 2 (25x25) or Version 3 (29x29)
        assertTrue("Unexpected QR size $n", n in listOf(21, 25, 29, 33, 37))

        // Verify top-left finder outer border is dark and separator is light
        for (i in 0..6) {
            assertTrue(m[0][i])
            assertTrue(m[6][i])
            assertTrue(m[i][0])
            assertTrue(m[i][6])
            assertFalse(m[7][i])
            assertFalse(m[i][7])
        }
        // Center 3x3 of top-left finder
        for (y in 2..4) for (x in 2..4) assertTrue(m[y][x])

        // Timing pattern alternating along row 6
        for (x in 8 until n - 8) {
            assertEquals(x % 2 == 0, m[6][x])
        }

        // Always-dark module at (8, n-8)
        assertTrue(m[n - 8][8])
    }

    @Test
    fun encodesWatchRemoteUrlCleanly() {
        val m = QrCodeEncoder.encode("http://192.168.1.142:8765/watch")
        assertTrue(m.size >= 25)
    }
}

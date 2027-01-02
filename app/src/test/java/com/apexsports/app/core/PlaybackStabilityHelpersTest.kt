package com.apexsports.app.core

import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import com.apexsports.app.domain.model.BufferProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackStabilityHelpersTest {

    @Test
    fun resolveStreamMimeType_usesPathExtensionAndIgnoresHostSubstrings() {
        assertEquals(MimeTypes.APPLICATION_M3U8, resolveStreamMimeType("https://edge.example.com/live/u/p/123.m3u8?token=abc"))
        assertEquals(MimeTypes.VIDEO_MP2T, resolveStreamMimeType("https://edge.example.com/live/u/p/123.ts#frag"))
        assertEquals(MimeTypes.APPLICATION_MPD, resolveStreamMimeType("https://edge.example.com/dash/manifest.mpd?v=1"))
        // Hostname containing ".ts" or path containing ".m3u8" in query token must not misclassify.
        assertNull(resolveStreamMimeType("https://sports.ts.example/live/stream?token=foo.m3u8"))
        assertNull(resolveStreamMimeType("https://cats.net/live/12345"))
    }

    @Test
    fun resolveStreamMimeType_readsExplicitQueryHintsOnly() {
        assertEquals(MimeTypes.APPLICATION_M3U8, resolveStreamMimeType("https://iptv.example/get?username=a&output=m3u8"))
        assertEquals(MimeTypes.VIDEO_MP2T, resolveStreamMimeType("https://iptv.example/get?type=mpegts&token=x"))
        assertEquals(MimeTypes.APPLICATION_MPD, resolveStreamMimeType("https://iptv.example/get?format=dash"))
        assertNull(resolveStreamMimeType("https://iptv.example/get?my_output=ts&output=ts2"))
    }

    @Test
    fun nonRetryableHttpStatuses_matchPermanentAuthAndMissingErrors() {
        assertTrue(isNonRetryableHttpStatus(401))
        assertTrue(isNonRetryableHttpStatus(403))
        assertTrue(isNonRetryableHttpStatus(404))
        assertTrue(isNonRetryableHttpStatus(410))
        assertFalse(isNonRetryableHttpStatus(429))
        assertFalse(isNonRetryableHttpStatus(500))
        assertFalse(isNonRetryableHttpStatus(503))
    }

    @Test
    fun bufferTargetBytesFor_capsTvProfilesAndLeavesMobileUnset() {
        assertEquals(8 * 1024 * 1024, bufferTargetBytesFor(BufferProfile.LIGHT, isTv = true))
        assertEquals(12 * 1024 * 1024, bufferTargetBytesFor(BufferProfile.BALANCED, isTv = true))
        assertEquals(18 * 1024 * 1024, bufferTargetBytesFor(BufferProfile.DEEP, isTv = true))
        assertEquals(C.LENGTH_UNSET, bufferTargetBytesFor(BufferProfile.BALANCED, isTv = false))
    }
}

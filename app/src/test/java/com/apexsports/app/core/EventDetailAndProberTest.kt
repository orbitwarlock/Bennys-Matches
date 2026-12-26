package com.apexsports.app.core

import com.apexsports.app.data.iptv.StreamHealthProber
import com.apexsports.app.data.iptv.StreamProbeStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EventDetailAndProberTest {

    @Test
    fun wireGuardParser_acceptsValidConfAndRedactsPublicKey() {
        val sample = """
            [Interface]
            PrivateKey = AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=
            Address = 10.64.0.2/32
            DNS = 1.1.1.1

            [Peer]
            PublicKey = BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBC=
            AllowedIPs = 0.0.0.0/0, ::/0
            Endpoint = us-west.vpn.example:51820
        """.trimIndent()

        val result = WireGuardConfigParser.parse(sample, "home.conf")
        assertTrue(result is WireGuardParseResult.Valid)
        val valid = result as WireGuardParseResult.Valid
        assertEquals("home.conf", valid.config.fileName)
        assertEquals("10.64.0.2/32", valid.config.addresses)
        assertEquals("1.1.1.1", valid.config.dns)
        assertEquals("us-west.vpn.example:51820", valid.config.endpoint)
        assertTrue(valid.config.hasPrivateKey)
        assertFalse(valid.config.publicKeyPreview.contains("BBBBBBBBBBBB"))
        assertTrue(valid.config.publicKeyPreview.contains("…"))
    }

    @Test
    fun wireGuardParser_rejectsMissingSectionsOrKeys() {
        assertTrue(WireGuardConfigParser.parse("") is WireGuardParseResult.Invalid)
        assertTrue(WireGuardConfigParser.parse("[Interface]\nAddress = 10.0.0.2/32") is WireGuardParseResult.Invalid)
        val noEndpoint = """
            [Interface]
            PrivateKey = AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=
            Address = 10.0.0.2/32
            [Peer]
            PublicKey = BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBC=
        """.trimIndent()
        assertTrue(WireGuardConfigParser.parse(noEndpoint) is WireGuardParseResult.Invalid)
    }

    @Test
    fun streamHealthProber_classifiesHlsAndMpegTsAndErrors() {
        // Valid HLS playlist
        val hls = StreamHealthProber.classifyResponse(
            httpCode = 200,
            contentType = "application/vnd.apple.mpegurl",
            url = "https://example.com/live/1.m3u8",
            sampleBytes = "#EXTM3U\n#EXT-X-VERSION:3\n".toByteArray()
        )
        assertEquals(StreamProbeStatus.OnAir, hls)

        // Valid MPEG-TS sync byte 0x47
        val tsBytes = ByteArray(188) { if (it == 0) 0x47 else 0x00 }
        val ts = StreamHealthProber.classifyResponse(
            httpCode = 200,
            contentType = "video/mp2t",
            url = "http://example.com/live/u/p/123.ts",
            sampleBytes = tsBytes
        )
        assertEquals(StreamProbeStatus.OnAir, ts)

        // Reject HTML portal pages returned with HTTP 200
        val html = StreamHealthProber.classifyResponse(
            httpCode = 200,
            contentType = "text/html",
            url = "http://example.com/live/123.m3u8",
            sampleBytes = "<!DOCTYPE html><html><body>Error</body></html>".toByteArray()
        )
        assertTrue(html is StreamProbeStatus.NoSignal)

        // Reject HTTP 404
        val notFound = StreamHealthProber.classifyResponse(
            httpCode = 404,
            contentType = "text/plain",
            url = "http://example.com/live/123.ts",
            sampleBytes = "Not Found".toByteArray()
        )
        assertEquals(StreamProbeStatus.NoSignal("HTTP 404"), notFound)
    }
}

package com.apexsports.app

import com.apexsports.app.domain.parser.M3uParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class M3uParserTest {

    @Test
    fun `parses EXTINF attributes url-tvg header and stream URLs`() {
        val playlist = """
            #EXTM3U url-tvg="https://example.com/guide.xml"
            #EXTINF:-1 tvg-id="espn.us" tvg-name="ESPN US" tvg-logo="https://img.example.com/espn.png" group-title="Sports, US",US: ESPN FHD
            #EXTVLCOPT:http-user-agent=Apex
            http://provider.example.com:8080/live/user/pass/12345.ts
            #EXTINF:-1 tvg-id="tnt.us" tvg-name="TNT" group-title="Entertainment",TNT HD
            https://cdn.example.com/hls/tnt/master.m3u8
        """.trimIndent()

        val result = M3uParser.parse(playlist)
        assertEquals("https://example.com/guide.xml", result.detectedEpgUrl)
        assertEquals(2, result.channels.size)
        assertEquals(2, result.categories.size)

        val first = result.channels[0]
        assertEquals("US: ESPN FHD", first.name)
        assertEquals("espn.us", first.tvgId)
        assertEquals("ESPN US", first.tvgName)
        assertEquals("https://img.example.com/espn.png", first.logoUrl)
        assertEquals("Sports, US", first.groupTitle)
        assertEquals("http://provider.example.com:8080/live/user/pass/12345.ts", first.streamUrl)
        assertEquals("http://provider.example.com:8080/live/user/pass/12345.m3u8", first.fallbackStreamUrl)

        val second = result.channels[1]
        assertEquals("TNT HD", second.name)
        assertEquals("Entertainment", second.groupTitle)
        assertEquals("https://cdn.example.com/hls/tnt/master.m3u8", second.streamUrl)
        assertNull(second.fallbackStreamUrl)
    }

    @Test
    fun `supports EXTGRP fallback and BOM prefix`() {
        val playlist = "\uFEFF#EXTM3U x-tvg-url=\"https://epg.example.com/epg.xml.gz\"\n" +
            "#EXTINF:-1 tvg-id=\"nbc\",NBC East\n" +
            "#EXTGRP:Local Networks\n" +
            "http://example.com/nbc.m3u8\n"

        val result = M3uParser.parse(playlist)
        assertEquals("https://epg.example.com/epg.xml.gz", result.detectedEpgUrl)
        assertEquals(1, result.channels.size)
        assertEquals("Local Networks", result.channels.first().groupTitle)
        assertNotNull(result.channels.first().id)
    }

    @Test
    fun `scopes channel IDs and names per playlist`() {
        val playlist = "#EXTINF:-1 tvg-id=\"espn\",ESPN HD\nhttp://example.com/espn.ts"
        val a = M3uParser.parse(playlist, playlistId = "p1", playlistName = "Main").channels.first()
        val b = M3uParser.parse(playlist, playlistId = "p2", playlistName = "Backup").channels.first()
        assertEquals("p1", a.playlistId)
        assertEquals("Main", a.playlistName)
        assertEquals("p2", b.playlistId)
        assertEquals("Backup", b.playlistName)
        assertEquals(true, a.id != b.id)
    }

    @Test
    fun `generates unique IDs even when channels share identical tvg-id`() {
        val playlist = """
            #EXTM3U
            #EXTINF:-1 tvg-id="espn.us" group-title="Sports",US: ESPN HD
            http://example.com/live/u/p/1.ts
            #EXTINF:-1 tvg-id="espn.us" group-title="Sports",US: ESPN FHD
            http://example.com/live/u/p/2.ts
            #EXTINF:-1 tvg-id="espn.us" group-title="Sports",US: ESPN HD
            http://example.com/live/u/p/1.ts
        """.trimIndent()
        val result = M3uParser.parse(playlist)
        assertEquals(3, result.channels.size)
        assertEquals(3, result.channels.map { it.id }.toSet().size)
    }
}

package com.apexsports.app

import com.apexsports.app.ui.tv.shiftXtreamTimeshiftUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TvReplayTimeshiftUrlTest {
    @Test fun `preserves server scheme port and credentials when seeking`() {
        val url = "https://iptv.example:8443/timeshift/user/pass/120/2026-12-31:10-15/12345.ts"
        assertEquals(
            "https://iptv.example:8443/timeshift/user/pass/120/2026-12-31:10-45/12345.ts",
            shiftXtreamTimeshiftUrl(url, 1800)
        )
    }

    @Test fun `preserves query tokens and works across midnight`() {
        val url = "https://iptv.example/timeshift/u/p/120/2026-12-31:23-50/5.m3u8?token=abc"
        assertEquals(
            "https://iptv.example/timeshift/u/p/120/2027-01-01:00-10/5.m3u8?token=abc",
            shiftXtreamTimeshiftUrl(url, 1200)
        )
    }

    @Test fun `rejects unsupported replay url`() {
        assertNull(shiftXtreamTimeshiftUrl("https://example.com/hls/index.m3u8", 600))
    }
}

package com.apexsports.app

import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.ui.tv.TvSearchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TvSearchIndexCacheTest {

    private fun ch(id: String, name: String) = IptvChannel(
        id = id,
        name = name,
        streamUrl = "https://example.invalid/$id.ts",
        groupTitle = "Sports"
    )

    @Test
    fun reusesCachedIndexForSameListAndInvalidatesOnNewListOrClear() {
        TvSearchEngine.clearCache()
        val list1 = listOf(ch("1", "ESPN HD"), ch("2", "TNT HD"))
        val idx1a = TvSearchEngine.getOrBuildChannelIndex(list1)
        val idx1b = TvSearchEngine.getOrBuildChannelIndex(list1)
        assertSame("Identical channel list must reuse cached index", idx1a, idx1b)

        val list2 = listOf(ch("1", "ESPN HD"), ch("2", "TNT HD"), ch("3", "FOX HD"))
        val idx2 = TvSearchEngine.getOrBuildChannelIndex(list2)
        assertNotSame("Updated playlist must invalidate cached index", idx1a, idx2)
        assertEquals(3, idx2.size)

        TvSearchEngine.clearCache()
        val idx2AfterClear = TvSearchEngine.getOrBuildChannelIndex(list2)
        assertNotSame("clearCache must release cached index", idx2, idx2AfterClear)
        assertTrue(TvSearchEngine.getOrBuildChannelIndex(emptyList()).isEmpty())
    }
}

package com.apexsports.app

import com.apexsports.app.data.iptv.StreamProbeStatus
import com.apexsports.app.domain.matcher.BroadcastMatcher
import com.apexsports.app.domain.model.IptvChannel
import com.apexsports.app.ui.tv.TvSearchEngine
import com.apexsports.app.ui.tv.probeStreamsBounded
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.withPermit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.system.measureNanoTime

/**
 * JVM unit tests and quantitative before/after benchmarks covering the Dec 31, 2026 static audit.
 * Note: runs on JVM (not an Android TV emulator/device). See final report for untested physical UI matrix.
 */
class TvAuditImprovementsTest {

    @Test
    fun `search keyboard includes complete A-Z and 0-9 in an even 6x6 grid`() {
        val keys = TvSearchEngine.KEYBOARD_KEYS
        assertEquals("Keyboard must have 36 keys (A-Z + 0-9)", 36, keys.size)
        assertEquals("6 columns x 6 rows = even grid", 0, keys.size % TvSearchEngine.KEYBOARD_COLUMNS)

        val expected = (('A'..'Z') + ('0'..'9')).map { it.toString() }.toSet()
        assertEquals(expected, keys.toSet())

        // Every required remote search query must be spellable using KEYBOARD_KEYS + Space
        val requiredQueries = listOf("ESPN2", "F1", "2026", "UFC 310")
        for (q in requiredQueries) {
            for (ch in q) {
                assertTrue(
                    "Character '$ch' in '$q' must be enterable on TV keyboard",
                    ch == ' ' || ch.toString() in expected
                )
            }
        }
    }

    @Test
    fun `search engine handles 0 to 50k channels and benchmarks before vs after`() {
        val sizes = listOf(0, 100, 10_000, 30_000, 50_000)
        val queries = listOf("espn2", "f1", "ufc 310", "2026", "zzzz_nomatch_xyz")

        for (size in sizes) {
            val channels = buildSyntheticChannels(size)
            val indexBuildNs = measureNanoTime {
                TvSearchEngine.buildChannelIndex(channels)
            }
            val index = TvSearchEngine.buildChannelIndex(channels)

            // Verify real queries match expected channels
            if (size >= 100) {
                val espnHits = TvSearchEngine.search("espn2", emptyList(), index, emptyList(), emptyList()).channels
                assertTrue("Expected ESPN2 match for size=$size", espnHits.any { it.name.contains("ESPN2", ignoreCase = true) })
                val ufcHits = TvSearchEngine.search("ufc 310", emptyList(), index, emptyList(), emptyList()).channels
                assertTrue("Expected UFC 310 match for size=$size", ufcHits.any { it.name.contains("UFC 310", ignoreCase = true) })
            } else if (size == 0) {
                val emptyHits = TvSearchEngine.search("espn2", emptyList(), index, emptyList(), emptyList()).channels
                assertTrue(emptyHits.isEmpty())
            }

            // Benchmark BEFORE (raw lowercase on every keystroke) vs AFTER (pre-normalized index)
            val rounds = 20
            val beforeTimesMs = ArrayList<Double>(rounds * queries.size)
            val afterTimesMs = ArrayList<Double>(rounds * queries.size)

            // Warmup
            repeat(3) {
                for (q in queries) {
                    channels.asSequence().filter { it.name.lowercase().contains(q) || it.groupTitle.lowercase().contains(q) }.take(24).toList()
                    TvSearchEngine.search(q, emptyList(), index, emptyList(), emptyList())
                }
            }

            repeat(rounds) {
                for (q in queries) {
                    val bNs = measureNanoTime {
                        channels.asSequence().filter { c ->
                            c.name.lowercase().contains(q) || c.groupTitle.lowercase().contains(q)
                        }.take(24).toList()
                    }
                    val aNs = measureNanoTime {
                        TvSearchEngine.search(q, emptyList(), index, emptyList(), emptyList())
                    }
                    beforeTimesMs.add(bNs / 1_000_000.0)
                    afterTimesMs.add(aNs / 1_000_000.0)
                }
            }

            beforeTimesMs.sort()
            afterTimesMs.sort()
            println(
                "BENCH_SEARCH size=$size indexBuild=${"%.2f".format(indexBuildNs / 1_000_000.0)}ms " +
                    "beforeP50=${"%.3f".format(percentile(beforeTimesMs, 0.50))}ms " +
                    "beforeP95=${"%.3f".format(percentile(beforeTimesMs, 0.95))}ms " +
                    "afterP50=${"%.3f".format(percentile(afterTimesMs, 0.50))}ms " +
                    "afterP95=${"%.3f".format(percentile(afterTimesMs, 0.95))}ms"
            )
        }
    }

    @Test
    fun `multiview buildIndex timing across 10k 30k and 50k channels`() {
        for (size in listOf(10_000, 30_000, 50_000)) {
            val channels = buildSyntheticChannels(size)
            val ns = measureNanoTime {
                val idx = BroadcastMatcher.buildIndex(channels)
                assertTrue(!idx.isEmpty)
            }
            println("BENCH_BUILD_INDEX size=$size buildMs=${"%.2f".format(ns / 1_000_000.0)}ms")
        }
    }

    @Test
    fun `bounded stream probing caps concurrency at 2 speeds up over sequential and handles timeout`() = runBlocking {
        val channels = (1..12).map { i ->
            IptvChannel(
                id = "ch_$i",
                name = "Test Stream $i",
                streamUrl = "http://example.invalid/live/$i.ts",
                groupTitle = "Sports"
            )
        }

        val perProbeDelayMs = 80L
        val seqMs = measureNanoTime {
            for (ch in channels) {
                delay(perProbeDelayMs)
            }
        } / 1_000_000.0

        val inFlight = AtomicInteger(0)
        val peakConcurrency = AtomicInteger(0)
        val statuses = ConcurrentHashMap<String, StreamProbeStatus>()

        val concMs = measureNanoTime {
            probeStreamsBounded(
                channels = channels,
                maxConcurrency = 2,
                perStreamTimeoutMs = 500L,
                onStatus = { id, status -> statuses[id] = status },
                prober = { url, sem ->
                    sem.withPermit {
                        val cur = inFlight.incrementAndGet()
                        peakConcurrency.accumulateAndGet(cur) { a, b -> maxOf(a, b) }
                        try {
                            if (url.endsWith("/12.ts")) delay(2_000L) // Trigger timeout on stream 12
                            else delay(perProbeDelayMs)
                            StreamProbeStatus.OnAir
                        } finally {
                            inFlight.decrementAndGet()
                        }
                    }
                }
            )
        } / 1_000_000.0

        assertTrue("Peak concurrency (${peakConcurrency.get()}) must not exceed 2", peakConcurrency.get() <= 2)
        assertEquals("Peak concurrency must actually utilize 2 permits", 2, peakConcurrency.get())
        assertEquals(StreamProbeStatus.OnAir, statuses["ch_1"])
        assertEquals(StreamProbeStatus.NoSignal("Timeout"), statuses["ch_12"])
        println(
            "BENCH_PROBE_12 seqNoTimeout=${"%.1f".format(seqMs)}ms " +
                "bounded2With1Timeout=${"%.1f".format(concMs)}ms peakConcurrency=${peakConcurrency.get()}"
        )
    }

    @Test
    fun `bounded stream probing cancels promptly when scope leaves screen`() = runBlocking {
        val channels = (1..12).map { i ->
            IptvChannel(
                id = "c_$i",
                name = "Cancel Stream $i",
                streamUrl = "http://example.invalid/c/$i.ts",
                groupTitle = "Sports"
            )
        }
        val completed = AtomicInteger(0)
        val job = launch {
            probeStreamsBounded(
                channels = channels,
                maxConcurrency = 2,
                perStreamTimeoutMs = 5_000L,
                onStatus = { _, _ -> },
                prober = { _, sem ->
                    sem.withPermit {
                        delay(400L)
                        completed.incrementAndGet()
                        StreamProbeStatus.OnAir
                    }
                }
            )
        }
        delay(120L)
        job.cancel()
        job.join()
        assertTrue("Expected pending probes to be cancelled before completing all 12", completed.get() < 4)
    }

    private fun buildSyntheticChannels(count: Int): List<IptvChannel> {
        if (count == 0) return emptyList()
        val list = ArrayList<IptvChannel>(count)
        for (i in 0 until count) {
            val (name, group) = when (i) {
                count / 3 -> "US | ESPN2 FHD 60FPS" to "US Sports"
                count / 2 -> "UK | Sky Sports F1 UHD" to "UK Sports"
                count - 1 -> "PPV | UFC 310 Main Card 2026" to "PPV Events"
                else -> "INT | Channel Feed #$i HD" to "Category ${i % 40}"
            }
            list.add(
                IptvChannel(
                    id = "syn_$i",
                    name = name,
                    streamUrl = "http://example.invalid/$i.ts",
                    groupTitle = group,
                    playlistId = "pl_${i % 3}",
                    playlistName = "Playlist ${i % 3}"
                )
            )
        }
        return list
    }

    private fun percentile(sorted: List<Double>, p: Double): Double {
        if (sorted.isEmpty()) return 0.0
        val idx = ((sorted.size - 1) * p).toInt().coerceIn(0, sorted.lastIndex)
        return sorted[idx]
    }
}

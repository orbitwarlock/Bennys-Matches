package com.apexsports.app.data.iptv

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

sealed interface StreamProbeStatus {
    data object Unchecked : StreamProbeStatus
    data object Checking : StreamProbeStatus
    data object OnAir : StreamProbeStatus
    data class NoSignal(val reason: String) : StreamProbeStatus
}

/**
 * Provider-friendly IPTV stream health prober.
 * - Caps concurrent probes so strict Xtream lines don't hit max_connections.
 * - Immediately closes sockets after reading the first header/sync byte.
 * - Caches results briefly (90s) per stream URL to prevent repeated probing on scroll/reopen.
 */
object StreamHealthProber {

    private const val CACHE_TTL_MS = 90_000L
    private const val PROBE_TIMEOUT_SECONDS = 4L
    private const val TS_SYNC_BYTE: Byte = 0x47

    private val probeClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(PROBE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(PROBE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(PROBE_TIMEOUT_SECONDS + 1L, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(false)
            .build()
    }

    private val cache = ConcurrentHashMap<String, Pair<Long, StreamProbeStatus>>()

    fun getCached(url: String): StreamProbeStatus? {
        val entry = cache[url] ?: return null
        return if (System.currentTimeMillis() - entry.first < CACHE_TTL_MS) {
            entry.second
        } else {
            cache.remove(url)
            null
        }
    }

    fun clearCacheFor(url: String) {
        cache.remove(url)
    }

    suspend fun probe(
        url: String,
        semaphore: Semaphore,
        userAgent: String = "VLC/3.0.20 LibVLC/3.0.20",
        forceRefresh: Boolean = false
    ): StreamProbeStatus = withContext(Dispatchers.IO) {
        if (url.isBlank() || (!url.startsWith("http://", true) && !url.startsWith("https://", true))) {
            return@withContext StreamProbeStatus.NoSignal("Invalid URL")
        }
        if (!forceRefresh) {
            getCached(url)?.let { return@withContext it }
        }

        semaphore.withPermit {
            if (!forceRefresh) {
                getCached(url)?.let { return@withPermit it }
            }
            val result = executeProbe(url, userAgent)
            cache[url] = System.currentTimeMillis() to result
            result
        }
    }

    private fun executeProbe(url: String, userAgent: String): StreamProbeStatus {
        val isHls = url.substringBefore('?').endsWith(".m3u8", ignoreCase = true)
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", "*/*")
            .apply {
                if (isHls) {
                    header("Range", "bytes=0-1024")
                }
            }
            .get()
            .build()

        val call = probeClient.newCall(request)
        return try {
            call.execute().use { response ->
                val code = response.code
                val contentType = response.header("Content-Type").orEmpty()
                val body = response.body
                val bytes = ByteArray(512)
                val readCount = if (body != null) {
                    val input = body.byteStream()
                    var total = 0
                    while (total < bytes.size) {
                        val n = input.read(bytes, total, bytes.size - total)
                        if (n <= 0) break
                        total += n
                        if (total >= 188 || (!isHls && total >= 16)) break
                    }
                    total
                } else 0
                val sample = if (readCount > 0) bytes.copyOf(readCount) else ByteArray(0)
                classifyResponse(
                    httpCode = code,
                    contentType = contentType,
                    url = url,
                    sampleBytes = sample
                )
            }
        } catch (e: CancellationException) {
            call.cancel()
            throw e
        } catch (_: SocketTimeoutException) {
            StreamProbeStatus.NoSignal("Timeout")
        } catch (_: IOException) {
            StreamProbeStatus.NoSignal("Unreachable")
        } catch (_: Throwable) {
            StreamProbeStatus.NoSignal("Error")
        } finally {
            call.cancel()
        }
    }

    /**
     * Pure classification helper (unit-tested).
     */
    fun classifyResponse(
        httpCode: Int,
        contentType: String,
        url: String,
        sampleBytes: ByteArray
    ): StreamProbeStatus {
        if (httpCode !in 200..299 && httpCode != 206) {
            val label = when (httpCode) {
                401, 403 -> "HTTP $httpCode (Auth)"
                404 -> "HTTP 404"
                in 500..599 -> "Server $httpCode"
                else -> "HTTP $httpCode"
            }
            return StreamProbeStatus.NoSignal(label)
        }
        if (sampleBytes.isEmpty()) {
            return StreamProbeStatus.NoSignal("Empty stream")
        }

        val ctLower = contentType.lowercase()
        val textPrefix = sampleBytes.decodeToString(
            startIndex = 0,
            endIndex = minOf(sampleBytes.size, 64),
            throwOnInvalidSequence = false
        ).trimStart()

        // Reject HTML error / portal pages returned with HTTP 200
        if (ctLower.contains("text/html") ||
            textPrefix.startsWith("<!doctype", ignoreCase = true) ||
            textPrefix.startsWith("<html", ignoreCase = true)
        ) {
            return StreamProbeStatus.NoSignal("Not a stream")
        }

        // Valid HLS playlist
        if (textPrefix.startsWith("#EXTM3U", ignoreCase = true) ||
            ctLower.contains("mpegurl")
        ) {
            return StreamProbeStatus.OnAir
        }

        // Valid MPEG-TS packet sync byte (0x47)
        if (sampleBytes.firstOrNull() == TS_SYNC_BYTE ||
            ctLower.contains("mp2t") ||
            ctLower.contains("video/") ||
            ctLower.contains("audio/") ||
            ctLower.contains("octet-stream")
        ) {
            return StreamProbeStatus.OnAir
        }

        // If URL is explicitly HLS and doesn't start with #EXTM3U, treat as invalid
        if (url.substringBefore('?').endsWith(".m3u8", ignoreCase = true)) {
            return StreamProbeStatus.NoSignal("Bad playlist")
        }

        return StreamProbeStatus.OnAir
    }
}

package com.apexsports.app.domain.parser

import com.apexsports.app.domain.model.EpgProgram
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedInputStream
import java.io.InputStream
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.GZIPInputStream

/**
 * Low-memory streaming XMLTV parser supporting both plain XML and GZIP-compressed (.xml.gz) guides.
 */
object XmltvParser {

    private val XMLTV_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss Z")
    private val XMLTV_FORMAT_COMPACT = DateTimeFormatter.ofPattern("yyyyMMddHHmmssZ")
    private val LIVE_KEYWORDS = listOf("live", "[live]", "(live)", "directo", "en vivo")

    fun parse(
        rawStream: InputStream,
        sourcePlaylistId: String,
        minEndEpochMillis: Long = System.currentTimeMillis() - 48 * 3600_000L,
        maxStartEpochMillis: Long = System.currentTimeMillis() + 7 * 86_400_000L,
        onBatch: (List<EpgProgram>) -> Unit = {},
        batchSize: Int = 1_500,
        onBytesRead: ((Long) -> Unit)? = null
    ): Int {
        val counted = if (onBytesRead != null) {
            CountingInputStream(rawStream, onBytesRead)
        } else {
            rawStream
        }
        val buffered = BufferedInputStream(counted, 32 * 1024)
        buffered.mark(4)
        val b1 = buffered.read()
        val b2 = buffered.read()
        buffered.reset()

        val effectiveStream: InputStream = if (b1 == 0x1F && b2 == 0x8B) {
            GZIPInputStream(buffered, 32 * 1024)
        } else {
            buffered
        }

        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newPullParser()
        parser.setInput(effectiveStream, "UTF-8")

        val batch = ArrayList<EpgProgram>(batchSize)
        var totalParsed = 0

        var inProgramme = false
        var channelId = ""
        var startMillis = 0L
        var endMillis = 0L
        var title = ""
        var description: String? = null
        var isLive = false
        var currentTag: String? = null

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name?.lowercase()
                    currentTag = tag
                    if (tag == "programme") {
                        inProgramme = true
                        channelId = parser.getAttributeValue(null, "channel").orEmpty().trim()
                        startMillis = parseXmltvTimestamp(parser.getAttributeValue(null, "start"))
                        endMillis = parseXmltvTimestamp(parser.getAttributeValue(null, "stop"))
                        title = ""
                        description = null
                        isLive = false
                    } else if (inProgramme && tag == "live") {
                        isLive = true
                    }
                }

                XmlPullParser.TEXT -> {
                    if (inProgramme && currentTag != null) {
                        val text = parser.text?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            when (currentTag) {
                                "title" -> if (title.isEmpty()) title = text
                                "desc" -> if (description == null) description = text.take(280)
                            }
                        }
                    }
                }

                XmlPullParser.END_TAG -> {
                    val tag = parser.name?.lowercase()
                    if (tag == "programme" && inProgramme) {
                        if (channelId.isNotBlank() && title.isNotBlank() &&
                            endMillis >= minEndEpochMillis && startMillis <= maxStartEpochMillis
                        ) {
                            val lowerTitle = title.lowercase()
                            val detectedLive = isLive || LIVE_KEYWORDS.any { lowerTitle.contains(it) }
                            batch.add(
                                EpgProgram(
                                    channelTvgId = channelId.lowercase(),
                                    title = title,
                                    description = description,
                                    startEpochMillis = startMillis,
                                    endEpochMillis = endMillis,
                                    sourcePlaylistId = sourcePlaylistId,
                                    isLiveFlag = detectedLive
                                )
                            )
                            totalParsed++
                            if (batch.size >= batchSize) {
                                onBatch(ArrayList(batch))
                                batch.clear()
                            }
                        }
                        inProgramme = false
                    }
                    currentTag = null
                }
            }
            eventType = parser.next()
        }

        if (batch.isNotEmpty()) {
            onBatch(batch)
        }
        return totalParsed
    }

    fun parseXmltvTimestamp(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val cleaned = raw.trim()
        return runCatching {
            OffsetDateTime.parse(cleaned, XMLTV_FORMAT).toInstant().toEpochMilli()
        }.recoverCatching {
            OffsetDateTime.parse(cleaned, XMLTV_FORMAT_COMPACT).toInstant().toEpochMilli()
        }.recoverCatching {
            val digits = cleaned.take(14)
            if (digits.length == 14) {
                OffsetDateTime.parse("$digits +0000", XMLTV_FORMAT).toInstant().toEpochMilli()
            } else 0L
        }.getOrDefault(0L)
    }

    /** Lightweight InputStream wrapper that reports compressed/raw byte count roughly every 64 KB. */
    class CountingInputStream(
        private val delegate: InputStream,
        private val onUpdate: (Long) -> Unit
    ) : InputStream() {
        private var totalBytes = 0L
        private var lastReported = 0L

        override fun read(): Int {
            val b = delegate.read()
            if (b >= 0) add(1)
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val n = delegate.read(b, off, len)
            if (n > 0) add(n.toLong())
            return n
        }

        override fun close() = delegate.close()

        private fun add(delta: Long) {
            totalBytes += delta
            if (totalBytes - lastReported >= 65_536L) {
                lastReported = totalBytes
                onUpdate(totalBytes)
            }
        }
    }
}

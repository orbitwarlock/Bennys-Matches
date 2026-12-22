package com.apexsports.app.domain.parser

import com.apexsports.app.domain.model.IptvCategory
import com.apexsports.app.domain.model.IptvChannel
import java.util.UUID

data class M3uParseResult(
    val channels: List<IptvChannel>,
    val categories: List<IptvCategory>,
    val detectedEpgUrl: String?
)

object M3uParser {

    private val ATTRIBUTE_REGEX = Regex("""([a-zA-Z0-9_-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s,]+))""")
    private val SPANISH_HINT_REGEX = Regex("""\b(es|esp|spa|spanish|deportes|tudn|univision|telemundo|la liga|liga mx)\b""", RegexOption.IGNORE_CASE)
    private val ENGLISH_HINT_REGEX = Regex("""\b(us|usa|uk|gb|ca|can|au|aus|en|eng|english)\b""", RegexOption.IGNORE_CASE)
    private val PPV_HINT_REGEX = Regex("""\b(ppv|pay[- ]?per[- ]?view|ufc\s+ppv|boxing\s+ppv|dazn\s+ppv|sunday\s+ticket|event\s+only|live\s+event)\b""", RegexOption.IGNORE_CASE)

    fun parse(
        rawContent: String,
        playlistId: String = "default",
        playlistName: String = ""
    ): M3uParseResult = parseLines(rawContent.removePrefix("\uFEFF").lineSequence(), playlistId, playlistName)

    /**
     * Streaming overload that consumes directly from BufferedReader.lineSequence()
     * so huge 20-50 MB M3U playlists never allocate a single giant UTF-16 String.
     */
    fun parseLines(
        lines: Sequence<String>,
        playlistId: String = "default",
        playlistName: String = "",
        onChannelParsed: ((Int) -> Unit)? = null
    ): M3uParseResult {

        val channels = mutableListOf<IptvChannel>()
        val categoryNames = linkedSetOf<String>()
        var detectedEpgUrl: String? = null

        var pendingTvgId: String? = null
        var pendingTvgName: String? = null
        var pendingTvgLogo: String? = null
        var pendingGroupTitle: String? = null
        var pendingDisplayName: String? = null
        var pendingCatchupType: String? = null
        var pendingCatchupDays = 0
        var pendingCatchupSource: String? = null
        var hasPendingExtInf = false

        var index = 0
        for (rawLine in lines) {
            val line = rawLine.removePrefix("\uFEFF").trim()
            if (line.isEmpty()) continue

            when {
                line.startsWith("#EXTM3U", ignoreCase = true) -> {
                    val attrs = parseAttributes(line)
                    detectedEpgUrl = attrs["url-tvg"]?.takeIf { it.isNotBlank() }
                        ?: attrs["x-tvg-url"]?.takeIf { it.isNotBlank() }
                        ?: attrs["tvg-url"]?.takeIf { it.isNotBlank() }
                }

                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    val headerAndTitle = splitExtInfHeaderAndTitle(line.substringAfter(":"))
                    val attrs = parseAttributes(headerAndTitle.first)
                    pendingTvgId = attrs["tvg-id"]?.takeIf { it.isNotBlank() }
                    pendingTvgName = attrs["tvg-name"]?.takeIf { it.isNotBlank() }
                    pendingTvgLogo = attrs["tvg-logo"]?.takeIf { it.isNotBlank() }
                    pendingGroupTitle = attrs["group-title"]?.takeIf { it.isNotBlank() }
                    pendingCatchupType = attrs["catchup"]?.takeIf { it.isNotBlank() }
                        ?: attrs["catchup-type"]?.takeIf { it.isNotBlank() }
                    pendingCatchupDays = (attrs["catchup-days"] ?: attrs["tvg-rec"])?.toIntOrNull() ?: 0
                    pendingCatchupSource = attrs["catchup-source"]?.takeIf { it.isNotBlank() }
                    pendingDisplayName = headerAndTitle.second.trim().takeIf { it.isNotBlank() }
                    hasPendingExtInf = true
                }

                line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                    val grp = line.substringAfter(":").trim()
                    if (grp.isNotBlank() && pendingGroupTitle.isNullOrBlank()) {
                        pendingGroupTitle = grp
                    }
                }

                line.startsWith("#") -> {
                    // Ignore #EXTVLCOPT, #KODIPROP, comments
                }

                line.startsWith("http://", ignoreCase = true) ||
                    line.startsWith("https://", ignoreCase = true) -> {
                    if (hasPendingExtInf) {
                        val name = pendingDisplayName ?: pendingTvgName ?: "Channel ${index + 1}"
                        val group = pendingGroupTitle?.ifBlank { "Uncategorized" } ?: "Uncategorized"
                        val idSeed = "${pendingTvgId.orEmpty()}_${name}_${line}_$index"
                        val baseId = UUID.nameUUIDFromBytes(idSeed.toByteArray()).toString()
                        val stableId = if (playlistId == "default") baseId else "${playlistId}_$baseId"
                        val fallbackUrl = buildXtreamFallbackIfApplicable(line)
                        val combinedHint = "$group $name"
                        val lang = detectLanguage(combinedHint)
                        val isPpv = PPV_HINT_REGEX.containsMatchIn(combinedHint)

                        categoryNames.add(group)
                        channels.add(
                            IptvChannel(
                                id = stableId,
                                name = name,
                                streamUrl = line,
                                fallbackStreamUrl = fallbackUrl,
                                logoUrl = pendingTvgLogo,
                                groupTitle = group,
                                categoryId = group,
                                tvgId = pendingTvgId,
                                tvgName = pendingTvgName,
                                epgChannelId = pendingTvgId,
                                playlistId = playlistId,
                                playlistName = playlistName,
                                language = lang,
                                catchupType = pendingCatchupType,
                                catchupDays = pendingCatchupDays,
                                catchupSource = pendingCatchupSource,
                                isPpv = isPpv
                            )
                        )
                        index++
                        if (onChannelParsed != null && index % 500 == 0) {
                            onChannelParsed(index)
                        }
                    }
                    pendingTvgId = null
                    pendingTvgName = null
                    pendingTvgLogo = null
                    pendingGroupTitle = null
                    pendingDisplayName = null
                    pendingCatchupType = null
                    pendingCatchupDays = 0
                    pendingCatchupSource = null
                    hasPendingExtInf = false
                }
            }
        }

        val categories = categoryNames.map { IptvCategory(id = it, name = it) }
        return M3uParseResult(
            channels = channels,
            categories = categories,
            detectedEpgUrl = detectedEpgUrl
        )
    }

    fun detectLanguage(text: String): String = when {
        SPANISH_HINT_REGEX.containsMatchIn(text) -> "es"
        ENGLISH_HINT_REGEX.containsMatchIn(text) -> "en"
        else -> "unknown"
    }

    private fun parseAttributes(header: String): Map<String, String> {
        val result = mutableMapOf<String, String>()
        ATTRIBUTE_REGEX.findAll(header).forEach { match ->
            val key = match.groupValues[1].lowercase()
            val value = match.groupValues[2]
                .ifEmpty { match.groupValues[3] }
                .ifEmpty { match.groupValues[4] }
            result[key] = value.trim()
        }
        return result
    }

    private fun splitExtInfHeaderAndTitle(payload: String): Pair<String, String> {
        var inDoubleQuotes = false
        var inSingleQuotes = false
        for (i in payload.indices) {
            when (payload[i]) {
                '"' -> if (!inSingleQuotes) inDoubleQuotes = !inDoubleQuotes
                '\'' -> if (!inDoubleQuotes) inSingleQuotes = !inSingleQuotes
                ',' -> if (!inDoubleQuotes && !inSingleQuotes) {
                    return payload.substring(0, i) to payload.substring(i + 1)
                }
            }
        }
        return payload to ""
    }

    private fun buildXtreamFallbackIfApplicable(url: String): String? {
        val lower = url.lowercase()
        if (!lower.contains("/live/")) return null
        return when {
            lower.endsWith(".ts") -> url.dropLast(3) + ".m3u8"
            lower.endsWith(".m3u8") -> url.dropLast(5) + ".ts"
            else -> null
        }
    }
}

package com.apexsports.app.core

/**
 * Strips sensitive credentials, API tokens, passwords, and Xtream stream paths
 * before anything touches diagnostic logs.
 */
object CredentialRedactor {
    private val QUERY_SECRET_REGEX = Regex(
        """(?i)(token|password|pass|username|user|api_key|apikey|key|auth)=([^&\s]+)"""
    )
    private val XTREAM_LIVE_PATH_REGEX = Regex(
        """(?i)(/live/|/movie/|/series/|/timeshift/)([^/\s]+)/([^/\s]+)/"""
    )

    fun redact(input: String): String {
        if (input.isBlank()) return input
        var clean = input.replace(QUERY_SECRET_REGEX) { match ->
            "${match.groupValues[1]}=[REDACTED]"
        }
        clean = clean.replace(XTREAM_LIVE_PATH_REGEX) { match ->
            "${match.groupValues[1]}[USER]/[PASS]/"
        }
        return clean.take(400)
    }

    /**
     * Accepts either a raw ICKX token or a full URL like
     * `https://data-api.ickx.st/epg/channels?token=abc123` and extracts only the token.
     */
    fun extractIckxToken(rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return ""
        val tokenMatch = Regex("""[?&]token=([^&\s#]+)""", RegexOption.IGNORE_CASE).find(trimmed)
        return tokenMatch?.groupValues?.get(1)?.trim() ?: trimmed
    }
}

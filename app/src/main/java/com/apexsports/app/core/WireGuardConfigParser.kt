package com.apexsports.app.core

/**
 * Parses and validates standard WireGuard .conf files without logging or exposing private keys.
 */
data class ParsedWireGuardConfig(
    val fileName: String,
    val addresses: String,
    val dns: String?,
    val endpoint: String,
    val allowedIps: String,
    val publicKeyPreview: String,
    val hasPrivateKey: Boolean,
    val peerCount: Int
)

sealed interface WireGuardParseResult {
    data class Valid(val config: ParsedWireGuardConfig, val sanitizedRaw: String) : WireGuardParseResult
    data class Invalid(val error: String) : WireGuardParseResult
}

object WireGuardConfigParser {

    fun parse(rawInput: String, fileName: String = "wireguard.conf"): WireGuardParseResult {
        val text = rawInput.trim()
        if (text.isEmpty()) {
            return WireGuardParseResult.Invalid("Configuration text is empty.")
        }

        var currentSection = ""
        var hasInterface = false
        var hasPrivateKey = false
        var addresses = ""
        var dns: String? = null
        var peerCount = 0
        var firstPublicKey = ""
        var firstEndpoint = ""
        var firstAllowedIps = ""

        for (rawLine in text.lineSequence()) {
            val line = rawLine.substringBefore('#').trim()
            if (line.isEmpty()) continue
            if (line.startsWith("[") && line.endsWith("]")) {
                currentSection = line.removePrefix("[").removeSuffix("]").trim().lowercase()
                if (currentSection == "interface") hasInterface = true
                if (currentSection == "peer") peerCount++
                continue
            }
            val eqIdx = line.indexOf('=')
            if (eqIdx <= 0) continue
            val key = line.substring(0, eqIdx).trim().lowercase()
            val value = line.substring(eqIdx + 1).trim()
            if (value.isEmpty()) continue

            when (currentSection) {
                "interface" -> when (key) {
                    "privatekey" -> hasPrivateKey = value.length >= 20
                    "address" -> if (addresses.isBlank()) addresses = value
                    "dns" -> if (dns.isNullOrBlank()) dns = value
                }
                "peer" -> when (key) {
                    "publickey" -> if (firstPublicKey.isBlank()) firstPublicKey = value
                    "endpoint" -> if (firstEndpoint.isBlank()) firstEndpoint = value
                    "allowedips" -> if (firstAllowedIps.isBlank()) firstAllowedIps = value
                }
            }
        }

        if (!hasInterface) {
            return WireGuardParseResult.Invalid("Missing [Interface] section.")
        }
        if (!hasPrivateKey) {
            return WireGuardParseResult.Invalid("Missing valid PrivateKey under [Interface].")
        }
        if (addresses.isBlank()) {
            return WireGuardParseResult.Invalid("Missing Address under [Interface].")
        }
        if (peerCount == 0 || firstPublicKey.isBlank()) {
            return WireGuardParseResult.Invalid("Missing [Peer] section with PublicKey.")
        }
        if (firstEndpoint.isBlank()) {
            return WireGuardParseResult.Invalid("Missing Endpoint under [Peer].")
        }

        val pubPreview = if (firstPublicKey.length > 12) {
            "${firstPublicKey.take(6)}…${firstPublicKey.takeLast(4)}"
        } else {
            "••••"
        }

        return WireGuardParseResult.Valid(
            config = ParsedWireGuardConfig(
                fileName = fileName.ifBlank { "wireguard.conf" },
                addresses = addresses,
                dns = dns,
                endpoint = firstEndpoint,
                allowedIps = firstAllowedIps.ifBlank { "0.0.0.0/0, ::/0" },
                publicKeyPreview = pubPreview,
                hasPrivateKey = true,
                peerCount = peerCount
            ),
            sanitizedRaw = text
        )
    }
}

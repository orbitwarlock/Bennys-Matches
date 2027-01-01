package com.apexsports.app.core

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class TvTransferPayload(
    val backup: BackupPayload,
    val includeIckxToken: Boolean = false,
    val ickxToken: String? = null
)

/**
 * Local-network encrypted transfer client for companion Sanchez Matchday Android TV app.
 * No cloud account or VPS required: derives an ephemeral AES-256-GCM key from the
 * 6-digit pairing code shown on the TV.
 */
object TvTransferManager {

    suspend fun sendToTv(
        tvAddress: String,
        pairingCode: String,
        payload: TvTransferPayload
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanAddr = tvAddress.trim().removeSuffix("/").substringBefore("/setup").substringBefore("/watch")
            val withScheme = if (cleanAddr.startsWith("http://") || cleanAddr.startsWith("https://")) {
                cleanAddr
            } else {
                "http://$cleanAddr"
            }
            // Auto-append port 8765 when user types only the TV IP address (e.g. 10.0.0.46)
            val hostPart = withScheme.substringAfter("://")
            val base = if (":" in hostPart) withScheme else "$withScheme:${TvReceiveServer.DEFAULT_PORT}"
            require(pairingCode.trim().length >= 4) { "Enter the pairing code displayed on your TV." }

            val keyBytes = MessageDigest.getInstance("SHA-256")
                .digest(pairingCode.trim().toByteArray(Charsets.UTF_8))
            val key = SecretKeySpec(keyBytes, "AES")
            val iv = ByteArray(12).also(SecureRandom()::nextBytes)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
            val jsonBytes = NetworkModule.json.encodeToString(payload).toByteArray(Charsets.UTF_8)
            val encrypted = cipher.doFinal(jsonBytes)

            val envelope = """{"iv":"${Base64.encodeToString(iv, Base64.NO_WRAP)}","data":"${Base64.encodeToString(encrypted, Base64.NO_WRAP)}"}"""
            val request = Request.Builder()
                .url("$base/api/pair/transfer")
                .post(envelope.toRequestBody("application/json".toMediaType()))
                .build()

            NetworkModule.okHttpClient.newCall(request).execute().use { resp ->
                val respBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val serverErr = runCatching {
                        NetworkModule.json.parseToJsonElement(respBody).jsonObject["error"]?.jsonPrimitive?.content
                    }.getOrNull()
                    throw IllegalStateException(serverErr ?: "TV rejected transfer (HTTP ${resp.code}). Confirm pairing code on TV.")
                }
                val serverMsg = runCatching {
                    NetworkModule.json.parseToJsonElement(respBody).jsonObject["message"]?.jsonPrimitive?.content
                }.getOrNull()
                serverMsg?.takeIf { it.isNotBlank() }
                    ?: "Sent ${payload.backup.playlists.size} playlist(s) & settings to TV successfully!"
            }
        }
    }
}

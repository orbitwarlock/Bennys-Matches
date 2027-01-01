package com.apexsports.app.core

import android.util.Base64
import com.apexsports.app.domain.model.FavoriteTeam
import com.apexsports.app.domain.model.PlaylistProfile
import com.apexsports.app.domain.model.ReminderItem
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class BackupPayload(
    val version: Int = 2,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val playlists: List<PlaylistProfile> = emptyList(),
    val favoriteTeams: List<FavoriteTeam> = emptyList(),
    val leagueOrderIds: List<String> = emptyList(),
    val hiddenLeagueIds: List<String> = emptyList(),
    val reminders: List<ReminderItem> = emptyList(),
    val themeId: String = "midnight",
    val preferredRegionCode: String = "us",
    val refreshIntervalSeconds: Int = 30,
    val quickWatchEnabled: Boolean = true,
    val backgroundPlayEnabled: Boolean = false
)

/**
 * Passphrase-protected encrypted backup (PBKDF2WithHmacSHA256 + AES-256-GCM).
 * Intentionally excludes temporary caches, health history, and personal API tokens.
 */
object BackupManager {
    private const val ITERATIONS = 100_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val HEADER = "MATCHDAY_BACKUP_V1:"

    fun encrypt(payload: BackupPayload, passphrase: String): String {
        require(passphrase.length >= 6) { "Passphrase must be at least 6 characters." }
        val plaintext = NetworkModule.json.encodeToString(payload).toByteArray(Charsets.UTF_8)
        val rng = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also(rng::nextBytes)
        val iv = ByteArray(IV_BYTES).also(rng::nextBytes)
        val key = deriveKey(passphrase, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintext)

        val combined = ByteArray(salt.size + iv.size + ciphertext.size)
        System.arraycopy(salt, 0, combined, 0, salt.size)
        System.arraycopy(iv, 0, combined, salt.size, iv.size)
        System.arraycopy(ciphertext, 0, combined, salt.size + iv.size, ciphertext.size)
        return HEADER + Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decrypt(encoded: String, passphrase: String): BackupPayload {
        require(encoded.startsWith(HEADER)) { "Invalid backup file format." }
        val raw = Base64.decode(encoded.removePrefix(HEADER).trim(), Base64.NO_WRAP)
        require(raw.size > SALT_BYTES + IV_BYTES) { "Corrupted backup file." }

        val salt = raw.copyOfRange(0, SALT_BYTES)
        val iv = raw.copyOfRange(SALT_BYTES, SALT_BYTES + IV_BYTES)
        val ciphertext = raw.copyOfRange(SALT_BYTES + IV_BYTES, raw.size)
        val key = deriveKey(passphrase, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        val plaintext = cipher.doFinal(ciphertext)
        return NetworkModule.json.decodeFromString(String(plaintext, Charsets.UTF_8))
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, ITERATIONS, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val bytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }
}

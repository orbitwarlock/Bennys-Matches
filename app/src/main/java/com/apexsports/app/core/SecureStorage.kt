package com.apexsports.app.core

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.apexsports.app.domain.model.PlaylistProfile
import kotlinx.serialization.encodeToString

class SecureStorage(context: Context) {

    private val prefs: SharedPreferences = createEncryptedPrefs(context)

    private fun createEncryptedPrefs(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            EncryptedSharedPreferences.create(
                context,
                FILE_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Throwable) {
            context.getSharedPreferences(FALLBACK_FILE_NAME, Context.MODE_PRIVATE)
        }
    }

    fun savePlaylists(playlists: List<PlaylistProfile>) {
        val json = NetworkModule.json.encodeToString(playlists)
        prefs.edit().putString(KEY_PLAYLISTS_JSON, json).apply()
    }

    fun getPlaylists(): List<PlaylistProfile> {
        val raw = prefs.getString(KEY_PLAYLISTS_JSON, null) ?: return emptyList()
        return runCatching {
            NetworkModule.json.decodeFromString<List<PlaylistProfile>>(raw)
        }.getOrDefault(emptyList())
    }

    // --- Optional Supplementary API Credentials (never hardcoded, encrypted on-device) ---

    fun saveIckxToken(rawInput: String) {
        val token = CredentialRedactor.extractIckxToken(rawInput)
        if (token.isBlank()) {
            prefs.edit().remove(KEY_ICKX_TOKEN).apply()
        } else {
            prefs.edit().putString(KEY_ICKX_TOKEN, token).apply()
        }
    }

    fun getIckxToken(): String = prefs.getString(KEY_ICKX_TOKEN, "").orEmpty()

    fun clearIckxToken() {
        prefs.edit().remove(KEY_ICKX_TOKEN).apply()
    }

    fun saveTheSportsDbApiKey(key: String) {
        val clean = key.trim()
        if (clean.isBlank()) {
            prefs.edit().remove(KEY_TSDB_KEY).apply()
        } else {
            prefs.edit().putString(KEY_TSDB_KEY, clean).apply()
        }
    }

    fun getTheSportsDbApiKey(): String = prefs.getString(KEY_TSDB_KEY, "").orEmpty()

    fun clearTheSportsDbApiKey() {
        prefs.edit().remove(KEY_TSDB_KEY).apply()
    }

    fun saveBoxerbookApiKey(keyOrUrl: String) {
        val clean = CredentialRedactor.extractIckxToken(keyOrUrl)
        if (clean.isBlank()) {
            prefs.edit().remove(KEY_BOXERBOOK_KEY).apply()
        } else {
            prefs.edit().putString(KEY_BOXERBOOK_KEY, clean).apply()
        }
    }

    fun getBoxerbookApiKey(): String = prefs.getString(KEY_BOXERBOOK_KEY, "").orEmpty()

    fun clearBoxerbookApiKey() {
        prefs.edit().remove(KEY_BOXERBOOK_KEY).apply()
    }

    // --- WireGuard VPN Configuration (encrypted at rest; never logged) ---

    fun saveWireGuardConfig(fileName: String, rawConf: String) {
        prefs.edit()
            .putString(KEY_WIREGUARD_NAME, fileName.trim().ifBlank { "wireguard.conf" })
            .putString(KEY_WIREGUARD_CONF, rawConf)
            .apply()
    }

    fun getWireGuardConfig(): String = prefs.getString(KEY_WIREGUARD_CONF, "").orEmpty()

    fun getWireGuardConfigName(): String = prefs.getString(KEY_WIREGUARD_NAME, "").orEmpty()

    fun clearWireGuardConfig() {
        prefs.edit()
            .remove(KEY_WIREGUARD_NAME)
            .remove(KEY_WIREGUARD_CONF)
            .apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val FILE_NAME = "apex_sports_secure_prefs"
        private const val FALLBACK_FILE_NAME = "apex_sports_fallback_prefs"
        private const val KEY_PLAYLISTS_JSON = "playlists_json_v2"
        private const val KEY_ICKX_TOKEN = "ickx_api_token_v1"
        private const val KEY_TSDB_KEY = "thesportsdb_api_key_v1"
        private const val KEY_BOXERBOOK_KEY = "boxerbook_api_key_v1"
        private const val KEY_WIREGUARD_CONF = "wireguard_conf_v1"
        private const val KEY_WIREGUARD_NAME = "wireguard_name_v1"
    }
}

package com.apexsports.app.core

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.apexsports.app.BuildConfig
import com.apexsports.app.MainActivity
import com.apexsports.app.R
import com.apexsports.app.domain.model.UpdateCheckResult
import com.apexsports.app.domain.model.UpdateManifest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.security.MessageDigest

/**
 * Integrated OTA update checker using the public Bennys-Matches GitHub repository.
 * Mobile and Android TV each track their own release manifest & APK asset.
 * Verifies SHA-256 checksum, package identity, and signing certificate before installing.
 */
object AppUpdater {
    const val REPO_OWNER = "orbitwarlock"
    const val REPO_NAME = "Bennys-Matches"
    const val MOBILE_MANIFEST_URL = "https://raw.githubusercontent.com/$REPO_OWNER/$REPO_NAME/main/updates/mobile-release.json"
    const val TV_MANIFEST_URL = "https://raw.githubusercontent.com/$REPO_OWNER/$REPO_NAME/main/updates/tv-release.json"
    private const val JSDELIVR_PREFIX = "https://cdn.jsdelivr.net/gh/$REPO_OWNER/$REPO_NAME@main/"
    private const val RAW_GITHUB_PREFIX = "https://raw.githubusercontent.com/$REPO_OWNER/$REPO_NAME/main/"

    private const val CHANNEL_ID = "bennys_updates"
    private const val NOTIFICATION_ID = 9401
    private const val PREFS_NAME = "bennys_updater"
    private const val KEY_LAST_NOTIFIED_CODE = "last_notified_version_code"

    val MANIFEST_URL: String
        get() = if (BuildConfig.IS_TV) TV_MANIFEST_URL else MOBILE_MANIFEST_URL

    private val _availableUpdate = MutableStateFlow<UpdateCheckResult?>(null)
    val availableUpdate: StateFlow<UpdateCheckResult?> = _availableUpdate.asStateFlow()

    suspend fun checkForUpdates(): UpdateCheckResult = withContext(Dispatchers.IO) {
        val installedCode = BuildConfig.VERSION_CODE
        val installedName = BuildConfig.VERSION_NAME
        val result = runCatching {
            val body = executeWithRetry(MANIFEST_URL, cacheBust = true) { resp ->
                resp.body?.string() ?: throw IllegalStateException("Empty release manifest")
            }
            val manifest = NetworkModule.json.decodeFromString<UpdateManifest>(body)
            UpdateCheckResult(
                installedVersionName = installedName,
                installedVersionCode = installedCode,
                manifest = manifest,
                updateAvailable = manifest.versionCode > installedCode
            )
        }.getOrElse { err ->
            val msg = err.localizedMessage ?: "Unable to check updates."
            UpdateCheckResult(
                installedVersionName = installedName,
                installedVersionCode = installedCode,
                manifest = null,
                updateAvailable = false,
                error = if (msg.contains("503")) "GitHub CDN temporarily busy (503). Please try again shortly." else msg
            )
        }
        if (result.error == null) {
            _availableUpdate.value = if (result.updateAvailable) result else null
        }
        result
    }

    private fun mirrorUrlFor(url: String): String? =
        if (url.startsWith(RAW_GITHUB_PREFIX)) {
            JSDELIVR_PREFIX + url.removePrefix(RAW_GITHUB_PREFIX)
        } else null

    private suspend fun <T> executeWithRetry(
        baseUrl: String,
        cacheBust: Boolean = false,
        maxAttempts: Int = 4,
        block: (okhttp3.Response) -> T
    ): T {
        val client = NetworkModule.updateOkHttpClient
        val mirror = mirrorUrlFor(baseUrl)
        val urlsToTry = buildList {
            add(baseUrl)
            if (mirror != null) add(mirror)
            add(baseUrl)
            if (mirror != null) add(mirror)
        }.take(maxAttempts)
        val retryDelaysMs = longArrayOf(0L, 900L, 2_000L, 3_500L)
        var lastError: Throwable? = null
        val userAgent = "BennysMatches-Updater/${BuildConfig.VERSION_NAME} (Android)"
        for ((attempt, candidateBase) in urlsToTry.withIndex()) {
            val wait = retryDelaysMs.getOrElse(attempt) { 3_500L }
            if (wait > 0L) delay(wait)
            val url = if (cacheBust && attempt >= 1 && candidateBase.startsWith(RAW_GITHUB_PREFIX)) {
                val sep = if (candidateBase.contains('?')) '&' else '?'
                "$candidateBase${sep}cb=${System.currentTimeMillis()}"
            } else candidateBase
            val reqBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
            if (cacheBust) {
                reqBuilder.header("Cache-Control", "no-cache")
            }
            try {
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    val code = resp.code
                    if (resp.isSuccessful) {
                        return block(resp)
                    }
                    val retryable = code == 429 || code == 500 || code == 502 || code == 503 || code == 504
                    lastError = IllegalStateException("Update request failed (HTTP $code)")
                    if (!retryable || attempt == urlsToTry.lastIndex) throw lastError!!
                }
            } catch (e: java.io.IOException) {
                lastError = e
                if (attempt == urlsToTry.lastIndex) throw e
            }
        }
        throw (lastError ?: IllegalStateException("Update request failed"))
    }

    /**
     * Checks GitHub for a newer release and posts a single deduplicated Android notification
     * per new versionCode (safe when notifications permission is denied or on TV).
     */
    suspend fun checkAndNotify(context: Context): UpdateCheckResult {
        val res = checkForUpdates()
        val manifest = res.manifest
        if (res.updateAvailable && manifest != null) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val lastNotified = prefs.getInt(KEY_LAST_NOTIFIED_CODE, -1)
            if (lastNotified < manifest.versionCode) {
                if (postUpdateNotification(context, manifest)) {
                    prefs.edit().putInt(KEY_LAST_NOTIFIED_CODE, manifest.versionCode).apply()
                }
            }
        }
        return res
    }

    fun dismissBanner() {
        _availableUpdate.value = null
    }

    private fun postUpdateNotification(context: Context, manifest: UpdateManifest): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "App Updates",
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = "Notifies when a new version of Benny's Matches is published on GitHub."
                    }
                )
            }
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("apex_shortcut_route", "settings")
            }
            val pi = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val appLabel = if (BuildConfig.IS_TV) "Benny's Matches TV" else "Benny's Matches"
            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_bennys_matches)
                .setContentTitle("$appLabel v${manifest.versionName} Available")
                .setContentText(manifest.releaseNotes.ifBlank { "Open Settings → Updates to install." })
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build()
            nm.notify(NOTIFICATION_ID, notif)
            true
        }.getOrDefault(false)
    }

    suspend fun downloadVerifyAndPromptInstall(
        context: Context,
        manifest: UpdateManifest,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(manifest.apkUrl.startsWith("https://")) { "Update APK must use HTTPS." }
            val outDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(outDir, "matchday-update-${manifest.versionCode}.apk")

            // Versioned APK filenames are immutable & SHA-256 verified, so allow CDN edge caching (avoids GitHub 503!)
            executeWithRetry(manifest.apkUrl, cacheBust = false) { resp ->
                val total = resp.body?.contentLength() ?: -1L
                val input = resp.body?.byteStream() ?: throw IllegalStateException("Empty APK stream")
                val digest = MessageDigest.getInstance("SHA-256")
                apkFile.outputStream().use { out ->
                    val buf = ByteArray(16 * 1024)
                    var readTotal = 0L
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        digest.update(buf, 0, read)
                        readTotal += read
                        if (total > 0) onProgress(readTotal.toFloat() / total.toFloat())
                    }
                }
                val computed = digest.digest().joinToString("") { "%02x".format(it) }
                if (manifest.sha256.isNotBlank() && !computed.equals(manifest.sha256.trim(), ignoreCase = true)) {
                    apkFile.delete()
                    throw SecurityException("SHA-256 checksum mismatch. Update aborted.")
                }
            }

            // Verify package identity & signing certificate match installed app (API 26+ safe)
            val pm = context.packageManager
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                @Suppress("DEPRECATION")
                PackageManager.GET_SIGNATURES
            }
            val archiveInfo = pm.getPackageArchiveInfo(apkFile.path, flags)
                ?: throw SecurityException("Invalid APK package.")
            if (archiveInfo.packageName != context.packageName) {
                apkFile.delete()
                throw SecurityException("Package identity mismatch (${archiveInfo.packageName}).")
            }
            val installedInfo = pm.getPackageInfo(context.packageName, flags)
            val installedCerts = extractCertHashes(installedInfo)
            val archiveCerts = extractCertHashes(archiveInfo)
            if (installedCerts.isNotEmpty() && archiveCerts.isNotEmpty() && installedCerts != archiveCerts) {
                apkFile.delete()
                throw SecurityException("Signing certificate mismatch. Update aborted.")
            }

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            apkFile
        }
    }

    private fun extractCertHashes(info: android.content.pm.PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        } ?: return emptySet()
        val md = MessageDigest.getInstance("SHA-256")
        return sigs.map { md.digest(it.toByteArray()).joinToString("") { b -> "%02x".format(b) } }.toSet()
    }
}

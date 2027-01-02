package com.apexsports.app.core

import android.content.Context
import com.apexsports.app.data.remote.EspnApiService
import com.apexsports.app.data.remote.XtreamApiService
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit

object NetworkModule {

    private var httpCache: Cache? = null

    fun initDiskCache(context: Context) {
        if (httpCache == null) {
            val cacheDir = File(context.cacheDir, "http_cache")
            httpCache = Cache(cacheDir, 20L * 1024L * 1024L) // 20 MB HTTP disk cache
        }
    }

    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = if (com.apexsports.app.BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
    }

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .apply { httpCache?.let { cache(it) } }
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14) ApexSports/1.0"
                    )
                    .build()
                chain.proceed(request)
            }
            .apply {
                if (com.apexsports.app.BuildConfig.DEBUG) {
                    addInterceptor(loggingInterceptor)
                }
            }
            .build()
    }

    private val streamingConnectionPool = ConnectionPool(6, 2, TimeUnit.MINUTES)

    /**
     * Dedicated OkHttpClient for ExoPlayer streaming: generous read timeout and no body logging
     * so continuous MPEG-TS / HLS segments stream without buffering stalls or memory spikes.
     */
    val streamingOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectionPool(streamingConnectionPool)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", "VLC/3.0.20 LibVLC/3.0.20")
                .build()
            chain.proceed(request)
        }
        .build()

    /**
     * Derived streaming client sharing [streamingOkHttpClient]'s connection pool, dispatcher,
     * headers and redirect policy, tuned only for connect/read timeouts per BufferProfile.
     */
    fun buildStreamingClient(connectTimeoutSec: Long, readTimeoutSec: Long): OkHttpClient {
        if (connectTimeoutSec == 15L && readTimeoutSec == 30L) return streamingOkHttpClient
        return streamingOkHttpClient.newBuilder()
            .connectTimeout(connectTimeoutSec, TimeUnit.SECONDS)
            .readTimeout(readTimeoutSec, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Clean OkHttpClient dedicated to GitHub / jsDelivr OTA updates so APK downloads
     * never send the IPTV `VLC/3.0.20` User-Agent (which triggers HTTP 503 throttling on Fastly).
     */
    val updateOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    val espnApiService: EspnApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://site.api.espn.com/")
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(EspnApiService::class.java)
    }

    fun createXtreamApiService(normalizedBaseUrl: String): XtreamApiService {
        val base = if (normalizedBaseUrl.endsWith("/")) normalizedBaseUrl else "$normalizedBaseUrl/"
        return Retrofit.Builder()
            .baseUrl(base)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(XtreamApiService::class.java)
    }

    fun normalizeServerUrl(raw: String): String {
        var trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return ""
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed = "http://$trimmed"
        }
        return trimmed
    }
}

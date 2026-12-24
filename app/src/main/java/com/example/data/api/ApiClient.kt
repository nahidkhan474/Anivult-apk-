package com.example.data.api

import android.content.Context
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

object ApiClient {
    const val DEFAULT_BASE_URL = "https://renime-api-7z3a.onrender.com/"
    const val VERCEL_HINDI_API_URL = "https://hindi-dub-api.vercel.app"
    const val PRIMARY_HINDI_API_URL = "https://hindi-dub-api-nk.onrender.com"
    const val CINEMETA_URL = "https://v3-cinemeta.strem.io"
    const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private val DEPRECATED_HOSTS = listOf(
        "my-anivault-api.onrender.com",
        "anivexa-api-z8np.onrender.com"
    )

    @Volatile
    private var appCacheDir: File? = null

    fun initCache(context: Context) {
        if (appCacheDir == null) {
            appCacheDir = File(context.applicationContext.cacheDir, "http_cache").apply { mkdirs() }
        }
    }

    /** Automatically replaces deleted legacy API hosts with the new Renime API base URL. */
    fun sanitizeBaseUrl(raw: String?): String {
        val clean = raw?.trim().orEmpty()
        if (clean.isBlank() ||
            !clean.startsWith("https://", ignoreCase = true) ||
            DEPRECATED_HOSTS.any { clean.contains(it, ignoreCase = true) }
        ) {
            return DEFAULT_BASE_URL
        }
        return if (clean.endsWith("/")) clean else "$clean/"
    }

    /** Sanitizes an arbitrary HTTPS API endpoint URL (no trailing slash) with fallback. */
    fun sanitizeHttpsEndpoint(raw: String?, fallback: String): String {
        val clean = raw?.trim().orEmpty().trimEnd('/')
        if (clean.isBlank() ||
            !clean.startsWith("https://", ignoreCase = true) ||
            DEPRECATED_HOSTS.any { clean.contains(it, ignoreCase = true) }
        ) {
            return fallback.trimEnd('/')
        }
        return clean
    }

    // Strict 6-second timeout client for Priority 1 (Vercel) & Priority 2 (Render) Hindi Dub APIs, zero retries
    val primaryHindiClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .callTimeout(6, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    // Strict 6-second timeout cancellable client for Priority 3 Renime waterfall fallback & season info
    val waterfallClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .callTimeout(6, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    // Primary Renime client: generous timeouts + backoff retries for health probes or manual actions
    val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        val builder = OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", BROWSER_USER_AGENT)
                    .header("Accept", "application/json")
                    .build()
                var lastEx: IOException? = null
                repeat(2) { attempt ->
                    try {
                        val response = chain.proceed(request)
                        if (response.code in listOf(502, 503, 504) && attempt < 1) {
                            response.close()
                            Thread.sleep(600L)
                        } else {
                            return@addInterceptor response
                        }
                    } catch (e: IOException) {
                        lastEx = e
                        if (attempt < 1) Thread.sleep(600L)
                    }
                }
                throw lastEx ?: IOException("Network request failed")
            }
            .addInterceptor(logging)

        appCacheDir?.let { dir ->
            builder.cache(Cache(dir, 20L * 1024L * 1024L))
        }
        builder.build()
    }

    // Faster probe client for secondary fallback / health checks (12s timeout, zero retry)
    val probeClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", BROWSER_USER_AGENT)
                    .header("Accept", "application/json")
                    .build()
                chain.proceed(request)
            }
            .build()
    }

    // Dedicated client for streaming offline downloads (follows cross-protocol redirects)
    val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    val moshi: Moshi by lazy {
        Moshi.Builder()
            .add(KotlinJsonAdapterFactory())
            .build()
    }

    @Volatile
    private var currentBaseUrl: String = DEFAULT_BASE_URL

    @Volatile
    private var cachedService: AniVaultApiService? = null

    @Volatile
    private var cachedProbeService: AniVaultApiService? = null

    fun service(baseUrl: String = DEFAULT_BASE_URL): AniVaultApiService {
        val normalized = sanitizeBaseUrl(baseUrl)
        val existing = cachedService
        if (existing != null && normalized == currentBaseUrl) return existing
        synchronized(this) {
            if (cachedService != null && normalized == currentBaseUrl) return cachedService!!
            currentBaseUrl = normalized
            cachedProbeService = null
            return buildService(normalized, okHttpClient).also { cachedService = it }
        }
    }

    fun fastService(baseUrl: String = DEFAULT_BASE_URL): AniVaultApiService = service(baseUrl)

    fun probeService(baseUrl: String = DEFAULT_BASE_URL): AniVaultApiService {
        val normalized = sanitizeBaseUrl(baseUrl)
        val existing = cachedProbeService
        if (existing != null && normalized == currentBaseUrl) return existing
        synchronized(this) {
            if (cachedProbeService != null && normalized == currentBaseUrl) return cachedProbeService!!
            return buildService(normalized, probeClient).also { cachedProbeService = it }
        }
    }

    private fun buildService(url: String, client: OkHttpClient): AniVaultApiService =
        Retrofit.Builder()
            .baseUrl(url)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(AniVaultApiService::class.java)
}

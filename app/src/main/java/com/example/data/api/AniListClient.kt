package com.example.data.api

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Lightweight client for the public AniList GraphQL API (https://graphql.anilist.co).
 * Used for all home browsing, search, metadata, and complete released episode counts
 * so Render streaming backends receive ZERO requests during browsing.
 */
object AniListClient {
    const val ENDPOINT = "https://graphql.anilist.co"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    suspend fun executeQuery(query: String, variables: Map<String, Any?> = emptyMap()): JSONObject {
        val varsJson = JSONObject()
        for ((k, v) in variables) {
            when (v) {
                is List<*> -> varsJson.put(k, JSONArray(v))
                else -> varsJson.put(k, v)
            }
        }
        val bodyJson = JSONObject()
            .put("query", query)
            .put("variables", varsJson)
            .toString()

        val req = Request.Builder()
            .url(ENDPOINT)
            .post(bodyJson.toRequestBody(JSON_MEDIA))
            .header("Accept", "application/json")
            .header("User-Agent", ApiClient.BROWSER_USER_AGENT)
            .build()

        val raw = client.newCall(req).awaitString()
        val root = JSONObject(raw)
        if (root.has("errors") && root.isNull("data")) {
            val firstMsg = root.optJSONArray("errors")?.optJSONObject(0)?.optString("message")
            error(firstMsg?.takeIf { it.isNotBlank() } ?: "Metadata query failed")
        }
        return root.optJSONObject("data") ?: error("Empty metadata response")
    }
}

/**
 * Suspends while executing an OkHttp [Call], immediately aborting the HTTP call
 * if the parent Kotlin coroutine is cancelled (equivalent to browser AbortController).
 */
suspend fun Call.awaitString(): String = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation {
        runCatching { cancel() }
    }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (!cont.isCancelled) {
                cont.resumeWithException(e)
            }
        }

        override fun onResponse(call: Call, response: Response) {
            response.use { res ->
                if (!res.isSuccessful) {
                    if (!cont.isCancelled) {
                        cont.resumeWithException(IOException("HTTP ${res.code}"))
                    }
                    return
                }
                val text = runCatching { res.body?.string().orEmpty() }.getOrElse { ex ->
                    if (!cont.isCancelled) cont.resumeWithException(ex)
                    return
                }
                if (!cont.isCancelled) {
                    cont.resume(text)
                }
            }
        }
    })
}

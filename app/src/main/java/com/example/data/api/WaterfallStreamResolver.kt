package com.example.data.api

import com.example.core.SafeUrl
import com.example.data.local.StreamCacheManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Silent, invisible priority-based waterfall resolver for Hindi dubbed anime:
 *
 *  Priority 1: https://hindi-dub-api.vercel.app (zero cold-start, 6s timeout)
 *  Priority 2: https://hindi-dub-api-nk.onrender.com (6s timeout)
 *  Priority 3a: https://renime-api-7z3a.onrender.com/api/embed/{slug}?provider=animesalt (6s timeout)
 *  Priority 3b: https://renime-api-7z3a.onrender.com/api/embed/{slug}?provider=watchanimeworld (6s timeout)
 *
 * Features:
 * - Strict 60-minute cache (in-memory + persistent) before hitting any network API
 * - Immediate HTTP cancellation when the parent coroutine is cancelled (AbortController equivalent)
 * - Zero visible server/provider errors or UI exposure
 */
class WaterfallStreamResolver(
    private val cache: StreamCacheManager,
    private val primaryApiUrlProvider: () -> String = { ApiClient.VERCEL_HINDI_API_URL },
    private val backupApiUrlProvider: () -> String = { ApiClient.PRIMARY_HINDI_API_URL },
    private val renimeBaseUrlProvider: () -> String
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun resolve(
        malId: Int,
        titles: List<String>,
        season: Int,
        episode: Int,
        isMovie: Boolean = false,
        slugHint: String? = null,
        bypassCache: Boolean = false
    ): Result<WatchResponse> = withContext(Dispatchers.IO) {
        val cacheKey = StreamCacheManager.streamKey(malId, season, episode)

        // 0) Instant 60-minute cache hit (zero API requests!)
        if (!bypassCache) {
            cache.get(cacheKey)?.let { cachedJson ->
                decodeWatch(cachedJson)?.let { return@withContext Result.success(it) }
            }
        }

        // Resolve IMDb ID once (cached 24h) for both Priority 1 & Priority 2
        val imdbId = resolveImdbId(titles, isMovie)
        val p1Base = ApiClient.sanitizeHttpsEndpoint(primaryApiUrlProvider(), ApiClient.VERCEL_HINDI_API_URL)
        val p2Base = ApiClient.sanitizeHttpsEndpoint(backupApiUrlProvider(), ApiClient.PRIMARY_HINDI_API_URL)

        // 1) Priority 1: Admin-configured fast API (default Vercel, zero cold start, strict 6s timeout)
        if (imdbId != null) {
            val p1 = tryHindiDubApi(
                baseUrl = p1Base,
                sourceTag = "p1",
                imdbId = imdbId,
                malId = malId,
                season = season,
                episode = episode,
                isMovie = isMovie
            )
            if (p1 != null) {
                cache.put(cacheKey, encodeWatch(p1), StreamCacheManager.DEFAULT_TTL_MS)
                return@withContext Result.success(p1)
            }

            // 2) Priority 2: Admin-configured backup Hindi Dub API (strict 6s timeout)
            val p2 = tryHindiDubApi(
                baseUrl = p2Base,
                sourceTag = "p2",
                imdbId = imdbId,
                malId = malId,
                season = season,
                episode = episode,
                isMovie = isMovie
            )
            if (p2 != null) {
                cache.put(cacheKey, encodeWatch(p2), StreamCacheManager.DEFAULT_TTL_MS)
                return@withContext Result.success(p2)
            }
        }

        // Build slug candidates once for Priority 3 fallbacks
        val slugCandidates = buildSlugCandidates(titles, season, episode, slugHint)
        val renimeBase = ApiClient.sanitizeBaseUrl(renimeBaseUrlProvider()).trimEnd('/')

        // 3a) Priority 3: Renime API with ?provider=animesalt (strict 6s timeout)
        val p3a = tryRenimeProvider(
            baseUrl = renimeBase,
            provider = StreamSource.ANIMESALT,
            malId = malId,
            season = season,
            episode = episode,
            slugCandidates = slugCandidates
        )
        if (p3a != null) {
            cache.put(cacheKey, encodeWatch(p3a), StreamCacheManager.DEFAULT_TTL_MS)
            return@withContext Result.success(p3a)
        }

        // 3b) Priority 3: Renime API with ?provider=watchanimeworld (strict 6s timeout)
        val p3b = tryRenimeProvider(
            baseUrl = renimeBase,
            provider = StreamSource.WATCHANIMEWORLD,
            malId = malId,
            season = season,
            episode = episode,
            slugCandidates = slugCandidates
        )
        if (p3b != null) {
            cache.put(cacheKey, encodeWatch(p3b), StreamCacheManager.DEFAULT_TTL_MS)
            return@withContext Result.success(p3b)
        }

        Result.failure(EpisodeUnavailableException("Episode not available in Hindi yet"))
    }

    private suspend fun tryHindiDubApi(
        baseUrl: String,
        sourceTag: String,
        imdbId: String,
        malId: Int,
        season: Int,
        episode: Int,
        isMovie: Boolean
    ): WatchResponse? {
        try {
            val infoReq = Request.Builder()
                .url("$baseUrl/api/v1/mediaInfo?id=$imdbId")
                .header("Accept", "application/json")
                .header("User-Agent", ApiClient.BROWSER_USER_AGENT)
                .build()

            val infoRaw = ApiClient.primaryHindiClient.newCall(infoReq).awaitString()
            val root = JSONObject(infoRaw)
            if (!root.optBoolean("success", false)) return null
            val data = root.optJSONObject("data") ?: return null
            val key = data.optString("key").takeIf { it.isNotBlank() } ?: return null
            val playlist = data.optJSONArray("playlist") ?: return null

            val filePath = findHindiFilePath(playlist, season, episode, isMovie) ?: return null

            val streamBody = JSONObject()
                .put("file", filePath)
                .put("key", key)
                .toString()
            val streamReq = Request.Builder()
                .url("$baseUrl/api/v1/getStream")
                .post(streamBody.toRequestBody(jsonMedia))
                .header("Accept", "application/json")
                .header("User-Agent", ApiClient.BROWSER_USER_AGENT)
                .build()

            val streamRaw = ApiClient.primaryHindiClient.newCall(streamReq).awaitString()
            val streamRoot = JSONObject(streamRaw)
            if (!streamRoot.optBoolean("success", false)) return null
            val streamData = streamRoot.optJSONObject("data")
            val link = streamData?.optString("link")?.trim().orEmpty()
            val directDownload = streamData?.optString("downloadLink")?.trim()
                ?.takeIf { SafeUrl.isValidHttps(it) }
                ?: streamData?.optString("download")?.trim()?.takeIf { SafeUrl.isValidHttps(it) }
            if (!SafeUrl.isValidHttps(link)) return null

            val isMp4 = link.contains(".mp4", ignoreCase = true)
            val isHls = link.contains(".m3u8", ignoreCase = true) || link.contains(".txt", ignoreCase = true)
            val isDirect = isMp4 || isHls
            val candidates = buildList {
                add(
                    WatchCandidate(
                        url = link,
                        isMp4 = isMp4,
                        isEmbed = !isDirect,
                        referer = null,
                        noReferrer = true,
                        quality = if (isDirect) "HD" else null
                    )
                )
                if (directDownload != null && directDownload != link) {
                    add(
                        WatchCandidate(
                            url = directDownload,
                            isMp4 = directDownload.contains(".mp4", ignoreCase = true),
                            isEmbed = false,
                            referer = null,
                            noReferrer = true,
                            quality = "Download"
                        )
                    )
                }
            }
            return WatchResponse(
                malId = malId,
                episode = episode,
                season = season,
                type = "dub",
                source = sourceTag,
                embedUrl = if (!isDirect) link else null,
                streamUrl = link,
                playbackMode = when {
                    isMp4 -> "mp4"
                    isHls -> "hls"
                    else -> "embed"
                },
                iframeOnly = !isDirect,
                candidates = candidates
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            return null
        }
    }

    private suspend fun resolveImdbId(titles: List<String>, isMovie: Boolean): String? {
        val searchTitle = titles.firstOrNull { it.isNotBlank() }?.trim() ?: return null
        val cacheKey = StreamCacheManager.imdbKey("${if (isMovie) "m" else "s"}_$searchTitle")
        cache.get(cacheKey)?.let { cached ->
            if (cached == "NONE") return null
            if (cached.startsWith("tt")) return cached
        }
        return try {
            val type = if (isMovie) "movie" else "series"
            val encoded = URLEncoder.encode(searchTitle, "UTF-8").replace("+", "%20")
            val req = Request.Builder()
                .url("${ApiClient.CINEMETA_URL}/catalog/$type/top/search=$encoded.json")
                .header("Accept", "application/json")
                .build()
            val raw = ApiClient.primaryHindiClient.newCall(req).awaitString()
            val metas = JSONObject(raw).optJSONArray("metas")
            val found = metas?.optJSONObject(0)?.optString("imdb_id")
                ?.takeIf { it.startsWith("tt") }
                ?: metas?.optJSONObject(0)?.optString("id")?.takeIf { it.startsWith("tt") }
            cache.put(cacheKey, found ?: "NONE", StreamCacheManager.IMDB_MAP_TTL_MS)
            found
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }

    private fun findHindiFilePath(playlist: JSONArray, season: Int, episode: Int, isMovie: Boolean): String? {
        if (isMovie) {
            for (i in 0 until playlist.length()) {
                val item = playlist.optJSONObject(i) ?: continue
                val title = item.optString("title")
                val file = item.optString("file")
                if (file.isNotBlank() && title.contains("hindi", ignoreCase = true)) {
                    return file
                }
            }
            return playlist.optJSONObject(0)?.optString("file")?.takeIf { it.isNotBlank() }
        }

        // Find matching Season folder
        var seasonFolder: JSONArray? = null
        for (i in 0 until playlist.length()) {
            val obj = playlist.optJSONObject(i) ?: continue
            val t = obj.optString("title")
            val num = Regex("(\\d+)").find(t)?.groupValues?.get(1)?.toIntOrNull()
            if (num == season) {
                seasonFolder = obj.optJSONArray("folder")
                break
            }
        }
        val episodes = seasonFolder ?: playlist.optJSONObject(0)?.optJSONArray("folder") ?: return null

        // Find matching Episode folder
        var epObj: JSONObject? = null
        for (i in 0 until episodes.length()) {
            val obj = episodes.optJSONObject(i) ?: continue
            val t = obj.optString("title")
            val num = Regex("(\\d+)").find(t)?.groupValues?.get(1)?.toIntOrNull()
            if (num == episode) {
                epObj = obj
                break
            }
        }
        if (epObj == null && episode - 1 in 0 until episodes.length()) {
            epObj = episodes.optJSONObject(episode - 1)
        }
        val langs = epObj?.optJSONArray("folder") ?: return epObj?.optString("file")?.takeIf { it.isNotBlank() }
        for (i in 0 until langs.length()) {
            val obj = langs.optJSONObject(i) ?: continue
            if (obj.optString("title").contains("hindi", ignoreCase = true)) {
                val f = obj.optString("file")
                if (f.isNotBlank()) return f
            }
        }
        return null
    }

    private suspend fun tryRenimeProvider(
        baseUrl: String,
        provider: StreamSource,
        malId: Int,
        season: Int,
        episode: Int,
        slugCandidates: List<String>
    ): WatchResponse? {
        for (epSlug in slugCandidates) {
            try {
                val req = Request.Builder()
                    .url("$baseUrl/api/embed/$epSlug?provider=${provider.key}")
                    .header("Accept", "application/json")
                    .header("User-Agent", ApiClient.BROWSER_USER_AGENT)
                    .build()
                val raw = ApiClient.waterfallClient.newCall(req).awaitString()
                val root = JSONObject(raw)
                if (!root.optBoolean("success", false)) continue
                val servers = root.optJSONObject("data")?.optJSONArray("servers") ?: continue
                if (servers.length() == 0) continue

                val candidates = mutableListOf<WatchCandidate>()
                for (i in 0 until servers.length()) {
                    val srv = servers.optJSONObject(i) ?: continue
                    val normalizedUrl = normalizeRenimeUrl(srv.optString("url"), provider) ?: continue
                    if (!SafeUrl.isValidHttps(normalizedUrl)) continue
                    val lower = normalizedUrl.lowercase()
                    val isDirect = lower.contains(".m3u8") || lower.contains(".mp4") || lower.contains(".mkv")
                    val isMp4 = lower.contains(".mp4")
                    // Verified live: /dub-player/ works with no-referrer; zephyrix requires provider Referer
                    val requiresReferer = lower.contains("zephyrix")
                    candidates.add(
                        WatchCandidate(
                            url = normalizedUrl,
                            isMp4 = isMp4,
                            isEmbed = !isDirect,
                            referer = if (requiresReferer) "${provider.siteOrigin}/" else null,
                            noReferrer = !requiresReferer
                        )
                    )
                }

                if (candidates.isNotEmpty()) {
                    val distinct = candidates.distinctBy { it.url }
                    val top = distinct.first()
                    return WatchResponse(
                        malId = malId,
                        episodeSlug = epSlug,
                        episode = episode,
                        season = season,
                        type = "dub",
                        source = provider.key,
                        embedUrl = if (top.isEmbed) top.url else null,
                        referer = top.referer,
                        streamUrl = top.url,
                        playbackMode = when {
                            top.isEmbed -> "embed"
                            top.isMp4 -> "mp4"
                            else -> "hls"
                        },
                        iframeOnly = distinct.all { it.isEmbed },
                        candidates = distinct
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Silent fallback to next slug candidate / next tier
            }
        }
        return null
    }

    private fun encodeWatch(w: WatchResponse): String {
        val arr = JSONArray()
        for (c in w.candidates) {
            arr.put(
                JSONObject()
                    .put("url", c.url)
                    .put("isMp4", c.isMp4)
                    .put("isEmbed", c.isEmbed)
                    .put("referer", c.referer ?: JSONObject.NULL)
                    .put("noReferrer", c.noReferrer)
            )
        }
        return JSONObject()
            .put("malId", w.malId ?: 0)
            .put("episode", w.episode ?: 1)
            .put("season", w.season)
            .put("source", w.source.orEmpty())
            .put("embedUrl", w.embedUrl ?: JSONObject.NULL)
            .put("referer", w.referer ?: JSONObject.NULL)
            .put("streamUrl", w.streamUrl ?: JSONObject.NULL)
            .put("playbackMode", w.playbackMode.orEmpty())
            .put("iframeOnly", w.iframeOnly)
            .put("candidates", arr)
            .toString()
    }

    private fun decodeWatch(raw: String): WatchResponse? = runCatching {
        val obj = JSONObject(raw)
        val arr = obj.optJSONArray("candidates") ?: JSONArray()
        val list = mutableListOf<WatchCandidate>()
        for (i in 0 until arr.length()) {
            val c = arr.optJSONObject(i) ?: continue
            val u = c.optString("url")
            if (!SafeUrl.isValidHttps(u)) continue
            list.add(
                WatchCandidate(
                    url = u,
                    isMp4 = c.optBoolean("isMp4", false),
                    isEmbed = c.optBoolean("isEmbed", true),
                    referer = c.optString("referer").takeIf { it.isNotBlank() && it != "null" },
                    noReferrer = c.optBoolean("noReferrer", true)
                )
            )
        }
        if (list.isEmpty()) return null
        WatchResponse(
            malId = obj.optInt("malId").takeIf { it > 0 },
            episode = obj.optInt("episode", 1),
            season = obj.optInt("season", 1),
            type = "dub",
            source = obj.optString("source").takeIf { it.isNotBlank() },
            embedUrl = obj.optString("embedUrl").takeIf { it.isNotBlank() && it != "null" },
            referer = obj.optString("referer").takeIf { it.isNotBlank() && it != "null" },
            streamUrl = obj.optString("streamUrl").takeIf { it.isNotBlank() && it != "null" },
            playbackMode = obj.optString("playbackMode").takeIf { it.isNotBlank() },
            iframeOnly = obj.optBoolean("iframeOnly", true),
            candidates = list
        )
    }.getOrNull()
}

package com.example.data

import android.content.Context
import com.example.core.SafeUrl
import com.example.data.api.AniListClient
import com.example.data.api.AnimeDetailDto
import com.example.data.api.AnimeSummary
import com.example.data.api.ApiClient
import com.example.data.api.AudioMode
import com.example.data.api.CharacterDto
import com.example.data.api.EpisodeItem
import com.example.data.api.HealthResponse
import com.example.data.api.RecommendationDto
import com.example.data.api.SeasonEntry
import com.example.data.api.StreamSource
import com.example.data.api.StreamingPlatformDto
import com.example.data.api.VideoItemDto
import com.example.data.api.VoiceActorDto
import com.example.data.api.WatchCandidate
import com.example.data.api.WatchResponse
import com.example.data.api.WaterfallStreamResolver
import com.example.data.api.buildSlugCandidates
import com.example.data.api.normalizeRenimeUrl
import com.example.data.api.originFromReferer
import com.example.data.local.AniVaultDatabase
import com.example.data.local.CachedAnimeEntity
import com.example.data.local.DownloadEntryEntity
import com.example.data.local.StreamCacheManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

data class CatalogSnapshot(
    val seasonName: String,
    val seasonYear: Int,
    val activeProvider: StreamSource = StreamSource.ANIMESALT,
    val usedFallback: Boolean = false,
    val newestDrops: List<AnimeSummary> = emptyList(),
    val newAnimeArrivals: List<AnimeSummary> = emptyList(),
    val mostWatchedShows: List<AnimeSummary> = emptyList(),
    val mostWatchedFilms: List<AnimeSummary> = emptyList(),
    val animeMovies: List<AnimeSummary> = emptyList(),
    val cartoonSeries: List<AnimeSummary> = emptyList(),
    val cartoonFilms: List<AnimeSummary> = emptyList(),
    val hindiDubSpotlight: List<AnimeSummary> = emptyList(),
    val seasonal: List<AnimeSummary> = emptyList(),
    val featuredBanners: List<AnimeSummary> = emptyList(),
    val genres: List<String> = emptyList(),
    val fromCache: Boolean = false
)

data class FullAnimeDetail(
    val anime: AnimeDetailDto,
    val slug: String,
    val activeProvider: StreamSource = StreamSource.ANIMESALT,
    val usedFallback: Boolean = false,
    val seasonsList: List<Int> = listOf(1),
    val episodes: List<EpisodeItem> = emptyList(),
    val seasons: List<AnimeSummary> = emptyList(),
    val recommendations: List<RecommendationDto> = emptyList(),
    val characters: List<CharacterDto> = emptyList(),
    val trailers: List<VideoItemDto> = emptyList(),
    val streamingPlatforms: List<StreamingPlatformDto> = emptyList(),
    val anilistId: Int? = null
)

class AnimeRepository(private val context: Context) {
    private val localDb = AniVaultDatabase.getInstance(context)
    private val cachedAnimeDao = localDb.cachedAnimeDao()
    private val downloadsDao = localDb.downloadsDao()
    private val streamCache = StreamCacheManager(context)

    private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val slugById = ConcurrentHashMap<Int, String>()
    private val titlesById = ConcurrentHashMap<Int, List<String>>()

    @Volatile
    var apiBaseUrl: String = ApiClient.DEFAULT_BASE_URL
        set(value) {
            field = ApiClient.sanitizeBaseUrl(value)
        }

    @Volatile
    var primaryApiUrl: String = ApiClient.VERCEL_HINDI_API_URL
        set(value) {
            field = ApiClient.sanitizeHttpsEndpoint(value, ApiClient.VERCEL_HINDI_API_URL)
        }

    @Volatile
    var backupApiUrl: String = ApiClient.PRIMARY_HINDI_API_URL
        set(value) {
            field = ApiClient.sanitizeHttpsEndpoint(value, ApiClient.PRIMARY_HINDI_API_URL)
        }

    @Volatile
    var activeProvider: StreamSource = StreamSource.ANIMESALT

    private val waterfallResolver = WaterfallStreamResolver(
        cache = streamCache,
        primaryApiUrlProvider = { primaryApiUrl },
        backupApiUrlProvider = { backupApiUrl },
        renimeBaseUrlProvider = { apiBaseUrl }
    )

    // Popular Hindi dubbed anime MAL IDs highlighted in the top carousel & spotlight
    private val hindiDubMalIds = listOf(
        52299, // Solo Leveling
        1735,  // Naruto Shippuden
        20,    // Naruto
        38000, // Demon Slayer
        40748, // Jujutsu Kaisen
        21,    // One Piece
        16498, // Attack on Titan
        44511, // Chainsaw Man
        50265, // Spy x Family
        52588, // Kaiju No. 8
        49596, // Blue Lock
        57334, // Dan Da Dan
        30276, // One Punch Man
        1535,  // Death Note
        34572, // Black Clover
        5114   // Fullmetal Alchemist: Brotherhood
    )

    init {
        downloadScope.launch { streamCache.pruneExpired() }
    }

    fun registerSlug(malId: Int, slug: String?) {
        val clean = slug?.trim().orEmpty()
        if (clean.isNotBlank()) slugById[malId] = clean
    }

    fun registerTitles(malId: Int, titles: List<String>) {
        val cleaned = titles.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleaned.isNotEmpty()) titlesById[malId] = cleaned
    }

    fun resolveKnownSlug(malId: Int): String? = slugById[malId]

    fun resolveKnownTitles(malId: Int): List<String> = titlesById[malId].orEmpty()

    private fun CachedAnimeEntity.toSummary(): AnimeSummary {
        slug?.takeIf { it.isNotBlank() }?.let { slugById[malId] = it }
        return AnimeSummary(
            malId = malId,
            anilistId = anilistId,
            slug = slug,
            title = title,
            coverImage = coverImage,
            bannerImage = bannerImage,
            description = description,
            genres = genresCsv.split(",").filter { g -> g.isNotBlank() },
            languages = listOf("Hindi"),
            episodes = episodes,
            score = score,
            format = format,
            status = status,
            hindiDubTag = hindiDubMalIds.contains(malId)
        )
    }

    fun observeCachedAnime(): Flow<List<AnimeSummary>> =
        cachedAnimeDao.observeAll().map { entities -> entities.map { it.toSummary() } }

    fun observeDownloads(): Flow<List<DownloadEntryEntity>> = downloadsDao.observeAll()

    suspend fun deleteDownload(entry: DownloadEntryEntity) = withContext(Dispatchers.IO) {
        if (entry.localFilePath.isNotBlank()) {
            runCatching { File(entry.localFilePath).delete() }
        }
        downloadsDao.deleteByKey(entry.key)
    }

    suspend fun checkHealth(): Result<HealthResponse> = Result.success(
        HealthResponse(success = true, message = "Online")
    )

    fun clearStreamCache() {
        streamCache.clearAll()
    }

    /** Admin-only live latency & HTTP probe for Priority 1, Priority 2, and Priority 3 API URLs. */
    suspend fun probeApiEndpoints(p1: String, p2: String, p3: String): String = withContext(Dispatchers.IO) {
        val targets = listOf(
            "P1" to ApiClient.sanitizeHttpsEndpoint(p1, ApiClient.VERCEL_HINDI_API_URL),
            "P2" to ApiClient.sanitizeHttpsEndpoint(p2, ApiClient.PRIMARY_HINDI_API_URL),
            "P3" to ApiClient.sanitizeBaseUrl(p3).trimEnd('/')
        )
        targets.joinToString("\n") { (label, url) ->
            val start = System.currentTimeMillis()
            val status = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", ApiClient.BROWSER_USER_AGENT)
                    .build()
                ApiClient.primaryHindiClient.newCall(req).execute().use { resp ->
                    val ms = System.currentTimeMillis() - start
                    if (resp.code in 200..499) "OK (HTTP ${resp.code} · ${ms}ms)" else "HTTP ${resp.code} (${ms}ms)"
                }
            }.getOrElse { err ->
                val ms = System.currentTimeMillis() - start
                "TIMEOUT/ERR (${ms}ms · ${err.javaClass.simpleName})"
            }
            "$label: $status"
        }
    }

    private fun currentSeason(): Pair<String, Int> {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val season = when (month) {
            in 1..3 -> "WINTER"
            in 4..6 -> "SPRING"
            in 7..9 -> "SUMMER"
            else -> "FALL"
        }
        return season to year
    }

    private fun parseMediaSummary(obj: JSONObject, forceHindiTag: Boolean = false): AnimeSummary? {
        val malId = obj.optInt("idMal", 0).takeIf { it > 0 } ?: return null
        val anilistId = obj.optInt("id", 0).takeIf { it > 0 }
        val titleObj = obj.optJSONObject("title")
        val romaji = titleObj?.optString("romaji")?.takeIf { it.isNotBlank() && it != "null" }.orEmpty()
        val english = titleObj?.optString("english")?.takeIf { it.isNotBlank() && it != "null" }
        val displayTitle = english ?: romaji.ifBlank { "Anime #$malId" }

        val coverObj = obj.optJSONObject("coverImage")
        val cover = coverObj?.optString("extraLarge")?.takeIf { SafeUrl.isValidHttps(it) }
            ?: coverObj?.optString("large")?.takeIf { SafeUrl.isValidHttps(it) }
            ?: coverObj?.optString("medium")?.takeIf { SafeUrl.isValidHttps(it) }
            ?: return null
        val banner = obj.optString("bannerImage").takeIf { SafeUrl.isValidHttps(it) }

        val nextAirEp = obj.optJSONObject("nextAiringEpisode")?.optInt("episode", 0) ?: 0
        val totalEps = obj.optInt("episodes", 0)
        val releasedEps = when {
            nextAirEp > 1 -> nextAirEp - 1
            totalEps > 0 -> totalEps
            else -> null
        }

        val genresArr = obj.optJSONArray("genres") ?: JSONArray()
        val genres = (0 until genresArr.length()).mapNotNull { i ->
            genresArr.optString(i).takeIf { it.isNotBlank() }
        }
        val avgScore = obj.optInt("averageScore", 0).takeIf { it > 0 }?.let { it / 10.0 }
        val format = obj.optString("format").takeIf { it.isNotBlank() && it != "null" }
        val status = obj.optString("status").takeIf { it.isNotBlank() && it != "null" }
        val desc = SafeUrl.stripHtml(obj.optString("description").takeIf { it != "null" })

        val slug = displayTitle.lowercase()
            .replace(Regex("['’`\"]"), "")
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
        registerSlug(malId, slug)
        registerTitles(malId, listOfNotNull(english, romaji))

        return AnimeSummary(
            malId = malId,
            anilistId = anilistId,
            slug = slug,
            title = romaji.ifBlank { displayTitle },
            titleEnglish = english,
            coverImage = cover,
            bannerImage = banner,
            description = desc,
            genres = genres,
            languages = listOf("Hindi"),
            episodes = releasedEps,
            episodeBadge = releasedEps?.let { "$it EP" },
            score = avgScore,
            format = format,
            status = status,
            hindiDubTag = forceHindiTag || hindiDubMalIds.contains(malId)
        )
    }

    /**
     * Loads home catalog exclusively from AniList GraphQL (ZERO Render server calls!).
     * Strictly lazy: never pre-fetches any stream/embed URLs.
     */
    suspend fun syncCatalog(preferredProvider: StreamSource = activeProvider): Result<CatalogSnapshot> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (seasonName, seasonYear) = currentSeason()
                val query = """
                    query (${'$'}season: MediaSeason, ${'$'}year: Int, ${'$'}hindiIds: [Int]) {
                      hindiSpotlight: Page(page: 1, perPage: 20) {
                        media(type: ANIME, idMal_in: ${'$'}hindiIds, sort: POPULARITY_DESC, isAdult: false) {
                          id idMal title { romaji english } description(asHtml: false)
                          bannerImage coverImage { extraLarge large medium }
                          genres episodes nextAiringEpisode { episode } averageScore format status
                        }
                      }
                      trending: Page(page: 1, perPage: 20) {
                        media(type: ANIME, sort: TRENDING_DESC, isAdult: false) {
                          id idMal title { romaji english } description(asHtml: false)
                          bannerImage coverImage { extraLarge large medium }
                          genres episodes nextAiringEpisode { episode } averageScore format status
                        }
                      }
                      seasonal: Page(page: 1, perPage: 20) {
                        media(type: ANIME, season: ${'$'}season, seasonYear: ${'$'}year, sort: POPULARITY_DESC, isAdult: false) {
                          id idMal title { romaji english } description(asHtml: false)
                          bannerImage coverImage { extraLarge large medium }
                          genres episodes nextAiringEpisode { episode } averageScore format status
                        }
                      }
                      movies: Page(page: 1, perPage: 16) {
                        media(type: ANIME, format: MOVIE, sort: POPULARITY_DESC, isAdult: false) {
                          id idMal title { romaji english } description(asHtml: false)
                          bannerImage coverImage { extraLarge large medium }
                          genres episodes averageScore format status
                        }
                      }
                    }
                """.trimIndent()

                val data = AniListClient.executeQuery(
                    query,
                    mapOf("season" to seasonName, "year" to seasonYear, "hindiIds" to hindiDubMalIds)
                )

                fun extractList(key: String, forceHindi: Boolean = false): List<AnimeSummary> {
                    val media = data.optJSONObject(key)?.optJSONArray("media") ?: return emptyList()
                    return (0 until media.length()).mapIndexedNotNull { idx, i ->
                        val item = parseMediaSummary(media.optJSONObject(i) ?: return@mapIndexedNotNull null, forceHindi)
                        if (key == "trending") item?.copy(rank = idx + 1) else item
                    }
                }

                val spotlight = extractList("hindiSpotlight", forceHindi = true)
                val trending = extractList("trending")
                val seasonal = extractList("seasonal")
                val movies = extractList("movies")
                val allCombined = (spotlight + trending + seasonal + movies).distinctBy { it.malId }

                val featured = (
                    spotlight.filter { !it.bannerImage.isNullOrBlank() }.take(5) +
                        trending.filter { !it.bannerImage.isNullOrBlank() }.take(3)
                    ).distinctBy { it.malId }.ifEmpty { allCombined.take(6) }

                val now = System.currentTimeMillis()
                if (allCombined.isNotEmpty()) {
                    cachedAnimeDao.upsertAll(
                        allCombined.map {
                            CachedAnimeEntity(
                                malId = it.malId,
                                anilistId = it.anilistId,
                                slug = it.slug,
                                title = it.displayTitle,
                                coverImage = it.coverImage,
                                bannerImage = it.bannerImage,
                                description = it.description,
                                genresCsv = it.genres.joinToString(","),
                                episodes = it.episodes,
                                score = it.score,
                                format = it.format,
                                status = it.status,
                                syncedAtMs = now
                            )
                        }
                    )
                }

                CatalogSnapshot(
                    seasonName = seasonName,
                    seasonYear = seasonYear,
                    newestDrops = seasonal,
                    newAnimeArrivals = seasonal.reversed().take(16),
                    mostWatchedShows = trending,
                    mostWatchedFilms = movies.take(10),
                    animeMovies = movies,
                    hindiDubSpotlight = spotlight,
                    seasonal = allCombined,
                    featuredBanners = featured,
                    genres = (listOf("All", "Hindi Dubs", "Movies") + allCombined.flatMap { it.genres }.distinct().sorted()).distinct()
                )
            }
        }

    /**
     * Searches AniList GraphQL with 60-minute cache (ZERO Render server calls!).
     */
    suspend fun searchAnime(query: String, limit: Int = 24): Result<List<AnimeSummary>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val trimmed = query.trim()
                if (trimmed.isBlank()) return@runCatching emptyList()

                val cacheKey = StreamCacheManager.searchKey(trimmed)
                streamCache.get(cacheKey)?.let { raw ->
                    val arr = JSONArray(raw)
                    val cached = (0 until arr.length()).mapNotNull { i ->
                        parseMediaSummary(arr.optJSONObject(i) ?: return@mapNotNull null)
                    }
                    if (cached.isNotEmpty()) return@runCatching cached
                }

                val gql = """
                    query (${'$'}search: String, ${'$'}perPage: Int) {
                      Page(page: 1, perPage: ${'$'}perPage) {
                        media(type: ANIME, search: ${'$'}search, sort: POPULARITY_DESC, isAdult: false) {
                          id idMal title { romaji english } description(asHtml: false)
                          bannerImage coverImage { extraLarge large medium }
                          genres episodes nextAiringEpisode { episode } averageScore format status
                        }
                      }
                    }
                """.trimIndent()
                val data = AniListClient.executeQuery(gql, mapOf("search" to trimmed, "perPage" to limit))
                val mediaArr = data.optJSONObject("Page")?.optJSONArray("media") ?: JSONArray()
                streamCache.put(cacheKey, mediaArr.toString(), StreamCacheManager.DEFAULT_TTL_MS)

                val remote = (0 until mediaArr.length()).mapNotNull { i ->
                    parseMediaSummary(mediaArr.optJSONObject(i) ?: return@mapNotNull null)
                }
                if (remote.isNotEmpty()) {
                    remote
                } else {
                    cachedAnimeDao.searchByTitle(trimmed, limit).map { it.toSummary() }
                }
            }
        }

    suspend fun getSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        cachedAnimeDao.searchByTitle(trimmed, 8).map { it.title }.distinct()
    }

    /**
     * Fetches complete anime metadata and FULL released episode list (e.g. all 398+ episodes!)
     * exclusively from AniList GraphQL with 60-minute caching. Zero Render server load!
     */
    suspend fun getAnimeDetail(malId: Int, slugHint: String? = null): Result<FullAnimeDetail> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cacheKey = StreamCacheManager.detailKey(malId)
                val cachedRaw = streamCache.get(cacheKey)
                val media = if (cachedRaw != null) {
                    JSONObject(cachedRaw)
                } else {
                    val gql = """
                        query (${'$'}malId: Int) {
                          Media(idMal: ${'$'}malId, type: ANIME) {
                            id idMal title { romaji english native } description(asHtml: false)
                            coverImage { extraLarge large medium } bannerImage
                            genres episodes nextAiringEpisode { episode } duration averageScore format status
                            season seasonYear startDate { year month day }
                            studios(isMain: true) { nodes { name } }
                            trailer { id site }
                            streamingEpisodes { title thumbnail }
                            recommendations(perPage: 12, sort: RATING_DESC) {
                              nodes {
                                rating
                                mediaRecommendation {
                                  id idMal title { romaji english } coverImage { large medium }
                                }
                              }
                            }
                            characters(perPage: 12, sort: ROLE) {
                              edges {
                                role
                                node { id name { full } image { large medium } }
                                voiceActors(language: JAPANESE) { id name { full } languageV2 }
                              }
                            }
                          }
                        }
                    """.trimIndent()
                    val obj = AniListClient.executeQuery(gql, mapOf("malId" to malId))
                        .optJSONObject("Media")
                        ?: error("Anime details unavailable.")
                    streamCache.put(cacheKey, obj.toString(), StreamCacheManager.DEFAULT_TTL_MS)
                    obj
                }

                val titleObj = media.optJSONObject("title")
                val romaji = titleObj?.optString("romaji")?.takeIf { it.isNotBlank() && it != "null" }.orEmpty()
                val english = titleObj?.optString("english")?.takeIf { it.isNotBlank() && it != "null" }
                val native = titleObj?.optString("native")?.takeIf { it.isNotBlank() && it != "null" }
                val displayTitle = english ?: romaji.ifBlank { "Anime #$malId" }

                val slug = slugHint?.takeIf { it.isNotBlank() }
                    ?: slugById[malId]
                    ?: displayTitle.lowercase()
                        .replace(Regex("['’`\"]"), "")
                        .replace(Regex("[^a-z0-9]+"), "-")
                        .trim('-')
                registerSlug(malId, slug)
                registerTitles(malId, listOfNotNull(english, romaji))

                // Map streaming episode titles/thumbnails if AniList provides them
                val streamingEpsArr = media.optJSONArray("streamingEpisodes") ?: JSONArray()
                val streamingMap = mutableMapOf<Int, Pair<String, String?>>()
                var maxStreamingEp = 0
                for (i in 0 until streamingEpsArr.length()) {
                    val se = streamingEpsArr.optJSONObject(i) ?: continue
                    val seTitle = se.optString("title")
                    val epNum = Regex("Episode\\s*(\\d+)", RegexOption.IGNORE_CASE)
                        .find(seTitle)?.groupValues?.get(1)?.toIntOrNull() ?: continue
                    if (epNum > maxStreamingEp) maxStreamingEp = epNum
                    val cleanTitle = seTitle.substringAfter(" - ", seTitle).trim().ifBlank { "Episode $epNum" }
                    val thumb = se.optString("thumbnail").takeIf { SafeUrl.isValidHttps(it) }
                    streamingMap[epNum] = cleanTitle to thumb
                }

                // Complete released episode count (handles ongoing long-running series accurately!)
                val nextAiringEp = media.optJSONObject("nextAiringEpisode")?.optInt("episode", 0) ?: 0
                val totalPlanned = media.optInt("episodes", 0)
                val releasedCount = when {
                    nextAiringEp > 1 -> maxOf(nextAiringEp - 1, maxStreamingEp)
                    totalPlanned > 0 -> maxOf(totalPlanned, maxStreamingEp)
                    maxStreamingEp > 0 -> maxStreamingEp
                    else -> 1
                }

                val epList = (1..releasedCount).map { num ->
                    val meta = streamingMap[num]
                    EpisodeItem(
                        number = num,
                        season = 1,
                        title = meta?.first ?: "Episode $num",
                        thumbnail = meta?.second,
                        watchSlug = "$slug-1x$num"
                    )
                }

                val coverObj = media.optJSONObject("coverImage")
                val poster = coverObj?.optString("extraLarge")?.takeIf { SafeUrl.isValidHttps(it) }
                    ?: coverObj?.optString("large")?.takeIf { SafeUrl.isValidHttps(it) }
                    ?: coverObj?.optString("medium")?.takeIf { SafeUrl.isValidHttps(it) }
                val backdrop = media.optString("bannerImage").takeIf { SafeUrl.isValidHttps(it) } ?: poster

                val genresArr = media.optJSONArray("genres") ?: JSONArray()
                val genres = (0 until genresArr.length()).mapNotNull { genresArr.optString(it).takeIf { g -> g.isNotBlank() } }

                val studiosArr = media.optJSONObject("studios")?.optJSONArray("nodes") ?: JSONArray()
                val studios = (0 until studiosArr.length()).mapNotNull { studiosArr.optJSONObject(it)?.optString("name")?.takeIf { s -> s.isNotBlank() } }

                val startDate = media.optJSONObject("startDate")
                val aired = startDate?.let { d ->
                    listOf(d.optInt("year"), d.optInt("month"), d.optInt("day")).filter { it > 0 }.joinToString("-")
                        .takeIf { it.isNotBlank() }
                }

                val detailDto = AnimeDetailDto(
                    malId = malId,
                    slug = slug,
                    title = romaji.ifBlank { displayTitle },
                    titleEnglish = english,
                    titleJapanese = native,
                    synopsis = SafeUrl.stripHtml(media.optString("description").takeIf { it != "null" }),
                    type = media.optString("format").takeIf { it.isNotBlank() && it != "null" },
                    episodes = releasedCount,
                    status = media.optString("status").takeIf { it.isNotBlank() && it != "null" },
                    aired = aired,
                    duration = media.optInt("duration", 0).takeIf { it > 0 }?.let { "$it min" },
                    score = media.optInt("averageScore", 0).takeIf { it > 0 }?.let { it / 10.0 },
                    genres = genres,
                    languages = listOf("Hindi"),
                    studios = studios,
                    poster = poster,
                    cover = backdrop
                )

                val recNodes = media.optJSONObject("recommendations")?.optJSONArray("nodes") ?: JSONArray()
                val recs = (0 until recNodes.length()).mapNotNull { i ->
                    val node = recNodes.optJSONObject(i) ?: return@mapNotNull null
                    val r = node.optJSONObject("mediaRecommendation") ?: return@mapNotNull null
                    val rMal = r.optInt("idMal", 0).takeIf { it > 0 } ?: return@mapNotNull null
                    val rTitleObj = r.optJSONObject("title")
                    val rTitle = rTitleObj?.optString("english")?.takeIf { it.isNotBlank() && it != "null" }
                        ?: rTitleObj?.optString("romaji")?.takeIf { it.isNotBlank() && it != "null" }
                    val rCover = r.optJSONObject("coverImage")
                    RecommendationDto(
                        animeId = rMal,
                        title = rTitle,
                        image = rCover?.optString("large")?.takeIf { SafeUrl.isValidHttps(it) }
                            ?: rCover?.optString("medium")?.takeIf { SafeUrl.isValidHttps(it) },
                        votes = node.optInt("rating", 0)
                    )
                }

                val charEdges = media.optJSONObject("characters")?.optJSONArray("edges") ?: JSONArray()
                val chars = (0 until charEdges.length()).mapNotNull { i ->
                    val edge = charEdges.optJSONObject(i) ?: return@mapNotNull null
                    val node = edge.optJSONObject("node") ?: return@mapNotNull null
                    val vas = edge.optJSONArray("voiceActors") ?: JSONArray()
                    CharacterDto(
                        characterId = node.optInt("id"),
                        name = node.optJSONObject("name")?.optString("full"),
                        image = node.optJSONObject("image")?.optString("large")
                            ?: node.optJSONObject("image")?.optString("medium"),
                        role = edge.optString("role"),
                        voiceActors = (0 until vas.length()).mapNotNull { v ->
                            val va = vas.optJSONObject(v) ?: return@mapNotNull null
                            VoiceActorDto(
                                peopleId = va.optInt("id"),
                                name = va.optJSONObject("name")?.optString("full"),
                                language = va.optString("languageV2")
                            )
                        }
                    )
                }

                val trailerObj = media.optJSONObject("trailer")
                val trailers = listOfNotNull(
                    trailerObj?.takeIf { it.optString("site").equals("youtube", true) }
                        ?.optString("id")?.takeIf { it.isNotBlank() && it != "null" }
                        ?.let { ytId ->
                            VideoItemDto(
                                label = "Official Trailer",
                                youtubeId = ytId,
                                embedUrl = "https://www.youtube.com/watch?v=$ytId"
                            )
                        }
                )

                FullAnimeDetail(
                    anime = detailDto,
                    slug = slug,
                    seasonsList = listOf(1),
                    episodes = epList,
                    recommendations = recs,
                    characters = chars,
                    trailers = trailers,
                    anilistId = media.optInt("id", 0).takeIf { it > 0 }
                )
            }
        }

    /**
     * Strict lazy resolver called ONLY when the user explicitly clicks an episode.
     * Silently runs 3-tier waterfall (all with strict 6s timeout):
     *   P1: hindi-dub-api.vercel.app (zero cold start)
     *   P2: hindi-dub-api-nk.onrender.com
     *   P3a: renime-api (?provider=animesalt)
     *   P3b: renime-api (?provider=watchanimeworld)
     * Cached in memory + persistent cache for 60 minutes.
     */
    suspend fun resolveHindiStream(
        malId: Int,
        titles: List<String>,
        season: Int,
        episode: Int,
        isMovie: Boolean = false,
        slugHint: String? = null,
        bypassCache: Boolean = false
    ): Result<WatchResponse> = waterfallResolver.resolve(
        malId = malId,
        titles = (titles + resolveKnownTitles(malId)).distinct(),
        season = season,
        episode = episode,
        isMovie = isMovie,
        slugHint = slugHint ?: resolveKnownSlug(malId),
        bypassCache = bypassCache
    )

    private fun extractBaseSlugs(
        malId: Int,
        titles: List<String>,
        slugHint: String?
    ): List<String> {
        val mergedTitles = (titles + resolveKnownTitles(malId)).distinct()
        val raw = buildSlugCandidates(
            titles = mergedTitles,
            season = 1,
            episode = 1,
            explicitSlug = slugHint ?: resolveKnownSlug(malId)
        )
        return raw.map { candidate ->
            candidate.replace(Regex("-\\d+x\\d+$"), "")
        }.filter { it.isNotBlank() }.distinct().take(4)
    }

    /**
     * Fetches the available Season list for the watch screen Season Selector.
     * Checks 60-min cache first, then silently queries Renime /api/info/{slug}
     * (6s timeout) and combines with AniList episode count so Season 1 is always available.
     */
    suspend fun getSeasonsForAnime(
        malId: Int,
        titles: List<String>,
        slugHint: String? = null,
        defaultEpisodeCount: Int = 1
    ): List<SeasonEntry> = withContext(Dispatchers.IO) {
        val cacheKey = StreamCacheManager.seasonsKey(malId)
        streamCache.get(cacheKey)?.let { raw ->
            decodeSeasons(raw)?.takeIf { it.isNotEmpty() }?.let { return@withContext it }
        }

        val fallbackEpCount = defaultEpisodeCount.coerceAtLeast(1)
        val baseSlugs = extractBaseSlugs(malId, titles, slugHint)
        val renimeBase = ApiClient.sanitizeBaseUrl(apiBaseUrl).trimEnd('/')
        val providers = listOf(StreamSource.WATCHANIMEWORLD, StreamSource.ANIMESALT)

        var resolvedSlug: String? = baseSlugs.firstOrNull()
        var foundSeasons: List<Int> = emptyList()
        var apiEpisodeCountBySeason = mutableMapOf<Int, Int>()

        outer@ for (provider in providers) {
            for (slug in baseSlugs) {
                val info = fetchRenimeInfoQuietly(renimeBase, slug, provider) ?: continue
                val seasons = (info.optJSONArray("seasonsList") ?: info.optJSONArray("seasons"))
                    ?.let { arr ->
                        (0 until arr.length()).mapNotNull { i ->
                            arr.optInt(i, -1).takeIf { it > 0 }
                        }.distinct().sorted()
                    }.orEmpty()
                val epsArr = info.optJSONArray("episodesList")
                if (epsArr != null) {
                    for (i in 0 until epsArr.length()) {
                        val epObj = epsArr.optJSONObject(i) ?: continue
                        val sNum = epObj.optString("season").toIntOrNull()
                            ?: epObj.optInt("season", 1)
                        apiEpisodeCountBySeason[sNum] = (apiEpisodeCountBySeason[sNum] ?: 0) + 1
                    }
                }
                if (seasons.isNotEmpty()) {
                    resolvedSlug = info.optString("id").takeIf { it.isNotBlank() && it != "null" } ?: slug
                    registerSlug(malId, resolvedSlug)
                    foundSeasons = seasons
                    break@outer
                }
            }
        }

        val result = if (foundSeasons.isNotEmpty()) {
            foundSeasons.map { sNum ->
                val count = apiEpisodeCountBySeason[sNum]
                    ?: if (sNum == 1) fallbackEpCount else 1
                SeasonEntry(
                    seasonNumber = sNum,
                    label = "Season $sNum",
                    episodeCount = count.coerceAtLeast(1),
                    malId = malId,
                    slug = resolvedSlug,
                    isFromApi = true
                )
            }
        } else {
            listOf(
                SeasonEntry(
                    seasonNumber = 1,
                    label = "Season 1",
                    episodeCount = fallbackEpCount,
                    malId = malId,
                    slug = resolvedSlug,
                    isFromApi = false
                )
            )
        }

        // Also seed Season 1 cache count from AniList detail cache if available
        streamCache.put(cacheKey, encodeSeasons(result), StreamCacheManager.DEFAULT_TTL_MS)
        result
    }

    /**
     * Dynamically fetches ONLY the selected season's episodes (cached 60 min).
     * Never hits any server if already cached; gracefully falls back to clean numbered episodes.
     */
    suspend fun getEpisodesForSeason(
        malId: Int,
        season: Int,
        titles: List<String>,
        slugHint: String? = null,
        fallbackCount: Int = 1
    ): List<EpisodeItem> = withContext(Dispatchers.IO) {
        val safeSeason = season.coerceAtLeast(1)
        val cacheKey = StreamCacheManager.seasonEpisodesKey(malId, safeSeason)
        streamCache.get(cacheKey)?.let { raw ->
            decodeEpisodes(raw)?.takeIf { it.isNotEmpty() }?.let { return@withContext it }
        }

        val baseSlugs = extractBaseSlugs(malId, titles, slugHint)
        val renimeBase = ApiClient.sanitizeBaseUrl(apiBaseUrl).trimEnd('/')
        val providers = listOf(StreamSource.WATCHANIMEWORLD, StreamSource.ANIMESALT)

        var parsed: List<EpisodeItem> = emptyList()
        outer@ for (provider in providers) {
            for (slug in baseSlugs) {
                val eps = fetchRenimeSeasonEpisodesQuietly(renimeBase, slug, safeSeason, provider)
                if (eps.isNotEmpty()) {
                    parsed = eps
                    break@outer
                }
            }
        }

        val finalEpisodes = if (parsed.isNotEmpty()) {
            parsed
        } else {
            val baseSlug = baseSlugs.firstOrNull() ?: malId.toString()
            // For Season 1, pull AniList streaming episode titles/thumbnails if already cached
            val anilistMeta = if (safeSeason == 1) {
                readCachedAniListEpisodeMeta(malId)
            } else {
                emptyMap()
            }
            val count = maxOf(fallbackCount.coerceAtLeast(1), anilistMeta.keys.maxOrNull() ?: 1)
            (1..count).map { num ->
                val meta = anilistMeta[num]
                EpisodeItem(
                    number = num,
                    season = safeSeason,
                    title = meta?.first ?: "Episode $num",
                    thumbnail = meta?.second,
                    watchSlug = "$baseSlug-${safeSeason}x$num"
                )
            }
        }

        streamCache.put(cacheKey, encodeEpisodes(finalEpisodes), StreamCacheManager.DEFAULT_TTL_MS)
        finalEpisodes
    }

    private fun fetchRenimeInfoQuietly(baseUrl: String, slug: String, provider: StreamSource): JSONObject? {
        return runCatching {
            val req = Request.Builder()
                .url("$baseUrl/api/info/$slug?provider=${provider.key}")
                .header("Accept", "application/json")
                .header("User-Agent", ApiClient.BROWSER_USER_AGENT)
                .build()
            ApiClient.waterfallClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                val root = JSONObject(body)
                if (!root.optBoolean("success", false)) return null
                root.optJSONObject("data")
            }
        }.getOrNull()
    }

    private fun fetchRenimeSeasonEpisodesQuietly(
        baseUrl: String,
        slug: String,
        season: Int,
        provider: StreamSource
    ): List<EpisodeItem> {
        return runCatching {
            val req = Request.Builder()
                .url("$baseUrl/api/episodes/$slug/$season?provider=${provider.key}")
                .header("Accept", "application/json")
                .header("User-Agent", ApiClient.BROWSER_USER_AGENT)
                .build()
            ApiClient.waterfallClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string().orEmpty()
                val root = JSONObject(body)
                if (!root.optBoolean("success", false)) return emptyList()
                val data = root.optJSONObject("data") ?: return emptyList()
                val epsArr = data.optJSONArray("episodes") ?: return emptyList()
                val items = (0 until epsArr.length()).mapNotNull { i ->
                    val obj = epsArr.optJSONObject(i) ?: return@mapNotNull null
                    val epNum = obj.optString("episode").toIntOrNull()
                        ?: obj.optInt("episode", -1).takeIf { it > 0 }
                        ?: (i + 1)
                    val epSlug = obj.optString("id").takeIf { it.isNotBlank() && it != "null" }
                        ?: "$slug-${season}x$epNum"
                    val epTitle = obj.optString("title").takeIf { it.isNotBlank() && it != "null" }
                        ?: "Episode $epNum"
                    val epImg = normalizeRenimeUrl(obj.optString("image").takeIf { it != "null" }, provider)
                    EpisodeItem(
                        number = epNum,
                        season = season,
                        title = epTitle,
                        thumbnail = epImg,
                        watchSlug = epSlug
                    )
                }.distinctBy { it.number }.sortedBy { it.number }
                items
            }
        }.getOrDefault(emptyList())
    }

    private fun readCachedAniListEpisodeMeta(malId: Int): Map<Int, Pair<String, String?>> {
        val raw = streamCache.get(StreamCacheManager.detailKey(malId)) ?: return emptyMap()
        return runCatching {
            val media = JSONObject(raw)
            val arr = media.optJSONArray("streamingEpisodes") ?: return emptyMap()
            val map = mutableMapOf<Int, Pair<String, String?>>()
            for (i in 0 until arr.length()) {
                val se = arr.optJSONObject(i) ?: continue
                val seTitle = se.optString("title")
                val epNum = Regex("Episode\\s*(\\d+)", RegexOption.IGNORE_CASE)
                    .find(seTitle)?.groupValues?.get(1)?.toIntOrNull() ?: continue
                val cleanTitle = seTitle.substringAfter(" - ", seTitle).trim().ifBlank { "Episode $epNum" }
                val thumb = se.optString("thumbnail").takeIf { SafeUrl.isValidHttps(it) }
                map[epNum] = cleanTitle to thumb
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun encodeSeasons(list: List<SeasonEntry>): String {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(
                JSONObject()
                    .put("seasonNumber", s.seasonNumber)
                    .put("label", s.label)
                    .put("episodeCount", s.episodeCount)
                    .put("malId", s.malId ?: 0)
                    .put("slug", s.slug.orEmpty())
                    .put("isFromApi", s.isFromApi)
            )
        }
        return arr.toString()
    }

    private fun decodeSeasons(raw: String): List<SeasonEntry>? = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            SeasonEntry(
                seasonNumber = o.optInt("seasonNumber", 1).coerceAtLeast(1),
                label = o.optString("label", "Season ${o.optInt("seasonNumber", 1)}"),
                episodeCount = o.optInt("episodeCount", 1).coerceAtLeast(1),
                malId = o.optInt("malId", 0).takeIf { it > 0 },
                slug = o.optString("slug").takeIf { it.isNotBlank() },
                isFromApi = o.optBoolean("isFromApi", false)
            )
        }
    }.getOrNull()

    private fun encodeEpisodes(list: List<EpisodeItem>): String {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(
                JSONObject()
                    .put("number", e.number)
                    .put("season", e.season)
                    .put("title", e.title)
                    .put("thumbnail", e.thumbnail.orEmpty())
                    .put("watchSlug", e.watchSlug.orEmpty())
            )
        }
        return arr.toString()
    }

    private fun decodeEpisodes(raw: String): List<EpisodeItem>? = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            EpisodeItem(
                number = o.optInt("number", i + 1),
                season = o.optInt("season", 1),
                title = o.optString("title", "Episode ${i + 1}"),
                thumbnail = o.optString("thumbnail").takeIf { SafeUrl.isValidHttps(it) },
                watchSlug = o.optString("watchSlug").takeIf { it.isNotBlank() }
            )
        }
    }.getOrNull()

    fun startAuthorizedDownload(
        malId: Int,
        anilistId: Int?,
        animeTitle: String,
        coverImage: String,
        episodeNumber: Int,
        episodeTitle: String,
        audioMode: AudioMode,
        directCandidateOverride: WatchCandidate? = null,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val key = "mal_${malId}_ep_${episodeNumber}"
        downloadScope.launch {
            runCatching {
                val chosenCandidate = directCandidateOverride?.takeIf {
                    SafeUrl.isValidHttps(it.url) && !it.isEmbed
                } ?: error("Press Play briefly to prepare the download file, or use Open Download Link.")

                val downloadUrl = chosenCandidate.url
                val dir = File(context.filesDir, "downloads").apply { mkdirs() }
                val isHls = !chosenCandidate.isMp4 && downloadUrl.contains(".m3u8", ignoreCase = true)
                val extension = if (isHls) "m3u8" else "mp4"
                val outFile = File(dir, "$key.$extension")

                val initial = DownloadEntryEntity(
                    key = key,
                    malId = malId,
                    animeTitle = animeTitle,
                    coverImage = coverImage,
                    episodeNumber = episodeNumber,
                    episodeTitle = episodeTitle,
                    audioType = audioMode.key,
                    localFilePath = outFile.absolutePath,
                    fileSizeBytes = 0L,
                    status = "DOWNLOADING",
                    progressPercent = 2,
                    createdAtMs = System.currentTimeMillis()
                )
                downloadsDao.upsert(initial)

                val reqBuilder = Request.Builder()
                    .url(downloadUrl)
                    .header("User-Agent", ApiClient.BROWSER_USER_AGENT)
                if (!chosenCandidate.noReferrer) {
                    chosenCandidate.referer?.takeIf { it.startsWith("https://") }?.let { ref ->
                        reqBuilder.header("Referer", ref)
                        originFromReferer(ref)?.let { reqBuilder.header("Origin", it) }
                    }
                }

                ApiClient.downloadClient.newCall(reqBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful) error("Download HTTP ${response.code}")
                    val body = response.body ?: error("Empty download response")
                    val total = body.contentLength()
                    if (!isHls && total in 1L..2_000_000L) {
                        error("Skipped small/ad clip (${total / 1024} KB)")
                    }
                    var readTotal = 0L
                    outFile.outputStream().use { out ->
                        body.byteStream().use { input ->
                            val buf = ByteArray(32 * 1024)
                            var n: Int
                            var lastPct = 2
                            while (input.read(buf).also { n = it } != -1) {
                                out.write(buf, 0, n)
                                readTotal += n
                                if (total > 0L) {
                                    val pct = ((readTotal * 100L) / total).toInt().coerceIn(2, 99)
                                    if (pct >= lastPct + 2) {
                                        lastPct = pct
                                        downloadsDao.upsert(initial.copy(fileSizeBytes = readTotal, progressPercent = pct))
                                    }
                                }
                            }
                        }
                    }
                    downloadsDao.upsert(
                        initial.copy(
                            fileSizeBytes = readTotal,
                            status = "COMPLETED",
                            progressPercent = 100
                        )
                    )
                    val mb = String.format("%.1f MB", readTotal / (1024.0 * 1024.0))
                    onResult(true, "Saved Ep $episodeNumber ($mb) for offline watch!")
                }
            }.onFailure { err ->
                downloadsDao.upsert(
                    DownloadEntryEntity(
                        key = key,
                        malId = malId,
                        animeTitle = animeTitle,
                        coverImage = coverImage,
                        episodeNumber = episodeNumber,
                        episodeTitle = episodeTitle,
                        audioType = audioMode.key,
                        localFilePath = "",
                        fileSizeBytes = 0L,
                        status = "FAILED",
                        progressPercent = 0,
                        createdAtMs = System.currentTimeMillis()
                    )
                )
                onResult(false, "Download failed: ${err.localizedMessage ?: "error"}")
            }
        }
    }
}

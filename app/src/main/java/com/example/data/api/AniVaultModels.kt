package com.example.data.api

import com.squareup.moshi.JsonClass

/**
 * Multi-provider support for Renime API (https://renime-api-7z3a.onrender.com).
 * Supports automatic fallback between AnimeSalt (default) and WatchAnimeWorld.
 */
enum class StreamSource(val key: String, val label: String, val badge: String, val siteOrigin: String) {
    ANIMESALT("animesalt", "AnimeSalt", "DEFAULT", "https://animesalt.cx"),
    WATCHANIMEWORLD("watchanimeworld", "WatchAnimeWorld", "MULTI-DUB", "https://watchanimeworld.one");

    val other: StreamSource
        get() = if (this == ANIMESALT) WATCHANIMEWORLD else ANIMESALT

    companion object {
        fun fromKey(key: String?): StreamSource = when (key?.lowercase()?.trim()) {
            "watchanimeworld", "waw", "animeworld", "awi" -> WATCHANIMEWORLD
            else -> ANIMESALT
        }
    }
}

enum class AudioMode(val key: String, val label: String, val shortLabel: String, val apiType: String) {
    HINDI("hindi", "Hindi Dub", "HINDI", "dub"),
    TAMIL("tamil", "Tamil Dub", "TAMIL", "dub"),
    TELUGU("telugu", "Telugu Dub", "TELUGU", "dub"),
    DUB("dub", "Eng Dub", "ENG", "dub"),
    SUB("sub", "JP Sub", "SUB", "sub");

    companion object {
        fun fromKey(key: String?): AudioMode =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: HINDI
    }
}

fun slugToStableId(slug: String): Int =
    (slug.lowercase().trim().hashCode() and 0x3FFFFFFF) + 1_000_000

fun normalizeRenimeUrl(raw: String?, provider: StreamSource): String? {
    val clean = raw?.trim().orEmpty()
    if (clean.isBlank()) return null
    return when {
        clean.startsWith("https://", ignoreCase = true) -> clean
        clean.startsWith("http://", ignoreCase = true) -> clean.replaceFirst("http://", "https://", ignoreCase = true)
        clean.startsWith("//") -> "https:$clean"
        clean.startsWith("/") -> "${provider.siteOrigin}$clean"
        else -> null
    }
}

fun originFromReferer(referer: String?): String? {
    val clean = referer?.trim().orEmpty()
    if (!clean.startsWith("https://", ignoreCase = true) &&
        !clean.startsWith("http://", ignoreCase = true)
    ) {
        return null
    }
    val schemeEnd = clean.indexOf("://") + 3
    val pathStart = clean.indexOf('/', startIndex = schemeEnd)
    return if (pathStart == -1) clean else clean.substring(0, pathStart)
}

/**
 * Generates clean episode slug candidates from anime titles (e.g.
 * "Demon Slayer: Kimetsu no Yaiba" -> ["demon-slayer-kimetsu-no-yaiba-1x1", "demon-slayer-1x1"]).
 */
fun buildSlugCandidates(
    titles: List<String>,
    season: Int,
    episode: Int,
    explicitSlug: String? = null
): List<String> {
    val safeSeason = season.coerceAtLeast(1)
    val safeEpisode = episode.coerceAtLeast(1)
    val baseSlugs = linkedSetOf<String>()

    fun slugify(raw: String): String =
        raw.lowercase()
            .replace(Regex("['’`\"]"), "")
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')

    explicitSlug?.trim()?.takeIf { it.isNotBlank() }?.let { explicit ->
        val cleaned = explicit.lowercase().trim()
        if (Regex("-\\d+x\\d+$").containsMatchIn(cleaned)) {
            val prefix = cleaned.substringBeforeLast('-')
            baseSlugs.add(prefix)
        } else {
            baseSlugs.add(slugify(cleaned))
        }
    }

    for (raw in titles) {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) continue
        // Try full title
        val full = slugify(trimmed)
        if (full.isNotBlank()) baseSlugs.add(full)
        // Try portion before colon (e.g. "Demon Slayer: Kimetsu no Yaiba" -> "demon-slayer")
        if (trimmed.contains(":")) {
            val beforeColon = slugify(trimmed.substringBefore(":"))
            if (beforeColon.isNotBlank()) baseSlugs.add(beforeColon)
        }
        // Strip season/part suffixes (e.g. "Jujutsu Kaisen Season 2" -> "jujutsu-kaisen")
        val noSeason = slugify(
            trimmed.replace(Regex("\\b(season|part|cour)\\s*\\d+\\b", RegexOption.IGNORE_CASE), "")
        )
        if (noSeason.isNotBlank()) baseSlugs.add(noSeason)
    }

    val result = linkedSetOf<String>()
    explicitSlug?.trim()?.takeIf { Regex("-\\d+x\\d+$").containsMatchIn(it) }?.let {
        result.add(it.lowercase())
    }
    for (base in baseSlugs) {
        result.add("$base-${safeSeason}x$safeEpisode")
        if (safeSeason != 1) {
            result.add("$base-1x$safeEpisode")
        }
    }
    for (base in baseSlugs) {
        result.add(base)
    }
    return result.toList().take(8)
}

class EpisodeUnavailableException(message: String = "Episode not available in Hindi yet") :
    IllegalStateException(message)

// Unified domain model used across Home, Search, Detail, Watchlist & Cards
data class AnimeSummary(
    val malId: Int,
    val anilistId: Int? = null,
    val slug: String? = null,
    val title: String,
    val titleEnglish: String? = null,
    val coverImage: String,
    val bannerImage: String? = null,
    val description: String = "",
    val genres: List<String> = emptyList(),
    val languages: List<String> = emptyList(),
    val episodes: Int? = null,
    val episodeBadge: String? = null,
    val score: Double? = null,
    val format: String? = null,
    val status: String? = null,
    val hindiDubTag: Boolean = true,
    val seasonLabel: String? = null,
    val rank: Int? = null
) {
    val displayTitle: String
        get() = titleEnglish?.takeIf { it.isNotBlank() } ?: title

    val resolvedSlug: String
        get() = slug?.takeIf { it.isNotBlank() } ?: malId.toString()
}

data class WatchCandidate(
    val url: String,
    val isMp4: Boolean,
    val isEmbed: Boolean = false,
    val referer: String? = null,
    val noReferrer: Boolean = false,
    val quality: String? = null,
    val server: String? = null
)

// ---------------- Renime API DTOs ----------------

@JsonClass(generateAdapter = true)
data class HealthResponse(
    val success: Boolean? = null,
    val message: String? = null,
    val data: RenimeHealthData? = null,
    val timestamp: String? = null
) {
    val isOnline: Boolean
        get() = success == true || data?.status.equals("healthy", ignoreCase = true)

    val displayVersion: String
        get() = "Renime API · ${data?.status?.uppercase() ?: "ONLINE"}"

    val allSources: List<String>
        get() = data?.providers?.mapNotNull { it.name ?: it.id }.orEmpty()
            .ifEmpty { listOf("AnimeSalt", "WatchAnimeWorld") }
}

@JsonClass(generateAdapter = true)
data class RenimeHealthData(
    val status: String? = null,
    val uptime: Double? = null,
    val defaultProvider: String? = null,
    val providers: List<RenimeProviderInfo> = emptyList()
)

@JsonClass(generateAdapter = true)
data class RenimeProviderInfo(
    val id: String? = null,
    val name: String? = null,
    val baseUrl: String? = null
)

// GET /api/home?provider=...
@JsonClass(generateAdapter = true)
data class RenimeHomeResponse(
    val success: Boolean? = null,
    val error: String? = null,
    val data: RenimeHomeData? = null
)

@JsonClass(generateAdapter = true)
data class RenimeHomeData(
    val newestDrops: List<RenimeCardDto> = emptyList(),
    val newAnimeArrivals: List<RenimeCardDto> = emptyList(),
    val cartoonSeries: List<RenimeCardDto> = emptyList(),
    val animeMovies: List<RenimeCardDto> = emptyList(),
    val cartoonFilms: List<RenimeCardDto> = emptyList(),
    val mostWatchedShows: List<RenimeCardDto> = emptyList(),
    val mostWatchedFilms: List<RenimeCardDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class RenimeCardDto(
    val id: String? = null,
    val type: String? = null,
    val title: String? = null,
    val image: String? = null,
    val season: String? = null,
    val episodes: String? = null,
    val year: String? = null,
    val rank: Int? = null
)

// GET /api/search?q=... OR ?suggestion=...
@JsonClass(generateAdapter = true)
data class RenimeSearchResponse(
    val success: Boolean? = null,
    val error: String? = null,
    val data: List<RenimeCardDto>? = null,
    val results: List<RenimeCardDto>? = null
)

// GET /api/info/:id?provider=...
@JsonClass(generateAdapter = true)
data class RenimeInfoResponse(
    val success: Boolean? = null,
    val error: String? = null,
    val data: RenimeInfoData? = null
)

@JsonClass(generateAdapter = true)
data class RenimeInfoData(
    val id: String? = null,
    val type: String? = null,
    val postId: String? = null,
    val title: String? = null,
    val image: String? = null,
    val background: String? = null,
    val description: String? = null,
    val genres: List<String> = emptyList(),
    val languages: List<String> = emptyList(),
    val duration: String? = null,
    val year: String? = null,
    val recommended: List<RenimeCardDto> = emptyList(),
    val seasonsList: List<Int> = emptyList(),
    val seasons: List<Int> = emptyList(),
    val episodes: String? = null,
    val episodesList: List<RenimeEpisodeDto> = emptyList()
)

// GET /api/episodes/:id/:season?provider=...
@JsonClass(generateAdapter = true)
data class RenimeEpisodesResponse(
    val success: Boolean? = null,
    val error: String? = null,
    val data: RenimeEpisodesData? = null
)

@JsonClass(generateAdapter = true)
data class RenimeEpisodesData(
    val id: String? = null,
    val postId: String? = null,
    val season: Int? = null,
    val episodes: List<RenimeEpisodeDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class RenimeEpisodeDto(
    val id: String? = null,
    val season: String? = null,
    val episode: String? = null,
    val title: String? = null,
    val image: String? = null
)

// GET /api/embed/:episodeSlug?provider=...
@JsonClass(generateAdapter = true)
data class RenimeEmbedResponse(
    val success: Boolean? = null,
    val error: String? = null,
    val data: RenimeEmbedData? = null
)

@JsonClass(generateAdapter = true)
data class RenimeEmbedData(
    val id: String? = null,
    val servers: List<RenimeEmbedServer> = emptyList()
)

@JsonClass(generateAdapter = true)
data class RenimeEmbedServer(
    val server: Int? = null,
    val name: String? = null,
    val url: String? = null
)

// ---------------- Normalized App UI Models ----------------

data class AnimeDetailDto(
    val malId: Int? = null,
    val slug: String? = null,
    val title: String? = null,
    val titleEnglish: String? = null,
    val titleJapanese: String? = null,
    val synopsis: String? = null,
    val type: String? = null,
    val episodes: Int? = null,
    val status: String? = null,
    val aired: String? = null,
    val premiered: String? = null,
    val duration: String? = null,
    val rating: String? = null,
    val score: Double? = null,
    val genres: List<String> = emptyList(),
    val languages: List<String> = emptyList(),
    val studios: List<String> = emptyList(),
    val streamingPlatforms: List<StreamingPlatformDto> = emptyList(),
    val poster: String? = null,
    val cover: String? = null
) {
    val displayTitle: String
        get() = titleEnglish?.takeIf { it.isNotBlank() } ?: title.orEmpty()
}

data class StreamingPlatformDto(
    val name: String? = null,
    val url: String? = null
)

data class ServerDto(
    val name: String? = null,
    val sourceId: String? = null,
    val url: String? = null,
    val type: String? = null
)

data class WatchResponse(
    val anilistId: Int? = null,
    val malId: Int? = null,
    val slug: String? = null,
    val episodeSlug: String? = null,
    val title: String? = null,
    val episode: Int? = null,
    val season: Int = 1,
    val type: String? = null,
    val source: String? = null,
    val server: String? = null,
    val availableServers: List<ServerDto> = emptyList(),
    val embedUrl: String? = null,
    val referer: String? = null,
    val streamUrl: String? = null,
    val playbackMode: String? = null, // "embed", "hls", "mp4", "offline"
    val iframeOnly: Boolean = false,
    val candidates: List<WatchCandidate> = emptyList(),
    val subtitles: List<SubtitleTrackDto> = emptyList(),
    val intro: TimeRangeDto? = null,
    val outro: TimeRangeDto? = null,
    val note: String? = null
) {
    fun candidateEntries(): List<WatchCandidate> =
        candidates.filter { it.url.startsWith("https://", ignoreCase = true) }

    fun candidateUrls(): List<Pair<String, Boolean>> =
        candidateEntries().map { it.url to it.isMp4 }

    fun bestDownloadCandidate(): WatchCandidate? {
        val entries = candidateEntries()
        return entries.firstOrNull { !it.isEmbed && it.isMp4 }
            ?: entries.firstOrNull { !it.isEmbed }
            ?: entries.firstOrNull()
    }

    fun bestDownloadUrl(): String? = bestDownloadCandidate()?.url
}

@JsonClass(generateAdapter = true)
data class SubtitleTrackDto(
    val url: String? = null,
    val lang: String? = null,
    val default: Boolean? = null
)

@JsonClass(generateAdapter = true)
data class TimeRangeDto(
    val start: Long? = null,
    val end: Long? = null
)

data class RecommendationDto(
    val animeId: Int? = null,
    val slug: String? = null,
    val title: String? = null,
    val image: String? = null,
    val votes: Int? = null
)

data class CharacterDto(
    val characterId: Int? = null,
    val name: String? = null,
    val image: String? = null,
    val role: String? = null,
    val voiceActors: List<VoiceActorDto> = emptyList()
)

data class VoiceActorDto(
    val peopleId: Int? = null,
    val name: String? = null,
    val language: String? = null
)

data class VideoItemDto(
    val label: String? = null,
    val youtubeId: String? = null,
    val embedUrl: String? = null,
    val songTitle: String? = null,
    val songArtist: String? = null
)

data class EpisodeItem(
    val number: Int,
    val season: Int = 1,
    val title: String,
    val aired: String? = null,
    val thumbnail: String? = null,
    val filler: Boolean = false,
    val recap: Boolean = false,
    val watchSlug: String? = null,
    val description: String? = null
)

data class SeasonEntry(
    val seasonNumber: Int,
    val label: String,
    val episodeCount: Int,
    val malId: Int? = null,
    val slug: String? = null,
    val isFromApi: Boolean = false
)

package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.UiState
import com.example.data.AnimeRepository
import com.example.data.api.AudioMode
import com.example.data.api.EpisodeItem
import com.example.data.api.SeasonEntry
import com.example.data.api.WatchCandidate
import com.example.data.api.WatchResponse
import com.example.data.remote.FirestoreRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

/**
 * PlayerViewModel implementing:
 * - Strict lazy loading (only resolves stream when an episode is selected)
 * - Fast 6s waterfall: Vercel -> Render Hindi Dub -> Renime fallbacks (cached 60 min)
 * - Complete dynamic Season Selector + per-season episode lists
 * - Zero visible server/provider names or switches
 */
class PlayerViewModel(
    val malId: Int,
    val slug: String,
    val animeTitle: String,
    val alternateTitles: List<String> = emptyList(),
    val isMovie: Boolean = false,
    val coverImage: String,
    val bannerImage: String?,
    initialEpisode: Int,
    initialSeason: Int = 1,
    initialEpisodeSlug: String? = null,
    initialEpisodeCount: Int = 0,
    val episodeTitle: String?,
    val offlineFilePath: String? = null,
    val isGuest: Boolean = false,
    private val animeRepo: AnimeRepository,
    private val firestoreRepo: FirestoreRepository
) : ViewModel() {

    private val safeInitialSeason = initialSeason.coerceAtLeast(1)
    private val safeInitialCount = maxOf(initialEpisodeCount, initialEpisode, 1)

    private val _currentEpisode = MutableStateFlow(initialEpisode)
    val currentEpisode: StateFlow<Int> = _currentEpisode.asStateFlow()

    private val _currentSeason = MutableStateFlow(safeInitialSeason)
    val currentSeason: StateFlow<Int> = _currentSeason.asStateFlow()

    private val _currentEpisodeSlug = MutableStateFlow(
        initialEpisodeSlug?.takeIf { it.isNotBlank() } ?: "$slug-${safeInitialSeason}x$initialEpisode"
    )

    private val _seasons = MutableStateFlow(
        listOf(
            SeasonEntry(
                seasonNumber = safeInitialSeason,
                label = "Season $safeInitialSeason",
                episodeCount = safeInitialCount,
                malId = malId,
                slug = slug,
                isFromApi = false
            )
        )
    )
    val seasons: StateFlow<List<SeasonEntry>> = _seasons.asStateFlow()

    private val _seasonEpisodes = MutableStateFlow(
        (1..safeInitialCount).map { num ->
            EpisodeItem(
                number = num,
                season = safeInitialSeason,
                title = "Episode $num",
                watchSlug = "$slug-${safeInitialSeason}x$num"
            )
        }
    )
    val seasonEpisodes: StateFlow<List<EpisodeItem>> = _seasonEpisodes.asStateFlow()

    private val _isLoadingSeasonEpisodes = MutableStateFlow(false)
    val isLoadingSeasonEpisodes: StateFlow<Boolean> = _isLoadingSeasonEpisodes.asStateFlow()

    private val _streamState = MutableStateFlow<UiState<WatchResponse>>(UiState.Loading)
    val streamState: StateFlow<UiState<WatchResponse>> = _streamState.asStateFlow()

    private val _selectedQuality = MutableStateFlow("Auto")
    val selectedQuality: StateFlow<String> = _selectedQuality.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _autoPlayNext = MutableStateFlow(true)
    val autoPlayNext: StateFlow<Boolean> = _autoPlayNext.asStateFlow()

    private val _isOfflineMode = MutableStateFlow(false)
    val isOfflineMode: StateFlow<Boolean> = _isOfflineMode.asStateFlow()

    private val _activeCandidateIndex = MutableStateFlow(0)
    val activeCandidateIndex: StateFlow<Int> = _activeCandidateIndex.asStateFlow()

    private val _sniffedStream = MutableStateFlow<WatchCandidate?>(null)
    val sniffedStream: StateFlow<WatchCandidate?> = _sniffedStream.asStateFlow()

    private val _forceNativePlayer = MutableStateFlow(false)
    val forceNativePlayer: StateFlow<Boolean> = _forceNativePlayer.asStateFlow()

    private val _retryNonce = MutableStateFlow(0)
    val retryNonce: StateFlow<Int> = _retryNonce.asStateFlow()

    private val _pendingResumeMs = MutableStateFlow(0L)
    val pendingResumeMs: StateFlow<Long> = _pendingResumeMs.asStateFlow()

    private val _downloadMessage = MutableStateFlow<String?>(null)
    val downloadMessage: StateFlow<String?> = _downloadMessage.asStateFlow()

    private var activeResolveJob: Job? = null
    private var activeSeasonJob: Job? = null
    private var retriedCurrentUrlOnce = false

    init {
        if (!offlineFilePath.isNullOrBlank() && File(offlineFilePath).exists()) {
            _isOfflineMode.value = true
            _streamState.value = UiState.Success(
                WatchResponse(
                    malId = malId,
                    slug = slug,
                    episodeSlug = _currentEpisodeSlug.value,
                    title = animeTitle,
                    episode = initialEpisode,
                    season = _currentSeason.value,
                    type = "dub",
                    source = "offline",
                    playbackMode = "offline"
                )
            )
        } else {
            loadStream()
        }
        if (!isMovie) {
            loadSeasonsMetadata()
        }
    }

    private fun allTitles(): List<String> = (listOf(animeTitle) + alternateTitles).distinct()

    private fun loadSeasonsMetadata() {
        viewModelScope.launch {
            val loadedSeasons = runCatching {
                animeRepo.getSeasonsForAnime(
                    malId = malId,
                    titles = allTitles(),
                    slugHint = slug,
                    defaultEpisodeCount = safeInitialCount
                )
            }.getOrNull().orEmpty()

            if (loadedSeasons.isNotEmpty()) {
                _seasons.value = loadedSeasons
                val currentSeasonEntry = loadedSeasons.firstOrNull { it.seasonNumber == _currentSeason.value }
                    ?: loadedSeasons.first()
                loadEpisodesForSeason(
                    seasonNum = currentSeasonEntry.seasonNumber,
                    fallbackCount = currentSeasonEntry.episodeCount,
                    autoPlayFirst = false
                )
            }
        }
    }

    private fun loadEpisodesForSeason(
        seasonNum: Int,
        fallbackCount: Int,
        autoPlayFirst: Boolean
    ) {
        activeSeasonJob?.cancel()
        activeSeasonJob = viewModelScope.launch {
            _isLoadingSeasonEpisodes.value = true
            val eps = runCatching {
                animeRepo.getEpisodesForSeason(
                    malId = malId,
                    season = seasonNum,
                    titles = allTitles(),
                    slugHint = _seasons.value.firstOrNull { it.seasonNumber == seasonNum }?.slug ?: slug,
                    fallbackCount = fallbackCount
                )
            }.getOrDefault(emptyList())
            _isLoadingSeasonEpisodes.value = false

            if (eps.isNotEmpty()) {
                _seasonEpisodes.value = eps
                if (autoPlayFirst) {
                    val first = eps.first()
                    _currentEpisode.value = first.number
                    _currentEpisodeSlug.value = first.watchSlug ?: "$slug-${seasonNum}x${first.number}"
                    loadStream()
                }
            } else if (autoPlayFirst) {
                _currentEpisode.value = 1
                _currentEpisodeSlug.value = "$slug-${seasonNum}x1"
                loadStream()
            }
        }
    }

    fun switchSeason(seasonNum: Int) {
        val safeSeason = seasonNum.coerceAtLeast(1)
        if (safeSeason == _currentSeason.value && !_isLoadingSeasonEpisodes.value) return
        activeResolveJob?.cancel()
        _isOfflineMode.value = false
        _currentSeason.value = safeSeason
        _sniffedStream.value = null
        _forceNativePlayer.value = false
        retriedCurrentUrlOnce = false
        _pendingResumeMs.value = 0L

        val entry = _seasons.value.firstOrNull { it.seasonNumber == safeSeason }
        val fallbackCount = entry?.episodeCount ?: 1
        _seasonEpisodes.value = (1..fallbackCount).map { num ->
            EpisodeItem(
                number = num,
                season = safeSeason,
                title = "Episode $num",
                watchSlug = "${entry?.slug ?: slug}-${safeSeason}x$num"
            )
        }
        _currentEpisode.value = 1
        _currentEpisodeSlug.value = "${entry?.slug ?: slug}-${safeSeason}x1"
        _streamState.value = UiState.Loading

        loadEpisodesForSeason(
            seasonNum = safeSeason,
            fallbackCount = fallbackCount,
            autoPlayFirst = true
        )
    }

    fun setInitialResume(ms: Long) {
        if (ms > 0L) _pendingResumeMs.value = ms
    }

    fun consumeResumePosition(): Long {
        val ms = _pendingResumeMs.value
        _pendingResumeMs.value = 0L
        return ms
    }

    fun switchEpisode(epNum: Int, epSlug: String? = null) {
        if (epNum <= 0) return
        activeResolveJob?.cancel()
        _isOfflineMode.value = false
        _currentEpisode.value = epNum
        val resolvedSlug = epSlug?.takeIf { it.isNotBlank() }
            ?: _seasonEpisodes.value.firstOrNull { it.number == epNum }?.watchSlug
            ?: "$slug-${_currentSeason.value}x$epNum"
        _currentEpisodeSlug.value = resolvedSlug
        _sniffedStream.value = null
        _forceNativePlayer.value = false
        retriedCurrentUrlOnce = false
        _pendingResumeMs.value = 0L
        loadStream()
    }

    fun onSniffedStream(url: String, isMp4: Boolean, referer: String?) {
        if (!url.startsWith("https://", ignoreCase = true)) return
        val lower = url.lowercase()
        if (lower.endsWith(".ts") || lower.endsWith(".m4s") || lower.contains("doubleclick") || lower.contains("googlesyndication")) {
            return
        }
        val current = _sniffedStream.value
        if (current == null || (!current.isMp4 && isMp4) || (current.url.contains("sub") && lower.contains("master"))) {
            _sniffedStream.value = WatchCandidate(
                url = url,
                isMp4 = isMp4,
                isEmbed = false,
                referer = referer,
                noReferrer = referer.isNullOrBlank(),
                quality = if (isMp4) "Direct MP4" else "Direct HLS"
            )
        }
    }

    fun toggleNativeVsEmbed() {
        if (_sniffedStream.value != null) {
            _forceNativePlayer.value = !_forceNativePlayer.value
            _retryNonce.value += 1
        }
    }

    fun selectQuality(quality: String) {
        _selectedQuality.value = quality
    }

    fun setPlaybackSpeed(speed: Float) {
        _playbackSpeed.value = speed.coerceIn(0.5f, 2.0f)
    }

    fun toggleAutoPlayNext() {
        _autoPlayNext.value = !_autoPlayNext.value
    }

    fun clearDownloadMessage() {
        _downloadMessage.value = null
    }

    fun resolvedDirectDownloadCandidate(): WatchCandidate? =
        _sniffedStream.value
            ?: (_streamState.value as? UiState.Success)?.data?.bestDownloadCandidate()?.takeIf { !it.isEmbed }

    fun tryNextCandidateSilently(resumeMs: Long): Boolean {
        if (_isOfflineMode.value) return false
        if (_forceNativePlayer.value) {
            _forceNativePlayer.value = false
            return true
        }
        val currentWatch = (_streamState.value as? UiState.Success)?.data
        val candidates = currentWatch?.candidateEntries().orEmpty()

        if (!retriedCurrentUrlOnce && candidates.isNotEmpty()) {
            retriedCurrentUrlOnce = true
            _pendingResumeMs.value = resumeMs
            _retryNonce.value += 1
            return true
        }

        if (_activeCandidateIndex.value + 1 < candidates.size) {
            retriedCurrentUrlOnce = false
            _pendingResumeMs.value = resumeMs
            _activeCandidateIndex.value += 1
            return true
        }
        return false
    }

    fun loadStream(bypassCache: Boolean = false) {
        if (_isOfflineMode.value) return
        activeResolveJob?.cancel()
        activeResolveJob = viewModelScope.launch {
            _streamState.value = UiState.Loading
            _activeCandidateIndex.value = 0
            _sniffedStream.value = null
            _forceNativePlayer.value = false
            retriedCurrentUrlOnce = false

            val ep = _currentEpisode.value
            val season = _currentSeason.value

            val result = animeRepo.resolveHindiStream(
                malId = malId,
                titles = allTitles(),
                season = season,
                episode = ep,
                isMovie = isMovie,
                slugHint = _currentEpisodeSlug.value,
                bypassCache = bypassCache
            )

            result.onSuccess { watch ->
                _streamState.value = UiState.Success(watch)
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _streamState.value = UiState.Error("Episode not available in Hindi yet")
            }
        }
    }

    fun saveProgress(positionMs: Long, durationMs: Long) {
        if (isGuest || durationMs <= 0L || positionMs < 3000L) return
        viewModelScope.launch {
            runCatching {
                firestoreRepo.saveWatchProgress(
                    malId = malId,
                    anilistId = null,
                    animeTitle = animeTitle,
                    coverImage = coverImage,
                    bannerImage = bannerImage,
                    episodeNumber = _currentEpisode.value,
                    episodeTitle = episodeTitle,
                    audioType = "dub",
                    subtitleLang = "Off",
                    positionMs = positionMs,
                    durationMs = durationMs
                )
            }
        }
    }

    fun requestDirectDownload() {
        val candidate = resolvedDirectDownloadCandidate()
        if (candidate == null) {
            _downloadMessage.value = "No direct file yet — open the stream link in browser or use the HLS download helper."
            return
        }
        _downloadMessage.value = "Downloading S${_currentSeason.value}·EP${_currentEpisode.value} in background…"
        animeRepo.startAuthorizedDownload(
            malId = malId,
            anilistId = null,
            animeTitle = animeTitle,
            coverImage = coverImage,
            episodeNumber = _currentEpisode.value,
            episodeTitle = _seasonEpisodes.value.firstOrNull { it.number == _currentEpisode.value }?.title
                ?: episodeTitle
                ?: "Episode ${_currentEpisode.value}",
            audioMode = AudioMode.HINDI,
            directCandidateOverride = candidate
        ) { _, msg ->
            _downloadMessage.value = msg
        }
    }

    override fun onCleared() {
        activeResolveJob?.cancel()
        activeSeasonJob?.cancel()
        super.onCleared()
    }
}

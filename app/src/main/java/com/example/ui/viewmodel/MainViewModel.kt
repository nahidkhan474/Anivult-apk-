package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.NotificationHelper
import com.example.core.UiState
import com.example.data.AnimeRepository
import com.example.data.CatalogSnapshot
import com.example.data.api.AnimeSummary
import com.example.data.api.ApiClient
import com.example.data.api.AudioMode
import com.example.data.api.HealthResponse
import com.example.data.api.WatchCandidate
import com.example.data.local.DownloadEntryEntity
import com.example.data.local.PreferencesManager
import com.example.data.remote.AdConfig
import com.example.data.remote.Announcement
import com.example.data.remote.AppSettings
import com.example.data.remote.FirestoreRepository
import com.example.data.remote.HistoryEntry
import com.example.data.remote.UserNotification
import com.example.data.remote.UserProfile
import com.example.data.remote.WatchlistItem
import com.example.data.remote.WatchlistStatus
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(
    private val appContext: Context,
    val uid: String,
    val animeRepo: AnimeRepository,
    val firestoreRepo: FirestoreRepository
) : ViewModel() {

    val isGuest: Boolean = uid.isBlank()

    private val prefsManager = PreferencesManager(appContext)

    private val _catalogState = MutableStateFlow<UiState<CatalogSnapshot>>(UiState.Loading)
    val catalogState: StateFlow<UiState<CatalogSnapshot>> = _catalogState.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _selectedGenre = MutableStateFlow("All")
    val selectedGenre: StateFlow<String> = _selectedGenre.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchSuggestions = MutableStateFlow<List<String>>(emptyList())
    val searchSuggestions: StateFlow<List<String>> = _searchSuggestions.asStateFlow()

    private val _searchState = MutableStateFlow<UiState<List<AnimeSummary>>>(UiState.Success(emptyList()))
    val searchState: StateFlow<UiState<List<AnimeSummary>>> = _searchState.asStateFlow()

    private val _healthState = MutableStateFlow<HealthResponse?>(null)
    val healthState: StateFlow<HealthResponse?> = _healthState.asStateFlow()

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _popupAdToShow = MutableStateFlow<AdConfig?>(null)
    val popupAdToShow: StateFlow<AdConfig?> = _popupAdToShow.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private var popupDismissedThisSession = false
    private var lastSearchJob: Job? = null
    private val impressedAdIds = mutableSetOf<String>()

    val preferredAudioMode: StateFlow<AudioMode> = prefsManager.audioMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, AudioMode.HINDI)

    val autoFallbackHindi: StateFlow<Boolean> = prefsManager.autoFallbackHindi
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val profileState: StateFlow<UserProfile?> = firestoreRepo.observeProfile(uid)
        .catch { e -> unwrapOrRethrow(e); emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val watchlistState: StateFlow<List<WatchlistItem>> = firestoreRepo.observeWatchlist(uid)
        .catch { e -> unwrapOrRethrow(e); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val historyState: StateFlow<List<HistoryEntry>> = firestoreRepo.observeHistory(uid)
        .catch { e -> unwrapOrRethrow(e); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val continueWatchingState: StateFlow<List<HistoryEntry>> = historyState
        .map { entries -> entries.filter { !it.completed && it.progressPercent in 1..94 }.take(12) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val notificationsState: StateFlow<List<UserNotification>> = firestoreRepo.observeNotifications(uid)
        .catch { e -> unwrapOrRethrow(e); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val announcementsState: StateFlow<List<Announcement>> = firestoreRepo.observeActiveAnnouncements()
        .catch { e -> unwrapOrRethrow(e); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activeAdsState: StateFlow<List<AdConfig>> = firestoreRepo.observeActiveAds()
        .catch { e -> unwrapOrRethrow(e); emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val appSettingsState: StateFlow<AppSettings> = firestoreRepo.observeAppSettings()
        .catch { e -> unwrapOrRethrow(e); emit(AppSettings()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppSettings())

    val downloadsState: StateFlow<List<DownloadEntryEntity>> = animeRepo.observeDownloads()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val cachedAnimeState: StateFlow<List<AnimeSummary>> = animeRepo.observeCachedAnime()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _adminAds = MutableStateFlow<List<AdConfig>>(emptyList())
    val adminAds: StateFlow<List<AdConfig>> = _adminAds.asStateFlow()

    private val _adminUsers = MutableStateFlow<List<UserProfile>>(emptyList())
    val adminUsers: StateFlow<List<UserProfile>> = _adminUsers.asStateFlow()

    private var adminListenersJob: Job? = null

    init {
        if (!isGuest) {
            viewModelScope.launch {
                firestoreRepo.ensureUserProfile()
                _isAdmin.value = firestoreRepo.checkIsAdmin()
            }
        }
        // Instant cold-start render from Room cache while fresh AniList sync runs in background
        viewModelScope.launch {
            val cached = animeRepo.observeCachedAnime().first()
            if (cached.isNotEmpty() && _catalogState.value is UiState.Loading) {
                _catalogState.value = UiState.Success(buildCachedSnapshot(cached))
            }
        }
        viewModelScope.launch {
            appSettingsState.collect { settings ->
                animeRepo.primaryApiUrl = ApiClient.sanitizeHttpsEndpoint(
                    settings.primaryApiUrl,
                    ApiClient.VERCEL_HINDI_API_URL
                )
                animeRepo.backupApiUrl = ApiClient.sanitizeHttpsEndpoint(
                    settings.backupApiUrl,
                    ApiClient.PRIMARY_HINDI_API_URL
                )
                animeRepo.apiBaseUrl = ApiClient.sanitizeBaseUrl(settings.apiBaseUrl)
                maybeShowLaunchPopup(settings, activeAdsState.value)
            }
        }
        viewModelScope.launch {
            activeAdsState.collect { ads ->
                maybeShowLaunchPopup(appSettingsState.value, ads)
            }
        }
        syncCatalog(notifyOnNew = false)
        refreshHealth()
    }

    private fun buildCachedSnapshot(cached: List<AnimeSummary>): CatalogSnapshot {
        val movies = cached.filter { it.format.equals("MOVIE", true) }
        val cartoons = cached.filter { it.format.equals("CARTOON", true) }
        val series = cached.filterNot { it.format.equals("MOVIE", true) || it.format.equals("CARTOON", true) }
        return CatalogSnapshot(
            seasonName = "CACHED",
            seasonYear = 2026,
            newestDrops = series.take(16),
            newAnimeArrivals = series.drop(4).take(16),
            mostWatchedShows = series.take(10),
            mostWatchedFilms = movies.take(10),
            animeMovies = movies,
            cartoonSeries = cartoons,
            cartoonFilms = emptyList(),
            hindiDubSpotlight = cached.take(16),
            seasonal = cached,
            featuredBanners = cached.take(6),
            genres = listOf("All", "Hindi Dubs", "Movies"),
            fromCache = true
        )
    }

    private fun unwrapOrRethrow(error: Throwable) {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) throw error
    }

    private fun maybeShowLaunchPopup(settings: AppSettings, ads: List<AdConfig>) {
        if (popupDismissedThisSession || !settings.adsEnabled || !settings.popupAdsEnabled) return
        val popup = ads.firstOrNull { it.active && it.adType == "POPUP" && it.placement == "APP_LAUNCH" }
            ?: ads.firstOrNull { it.active && it.adType == "POPUP" }
        if (popup != null && _popupAdToShow.value == null) {
            _popupAdToShow.value = popup
            markAdImpression(popup.id)
        }
    }

    fun dismissPopupAd() {
        popupDismissedThisSession = true
        _popupAdToShow.value = null
    }

    fun markAdImpression(adId: String) {
        if (isGuest || adId.isBlank() || !impressedAdIds.add(adId)) return
        viewModelScope.launch { firestoreRepo.recordAdImpression(adId) }
    }

    fun recordAdClick(adId: String) {
        if (isGuest || adId.isBlank()) return
        viewModelScope.launch { firestoreRepo.recordAdClick(adId) }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun showMessage(msg: String) {
        _statusMessage.value = msg
    }

    fun setAudioMode(mode: AudioMode) {
        viewModelScope.launch {
            prefsManager.setAudioMode(mode)
            if (!isGuest) {
                firestoreRepo.updateProfilePreferences(preferredAudio = mode.apiType)
            }
            _statusMessage.value = "Default audio set to ${mode.label}"
        }
    }

    fun setAutoFallbackHindi(enabled: Boolean) {
        viewModelScope.launch {
            prefsManager.setAutoFallbackHindi(enabled)
            _statusMessage.value = if (enabled) {
                "Auto audio fallback enabled"
            } else {
                "Auto audio fallback disabled"
            }
        }
    }

    fun requestAuthorizedDownloadForEpisode(
        malId: Int,
        anilistId: Int?,
        animeTitle: String,
        coverImage: String,
        episodeNumber: Int,
        episodeTitle: String,
        audioMode: AudioMode,
        directCandidateOverride: WatchCandidate? = null
    ) {
        if (directCandidateOverride == null) {
            _statusMessage.value = "Open Ep $episodeNumber in the player and tap Download to extract the stream link."
            return
        }
        _statusMessage.value = "Downloading Ep $episodeNumber in background..."
        animeRepo.startAuthorizedDownload(
            malId = malId,
            anilistId = anilistId,
            animeTitle = animeTitle,
            coverImage = coverImage,
            episodeNumber = episodeNumber,
            episodeTitle = episodeTitle,
            audioMode = audioMode,
            directCandidateOverride = directCandidateOverride
        ) { _, msg ->
            _statusMessage.value = msg
        }
    }

    fun syncCatalog(notifyOnNew: Boolean = true) {
        viewModelScope.launch {
            _isSyncing.value = true
            val res = animeRepo.syncCatalog()
            res.onSuccess { snapshot ->
                _catalogState.value = UiState.Success(snapshot)
                if (notifyOnNew && snapshot.seasonal.isNotEmpty()) {
                    val top = snapshot.seasonal.first()
                    val title = "Catalog Updated"
                    val body = "${snapshot.seasonal.size} anime titles refreshed."
                    _statusMessage.value = body
                    if (profileState.value?.notificationsEnabled != false) {
                        if (!isGuest) {
                            firestoreRepo.addLocalSyncNotification(title, body, "EPISODE", top.malId)
                        }
                        NotificationHelper.showLocalNotification(appContext, 1001, title, body)
                    }
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                val cached = cachedAnimeState.value.ifEmpty {
                    runCatching { animeRepo.observeCachedAnime().first() }.getOrDefault(emptyList())
                }
                if (cached.isNotEmpty()) {
                    _catalogState.value = UiState.Success(buildCachedSnapshot(cached))
                    _statusMessage.value = "Showing saved catalog — tap refresh to retry."
                } else {
                    _catalogState.value = UiState.Error(
                        err.localizedMessage ?: "Unable to load catalog right now. Tap Retry."
                    )
                }
            }
            _isSyncing.value = false
        }
    }

    fun refreshHealth() {
        viewModelScope.launch {
            animeRepo.checkHealth().onSuccess { _healthState.value = it }
        }
    }

    fun selectGenre(genre: String) {
        _selectedGenre.value = genre
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        lastSearchJob?.cancel()
        if (query.trim().length < 2) {
            _searchSuggestions.value = emptyList()
            _searchState.value = UiState.Success(emptyList())
            return
        }
        lastSearchJob = viewModelScope.launch {
            delay(280L)
            _searchState.value = UiState.Loading
            val suggestions = animeRepo.getSuggestions(query)
            _searchSuggestions.value = suggestions
            animeRepo.searchAnime(query).onSuccess {
                _searchState.value = UiState.Success(it)
            }.onFailure { err ->
                if (err is CancellationException) throw err
                _searchState.value = UiState.Error(err.localizedMessage ?: "Search failed. Tap to retry.")
            }
        }
    }

    fun toggleWatchlist(item: AnimeSummary, status: WatchlistStatus = WatchlistStatus.PLAN_TO_WATCH) {
        if (isGuest) {
            _statusMessage.value = "Sign in with Google in Profile to save to My List."
            return
        }
        item.slug?.let { animeRepo.registerSlug(item.malId, it) }
        viewModelScope.launch {
            val exists = watchlistState.value.any { it.malId == item.malId.toLong() }
            if (exists) {
                firestoreRepo.removeFromWatchlist(item.malId).onSuccess {
                    _statusMessage.value = "Removed from My List"
                }.onFailure {
                    _statusMessage.value = it.localizedMessage ?: "Could not update list"
                }
            } else {
                firestoreRepo.upsertWatchlist(
                    malId = item.malId,
                    anilistId = item.anilistId,
                    title = item.displayTitle,
                    coverImage = item.coverImage,
                    bannerImage = item.bannerImage,
                    score = item.score,
                    episodesCount = item.episodes,
                    format = item.format,
                    status = status
                ).onSuccess {
                    _statusMessage.value = "Added to ${status.label}"
                }.onFailure {
                    _statusMessage.value = it.localizedMessage ?: "Could not add to list"
                }
            }
        }
    }

    fun updateWatchlistStatus(item: WatchlistItem, status: WatchlistStatus) {
        if (isGuest) return
        viewModelScope.launch {
            firestoreRepo.upsertWatchlist(
                malId = item.malId.toInt(),
                anilistId = item.anilistId?.toInt(),
                title = item.title,
                coverImage = item.coverImage,
                bannerImage = item.bannerImage,
                score = item.score,
                episodesCount = item.episodesCount?.toInt(),
                format = item.format,
                status = status
            )
        }
    }

    fun removeFromWatchlist(malId: Int) {
        if (isGuest) return
        viewModelScope.launch { firestoreRepo.removeFromWatchlist(malId) }
    }

    fun removeHistoryEntry(entryId: String) {
        if (isGuest) return
        viewModelScope.launch { firestoreRepo.removeHistoryEntry(entryId) }
    }

    fun markNotificationRead(notifId: String) {
        if (isGuest) return
        viewModelScope.launch { firestoreRepo.markNotificationRead(notifId) }
    }

    fun deleteDownload(entry: DownloadEntryEntity) {
        viewModelScope.launch {
            animeRepo.deleteDownload(entry)
            _statusMessage.value = "Download deleted"
        }
    }

    fun updateUserPrefs(
        preferredAudio: String? = null,
        preferredSubtitleLang: String? = null,
        preferredQuality: String? = null,
        notificationsEnabled: Boolean? = null,
        autoPlayNext: Boolean? = null,
        skipIntroEnabled: Boolean? = null
    ) {
        if (isGuest) {
            _statusMessage.value = "Sign in with Google to save cloud playback settings."
            return
        }
        viewModelScope.launch {
            firestoreRepo.updateProfilePreferences(
                preferredAudio = preferredAudio,
                preferredSubtitleLang = preferredSubtitleLang,
                preferredQuality = preferredQuality,
                notificationsEnabled = notificationsEnabled,
                autoPlayNext = autoPlayNext,
                skipIntroEnabled = skipIntroEnabled
            ).onFailure {
                _statusMessage.value = it.localizedMessage ?: "Failed to save preference"
            }
        }
    }

    // ---------------- Admin Dashboard Operations ----------------

    fun startAdminListeners() {
        if (!_isAdmin.value || adminListenersJob != null) return
        adminListenersJob = viewModelScope.launch {
            launch {
                firestoreRepo.observeAllAdsForAdmin()
                    .catch { e -> unwrapOrRethrow(e) }
                    .collect { _adminAds.value = it }
            }
            launch {
                firestoreRepo.observeAllUsersForAdmin()
                    .catch { e -> unwrapOrRethrow(e) }
                    .collect { _adminUsers.value = it }
            }
        }
    }

    fun stopAdminListeners() {
        adminListenersJob?.cancel()
        adminListenersJob = null
    }

    fun saveAdminAd(
        adId: String?,
        title: String,
        adType: String,
        placement: String,
        imageUrl: String,
        targetUrl: String,
        ctaLabel: String,
        description: String,
        active: Boolean,
        priority: Int,
        onDone: (Boolean, String) -> Unit
    ) {
        viewModelScope.launch {
            firestoreRepo.saveAd(adId, title, adType, placement, imageUrl, targetUrl, ctaLabel, description, active, priority)
                .onSuccess { onDone(true, if (adId == null) "Ad created live!" else "Ad updated live!") }
                .onFailure { onDone(false, it.localizedMessage ?: "Failed to save ad") }
        }
    }

    fun toggleAdActive(adId: String, active: Boolean) {
        viewModelScope.launch {
            firestoreRepo.toggleAdActive(adId, active).onFailure {
                _statusMessage.value = it.localizedMessage ?: "Failed to toggle ad"
            }
        }
    }

    fun deleteAd(adId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteAd(adId).onSuccess {
                _statusMessage.value = "Ad deleted"
            }.onFailure {
                _statusMessage.value = it.localizedMessage ?: "Failed to delete ad"
            }
        }
    }

    fun saveAppSettings(settings: AppSettings, onDone: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            firestoreRepo.saveAppSettings(settings)
                .onSuccess { onDone(true, "Settings published live!") }
                .onFailure { onDone(false, it.localizedMessage ?: "Failed to save settings") }
        }
    }

    fun testAdminApis(p1: String, p2: String, p3: String, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val report = animeRepo.probeApiEndpoints(p1, p2, p3)
            onResult(report)
        }
    }

    @OptIn(coil.annotation.ExperimentalCoilApi::class)
    fun clearAppCache() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            animeRepo.clearStreamCache()
            runCatching {
                val loader = coil.Coil.imageLoader(appContext)
                loader.memoryCache?.clear()
                loader.diskCache?.clear()
            }
            _statusMessage.value = "Cache cleared! Streams & images refreshed."
        }
    }

    fun publishAnnouncement(title: String, message: String, targetUrl: String?, malId: Int?, onDone: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            firestoreRepo.publishAnnouncement(title, message, targetUrl, malId)
                .onSuccess {
                    onDone(true, "Announcement broadcast sent!")
                    NotificationHelper.showLocalNotification(appContext, 2001, title, message)
                }
                .onFailure { onDone(false, it.localizedMessage ?: "Failed to publish announcement") }
        }
    }

    fun toggleUserStatus(targetUid: String, suspend: Boolean) {
        viewModelScope.launch {
            val status = if (suspend) "suspended" else "active"
            firestoreRepo.setUserAccountStatus(targetUid, status)
                .onSuccess { _statusMessage.value = "User status set to $status" }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Update failed" }
        }
    }

    override fun onCleared() {
        stopAdminListeners()
        super.onCleared()
    }
}

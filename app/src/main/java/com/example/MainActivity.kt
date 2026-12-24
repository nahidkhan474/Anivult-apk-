package com.example

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.AnimeRepository
import com.example.data.api.AudioMode
import com.example.data.auth.AuthManager
import com.example.data.remote.FirestoreRepository
import com.example.ui.components.MaintenanceOverlay
import com.example.ui.components.PopupAdDialog
import com.example.ui.components.SuspendedAccountScreen
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AnimeDetailScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.NotificationsSheet
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.theme.AniVaultTheme
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.ObsidianBg
import com.example.ui.viewmodel.AnimeDetailViewModel
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.PlayerViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

private data class TopDestination(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private const val ROUTE_HOME = "home"
private const val ROUTE_SEARCH = "search"
private const val ROUTE_DOWNLOADS = "downloads"
private const val ROUTE_LIBRARY = "library"
private const val ROUTE_PROFILE = "profile"
private const val ROUTE_DETAIL = "detail/{malId}?slug={slug}"
private const val ROUTE_PLAYER = "player/{malId}/{ep}/{audio}?slug={slug}&epSlug={epSlug}&season={season}&isMovie={isMovie}&langs={langs}&title={title}&cover={cover}&banner={banner}&epTitle={epTitle}&epCount={epCount}&resumeMs={resumeMs}&offlinePath={offlinePath}"
private const val ROUTE_ADMIN = "admin?tab={tab}"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AniVaultTheme {
                AniVaultRoot()
            }
        }
    }
}

@Composable
private fun AniVaultRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var showAuthScreen by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
            if (auth.currentUser != null) {
                showAuthScreen = false
            }
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    if (showAuthScreen && currentUser == null) {
        BackHandler { showAuthScreen = false }
        AuthScreen(
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
                showAuthScreen = false
            },
            onContinueAsGuest = { showAuthScreen = false }
        )
    } else {
        val user = currentUser
        val uid = user?.uid.orEmpty()
        key(uid.ifBlank { "guest" }) {
            AniVaultShell(
                uid = uid,
                userDisplayName = user?.displayName ?: "Guest Viewer",
                userEmail = user?.email.orEmpty(),
                userPhotoUrl = user?.photoUrl?.toString(),
                onOpenSignIn = { showAuthScreen = true }
            )
        }
    }
}

@Composable
private fun AniVaultShell(
    uid: String,
    userDisplayName: String,
    userEmail: String,
    userPhotoUrl: String?,
    onOpenSignIn: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val animeRepo = remember(context) { AnimeRepository(context.applicationContext) }
    val firestoreRepo = remember(context) { FirestoreRepository(context.applicationContext) }

    val mainVm: MainViewModel = viewModel(
        key = uid.ifBlank { "guest" },
        factory = viewModelFactory {
            initializer { MainViewModel(context.applicationContext, uid, animeRepo, firestoreRepo) }
        }
    )

    val catalogState by mainVm.catalogState.collectAsStateWithLifecycle()
    val isSyncing by mainVm.isSyncing.collectAsStateWithLifecycle()
    val selectedGenre by mainVm.selectedGenre.collectAsStateWithLifecycle()
    val searchQuery by mainVm.searchQuery.collectAsStateWithLifecycle()
    val searchSuggestions by mainVm.searchSuggestions.collectAsStateWithLifecycle()
    val searchState by mainVm.searchState.collectAsStateWithLifecycle()
    val healthState by mainVm.healthState.collectAsStateWithLifecycle()
    val isAdmin by mainVm.isAdmin.collectAsStateWithLifecycle()
    val profile by mainVm.profileState.collectAsStateWithLifecycle()
    val watchlist by mainVm.watchlistState.collectAsStateWithLifecycle()
    val history by mainVm.historyState.collectAsStateWithLifecycle()
    val continueWatching by mainVm.continueWatchingState.collectAsStateWithLifecycle()
    val notifications by mainVm.notificationsState.collectAsStateWithLifecycle()
    val announcements by mainVm.announcementsState.collectAsStateWithLifecycle()
    val activeAds by mainVm.activeAdsState.collectAsStateWithLifecycle()
    val appSettings by mainVm.appSettingsState.collectAsStateWithLifecycle()
    val downloads by mainVm.downloadsState.collectAsStateWithLifecycle()
    val popupAd by mainVm.popupAdToShow.collectAsStateWithLifecycle()
    val statusMessage by mainVm.statusMessage.collectAsStateWithLifecycle()
    val adminAds by mainVm.adminAds.collectAsStateWithLifecycle()
    val adminUsers by mainVm.adminUsers.collectAsStateWithLifecycle()
    val cachedAnime by mainVm.cachedAnimeState.collectAsStateWithLifecycle()
    val preferredAudioMode by mainVm.preferredAudioMode.collectAsStateWithLifecycle()
    val autoFallbackHindi by mainVm.autoFallbackHindi.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showNotificationsSheet by remember { mutableStateOf(false) }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        mainVm.clearStatusMessage()
    }

    if (!mainVm.isGuest && profile?.accountStatus == "suspended" && !isAdmin) {
        SuspendedAccountScreen(
            onSignOut = { AuthManager.signOut(credentialManager, scope) }
        )
        return
    }

    if (appSettings.maintenanceMode && !isAdmin) {
        MaintenanceOverlay(
            message = appSettings.maintenanceMessage,
            onRetry = { mainVm.syncCatalog(notifyOnNew = false) }
        )
        return
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val topDestinations = remember {
        listOf(
            TopDestination(ROUTE_HOME, "Home", Icons.Rounded.Home),
            TopDestination(ROUTE_SEARCH, "Search", Icons.Rounded.Search),
            TopDestination(ROUTE_DOWNLOADS, "Downloads", Icons.Rounded.Download),
            TopDestination(ROUTE_LIBRARY, "Library", Icons.Rounded.Bookmark),
            TopDestination(ROUTE_PROFILE, "Profile", Icons.Rounded.Person)
        )
    }
    val showBottomBar = currentRoute in topDestinations.map { it.route }
    val unreadCount = notifications.count { !it.readFlag } + announcements.size
    val activeDownloadCount = downloads.count { it.status == "DOWNLOADING" }

    fun openDetail(malId: Int, slug: String? = null) {
        val resolvedSlug = slug?.takeIf { it.isNotBlank() } ?: animeRepo.resolveKnownSlug(malId).orEmpty()
        if (resolvedSlug.isNotBlank()) animeRepo.registerSlug(malId, resolvedSlug)
        val encodedSlug = Uri.encode(resolvedSlug)
        navController.navigate("detail/$malId?slug=$encodedSlug")
    }

    fun openPlayer(
        malId: Int,
        ep: Int,
        audio: String,
        slug: String?,
        epSlug: String? = null,
        season: Int = 1,
        isMovie: Boolean = false,
        languages: List<String> = emptyList(),
        title: String,
        cover: String,
        banner: String?,
        epTitle: String?,
        epCount: Int = 0,
        resumeMs: Long = 0L,
        offlinePath: String = ""
    ) {
        val safeSlug = slug?.takeIf { it.isNotBlank() } ?: animeRepo.resolveKnownSlug(malId) ?: malId.toString()
        val encodedSlug = Uri.encode(safeSlug)
        val encodedEpSlug = Uri.encode(epSlug.orEmpty())
        val encodedLangs = Uri.encode(languages.joinToString(","))
        val encodedTitle = Uri.encode(title)
        val encodedCover = Uri.encode(cover)
        val encodedBanner = Uri.encode(banner.orEmpty())
        val encodedEpTitle = Uri.encode(epTitle.orEmpty())
        val encodedOffline = Uri.encode(offlinePath)
        navController.navigate(
            "player/$malId/$ep/$audio?slug=$encodedSlug&epSlug=$encodedEpSlug&season=$season&isMovie=$isMovie&langs=$encodedLangs&title=$encodedTitle&cover=$encodedCover&banner=$encodedBanner&epTitle=$encodedEpTitle&epCount=$epCount&resumeMs=$resumeMs&offlinePath=$encodedOffline"
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp && showBottomBar

        Scaffold(
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showBottomBar && !useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        topDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(ROUTE_HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    if (dest.route == ROUTE_DOWNLOADS && activeDownloadCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge(containerColor = CrimsonPrimary, contentColor = Color.White) {
                                                    Text(activeDownloadCount.toString())
                                                }
                                            }
                                        ) {
                                            Icon(dest.icon, contentDescription = dest.label)
                                        }
                                    } else {
                                        Icon(dest.icon, contentDescription = dest.label)
                                    }
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Color.White,
                                    selectedTextColor = CrimsonPrimary,
                                    indicatorColor = CrimsonPrimary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        topDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(dest.route) {
                                        popUpTo(ROUTE_HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    if (dest.route == ROUTE_DOWNLOADS && activeDownloadCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge(containerColor = CrimsonPrimary, contentColor = Color.White) {
                                                    Text(activeDownloadCount.toString())
                                                }
                                            }
                                        ) {
                                            Icon(dest.icon, contentDescription = dest.label)
                                        }
                                    } else {
                                        Icon(dest.icon, contentDescription = dest.label)
                                    }
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = Color.White,
                                    indicatorColor = CrimsonPrimary
                                )
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_HOME,
                        enterTransition = { fadeIn(animationSpec = tween(220)) },
                        exitTransition = { fadeOut(animationSpec = tween(180)) }
                    ) {
                        composable(ROUTE_HOME) {
                            HomeScreen(
                                catalogState = catalogState,
                                isSyncing = isSyncing,
                                selectedGenre = selectedGenre,
                                preferredAudioMode = preferredAudioMode,
                                continueWatching = continueWatching,
                                watchlist = watchlist,
                                ads = activeAds,
                                settings = appSettings,
                                unreadNotificationCount = unreadCount,
                                onSelectGenre = mainVm::selectGenre,
                                onSyncClick = { mainVm.syncCatalog(notifyOnNew = true) },
                                onOpenNotifications = { showNotificationsSheet = true },
                                onOpenAnime = { id, slug -> openDetail(id, slug) },
                                onQuickWatch = { item ->
                                    openPlayer(
                                        malId = item.malId,
                                        ep = 1,
                                        audio = preferredAudioMode.key,
                                        slug = item.slug,
                                        epSlug = item.slug?.let { "$it-1x1" },
                                        season = 1,
                                        isMovie = item.format.equals("MOVIE", ignoreCase = true),
                                        languages = item.languages,
                                        title = item.displayTitle,
                                        cover = item.coverImage,
                                        banner = item.bannerImage,
                                        epTitle = "Episode 1",
                                        epCount = item.episodes ?: 0
                                    )
                                },
                                onResumeHistory = { entry ->
                                    openPlayer(
                                        malId = entry.malId.toInt(),
                                        ep = entry.episodeNumber.toInt(),
                                        audio = preferredAudioMode.key,
                                        slug = animeRepo.resolveKnownSlug(entry.malId.toInt()),
                                        title = entry.animeTitle,
                                        cover = entry.coverImage,
                                        banner = entry.bannerImage,
                                        epTitle = entry.episodeTitle,
                                        resumeMs = entry.positionMs
                                    )
                                },
                                onToggleWatchlist = { mainVm.toggleWatchlist(it) },
                                onAdImpression = mainVm::markAdImpression,
                                onAdClick = mainVm::recordAdClick
                            )
                        }

                        composable(ROUTE_SEARCH) {
                            SearchScreen(
                                query = searchQuery,
                                searchState = searchState,
                                liveSuggestions = searchSuggestions,
                                suggestions = cachedAnime,
                                ads = activeAds,
                                settings = appSettings,
                                onQueryChange = mainVm::onSearchQueryChanged,
                                onOpenAnime = { id, slug -> openDetail(id, slug) },
                                onAdImpression = mainVm::markAdImpression,
                                onAdClick = mainVm::recordAdClick
                            )
                        }

                        composable(ROUTE_DOWNLOADS) {
                            DownloadsScreen(
                                downloads = downloads,
                                isGuest = mainVm.isGuest,
                                isAdmin = isAdmin,
                                downloadsEnabled = appSettings.downloadsEnabled,
                                onPlayOffline = { dl ->
                                    openPlayer(
                                        malId = dl.malId,
                                        ep = dl.episodeNumber,
                                        audio = dl.audioType,
                                        slug = animeRepo.resolveKnownSlug(dl.malId),
                                        title = dl.animeTitle,
                                        cover = dl.coverImage,
                                        banner = null,
                                        epTitle = dl.episodeTitle,
                                        offlinePath = dl.localFilePath
                                    )
                                },
                                onRetryDownload = { dl ->
                                    openDetail(dl.malId)
                                },
                                onDeleteDownload = mainVm::deleteDownload,
                                onOpenAnime = { id -> openDetail(id) },
                                onOpenSignIn = onOpenSignIn,
                                onOpenAdminSettings = { navController.navigate("admin?tab=2") }
                            )
                        }

                        composable(ROUTE_LIBRARY) {
                            LibraryScreen(
                                watchlist = watchlist,
                                history = history,
                                isGuest = mainVm.isGuest,
                                onOpenAnime = { id -> openDetail(id) },
                                onResumeHistory = { entry ->
                                    openPlayer(
                                        malId = entry.malId.toInt(),
                                        ep = entry.episodeNumber.toInt(),
                                        audio = preferredAudioMode.key,
                                        slug = animeRepo.resolveKnownSlug(entry.malId.toInt()),
                                        title = entry.animeTitle,
                                        cover = entry.coverImage,
                                        banner = entry.bannerImage,
                                        epTitle = entry.episodeTitle,
                                        resumeMs = entry.positionMs
                                    )
                                },
                                onRemoveWatchlist = mainVm::removeFromWatchlist,
                                onUpdateWatchlistStatus = mainVm::updateWatchlistStatus,
                                onRemoveHistory = mainVm::removeHistoryEntry,
                                onOpenSignIn = onOpenSignIn
                            )
                        }

                        composable(ROUTE_PROFILE) {
                            ProfileScreen(
                                profile = profile,
                                isGuest = mainVm.isGuest,
                                fallbackName = userDisplayName,
                                fallbackEmail = userEmail,
                                fallbackPhoto = userPhotoUrl,
                                health = healthState,
                                preferredAudioMode = preferredAudioMode,
                                autoFallbackHindi = autoFallbackHindi,
                                isAdmin = isAdmin,
                                unreadNotifications = unreadCount,
                                onOpenNotifications = { showNotificationsSheet = true },
                                onUpdateAudioMode = mainVm::setAudioMode,
                                onToggleAutoFallbackHindi = mainVm::setAutoFallbackHindi,
                                onUpdateQuality = { mainVm.updateUserPrefs(preferredQuality = it) },
                                onUpdateSubtitle = { mainVm.updateUserPrefs(preferredSubtitleLang = it) },
                                onToggleNotifications = { mainVm.updateUserPrefs(notificationsEnabled = it) },
                                onToggleAutoPlay = { mainVm.updateUserPrefs(autoPlayNext = it) },
                                onToggleSkipIntro = { mainVm.updateUserPrefs(skipIntroEnabled = it) },
                                onOpenAdminConsole = { navController.navigate("admin?tab=0") },
                                onAdminUnlockHint = mainVm::showMessage,
                                onClearCache = mainVm::clearAppCache,
                                onOpenSignIn = onOpenSignIn,
                                onSignOut = { AuthManager.signOut(credentialManager, scope) }
                            )
                        }

                        composable(
                            route = ROUTE_DETAIL,
                            arguments = listOf(
                                navArgument("malId") { type = NavType.IntType },
                                navArgument("slug") { type = NavType.StringType; defaultValue = "" }
                            )
                        ) { entry ->
                            val malId = entry.arguments?.getInt("malId") ?: 0
                            val slugArg = entry.arguments?.getString("slug")?.takeIf { it.isNotBlank() }
                            val detailVm: AnimeDetailViewModel = viewModel(
                                key = "detail_${uid.ifBlank { "guest" }}_${malId}_${slugArg.orEmpty()}",
                                factory = viewModelFactory {
                                    initializer {
                                        AnimeDetailViewModel(
                                            malId = malId,
                                            initialSlug = slugArg,
                                            animeRepo = animeRepo
                                        )
                                    }
                                }
                            )
                            val detailState by detailVm.detailState.collectAsStateWithLifecycle()
                            val episodesState by detailVm.episodesState.collectAsStateWithLifecycle()
                            val thumbs by detailVm.thumbnails.collectAsStateWithLifecycle()
                            val inList = watchlist.any { it.malId == malId.toLong() }
                            val lastEp = history.firstOrNull { it.malId == malId.toLong() }?.episodeNumber?.toInt()
                            val downloadsForAnime = remember(downloads, malId) {
                                downloads.filter { it.malId == malId }.associateBy { it.episodeNumber }
                            }
                            val watchedForAnime = remember(history, malId) {
                                history.filter { it.malId == malId.toLong() }
                                    .associate { entry ->
                                        val pct = if (entry.completed) 100 else entry.progressPercent.toInt().coerceIn(0, 100)
                                        entry.episodeNumber.toInt() to pct
                                    }
                            }

                            AnimeDetailScreen(
                                detailState = detailState,
                                episodesState = episodesState,
                                thumbnails = thumbs,
                                downloadsByEpisode = downloadsForAnime,
                                watchedEpisodes = watchedForAnime,
                                inWatchlist = inList,
                                lastWatchedEp = lastEp,
                                preferredAudioMode = preferredAudioMode,
                                ads = activeAds,
                                settings = appSettings,
                                onBack = { navController.popBackStack() },
                                onRetry = { detailVm.load() },
                                onPlayEpisode = { full, ep, mode, season ->
                                    openPlayer(
                                        malId = malId,
                                        ep = ep.number,
                                        audio = mode.key,
                                        slug = full.slug,
                                        epSlug = ep.watchSlug ?: "${full.slug}-${season}x${ep.number}",
                                        season = season,
                                        isMovie = full.anime.type.equals("MOVIE", ignoreCase = true),
                                        languages = full.anime.languages,
                                        title = full.anime.displayTitle,
                                        cover = full.anime.poster ?: full.anime.cover.orEmpty(),
                                        banner = full.anime.cover,
                                        epTitle = ep.title,
                                        epCount = full.episodes.size.coerceAtLeast(full.anime.episodes ?: 0)
                                    )
                                },
                                onPlayOfflineEpisode = { dl ->
                                    openPlayer(
                                        malId = dl.malId,
                                        ep = dl.episodeNumber,
                                        audio = dl.audioType,
                                        slug = slugArg,
                                        title = dl.animeTitle,
                                        cover = dl.coverImage,
                                        banner = null,
                                        epTitle = dl.episodeTitle,
                                        offlinePath = dl.localFilePath
                                    )
                                },
                                onToggleWatchlist = { mainVm.toggleWatchlist(it) },
                                onOpenAnime = { id, slug -> openDetail(id, slug) },
                                onAdImpression = mainVm::markAdImpression,
                                onAdClick = mainVm::recordAdClick
                            )
                        }

                        composable(
                            route = ROUTE_PLAYER,
                            arguments = listOf(
                                navArgument("malId") { type = NavType.IntType },
                                navArgument("ep") { type = NavType.IntType },
                                navArgument("audio") { type = NavType.StringType },
                                navArgument("slug") { type = NavType.StringType; defaultValue = "" },
                                navArgument("epSlug") { type = NavType.StringType; defaultValue = "" },
                                navArgument("season") { type = NavType.IntType; defaultValue = 1 },
                                navArgument("isMovie") { type = NavType.BoolType; defaultValue = false },
                                navArgument("langs") { type = NavType.StringType; defaultValue = "" },
                                navArgument("title") { type = NavType.StringType; defaultValue = "" },
                                navArgument("cover") { type = NavType.StringType; defaultValue = "" },
                                navArgument("banner") { type = NavType.StringType; defaultValue = "" },
                                navArgument("epTitle") { type = NavType.StringType; defaultValue = "" },
                                navArgument("epCount") { type = NavType.IntType; defaultValue = 0 },
                                navArgument("resumeMs") { type = NavType.LongType; defaultValue = 0L },
                                navArgument("offlinePath") { type = NavType.StringType; defaultValue = "" }
                            )
                        ) { entry ->
                            val malId = entry.arguments?.getInt("malId") ?: 0
                            val ep = entry.arguments?.getInt("ep") ?: 1
                            val audioKey = entry.arguments?.getString("audio") ?: AudioMode.HINDI.key
                            val slug = entry.arguments?.getString("slug")?.takeIf { it.isNotBlank() }
                                ?: animeRepo.resolveKnownSlug(malId)
                                ?: malId.toString()
                            val epSlug = entry.arguments?.getString("epSlug")?.takeIf { it.isNotBlank() }
                            val season = entry.arguments?.getInt("season") ?: 1
                            val isMovie = entry.arguments?.getBoolean("isMovie") ?: false
                            val title = entry.arguments?.getString("title").orEmpty().ifBlank { "Anime #$malId" }
                            val cover = entry.arguments?.getString("cover").orEmpty()
                            val banner = entry.arguments?.getString("banner")?.takeIf { it.isNotBlank() }
                            val epTitle = entry.arguments?.getString("epTitle")?.takeIf { it.isNotBlank() }
                            val epCount = entry.arguments?.getInt("epCount") ?: 0
                            val resumeMs = entry.arguments?.getLong("resumeMs") ?: 0L
                            val offlinePath = entry.arguments?.getString("offlinePath")?.takeIf { it.isNotBlank() }
                            val knownAltTitles = remember(malId) { animeRepo.resolveKnownTitles(malId) }

                            val playerVm: PlayerViewModel = viewModel(
                                key = "player_${uid.ifBlank { "guest" }}_${slug}_${season}_${ep}_${audioKey}_${offlinePath.orEmpty().hashCode()}",
                                factory = viewModelFactory {
                                    initializer {
                                        PlayerViewModel(
                                            malId = malId,
                                            slug = slug,
                                            animeTitle = title,
                                            alternateTitles = knownAltTitles,
                                            isMovie = isMovie,
                                            coverImage = cover,
                                            bannerImage = banner,
                                            initialEpisode = ep,
                                            initialSeason = season,
                                            initialEpisodeSlug = epSlug,
                                            initialEpisodeCount = epCount,
                                            episodeTitle = epTitle,
                                            offlineFilePath = offlinePath,
                                            isGuest = mainVm.isGuest,
                                            animeRepo = animeRepo,
                                            firestoreRepo = firestoreRepo
                                        ).apply {
                                            setInitialResume(resumeMs)
                                            selectQuality(profile?.preferredQuality ?: "Auto")
                                        }
                                    }
                                }
                            )

                            val currentEp by playerVm.currentEpisode.collectAsStateWithLifecycle()
                            val currentSeason by playerVm.currentSeason.collectAsStateWithLifecycle()
                            val seasonsList by playerVm.seasons.collectAsStateWithLifecycle()
                            val seasonEpisodes by playerVm.seasonEpisodes.collectAsStateWithLifecycle()
                            val isLoadingSeasonEpisodes by playerVm.isLoadingSeasonEpisodes.collectAsStateWithLifecycle()
                            val streamState by playerVm.streamState.collectAsStateWithLifecycle()
                            val activeCandidateIndex by playerVm.activeCandidateIndex.collectAsStateWithLifecycle()
                            val sniffedStream by playerVm.sniffedStream.collectAsStateWithLifecycle()
                            val forceNativePlayer by playerVm.forceNativePlayer.collectAsStateWithLifecycle()
                            val retryNonce by playerVm.retryNonce.collectAsStateWithLifecycle()
                            val quality by playerVm.selectedQuality.collectAsStateWithLifecycle()
                            val speed by playerVm.playbackSpeed.collectAsStateWithLifecycle()
                            val autoPlayNext by playerVm.autoPlayNext.collectAsStateWithLifecycle()
                            val isOffline by playerVm.isOfflineMode.collectAsStateWithLifecycle()
                            val dlMsg by playerVm.downloadMessage.collectAsStateWithLifecycle()

                            val currentEpDownload = remember(downloads, malId, currentEp) {
                                downloads.firstOrNull { it.malId == malId && it.episodeNumber == currentEp }
                            }

                            PlayerScreen(
                                animeTitle = title,
                                currentEpisode = currentEp,
                                currentSeason = currentSeason,
                                seasons = seasonsList,
                                seasonEpisodes = seasonEpisodes,
                                isLoadingSeasonEpisodes = isLoadingSeasonEpisodes,
                                isMovie = isMovie,
                                streamState = streamState,
                                activeCandidateIndex = activeCandidateIndex,
                                sniffedStream = sniffedStream,
                                forceNativePlayer = forceNativePlayer,
                                retryNonce = retryNonce,
                                selectedQuality = quality,
                                playbackSpeed = speed,
                                autoPlayNext = autoPlayNext,
                                isOfflineMode = isOffline,
                                offlineFilePath = offlinePath,
                                currentEpisodeDownload = currentEpDownload,
                                downloadMessage = dlMsg,
                                ads = activeAds,
                                settings = appSettings,
                                consumeResumeMs = playerVm::consumeResumePosition,
                                onBack = { navController.popBackStack() },
                                onRetry = { playerVm.loadStream(bypassCache = true) },
                                onPlaybackError = playerVm::tryNextCandidateSilently,
                                onSwitchSeason = playerVm::switchSeason,
                                onSwitchEpisode = { newEp, epSlug -> playerVm.switchEpisode(newEp, epSlug) },
                                onSniffedStream = playerVm::onSniffedStream,
                                onToggleNativeVsEmbed = playerVm::toggleNativeVsEmbed,
                                onSelectQuality = playerVm::selectQuality,
                                onSelectSpeed = playerVm::setPlaybackSpeed,
                                onToggleAutoPlayNext = playerVm::toggleAutoPlayNext,
                                onSaveProgress = playerVm::saveProgress,
                                onDirectDownload = playerVm::requestDirectDownload,
                                onPlayOfflineDownload = { dl ->
                                    openPlayer(
                                        malId = dl.malId,
                                        ep = dl.episodeNumber,
                                        audio = dl.audioType,
                                        slug = slug,
                                        isMovie = isMovie,
                                        title = dl.animeTitle,
                                        cover = dl.coverImage,
                                        banner = banner,
                                        epTitle = dl.episodeTitle,
                                        epCount = epCount,
                                        offlinePath = dl.localFilePath
                                    )
                                },
                                onDismissDownloadMsg = playerVm::clearDownloadMessage,
                                onAdImpression = mainVm::markAdImpression,
                                onAdClick = mainVm::recordAdClick
                            )
                        }

                        composable(
                            route = ROUTE_ADMIN,
                            arguments = listOf(navArgument("tab") { type = NavType.IntType; defaultValue = 0 })
                        ) { entry ->
                            val initialTab = entry.arguments?.getInt("tab") ?: 0
                            AdminDashboardScreen(
                                isAdmin = isAdmin,
                                ads = adminAds,
                                users = adminUsers,
                                settings = appSettings,
                                health = healthState,
                                initialTab = initialTab,
                                onStartListeners = mainVm::startAdminListeners,
                                onStopListeners = mainVm::stopAdminListeners,
                                onBack = { navController.popBackStack() },
                                onSaveAd = mainVm::saveAdminAd,
                                onToggleAd = mainVm::toggleAdActive,
                                onDeleteAd = mainVm::deleteAd,
                                onSaveSettings = mainVm::saveAppSettings,
                                onTestApis = mainVm::testAdminApis,
                                onClearCache = mainVm::clearAppCache,
                                onPublishAnnouncement = mainVm::publishAnnouncement,
                                onToggleUserStatus = mainVm::toggleUserStatus,
                                onShowToast = mainVm::showMessage
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNotificationsSheet) {
        NotificationsSheet(
            notifications = notifications,
            announcements = announcements,
            onDismiss = { showNotificationsSheet = false },
            onMarkRead = mainVm::markNotificationRead,
            onOpenAnime = { id -> openDetail(id) }
        )
    }

    popupAd?.let { ad ->
        PopupAdDialog(
            ad = ad,
            onDismiss = mainVm::dismissPopupAd,
            onClick = mainVm::recordAdClick
        )
    }
}

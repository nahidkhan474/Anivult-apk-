package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.R
import com.example.core.SafeUrl
import com.example.core.UiState
import kotlinx.coroutines.delay
import com.example.data.CatalogSnapshot
import com.example.data.api.AnimeSummary
import com.example.data.api.AudioMode
import com.example.data.remote.AdConfig
import com.example.data.remote.AppSettings
import com.example.data.remote.HistoryEntry
import com.example.data.remote.WatchlistItem
import com.example.ui.components.AnimePosterCard
import com.example.ui.components.BannerAdSlot
import com.example.ui.components.ContinueWatchingCard
import com.example.ui.components.HomeLoadingSkeleton
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AmberGold
import com.example.ui.theme.ArcViolet
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.ObsidianBg

@Composable
fun HomeScreen(
    catalogState: UiState<CatalogSnapshot>,
    isSyncing: Boolean,
    selectedGenre: String,
    preferredAudioMode: AudioMode,
    continueWatching: List<HistoryEntry>,
    watchlist: List<WatchlistItem>,
    ads: List<AdConfig>,
    settings: AppSettings,
    unreadNotificationCount: Int,
    onSelectGenre: (String) -> Unit,
    onSyncClick: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenAnime: (Int, String?) -> Unit,
    onQuickWatch: (AnimeSummary) -> Unit,
    onResumeHistory: (HistoryEntry) -> Unit,
    onToggleWatchlist: (AnimeSummary) -> Unit,
    onAdImpression: (String) -> Unit,
    onAdClick: (String) -> Unit
) {
    when (catalogState) {
        is UiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize()) {
                HomeLoadingSkeleton()
            }
        }

        is UiState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBg)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Unable to Load Catalog",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = catalogState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = onSyncClick,
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                        modifier = Modifier.testTag("retry_sync_button")
                    ) {
                        Text("Retry", color = Color.White)
                    }
                }
            }
        }

        is UiState.Success -> {
            val context = LocalContext.current
            var dismissedUpdate by remember(settings.minAppVersion, settings.updateUrl) { mutableStateOf(false) }
            val hasAppUpdate = remember(settings.minAppVersion, settings.updateUrl) {
                SafeUrl.isValidHttps(settings.updateUrl) &&
                    isNewerVersion(settings.minAppVersion, BuildConfig.VERSION_NAME)
            }
            val catalog = catalogState.data
            val watchlistIds = remember(watchlist) { watchlist.map { it.malId }.toSet() }
            val categories = remember { listOf("All", "Hindi Dubs", "Movies") }
            val filteredItems = remember(catalog, selectedGenre) {
                when (selectedGenre) {
                    "Movies" -> (catalog.mostWatchedFilms + catalog.animeMovies + catalog.cartoonFilms).distinctBy { it.malId }
                    "Hindi Dubs" -> catalog.hindiDubSpotlight.ifEmpty { catalog.seasonal }
                    else -> catalog.seasonal
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBg),
                contentPadding = PaddingValues(bottom = 28.dp)
            ) {
                // Hero Spotlight Carousel
                item {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        val banners = catalog.featuredBanners
                        val pagerState = rememberPagerState(pageCount = { banners.size.coerceAtLeast(1) })
                        LaunchedEffect(banners.size, pagerState.isScrollInProgress) {
                            if (banners.size > 1 && !pagerState.isScrollInProgress) {
                                delay(5500L)
                                val next = (pagerState.currentPage + 1) % banners.size
                                pagerState.animateScrollToPage(next)
                            }
                        }
                        HorizontalPager(
                            state = pagerState,
                            key = { page -> banners.getOrNull(page)?.malId ?: page },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(430.dp)
                        ) { page ->
                            val hero = banners.getOrNull(page) ?: return@HorizontalPager
                            val inList = watchlistIds.contains(hero.malId.toLong())
                            HeroBannerSlide(
                                item = hero,
                                inList = inList,
                                audioBadge = preferredAudioMode.shortLabel,
                                onWatch = { onQuickWatch(hero) },
                                onToggleList = { onToggleWatchlist(hero) },
                                onOpenDetail = { onOpenAnime(hero.malId, hero.slug) }
                            )
                        }

                        // Floating top bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_anivault_logo_1798047099957),
                                    contentDescription = "AniVault logo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "ANIVAULT",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                if (catalog.fromCache) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(color = AmberGold, shape = RoundedCornerShape(4.dp)) {
                                        Text(
                                            text = "CACHED",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.Black,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = onSyncClick,
                                    modifier = Modifier.testTag("home_sync_button")
                                ) {
                                    if (isSyncing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            color = Color.White,
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "Refresh catalog",
                                            tint = Color.White
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onOpenNotifications,
                                    modifier = Modifier.testTag("home_notifications_button")
                                ) {
                                    Box {
                                        Icon(
                                            imageVector = Icons.Rounded.Notifications,
                                            contentDescription = "Notifications",
                                            tint = Color.White
                                        )
                                        if (unreadNotificationCount > 0) {
                                            Box(
                                                modifier = Modifier
                                                    .size(9.dp)
                                                    .align(Alignment.TopEnd)
                                                    .clip(CircleShape)
                                                    .background(CrimsonPrimary)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Pager dot indicator
                        if (banners.size > 1) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                repeat(banners.size) { index ->
                                    val selected = pagerState.currentPage == index
                                    Box(
                                        modifier = Modifier
                                            .height(4.dp)
                                            .width(if (selected) 20.dp else 6.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (selected) CrimsonPrimary else Color.White.copy(alpha = 0.35f)
                                            )
                                    )
                                }
                            }
                        }
                    }
                }

                // Spacer below spotlight carousel
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                }

                // Remote Admin Update Available Banner
                if (hasAppUpdate && !dismissedUpdate) {
                    item {
                        Surface(
                            color = EmeraldLive.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .border(1.dp, EmeraldLive.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                .testTag("home_update_banner")
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(
                                            imageVector = Icons.Rounded.SystemUpdate,
                                            contentDescription = null,
                                            tint = EmeraldLive,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "New Update v${settings.minAppVersion} Available",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    IconButton(onClick = { dismissedUpdate = true }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Dismiss update notice",
                                            tint = Color.White.copy(alpha = 0.7f)
                                        )
                                    }
                                }
                                if (settings.updateMessage.isNotBlank()) {
                                    Text(
                                        text = settings.updateMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.padding(bottom = 10.dp)
                                    )
                                }
                                Button(
                                    onClick = { SafeUrl.openExternalHttps(context, settings.updateUrl) },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("home_update_now_button")
                                ) {
                                    Text("Update Now", color = Color.Black, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Remote Admin Announcement Bar
                if (settings.announcementActive && settings.announcementText.isNotBlank()) {
                    item {
                        Surface(
                            color = ArcViolet.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .border(1.dp, ArcViolet.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Campaign,
                                    contentDescription = null,
                                    tint = Color(0xFFCBBFFF),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = settings.announcementText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                // Remote Banner Ad: HOME_TOP
                item {
                    BannerAdSlot(
                        placement = "HOME_TOP",
                        ads = ads,
                        settings = settings,
                        onImpression = onAdImpression,
                        onClick = onAdClick
                    )
                }

                // Continue Watching row
                if (continueWatching.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Continue Watching", subtitle = "Pick up right where you left off")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(continueWatching, key = { it.id }) { entry ->
                                ContinueWatchingCard(
                                    entry = entry,
                                    onResume = { onResumeHistory(entry) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }

                // Most Watched Shows (Ranked #1..#10)
                if (catalog.mostWatchedShows.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "Most Watched Shows",
                            subtitle = "Trending Hindi, Tamil & Telugu dubbed series"
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(catalog.mostWatchedShows, key = { "mw_${it.malId}" }) { item ->
                                AnimePosterCard(
                                    item = item,
                                    onClick = { onOpenAnime(item.malId, item.slug) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }

                // Newest Drops
                if (catalog.newestDrops.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "Newest Drops",
                            subtitle = "Latest seasonal anime episodes"
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(catalog.newestDrops, key = { "nd_${it.malId}" }) { item ->
                                AnimePosterCard(
                                    item = item,
                                    onClick = { onOpenAnime(item.malId, item.slug) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }

                // Category Chips
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(categories, key = { it }) { genre ->
                            val selected = genre == selectedGenre
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectGenre(genre) },
                                label = { Text(genre) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CrimsonPrimary,
                                    selectedLabelColor = Color.White
                                ),
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                }

                // Filtered Spotlight when user selects Movies / Cartoons / Audio tag
                if (selectedGenre != "All" && filteredItems.isNotEmpty()) {
                    item {
                        SectionHeader(
                            title = "$selectedGenre Collection",
                            subtitle = "${filteredItems.size} titles ready to stream"
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(filteredItems.take(24), key = { "flt_${it.malId}" }) { item ->
                                AnimePosterCard(
                                    item = item,
                                    onClick = { onOpenAnime(item.malId, item.slug) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }

                // New Anime Arrivals
                if (catalog.newAnimeArrivals.isNotEmpty()) {
                    item {
                        SectionHeader(title = "New Anime Arrivals", subtitle = "Freshly added series")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(catalog.newAnimeArrivals, key = { "na_${it.malId}" }) { item ->
                                AnimePosterCard(
                                    item = item,
                                    onClick = { onOpenAnime(item.malId, item.slug) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }

                // Remote Banner Ad: HOME_FEED
                item {
                    BannerAdSlot(
                        placement = "HOME_FEED",
                        ads = ads,
                        settings = settings,
                        onImpression = onAdImpression,
                        onClick = onAdClick
                    )
                }

                // Most Watched Films
                if (catalog.mostWatchedFilms.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Most Watched Films", subtitle = "Top anime & animated movies")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(catalog.mostWatchedFilms, key = { "mwf_${it.malId}" }) { item ->
                                AnimePosterCard(
                                    item = item,
                                    onClick = { onOpenAnime(item.malId, item.slug) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }

                // Anime Movies
                if (catalog.animeMovies.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Anime Movies", subtitle = "Feature-length Hindi & multi-audio films")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(catalog.animeMovies, key = { "am_${it.malId}" }) { item ->
                                AnimePosterCard(
                                    item = item,
                                    onClick = { onOpenAnime(item.malId, item.slug) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }

                // Cartoon Series
                if (catalog.cartoonSeries.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Cartoon Series", subtitle = "Classic & modern dubbed cartoons")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(catalog.cartoonSeries, key = { "cs_${it.malId}" }) { item ->
                                AnimePosterCard(
                                    item = item,
                                    onClick = { onOpenAnime(item.malId, item.slug) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }

                // Cartoon Films
                if (catalog.cartoonFilms.isNotEmpty()) {
                    item {
                        SectionHeader(title = "Cartoon Films", subtitle = "Animated movies in Hindi, Tamil & Telugu")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(catalog.cartoonFilms, key = { "cf_${it.malId}" }) { item ->
                                AnimePosterCard(
                                    item = item,
                                    onClick = { onOpenAnime(item.malId, item.slug) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroBannerSlide(
    item: AnimeSummary,
    inList: Boolean,
    audioBadge: String,
    onWatch: () -> Unit,
    onToggleList: () -> Unit,
    onOpenDetail: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(onClick = onOpenDetail)
    ) {
        AsyncImage(
            model = item.bannerImage ?: item.coverImage,
            contentDescription = item.displayTitle,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to ObsidianBg.copy(alpha = 0.55f),
                            0.35f to Color.Transparent,
                            0.7f to ObsidianBg.copy(alpha = 0.72f),
                            1.0f to ObsidianBg
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 28.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    color = CrimsonPrimary,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "HINDI · TAMIL · TELUGU",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                if (item.rank != null && item.rank > 0) {
                    Surface(
                        color = AmberGold,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "#${item.rank} TRENDING",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Black,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
                item.seasonLabel?.takeIf { it.isNotBlank() }?.let { lbl ->
                    Surface(
                        color = Color.White.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = lbl,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = item.displayTitle,
                style = MaterialTheme.typography.displayMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            item.episodeBadge?.takeIf { it.isNotBlank() }?.let { epBadge ->
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = epBadge,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.8f)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onWatch,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("hero_watch_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = Color.White)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Watch · $audioBadge", color = Color.White)
                }
                OutlinedButton(
                    onClick = onToggleList,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("hero_list_button")
                ) {
                    Icon(
                        imageVector = if (inList) Icons.Rounded.Check else Icons.Rounded.Add,
                        contentDescription = null,
                        tint = Color.White
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (inList) "In List" else "My List", color = Color.White)
                }
            }
        }
    }
}

private fun isNewerVersion(remote: String, local: String): Boolean {
    val rParts = remote.trim().removePrefix("v").removePrefix("V")
        .split(".").mapNotNull { it.trim().toIntOrNull() }
    val lParts = local.trim().removePrefix("v").removePrefix("V")
        .split(".").mapNotNull { it.trim().toIntOrNull() }
    if (rParts.isEmpty() || lParts.isEmpty()) return false
    val maxLen = maxOf(rParts.size, lParts.size)
    for (i in 0 until maxLen) {
        val r = rParts.getOrElse(i) { 0 }
        val l = lParts.getOrElse(i) { 0 }
        if (r != l) return r > l
    }
    return false
}

package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.SafeUrl
import com.example.core.UiState
import com.example.data.FullAnimeDetail
import com.example.data.api.AnimeSummary
import com.example.data.api.AudioMode
import com.example.data.api.EpisodeItem
import com.example.data.local.DownloadEntryEntity
import com.example.data.remote.AdConfig
import com.example.data.remote.AppSettings
import com.example.ui.components.BannerAdSlot
import com.example.ui.components.SectionHeader
import com.example.ui.theme.ArcViolet
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.ObsidianBg
import java.io.File

@Composable
fun AnimeDetailScreen(
    detailState: UiState<FullAnimeDetail>,
    episodesState: UiState<List<EpisodeItem>>,
    thumbnails: Map<Int, String>,
    downloadsByEpisode: Map<Int, DownloadEntryEntity>,
    watchedEpisodes: Map<Int, Int> = emptyMap(),
    inWatchlist: Boolean,
    lastWatchedEp: Int?,
    preferredAudioMode: AudioMode,
    ads: List<AdConfig>,
    settings: AppSettings,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPlayEpisode: (FullAnimeDetail, EpisodeItem, AudioMode, Int) -> Unit,
    onPlayOfflineEpisode: (DownloadEntryEntity) -> Unit,
    onToggleWatchlist: (AnimeSummary) -> Unit,
    onOpenAnime: (Int, String?) -> Unit,
    onAdImpression: (String) -> Unit,
    onAdClick: (String) -> Unit
) {
    val context = LocalContext.current
    var expandSynopsis by remember { mutableStateOf(false) }
    var episodeQuery by remember { mutableStateOf("") }
    var sortDescending by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        when (detailState) {
            is UiState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = CrimsonPrimary)
                }
            }
            is UiState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = detailState.message,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
                    ) {
                        Text("Retry", color = Color.White)
                    }
                }
            }
            is UiState.Success -> {
                val detail = detailState.data
                val anime = detail.anime
                val malId = anime.malId ?: 0
                val summary = AnimeSummary(
                    malId = malId,
                    slug = detail.slug,
                    title = anime.title.orEmpty().ifBlank { "Anime #$malId" },
                    titleEnglish = anime.titleEnglish,
                    coverImage = anime.poster ?: anime.cover.orEmpty(),
                    bannerImage = anime.cover,
                    description = SafeUrl.stripHtml(anime.synopsis),
                    genres = anime.genres,
                    languages = anime.languages,
                    episodes = anime.episodes,
                    format = anime.type,
                    status = anime.status
                )
                val currentEpisodes = (episodesState as? UiState.Success)?.data ?: detail.episodes
                val displayedEpisodes = remember(episodesState, episodeQuery, sortDescending) {
                    val data = (episodesState as? UiState.Success)?.data.orEmpty()
                    val q = episodeQuery.trim()
                    data.filter { ep ->
                        q.isBlank() ||
                            ep.number.toString().contains(q) ||
                            ep.title.contains(q, ignoreCase = true)
                    }.let { list ->
                        if (sortDescending) list.sortedByDescending { it.number } else list.sortedBy { it.number }
                    }
                }
                val targetEp = currentEpisodes.firstOrNull { it.number == lastWatchedEp }
                    ?: currentEpisodes.firstOrNull()
                    ?: EpisodeItem(
                        number = 1,
                        season = 1,
                        title = "Episode 1",
                        watchSlug = "${detail.slug}-1x1"
                    )

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 36.dp)
                ) {
                    // Banner + Poster Header
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(310.dp)
                        ) {
                            AsyncImage(
                                model = anime.cover ?: anime.poster,
                                contentDescription = anime.displayTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colorStops = arrayOf(
                                                0.0f to ObsidianBg.copy(alpha = 0.65f),
                                                0.45f to ObsidianBg.copy(alpha = 0.35f),
                                                1.0f to ObsidianBg
                                            )
                                        )
                                    )
                            )
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                AsyncImage(
                                    model = anime.poster ?: anime.cover,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .width(96.dp)
                                        .height(138.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = anime.displayTitle,
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = Color.White,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        anime.type?.let {
                                            Text(it, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(0.85f))
                                        }
                                        anime.aired?.let {
                                            Text(it, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(0.85f))
                                        }
                                        anime.duration?.let {
                                            Text(it, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(0.85f))
                                        }
                                    }
                                    anime.episodes?.let { epTotal ->
                                        Text(
                                            text = "$epTotal Episodes Released",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = EmeraldLive,
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Primary Watch + Watchlist + Multi-Audio Quick Actions
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { onPlayEpisode(detail, targetEp, AudioMode.HINDI, 1) },
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("detail_watch_button")
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, null, tint = Color.White)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "WATCH EP ${targetEp.number} · HINDI",
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onToggleWatchlist(summary) },
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .testTag("detail_watchlist_button")
                                ) {
                                    Icon(
                                        imageVector = if (inWatchlist) Icons.Rounded.Check else Icons.Rounded.Add,
                                        contentDescription = if (inWatchlist) "In Watchlist" else "Add to Watchlist",
                                        tint = if (inWatchlist) CrimsonPrimary else Color.White
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val shareText = "Watch ${anime.displayTitle} in Hindi Dub on AniVault!"
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, shareText)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "Share Anime"))
                                    },
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .testTag("detail_share_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = "Share ${anime.displayTitle}",
                                        tint = Color.White
                                    )
                                }
                            }
                        }
                    }

                    // Audio Language Pills + Genres
                    if (anime.languages.isNotEmpty() || anime.genres.isNotEmpty()) {
                        item {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(anime.languages) { lang ->
                                    Surface(
                                        color = CrimsonPrimary.copy(alpha = 0.22f),
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text(
                                            text = lang,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFFFB5BE),
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                                items(anime.genres) { genre ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(999.dp)
                                    ) {
                                        Text(
                                            text = genre,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Synopsis
                    val synopsis = SafeUrl.stripHtml(anime.synopsis)
                    if (synopsis.isNotBlank()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                    .clickable { expandSynopsis = !expandSynopsis }
                            ) {
                                Text(
                                    text = synopsis,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = if (expandSynopsis) Int.MAX_VALUE else 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (expandSynopsis) "Show less" else "Read more",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = CrimsonPrimary,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }
                        }
                    }

                    // Banner Ad slot
                    item {
                        BannerAdSlot(
                            placement = "DETAIL",
                            ads = ads,
                            settings = settings,
                            onImpression = onAdImpression,
                            onClick = onAdClick
                        )
                    }

                    // Episodes header + search + sort
                    item {
                        SectionHeader(
                            title = "Episodes",
                            subtitle = "${currentEpisodes.size} released episodes"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = episodeQuery,
                                onValueChange = { episodeQuery = it },
                                placeholder = { Text("Jump to ep # or title…") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (episodeQuery.isNotEmpty()) {
                                        IconButton(onClick = { episodeQuery = "" }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Clear episode search")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = CrimsonPrimary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surface
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("detail_episode_search_input")
                            )
                            FilterChip(
                                selected = sortDescending,
                                onClick = { sortDescending = !sortDescending },
                                leadingIcon = { Icon(Icons.Rounded.SwapVert, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text(if (sortDescending) "N→1" else "1→N") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CrimsonPrimary,
                                    selectedLabelColor = Color.White,
                                    selectedLeadingIconColor = Color.White
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("detail_episode_sort_chip")
                            )
                        }
                    }

                    when (episodesState) {
                        is UiState.Loading -> {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(28.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = CrimsonPrimary, modifier = Modifier.size(28.dp))
                                }
                            }
                        }
                        is UiState.Error -> {
                            item {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(episodesState.message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    OutlinedButton(onClick = onRetry) {
                                        Text("Retry", color = Color.White)
                                    }
                                }
                            }
                        }
                        is UiState.Success -> {
                            items(displayedEpisodes, key = { "ep_${it.number}" }) { ep ->
                                val thumb = thumbnails[ep.number] ?: ep.thumbnail ?: anime.cover ?: anime.poster
                                val dl = downloadsByEpisode[ep.number]
                                val isDownloading = dl?.status == "DOWNLOADING"
                                val isOfflineReady = dl?.status == "COMPLETED" && dl.localFilePath.isNotBlank() && File(dl.localFilePath).exists()
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 5.dp)
                                        .clickable { onPlayEpisode(detail, ep, AudioMode.HINDI, 1) }
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .width(104.dp)
                                                    .height(62.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                            ) {
                                                AsyncImage(
                                                    model = thumb,
                                                    contentDescription = ep.title,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .background(Color.Black.copy(alpha = 0.28f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(22.dp))
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = "EP ${ep.number}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = CrimsonPrimary,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    val watchPct = watchedEpisodes[ep.number]
                                                    if (watchPct != null && watchPct >= 90) {
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text("WATCHED", style = MaterialTheme.typography.labelSmall, color = EmeraldLive, fontWeight = FontWeight.Bold)
                                                    } else if (watchPct != null && watchPct > 0) {
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text("${watchPct}%", style = MaterialTheme.typography.labelSmall, color = ArcViolet, fontWeight = FontWeight.Bold)
                                                    }
                                                    if (isOfflineReady) {
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text("OFFLINE", style = MaterialTheme.typography.labelSmall, color = EmeraldLive, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                                Text(
                                                    text = ep.title,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = Color.White,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (isOfflineReady && dl != null) {
                                                IconButton(
                                                    onClick = { onPlayOfflineEpisode(dl) },
                                                    modifier = Modifier.testTag("detail_offline_ep_${ep.number}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.OfflinePin,
                                                        contentDescription = "Play offline Episode ${ep.number}",
                                                        tint = EmeraldLive
                                                    )
                                                }
                                            }
                                        }
                                        if (isDownloading && dl != null) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                LinearProgressIndicator(
                                                    progress = { (dl.progressPercent / 100f).coerceIn(0f, 1f) },
                                                    color = CrimsonPrimary,
                                                    trackColor = Color.White.copy(alpha = 0.14f),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(4.dp)
                                                        .clip(RoundedCornerShape(999.dp))
                                                )
                                                Text(
                                                    text = "${dl.progressPercent}%",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = CrimsonPrimary,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Recommendations
                    if (detail.recommendations.isNotEmpty()) {
                        item {
                            SectionHeader(title = "More Like This")
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(detail.recommendations, key = { it.animeId ?: it.title.hashCode() }) { rec ->
                                    val recId = rec.animeId ?: return@items
                                    Column(
                                        modifier = Modifier
                                            .width(124.dp)
                                            .clickable { onOpenAnime(recId, rec.slug) }
                                    ) {
                                        AsyncImage(
                                            model = rec.image,
                                            contentDescription = rec.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(174.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                        )
                                        Spacer(modifier = Modifier.height(5.dp))
                                        Text(
                                            text = rec.title.orEmpty(),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars))
                    }
                }
            }
        }

        // Back button overlay
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(8.dp)
                .testTag("detail_back_button")
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
        }
    }
}

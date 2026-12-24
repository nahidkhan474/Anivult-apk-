package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.core.SafeUrl
import com.example.core.UiState
import com.example.data.api.ApiClient
import com.example.data.api.EpisodeItem
import com.example.data.api.SeasonEntry
import com.example.data.api.WatchCandidate
import com.example.data.api.WatchResponse
import com.example.data.api.originFromReferer
import com.example.data.local.DownloadEntryEntity
import com.example.data.remote.AdConfig
import com.example.data.remote.AppSettings
import com.example.ui.components.BannerAdSlot
import com.example.ui.components.EmbedCinemaPlayer
import com.example.ui.theme.ArcViolet
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.ObsidianBg
import kotlinx.coroutines.delay
import java.io.File

private enum class AspectMode(val label: String, val resizeMode: Int) {
    FIT("FIT", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    CROP("CROP", AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
    FILL("STRETCH", AspectRatioFrameLayout.RESIZE_MODE_FILL)
}

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(
    animeTitle: String,
    currentEpisode: Int,
    currentSeason: Int,
    seasons: List<SeasonEntry>,
    seasonEpisodes: List<EpisodeItem>,
    isLoadingSeasonEpisodes: Boolean,
    isMovie: Boolean,
    streamState: UiState<WatchResponse>,
    activeCandidateIndex: Int,
    sniffedStream: WatchCandidate?,
    forceNativePlayer: Boolean,
    retryNonce: Int,
    selectedQuality: String,
    playbackSpeed: Float,
    autoPlayNext: Boolean,
    isOfflineMode: Boolean,
    offlineFilePath: String?,
    currentEpisodeDownload: DownloadEntryEntity?,
    downloadMessage: String?,
    ads: List<AdConfig>,
    settings: AppSettings,
    consumeResumeMs: () -> Long,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPlaybackError: (Long) -> Boolean,
    onSwitchSeason: (Int) -> Unit,
    onSwitchEpisode: (Int, String?) -> Unit,
    onSniffedStream: (String, Boolean, String?) -> Unit,
    onToggleNativeVsEmbed: () -> Unit,
    onSelectQuality: (String) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onToggleAutoPlayNext: () -> Unit,
    onSaveProgress: (Long, Long) -> Unit,
    onDirectDownload: () -> Unit,
    onPlayOfflineDownload: (DownloadEntryEntity) -> Unit,
    onDismissDownloadMsg: () -> Unit,
    onAdImpression: (String) -> Unit,
    onAdClick: (String) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val clipboard = LocalClipboardManager.current

    var isFullscreen by remember { mutableStateOf(false) }
    var aspectMode by remember { mutableStateOf(AspectMode.FIT) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showDownloadSheet by remember { mutableStateOf(false) }
    var copiedUrlFlag by remember { mutableStateOf(false) }
    var playerErrorText by remember { mutableStateOf<String?>(null) }

    DisposableEffect(isFullscreen) {
        activity?.requestedOrientation = if (isFullscreen) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        if (isFullscreen) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        }
        onDispose {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        }
    }

    BackHandler(enabled = isFullscreen) {
        isFullscreen = false
    }

    LaunchedEffect(copiedUrlFlag) {
        if (copiedUrlFlag) {
            delay(2000L)
            copiedUrlFlag = false
        }
    }

    // Decide whether active playback uses Native ExoPlayer (offline / direct stream) OR clean 16:9 iframe
    val watchData = (streamState as? UiState.Success)?.data
    val activeCandidate = watchData?.candidateEntries()?.getOrNull(activeCandidateIndex)
    val shouldUseNativePlayer = isOfflineMode ||
        (activeCandidate != null && !activeCandidate.isEmbed) ||
        (forceNativePlayer && sniffedStream != null)

    val nativeStreamUrl: String? = when {
        isOfflineMode && !offlineFilePath.isNullOrBlank() && File(offlineFilePath).exists() ->
            Uri.fromFile(File(offlineFilePath)).toString()
        forceNativePlayer && sniffedStream != null -> sniffedStream.url
        activeCandidate != null && !activeCandidate.isEmbed -> activeCandidate.url
        else -> null
    }
    val nativeIsMp4 = when {
        isOfflineMode -> offlineFilePath?.endsWith(".mp4", ignoreCase = true) == true
        forceNativePlayer && sniffedStream != null -> sniffedStream.isMp4
        activeCandidate != null -> activeCandidate.isMp4
        else -> false
    }
    val nativeReferer = when {
        forceNativePlayer && sniffedStream != null -> if (sniffedStream.noReferrer) null else sniffedStream.referer
        activeCandidate?.noReferrer == true -> null
        else -> activeCandidate?.referer ?: watchData?.referer
    }

    val currentEpIdx = seasonEpisodes.indexOfFirst { it.number == currentEpisode }
    val prevEpisode = if (currentEpIdx > 0) seasonEpisodes[currentEpIdx - 1] else null
    val nextEpisode = if (currentEpIdx in 0 until seasonEpisodes.lastIndex) seasonEpisodes[currentEpIdx + 1] else null

    val exoPlayer = remember(context) {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 60_000, 1_500, 3_000)
            .build()
        ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .build().apply {
                playWhenReady = true
            }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    playerErrorText = null
                    val resumeTarget = consumeResumeMs()
                    if (resumeTarget > 2000L && exoPlayer.currentPosition < 2000L) {
                        exoPlayer.seekTo(resumeTarget)
                    }
                }
                if (playbackState == Player.STATE_ENDED && autoPlayNext && nextEpisode != null) {
                    onSwitchEpisode(nextEpisode.number, nextEpisode.watchSlug)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val handled = onPlaybackError(exoPlayer.currentPosition)
                if (!handled) {
                    playerErrorText = "Episode not available in Hindi yet"
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            onSaveProgress(exoPlayer.currentPosition, exoPlayer.duration)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(playbackSpeed) {
        exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
    }

    LaunchedEffect(selectedQuality) {
        val maxHeight = when (selectedQuality) {
            "1080p" -> 1080
            "720p" -> 720
            "480p" -> 480
            "360p" -> 360
            else -> Int.MAX_VALUE
        }
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .setMaxVideoSize(Int.MAX_VALUE, maxHeight)
            .build()
    }

    LaunchedEffect(shouldUseNativePlayer, nativeStreamUrl, retryNonce) {
        if (!shouldUseNativePlayer || nativeStreamUrl.isNullOrBlank()) {
            exoPlayer.pause()
            return@LaunchedEffect
        }
        playerErrorText = null
        val mediaItem = MediaItem.Builder()
            .setUri(nativeStreamUrl)
            .apply {
                when {
                    isOfflineMode && nativeStreamUrl.endsWith(".mp4", true) -> setMimeType(MimeTypes.VIDEO_MP4)
                    isOfflineMode && nativeStreamUrl.endsWith(".m3u8", true) -> setMimeType(MimeTypes.APPLICATION_M3U8)
                    nativeIsMp4 -> setMimeType(MimeTypes.VIDEO_MP4)
                    nativeStreamUrl.contains(".m3u8", true) -> setMimeType(MimeTypes.APPLICATION_M3U8)
                }
            }
            .build()

        val sourceFactory = if (isOfflineMode) {
            DefaultMediaSourceFactory(DefaultDataSource.Factory(context))
        } else {
            val httpFactory = DefaultHttpDataSource.Factory()
                .setUserAgent(ApiClient.BROWSER_USER_AGENT)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(25_000)
                .apply {
                    nativeReferer?.takeIf { it.startsWith("https://") }?.let { ref ->
                        val headers = buildMap {
                            put("Referer", ref)
                            originFromReferer(ref)?.let { put("Origin", it) }
                        }
                        setDefaultRequestProperties(headers)
                    }
                }
            DefaultMediaSourceFactory(httpFactory)
        }
        exoPlayer.setMediaSource(sourceFactory.createMediaSource(mediaItem))
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    LaunchedEffect(shouldUseNativePlayer, exoPlayer) {
        var tick = 0
        while (true) {
            delay(500L)
            if (shouldUseNativePlayer) {
                tick++
                if (tick % 20 == 0 && exoPlayer.isPlaying) {
                    onSaveProgress(exoPlayer.currentPosition.coerceAtLeast(0L), exoPlayer.duration.coerceAtLeast(0L))
                }
            }
        }
    }

    val isDownloading = currentEpisodeDownload?.status == "DOWNLOADING"
    val isOfflineReady = currentEpisodeDownload?.status == "COMPLETED" &&
        currentEpisodeDownload.localFilePath.isNotBlank() &&
        File(currentEpisodeDownload.localFilePath).exists()

    val directBest = remember(sniffedStream, watchData) {
        sniffedStream ?: watchData?.bestDownloadCandidate()?.takeIf { !it.isEmbed }
    }
    val embedUrl = activeCandidate?.url ?: watchData?.embedUrl ?: watchData?.streamUrl
    val downloadOpenUrl = directBest?.url ?: embedUrl

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // Compact header bar ABOVE the 16:9 viewport (hidden in fullscreen)
        // Keeps 100% of video iframe touch area completely unobstructed!
        if (!isFullscreen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("player_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = animeTitle,
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isMovie) {
                            if (isOfflineMode) "Movie · Offline" else "Movie · Hindi Dub"
                        } else {
                            "Season $currentSeason · Episode $currentEpisode${if (isOfflineMode) " · Offline" else ""}"
                        },
                        color = if (isOfflineMode) EmeraldLive else Color.White.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                }
                IconButton(
                    onClick = {
                        val shareLabel = if (isMovie) {
                            "Watch $animeTitle in Hindi Dub on AniVault!"
                        } else {
                            "Watch $animeTitle · Season $currentSeason Episode $currentEpisode in Hindi Dub on AniVault!"
                        }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareLabel)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share Episode"))
                    },
                    modifier = Modifier.testTag("player_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share episode",
                        tint = Color.White
                    )
                }
                IconButton(
                    onClick = { isFullscreen = true },
                    modifier = Modifier.testTag("player_fullscreen_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Fullscreen,
                        contentDescription = "Fullscreen",
                        tint = Color.White
                    )
                }
            }
        }

        // Clean, unobstructed 16:9 Video Viewport (zero floating overlays over iframe!)
        Box(
            modifier = Modifier
                .then(
                    if (isFullscreen) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                    }
                )
                .background(Color.Black)
        ) {
            when {
                streamState is UiState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = CrimsonPrimary, strokeWidth = 3.dp)
                    }
                }

                streamState is UiState.Error -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "Episode not available in Hindi yet",
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onRetry,
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("player_retry_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retry", color = Color.White)
                        }
                    }
                }

                shouldUseNativePlayer -> {
                    // Clean native ExoPlayer with built-in auto-hiding controls (no overlapping custom icons)
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = true
                                controllerShowTimeoutMs = 3000
                                player = exoPlayer
                                resizeMode = aspectMode.resizeMode
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                        },
                        update = { pv ->
                            pv.player = exoPlayer
                            pv.resizeMode = aspectMode.resizeMode
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    if (isFullscreen) {
                        IconButton(
                            onClick = { isFullscreen = false },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FullscreenExit,
                                contentDescription = "Exit Fullscreen",
                                tint = Color.White
                            )
                        }
                    }
                }

                else -> {
                    // Pure responsive 16:9 iframe with native player controls completely unobstructed
                    val embedReferer = activeCandidate?.referer ?: watchData?.referer
                    val embedNoReferrer = activeCandidate?.noReferrer ?: true
                    if (!embedUrl.isNullOrBlank()) {
                        EmbedCinemaPlayer(
                            url = embedUrl,
                            referer = embedReferer,
                            noReferrer = embedNoReferrer,
                            onSniffedStream = onSniffedStream,
                            onCustomViewChanged = { isFull -> isFullscreen = isFull },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Episode not available in Hindi yet", color = Color.White)
                        }
                    }
                }
            }
        }

        // Scrollable controls panel cleanly BELOW the video player (hidden in fullscreen)
        if (!isFullscreen) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Title + Red Download Button
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = animeTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isMovie) {
                                    "Hindi Dub"
                                } else {
                                    "Season $currentSeason · Episode $currentEpisode · Hindi Dub"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isOfflineReady && currentEpisodeDownload != null) {
                            Button(
                                onClick = { onPlayOfflineDownload(currentEpisodeDownload) },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldLive),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("player_offline_button")
                            ) {
                                Icon(Icons.Rounded.OfflinePin, null, tint = Color.Black, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Offline", color = Color.Black)
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (directBest?.isMp4 == true && !isDownloading) {
                                        onDirectDownload()
                                    } else {
                                        showDownloadSheet = true
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("player_download_button")
                            ) {
                                Icon(Icons.Rounded.Download, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isDownloading) "${currentEpisodeDownload?.progressPercent ?: 0}%" else "Download",
                                    color = Color.White
                                )
                            }
                        }
                    }
                }

                // 2. Download progress / status messages
                if (!downloadMessage.isNullOrBlank()) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onDismissDownloadMsg)
                        ) {
                            Text(
                                text = downloadMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }

                if (isDownloading && currentEpisodeDownload != null) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Downloading S${currentSeason}·EP$currentEpisode… ${currentEpisodeDownload.progressPercent}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = CrimsonPrimary
                            )
                            LinearProgressIndicator(
                                progress = { (currentEpisodeDownload.progressPercent / 100f).coerceIn(0f, 1f) },
                                color = CrimsonPrimary,
                                trackColor = Color.White.copy(0.15f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(999.dp))
                            )
                        }
                    }
                }

                // 3. Prev / Speed / Next Row
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { prevEpisode?.let { onSwitchEpisode(it.number, it.watchSlug) } },
                            enabled = prevEpisode != null,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("player_prev_button")
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Prev")
                        }
                        OutlinedButton(
                            onClick = { showSettingsSheet = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("player_options_button")
                        ) {
                            Icon(Icons.Rounded.Speed, null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("${playbackSpeed}x")
                        }
                        Button(
                            onClick = { nextEpisode?.let { onSwitchEpisode(it.number, it.watchSlug) } },
                            enabled = nextEpisode != null,
                            colors = ButtonDefaults.buttonColors(containerColor = ArcViolet),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("player_next_button")
                        ) {
                            Text("Next", color = Color.White)
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(Icons.Rounded.SkipNext, null, tint = Color.White)
                        }
                    }
                }

                // 4. Audio Tip
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.GraphicEq, null, tint = CrimsonPrimary, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Use the player's built-in audio selector to pick Hindi if multiple languages appear.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // 5. Complete Horizontal Season Selector (ABOVE the Episodes section)
                if (!isMovie && seasons.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Seasons",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.testTag("player_season_selector")
                            ) {
                                items(seasons, key = { it.seasonNumber }) { seasonItem ->
                                    val selected = seasonItem.seasonNumber == currentSeason
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSwitchSeason(seasonItem.seasonNumber) },
                                        label = {
                                            Text(
                                                text = seasonItem.label,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ArcViolet,
                                            selectedLabelColor = Color.White
                                        ),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("season_chip_${seasonItem.seasonNumber}")
                                    )
                                }
                            }
                        }
                    }
                }

                // 6. Episodes List for the selected Season only
                if (!isMovie) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Episodes",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (isLoadingSeasonEpisodes) {
                                    CircularProgressIndicator(
                                        color = CrimsonPrimary,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(14.dp)
                                    )
                                } else {
                                    Text(
                                        text = "(Season $currentSeason · ${seasonEpisodes.size})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.55f)
                                    )
                                }
                            }
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.testTag("player_episode_selector")
                            ) {
                                items(seasonEpisodes, key = { "${it.season}_${it.number}" }) { ep ->
                                    val selected = ep.number == currentEpisode
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSwitchEpisode(ep.number, ep.watchSlug) },
                                        label = {
                                            Text(
                                                text = "EP ${ep.number}",
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = CrimsonPrimary,
                                            selectedLabelColor = Color.White
                                        ),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("episode_chip_${ep.number}")
                                    )
                                }
                            }
                        }
                    }
                }

                // 7. Banner Ad below player
                item {
                    BannerAdSlot(
                        placement = "PLAYER_BELOW",
                        ads = ads,
                        settings = settings,
                        onImpression = onAdImpression,
                        onClick = onAdClick
                    )
                }

                if (!playerErrorText.isNullOrBlank()) {
                    item {
                        Text(
                            text = playerErrorText!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }

    // Download Helper Modal (Direct download + Open in Browser + Copy Link + HLS helper)
    if (showDownloadSheet) {
        ModalBottomSheet(
            onDismissRequest = { showDownloadSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isMovie) "Download Movie" else "Download S${currentSeason}·EP${currentEpisode}",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )

                if (directBest != null) {
                    val isHls = !directBest.isMp4 && directBest.url.contains(".m3u8", ignoreCase = true)
                    Surface(
                        color = EmeraldLive.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (isHls) "HLS Stream Ready (.m3u8)" else "Direct Video Ready (.mp4)",
                                color = EmeraldLive,
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = directBest.url.take(96) + if (directBest.url.length > 96) "…" else "",
                                color = Color.White.copy(0.75f),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    Button(
                        onClick = {
                            onDirectDownload()
                            showDownloadSheet = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("download_save_offline_button")
                    ) {
                        Icon(Icons.Rounded.Download, null, tint = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save Offline in App", color = Color.White)
                    }
                }

                if (!downloadOpenUrl.isNullOrBlank()) {
                    val btnLabel = if (directBest != null) "Open Stream in Browser" else "Open Download Link in Browser"
                    if (directBest == null) {
                        Button(
                            onClick = {
                                SafeUrl.openExternalHttps(context, downloadOpenUrl)
                                showDownloadSheet = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("download_open_browser_button")
                        ) {
                            Icon(Icons.Rounded.OpenInNew, null, tint = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(btnLabel, color = Color.White)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                SafeUrl.openExternalHttps(context, downloadOpenUrl)
                                showDownloadSheet = false
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("download_open_browser_button")
                        ) {
                            Icon(Icons.Rounded.OpenInNew, null, tint = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(btnLabel, color = Color.White)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(downloadOpenUrl))
                            copiedUrlFlag = true
                            Toast.makeText(context, "Stream link copied!", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("download_copy_link_button")
                    ) {
                        Icon(
                            imageVector = if (copiedUrlFlag) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            tint = if (copiedUrlFlag) EmeraldLive else Color.White
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (copiedUrlFlag) "Copied Stream Link" else "Copy Stream Link",
                            color = if (copiedUrlFlag) EmeraldLive else Color.White
                        )
                    }

                    // Built-in HLS / Stream Download Helper
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = ArcViolet,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (directBest?.isMp4 == false || directBest == null) {
                                    "HLS Download Helper: Press Play briefly inside the video player so the stream link is detected, or copy/open the link above in your browser or a download manager (1DM / ADM) to save the full episode."
                                } else {
                                    "Direct video detected! Tap Save Offline in App to watch anytime without internet, or open the link in your browser to save it to device storage."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Play the episode first so the stream link can be prepared for download.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Playback Options Bottom Sheet
    if (showSettingsSheet) {
        val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
        val qualities = listOf("Auto", "1080p", "720p", "480p", "360p")
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Playback Options", style = MaterialTheme.typography.titleLarge, color = Color.White)

                Text("Playback Speed", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(speeds) { sp ->
                        FilterChip(
                            selected = playbackSpeed == sp,
                            onClick = { onSelectSpeed(sp) },
                            label = { Text("${sp}x") },
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }

                if (shouldUseNativePlayer) {
                    Text("Aspect Ratio", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AspectMode.entries.forEach { m ->
                            FilterChip(
                                selected = aspectMode == m,
                                onClick = { aspectMode = m },
                                label = { Text(m.label) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }

                    Text("Video Quality Cap", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(qualities) { q ->
                            FilterChip(
                                selected = selectedQuality == q,
                                onClick = { onSelectQuality(q) },
                                label = { Text(q) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-Play Next Episode", color = Color.White)
                    Switch(checked = autoPlayNext, onCheckedChange = { onToggleAutoPlayNext() })
                }

                if (sniffedStream != null) {
                    Button(
                        onClick = {
                            onToggleNativeVsEmbed()
                            showSettingsSheet = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ArcViolet),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(
                            text = if (forceNativePlayer) "Use Standard Player" else "Use Direct Player",
                            color = Color.White
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.DownloadEntryEntity
import com.example.ui.theme.ArcViolet
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.ObsidianBg
import java.io.File

@Composable
fun DownloadsScreen(
    downloads: List<DownloadEntryEntity>,
    isGuest: Boolean,
    isAdmin: Boolean,
    downloadsEnabled: Boolean,
    onPlayOffline: (DownloadEntryEntity) -> Unit,
    onRetryDownload: (DownloadEntryEntity) -> Unit,
    onDeleteDownload: (DownloadEntryEntity) -> Unit,
    onOpenAnime: (Int) -> Unit,
    onOpenSignIn: () -> Unit,
    onOpenAdminSettings: () -> Unit
) {
    val activeDownloads = downloads.filter { it.status == "DOWNLOADING" }
    val completedDownloads = downloads.filter {
        it.status == "COMPLETED" && it.localFilePath.isNotBlank() && File(it.localFilePath).exists()
    }
    val failedDownloads = downloads.filter { it.status == "FAILED" }
    val totalMb = completedDownloads.sumOf { it.fileSizeBytes } / (1024.0 * 1024.0)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Downloads",
                    style = MaterialTheme.typography.displayMedium,
                    color = Color.White
                )
                Text(
                    text = if (completedDownloads.isEmpty() && activeDownloads.isEmpty()) {
                        "Watch saved episodes offline anytime"
                    } else {
                        "${completedDownloads.size} saved · ${String.format("%.1f MB", totalMb)} used" +
                            if (activeDownloads.isNotEmpty()) " · ${activeDownloads.size} active" else ""
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isAdmin && !downloadsEnabled) {
                Surface(
                    color = ArcViolet.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.clickable(onClick = onOpenAdminSettings)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.AdminPanelSettings, null, tint = Color(0xFFCBBFFF), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Enable", style = MaterialTheme.typography.labelSmall, color = Color.White)
                    }
                }
            }
        }

        if (isGuest && downloads.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Licensed Offline Access", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Sign in with Google to check authorized download titles. Saved offline episodes remain playable without internet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onOpenSignIn,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Sign in with Google", color = Color.White)
                    }
                }
            }
        }

        if (downloads.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.DownloadDone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text("No downloads yet", style = MaterialTheme.typography.titleLarge, color = Color.White)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isAdmin) {
                            "Enable downloads and add authorized MAL IDs in Admin Console → Settings, then tap the download icon on any episode."
                        } else {
                            "Tap the download icon on any authorized anime episode to save it for offline viewing."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (isAdmin) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = onOpenAdminSettings,
                            colors = ButtonDefaults.buttonColors(containerColor = ArcViolet),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Rounded.AdminPanelSettings, null, tint = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Configure in Admin", color = Color.White)
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.testTag("downloads_list")
            ) {
                if (activeDownloads.isNotEmpty()) {
                    item {
                        Text(
                            text = "Downloading Now (${activeDownloads.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = CrimsonPrimary,
                            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                        )
                    }
                    items(activeDownloads, key = { "act_${it.key}" }) { dl ->
                        DownloadRowCard(
                            dl = dl,
                            fileReady = false,
                            onPlay = {},
                            onRetry = {},
                            onDelete = { onDeleteDownload(dl) },
                            onOpenAnime = { onOpenAnime(dl.malId) }
                        )
                    }
                }

                if (completedDownloads.isNotEmpty()) {
                    item {
                        Text(
                            text = "Ready Offline (${completedDownloads.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = EmeraldLive,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                        )
                    }
                    items(completedDownloads, key = { "done_${it.key}" }) { dl ->
                        DownloadRowCard(
                            dl = dl,
                            fileReady = true,
                            onPlay = { onPlayOffline(dl) },
                            onRetry = {},
                            onDelete = { onDeleteDownload(dl) },
                            onOpenAnime = { onOpenAnime(dl.malId) }
                        )
                    }
                }

                if (failedDownloads.isNotEmpty()) {
                    item {
                        Text(
                            text = "Failed (${failedDownloads.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                        )
                    }
                    items(failedDownloads, key = { "fail_${it.key}" }) { dl ->
                        DownloadRowCard(
                            dl = dl,
                            fileReady = false,
                            onPlay = {},
                            onRetry = { onRetryDownload(dl) },
                            onDelete = { onDeleteDownload(dl) },
                            onOpenAnime = { onOpenAnime(dl.malId) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadRowCard(
    dl: DownloadEntryEntity,
    fileReady: Boolean,
    onPlay: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    onOpenAnime: () -> Unit
) {
    val sizeMb = if (dl.fileSizeBytes > 0L) String.format("%.1f MB", dl.fileSizeBytes / (1024.0 * 1024.0)) else "—"
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { if (fileReady) onPlay() else onOpenAnime() }
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = dl.coverImage,
                contentDescription = dl.animeTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(62.dp)
                    .height(88.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = dl.animeTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "EP ${dl.episodeNumber} · ${dl.audioType.uppercase()} · $sizeMb",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))
                when (dl.status) {
                    "DOWNLOADING" -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Downloading, null, tint = CrimsonPrimary, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Downloading ${dl.progressPercent}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = CrimsonPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.height(5.dp))
                        LinearProgressIndicator(
                            progress = { (dl.progressPercent / 100f).coerceIn(0f, 1f) },
                            color = CrimsonPrimary,
                            trackColor = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                    }
                    "COMPLETED" -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(color = EmeraldLive.copy(alpha = 0.18f), shape = RoundedCornerShape(6.dp)) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.OfflinePin, null, tint = EmeraldLive, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("READY", style = MaterialTheme.typography.labelSmall, color = EmeraldLive, fontWeight = FontWeight.Bold)
                                }
                            }
                            if (fileReady) {
                                Button(
                                    onClick = onPlay,
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text("Play", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                }
                            }
                        }
                    }
                    else -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, null, tint = CrimsonPrimary, modifier = Modifier.size(15.dp))
                            Text("Failed", style = MaterialTheme.typography.labelSmall, color = CrimsonPrimary)
                            OutlinedButton(
                                onClick = onRetry,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(14.dp), tint = Color.White)
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("Retry", style = MaterialTheme.typography.labelSmall, color = Color.White)
                            }
                        }
                    }
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete download", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

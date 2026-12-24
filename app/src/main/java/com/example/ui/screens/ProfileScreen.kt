package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.api.AudioMode
import com.example.data.api.HealthResponse
import com.example.data.remote.UserProfile
import com.example.ui.theme.ArcViolet
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.ObsidianBg

@Composable
fun ProfileScreen(
    profile: UserProfile?,
    isGuest: Boolean,
    fallbackName: String,
    fallbackEmail: String,
    fallbackPhoto: String?,
    health: HealthResponse?,
    preferredAudioMode: AudioMode,
    autoFallbackHindi: Boolean,
    isAdmin: Boolean,
    unreadNotifications: Int,
    onOpenNotifications: () -> Unit,
    onUpdateAudioMode: (AudioMode) -> Unit,
    onToggleAutoFallbackHindi: (Boolean) -> Unit,
    onUpdateQuality: (String) -> Unit,
    onUpdateSubtitle: (String) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onToggleAutoPlay: (Boolean) -> Unit,
    onToggleSkipIntro: (Boolean) -> Unit,
    onOpenAdminConsole: () -> Unit,
    onAdminUnlockHint: (String) -> Unit,
    onClearCache: () -> Unit,
    onOpenSignIn: () -> Unit,
    onSignOut: () -> Unit
) {
    var versionTapCount by remember { mutableIntStateOf(0) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        onToggleNotifications(granted)
    }

    val qualities = listOf("Auto", "1080p", "720p", "480p", "360p")
    val subLangs = listOf("English", "Spanish", "French", "Arabic", "Off")

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Account",
                style = MaterialTheme.typography.displayMedium,
                color = Color.White
            )
        }

        // Profile Header Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val avatar = if (isGuest) null else (profile?.photoUrl ?: fallbackPhoto)
                        if (!avatar.isNullOrBlank()) {
                            AsyncImage(
                                model = avatar,
                                contentDescription = "Profile photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(CircleShape)
                                    .background((if (isGuest) ArcViolet else CrimsonPrimary).copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = if (isGuest) Color(0xFFCBBFFF) else CrimsonPrimary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isGuest) "Guest Viewer" else (profile?.displayName?.ifBlank { fallbackName } ?: fallbackName),
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isGuest) "Sign in to sync list, history & Admin Console" else (profile?.email?.ifBlank { fallbackEmail } ?: fallbackEmail),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                color = (if (isAdmin) ArcViolet else if (isGuest) Color.White else EmeraldLive).copy(alpha = 0.18f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = when {
                                        isAdmin -> "VERIFIED ADMIN"
                                        isGuest -> "GUEST MODE"
                                        else -> "CLOUD SYNCED"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        isAdmin -> Color(0xFFCBBFFF)
                                        isGuest -> Color.White.copy(alpha = 0.8f)
                                        else -> EmeraldLive
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                    if (isGuest) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = onOpenSignIn,
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("profile_sign_in_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Login, null, tint = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sign in with Google", color = Color.White)
                        }
                    }
                }
            }
        }

        // Direct Admin Console button ONLY when verified admin
        if (isAdmin) {
            item {
                Surface(
                    color = ArcViolet.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenAdminConsole)
                        .testTag("open_admin_console_button")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.AdminPanelSettings,
                            contentDescription = null,
                            tint = Color(0xFFCBBFFF),
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Admin Console", style = MaterialTheme.typography.titleMedium, color = Color.White)
                            Text(
                                "Manage banner/popup ads, links, users & remote settings",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                    }
                }
            }
        }

        // Playback Preferences Card
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Playback Preferences", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.GraphicEq, null, tint = CrimsonPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Default Audio", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                        items(AudioMode.entries) { mode ->
                            FilterChip(
                                selected = preferredAudioMode == mode,
                                onClick = { onUpdateAudioMode(mode) },
                                label = { Text(mode.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = CrimsonPrimary,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.HighQuality, null, tint = CrimsonPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Default Video Quality", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                        items(qualities) { q ->
                            FilterChip(
                                selected = (profile?.preferredQuality ?: "Auto") == q,
                                onClick = { onUpdateQuality(q) },
                                label = { Text(q) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Subtitles, null, tint = CrimsonPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Preferred Subtitle", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                        items(subLangs) { lang ->
                            FilterChip(
                                selected = (profile?.preferredSubtitleLang ?: "English") == lang,
                                onClick = { onUpdateSubtitle(lang) },
                                label = { Text(lang) }
                            )
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outlineVariant)

                    PrefSwitchRow(
                        icon = Icons.Rounded.SwapHoriz,
                        title = "Auto-switch if Hindi unavailable",
                        checked = autoFallbackHindi,
                        onCheckedChange = onToggleAutoFallbackHindi
                    )
                    PrefSwitchRow(
                        icon = Icons.Rounded.SkipNext,
                        title = "Auto-Play Next Episode",
                        checked = profile?.autoPlayNext ?: true,
                        onCheckedChange = onToggleAutoPlay
                    )
                    PrefSwitchRow(
                        icon = Icons.Rounded.CheckCircle,
                        title = "Show Skip Intro / Outro",
                        checked = profile?.skipIntroEnabled ?: true,
                        onCheckedChange = onToggleSkipIntro
                    )
                    PrefSwitchRow(
                        icon = Icons.Rounded.Notifications,
                        title = "Episode & Sync Notifications",
                        checked = profile?.notificationsEnabled ?: true,
                        onCheckedChange = { enable ->
                            if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onToggleNotifications(enable)
                            }
                        }
                    )
                }
            }
        }

        // Notifications Inbox Shortcut
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenNotifications)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Notifications, null, tint = CrimsonPrimary)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Notifications Inbox", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }
                    if (unreadNotifications > 0) {
                        Surface(color = CrimsonPrimary, shape = CircleShape) {
                            Text(
                                text = unreadNotifications.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }

        // Clear Stream & Image Cache
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onClearCache)
                    .testTag("profile_clear_cache_button")
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = ArcViolet)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Clear Cache", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text(
                            "Refresh streams & free temporary image cache",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // API Health + Hidden 7-tap Admin Gate
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        versionTapCount++
                        if (versionTapCount >= 7) {
                            versionTapCount = 0
                            if (isAdmin) {
                                onOpenAdminConsole()
                            } else {
                                onAdminUnlockHint("Admin access requires a verified administrator account.")
                            }
                        } else if (versionTapCount >= 4) {
                            onAdminUnlockHint("${7 - versionTapCount} taps remaining for Admin Console")
                        }
                    }
                    .testTag("app_version_card")
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.CloudDone,
                        null,
                        tint = if (health?.isOnline == true) EmeraldLive else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (health?.isOnline == true) "AniVault · ONLINE" else "AniVault · READY",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White
                        )
                        Text(
                            text = "Hindi Dub streaming · Auto-cache enabled",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (!isGuest) {
            item {
                OutlinedButton(
                    onClick = onSignOut,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF8898)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sign Out")
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        } else {
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun PrefSwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Text(title, style = MaterialTheme.typography.bodyMedium, color = Color.White)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = CrimsonPrimary)
        )
    }
}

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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.core.SafeUrl
import com.example.data.api.ApiClient
import com.example.data.api.HealthResponse
import com.example.data.remote.AdConfig
import com.example.data.remote.AppSettings
import com.example.data.remote.UserProfile
import com.example.ui.theme.AmberGold
import com.example.ui.theme.ArcViolet
import com.example.ui.theme.CrimsonPrimary
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.ObsidianBg

@Composable
fun AdminDashboardScreen(
    isAdmin: Boolean,
    ads: List<AdConfig>,
    users: List<UserProfile>,
    settings: AppSettings,
    health: HealthResponse?,
    initialTab: Int = 0,
    onStartListeners: () -> Unit,
    onStopListeners: () -> Unit,
    onBack: () -> Unit,
    onSaveAd: (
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
    ) -> Unit,
    onToggleAd: (String, Boolean) -> Unit,
    onDeleteAd: (String) -> Unit,
    onSaveSettings: (AppSettings, (Boolean, String) -> Unit) -> Unit,
    onTestApis: (String, String, String, (String) -> Unit) -> Unit,
    onClearCache: () -> Unit,
    onPublishAnnouncement: (String, String, String?, Int?, (Boolean, String) -> Unit) -> Unit,
    onToggleUserStatus: (String, Boolean) -> Unit,
    onShowToast: (String) -> Unit
) {
    if (!isAdmin) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg)
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Access Denied", style = MaterialTheme.typography.headlineLarge, color = CrimsonPrimary)
                Spacer(modifier = Modifier.height(8.dp))
                Text("Verified administrator credentials are required.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = onBack) { Text("Go Back") }
            }
        }
        return
    }

    DisposableEffect(Unit) {
        onStartListeners()
        onDispose { onStopListeners() }
    }

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    var editingAd by remember { mutableStateOf<AdConfig?>(null) }
    var showAdDialog by remember { mutableStateOf(false) }

    val tabs = listOf("Overview", "Ads (${ads.size})", "Settings", "Users (${users.size})")

    Scaffold(
        containerColor = ObsidianBg,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .windowInsetsPadding(WindowInsets.statusBars)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Admin Console", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                        Text(
                            "Live remote control · no app update needed",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFCBBFFF)
                        )
                    }
                }
                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = ArcViolet
                ) {
                    tabs.forEachIndexed { idx, label ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (selectedTab == 1) {
                FloatingActionButton(
                    onClick = {
                        editingAd = null
                        showAdDialog = true
                    },
                    containerColor = CrimsonPrimary,
                    contentColor = Color.White,
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .testTag("admin_add_ad_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add Advertisement")
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (selectedTab) {
                0 -> AdminOverviewTab(
                    ads = ads,
                    users = users,
                    settings = settings,
                    health = health,
                    onPublishAnnouncement = { title, msg, url, mal ->
                        onPublishAnnouncement(title, msg, url, mal) { _, feedback -> onShowToast(feedback) }
                    }
                )
                1 -> AdminAdsTab(
                    ads = ads,
                    onEdit = {
                        editingAd = it
                        showAdDialog = true
                    },
                    onToggle = onToggleAd,
                    onDelete = onDeleteAd
                )
                2 -> AdminSettingsTab(
                    settings = settings,
                    onSave = { updated ->
                        onSaveSettings(updated) { _, feedback -> onShowToast(feedback) }
                    },
                    onTestApis = onTestApis,
                    onClearCache = onClearCache
                )
                3 -> AdminUsersTab(
                    users = users,
                    onToggleSuspend = onToggleUserStatus
                )
            }
        }
    }

    if (showAdDialog) {
        AdEditorDialog(
            initial = editingAd,
            onDismiss = { showAdDialog = false },
            onSave = { title, adType, placement, imageUrl, targetUrl, cta, desc, active, priority ->
                onSaveAd(
                    editingAd?.id,
                    title,
                    adType,
                    placement,
                    imageUrl,
                    targetUrl,
                    cta,
                    desc,
                    active,
                    priority
                ) { ok, feedback ->
                    onShowToast(feedback)
                    if (ok) showAdDialog = false
                }
            }
        )
    }
}

@Composable
private fun AdminOverviewTab(
    ads: List<AdConfig>,
    users: List<UserProfile>,
    settings: AppSettings,
    health: HealthResponse?,
    onPublishAnnouncement: (String, String, String?, Int?) -> Unit
) {
    val totalImpressions = ads.sumOf { it.impressionCount }
    val totalClicks = ads.sumOf { it.clickCount }
    val ctr = if (totalImpressions > 0L) (totalClicks * 100.0) / totalImpressions else 0.0
    var annTitle by remember { mutableStateOf("") }
    var annMsg by remember { mutableStateOf("") }
    var annUrl by remember { mutableStateOf("") }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Active Ads", "${ads.count { it.active }} / ${ads.size}", ArcViolet, Modifier.weight(1f))
                StatCard("Users", users.size.toString(), EmeraldLive, Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Impressions", totalImpressions.toString(), AmberGold, Modifier.weight(1f))
                StatCard("Clicks / CTR", "$totalClicks (${String.format("%.1f", ctr)}%)", CrimsonPrimary, Modifier.weight(1f))
            }
        }
        item {
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Live System Status", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Streaming Service: ${if (health?.isOnline == true) "ONLINE" else "READY"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldLive
                    )
                    Text("Ads Master Switch: ${if (settings.adsEnabled) "ON" else "OFF"} · Banners: ${if (settings.bannerAdsEnabled) "ON" else "OFF"} · Popups: ${if (settings.popupAdsEnabled) "ON" else "OFF"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Maintenance Mode: ${if (settings.maintenanceMode) "ACTIVE" else "OFF"}", style = MaterialTheme.typography.bodySmall, color = if (settings.maintenanceMode) AmberGold else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Campaign, null, tint = ArcViolet)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Broadcast Announcement", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }
                    OutlinedTextField(
                        value = annTitle,
                        onValueChange = { annTitle = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = annMsg,
                        onValueChange = { annMsg = it },
                        label = { Text("Message") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = annUrl,
                        onValueChange = { annUrl = it },
                        label = { Text("Optional HTTPS Link") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (annTitle.isNotBlank() && annMsg.isNotBlank()) {
                                onPublishAnnouncement(annTitle, annMsg, annUrl.takeIf { it.isNotBlank() }, null)
                                annTitle = ""
                                annMsg = ""
                                annUrl = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ArcViolet),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Publish Broadcast", color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp), modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.headlineMedium, color = accent, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun AdminAdsTab(
    ads: List<AdConfig>,
    onEdit: (AdConfig) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit
) {
    if (ads.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text("No advertisements yet. Tap + to create your first banner or popup ad.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 90.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(ads, key = { it.id }) { ad ->
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(
                            model = ad.imageUrl,
                            contentDescription = ad.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(84.dp)
                                .height(54.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ad.title, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${ad.adType} · ${ad.placement} · P${ad.priority}", style = MaterialTheme.typography.labelSmall, color = ArcViolet)
                            Text("${ad.impressionCount} views · ${ad.clickCount} clicks", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = ad.active,
                            onCheckedChange = { onToggle(ad.id, it) },
                            colors = SwitchDefaults.colors(checkedTrackColor = EmeraldLive)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                        IconButton(onClick = { onEdit(ad) }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Edit ad", tint = Color.White)
                        }
                        IconButton(onClick = { onDelete(ad.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete ad", tint = CrimsonPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminSettingsTab(
    settings: AppSettings,
    onSave: (AppSettings) -> Unit,
    onTestApis: (String, String, String, (String) -> Unit) -> Unit,
    onClearCache: () -> Unit
) {
    var adsEnabled by remember(settings) { mutableStateOf(settings.adsEnabled) }
    var bannerEnabled by remember(settings) { mutableStateOf(settings.bannerAdsEnabled) }
    var popupEnabled by remember(settings) { mutableStateOf(settings.popupAdsEnabled) }
    var cooldown by remember(settings) { mutableStateOf(settings.popupCooldownMinutes.toString()) }
    var downloadsEnabled by remember(settings) { mutableStateOf(settings.downloadsEnabled) }
    var authorizedIdsText by remember(settings) { mutableStateOf(settings.authorizedDownloadMalIds.joinToString(",")) }
    var maintenanceMode by remember(settings) { mutableStateOf(settings.maintenanceMode) }
    var maintenanceMsg by remember(settings) { mutableStateOf(settings.maintenanceMessage) }
    var announcementActive by remember(settings) { mutableStateOf(settings.announcementActive) }
    var announcementText by remember(settings) { mutableStateOf(settings.announcementText) }
    var primaryApiUrl by remember(settings) { mutableStateOf(settings.primaryApiUrl.ifBlank { ApiClient.VERCEL_HINDI_API_URL }) }
    var backupApiUrl by remember(settings) { mutableStateOf(settings.backupApiUrl.ifBlank { ApiClient.PRIMARY_HINDI_API_URL }) }
    var apiBaseUrl by remember(settings) { mutableStateOf(settings.apiBaseUrl.ifBlank { ApiClient.DEFAULT_BASE_URL.trimEnd('/') }) }
    var minAppVersion by remember(settings) { mutableStateOf(settings.minAppVersion.ifBlank { "1.0" }) }
    var updateUrl by remember(settings) { mutableStateOf(settings.updateUrl) }
    var updateMessage by remember(settings) { mutableStateOf(settings.updateMessage) }
    var defaultAudio by remember(settings) { mutableStateOf(settings.defaultAudioType) }
    var isTestingApis by remember { mutableStateOf(false) }
    var apiTestReport by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Dynamic 3-Tier API Controls (Live Remote Control)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("API Endpoints (Live Control)", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    TextButton(
                        onClick = {
                            primaryApiUrl = ApiClient.VERCEL_HINDI_API_URL
                            backupApiUrl = ApiClient.PRIMARY_HINDI_API_URL
                            apiBaseUrl = ApiClient.DEFAULT_BASE_URL.trimEnd('/')
                            apiTestReport = null
                        }
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset APIs", modifier = Modifier.size(16.dp), tint = ArcViolet)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset", color = ArcViolet)
                    }
                }
                Text(
                    "Changes apply instantly to all users without updating the APK. Hidden from regular users.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = primaryApiUrl,
                    onValueChange = { primaryApiUrl = it },
                    label = { Text("Priority 1 API URL (Fast HTTPS)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_primary_api_input")
                )
                OutlinedTextField(
                    value = backupApiUrl,
                    onValueChange = { backupApiUrl = it },
                    label = { Text("Priority 2 Backup API URL (HTTPS)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_backup_api_input")
                )
                OutlinedTextField(
                    value = apiBaseUrl,
                    onValueChange = { apiBaseUrl = it },
                    label = { Text("Priority 3 Fallback API URL (HTTPS)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_fallback_api_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            isTestingApis = true
                            apiTestReport = null
                            onTestApis(primaryApiUrl, backupApiUrl, apiBaseUrl) { report ->
                                apiTestReport = report
                                isTestingApis = false
                            }
                        },
                        enabled = !isTestingApis,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("admin_test_apis_button")
                    ) {
                        if (isTestingApis) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = ArcViolet)
                        } else {
                            Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isTestingApis) "Testing..." else "Test All APIs")
                    }
                    OutlinedButton(
                        onClick = onClearCache,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("admin_clear_cache_button")
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Clear Cache")
                    }
                }
                if (apiTestReport != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = apiTestReport.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = EmeraldLive,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }

        // App Update Control
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.SystemUpdate, contentDescription = null, tint = AmberGold)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("App Update Control", style = MaterialTheme.typography.titleMedium, color = Color.White)
                }
                OutlinedTextField(
                    value = minAppVersion,
                    onValueChange = { minAppVersion = it },
                    label = { Text("Latest / Min Version (e.g. 1.1)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = updateUrl,
                    onValueChange = { updateUrl = it },
                    label = { Text("Update APK / Download URL (HTTPS)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = updateMessage,
                    onValueChange = { updateMessage = it },
                    label = { Text("What's New Message") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Text("Remote Ad Controls", style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.padding(top = 4.dp))
        AdminSwitch("Enable All Ads", adsEnabled) { adsEnabled = it }
        AdminSwitch("Enable Banner Ads", bannerEnabled) { bannerEnabled = it }
        AdminSwitch("Enable Popup Ads", popupEnabled) { popupEnabled = it }
        OutlinedTextField(value = cooldown, onValueChange = { cooldown = it }, label = { Text("Popup Cooldown (minutes)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

        Text("Content & Downloads Licensing", style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.padding(top = 8.dp))
        AdminSwitch("Allow Authorized Downloads", downloadsEnabled) { downloadsEnabled = it }
        OutlinedTextField(
            value = authorizedIdsText,
            onValueChange = { authorizedIdsText = it },
            label = { Text("Authorized MAL IDs (comma separated)") },
            modifier = Modifier.fillMaxWidth()
        )
        FilterChip(
            selected = false,
            onClick = {
                val presetIds = listOf(52299, 40748, 38000, 20, 1735, 16498, 44511, 50265, 52588, 49596, 57334, 30276, 1535, 34572)
                val existing = authorizedIdsText.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
                authorizedIdsText = (existing + presetIds).joinToString(",")
            },
            label = { Text("+ Add Popular Hindi IDs") }
        )

        Text("Announcement & Maintenance", style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.padding(top = 8.dp))
        AdminSwitch("Show Top Announcement Bar", announcementActive) { announcementActive = it }
        OutlinedTextField(value = announcementText, onValueChange = { announcementText = it }, label = { Text("Announcement Text") }, modifier = Modifier.fillMaxWidth())
        AdminSwitch("Maintenance Mode", maintenanceMode) { maintenanceMode = it }
        OutlinedTextField(value = maintenanceMsg, onValueChange = { maintenanceMsg = it }, label = { Text("Maintenance Message") }, modifier = Modifier.fillMaxWidth())

        Text("Default Audio", style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.padding(top = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = defaultAudio == "sub", onClick = { defaultAudio = "sub" }, label = { Text("Default SUB") })
            FilterChip(selected = defaultAudio == "dub", onClick = { defaultAudio = "dub" }, label = { Text("Default DUB") })
        }

        Spacer(modifier = Modifier.height(6.dp))
        Button(
            onClick = {
                val ids = authorizedIdsText.split(",").mapNotNull { it.trim().toLongOrNull() }.distinct().take(200)
                onSave(
                    settings.copy(
                        adsEnabled = adsEnabled,
                        bannerAdsEnabled = bannerEnabled,
                        popupAdsEnabled = popupEnabled,
                        popupCooldownMinutes = cooldown.toLongOrNull()?.coerceIn(0L, 1440L) ?: 30L,
                        downloadsEnabled = downloadsEnabled,
                        authorizedDownloadMalIds = ids,
                        maintenanceMode = maintenanceMode,
                        maintenanceMessage = maintenanceMsg,
                        announcementActive = announcementActive,
                        announcementText = announcementText,
                        primaryApiUrl = primaryApiUrl.trim(),
                        backupApiUrl = backupApiUrl.trim(),
                        apiBaseUrl = apiBaseUrl.trim(),
                        minAppVersion = minAppVersion.trim().ifBlank { "1.0" },
                        updateUrl = updateUrl.trim(),
                        updateMessage = updateMessage.trim(),
                        defaultAudioType = defaultAudio
                    )
                )
            },
            colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("admin_save_settings_button")
        ) {
            Text("Publish Settings Live", color = Color.White)
        }
        Spacer(modifier = Modifier.height(28.dp))
    }
}

@Composable
private fun AdminUsersTab(
    users: List<UserProfile>,
    onToggleSuspend: (String, Boolean) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(users, key = { it.userId }) { u ->
            val suspended = u.accountStatus == "suspended"
            Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(u.displayName, style = MaterialTheme.typography.titleSmall, color = Color.White)
                        Text(u.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "Status: ${u.accountStatus.uppercase()} · ${u.preferredAudio.uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (suspended) CrimsonPrimary else EmeraldLive
                        )
                    }
                    Switch(
                        checked = !suspended,
                        onCheckedChange = { active -> onToggleSuspend(u.userId, !active) },
                        colors = SwitchDefaults.colors(checkedTrackColor = EmeraldLive)
                    )
                }
            }
        }
    }
}

@Composable
private fun AdminSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White)
        Switch(checked = checked, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedTrackColor = CrimsonPrimary))
    }
}

@Composable
private fun AdEditorDialog(
    initial: AdConfig?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String, String, Boolean, Int) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var adType by remember { mutableStateOf(initial?.adType ?: "BANNER") }
    var placement by remember { mutableStateOf(initial?.placement ?: "HOME_TOP") }
    var imageUrl by remember { mutableStateOf(initial?.imageUrl.orEmpty()) }
    var targetUrl by remember { mutableStateOf(initial?.targetUrl.orEmpty()) }
    var ctaLabel by remember { mutableStateOf(initial?.ctaLabel ?: "Learn More") }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var active by remember { mutableStateOf(initial?.active ?: true) }
    var priority by remember { mutableStateOf((initial?.priority ?: 10L).toString()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val placements = listOf("HOME_TOP", "HOME_FEED", "SEARCH", "DETAIL", "PLAYER_BELOW", "APP_LAUNCH")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Create Remote Ad" else "Edit Remote Ad") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (SafeUrl.isValidHttps(imageUrl)) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = "Ad preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                }
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Ad Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = adType == "BANNER", onClick = { adType = "BANNER" }, label = { Text("BANNER") })
                    FilterChip(selected = adType == "POPUP", onClick = { adType = "POPUP" }, label = { Text("POPUP") })
                }
                Text("Placement", style = MaterialTheme.typography.labelSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(placements) { p ->
                        FilterChip(selected = placement == p, onClick = { placement = p }, label = { Text(p) })
                    }
                }
                OutlinedTextField(value = imageUrl, onValueChange = { imageUrl = it }, label = { Text("Image URL (https://)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = targetUrl, onValueChange = { targetUrl = it }, label = { Text("Target Link (https://)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = ctaLabel, onValueChange = { ctaLabel = it }, label = { Text("Button Label") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description (optional)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = priority, onValueChange = { priority = it }, label = { Text("Priority (0-1000)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                AdminSwitch("Active Immediately", active) { active = it }
                if (validationError != null) {
                    Text(validationError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        title.isBlank() -> validationError = "Enter an ad title."
                        !SafeUrl.isValidHttps(imageUrl) -> validationError = "Image URL must start with https://"
                        !SafeUrl.isValidHttps(targetUrl) -> validationError = "Target link must start with https://"
                        else -> onSave(title, adType, placement, imageUrl, targetUrl, ctaLabel, description, active, priority.toIntOrNull() ?: 0)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonPrimary)
            ) {
                Text("Save Live", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

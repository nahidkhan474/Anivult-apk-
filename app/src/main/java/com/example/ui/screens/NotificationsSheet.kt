package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.core.SafeUrl
import com.example.data.remote.Announcement
import com.example.data.remote.UserNotification
import com.example.ui.theme.ArcViolet
import com.example.ui.theme.CrimsonPrimary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsSheet(
    notifications: List<UserNotification>,
    announcements: List<Announcement>,
    onDismiss: () -> Unit,
    onMarkRead: (String) -> Unit,
    onOpenAnime: (Int) -> Unit
) {
    val context = LocalContext.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text("Notifications", style = MaterialTheme.typography.headlineMedium, color = Color.White)
            Spacer(modifier = Modifier.height(12.dp))
            if (announcements.isEmpty() && notifications.isEmpty()) {
                Text(
                    text = "You're all caught up! Episode sync alerts and announcements will appear here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 28.dp)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 24.dp)
                ) {
                    items(announcements, key = { "ann_${it.id}" }) { ann ->
                        Surface(
                            color = ArcViolet.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    when {
                                        ann.malId != null && ann.malId > 0L -> {
                                            onDismiss()
                                            onOpenAnime(ann.malId.toInt())
                                        }
                                        SafeUrl.isValidHttps(ann.targetUrl) -> SafeUrl.openExternalHttps(context, ann.targetUrl)
                                    }
                                }
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                                Icon(Icons.Rounded.Campaign, null, tint = Color(0xFFCBBFFF))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(ann.title, style = MaterialTheme.typography.titleSmall, color = Color.White)
                                    Text(ann.message, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(0.8f))
                                }
                            }
                        }
                    }
                    items(notifications, key = { it.id }) { n ->
                        Surface(
                            color = if (n.readFlag) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            else CrimsonPrimary.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onMarkRead(n.id)
                                    if (n.malId != null && n.malId > 0L) {
                                        onDismiss()
                                        onOpenAnime(n.malId.toInt())
                                    }
                                }
                        ) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                                Icon(Icons.Rounded.Notifications, null, tint = if (n.readFlag) MaterialTheme.colorScheme.onSurfaceVariant else CrimsonPrimary)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(n.title, style = MaterialTheme.typography.titleSmall, color = Color.White)
                                    Text(n.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

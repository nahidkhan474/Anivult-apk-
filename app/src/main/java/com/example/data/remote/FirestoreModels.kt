package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String? = null,
    val preferredAudio: String = "sub",
    val preferredSubtitleLang: String = "English",
    val preferredQuality: String = "Auto",
    val notificationsEnabled: Boolean = true,
    val autoPlayNext: Boolean = true,
    val skipIntroEnabled: Boolean = true,
    val accountStatus: String = "active",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WatchlistItem(
    @DocumentId val id: String = "",
    val malId: Long = 0L,
    val anilistId: Long? = null,
    val title: String = "",
    val coverImage: String = "",
    val bannerImage: String? = null,
    val score: Double? = null,
    val episodesCount: Long? = null,
    val format: String? = null,
    val listStatus: String = "PLAN_TO_WATCH",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class WatchlistStatus(val label: String) {
    WATCHING("Watching"),
    PLAN_TO_WATCH("Plan to Watch"),
    COMPLETED("Completed"),
    ON_HOLD("On Hold"),
    DROPPED("Dropped");

    companion object {
        fun fromRaw(raw: String?): WatchlistStatus =
            entries.firstOrNull { it.name == raw } ?: PLAN_TO_WATCH
    }
}

@Keep
@IgnoreExtraProperties
data class HistoryEntry(
    @DocumentId val id: String = "",
    val malId: Long = 0L,
    val anilistId: Long? = null,
    val animeTitle: String = "",
    val coverImage: String = "",
    val bannerImage: String? = null,
    val episodeNumber: Long = 1L,
    val episodeTitle: String? = null,
    val audioType: String = "sub",
    val subtitleLang: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val progressPercent: Long = 0L,
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserNotification(
    @DocumentId val id: String = "",
    val title: String = "",
    val body: String = "",
    val category: String = "SYSTEM",
    val malId: Long? = null,
    val readFlag: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdConfig(
    @DocumentId val id: String = "",
    val title: String = "",
    val adType: String = "BANNER", // BANNER | POPUP
    val placement: String = "HOME_TOP", // HOME_TOP | HOME_FEED | SEARCH | DETAIL | PLAYER_BELOW | APP_LAUNCH
    val imageUrl: String = "",
    val targetUrl: String = "",
    val ctaLabel: String = "Learn More",
    val description: String? = null,
    val active: Boolean = true,
    val priority: Long = 0L,
    val impressionCount: Long = 0L,
    val clickCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppSettings(
    @DocumentId val id: String = "",
    val adsEnabled: Boolean = true,
    val bannerAdsEnabled: Boolean = true,
    val popupAdsEnabled: Boolean = false,
    val popupCooldownMinutes: Long = 30L,
    val downloadsEnabled: Boolean = false,
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "",
    val announcementText: String = "",
    val announcementActive: Boolean = false,
    val apiBaseUrl: String = "https://renime-api-7z3a.onrender.com",
    val primaryApiUrl: String = "https://hindi-dub-api.vercel.app",
    val backupApiUrl: String = "https://hindi-dub-api-nk.onrender.com",
    val defaultAudioType: String = "sub",
    val defaultSubtitleLang: String = "English",
    val minAppVersion: String = "1.0",
    val updateUrl: String = "",
    val updateMessage: String = "",
    val authorizedDownloadMalIds: List<Long> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Announcement(
    @DocumentId val id: String = "",
    val title: String = "",
    val message: String = "",
    val targetUrl: String? = null,
    val malId: Long? = null,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.SafeUrl
import com.example.core.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google.")
    }

    private fun isBootstrapAdminEmail(): Boolean {
        val user = auth.currentUser ?: return false
        return user.isEmailVerified && user.email.equals(BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)
    }

    suspend fun checkIsAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        if (isBootstrapAdminEmail()) return true
        val path = "admins/${user.uid}"
        return try {
            db.collection("admins").document(user.uid).get().await().exists()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            false
        }
    }

    private fun <T> Flow<T>.handleStreamError(
        op: OperationType,
        path: String,
        expectedUid: String? = null
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val stillMatching = expectedUid == null || auth.currentUser?.uid == expectedUid
        if (stillMatching) {
            handleFirestoreError(firestoreError ?: error, op, path)
        }
        throw error
    }

    // ---------------- User Profile ----------------

    suspend fun ensureUserProfile(): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val safeName = (user.displayName?.trim().takeUnless { it.isNullOrBlank() } ?: "AniVault Fan").take(80)
                val safeEmail = (user.email?.trim().takeUnless { it.isNullOrBlank() } ?: "unknown@anivault.app").take(200)
                val photo = user.photoUrl?.toString()?.takeIf { SafeUrl.isValidHttps(it) && it.length <= 1000 }
                val payload = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "photoUrl" to photo,
                    "preferredAudio" to "sub",
                    "preferredSubtitleLang" to "English",
                    "preferredQuality" to "Auto",
                    "notificationsEnabled" to true,
                    "autoPlayNext" to true,
                    "skipIntroEnabled" to true,
                    "accountStatus" to "active",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeProfile(uid: String): Flow<UserProfile?> = flow {
        if (uid.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap -> snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .handleStreamError(OperationType.GET, path, uid)
        )
    }

    suspend fun updateProfilePreferences(
        displayName: String? = null,
        preferredAudio: String? = null,
        preferredSubtitleLang: String? = null,
        preferredQuality: String? = null,
        notificationsEnabled: Boolean? = null,
        autoPlayNext: Boolean? = null,
        skipIntroEnabled: Boolean? = null
    ): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            docPath = "users/$uid"
            val updates = mutableMapOf<String, Any?>(
                "displayName" to displayName?.trim()?.take(80)?.takeIf { it.isNotEmpty() },
                "preferredAudio" to preferredAudio?.takeIf { it == "sub" || it == "dub" },
                "preferredSubtitleLang" to preferredSubtitleLang?.trim()?.take(60)?.takeIf { it.isNotEmpty() },
                "preferredQuality" to preferredQuality?.trim()?.take(20)?.takeIf { it.isNotEmpty() },
                "notificationsEnabled" to notificationsEnabled,
                "autoPlayNext" to autoPlayNext,
                "skipIntroEnabled" to skipIntroEnabled,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // ---------------- Watchlist ----------------

    fun observeWatchlist(uid: String): Flow<List<WatchlistItem>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/watchlist"
        emitAll(
            db.collection("users").document(uid).collection("watchlist")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(WatchlistItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .handleStreamError(OperationType.LIST, path, uid)
        )
    }

    suspend fun upsertWatchlist(
        malId: Int,
        anilistId: Int?,
        title: String,
        coverImage: String,
        bannerImage: String?,
        score: Double?,
        episodesCount: Int?,
        format: String?,
        status: WatchlistStatus
    ): Result<Unit> {
        var docPath = "users/unauthenticated/watchlist/$malId"
        return try {
            val uid = requireUserId()
            require(malId > 0) { "Invalid anime ID" }
            val safeCover = coverImage.takeIf { SafeUrl.isValidHttps(it) }
                ?: return Result.failure(IllegalArgumentException("Invalid cover image URL"))
            val docRef = db.collection("users").document(uid).collection("watchlist").document(malId.toString())
            docPath = docRef.path
            val existing = docRef.get().await()
            val safeTitle = title.trim().ifBlank { "Anime #$malId" }.take(300)
            val safeBanner = bannerImage?.takeIf { SafeUrl.isValidHttps(it) }
            val safeScore = score?.coerceIn(0.0, 10.0)
            val safeEps = episodesCount?.coerceIn(0, 10000)?.toLong()
            val safeFormat = format?.trim()?.take(40)?.takeIf { it.isNotEmpty() }

            if (existing.exists()) {
                val updates = mutableMapOf<String, Any?>(
                    "anilistId" to anilistId?.takeIf { it >= 0 }?.toLong(),
                    "title" to safeTitle,
                    "coverImage" to safeCover,
                    "bannerImage" to safeBanner,
                    "score" to safeScore,
                    "episodesCount" to safeEps,
                    "format" to safeFormat,
                    "listStatus" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updates).await()
            } else {
                val payload = mutableMapOf<String, Any?>(
                    "malId" to malId.toLong(),
                    "anilistId" to anilistId?.takeIf { it >= 0 }?.toLong(),
                    "title" to safeTitle,
                    "coverImage" to safeCover,
                    "bannerImage" to safeBanner,
                    "score" to safeScore,
                    "episodesCount" to safeEps,
                    "format" to safeFormat,
                    "listStatus" to status.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeFromWatchlist(malId: Int): Result<Unit> {
        var docPath = "users/unauthenticated/watchlist/$malId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("watchlist").document(malId.toString())
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---------------- Watch History & Continue Watching ----------------

    fun observeHistory(uid: String): Flow<List<HistoryEntry>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/history"
        emitAll(
            db.collection("users").document(uid).collection("history")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(HistoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .handleStreamError(OperationType.LIST, path, uid)
        )
    }

    suspend fun saveWatchProgress(
        malId: Int,
        anilistId: Int?,
        animeTitle: String,
        coverImage: String,
        bannerImage: String?,
        episodeNumber: Int,
        episodeTitle: String?,
        audioType: String,
        subtitleLang: String?,
        positionMs: Long,
        durationMs: Long
    ): Result<Unit> {
        val entryId = "mal_${malId}_ep_${episodeNumber}"
        var docPath = "users/unauthenticated/history/$entryId"
        return try {
            val uid = requireUserId()
            if (malId <= 0 || episodeNumber <= 0) return Result.success(Unit)
            val safeCover = coverImage.takeIf { SafeUrl.isValidHttps(it) } ?: return Result.success(Unit)
            val safePos = positionMs.coerceIn(0L, 86400000L)
            val safeDur = durationMs.coerceIn(0L, 86400000L)
            val percent = if (safeDur > 0L) ((safePos * 100L) / safeDur).coerceIn(0L, 100L) else 0L
            val completed = percent >= 90L
            val safeAudio = if (audioType == "dub") "dub" else "sub"
            val docRef = db.collection("users").document(uid).collection("history").document(entryId)
            docPath = docRef.path
            val existing = docRef.get().await()
            val safeTitle = animeTitle.trim().ifBlank { "Anime #$malId" }.take(300)
            val safeEpTitle = episodeTitle?.trim()?.take(300)?.takeIf { it.isNotEmpty() }
            val safeBanner = bannerImage?.takeIf { SafeUrl.isValidHttps(it) }
            val safeSub = subtitleLang?.trim()?.take(60)?.takeIf { it.isNotEmpty() }

            if (existing.exists()) {
                val updates = mutableMapOf<String, Any?>(
                    "anilistId" to anilistId?.takeIf { it >= 0 }?.toLong(),
                    "animeTitle" to safeTitle,
                    "coverImage" to safeCover,
                    "bannerImage" to safeBanner,
                    "episodeTitle" to safeEpTitle,
                    "audioType" to safeAudio,
                    "subtitleLang" to safeSub,
                    "positionMs" to safePos,
                    "durationMs" to safeDur,
                    "progressPercent" to percent,
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updates).await()
            } else {
                val payload = mutableMapOf<String, Any?>(
                    "malId" to malId.toLong(),
                    "anilistId" to anilistId?.takeIf { it >= 0 }?.toLong(),
                    "animeTitle" to safeTitle,
                    "coverImage" to safeCover,
                    "bannerImage" to safeBanner,
                    "episodeNumber" to episodeNumber.toLong(),
                    "episodeTitle" to safeEpTitle,
                    "audioType" to safeAudio,
                    "subtitleLang" to safeSub,
                    "positionMs" to safePos,
                    "durationMs" to safeDur,
                    "progressPercent" to percent,
                    "completed" to completed,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeHistoryEntry(entryId: String): Result<Unit> {
        var docPath = "users/unauthenticated/history/$entryId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("history").document(entryId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // ---------------- Notifications ----------------

    fun observeNotifications(uid: String): Flow<List<UserNotification>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/notifications"
        emitAll(
            db.collection("users").document(uid).collection("notifications")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(UserNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .handleStreamError(OperationType.LIST, path, uid)
        )
    }

    suspend fun markNotificationRead(notifId: String): Result<Unit> {
        var docPath = "users/unauthenticated/notifications/$notifId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("notifications").document(notifId)
            docPath = docRef.path
            docRef.update(mapOf("readFlag" to true, "updatedAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addLocalSyncNotification(title: String, body: String, category: String = "EPISODE", malId: Int? = null): Result<Unit> {
        var docPath = "users/unauthenticated/notifications"
        return try {
            val uid = requireUserId()
            val safeCategory = if (category in listOf("EPISODE", "ANNOUNCEMENT", "SYSTEM")) category else "SYSTEM"
            val docRef = db.collection("users").document(uid).collection("notifications").document()
            docPath = docRef.path
            val payload = mutableMapOf<String, Any?>(
                "title" to title.trim().take(160).ifBlank { "AniVault Update" },
                "body" to body.trim().take(1000).ifBlank { "New content is available." },
                "category" to safeCategory,
                "malId" to malId?.takeIf { it > 0 }?.toLong(),
                "readFlag" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    // ---------------- Remote Ads ----------------

    fun observeActiveAds(): Flow<List<AdConfig>> = flow {
        val uid = auth.currentUser?.uid ?: return@flow emit(emptyList())
        val path = "ads"
        emitAll(
            db.collection("ads")
                .whereEqualTo("active", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AdConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.priority }
                }
                .handleStreamError(OperationType.LIST, path, uid)
        )
    }

    fun observeAllAdsForAdmin(): Flow<List<AdConfig>> = flow {
        val uid = auth.currentUser?.uid ?: return@flow emit(emptyList())
        val path = "ads"
        emitAll(
            db.collection("ads")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AdConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.priority }
                }
                .handleStreamError(OperationType.LIST, path, uid)
        )
    }

    suspend fun recordAdImpression(adId: String): Result<Unit> {
        if (adId.isBlank()) return Result.success(Unit)
        val path = "ads/$adId"
        return try {
            requireUserId()
            db.collection("ads").document(adId).update(
                mapOf(
                    "impressionCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordAdClick(adId: String): Result<Unit> {
        if (adId.isBlank()) return Result.success(Unit)
        val path = "ads/$adId"
        return try {
            requireUserId()
            db.collection("ads").document(adId).update(
                mapOf(
                    "clickCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveAd(
        adId: String?,
        title: String,
        adType: String,
        placement: String,
        imageUrl: String,
        targetUrl: String,
        ctaLabel: String,
        description: String,
        active: Boolean,
        priority: Int
    ): Result<Unit> {
        var docPath = "ads"
        return try {
            requireUserId()
            require(title.trim().isNotEmpty()) { "Title is required" }
            require(SafeUrl.isValidHttps(imageUrl)) { "Image URL must start with https://" }
            require(SafeUrl.isValidHttps(targetUrl)) { "Target link must start with https://" }
            val safeType = if (adType == "POPUP") "POPUP" else "BANNER"
            val allowedPlacements = listOf("HOME_TOP", "HOME_FEED", "SEARCH", "DETAIL", "PLAYER_BELOW", "APP_LAUNCH")
            val safePlacement = if (placement in allowedPlacements) placement else "HOME_TOP"
            val safeDesc = description.trim().take(400).takeIf { it.isNotEmpty() }

            val col = db.collection("ads")
            if (adId.isNullOrBlank()) {
                val docRef = col.document()
                docPath = docRef.path
                val payload = mutableMapOf<String, Any?>(
                    "title" to title.trim().take(120),
                    "adType" to safeType,
                    "placement" to safePlacement,
                    "imageUrl" to imageUrl.trim().take(1000),
                    "targetUrl" to targetUrl.trim().take(1000),
                    "ctaLabel" to ctaLabel.trim().ifBlank { "Open" }.take(40),
                    "description" to safeDesc,
                    "active" to active,
                    "priority" to priority.coerceIn(0, 1000).toLong(),
                    "impressionCount" to 0L,
                    "clickCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val docRef = col.document(adId)
                docPath = docRef.path
                val updates = mutableMapOf<String, Any?>(
                    "title" to title.trim().take(120),
                    "adType" to safeType,
                    "placement" to safePlacement,
                    "imageUrl" to imageUrl.trim().take(1000),
                    "targetUrl" to targetUrl.trim().take(1000),
                    "ctaLabel" to ctaLabel.trim().ifBlank { "Open" }.take(40),
                    "description" to safeDesc,
                    "active" to active,
                    "priority" to priority.coerceIn(0, 1000).toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleAdActive(adId: String, active: Boolean): Result<Unit> {
        val path = "ads/$adId"
        return try {
            requireUserId()
            db.collection("ads").document(adId).update(
                mapOf("active" to active, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAd(adId: String): Result<Unit> {
        val path = "ads/$adId"
        return try {
            requireUserId()
            db.collection("ads").document(adId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // ---------------- Remote App Settings ----------------

    fun observeAppSettings(): Flow<AppSettings> = flow {
        val uid = auth.currentUser?.uid ?: return@flow emit(AppSettings())
        val path = "settings/app"
        emitAll(
            db.collection("settings").document("app")
                .snapshots()
                .map { snap ->
                    snap.toObject(AppSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: AppSettings()
                }
                .handleStreamError(OperationType.GET, path, uid)
        )
    }

    suspend fun saveAppSettings(settings: AppSettings): Result<Unit> {
        val path = "settings/app"
        return try {
            requireUserId()
            val safeApiUrl = com.example.data.api.ApiClient.sanitizeBaseUrl(settings.apiBaseUrl).trimEnd('/')
            val safePrimaryUrl = com.example.data.api.ApiClient.sanitizeHttpsEndpoint(
                settings.primaryApiUrl,
                com.example.data.api.ApiClient.VERCEL_HINDI_API_URL
            )
            val safeBackupUrl = com.example.data.api.ApiClient.sanitizeHttpsEndpoint(
                settings.backupApiUrl,
                com.example.data.api.ApiClient.PRIMARY_HINDI_API_URL
            )
            val safeUpdateUrl = settings.updateUrl.trim().takeIf { SafeUrl.isValidHttps(it) }.orEmpty().take(1000)
            val docRef = db.collection("settings").document("app")
            val existing = docRef.get().await()
            val common = mapOf(
                "adsEnabled" to settings.adsEnabled,
                "bannerAdsEnabled" to settings.bannerAdsEnabled,
                "popupAdsEnabled" to settings.popupAdsEnabled,
                "popupCooldownMinutes" to settings.popupCooldownMinutes.coerceIn(0L, 1440L),
                "downloadsEnabled" to settings.downloadsEnabled,
                "maintenanceMode" to settings.maintenanceMode,
                "maintenanceMessage" to settings.maintenanceMessage.trim().take(500),
                "announcementText" to settings.announcementText.trim().take(500),
                "announcementActive" to settings.announcementActive,
                "apiBaseUrl" to safeApiUrl.take(1000),
                "primaryApiUrl" to safePrimaryUrl.take(1000),
                "backupApiUrl" to safeBackupUrl.take(1000),
                "defaultAudioType" to (if (settings.defaultAudioType == "dub") "dub" else "sub"),
                "defaultSubtitleLang" to settings.defaultSubtitleLang.trim().ifBlank { "English" }.take(60),
                "minAppVersion" to settings.minAppVersion.trim().ifBlank { "1.0" }.take(20),
                "updateUrl" to safeUpdateUrl,
                "updateMessage" to settings.updateMessage.trim().take(500),
                "authorizedDownloadMalIds" to settings.authorizedDownloadMalIds.distinct().take(200),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existing.exists()) {
                docRef.update(common).await()
            } else {
                docRef.set(common + ("createdAt" to FieldValue.serverTimestamp())).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // ---------------- Announcements ----------------

    fun observeActiveAnnouncements(): Flow<List<Announcement>> = flow {
        val uid = auth.currentUser?.uid ?: return@flow emit(emptyList())
        val path = "announcements"
        emitAll(
            db.collection("announcements")
                .whereEqualTo("active", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Announcement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .handleStreamError(OperationType.LIST, path, uid)
        )
    }

    suspend fun publishAnnouncement(title: String, message: String, targetUrl: String?, malId: Int?): Result<Unit> {
        var docPath = "announcements"
        return try {
            requireUserId()
            require(title.trim().isNotEmpty() && message.trim().isNotEmpty()) { "Title and message required" }
            val docRef = db.collection("announcements").document()
            docPath = docRef.path
            val safeTarget = targetUrl?.trim()?.takeIf { SafeUrl.isValidHttps(it) && it.length <= 1000 }
            val payload = mutableMapOf<String, Any?>(
                "title" to title.trim().take(160),
                "message" to message.trim().take(1000),
                "targetUrl" to safeTarget,
                "malId" to malId?.takeIf { it > 0 }?.toLong(),
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    // ---------------- Admin User Management ----------------

    fun observeAllUsersForAdmin(): Flow<List<UserProfile>> = flow {
        val uid = auth.currentUser?.uid ?: return@flow emit(emptyList())
        val path = "users"
        emitAll(
            db.collection("users")
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .handleStreamError(OperationType.LIST, path, uid)
        )
    }

    suspend fun setUserAccountStatus(targetUid: String, status: String): Result<Unit> {
        val path = "users/$targetUid"
        return try {
            requireUserId()
            val safeStatus = if (status == "suspended") "suspended" else "active"
            db.collection("users").document(targetUid).update(
                mapOf("accountStatus" to safeStatus, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun grantAdminRole(targetUid: String, targetEmail: String): Result<Unit> {
        val path = "admins/$targetUid"
        return try {
            val adminUid = requireUserId()
            val payload = mapOf(
                "uid" to targetUid,
                "email" to targetEmail.trim().take(200),
                "grantedBy" to adminUid,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("admins").document(targetUid).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val BOOTSTRAP_ADMIN_EMAIL = "tasmimkhanom567@gmail.com"
    }
}

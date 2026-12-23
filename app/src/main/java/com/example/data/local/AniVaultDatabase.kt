package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cached_anime")
data class CachedAnimeEntity(
    @PrimaryKey val malId: Int,
    val anilistId: Int?,
    val slug: String? = null,
    val title: String,
    val coverImage: String,
    val bannerImage: String?,
    val description: String,
    val genresCsv: String,
    val episodes: Int?,
    val score: Double?,
    val format: String?,
    val status: String?,
    val syncedAtMs: Long
)

@Entity(tableName = "downloads")
data class DownloadEntryEntity(
    @PrimaryKey val key: String, // "mal_${malId}_ep_${ep}"
    val malId: Int,
    val animeTitle: String,
    val coverImage: String,
    val episodeNumber: Int,
    val episodeTitle: String,
    val audioType: String,
    val localFilePath: String,
    val fileSizeBytes: Long,
    val status: String, // DOWNLOADING, COMPLETED, FAILED
    val progressPercent: Int,
    val createdAtMs: Long
)

@Dao
interface CachedAnimeDao {
    @Query("SELECT * FROM cached_anime ORDER BY syncedAtMs DESC")
    fun observeAll(): Flow<List<CachedAnimeEntity>>

    @Query("SELECT * FROM cached_anime WHERE malId = :malId LIMIT 1")
    suspend fun findByMalId(malId: Int): CachedAnimeEntity?

    @Query("SELECT * FROM cached_anime WHERE LOWER(title) LIKE '%' || LOWER(:query) || '%' OR LOWER(COALESCE(slug, '')) LIKE '%' || LOWER(:query) || '%' ORDER BY syncedAtMs DESC LIMIT :limit")
    suspend fun searchByTitle(query: String, limit: Int = 24): List<CachedAnimeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedAnimeEntity>)

    @Query("DELETE FROM cached_anime")
    suspend fun clearAll()
}

@Dao
interface DownloadsDao {
    @Query("SELECT * FROM downloads ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<DownloadEntryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: DownloadEntryEntity)

    @Query("DELETE FROM downloads WHERE `key` = :key")
    suspend fun deleteByKey(key: String)
}

@Database(
    entities = [CachedAnimeEntity::class, DownloadEntryEntity::class],
    version = 2,
    exportSchema = false
)
abstract class AniVaultDatabase : RoomDatabase() {
    abstract fun cachedAnimeDao(): CachedAnimeDao
    abstract fun downloadsDao(): DownloadsDao

    companion object {
        @Volatile
        private var instance: AniVaultDatabase? = null

        fun getInstance(context: Context): AniVaultDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AniVaultDatabase::class.java,
                    "anivault_local.db"
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }
        }
    }
}

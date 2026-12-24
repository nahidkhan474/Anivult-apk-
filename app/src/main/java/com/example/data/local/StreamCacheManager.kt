package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Lightweight 2-tier cache (in-memory ConcurrentHashMap + persistent SharedPreferences)
 * mirroring memory + localStorage with a strict 60-minute default TTL.
 * Prevents duplicate API calls when users replay episodes or navigate back.
 */
class StreamCacheManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val memory = ConcurrentHashMap<String, CacheEntry>()

    private data class CacheEntry(
        val value: String,
        val expiresAtMs: Long
    )

    fun get(key: String): String? {
        val now = System.currentTimeMillis()
        memory[key]?.let { entry ->
            if (entry.expiresAtMs > now) return entry.value
            memory.remove(key)
        }
        val raw = prefs.getString(key, null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val exp = obj.optLong("exp", 0L)
            if (exp > now) {
                val value = obj.getString("val")
                memory[key] = CacheEntry(value, exp)
                value
            } else {
                prefs.edit().remove(key).apply()
                null
            }
        }.getOrNull()
    }

    fun put(key: String, value: String, ttlMs: Long = DEFAULT_TTL_MS) {
        val exp = System.currentTimeMillis() + ttlMs
        memory[key] = CacheEntry(value, exp)
        val encoded = JSONObject()
            .put("val", value)
            .put("exp", exp)
            .toString()
        prefs.edit().putString(key, encoded).apply()
    }

    fun remove(key: String) {
        memory.remove(key)
        prefs.edit().remove(key).apply()
    }

    fun clearAll() {
        memory.clear()
        prefs.edit().clear().apply()
    }

    fun pruneExpired() {
        val now = System.currentTimeMillis()
        val expiredMem = memory.entries.filter { it.value.expiresAtMs <= now }.map { it.key }
        expiredMem.forEach { memory.remove(it) }

        val all = prefs.all
        var editor: SharedPreferences.Editor? = null
        for ((k, v) in all) {
            val raw = v as? String ?: continue
            val exp = runCatching { JSONObject(raw).optLong("exp", 0L) }.getOrDefault(0L)
            if (exp <= now) {
                if (editor == null) editor = prefs.edit()
                editor.remove(k)
            }
        }
        editor?.apply()
    }

    companion object {
        private const val PREFS_NAME = "anivault_stream_cache_v1"
        const val DEFAULT_TTL_MS = 60L * 60L * 1000L // 60 minutes
        const val IMDB_MAP_TTL_MS = 24L * 60L * 60L * 1000L // 24 hours

        fun streamKey(malId: Int, season: Int, episode: Int): String =
            "stream_${malId}_s${season}_e$episode"

        fun searchKey(query: String): String =
            "search_${query.trim().lowercase()}"

        fun detailKey(malId: Int): String =
            "detail_$malId"

        fun imdbKey(title: String): String =
            "imdb_${title.trim().lowercase()}"

        fun seasonsKey(malId: Int): String =
            "seasons_$malId"

        fun seasonEpisodesKey(malId: Int, season: Int): String =
            "season_eps_${malId}_s$season"
    }
}

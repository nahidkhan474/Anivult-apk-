package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.api.AudioMode
import com.example.data.api.StreamSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.aniVaultPrefs: DataStore<Preferences> by preferencesDataStore(name = "anivault_prefs")

class PreferencesManager(private val context: Context) {
    private val KEY_AUDIO_MODE = stringPreferencesKey("preferred_audio_mode")
    private val KEY_STREAM_SOURCE = stringPreferencesKey("preferred_stream_source")
    private val KEY_QUALITY = stringPreferencesKey("preferred_quality")
    private val KEY_SUBTITLE = stringPreferencesKey("preferred_subtitle")
    private val KEY_AUTO_FALLBACK_HINDI = booleanPreferencesKey("auto_fallback_hindi")

    val audioMode: Flow<AudioMode> = context.aniVaultPrefs.data.map { prefs ->
        AudioMode.fromKey(prefs[KEY_AUDIO_MODE])
    }

    val streamSource: Flow<StreamSource> = context.aniVaultPrefs.data.map { prefs ->
        StreamSource.fromKey(prefs[KEY_STREAM_SOURCE])
    }

    val preferredQuality: Flow<String> = context.aniVaultPrefs.data.map { prefs ->
        prefs[KEY_QUALITY] ?: "Auto"
    }

    val preferredSubtitle: Flow<String> = context.aniVaultPrefs.data.map { prefs ->
        prefs[KEY_SUBTITLE] ?: "English"
    }

    // Default false so Hindi Dub users NEVER get silently switched to JP/ENG without knowing
    val autoFallbackHindi: Flow<Boolean> = context.aniVaultPrefs.data.map { prefs ->
        prefs[KEY_AUTO_FALLBACK_HINDI] ?: false
    }

    suspend fun setAudioMode(mode: AudioMode) {
        context.aniVaultPrefs.edit { it[KEY_AUDIO_MODE] = mode.key }
    }

    suspend fun setStreamSource(source: StreamSource) {
        context.aniVaultPrefs.edit { it[KEY_STREAM_SOURCE] = source.key }
    }

    suspend fun setQuality(quality: String) {
        context.aniVaultPrefs.edit { it[KEY_QUALITY] = quality }
    }

    suspend fun setSubtitle(lang: String) {
        context.aniVaultPrefs.edit { it[KEY_SUBTITLE] = lang }
    }

    suspend fun setAutoFallbackHindi(enabled: Boolean) {
        context.aniVaultPrefs.edit { it[KEY_AUTO_FALLBACK_HINDI] = enabled }
    }
}

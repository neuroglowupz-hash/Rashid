package com.wallsync.livewallpaper.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.wallpaperDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "wallsync_prefs"
)

data class WallpaperPrefsSnapshot(
    val activeVideoPath: String?,
    val activeWallpaperId: String?,
    val activeCaption: String?,
    val lastSyncedAtMs: Long,
    val autoUpdateEnabled: Boolean,
    val wifiOnlyDownloads: Boolean,
    val reportedIds: Set<String>
)

class WallpaperPreferences(private val context: Context) {

    private object Keys {
        val ACTIVE_VIDEO_PATH = stringPreferencesKey("active_video_path")
        val ACTIVE_WALLPAPER_ID = stringPreferencesKey("active_wallpaper_id")
        val ACTIVE_CAPTION = stringPreferencesKey("active_caption")
        val LAST_SYNCED_AT_MS = longPreferencesKey("last_synced_at_ms")
        val AUTO_UPDATE_ENABLED = booleanPreferencesKey("auto_update_enabled")
        val WIFI_ONLY_DOWNLOADS = booleanPreferencesKey("wifi_only_downloads")
        val REPORTED_IDS = stringSetPreferencesKey("reported_wallpaper_ids")
    }

    val preferencesFlow: Flow<WallpaperPrefsSnapshot> = context.wallpaperDataStore.data
        .catch { error ->
            if (error is IOException) {
                emit(emptyPreferences())
            } else {
                throw error
            }
        }
        .map { prefs ->
            WallpaperPrefsSnapshot(
                activeVideoPath = prefs[Keys.ACTIVE_VIDEO_PATH],
                activeWallpaperId = prefs[Keys.ACTIVE_WALLPAPER_ID],
                activeCaption = prefs[Keys.ACTIVE_CAPTION],
                lastSyncedAtMs = prefs[Keys.LAST_SYNCED_AT_MS] ?: 0L,
                autoUpdateEnabled = prefs[Keys.AUTO_UPDATE_ENABLED] ?: true,
                wifiOnlyDownloads = prefs[Keys.WIFI_ONLY_DOWNLOADS] ?: false,
                reportedIds = prefs[Keys.REPORTED_IDS] ?: emptySet()
            )
        }

    val activeVideoPathFlow: Flow<String?> = preferencesFlow.map { it.activeVideoPath }

    suspend fun snapshot(): WallpaperPrefsSnapshot = preferencesFlow.first()

    suspend fun setActiveWallpaper(
        videoPath: String,
        wallpaperId: String,
        caption: String?
    ) {
        context.wallpaperDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_VIDEO_PATH] = videoPath
            prefs[Keys.ACTIVE_WALLPAPER_ID] = wallpaperId
            if (!caption.isNullOrBlank()) {
                prefs[Keys.ACTIVE_CAPTION] = caption
            }
            prefs[Keys.LAST_SYNCED_AT_MS] = System.currentTimeMillis()
        }
    }

    suspend fun setAutoUpdateEnabled(enabled: Boolean) {
        context.wallpaperDataStore.edit { prefs ->
            prefs[Keys.AUTO_UPDATE_ENABLED] = enabled
        }
    }

    suspend fun setWifiOnlyDownloads(wifiOnly: Boolean) {
        context.wallpaperDataStore.edit { prefs ->
            prefs[Keys.WIFI_ONLY_DOWNLOADS] = wifiOnly
        }
    }

    suspend fun markReported(wallpaperId: String) {
        context.wallpaperDataStore.edit { prefs ->
            val updated = (prefs[Keys.REPORTED_IDS] ?: emptySet()) + wallpaperId
            prefs[Keys.REPORTED_IDS] = updated
        }
    }
}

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
import com.wallsync.livewallpaper.data.model.WallpaperItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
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
    val reportedIds: Set<String>,
    val localWallpapers: List<WallpaperItem>
)

class WallpaperPreferences(private val context: Context) {

    private val mirrorPrefs by lazy {
        context.getSharedPreferences(Constants.MIRROR_PREFS_NAME, Context.MODE_PRIVATE)
    }

    private object Keys {
        val ACTIVE_VIDEO_PATH = stringPreferencesKey("active_video_path")
        val ACTIVE_WALLPAPER_ID = stringPreferencesKey("active_wallpaper_id")
        val ACTIVE_CAPTION = stringPreferencesKey("active_caption")
        val LAST_SYNCED_AT_MS = longPreferencesKey("last_synced_at_ms")
        val AUTO_UPDATE_ENABLED = booleanPreferencesKey("auto_update_enabled")
        val WIFI_ONLY_DOWNLOADS = booleanPreferencesKey("wifi_only_downloads")
        val REPORTED_IDS = stringSetPreferencesKey("reported_wallpaper_ids")
        val LOCAL_WALLPAPERS_JSON = stringPreferencesKey("local_wallpapers_json")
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
            val locals = decodeLocalWallpapers(prefs[Keys.LOCAL_WALLPAPERS_JSON])
                .filter { item ->
                    val rawPath = item.localFilePath()
                    rawPath != null && File(rawPath).let { it.exists() && it.length() > 0L }
                }

            WallpaperPrefsSnapshot(
                activeVideoPath = prefs[Keys.ACTIVE_VIDEO_PATH]
                    ?: mirrorPrefs.getString(Constants.MIRROR_KEY_ACTIVE_PATH, null),
                activeWallpaperId = prefs[Keys.ACTIVE_WALLPAPER_ID]
                    ?: mirrorPrefs.getString(Constants.MIRROR_KEY_ACTIVE_ID, null),
                activeCaption = prefs[Keys.ACTIVE_CAPTION]
                    ?: mirrorPrefs.getString(Constants.MIRROR_KEY_ACTIVE_CAPTION, null),
                lastSyncedAtMs = prefs[Keys.LAST_SYNCED_AT_MS] ?: 0L,
                autoUpdateEnabled = prefs[Keys.AUTO_UPDATE_ENABLED] ?: true,
                wifiOnlyDownloads = prefs[Keys.WIFI_ONLY_DOWNLOADS] ?: false,
                reportedIds = prefs[Keys.REPORTED_IDS] ?: emptySet(),
                localWallpapers = locals
            )
        }

    val activeVideoPathFlow: Flow<String?> = preferencesFlow.map { it.activeVideoPath }

    /**
     * Fast synchronous read for WallpaperService.onSurfaceCreated() so the engine
     * binds ExoPlayer directly to the saved video without waiting on async DataStore I/O.
     */
    fun getActiveVideoPathSync(): String? {
        return mirrorPrefs.getString(Constants.MIRROR_KEY_ACTIVE_PATH, null)
    }

    suspend fun snapshot(): WallpaperPrefsSnapshot = preferencesFlow.first()

    suspend fun setActiveWallpaper(
        videoPath: String,
        wallpaperId: String,
        caption: String?
    ) {
        val cleanCaption = caption?.trim().orEmpty()
        // Commit synchronous mirror first so WallpaperService sees it immediately even on cold start.
        mirrorPrefs.edit()
            .putString(Constants.MIRROR_KEY_ACTIVE_PATH, videoPath)
            .putString(Constants.MIRROR_KEY_ACTIVE_ID, wallpaperId)
            .putString(Constants.MIRROR_KEY_ACTIVE_CAPTION, cleanCaption)
            .commit()

        context.wallpaperDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_VIDEO_PATH] = videoPath
            prefs[Keys.ACTIVE_WALLPAPER_ID] = wallpaperId
            prefs[Keys.ACTIVE_CAPTION] = cleanCaption
            prefs[Keys.LAST_SYNCED_AT_MS] = System.currentTimeMillis()
        }
    }

    suspend fun clearActiveWallpaperIfMatches(wallpaperId: String) {
        val currentId = mirrorPrefs.getString(Constants.MIRROR_KEY_ACTIVE_ID, null)
        if (currentId == wallpaperId) {
            mirrorPrefs.edit()
                .remove(Constants.MIRROR_KEY_ACTIVE_PATH)
                .remove(Constants.MIRROR_KEY_ACTIVE_ID)
                .remove(Constants.MIRROR_KEY_ACTIVE_CAPTION)
                .commit()
        }
        context.wallpaperDataStore.edit { prefs ->
            if (prefs[Keys.ACTIVE_WALLPAPER_ID] == wallpaperId) {
                prefs.remove(Keys.ACTIVE_VIDEO_PATH)
                prefs.remove(Keys.ACTIVE_WALLPAPER_ID)
                prefs.remove(Keys.ACTIVE_CAPTION)
            }
        }
    }

    suspend fun saveLocalWallpaper(item: WallpaperItem) {
        context.wallpaperDataStore.edit { prefs ->
            val current = decodeLocalWallpapers(prefs[Keys.LOCAL_WALLPAPERS_JSON])
                .filterNot { it.id == item.id }
            val updated = (listOf(item) + current).take(30)
            prefs[Keys.LOCAL_WALLPAPERS_JSON] = encodeLocalWallpapers(updated)
        }
    }

    suspend fun removeLocalWallpaper(wallpaperId: String) {
        context.wallpaperDataStore.edit { prefs ->
            val updated = decodeLocalWallpapers(prefs[Keys.LOCAL_WALLPAPERS_JSON])
                .filterNot { it.id == wallpaperId }
            prefs[Keys.LOCAL_WALLPAPERS_JSON] = encodeLocalWallpapers(updated)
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

    private fun WallpaperItem.localFilePath(): String? {
        return when {
            videoUrl.startsWith("file://") -> videoUrl.removePrefix("file://")
            videoUrl.startsWith("/") -> videoUrl
            else -> null
        }
    }

    private fun encodeLocalWallpapers(items: List<WallpaperItem>): String {
        val array = JSONArray()
        items.forEach { item ->
            val obj = JSONObject().apply {
                put("id", item.id)
                put("videoUrl", item.videoUrl)
                put("uploadedBy", item.uploadedBy)
                put("timestamp", item.timestamp)
                put("caption", item.caption)
                put("fileName", item.fileName)
                put("mimeType", item.mimeType)
                put("durationMs", item.durationMs)
                put("fileSizeBytes", item.fileSizeBytes)
            }
            array.put(obj)
        }
        return array.toString()
    }

    private fun decodeLocalWallpapers(raw: String?): List<WallpaperItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val url = obj.optString("videoUrl")
                    if (url.isBlank()) continue
                    add(
                        WallpaperItem(
                            id = obj.optString("id"),
                            videoUrl = url,
                            uploadedBy = obj.optString("uploadedBy", "local"),
                            timestamp = obj.optLong("timestamp", 0L),
                            caption = obj.optString("caption"),
                            fileName = obj.optString("fileName"),
                            mimeType = obj.optString("mimeType", "video/mp4"),
                            durationMs = obj.optLong("durationMs", 0L),
                            fileSizeBytes = obj.optLong("fileSizeBytes", 0L),
                            status = "local"
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}

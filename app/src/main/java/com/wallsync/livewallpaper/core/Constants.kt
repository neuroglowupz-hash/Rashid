package com.wallsync.livewallpaper.core

object Constants {
    const val FCM_TOPIC_GLOBAL = "global_live_wallpapers"
    const val NOTIFICATION_CHANNEL_ID = "wallpaper_updates"
    const val NOTIFICATION_ID_WALLPAPER_UPDATE = 4102

    // Client-side upload validation limits
    const val MAX_VIDEO_DURATION_MS = 15_000L
    const val MAX_VIDEO_SIZE_BYTES = 20L * 1024L * 1024L // 20 MB
    val ALLOWED_VIDEO_MIME_TYPES = setOf("video/mp4", "video/webm")

    // Firestore collections & Storage paths
    const val COLLECTION_WALLPAPERS = "wallpapers"
    const val COLLECTION_REPORTS = "reports"
    const val STORAGE_WALLPAPERS_PREFIX = "wallpapers"

    // Local cache directory inside app-private filesDir
    const val CACHE_DIR_NAME = "wallpapers"
    const val MAX_RETAINED_VIDEOS = 2

    // Local broadcast emitted after DataStore active video path changes
    const val ACTION_WALLPAPER_UPDATED = "com.wallsync.livewallpaper.ACTION_WALLPAPER_UPDATED"
    const val EXTRA_VIDEO_PATH = "extra_video_path"
    const val EXTRA_WALLPAPER_ID = "extra_wallpaper_id"

    // WorkManager unique work name & input data keys
    const val UNIQUE_SYNC_WORK_NAME = "wallsync_download_latest"
    const val KEY_WALLPAPER_ID = "wallpaper_id"
    const val KEY_VIDEO_URL = "video_url"
    const val KEY_CAPTION = "caption"
    const val KEY_FILE_NAME = "file_name"
    const val KEY_FORCE_MANUAL = "force_manual"
}

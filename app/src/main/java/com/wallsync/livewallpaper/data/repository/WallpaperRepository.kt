package com.wallsync.livewallpaper.data.repository

import com.wallsync.livewallpaper.core.ValidatedVideo
import com.wallsync.livewallpaper.data.model.WallpaperItem
import kotlinx.coroutines.flow.Flow

interface WallpaperRepository {
    val isFirebaseConfigured: Boolean

    /**
     * Real-time stream of recent community live wallpapers ordered newest-first.
     */
    fun observeFeed(limit: Long = 40): Flow<List<WallpaperItem>>

    /**
     * Real-time stream of only the latest uploaded wallpaper (used for auto-sync while app is open).
     */
    fun observeLatest(): Flow<WallpaperItem?>

    /**
     * Ensures the current user has an anonymous Firebase Auth session.
     */
    suspend fun ensureAnonymousSignIn(): String

    /**
     * Uploads a validated video to Storage and writes metadata to Firestore.
     */
    suspend fun uploadWallpaper(
        video: ValidatedVideo,
        caption: String,
        onProgress: (Float) -> Unit
    ): WallpaperItem

    /**
     * Writes a moderation report document for the given wallpaper.
     */
    suspend fun reportWallpaper(
        wallpaperId: String,
        reason: String
    )
}

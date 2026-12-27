package com.wallsync.livewallpaper.data.model

data class WallpaperItem(
    val id: String = "",
    val videoUrl: String = "",
    val uploadedBy: String = "",
    val timestamp: Long = 0L,
    val caption: String = "",
    val fileName: String = "",
    val mimeType: String = "video/mp4",
    val durationMs: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val reportCount: Int = 0,
    val status: String = "active"
) {
    val shortUploaderId: String
        get() = when {
            uploadedBy.isBlank() -> "anon"
            uploadedBy.length <= 8 -> uploadedBy
            else -> uploadedBy.take(6)
        }
}

sealed interface UploadState {
    data object Idle : UploadState
    data class Validating(val message: String = "Checking video…") : UploadState
    data class Uploading(val progress: Float, val statusLabel: String) : UploadState
    data class Success(val item: WallpaperItem) : UploadState
    data class Error(val message: String) : UploadState
}

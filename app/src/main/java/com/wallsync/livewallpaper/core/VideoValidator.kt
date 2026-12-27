package com.wallsync.livewallpaper.core

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

data class ValidatedVideo(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val width: Int,
    val height: Int
) {
    val extension: String
        get() = when {
            mimeType.equals("video/webm", ignoreCase = true) -> "webm"
            else -> "mp4"
        }

    val formattedDuration: String
        get() = formatDuration(durationMs)

    val formattedSize: String
        get() = formatFileSize(fileSizeBytes)

    companion object {
        fun formatDuration(ms: Long): String {
            val totalSeconds = (ms / 1000.0)
            return String.format(Locale.US, "%.1fs", totalSeconds)
        }

        fun formatFileSize(bytes: Long): String {
            val mb = bytes / (1024.0 * 1024.0)
            return if (mb >= 1.0) {
                String.format(Locale.US, "%.1f MB", mb)
            } else {
                val kb = bytes / 1024.0
                String.format(Locale.US, "%.0f KB", kb)
            }
        }
    }
}

sealed interface VideoValidationResult {
    data class Valid(val video: ValidatedVideo) : VideoValidationResult
    data class Invalid(val reason: String) : VideoValidationResult
}

object VideoValidator {

    /**
     * Pure validation rule shared by runtime checks and unit tests.
     */
    fun checkConstraints(
        mimeType: String?,
        durationMs: Long,
        fileSizeBytes: Long
    ): String? {
        if (mimeType == null || mimeType.lowercase(Locale.US) !in Constants.ALLOWED_VIDEO_MIME_TYPES) {
            return "Only MP4 and WebM videos are supported."
        }
        if (fileSizeBytes <= 0L) {
            return "Could not determine video file size."
        }
        if (fileSizeBytes > Constants.MAX_VIDEO_SIZE_BYTES) {
            val actualMb = ValidatedVideo.formatFileSize(fileSizeBytes)
            return "Video is $actualMb. Maximum allowed size is 20 MB."
        }
        if (durationMs <= 0L) {
            return "Could not read video duration."
        }
        if (durationMs > Constants.MAX_VIDEO_DURATION_MS) {
            val actualSec = ValidatedVideo.formatDuration(durationMs)
            return "Video is $actualSec long. Maximum allowed duration is 15 seconds."
        }
        return null
    }

    suspend fun validate(context: Context, uri: Uri): VideoValidationResult =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri)
            val (displayName, reportedSize) = queryDisplayNameAndSize(context, uri)

            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val durationMs = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                val width = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    ?.toIntOrNull() ?: 0
                val height = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    ?.toIntOrNull() ?: 0
                val effectiveSize = if (reportedSize > 0L) {
                    reportedSize
                } else {
                    resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
                }
                val resolvedMime = mimeType
                    ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                    ?: inferMimeFromName(displayName)

                val error = checkConstraints(resolvedMime, durationMs, effectiveSize)
                if (error != null) {
                    VideoValidationResult.Invalid(error)
                } else {
                    VideoValidationResult.Valid(
                        ValidatedVideo(
                            uri = uri,
                            displayName = displayName,
                            mimeType = resolvedMime!!,
                            durationMs = durationMs,
                            fileSizeBytes = effectiveSize,
                            width = width,
                            height = height
                        )
                    )
                }
            } catch (e: Exception) {
                VideoValidationResult.Invalid("Unable to inspect video: ${e.localizedMessage ?: "unsupported format"}")
            } finally {
                runCatching { retriever.release() }
            }
        }

    private fun queryDisplayNameAndSize(context: Context, uri: Uri): Pair<String, Long> {
        var name = "wallpaper_${System.currentTimeMillis()}.mp4"
        var size = -1L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        name = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        }
        return name to size
    }

    private fun inferMimeFromName(name: String): String? {
        return when {
            name.endsWith(".webm", ignoreCase = true) -> "video/webm"
            name.endsWith(".mp4", ignoreCase = true) -> "video/mp4"
            else -> null
        }
    }
}

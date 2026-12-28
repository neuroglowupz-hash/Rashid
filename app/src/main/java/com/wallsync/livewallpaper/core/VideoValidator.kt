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
    val height: Int,
    /**
     * Null when the video meets community cloud upload rules (MP4/WebM, <= 15s, <= 20 MB).
     * Non-null explains why cloud broadcasting is disabled while local wallpaper use still works!
     */
    val cloudIneligibleReason: String? = null
) {
    val isCloudEligible: Boolean
        get() = cloudIneligibleReason == null

    val extension: String
        get() = when {
            mimeType.contains("webm", ignoreCase = true) || displayName.endsWith(".webm", true) -> "webm"
            mimeType.contains("quicktime", ignoreCase = true) || displayName.endsWith(".mov", true) -> "mov"
            mimeType.contains("matroska", ignoreCase = true) || displayName.endsWith(".mkv", true) -> "mkv"
            mimeType.contains("3gpp", ignoreCase = true) || displayName.endsWith(".3gp", true) -> "3gp"
            else -> "mp4"
        }

    val formattedDuration: String
        get() = if (durationMs > 0L) formatDuration(durationMs) else "Auto"

    val formattedSize: String
        get() = if (fileSizeBytes > 0L) formatFileSize(fileSizeBytes) else "Auto"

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
     * Pure cloud-upload constraint check shared by runtime checks and unit tests.
     * Local wallpapers bypass these limits so users can set any video from their phone.
     */
    fun checkConstraints(
        mimeType: String?,
        durationMs: Long,
        fileSizeBytes: Long
    ): String? {
        if (mimeType == null || mimeType.lowercase(Locale.US) !in Constants.ALLOWED_VIDEO_MIME_TYPES) {
            return "Cloud upload supports MP4/WebM only (still works locally!)."
        }
        if (fileSizeBytes <= 0L) {
            return "Could not verify file size for cloud upload (still works locally!)."
        }
        if (fileSizeBytes > Constants.MAX_VIDEO_SIZE_BYTES) {
            val actualMb = ValidatedVideo.formatFileSize(fileSizeBytes)
            return "Video is $actualMb (cloud max is 20 MB — still works locally!)."
        }
        if (durationMs <= 0L) {
            return "Could not verify duration for cloud upload (still works locally!)."
        }
        if (durationMs > Constants.MAX_VIDEO_DURATION_MS) {
            val actualSec = ValidatedVideo.formatDuration(durationMs)
            return "Video is $actualSec (cloud max is 15s — still works locally!)."
        }
        return null
    }

    /**
     * Inspects a picked video URI permissively so local wallpapers ALWAYS load even when
     * they exceed cloud limits, use .mov/.mkv, or come from providers lacking size/duration metadata.
     */
    suspend fun validate(context: Context, uri: Uri): VideoValidationResult =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val mimeType = runCatching { resolver.getType(uri) }.getOrNull()
            val (displayName, reportedSize) = queryDisplayNameAndSize(context, uri)

            var durationMs = 0L
            var width = 0
            var height = 0
            var metaMime: String? = null

            val retriever = MediaMetadataRetriever()
            try {
                val configured = runCatching {
                    retriever.setDataSource(context, uri)
                }.isSuccess || runCatching {
                    resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                        if (afd.declaredLength >= 0L) {
                            retriever.setDataSource(afd.fileDescriptor, afd.startOffset, afd.declaredLength)
                        } else {
                            retriever.setDataSource(afd.fileDescriptor)
                        }
                    } != null
                }.getOrDefault(false)

                if (configured) {
                    durationMs = retriever
                        .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                    width = retriever
                        .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                        ?.toIntOrNull() ?: 0
                    height = retriever
                        .extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                        ?.toIntOrNull() ?: 0
                    metaMime = retriever
                        .extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                }
            } finally {
                runCatching { retriever.release() }
            }

            val effectiveSize = if (reportedSize > 0L) {
                reportedSize
            } else {
                runCatching {
                    resolver.openAssetFileDescriptor(uri, "r")?.use {
                        val len = it.length
                        if (len > 0L) len else 0L
                    } ?: 0L
                }.getOrDefault(0L)
            }

            // Confirm the stream is actually readable before accepting the URI.
            val canOpenStream = runCatching {
                resolver.openInputStream(uri)?.use { true } ?: false
            }.getOrDefault(false)

            if (!canOpenStream) {
                return@withContext VideoValidationResult.Invalid(
                    "Could not open this video file. Try selecting it via Browse Files."
                )
            }

            val resolvedMime = mimeType
                ?: metaMime
                ?: inferMimeFromName(displayName)
                ?: "video/mp4"

            val cloudError = checkConstraints(resolvedMime, durationMs, effectiveSize)

            VideoValidationResult.Valid(
                ValidatedVideo(
                    uri = uri,
                    displayName = displayName,
                    mimeType = resolvedMime,
                    durationMs = durationMs,
                    fileSizeBytes = effectiveSize,
                    width = width,
                    height = height,
                    cloudIneligibleReason = cloudError
                )
            )
        }

    private fun queryDisplayNameAndSize(context: Context, uri: Uri): Pair<String, Long> {
        var name = "Local_Wallpaper_${System.currentTimeMillis() % 10000}.mp4"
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
            name.endsWith(".mov", ignoreCase = true) -> "video/quicktime"
            name.endsWith(".mkv", ignoreCase = true) -> "video/x-matroska"
            name.endsWith(".3gp", ignoreCase = true) -> "video/3gpp"
            else -> null
        }
    }
}

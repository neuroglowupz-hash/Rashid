package com.wallsync.livewallpaper.core

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Manages internal app-private video storage under filesDir/wallpapers/ with atomic
 * `.part` file writes and automatic cleanup of stale cached videos.
 */
class VideoCacheManager(private val context: Context) {

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    val cacheDir: File
        get() = File(context.filesDir, Constants.CACHE_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    fun sanitizeFileName(raw: String, fallbackId: String): String {
        val clean = raw.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val ext = when {
            clean.endsWith(".webm", ignoreCase = true) -> "webm"
            clean.endsWith(".mp4", ignoreCase = true) -> "mp4"
            else -> "mp4"
        }
        val safeId = fallbackId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank {
            System.currentTimeMillis().toString()
        }
        return "wp_${safeId}.$ext"
    }

    fun findCachedFile(wallpaperId: String, fileName: String? = null): File? {
        val candidates = listOfNotNull(
            fileName?.let { File(cacheDir, sanitizeFileName(it, wallpaperId)) },
            File(cacheDir, sanitizeFileName("video.mp4", wallpaperId)),
            File(cacheDir, sanitizeFileName("video.webm", wallpaperId))
        )
        return candidates.firstOrNull { it.exists() && it.length() > 0L }
    }

    /**
     * Downloads a remote wallpaper video atomically to internal storage and prunes old files.
     */
    suspend fun downloadVideo(
        wallpaperId: String,
        videoUrl: String,
        suggestedFileName: String?
    ): File = withContext(Dispatchers.IO) {
        val targetName = sanitizeFileName(suggestedFileName ?: "video.mp4", wallpaperId)
        val targetFile = File(cacheDir, targetName)
        if (targetFile.exists() && targetFile.length() > 0L) {
            pruneOldVideos(keepFile = targetFile)
            return@withContext targetFile
        }

        val tempFile = File(cacheDir, "$targetName.part")
        if (tempFile.exists()) tempFile.delete()

        val request = Request.Builder().url(videoUrl).build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Download failed with HTTP ${response.code}")
            }
            val body = response.body ?: throw IOException("Empty response body")
            val contentLength = body.contentLength()
            if (contentLength > Constants.MAX_VIDEO_SIZE_BYTES + (2 * 1024 * 1024)) {
                throw IOException("Remote video exceeds size safety limit")
            }

            body.byteStream().use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        total += read
                        if (total > Constants.MAX_VIDEO_SIZE_BYTES + (2 * 1024 * 1024)) {
                            throw IOException("Downloaded stream exceeded size limit")
                        }
                        output.write(buffer, 0, read)
                    }
                    output.fd.sync()
                }
            }
        }

        if (!tempFile.exists() || tempFile.length() == 0L) {
            tempFile.delete()
            throw IOException("Downloaded video file is empty")
        }

        if (targetFile.exists()) targetFile.delete()
        if (!tempFile.renameTo(targetFile)) {
            tempFile.copyTo(targetFile, overwrite = true)
            tempFile.delete()
        }

        pruneOldVideos(keepFile = targetFile)
        targetFile
    }

    /**
     * Copies a locally picked gallery video into internal storage so the user can test
     * DynamicLiveWallpaperService immediately (even without Firebase configured).
     */
    suspend fun copyLocalVideo(
        uri: Uri,
        wallpaperId: String,
        extension: String
    ): File = withContext(Dispatchers.IO) {
        val targetFile = File(cacheDir, sanitizeFileName("local.$extension", wallpaperId))
        val tempFile = File(cacheDir, "${targetFile.name}.part")
        if (tempFile.exists()) tempFile.delete()

        val input = context.contentResolver.openInputStream(uri)
            ?: throw IOException("Unable to open selected video")

        input.use { stream ->
            FileOutputStream(tempFile).use { output ->
                stream.copyTo(output, bufferSize = 16 * 1024)
                output.fd.sync()
            }
        }

        if (targetFile.exists()) targetFile.delete()
        if (!tempFile.renameTo(targetFile)) {
            tempFile.copyTo(targetFile, overwrite = true)
            tempFile.delete()
        }

        pruneOldVideos(keepFile = targetFile)
        targetFile
    }

    /**
     * Keeps only the newly active video plus the most recent previous video (as rollback safety),
     * and deletes any orphaned `.part` temp files.
     */
    fun pruneOldVideos(keepFile: File? = null) {
        val files = cacheDir.listFiles()?.toList().orEmpty()
        files.filter { it.name.endsWith(".part") }.forEach { it.delete() }

        val videos = files
            .filter { !it.name.endsWith(".part") && it.isFile }
            .sortedByDescending { it.lastModified() }

        val keepSet = mutableSetOf<String>()
        keepFile?.let { keepSet.add(it.absolutePath) }

        for (file in videos) {
            if (keepSet.size >= Constants.MAX_RETAINED_VIDEOS) break
            keepSet.add(file.absolutePath)
        }

        videos.filterNot { it.absolutePath in keepSet }.forEach { it.delete() }
    }

    fun totalCacheSizeBytes(): Long {
        return cacheDir.listFiles()
            ?.filter { it.isFile }
            ?.sumOf { it.length() } ?: 0L
    }

    fun clearAll(): Boolean {
        return cacheDir.listFiles()?.all { it.delete() } ?: true
    }
}

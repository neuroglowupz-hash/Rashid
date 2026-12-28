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
 * Manages app-private video storage:
 * - [cacheDir] (`filesDir/wallpapers/`) stores remote community downloads and auto-prunes old items.
 * - [localDir] (`filesDir/local_wallpapers/`) stores user-added local wallpapers and is never auto-pruned.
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

    val localDir: File
        get() = File(context.filesDir, Constants.LOCAL_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    fun sanitizeFileName(raw: String, fallbackId: String): String {
        val clean = raw.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val ext = when {
            clean.endsWith(".webm", ignoreCase = true) -> "webm"
            clean.endsWith(".mov", ignoreCase = true) -> "mov"
            clean.endsWith(".mkv", ignoreCase = true) -> "mkv"
            clean.endsWith(".3gp", ignoreCase = true) -> "3gp"
            else -> "mp4"
        }
        val safeId = fallbackId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank {
            System.currentTimeMillis().toString()
        }
        return "wp_${safeId}.$ext"
    }

    /**
     * Downloads a remote wallpaper video atomically to internal cache and prunes old remote files.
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
     * Copies a user-picked video into the persistent [localDir] so it is never deleted by
     * remote cache cleanup and always plays reliably after process restarts or reboots.
     */
    suspend fun copyToLocalLibrary(
        uri: Uri,
        wallpaperId: String,
        extension: String
    ): File = withContext(Dispatchers.IO) {
        copyUriToDirectory(
            uri = uri,
            directory = localDir,
            fileName = sanitizeFileName("local.$extension", wallpaperId)
        )
    }

    /**
     * Copies a cloud-published video into the remote cache for instant local playback.
     */
    suspend fun copyLocalVideo(
        uri: Uri,
        wallpaperId: String,
        extension: String
    ): File = withContext(Dispatchers.IO) {
        val file = copyUriToDirectory(
            uri = uri,
            directory = cacheDir,
            fileName = sanitizeFileName("video.$extension", wallpaperId)
        )
        pruneOldVideos(keepFile = file)
        file
    }

    private fun copyUriToDirectory(
        uri: Uri,
        directory: File,
        fileName: String
    ): File {
        val targetFile = File(directory, fileName)
        val tempFile = File(directory, "$fileName.part")
        if (tempFile.exists()) tempFile.delete()

        val resolver = context.contentResolver
        val input = resolver.openInputStream(uri)
            ?: throw IOException("Unable to read the selected video. Try Browse Files.")

        input.use { stream ->
            FileOutputStream(tempFile).use { output ->
                stream.copyTo(output, bufferSize = 32 * 1024)
                output.flush()
                runCatching { output.fd.sync() }
            }
        }

        if (!tempFile.exists() || tempFile.length() == 0L) {
            tempFile.delete()
            throw IOException("Selected video copied as an empty file.")
        }

        if (targetFile.exists()) targetFile.delete()
        if (!tempFile.renameTo(targetFile)) {
            tempFile.copyTo(targetFile, overwrite = true)
            tempFile.delete()
        }
        return targetFile
    }

    fun deleteFileIfExists(pathOrUri: String?) {
        if (pathOrUri.isNullOrBlank()) return
        val path = pathOrUri.removePrefix("file://")
        runCatching {
            val file = File(path)
            if (file.exists() && file.absolutePath.startsWith(context.filesDir.absolutePath)) {
                file.delete()
            }
        }
    }

    /**
     * Prunes only the remote cache directory; user-added local wallpapers in [localDir] are kept.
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

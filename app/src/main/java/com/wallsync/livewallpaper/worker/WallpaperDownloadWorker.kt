package com.wallsync.livewallpaper.worker

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.wallsync.livewallpaper.MainActivity
import com.wallsync.livewallpaper.R
import com.wallsync.livewallpaper.core.Constants
import com.wallsync.livewallpaper.core.VideoCacheManager
import com.wallsync.livewallpaper.core.WallpaperActivationHelper
import com.wallsync.livewallpaper.core.WallpaperPreferences
import java.util.concurrent.TimeUnit

class WallpaperDownloadWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val wallpaperId = inputData.getString(Constants.KEY_WALLPAPER_ID).orEmpty()
        val videoUrl = inputData.getString(Constants.KEY_VIDEO_URL).orEmpty()
        val caption = inputData.getString(Constants.KEY_CAPTION)
        val fileName = inputData.getString(Constants.KEY_FILE_NAME)
        val forceManual = inputData.getBoolean(Constants.KEY_FORCE_MANUAL, false)

        if (wallpaperId.isBlank() || videoUrl.isBlank()) {
            return Result.failure()
        }

        val prefs = WallpaperPreferences(applicationContext)
        val snapshot = prefs.snapshot()

        if (!forceManual && !snapshot.autoUpdateEnabled) {
            return Result.success()
        }

        if (!forceManual && snapshot.activeWallpaperId == wallpaperId) {
            val existing = snapshot.activeVideoPath
            if (!existing.isNullOrBlank() && java.io.File(existing).exists()) {
                return Result.success()
            }
        }

        return try {
            val cacheManager = VideoCacheManager(applicationContext)
            val downloadedFile = cacheManager.downloadVideo(
                wallpaperId = wallpaperId,
                videoUrl = videoUrl,
                suggestedFileName = fileName
            )

            prefs.setActiveWallpaper(
                videoPath = downloadedFile.absolutePath,
                wallpaperId = wallpaperId,
                caption = caption
            )

            WallpaperActivationHelper.notifyWallpaperUpdated(
                context = applicationContext,
                videoPath = downloadedFile.absolutePath,
                wallpaperId = wallpaperId
            )

            if (!forceManual) {
                showSyncNotification(caption)
            }

            Result.success(
                workDataOf(
                    Constants.EXTRA_VIDEO_PATH to downloadedFile.absolutePath,
                    Constants.EXTRA_WALLPAPER_ID to wallpaperId
                )
            )
        } catch (e: Exception) {
            if (runAttemptCount < 3) {
                Result.retry()
            } else {
                Result.failure(workDataOf("error" to (e.localizedMessage ?: "Download failed")))
            }
        }
    }

    private fun showSyncNotification(caption: String?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val bodyText = if (!caption.isNullOrBlank()) {
            "Applied: $caption"
        } else {
            "A new community live wallpaper is now active."
        }

        val notification = NotificationCompat.Builder(
            applicationContext,
            Constants.NOTIFICATION_CHANNEL_ID
        )
            .setSmallIcon(R.drawable.ic_notification_wallpaper)
            .setContentTitle("Live wallpaper updated")
            .setContentText(bodyText)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(applicationContext)
                .notify(Constants.NOTIFICATION_ID_WALLPAPER_UPDATE, notification)
        }
    }

    companion object {
        fun enqueue(
            context: Context,
            wallpaperId: String,
            videoUrl: String,
            caption: String?,
            fileName: String?,
            wifiOnly: Boolean,
            forceManual: Boolean
        ) {
            val networkType = if (wifiOnly && !forceManual) {
                NetworkType.UNMETERED
            } else {
                NetworkType.CONNECTED
            }

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(networkType)
                .setRequiresStorageNotLow(true)
                .build()

            val request = OneTimeWorkRequestBuilder<WallpaperDownloadWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    30,
                    TimeUnit.SECONDS
                )
                .setInputData(
                    workDataOf(
                        Constants.KEY_WALLPAPER_ID to wallpaperId,
                        Constants.KEY_VIDEO_URL to videoUrl,
                        Constants.KEY_CAPTION to caption,
                        Constants.KEY_FILE_NAME to fileName,
                        Constants.KEY_FORCE_MANUAL to forceManual
                    )
                )
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                if (forceManual) "${Constants.UNIQUE_SYNC_WORK_NAME}_manual_$wallpaperId" else Constants.UNIQUE_SYNC_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}

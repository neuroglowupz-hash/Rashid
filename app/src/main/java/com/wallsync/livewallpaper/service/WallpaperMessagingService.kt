package com.wallsync.livewallpaper.service

import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.wallsync.livewallpaper.core.Constants
import com.wallsync.livewallpaper.core.WallpaperPreferences
import com.wallsync.livewallpaper.worker.WallpaperDownloadWorker
import kotlinx.coroutines.runBlocking

/**
 * Receives FCM data messages broadcast to the global topic and schedules
 * [WallpaperDownloadWorker] to download and hot-swap the live wallpaper reliably,
 * even while the device is in Doze mode.
 */
class WallpaperMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        // Re-assert topic membership whenever Firebase rotates the registration token.
        runCatching {
            FirebaseMessaging.getInstance().subscribeToTopic(Constants.FCM_TOPIC_GLOBAL)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)

        val data = message.data
        val wallpaperId = data["wallpaperId"] ?: return
        val videoUrl = data["videoUrl"] ?: return
        val caption = data["caption"]
        val fileName = data["fileName"]

        // FCM guarantees a brief background execution window for onMessageReceived;
        // reading DataStore synchronously here avoids dropping the enqueue before return.
        val prefs = runCatching {
            runBlocking { WallpaperPreferences(applicationContext).snapshot() }
        }.getOrNull() ?: return

        if (!prefs.autoUpdateEnabled) return

        WallpaperDownloadWorker.enqueue(
            context = applicationContext,
            wallpaperId = wallpaperId,
            videoUrl = videoUrl,
            caption = caption,
            fileName = fileName,
            wifiOnly = prefs.wifiOnlyDownloads,
            forceManual = false
        )
    }
}

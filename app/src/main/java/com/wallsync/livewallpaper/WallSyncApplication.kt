package com.wallsync.livewallpaper

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import com.google.firebase.messaging.FirebaseMessaging
import com.wallsync.livewallpaper.core.Constants
import com.wallsync.livewallpaper.core.FirebaseAvailability

class WallSyncApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        if (FirebaseAvailability.isConfigured(this)) {
            runCatching {
                FirebaseMessaging.getInstance()
                    .subscribeToTopic(Constants.FCM_TOPIC_GLOBAL)
            }
        }
    }

    /**
     * Global Coil ImageLoader with [VideoFrameDecoder] enabled so the community feed
     * renders crisp thumbnail frames directly from MP4/WebM URLs.
     */
    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(VideoFrameDecoder.Factory())
            }
            .crossfade(true)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                Constants.NOTIFICATION_CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_description)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }
}

package com.wallsync.livewallpaper.core

import android.content.Context
import com.google.firebase.FirebaseApp
import com.wallsync.livewallpaper.BuildConfig

/**
 * Safely checks whether Firebase has a valid configuration (google-services.json)
 * so the app never crashes when installed from a CI build before Firebase is linked.
 */
object FirebaseAvailability {
    @Volatile
    private var cachedAvailability: Boolean? = null

    fun isConfigured(context: Context): Boolean {
        cachedAvailability?.let { return it }
        if (!BuildConfig.FIREBASE_CONFIGURED) {
            cachedAvailability = false
            return false
        }
        val available = runCatching {
            FirebaseApp.getApps(context).isNotEmpty() || FirebaseApp.initializeApp(context) != null
        }.getOrDefault(false)
        cachedAvailability = available
        return available
    }
}

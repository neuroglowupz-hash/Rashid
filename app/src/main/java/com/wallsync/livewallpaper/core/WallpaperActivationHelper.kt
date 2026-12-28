package com.wallsync.livewallpaper.core

import android.app.Activity
import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import com.wallsync.livewallpaper.service.DynamicLiveWallpaperService

object WallpaperActivationHelper {

    fun serviceComponent(context: Context): ComponentName {
        return ComponentName(context, DynamicLiveWallpaperService::class.java)
    }

    /**
     * Unwraps [ContextWrapper] chains to find the hosting [Activity], if available.
     * Launching wallpaper intents from an Activity context avoids silent blocks on OEM skins.
     */
    tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    /**
     * Returns true when [DynamicLiveWallpaperService] is currently set as the active live wallpaper.
     */
    fun isServiceActive(context: Context): Boolean {
        return runCatching {
            val info = WallpaperManager.getInstance(context).wallpaperInfo
            info?.component == serviceComponent(context)
        }.getOrDefault(false)
    }

    /**
     * Opens the system live wallpaper preview directly targeting [DynamicLiveWallpaperService].
     * Falls back to [WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER] and then
     * [Intent.ACTION_SET_WALLPAPER] on restricted OEM builds.
     */
    fun launchLiveWallpaperPicker(context: Context): Boolean {
        val activity = context.findActivity()
        val launcherContext: Context = activity ?: context.applicationContext
        val needsNewTask = activity == null

        val directIntent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
            putExtra(
                WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                serviceComponent(launcherContext)
            )
            if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        if (tryStart(launcherContext, directIntent)) return true

        val chooserIntent = Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER).apply {
            if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (tryStart(launcherContext, chooserIntent)) return true

        val genericIntent = Intent(Intent.ACTION_SET_WALLPAPER).apply {
            if (needsNewTask) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return tryStart(launcherContext, genericIntent)
    }

    private fun tryStart(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Notifies any active [DynamicLiveWallpaperService.VideoWallpaperEngine] instance immediately
     * so hot-swap happens without waiting for disk polling.
     */
    fun notifyWallpaperUpdated(
        context: Context,
        videoPath: String,
        wallpaperId: String
    ) {
        val intent = Intent(Constants.ACTION_WALLPAPER_UPDATED).apply {
            setPackage(context.packageName)
            putExtra(Constants.EXTRA_VIDEO_PATH, videoPath)
            putExtra(Constants.EXTRA_WALLPAPER_ID, wallpaperId)
        }
        context.sendBroadcast(intent)
    }
}

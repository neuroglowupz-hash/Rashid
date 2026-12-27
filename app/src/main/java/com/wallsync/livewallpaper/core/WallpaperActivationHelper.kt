package com.wallsync.livewallpaper.core

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.wallsync.livewallpaper.service.DynamicLiveWallpaperService

object WallpaperActivationHelper {

    fun serviceComponent(context: Context): ComponentName {
        return ComponentName(context, DynamicLiveWallpaperService::class.java)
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
     * Falls back to [WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER] on OEM skins where
     * [WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER] is unsupported or missing.
     */
    fun launchLiveWallpaperPicker(context: Context): Boolean {
        val directIntent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
            putExtra(
                WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                serviceComponent(context)
            )
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(directIntent)
            true
        } catch (_: ActivityNotFoundException) {
            launchFallbackChooser(context)
        } catch (_: SecurityException) {
            launchFallbackChooser(context)
        } catch (_: Throwable) {
            launchFallbackChooser(context)
        }
    }

    private fun launchFallbackChooser(context: Context): Boolean {
        val chooserIntent = Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(chooserIntent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Notifies any active [DynamicLiveWallpaperService.WallpaperEngine] instance immediately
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

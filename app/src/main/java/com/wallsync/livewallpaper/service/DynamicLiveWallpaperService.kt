package com.wallsync.livewallpaper.service

import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.wallsync.livewallpaper.R
import com.wallsync.livewallpaper.core.Constants
import com.wallsync.livewallpaper.core.WallpaperPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Single persistent Live Wallpaper service powered by Media3 ExoPlayer.
 *
 * IMPORTANT: This engine NEVER calls [SurfaceHolder.lockCanvas] on the wallpaper surface.
 * Calling lockCanvas() permanently binds the CPU Canvas BufferQueue producer on Android,
 * which causes MediaCodec/ExoPlayer video attachment to fail silently with a black/frozen screen.
 * When no custom video is saved (or a file fails to decode), it seamlessly plays the bundled
 * ambient loop (`res/raw/default_ambient.mp4`) through ExoPlayer instead.
 */
@OptIn(UnstableApi::class)
class DynamicLiveWallpaperService : WallpaperService() {

    private val activeEngines = CopyOnWriteArraySet<VideoWallpaperEngine>()

    override fun onCreateEngine(): Engine {
        val engine = VideoWallpaperEngine()
        activeEngines.add(engine)
        return engine
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_BACKGROUND
        ) {
            activeEngines.forEach { it.handleMemoryPressure() }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        activeEngines.forEach { it.handleMemoryPressure() }
    }

    inner class VideoWallpaperEngine : Engine() {

        private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val preferences by lazy { WallpaperPreferences(applicationContext) }

        private var exoPlayer: ExoPlayer? = null
        private var currentHolder: SurfaceHolder? = null
        private var attachedHolder: SurfaceHolder? = null
        private var currentSourceUri: String? = null
        private var desiredVideoPath: String? = null
        private var isEngineVisible: Boolean = false
        private var receiverRegistered: Boolean = false
        private var observeJob: Job? = null

        private val defaultAmbientUri: String by lazy {
            "android.resource://${applicationContext.packageName}/${R.raw.default_ambient}"
        }

        private val updateReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action != Constants.ACTION_WALLPAPER_UPDATED) return
                val updatedPath = intent.getStringExtra(Constants.EXTRA_VIDEO_PATH)
                engineScope.launch {
                    desiredVideoPath = updatedPath
                    applyDesiredSource(forceReload = true)
                }
            }
        }

        private val playerListener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                // If the custom video fails to decode, recover cleanly with the bundled ambient loop.
                if (currentSourceUri != defaultAmbientUri) {
                    loadSourceUri(defaultAmbientUri, forceReload = true)
                }
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            currentHolder = surfaceHolder
            // Read synchronously so the first frame uses the saved video with zero async race.
            desiredVideoPath = preferences.getActiveVideoPathSync()
            registerUpdateReceiver()
            startObservingPreferences()
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            currentHolder = holder
            if (desiredVideoPath == null) {
                desiredVideoPath = preferences.getActiveVideoPathSync()
            }
            applyDesiredSource(forceReload = true)
        }

        override fun onSurfaceChanged(
            holder: SurfaceHolder,
            format: Int,
            width: Int,
            height: Int
        ) {
            super.onSurfaceChanged(holder, format, width, height)
            currentHolder = holder
            val player = exoPlayer
            if (player != null) {
                player.videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                if (attachedHolder !== holder && holder.surface?.isValid == true) {
                    player.setVideoSurfaceHolder(holder)
                    attachedHolder = holder
                }
            } else {
                applyDesiredSource(forceReload = true)
            }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            isEngineVisible = visible
            val player = exoPlayer
            if (visible) {
                if (player == null) {
                    applyDesiredSource(forceReload = true)
                } else {
                    if (player.playbackState == Player.STATE_IDLE) {
                        player.prepare()
                    }
                    player.playWhenReady = true
                }
            } else if (!isPreview) {
                // Pause decoding immediately when home/lock screen is hidden to save battery.
                player?.playWhenReady = false
                player?.pause()
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            super.onSurfaceDestroyed(holder)
            if (attachedHolder === holder) {
                runCatching { exoPlayer?.clearVideoSurfaceHolder(holder) }
                attachedHolder = null
            }
            if (currentHolder === holder) {
                currentHolder = null
            }
            releasePlayer()
        }

        override fun onDestroy() {
            activeEngines.remove(this)
            observeJob?.cancel()
            unregisterUpdateReceiver()
            releasePlayer()
            engineScope.cancel()
            super.onDestroy()
        }

        fun handleMemoryPressure() {
            if (!isEngineVisible && !isPreview) {
                releasePlayer()
            }
        }

        private fun startObservingPreferences() {
            observeJob?.cancel()
            observeJob = engineScope.launch {
                preferences.activeVideoPathFlow
                    .distinctUntilChanged()
                    .collect { path ->
                        desiredVideoPath = path
                        applyDesiredSource(forceReload = false)
                    }
            }
        }

        private fun applyDesiredSource(forceReload: Boolean) {
            val targetUri = resolvePlayableUri(desiredVideoPath)
            loadSourceUri(targetUri, forceReload)
        }

        private fun resolvePlayableUri(path: String?): String {
            if (!path.isNullOrBlank()) {
                val file = File(path.removePrefix("file://"))
                if (file.exists() && file.isFile && file.length() > 0L) {
                    return Uri.fromFile(file).toString()
                }
            }
            return defaultAmbientUri
        }

        private fun loadSourceUri(uriString: String, forceReload: Boolean) {
            val holder = currentHolder ?: return
            if (holder.surface?.isValid != true) return

            if (!forceReload && uriString == currentSourceUri && exoPlayer != null) {
                exoPlayer?.playWhenReady = shouldPlayNow()
                return
            }

            currentSourceUri = uriString
            val player = ensurePlayer(holder)
            player.setMediaItem(MediaItem.fromUri(Uri.parse(uriString)))
            player.prepare()
            player.playWhenReady = shouldPlayNow()
        }

        private fun shouldPlayNow(): Boolean {
            return isEngineVisible || isPreview
        }

        private fun ensurePlayer(holder: SurfaceHolder): ExoPlayer {
            exoPlayer?.let { existing ->
                existing.videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                if (attachedHolder !== holder && holder.surface?.isValid == true) {
                    existing.setVideoSurfaceHolder(holder)
                    attachedHolder = holder
                }
                return existing
            }

            return ExoPlayer.Builder(applicationContext)
                .setWakeMode(C.WAKE_MODE_NONE)
                .build()
                .apply {
                    volume = 0f
                    repeatMode = Player.REPEAT_MODE_ALL
                    videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                    addListener(playerListener)
                    if (holder.surface?.isValid == true) {
                        setVideoSurfaceHolder(holder)
                        attachedHolder = holder
                    }
                    exoPlayer = this
                }
        }

        private fun releasePlayer() {
            exoPlayer?.let { player ->
                player.removeListener(playerListener)
                attachedHolder?.let { runCatching { player.clearVideoSurfaceHolder(it) } }
                attachedHolder = null
                runCatching {
                    player.stop()
                    player.clearMediaItems()
                    player.release()
                }
            }
            exoPlayer = null
            currentSourceUri = null
        }

        private fun registerUpdateReceiver() {
            if (receiverRegistered) return
            val filter = IntentFilter(Constants.ACTION_WALLPAPER_UPDATED)
            ContextCompat.registerReceiver(
                applicationContext,
                updateReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            receiverRegistered = true
        }

        private fun unregisterUpdateReceiver() {
            if (!receiverRegistered) return
            runCatching { applicationContext.unregisterReceiver(updateReceiver) }
            receiverRegistered = false
        }
    }
}

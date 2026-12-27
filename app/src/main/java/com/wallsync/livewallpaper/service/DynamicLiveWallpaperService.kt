package com.wallsync.livewallpaper.service

import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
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
 * Because Android forbids apps from silently changing the active WallpaperService without
 * user confirmation, this engine binds once to the system surface and hot-swaps its
 * local ExoPlayer media source whenever DataStore or [Constants.ACTION_WALLPAPER_UPDATED]
 * reports a newly downloaded video file.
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
        private var currentVideoPath: String? = null
        private var isEngineVisible: Boolean = false
        private var receiverRegistered: Boolean = false
        private var observeJob: Job? = null

        private val updateReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action != Constants.ACTION_WALLPAPER_UPDATED) return
                val updatedPath = intent.getStringExtra(Constants.EXTRA_VIDEO_PATH)
                if (!updatedPath.isNullOrBlank()) {
                    engineScope.launch {
                        applyVideoPath(updatedPath, forceReload = true)
                    }
                }
            }
        }

        private val playerListener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                // Avoid frozen black frame or crash if a file is corrupted or codec fails.
                drawFallbackBackdrop(currentHolder)
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            currentHolder = surfaceHolder
            registerUpdateReceiver()
            startObservingPreferences()
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            currentHolder = holder
            drawFallbackBackdrop(holder)
            attachOrRestorePlayer(holder)
        }

        override fun onSurfaceChanged(
            holder: SurfaceHolder,
            format: Int,
            width: Int,
            height: Int
        ) {
            super.onSurfaceChanged(holder, format, width, height)
            currentHolder = holder
            exoPlayer?.let { player ->
                player.videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                if (holder.surface?.isValid == true) {
                    player.setVideoSurfaceHolder(holder)
                }
            } ?: run {
                drawFallbackBackdrop(holder)
                attachOrRestorePlayer(holder)
            }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            super.onVisibilityChanged(visible)
            isEngineVisible = visible
            val player = exoPlayer
            if (visible) {
                if (player == null) {
                    currentHolder?.let { attachOrRestorePlayer(it) }
                } else {
                    if (player.playbackState == Player.STATE_IDLE && hasValidVideo(currentVideoPath)) {
                        player.prepare()
                    }
                    player.playWhenReady = true
                }
            } else {
                // Pause decoding immediately when home/lock screen is hidden to save battery.
                player?.playWhenReady = false
                player?.pause()
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            super.onSurfaceDestroyed(holder)
            exoPlayer?.let { player ->
                player.playWhenReady = false
                player.pause()
                player.clearVideoSurfaceHolder(holder)
            }
            if (currentHolder == holder) {
                currentHolder = null
            }
            // Release decoder immediately on surface destruction to prevent codec leaks.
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
            if (!isEngineVisible) {
                releasePlayer()
            }
        }

        private fun startObservingPreferences() {
            observeJob?.cancel()
            observeJob = engineScope.launch {
                preferences.activeVideoPathFlow
                    .distinctUntilChanged()
                    .collect { path ->
                        applyVideoPath(path, forceReload = false)
                    }
            }
        }

        private fun applyVideoPath(path: String?, forceReload: Boolean) {
            if (!hasValidVideo(path)) {
                currentVideoPath = null
                releasePlayer()
                drawFallbackBackdrop(currentHolder)
                return
            }

            if (!forceReload && path == currentVideoPath && exoPlayer != null) {
                return
            }

            currentVideoPath = path
            val holder = currentHolder ?: return
            if (holder.surface?.isValid != true) return

            val player = ensurePlayer(holder)
            val fileUri = Uri.fromFile(File(path!!))
            val mediaItem = MediaItem.fromUri(fileUri)

            player.setMediaItem(mediaItem)
            player.prepare()
            player.playWhenReady = isEngineVisible
        }

        private fun attachOrRestorePlayer(holder: SurfaceHolder) {
            val path = currentVideoPath
            if (!hasValidVideo(path)) {
                drawFallbackBackdrop(holder)
                return
            }
            if (holder.surface?.isValid != true) return

            val player = ensurePlayer(holder)
            if (player.currentMediaItem == null || player.playbackState == Player.STATE_IDLE) {
                player.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path!!))))
                player.prepare()
            }
            player.playWhenReady = isEngineVisible
        }

        private fun ensurePlayer(holder: SurfaceHolder): ExoPlayer {
            exoPlayer?.let { existing ->
                existing.videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                if (holder.surface?.isValid == true) {
                    existing.setVideoSurfaceHolder(holder)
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
                    }
                    exoPlayer = this
                }
        }

        private fun releasePlayer() {
            exoPlayer?.let { player ->
                player.removeListener(playerListener)
                currentHolder?.let { runCatching { player.clearVideoSurfaceHolder(it) } }
                runCatching {
                    player.stop()
                    player.clearMediaItems()
                    player.release()
                }
            }
            exoPlayer = null
        }

        private fun hasValidVideo(path: String?): Boolean {
            if (path.isNullOrBlank()) return false
            val file = File(path)
            return file.exists() && file.isFile && file.length() > 0L
        }

        /**
         * Renders a tasteful deep-space gradient when no video is synced yet or playback fails.
         */
        private fun drawFallbackBackdrop(holder: SurfaceHolder?) {
            if (holder == null) return
            val surface = holder.surface ?: return
            if (!surface.isValid) return

            val canvas = runCatching { holder.lockCanvas() }.getOrNull() ?: return
            try {
                val width = canvas.width.toFloat()
                val height = canvas.height.toFloat()
                val gradient = LinearGradient(
                    0f, 0f, width, height,
                    intArrayOf(0xFF090B14.toInt(), 0xFF1A1542.toInt(), 0xFF0D2537.toInt()),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = gradient }
                canvas.drawRect(0f, 0f, width, height, bgPaint)

                val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0x337C6BFF
                }
                canvas.drawCircle(width * 0.72f, height * 0.28f, width * 0.42f, glowPaint)

                val cyanGlow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0x222DE2E6
                }
                canvas.drawCircle(width * 0.22f, height * 0.76f, width * 0.36f, cyanGlow)
            } finally {
                runCatching { holder.unlockCanvasAndPost(canvas) }
            }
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

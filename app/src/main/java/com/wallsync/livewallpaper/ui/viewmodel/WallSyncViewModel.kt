package com.wallsync.livewallpaper.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.messaging.FirebaseMessaging
import com.wallsync.livewallpaper.core.Constants
import com.wallsync.livewallpaper.core.ValidatedVideo
import com.wallsync.livewallpaper.core.VideoCacheManager
import com.wallsync.livewallpaper.core.VideoValidationResult
import com.wallsync.livewallpaper.core.VideoValidator
import com.wallsync.livewallpaper.core.WallpaperActivationHelper
import com.wallsync.livewallpaper.core.WallpaperPreferences
import com.wallsync.livewallpaper.data.model.UploadState
import com.wallsync.livewallpaper.data.model.WallpaperItem
import com.wallsync.livewallpaper.data.repository.FirebaseWallpaperRepository
import com.wallsync.livewallpaper.data.repository.WallpaperRepository
import com.wallsync.livewallpaper.worker.WallpaperDownloadWorker
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class WallSyncUiState(
    val isServiceActive: Boolean = false,
    val isFirebaseConfigured: Boolean = false,
    val feed: List<WallpaperItem> = emptyList(),
    val isFeedLoading: Boolean = true,
    val feedError: String? = null,
    val activeWallpaperId: String? = null,
    val activeVideoPath: String? = null,
    val activeCaption: String? = null,
    val lastSyncedAtMs: Long = 0L,
    val autoUpdateEnabled: Boolean = true,
    val wifiOnlyDownloads: Boolean = false,
    val cacheSizeBytes: Long = 0L,
    val applyingWallpaperId: String? = null,
    val selectedVideo: ValidatedVideo? = null,
    val validationError: String? = null,
    val caption: String = "",
    val uploadState: UploadState = UploadState.Idle
)

class WallSyncViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val preferences = WallpaperPreferences(appContext)
    private val cacheManager = VideoCacheManager(appContext)
    private val repository: WallpaperRepository = FirebaseWallpaperRepository(appContext)

    private val _uiState = MutableStateFlow(
        WallSyncUiState(
            isServiceActive = WallpaperActivationHelper.isServiceActive(appContext),
            isFirebaseConfigured = repository.isFirebaseConfigured,
            isFeedLoading = repository.isFirebaseConfigured,
            cacheSizeBytes = cacheManager.totalCacheSizeBytes()
        )
    )
    val uiState: StateFlow<WallSyncUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var reportedIds: Set<String> = emptySet()
    private var rawFeed: List<WallpaperItem> = emptyList()

    init {
        observePreferences()
        if (repository.isFirebaseConfigured) {
            observeCommunityFeed()
            observeLatestForForegroundAutoSync()
        }
    }

    fun refreshSystemStatus() {
        _uiState.update {
            it.copy(
                isServiceActive = WallpaperActivationHelper.isServiceActive(appContext),
                cacheSizeBytes = cacheManager.totalCacheSizeBytes()
            )
        }
    }

    fun openWallpaperSetupPicker() {
        val launched = WallpaperActivationHelper.launchLiveWallpaperPicker(appContext)
        if (!launched) {
            emitMessage("This device does not expose a live wallpaper picker.")
        }
    }

    fun onVideoPicked(uri: Uri?) {
        if (uri == null) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    uploadState = UploadState.Validating(),
                    validationError = null,
                    selectedVideo = null
                )
            }
            when (val result = VideoValidator.validate(appContext, uri)) {
                is VideoValidationResult.Valid -> {
                    _uiState.update {
                        it.copy(
                            selectedVideo = result.video,
                            validationError = null,
                            uploadState = UploadState.Idle
                        )
                    }
                }
                is VideoValidationResult.Invalid -> {
                    _uiState.update {
                        it.copy(
                            selectedVideo = null,
                            validationError = result.reason,
                            uploadState = UploadState.Idle
                        )
                    }
                }
            }
        }
    }

    fun clearSelectedVideo() {
        _uiState.update {
            it.copy(
                selectedVideo = null,
                validationError = null,
                caption = "",
                uploadState = UploadState.Idle
            )
        }
    }

    fun onCaptionChanged(value: String) {
        _uiState.update { it.copy(caption = value.take(120)) }
    }

    fun uploadSelectedVideo() {
        val video = _uiState.value.selectedVideo ?: return
        if (!repository.isFirebaseConfigured) {
            emitMessage("Add app/google-services.json to upload to the community feed.")
            return
        }

        val caption = _uiState.value.caption
        viewModelScope.launch {
            _uiState.update {
                it.copy(uploadState = UploadState.Uploading(0.05f, "Signing in anonymously…"))
            }
            try {
                val uploaded = repository.uploadWallpaper(
                    video = video,
                    caption = caption,
                    onProgress = { progress ->
                        val label = if (progress < 0.92f) {
                            "Uploading video (${(progress * 100).toInt()}%)…"
                        } else {
                            "Publishing to community feed…"
                        }
                        _uiState.update {
                            it.copy(uploadState = UploadState.Uploading(progress, label))
                        }
                    }
                )

                // Immediately apply locally for the uploader too so their own screen swaps right away.
                val localFile = cacheManager.copyLocalVideo(
                    uri = video.uri,
                    wallpaperId = uploaded.id,
                    extension = video.extension
                )
                preferences.setActiveWallpaper(
                    videoPath = localFile.absolutePath,
                    wallpaperId = uploaded.id,
                    caption = uploaded.caption
                )
                WallpaperActivationHelper.notifyWallpaperUpdated(
                    context = appContext,
                    videoPath = localFile.absolutePath,
                    wallpaperId = uploaded.id
                )

                _uiState.update {
                    it.copy(
                        uploadState = UploadState.Success(uploaded),
                        selectedVideo = null,
                        caption = "",
                        cacheSizeBytes = cacheManager.totalCacheSizeBytes()
                    )
                }
                emitMessage("Wallpaper published and syncing to all devices!")
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        uploadState = UploadState.Error(
                            e.localizedMessage ?: "Upload failed. Check your connection and try again."
                        )
                    )
                }
            }
        }
    }

    /**
     * Allows testing DynamicLiveWallpaperService immediately with any picked video,
     * even before Firebase is linked.
     */
    fun applySelectedVideoLocally() {
        val video = _uiState.value.selectedVideo ?: return
        val localId = "local_${UUID.randomUUID().toString().take(8)}"
        val caption = _uiState.value.caption.ifBlank { video.displayName }

        viewModelScope.launch {
            try {
                val copied = cacheManager.copyLocalVideo(
                    uri = video.uri,
                    wallpaperId = localId,
                    extension = video.extension
                )
                preferences.setActiveWallpaper(
                    videoPath = copied.absolutePath,
                    wallpaperId = localId,
                    caption = caption
                )
                WallpaperActivationHelper.notifyWallpaperUpdated(
                    context = appContext,
                    videoPath = copied.absolutePath,
                    wallpaperId = localId
                )
                _uiState.update {
                    it.copy(cacheSizeBytes = cacheManager.totalCacheSizeBytes())
                }
                if (WallpaperActivationHelper.isServiceActive(appContext)) {
                    emitMessage("Applied locally! Your live wallpaper updated.")
                } else {
                    emitMessage("Saved locally! Tap 'Set as Live Wallpaper' to activate.")
                }
            } catch (e: Exception) {
                emitMessage("Could not apply video locally: ${e.localizedMessage}")
            }
        }
    }

    fun applyCommunityWallpaper(item: WallpaperItem) {
        viewModelScope.launch {
            _uiState.update { it.copy(applyingWallpaperId = item.id) }
            try {
                val localFile = cacheManager.downloadVideo(
                    wallpaperId = item.id,
                    videoUrl = item.videoUrl,
                    suggestedFileName = item.fileName
                )
                preferences.setActiveWallpaper(
                    videoPath = localFile.absolutePath,
                    wallpaperId = item.id,
                    caption = item.caption
                )
                WallpaperActivationHelper.notifyWallpaperUpdated(
                    context = appContext,
                    videoPath = localFile.absolutePath,
                    wallpaperId = item.id
                )
                _uiState.update {
                    it.copy(
                        applyingWallpaperId = null,
                        cacheSizeBytes = cacheManager.totalCacheSizeBytes()
                    )
                }
                emitMessage("Applied \"${item.caption.ifBlank { "Community Wallpaper" }}\"")
            } catch (e: Exception) {
                _uiState.update { it.copy(applyingWallpaperId = null) }
                // Enqueue WorkManager retry as fallback for flaky networks
                WallpaperDownloadWorker.enqueue(
                    context = appContext,
                    wallpaperId = item.id,
                    videoUrl = item.videoUrl,
                    caption = item.caption,
                    fileName = item.fileName,
                    wifiOnly = false,
                    forceManual = true
                )
                emitMessage("Queued background download (network interrupted).")
            }
        }
    }

    fun reportWallpaper(item: WallpaperItem, reason: String) {
        viewModelScope.launch {
            preferences.markReported(item.id)
            if (repository.isFirebaseConfigured) {
                runCatching { repository.reportWallpaper(item.id, reason) }
                    .onSuccess {
                        emitMessage("Thanks — report submitted and item hidden.")
                    }
                    .onFailure {
                        emitMessage("Item hidden locally. Could not send report right now.")
                    }
            } else {
                emitMessage("Item hidden locally.")
            }
        }
    }

    fun setAutoUpdateEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setAutoUpdateEnabled(enabled)
            if (repository.isFirebaseConfigured) {
                runCatching {
                    val messaging = FirebaseMessaging.getInstance()
                    if (enabled) {
                        messaging.subscribeToTopic(Constants.FCM_TOPIC_GLOBAL)
                    } else {
                        messaging.unsubscribeFromTopic(Constants.FCM_TOPIC_GLOBAL)
                    }
                }
            }
        }
    }

    fun setWifiOnlyDownloads(wifiOnly: Boolean) {
        viewModelScope.launch {
            preferences.setWifiOnlyDownloads(wifiOnly)
        }
    }

    fun clearCachedVideos() {
        viewModelScope.launch {
            val activePath = _uiState.value.activeVideoPath
            val keepFile = activePath?.let { java.io.File(it) }?.takeIf { it.exists() }
            if (keepFile != null) {
                cacheManager.pruneOldVideos(keepFile = keepFile)
            } else {
                cacheManager.clearAll()
            }
            _uiState.update { it.copy(cacheSizeBytes = cacheManager.totalCacheSizeBytes()) }
            emitMessage("Cleaned up unused wallpaper cache.")
        }
    }

    fun retryLoadFeed() {
        if (!repository.isFirebaseConfigured) return
        _uiState.update { it.copy(isFeedLoading = true, feedError = null) }
        observeCommunityFeed()
    }

    private fun observePreferences() {
        viewModelScope.launch {
            preferences.preferencesFlow.collect { prefs ->
                reportedIds = prefs.reportedIds
                _uiState.update {
                    it.copy(
                        activeVideoPath = prefs.activeVideoPath,
                        activeWallpaperId = prefs.activeWallpaperId,
                        activeCaption = prefs.activeCaption,
                        lastSyncedAtMs = prefs.lastSyncedAtMs,
                        autoUpdateEnabled = prefs.autoUpdateEnabled,
                        wifiOnlyDownloads = prefs.wifiOnlyDownloads,
                        feed = rawFeed.filterNot { item -> item.id in reportedIds }
                    )
                }
            }
        }
    }

    private fun observeCommunityFeed() {
        viewModelScope.launch {
            repository.observeFeed()
                .catch { error ->
                    _uiState.update {
                        it.copy(
                            isFeedLoading = false,
                            feedError = error.localizedMessage ?: "Failed to load community feed."
                        )
                    }
                }
                .collect { items ->
                    rawFeed = items
                    _uiState.update {
                        it.copy(
                            feed = items.filterNot { item -> item.id in reportedIds },
                            isFeedLoading = false,
                            feedError = null
                        )
                    }
                }
        }
    }

    /**
     * Real-time Firestore listener while the app is open so a newly uploaded wallpaper
     * begins downloading immediately without waiting for FCM delivery.
     */
    private fun observeLatestForForegroundAutoSync() {
        viewModelScope.launch {
            repository.observeLatest()
                .catch { /* Handled silently; FCM + WorkManager remain active */ }
                .collect { latest ->
                    if (latest == null) return@collect
                    val prefs = preferences.snapshot()
                    if (!prefs.autoUpdateEnabled) return@collect
                    if (latest.id in prefs.reportedIds) return@collect
                    if (latest.id == prefs.activeWallpaperId) return@collect

                    WallpaperDownloadWorker.enqueue(
                        context = appContext,
                        wallpaperId = latest.id,
                        videoUrl = latest.videoUrl,
                        caption = latest.caption,
                        fileName = latest.fileName,
                        wifiOnly = prefs.wifiOnlyDownloads,
                        forceManual = false
                    )
                }
        }
    }

    private fun emitMessage(text: String) {
        _messages.tryEmit(text)
    }
}

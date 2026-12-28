package com.wallsync.livewallpaper.ui.viewmodel

import android.app.Application
import android.content.Context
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
import java.io.File
import java.util.UUID

data class WallSyncUiState(
    val isServiceActive: Boolean = false,
    val isFirebaseConfigured: Boolean = false,
    val localWallpapers: List<WallpaperItem> = emptyList(),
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
    val isApplyingLocal: Boolean = false,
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

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 6)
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

    fun openWallpaperSetupPicker(hostContext: Context = appContext) {
        val launched = WallpaperActivationHelper.launchLiveWallpaperPicker(hostContext)
        if (!launched) {
            emitMessage("Open Settings → Wallpaper → Live Wallpapers → WallSync.")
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

    /**
     * One-tap flow from the Feed/Home screen: picks a local video, saves it immediately
     * to My Local Wallpapers, activates it in DataStore + BroadcastReceiver, and opens
     * the system live wallpaper picker if WallSync isn't active yet.
     */
    fun quickAddAndApplyLocalVideo(uri: Uri?, hostContext: Context) {
        if (uri == null) return
        viewModelScope.launch {
            _uiState.update { it.copy(isApplyingLocal = true) }
            try {
                val result = VideoValidator.validate(appContext, uri)
                if (result is VideoValidationResult.Invalid) {
                    emitMessage(result.reason)
                    return@launch
                }
                val video = (result as VideoValidationResult.Valid).video
                saveAndActivateLocalVideo(video = video, caption = video.displayName, hostContext = hostContext)
            } finally {
                _uiState.update { it.copy(isApplyingLocal = false) }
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
        if (!video.isCloudEligible) {
            emitMessage(video.cloudIneligibleReason ?: "This video can only be applied locally.")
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
     * Saves the selected video permanently to My Local Wallpapers, activates it immediately,
     * and opens the Android live wallpaper picker automatically if WallSync is not active yet.
     */
    fun applySelectedVideoLocally(hostContext: Context) {
        val video = _uiState.value.selectedVideo ?: return
        val caption = _uiState.value.caption.ifBlank { video.displayName.substringBeforeLast('.') }

        viewModelScope.launch {
            _uiState.update { it.copy(isApplyingLocal = true) }
            try {
                saveAndActivateLocalVideo(video = video, caption = caption, hostContext = hostContext)
            } finally {
                _uiState.update { it.copy(isApplyingLocal = false) }
            }
        }
    }

    private suspend fun saveAndActivateLocalVideo(
        video: ValidatedVideo,
        caption: String,
        hostContext: Context
    ) {
        try {
            val localId = "local_${UUID.randomUUID().toString().take(8)}"
            val copied = cacheManager.copyToLocalLibrary(
                uri = video.uri,
                wallpaperId = localId,
                extension = video.extension
            )
            val savedItem = WallpaperItem(
                id = localId,
                videoUrl = Uri.fromFile(copied).toString(),
                uploadedBy = "local",
                timestamp = System.currentTimeMillis(),
                caption = caption.ifBlank { "My Local Loop" },
                fileName = copied.name,
                mimeType = video.mimeType,
                durationMs = video.durationMs,
                fileSizeBytes = copied.length(),
                status = "local"
            )

            preferences.saveLocalWallpaper(savedItem)
            preferences.setActiveWallpaper(
                videoPath = copied.absolutePath,
                wallpaperId = localId,
                caption = savedItem.caption
            )
            WallpaperActivationHelper.notifyWallpaperUpdated(
                context = appContext,
                videoPath = copied.absolutePath,
                wallpaperId = localId
            )

            _uiState.update {
                it.copy(
                    cacheSizeBytes = cacheManager.totalCacheSizeBytes(),
                    activeVideoPath = copied.absolutePath,
                    activeWallpaperId = localId,
                    activeCaption = savedItem.caption
                )
            }

            if (WallpaperActivationHelper.isServiceActive(appContext)) {
                emitMessage("Live wallpaper updated to \"${savedItem.caption}\"!")
            } else {
                val launched = WallpaperActivationHelper.launchLiveWallpaperPicker(hostContext)
                if (launched) {
                    emitMessage("Saved! Tap \"Set wallpaper\" to turn on WallSync.")
                } else {
                    emitMessage("Saved! Enable WallSync in Settings → Wallpaper → Live Wallpapers.")
                }
            }
        } catch (e: Exception) {
            emitMessage("Could not add local video: ${e.localizedMessage ?: "read error"}")
        }
    }

    fun applyWallpaper(item: WallpaperItem, hostContext: Context) {
        if (item.status == "local") {
            applySavedLocalWallpaper(item, hostContext)
        } else {
            applyCommunityWallpaper(item, hostContext)
        }
    }

    private fun applySavedLocalWallpaper(item: WallpaperItem, hostContext: Context) {
        viewModelScope.launch {
            val filePath = item.videoUrl.removePrefix("file://")
            val file = File(filePath)
            if (!file.exists() || file.length() == 0L) {
                preferences.removeLocalWallpaper(item.id)
                emitMessage("That local file is no longer available.")
                return@launch
            }
            preferences.setActiveWallpaper(
                videoPath = file.absolutePath,
                wallpaperId = item.id,
                caption = item.caption
            )
            WallpaperActivationHelper.notifyWallpaperUpdated(
                context = appContext,
                videoPath = file.absolutePath,
                wallpaperId = item.id
            )
            if (WallpaperActivationHelper.isServiceActive(appContext)) {
                emitMessage("Switched live wallpaper to \"${item.caption}\"")
            } else {
                val launched = WallpaperActivationHelper.launchLiveWallpaperPicker(hostContext)
                if (!launched) {
                    emitMessage("Selected! Enable WallSync in system Live Wallpapers.")
                }
            }
        }
    }

    fun deleteLocalWallpaper(item: WallpaperItem) {
        viewModelScope.launch {
            preferences.removeLocalWallpaper(item.id)
            preferences.clearActiveWallpaperIfMatches(item.id)
            cacheManager.deleteFileIfExists(item.videoUrl)
            // Notify active engine so it cleanly falls back to the bundled ambient loop.
            WallpaperActivationHelper.notifyWallpaperUpdated(
                context = appContext,
                videoPath = "",
                wallpaperId = ""
            )
            emitMessage("Removed local wallpaper.")
        }
    }

    private fun applyCommunityWallpaper(item: WallpaperItem, hostContext: Context) {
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
                if (WallpaperActivationHelper.isServiceActive(appContext)) {
                    emitMessage("Applied \"${item.caption.ifBlank { "Community Wallpaper" }}\"")
                } else {
                    WallpaperActivationHelper.launchLiveWallpaperPicker(hostContext)
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(applyingWallpaperId = null) }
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
            val keepFile = activePath?.let { File(it) }?.takeIf {
                it.exists() && it.parentFile?.name == Constants.CACHE_DIR_NAME
            }
            if (keepFile != null) {
                cacheManager.pruneOldVideos(keepFile = keepFile)
            } else {
                cacheManager.clearAll()
            }
            _uiState.update { it.copy(cacheSizeBytes = cacheManager.totalCacheSizeBytes()) }
            emitMessage("Cleaned up unused remote cache (local library kept).")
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
                        localWallpapers = prefs.localWallpapers,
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

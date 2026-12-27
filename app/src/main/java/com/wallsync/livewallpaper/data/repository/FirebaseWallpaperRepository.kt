package com.wallsync.livewallpaper.data.repository

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import com.wallsync.livewallpaper.core.Constants
import com.wallsync.livewallpaper.core.FirebaseAvailability
import com.wallsync.livewallpaper.core.ValidatedVideo
import com.wallsync.livewallpaper.data.model.WallpaperItem
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class FirebaseWallpaperRepository(
    private val context: Context
) : WallpaperRepository {

    override val isFirebaseConfigured: Boolean
        get() = FirebaseAvailability.isConfigured(context)

    private val auth: FirebaseAuth?
        get() = if (isFirebaseConfigured) runCatching { FirebaseAuth.getInstance() }.getOrNull() else null

    private val firestore: FirebaseFirestore?
        get() = if (isFirebaseConfigured) runCatching { FirebaseFirestore.getInstance() }.getOrNull() else null

    private val storage: FirebaseStorage?
        get() = if (isFirebaseConfigured) runCatching { FirebaseStorage.getInstance() }.getOrNull() else null

    override fun observeFeed(limit: Long): Flow<List<WallpaperItem>> {
        val db = firestore ?: return flowOf(emptyList())
        return callbackFlow {
            val registration = db.collection(Constants.COLLECTION_WALLPAPERS)
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(limit)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        close(error)
                        return@addSnapshotListener
                    }
                    val items = snapshot?.documents
                        ?.mapNotNull { it.toWallpaperItem() }
                        ?.filter { it.status != "removed" }
                        .orEmpty()
                    trySend(items)
                }
            awaitClose { registration.remove() }
        }
    }

    override fun observeLatest(): Flow<WallpaperItem?> {
        val db = firestore ?: return flowOf(null)
        return callbackFlow {
            val registration = db.collection(Constants.COLLECTION_WALLPAPERS)
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .limit(1)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        return@addSnapshotListener
                    }
                    val latest = snapshot?.documents
                        ?.firstOrNull()
                        ?.toWallpaperItem()
                        ?.takeIf { it.status != "removed" && it.videoUrl.isNotBlank() }
                    trySend(latest)
                }
            awaitClose { registration.remove() }
        }
    }

    override suspend fun ensureAnonymousSignIn(): String {
        val firebaseAuth = auth
            ?: throw IllegalStateException("Firebase is not configured. Add app/google-services.json first.")
        firebaseAuth.currentUser?.uid?.let { return it }
        val result = firebaseAuth.signInAnonymously().await()
        return result.user?.uid
            ?: throw IllegalStateException("Anonymous sign-in returned no user ID.")
    }

    override suspend fun uploadWallpaper(
        video: ValidatedVideo,
        caption: String,
        onProgress: (Float) -> Unit
    ): WallpaperItem {
        val db = firestore
            ?: throw IllegalStateException("Firebase is not configured. Add app/google-services.json first.")
        val firebaseStorage = storage
            ?: throw IllegalStateException("Firebase Storage is not configured.")

        val uid = ensureAnonymousSignIn()
        val wallpaperId = UUID.randomUUID().toString()
        val fileName = "$wallpaperId.${video.extension}"
        val storageRef = firebaseStorage.reference
            .child(Constants.STORAGE_WALLPAPERS_PREFIX)
            .child(uid)
            .child(fileName)

        val metadata = StorageMetadata.Builder()
            .setContentType(video.mimeType)
            .setCustomMetadata("uploadedBy", uid)
            .setCustomMetadata("wallpaperId", wallpaperId)
            .build()

        // Upload with progress updates
        val downloadUrl = suspendCancellableCoroutine<String> { cont ->
            val uploadTask = storageRef.putFile(video.uri, metadata)
            uploadTask
                .addOnProgressListener { taskSnapshot ->
                    val total = taskSnapshot.totalByteCount
                    if (total > 0L) {
                        val fraction = taskSnapshot.bytesTransferred.toFloat() / total.toFloat()
                        onProgress(fraction.coerceIn(0f, 0.92f))
                    }
                }
                .addOnSuccessListener {
                    storageRef.downloadUrl
                        .addOnSuccessListener { uri ->
                            if (cont.isActive) cont.resume(uri.toString())
                        }
                        .addOnFailureListener { err ->
                            if (cont.isActive) cont.resumeWithException(err)
                        }
                }
                .addOnFailureListener { err ->
                    if (cont.isActive) cont.resumeWithException(err)
                }

            cont.invokeOnCancellation {
                uploadTask.cancel()
            }
        }

        val nowMs = System.currentTimeMillis()
        val cleanCaption = caption.trim().take(120)
        val docData = hashMapOf(
            "videoUrl" to downloadUrl,
            "uploadedBy" to uid,
            "timestamp" to FieldValue.serverTimestamp(),
            "clientTimestamp" to nowMs,
            "caption" to cleanCaption,
            "fileName" to fileName,
            "mimeType" to video.mimeType,
            "durationMs" to video.durationMs,
            "fileSizeBytes" to video.fileSizeBytes,
            "reportCount" to 0,
            "status" to "active"
        )

        db.collection(Constants.COLLECTION_WALLPAPERS)
            .document(wallpaperId)
            .set(docData)
            .await()

        onProgress(1f)

        return WallpaperItem(
            id = wallpaperId,
            videoUrl = downloadUrl,
            uploadedBy = uid,
            timestamp = nowMs,
            caption = cleanCaption,
            fileName = fileName,
            mimeType = video.mimeType,
            durationMs = video.durationMs,
            fileSizeBytes = video.fileSizeBytes,
            reportCount = 0,
            status = "active"
        )
    }

    override suspend fun reportWallpaper(
        wallpaperId: String,
        reason: String
    ) {
        val db = firestore
            ?: throw IllegalStateException("Firebase is not configured.")
        val uid = ensureAnonymousSignIn()

        val reportData = hashMapOf(
            "wallpaperId" to wallpaperId,
            "reportedBy" to uid,
            "reason" to reason.trim().take(80),
            "timestamp" to FieldValue.serverTimestamp()
        )
        db.collection(Constants.COLLECTION_REPORTS)
            .add(reportData)
            .await()
    }

    private fun DocumentSnapshot.toWallpaperItem(): WallpaperItem? {
        val url = getString("videoUrl").orEmpty()
        if (url.isBlank()) return null

        val ts = getTimestamp("timestamp")?.toDate()?.time
            ?: getLong("clientTimestamp")
            ?: 0L

        return WallpaperItem(
            id = id,
            videoUrl = url,
            uploadedBy = getString("uploadedBy").orEmpty(),
            timestamp = ts,
            caption = getString("caption").orEmpty(),
            fileName = getString("fileName").orEmpty(),
            mimeType = getString("mimeType") ?: "video/mp4",
            durationMs = getLong("durationMs") ?: 0L,
            fileSizeBytes = getLong("fileSizeBytes") ?: 0L,
            reportCount = (getLong("reportCount") ?: 0L).toInt(),
            status = getString("status") ?: "active"
        )
    }
}

# WallSync — Community Auto-Updating Live Wallpaper

A production-ready Android live wallpaper app built with **Kotlin**, **Jetpack Compose (Material 3)**, **Media3 ExoPlayer**, **WorkManager**, **DataStore**, and **Firebase** (Anonymous Auth, Cloud Firestore, Cloud Storage, Cloud Messaging, and Gen 2 Cloud Functions).

## How Automatic Live Wallpaper Updates Work

Android forbids apps from silently switching the active `WallpaperService` without explicit user confirmation. WallSync solves this cleanly with a single persistent wallpaper engine:

1. **One-time activation:** First launch shows a setup banner that opens `WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER` targeting `DynamicLiveWallpaperService` (falling back to `ACTION_LIVE_WALLPAPER_CHOOSER` on devices/OEMs that restrict the direct intent).
2. **Media3 ExoPlayer engine:** `DynamicLiveWallpaperService` binds ExoPlayer to the `WallpaperService.Engine`'s `SurfaceHolder` (muted, looping seamlessly, `C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING` center-crop, paused on `onVisibilityChanged(false)` to save battery, released cleanly on `onSurfaceDestroyed` and memory pressure).
3. **Zero-interaction hot-swap:** When any user uploads a video, connected phones receive a high-priority data-only FCM push on topic `global_live_wallpapers` (or a foreground Firestore snapshot event). `WallpaperDownloadWorker` downloads the file atomically into app-private storage, prunes stale videos, updates `active_video_path` in DataStore, and emits `ACTION_WALLPAPER_UPDATED` so the active engine hot-swaps instantly.

## Features

- **Public Upload Flow:** Photo Picker API (`VideoOnly`), client-side validation (`video/mp4` or `video/webm`, ≤ 15 seconds, ≤ 20 MB), muted looping preview, Firebase Anonymous Auth, upload progress bar, and instant local test apply.
- **Automatic Background Sync:** FCM topic (`global_live_wallpapers`) + `WorkManager` (`NetworkType.UNMETERED` when Wi-Fi Only is enabled) + foreground Firestore real-time listener + DataStore toggles for **Auto-Update Wallpaper** (ON by default) and **Wi-Fi Only Downloads**.
- **Community Feed & Moderation:** 2-column vertical grid with Coil `VideoFrameDecoder` thumbnails, uploader badge, relative timestamps, tap-to-apply, and per-item **Report** dialog (auto-hides locally and auto-removes globally at 5 reports via Cloud Function).
- **CI APK Delivery:** Every push to `main` runs unit tests and builds an installable `WallSync-debug-apk` artifact in GitHub Actions.

## Quick Firebase Setup

1. Create a Firebase project at <https://console.firebase.google.com/>.
2. Register Android apps for **both** package names:
   - `com.wallsync.livewallpaper` (release)
   - `com.wallsync.livewallpaper.debug` (debug)
3. Enable **Authentication → Anonymous**, **Cloud Firestore**, **Firebase Storage**, and **Cloud Messaging**.
4. Download `google-services.json` and either:
   - Place it locally at `app/google-services.json` (gitignored), **or**
   - Base64-encode it and add it as GitHub repository secret `GOOGLE_SERVICES_JSON`:
     ```bash
     base64 -w 0 app/google-services.json
     ```
5. Deploy rules, indexes, and Cloud Functions:
   ```bash
   cd firebase
   firebase deploy --only firestore:rules,firestore:indexes,storage,functions
   ```

> **Note:** Even before `google-services.json` is added, the app builds cleanly in CI and launches in local-preview mode so you can immediately pick any 15s MP4/WebM video and test `DynamicLiveWallpaperService`.

## Downloading the APK from GitHub Actions

1. Open the **Actions** tab in this repository.
2. Click the latest **Build Android APK** workflow run.
3. Under **Artifacts**, download **`WallSync-debug-apk`**.
4. Unzip and install the APK on an Android 8.0+ (API 26+) device.

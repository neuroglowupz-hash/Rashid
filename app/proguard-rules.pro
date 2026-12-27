# Keep Firestore data models for reflective deserialization
-keepclassmembers class com.wallsync.livewallpaper.data.model.** {
    public <init>();
    public *;
}

# Media3 / ExoPlayer
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**

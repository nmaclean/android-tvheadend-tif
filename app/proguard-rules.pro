# ProGuard / R8 rules for app

# Keep reflection signatures and annotations
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Gson serialized fields
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# LibVLC JNI native interface (CRITICAL for libvlcjni.so JNI_OnLoad)
-keep class org.videolan.libvlc.** { *; }
-keep interface org.videolan.libvlc.** { *; }
-keepclassmembers class org.videolan.libvlc.** { *; }
-keep class org.videolan.medialibrary.** { *; }

# Keep all native methods across the app
-keepclasseswithmembernames class * {
    native <methods>;
}

# Media3 / ExoPlayer & FFmpeg decoder
-keep class androidx.media3.** { *; }
-keep class org.jellyfin.media3.** { *; }

# Suppress missing optional logger warnings
-dontwarn io.ktor.**
-dontwarn org.slf4j.**

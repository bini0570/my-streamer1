# Add project specific ProGuard rules here.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Kotlinx Serialization
-keepattributes RuntimeVisibleAnnotations
-keep class kotlinx.serialization.** { *; }
-keepclassmembers class * {
    @kotlinx.serialization.** <fields>;
    @kotlinx.serialization.** <methods>;
}
-keepclassmembers class com.example.**$$serializer { *; }
-keepclasseswithmembers class com.example.** {
    public static final ** Companion;
}

# Room Database & Entities
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }

# Media3 / ExoPlayer HLS, DASH, RTSP, OkHttp DataSource
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# LibVLC
-keep class org.videolan.libvlc.** { *; }
-dontwarn org.videolan.libvlc.**

# OkHttp & Coroutines
-dontwarn okhttp3.**
-dontwarn okio.**
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

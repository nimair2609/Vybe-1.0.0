# ProGuard and R8 rules for VYBE Android Production Release

# Keep Kotlin Metadata and Reflection Attributes
-keep class kotlin.Metadata { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable

# Preserve all Data Models, DTOs, and Serialization Classes
-keep class com.example.data.model.** { *; }
-keepclassmembers class com.example.data.model.** {
    <init>(...);
    <fields>;
    <methods>;
}

-keep class com.example.data.remote.** { *; }
-keepclassmembers class com.example.data.remote.** {
    <init>(...);
    <fields>;
    <methods>;
}

-keep class com.example.notifications.** { *; }
-keepclassmembers class com.example.notifications.** {
    <init>(...);
    <fields>;
    <methods>;
}

# Moshi JSON Serialization
-keepclasseswithmembers class * {
    @com.squareup.moshi.* <methods>;
}
-keepclasseswithmembers class * {
    @com.squareup.moshi.* <fields>;
}
-keep class com.squareup.moshi.** { *; }
-dontwarn com.squareup.moshi.**

# Retrofit 2 & OkHttp 3
-keep class retrofit2.** { *; }
-keepclasseswithmembers class * {
    @retrofit2.http.* <methods>;
}
-dontwarn retrofit2.**
-dontwarn okhttp3.**
-dontwarn okio.**

# Media3 / ExoPlayer
-keep class androidx.media3.exoplayer.** { *; }
-keep class androidx.media3.datasource.** { *; }
-keep class androidx.media3.database.** { *; }
-dontwarn androidx.media3.**

# Coil Image Loader
-keep class coil.** { *; }
-dontwarn coil.**

# Firebase & Google Play Services
-keep class com.google.firebase.messaging.** { *; }
-keep class com.google.firebase.iid.** { *; }
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**

# ZXing QR Code
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**

# Coroutines
-dontwarn kotlinx.coroutines.**

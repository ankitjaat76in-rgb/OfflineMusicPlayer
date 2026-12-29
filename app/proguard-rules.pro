# Keep Media3 and Room classes safe under R8 minification
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
-keep class com.sonora.offlineplayer.data.local.db.** { *; }

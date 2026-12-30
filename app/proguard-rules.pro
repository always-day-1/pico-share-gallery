# Keep PICO Spatial SDK entry points and runtime reflection targets
-keep class com.pico.spatial.** { *; }
-keep class spatialui.** { *; }
-keep class com.yky.pico.gallery.GallerySpatialApplication { *; }
-keep class com.yky.pico.gallery.LaunchActivity { *; }
-keep class com.yky.pico.gallery.QuickShotCapsuleActivity { *; }
-keep class com.yky.pico.gallery.MainSpatialAppKt { *; }
-keep class com.yky.pico.gallery.window.WindowInstanceArbiter { *; }
-keep class com.yky.pico.gallery.ui.screens.QuickShotCapsuleWindowKt { *; }

# Keep AndroidX Media3 & ExoPlayer codecs/transformers
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
-dontwarn com.pico.spatial.**
-dontwarn org.checkerframework.**
-dontwarn com.google.errorprone.**

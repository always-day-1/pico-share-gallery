package com.yky.pico.gallery

import android.app.Application
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.pico.spatial.ui.foundation.dsl.launch
import java.io.File

class GallerySpatialApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        try {
            launch(::mainApp)
        } catch (t: Throwable) {
            // Defensive guard for non-PICO / Robolectric headless unit-test environments
            Log.w(TAG, "Spatial SDK launch skipped on non-PICO host: ${t.message}")
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(VideoFrameDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "coil_media_cache"))
                    .maxSizeBytes(150L * 1024L * 1024L)
                    .build()
            }
            .crossfade(true)
            .build()
    }

    companion object {
        private const val TAG = "PicoShareGallery"
    }
}

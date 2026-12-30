package com.yky.pico.gallery.quickshot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import androidx.core.content.FileProvider
import com.yky.pico.gallery.export.ExportedMedia
import com.yky.pico.gallery.media.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Decodes a freshly captured screenshot (sRGB), applies clamped [CropRegion] bounds,
 * writes a temporary JPEG into `cacheDir/shared_exports/`, and exposes a secure
 * Android 14–16 `FileProvider` URI for instant cross-app sharing or Mac clipboard push.
 */
class ScreenshotCropper(private val context: Context) {

    private val exportDir: File by lazy {
        File(context.cacheDir, "shared_exports").apply { mkdirs() }
    }

    suspend fun cropToCacheJpeg(
        item: MediaItem,
        region: CropRegion,
        jpegQuality: Int = 94
    ): ExportedMedia = withContext(Dispatchers.IO) {
        val sourceBitmap = loadSourceBitmap(item)
            ?: error("无法解码截图以执行裁剪: ${item.displayName}")

        val ownedSource = item.previewBitmap == null
        val cropped = try {
            val rect = region.toPixelRect(sourceBitmap.width, sourceBitmap.height)
            Bitmap.createBitmap(
                sourceBitmap,
                rect.left,
                rect.top,
                rect.width(),
                rect.height()
            )
        } finally {
            if (ownedSource && !sourceBitmap.isRecycled) {
                sourceBitmap.recycle()
            }
        }

        val baseName = item.displayName
            .substringBeforeLast('.')
            .replace(Regex("[^A-Za-z0-9._\\-\\u4E00-\\u9FA5]"), "_")
            .ifBlank { "pico_shot" }
            .take(64)
        val outName = "${baseName}_crop.jpg"
        val outFile = File(exportDir, "${System.currentTimeMillis()}_${item.id}_$outName")

        try {
            FileOutputStream(outFile).use { fos ->
                cropped.compress(Bitmap.CompressFormat.JPEG, jpegQuality.coerceIn(75, 100), fos)
            }
        } finally {
            if (!cropped.isRecycled) {
                cropped.recycle()
            }
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
        ExportedMedia(
            source = item,
            file = outFile,
            fileProviderUri = uri,
            displayName = outName,
            mimeType = "image/jpeg",
            sizeBytes = outFile.length(),
            wasTranscoded = true
        )
    }

    private fun loadSourceBitmap(item: MediaItem): Bitmap? {
        item.previewBitmap?.let { return it }
        return try {
            val src = ImageDecoder.createSource(context.contentResolver, item.contentUri)
            ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            }
        } catch (_: Throwable) {
            try {
                context.contentResolver.openInputStream(item.contentUri)?.use { stream ->
                    val opts = BitmapFactory.Options().apply {
                        inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
                    }
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            } catch (_: Throwable) {
                null
            }
        }
    }
}

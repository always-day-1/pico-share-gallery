package com.yky.pico.gallery.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.core.content.FileProvider
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.yky.pico.gallery.media.MediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class ShareMode(val title: String, val subtitle: String) {
    COMPATIBLE_2D(
        title = "智能兼容 2D",
        subtitle = "空间 HEIC 转 sRGB 防发灰 · HDR 视频转 SDR"
    ),
    ORIGINAL(
        title = "原文件直发",
        subtitle = "完整保留空间 HEIC / MV-HEVC / 360° 与原始码率"
    )
}

enum class VideoExportPreset(
    val title: String,
    val targetHeight: Int,
    val maxTargetBytes: Long
) {
    WECHAT_25MB(
        title = "微信 25MB 档",
        targetHeight = 720,
        maxTargetBytes = 23_500_000L
    ),
    HD_1080P(
        title = "高清 1080p 档",
        targetHeight = 1080,
        maxTargetBytes = 120_000_000L
    )
}

data class ExportProgress(
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val overallFraction: Float = 0f,
    val stageLabel: String = "",
    val isRunning: Boolean = false
)

data class ExportedMedia(
    val source: MediaItem,
    val file: File,
    val fileProviderUri: Uri,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val wasTranscoded: Boolean
)

class MediaCompatibilityExporter(private val context: Context) {

    private val exportDir: File by lazy {
        File(context.cacheDir, "shared_exports").apply { mkdirs() }
    }

    fun pruneOldExports(maxAgeMs: Long = 2L * 60L * 60L * 1000L) {
        val now = System.currentTimeMillis()
        exportDir.listFiles()?.forEach { file ->
            if (file.isFile && now - file.lastModified() > maxAgeMs) {
                file.delete()
            }
        }
    }

    suspend fun prepareForShare(
        items: List<MediaItem>,
        mode: ShareMode,
        videoPreset: VideoExportPreset,
        onProgress: (ExportProgress) -> Unit
    ): List<ExportedMedia> = withContext(Dispatchers.IO) {
        pruneOldExports()
        val outputs = mutableListOf<ExportedMedia>()
        val total = items.size

        items.forEachIndexed { idx, item ->
            if (!isActive) throw CancellationException("Export cancelled")

            val baseFraction = idx.toFloat() / total.coerceAtLeast(1)
            val span = 1f / total.coerceAtLeast(1)

            val exported = when {
                mode == ShareMode.ORIGINAL -> {
                    onProgress(
                        ExportProgress(
                            currentIndex = idx + 1,
                            totalCount = total,
                            overallFraction = baseFraction + span * 0.25f,
                            stageLabel = "正在准备原文件 (${idx + 1}/$total) ${item.displayName}",
                            isRunning = true
                        )
                    )
                    copyOriginalToCache(item)
                }

                item.isPhoto && item.needsCompatibilityConversion() -> {
                    onProgress(
                        ExportProgress(
                            currentIndex = idx + 1,
                            totalCount = total,
                            overallFraction = baseFraction + span * 0.35f,
                            stageLabel = "空间照片提取主视角转 sRGB (${idx + 1}/$total)",
                            isRunning = true
                        )
                    )
                    transcodePhotoToSrgbJpeg(item)
                }

                item.isVideo && (item.isHdr || item.isSpatial || item.sizeBytes > videoPreset.maxTargetBytes) -> {
                    onProgress(
                        ExportProgress(
                            currentIndex = idx + 1,
                            totalCount = total,
                            overallFraction = baseFraction + span * 0.1f,
                            stageLabel = "HDR/空间视频转码 ${videoPreset.title} (${idx + 1}/$total)",
                            isRunning = true
                        )
                    )
                    transcodeVideoToSdrMp4(
                        item = item,
                        preset = videoPreset,
                        onItemProgress = { itemFraction ->
                            onProgress(
                                ExportProgress(
                                    currentIndex = idx + 1,
                                    totalCount = total,
                                    overallFraction = (baseFraction + span * itemFraction).coerceIn(0f, 0.99f),
                                    stageLabel = "转码 SDR MP4 ${(itemFraction * 100).toInt()}% (${idx + 1}/$total)",
                                    isRunning = true
                                )
                            )
                        }
                    )
                }

                else -> {
                    onProgress(
                        ExportProgress(
                            currentIndex = idx + 1,
                            totalCount = total,
                            overallFraction = baseFraction + span * 0.5f,
                            stageLabel = "正在打包兼容媒体 (${idx + 1}/$total)",
                            isRunning = true
                        )
                    )
                    copyOriginalToCache(item)
                }
            }
            outputs.add(exported)
        }

        onProgress(
            ExportProgress(
                currentIndex = total,
                totalCount = total,
                overallFraction = 1f,
                stageLabel = "准备完成",
                isRunning = false
            )
        )
        outputs
    }

    private fun copyOriginalToCache(item: MediaItem): ExportedMedia {
        val safeName = sanitizeFilename(item.displayName)
        val outFile = File(exportDir, "${System.currentTimeMillis()}_${item.id}_$safeName")
        context.contentResolver.openInputStream(item.contentUri)?.use { input ->
            FileOutputStream(outFile).use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        } ?: error("无法读取媒体文件: ${item.displayName}")

        return ExportedMedia(
            source = item,
            file = outFile,
            fileProviderUri = toFileProviderUri(outFile),
            displayName = item.displayName,
            mimeType = item.mimeType,
            sizeBytes = outFile.length(),
            wasTranscoded = false
        )
    }

    private fun transcodePhotoToSrgbJpeg(item: MediaItem): ExportedMedia {
        val baseName = sanitizeFilename(item.displayName.substringBeforeLast('.'))
        val outName = "${baseName}_2D_sRGB.jpg"
        val outFile = File(exportDir, "${System.currentTimeMillis()}_${item.id}_$outName")

        val decoded: Bitmap? = try {
            val source = ImageDecoder.createSource(context.contentResolver, item.contentUri)
            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            }
        } catch (_: Throwable) {
            context.contentResolver.openInputStream(item.contentUri)?.use { stream ->
                val opts = BitmapFactory.Options().apply {
                    inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
                }
                BitmapFactory.decodeStream(stream, null, opts)
            }
        }

        if (decoded == null) {
            return copyOriginalToCache(item)
        }

        try {
            FileOutputStream(outFile).use { fos ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 92, fos)
            }
        } finally {
            decoded.recycle()
        }

        return ExportedMedia(
            source = item,
            file = outFile,
            fileProviderUri = toFileProviderUri(outFile),
            displayName = outName,
            mimeType = "image/jpeg",
            sizeBytes = outFile.length(),
            wasTranscoded = true
        )
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private suspend fun transcodeVideoToSdrMp4(
        item: MediaItem,
        preset: VideoExportPreset,
        onItemProgress: (Float) -> Unit
    ): ExportedMedia {
        val baseName = sanitizeFilename(item.displayName.substringBeforeLast('.'))
        val suffix = if (preset == VideoExportPreset.WECHAT_25MB) "24MB_SDR" else "1080p_SDR"
        val outName = "${baseName}_$suffix.mp4"
        val outFile = File(exportDir, "${System.currentTimeMillis()}_${item.id}_$outName")

        return try {
            runMedia3Transform(
                sourceUri = item.contentUri,
                outputFile = outFile,
                targetHeight = preset.targetHeight,
                onItemProgress = onItemProgress
            )
            ExportedMedia(
                source = item,
                file = outFile,
                fileProviderUri = toFileProviderUri(outFile),
                displayName = outName,
                mimeType = "video/mp4",
                sizeBytes = outFile.length(),
                wasTranscoded = true
            )
        } catch (ce: CancellationException) {
            outFile.delete()
            throw ce
        } catch (_: Throwable) {
            outFile.delete()
            // Graceful fallback to original copy if device codec rejects transform
            copyOriginalToCache(item)
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private suspend fun runMedia3Transform(
        sourceUri: Uri,
        outputFile: File,
        targetHeight: Int,
        onItemProgress: (Float) -> Unit
    ) {
        val mainHandler = Handler(Looper.getMainLooper())
        var activeTransformer: Transformer? = null

        val completed = withContext(Dispatchers.Main) {
            suspendCancellableCoroutine<Unit> { cont ->
                val videoEffects = mutableListOf<Effect>()
                if (targetHeight > 0) {
                    videoEffects.add(Presentation.createForHeight(targetHeight))
                }

                val editedItem = EditedMediaItem.Builder(Media3Item.fromUri(sourceUri))
                    .setEffects(Effects(emptyList(), videoEffects))
                    .build()

                val composition = Composition.Builder(
                    EditedMediaItemSequence.Builder(editedItem).build()
                )
                    .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
                    .build()

                val transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (cont.isActive) cont.resume(Unit)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            if (cont.isActive) cont.resumeWithException(exportException)
                        }
                    })
                    .build()

                activeTransformer = transformer

                val progressHolder = ProgressHolder()
                val pollRunnable = object : Runnable {
                    override fun run() {
                        if (!cont.isActive) return
                        val state = transformer.getProgress(progressHolder)
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onItemProgress((progressHolder.progress / 100f).coerceIn(0f, 0.99f))
                        }
                        mainHandler.postDelayed(this, 120L)
                    }
                }

                cont.invokeOnCancellation {
                    mainHandler.removeCallbacks(pollRunnable)
                    mainHandler.post {
                        try {
                            transformer.cancel()
                        } catch (_: Throwable) {
                        }
                    }
                }

                transformer.start(composition, outputFile.absolutePath)
                mainHandler.postDelayed(pollRunnable, 120L)
            }
        }
        // Keep compiler happy with Unit result
        if (activeTransformer != null) {
            delay(10)
        }
        return completed
    }

    private fun toFileProviderUri(file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    private fun sanitizeFilename(raw: String): String {
        val cleaned = raw.replace(Regex("[^A-Za-z0-9._\\-\\u4E00-\\u9FA5]"), "_")
        return cleaned.ifBlank { "media_${System.currentTimeMillis()}" }.take(80)
    }

    companion object {
        fun estimateTargetBitrateBps(durationMs: Long, maxBytes: Long): Int {
            val safeDurationSec = (durationMs / 1000.0).coerceAtLeast(1.0)
            val audioBitrate = 128_000.0
            val totalBitsPerSec = (maxBytes * 8.0 * 0.92) / safeDurationSec
            return (totalBitsPerSec - audioBitrate).toInt().coerceIn(800_000, 12_000_000)
        }

        fun formatSummaryLabel(mode: ShareMode, preset: VideoExportPreset): String {
            return when (mode) {
                ShareMode.ORIGINAL -> "原文件直发（无损保留空间/HDR/360°）"
                ShareMode.COMPATIBLE_2D -> String.format(
                    Locale.CHINA,
                    "智能兼容 2D · %s",
                    preset.title
                )
            }
        }
    }
}

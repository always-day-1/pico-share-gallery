package com.yky.pico.gallery.media

import android.graphics.Bitmap
import android.net.Uri
import java.util.Locale

enum class MediaType {
    PHOTO,
    VIDEO
}

enum class SpatialFormat(val badgeLabel: String?) {
    NONE(null),
    SPATIAL_PHOTO("3D 空间"),
    SPATIAL_VIDEO("3D 空间"),
    PANORAMA_360("360°")
}

enum class GalleryCategory(val label: String) {
    ALL("全部"),
    PHOTOS("照片"),
    VIDEOS("视频"),
    SPATIAL("空间媒体"),
    PANORAMA("全景"),
    SCREEN_RECORD("录屏"),
    FAVORITES("收藏")
}

enum class SizeFilter(val label: String) {
    ALL("全部大小"),
    UNDER_10MB("< 10MB"),
    BETWEEN_10_AND_50MB("10–50MB"),
    OVER_50MB("> 50MB")
}

data class MediaFilter(
    val searchQuery: String = "",
    val sizeFilter: SizeFilter = SizeFilter.ALL,
    val onlySpatial: Boolean = false,
    val onlyHdr: Boolean = false
) {
    val isActive: Boolean
        get() = searchQuery.isNotBlank() || sizeFilter != SizeFilter.ALL || onlySpatial || onlyHdr
}

data class MediaItem(
    val id: Long,
    val contentUri: Uri,
    val displayName: String,
    val mimeType: String,
    val dateTakenMs: Long,
    val dateModifiedSec: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long = 0L,
    val relativePath: String = "",
    val mediaType: MediaType,
    val spatialFormat: SpatialFormat = SpatialFormat.NONE,
    val isHdr: Boolean = false,
    val isScreenRecord: Boolean = false,
    val isScreenshot: Boolean = false,
    val isFavorite: Boolean = false,
    val diagnosticTags: List<String> = emptyList(),
    val previewBitmap: Bitmap? = null
) {
    val isVideo: Boolean get() = mediaType == MediaType.VIDEO
    val isPhoto: Boolean get() = mediaType == MediaType.PHOTO
    val isSpatial: Boolean
        get() = spatialFormat == SpatialFormat.SPATIAL_PHOTO ||
            spatialFormat == SpatialFormat.SPATIAL_VIDEO
    val isPanorama: Boolean get() = spatialFormat == SpatialFormat.PANORAMA_360

    fun formattedSize(): String {
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            sizeBytes >= gb -> String.format(Locale.US, "%.2f GB", sizeBytes / gb)
            sizeBytes >= mb -> String.format(Locale.US, "%.1f MB", sizeBytes / mb)
            sizeBytes >= kb -> String.format(Locale.US, "%.0f KB", sizeBytes / kb)
            else -> "$sizeBytes B"
        }
    }

    fun formattedDuration(): String {
        if (durationMs <= 0L) return ""
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(1L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun resolutionLabel(): String {
        return if (width > 0 && height > 0) "${width}×${height}" else "未知分辨率"
    }

    fun formatExtension(): String {
        val ext = displayName.substringAfterLast('.', "").uppercase(Locale.US)
        if (ext.isNotEmpty() && ext.length <= 5) return ext
        return when {
            mimeType.contains("heic", ignoreCase = true) -> "HEIC"
            mimeType.contains("heif", ignoreCase = true) -> "HEIF"
            mimeType.contains("jpeg", ignoreCase = true) -> "JPG"
            mimeType.contains("png", ignoreCase = true) -> "PNG"
            mimeType.contains("mp4", ignoreCase = true) -> "MP4"
            mimeType.contains("quicktime", ignoreCase = true) -> "MOV"
            else -> if (isVideo) "VIDEO" else "IMG"
        }
    }

    fun needsCompatibilityConversion(): Boolean {
        val isHeifPhoto = isPhoto && (
            mimeType.contains("heic", ignoreCase = true) ||
                mimeType.contains("heif", ignoreCase = true) ||
                displayName.endsWith(".heic", ignoreCase = true) ||
                displayName.endsWith(".heif", ignoreCase = true)
            )
        return isSpatial || isHdr || isHeifPhoto || (isVideo && sizeBytes > WECHAT_VIDEO_SAFE_BYTES)
    }

    companion object {
        const val WECHAT_VIDEO_SAFE_BYTES: Long = 24L * 1024L * 1024L
        const val WECHAT_VIDEO_LIMIT_BYTES: Long = 25L * 1024L * 1024L
    }
}

data class TimelineSection(
    val id: String,
    val title: String,
    val items: List<MediaItem>
)

package com.yky.pico.gallery.share

import com.yky.pico.gallery.export.ShareMode
import com.yky.pico.gallery.export.VideoExportPreset
import com.yky.pico.gallery.media.MediaItem

sealed class ShareGuardrail {
    data object Clear : ShareGuardrail()

    data class WeChatImageCountExceeded(
        val selectedCount: Int,
        val maxAllowed: Int = WECHAT_MAX_IMAGES
    ) : ShareGuardrail()

    data class WeChatVideoSizeExceeded(
        val oversizedVideos: List<MediaItem>,
        val maxBytes: Long = MediaItem.WECHAT_VIDEO_LIMIT_BYTES
    ) : ShareGuardrail()

    data class TargetNotInstalled(
        val channelName: String,
        val packageName: String
    ) : ShareGuardrail()

    data class SingleItemOnlyChannel(
        val channelName: String,
        val selectedCount: Int
    ) : ShareGuardrail()

    companion object {
        const val WECHAT_MAX_IMAGES: Int = 9
    }
}

object SharePreflightAnalyzer {

    fun analyzeForPinnedChannel(
        channel: ResolvedPinnedChannel,
        items: List<MediaItem>,
        mode: ShareMode,
        videoPreset: VideoExportPreset
    ): ShareGuardrail {
        if (!channel.isInstalled) {
            return ShareGuardrail.TargetNotInstalled(
                channelName = channel.spec.displayName,
                packageName = channel.spec.primaryPackage
            )
        }

        if (channel.spec.singleItemOnly && items.size > 1) {
            return ShareGuardrail.SingleItemOnlyChannel(
                channelName = channel.spec.displayName,
                selectedCount = items.size
            )
        }

        if (channel.spec.id == PinnedChannelId.WECHAT) {
            val photos = items.filter { it.isPhoto }
            if (photos.size > ShareGuardrail.WECHAT_MAX_IMAGES) {
                return ShareGuardrail.WeChatImageCountExceeded(
                    selectedCount = photos.size,
                    maxAllowed = ShareGuardrail.WECHAT_MAX_IMAGES
                )
            }

            val oversizedVideos = items.filter {
                it.isVideo && it.sizeBytes > MediaItem.WECHAT_VIDEO_LIMIT_BYTES
            }
            val alreadyCompressedForWeChat =
                mode == ShareMode.COMPATIBLE_2D && videoPreset == VideoExportPreset.WECHAT_25MB
            if (oversizedVideos.isNotEmpty() && !alreadyCompressedForWeChat) {
                return ShareGuardrail.WeChatVideoSizeExceeded(
                    oversizedVideos = oversizedVideos,
                    maxBytes = MediaItem.WECHAT_VIDEO_LIMIT_BYTES
                )
            }
        }

        return ShareGuardrail.Clear
    }

    fun shouldRecommendCompatible2D(items: List<MediaItem>): Boolean {
        return items.any { it.needsCompatibilityConversion() }
    }

    fun buildCompatibilityHint(items: List<MediaItem>, mode: ShareMode): String? {
        val hasSpatialPhoto = items.any { it.spatialFormat == com.yky.pico.gallery.media.SpatialFormat.SPATIAL_PHOTO }
        val hasSpatialOrHdrVideo = items.any {
            it.isVideo && (it.isSpatial || it.isHdr)
        }
        if (!hasSpatialPhoto && !hasSpatialOrHdrVideo) return null

        return when (mode) {
            ShareMode.COMPATIBLE_2D -> {
                val parts = mutableListOf<String>()
                if (hasSpatialPhoto) parts.add("空间 HEIC 抽主视角转 sRGB 防发灰")
                if (hasSpatialOrHdrVideo) parts.add("HDR/空间视频自动转 SDR MP4")
                "已启用智能兼容：${parts.joinToString(" · ")}"
            }
            ShareMode.ORIGINAL -> {
                "当前为原文件直发：适合 Meta Horizon / 飞书原文件 / 局域网无损传；发微信建议切回「智能兼容 2D」防发灰"
            }
        }
    }
}

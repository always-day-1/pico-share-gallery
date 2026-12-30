package com.yky.pico.gallery.viewmodel

import android.graphics.Bitmap
import com.yky.pico.gallery.export.ExportProgress
import com.yky.pico.gallery.export.ShareMode
import com.yky.pico.gallery.export.VideoExportPreset
import com.yky.pico.gallery.media.GalleryCategory
import com.yky.pico.gallery.media.MediaAccessLevel
import com.yky.pico.gallery.media.MediaFilter
import com.yky.pico.gallery.media.MediaItem
import com.yky.pico.gallery.media.TimelineSection
import com.yky.pico.gallery.quickshot.QuickShotInstantShareState
import com.yky.pico.gallery.quickshot.QuickShotStatusState
import com.yky.pico.gallery.share.DynamicShareApp
import com.yky.pico.gallery.share.ResolvedPinnedChannel
import com.yky.pico.gallery.share.ShareGuardrail

data class QrTransferSessionUi(
    val isActive: Boolean = false,
    val url: String = "",
    val qrBitmap: Bitmap? = null,
    val fileCount: Int = 0
)

data class PendingGuardrailPrompt(
    val guardrail: ShareGuardrail,
    val targetChannel: ResolvedPinnedChannel? = null
)

data class GalleryUiState(
    val accessLevel: MediaAccessLevel = MediaAccessLevel.FULL,
    val isLoading: Boolean = false,
    val allItems: List<MediaItem> = emptyList(),
    val selectedCategory: GalleryCategory = GalleryCategory.ALL,
    val filter: MediaFilter = MediaFilter(),
    val isSearchExpanded: Boolean = false,
    val categoryCounts: Map<GalleryCategory, Int> = emptyMap(),
    val visibleItems: List<MediaItem> = emptyList(),
    val timelineSections: List<TimelineSection> = emptyList(),

    // Multi-select state
    val isSelectionMode: Boolean = false,
    val selectedIds: Set<Long> = emptySet(),

    // Immersive viewer state
    val activePreviewItemId: Long? = null,
    val isPreviewDetailsOpen: Boolean = false,

    // Share Cloud Sheet state
    val isShareSheetOpen: Boolean = false,
    val shareTargetItems: List<MediaItem> = emptyList(),
    val shareMode: ShareMode = ShareMode.COMPATIBLE_2D,
    val videoPreset: VideoExportPreset = VideoExportPreset.WECHAT_25MB,
    val pinnedChannels: List<ResolvedPinnedChannel> = emptyList(),
    val dynamicApps: List<DynamicShareApp> = emptyList(),
    val isLocalSendInstalled: Boolean = false,
    val exportProgress: ExportProgress = ExportProgress(),
    val qrSession: QrTransferSessionUi = QrTransferSessionUi(),
    val pendingGuardrail: PendingGuardrailPrompt? = null,

    // QuickShot Capsule + Mac Bridge + Instant Share/Crop state
    val quickShot: QuickShotStatusState = QuickShotStatusState(),
    val isCapsuleWindowAlive: Boolean = false,
    val instantShareState: QuickShotInstantShareState? = null,

    // Delete confirmation modal
    val pendingDeleteItems: List<MediaItem> = emptyList(),

    // Mac quick-transfer settings modal
    val isSettingsDialogOpen: Boolean = false,
    val macEndpointUrl: String = "http://127.0.0.1:18765",
    val macHealthStatus: String = "待检测（USB 推荐先运行 adb reverse tcp:18765 tcp:18765）",
    val isTestingMacHealth: Boolean = false,
    val isPushingToMac: Boolean = false,
    val localLanIp: String = "",

    // Toast / status feedback banner
    val statusBanner: String? = null
) {
    val activePreviewIndex: Int
        get() = visibleItems.indexOfFirst { it.id == activePreviewItemId }

    val activePreviewItem: MediaItem?
        get() = visibleItems.firstOrNull { it.id == activePreviewItemId }
            ?: allItems.firstOrNull { it.id == activePreviewItemId }

    val selectedItems: List<MediaItem>
        get() = allItems.filter { it.id in selectedIds }
}

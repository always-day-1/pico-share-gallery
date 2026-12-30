package com.yky.pico.gallery.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.yky.pico.gallery.export.ShareMode
import com.yky.pico.gallery.export.VideoExportPreset
import com.yky.pico.gallery.media.GalleryCategory
import com.yky.pico.gallery.media.MediaAccessLevel
import com.yky.pico.gallery.media.MediaItem
import com.yky.pico.gallery.media.MediaType
import com.yky.pico.gallery.media.SpatialFormat
import com.yky.pico.gallery.media.TimelineGrouper
import com.yky.pico.gallery.quickshot.CropRegion
import com.yky.pico.gallery.quickshot.QuickShotCaptureEngine
import com.yky.pico.gallery.quickshot.QuickShotInstantShareState
import com.yky.pico.gallery.quickshot.QuickShotPhase
import com.yky.pico.gallery.quickshot.QuickShotStatusState
import com.yky.pico.gallery.share.DynamicShareApp
import com.yky.pico.gallery.share.PinnedChannelId
import com.yky.pico.gallery.share.ResolvedPinnedChannel
import com.yky.pico.gallery.share.ShareChannelCatalog
import com.yky.pico.gallery.transfer.QrCodeGenerator
import com.yky.pico.gallery.ui.screens.GalleryMainScreen
import com.yky.pico.gallery.ui.screens.MediaPreviewScreen
import com.yky.pico.gallery.ui.screens.QuickShotCapsulePanel
import com.yky.pico.gallery.ui.screens.QuickShotCapsuleWindowContainer
import com.yky.pico.gallery.ui.screens.QuickShotInstantShareSheet
import com.yky.pico.gallery.ui.screens.ShareCloudSheet
import com.yky.pico.gallery.ui.screens.TransferSettingsDialog
import com.yky.pico.gallery.ui.theme.CloudCrystalColors
import com.yky.pico.gallery.ui.theme.CloudCrystalTheme
import com.yky.pico.gallery.ui.theme.CloudCrystalTypography
import com.yky.pico.gallery.ui.theme.cloudCrystalGlass
import com.yky.pico.gallery.viewmodel.GalleryUiState
import com.yky.pico.gallery.viewmodel.QrTransferSessionUi
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Headless high-resolution Compose UI renderer producing authentic 1360x820 PNG screenshots
 * of all four core PICO OS 6.4.0 Cloud Crystal states into `docs/ui-previews/`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1360dp-h820dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CloudCrystalUiPreviewRendererTest {

    private val outputDir: File by lazy {
        val projectRoot = File(System.getProperty("user.dir") ?: ".").let { cwd ->
            if (cwd.name == "app") cwd.parentFile else cwd
        }
        File(projectRoot, "docs/ui-preview-v1.2").apply { mkdirs() }
    }

    private val cjkFontFamily: FontFamily by lazy {
        val candidates = listOf(
            "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
            "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
        )
        val existing = candidates.firstOrNull { File(it).exists() }
        if (existing != null) {
            try {
                FontFamily(Typeface.createFromFile(existing))
            } catch (_: Throwable) {
                FontFamily.SansSerif
            }
        } else {
            FontFamily.SansSerif
        }
    }

    @Test
    fun renderAllFourCloudCrystalUiScreensToPng() {
        val items = buildSampleGalleryItems()
        val zone = ZoneId.of("Asia/Shanghai")
        val nowMs = LocalDateTime.of(2026, 12, 29, 22, 30).atZone(zone).toInstant().toEpochMilli()
        val sections = TimelineGrouper.groupByTimeline(items, nowMillis = nowMs, zoneId = zone)
        val counts = TimelineGrouper.categoryCounts(items)

        val baseState = GalleryUiState(
            accessLevel = MediaAccessLevel.FULL,
            allItems = items,
            selectedCategory = GalleryCategory.ALL,
            categoryCounts = counts,
            visibleItems = items,
            timelineSections = sections,
            isCapsuleWindowAlive = true,
            quickShot = QuickShotStatusState(
                autoPushToMac = true,
                macReachable = true,
                macAdbReady = true
            ),
            localLanIp = "192.168.31.88"
        )

        // 1. Main Gallery Screen (Sidebar + Timeline Grid + Spatial/360/HDR/ScreenRecord/Video Badges)
        renderToPng("01_gallery_main.png") {
            SpatialRoomStageBackdrop {
                GalleryMainScreen(
                    state = baseState,
                    onSelectCategory = {},
                    onToggleSearch = {},
                    onSearchQueryChange = {},
                    onSizeFilterChange = {},
                    onToggleSpatialFilter = {},
                    onToggleSelectionMode = {},
                    onExitSelectionMode = {},
                    onItemClick = {},
                    onItemLongClick = {},
                    onToggleSectionSelected = {},
                    onRefresh = {},
                    onOpenSettings = {},
                    onRequestPermissions = {},
                    onShareSelected = {},
                    onToggleFavoriteSelected = {},
                    onDeleteSelected = {}
                )
            }
        }

        // 2. Multi-Select State + Centered Floating Cloud Crystal Pill Dock
        val multiSelectState = baseState.copy(
            isSelectionMode = true,
            selectedIds = setOf(1L, 2L, 4L)
        )
        renderToPng("02_gallery_multiselect.png") {
            SpatialRoomStageBackdrop {
                GalleryMainScreen(
                    state = multiSelectState,
                    onSelectCategory = {},
                    onToggleSearch = {},
                    onSearchQueryChange = {},
                    onSizeFilterChange = {},
                    onToggleSpatialFilter = {},
                    onToggleSelectionMode = {},
                    onExitSelectionMode = {},
                    onItemClick = {},
                    onItemLongClick = {},
                    onToggleSectionSelected = {},
                    onRefresh = {},
                    onOpenSettings = {},
                    onRequestPermissions = {},
                    onShareSelected = {},
                    onToggleFavoriteSelected = {},
                    onDeleteSelected = {}
                )
            }
        }

        // 3. Immersive Preview Screen (Spatial Photo + Metadata Pills + Details Drawer + Floating Dock)
        renderToPng("03_immersive_preview.png") {
            SpatialRoomStageBackdrop {
                MediaPreviewScreen(
                    item = items[0],
                    currentIndex = 0,
                    totalCount = items.size,
                    isDetailsOpen = true,
                    onBack = {},
                    onPrevious = {},
                    onNext = {},
                    onShare = {},
                    onPushToMac = {},
                    onToggleFavorite = {},
                    onDelete = {},
                    onToggleDetails = {}
                )
            }
        }

        // 4. Omnichannel Cloud Crystal Share Sheet (Dual-Mode + Feishu/WeChat/Meta + Dynamic + Live QR + Mac)
        val installedIds = setOf(
            PinnedChannelId.FEISHU,
            PinnedChannelId.WECHAT,
            PinnedChannelId.WHATSAPP,
            PinnedChannelId.INSTAGRAM,
            PinnedChannelId.INSTAGRAM_STORY,
            PinnedChannelId.MESSENGER,
            PinnedChannelId.META_HORIZON
        )
        val mockPinned = ShareChannelCatalog.PINNED_CHANNELS.map { spec ->
            ResolvedPinnedChannel(
                spec = spec,
                installedPackage = if (spec.id in installedIds) spec.primaryPackage else null,
                appIcon = null
            )
        }
        val mockDynamic = listOf(
            DynamicShareApp("org.telegram.messenger", "ShareAct", "Telegram"),
            DynamicShareApp("com.xingin.xhs", "ShareAct", "小红书"),
            DynamicShareApp("com.ss.android.ugc.aweme", "ShareAct", "抖音"),
            DynamicShareApp("com.google.android.apps.docs", "ShareAct", "Google Drive")
        )
        val qrUrl = "http://192.168.31.88:54820/"
        val qrBitmap = QrCodeGenerator.generateBitmap(qrUrl, 320)

        renderToPng("04_share_cloud_sheet.png") {
            SpatialRoomStageBackdrop {
                Box(modifier = Modifier.fillMaxSize()) {
                    GalleryMainScreen(
                        state = multiSelectState,
                        onSelectCategory = {},
                        onToggleSearch = {},
                        onSearchQueryChange = {},
                        onSizeFilterChange = {},
                        onToggleSpatialFilter = {},
                        onToggleSelectionMode = {},
                        onExitSelectionMode = {},
                        onItemClick = {},
                        onItemLongClick = {},
                        onToggleSectionSelected = {},
                        onRefresh = {},
                        onOpenSettings = {},
                        onRequestPermissions = {},
                        onShareSelected = {},
                        onToggleFavoriteSelected = {},
                        onDeleteSelected = {}
                    )
                    ShareCloudSheet(
                        items = listOf(items[0], items[1], items[3]),
                        shareMode = ShareMode.COMPATIBLE_2D,
                        videoPreset = VideoExportPreset.WECHAT_25MB,
                        pinnedChannels = mockPinned,
                        dynamicApps = mockDynamic,
                        isLocalSendInstalled = true,
                        exportProgress = com.yky.pico.gallery.export.ExportProgress(),
                        qrSession = QrTransferSessionUi(
                            isActive = true,
                            url = qrUrl,
                            qrBitmap = qrBitmap,
                            fileCount = 3
                        ),
                        pendingGuardrail = null,
                        macEndpointUrl = "http://127.0.0.1:18765",
                        isPushingToMac = false,
                        onSelectShareMode = {},
                        onSelectVideoPreset = {},
                        onCancelExport = {},
                        onPinnedChannelClick = {},
                        onDynamicAppClick = {},
                        onSystemChooserClick = {},
                        onStartQrTransfer = {},
                        onStopQrTransfer = {},
                        onPushToMac = {},
                        onLocalSendClick = {},
                        onOpenSettings = {},
                        onDismissGuardrail = {},
                        onResolveWeChat24Mb = {},
                        onResolveSendSubset = {},
                        onClose = {}
                    )
                }
            }
        }

        // 5. Immersive Video Preview (Spatial 3D HDR Video + Cloud Crystal Media3 Playback Controls)
        renderToPng("05_video_preview.png") {
            SpatialRoomStageBackdrop {
                MediaPreviewScreen(
                    item = items[1],
                    currentIndex = 1,
                    totalCount = items.size,
                    isDetailsOpen = false,
                    onBack = {},
                    onPrevious = {},
                    onNext = {},
                    onShare = {},
                    onPushToMac = {},
                    onToggleFavorite = {},
                    onDelete = {},
                    onToggleDetails = {}
                )
            }
        }

        // 6. Independent Second Spatial Window: v1.2.1 Compact 3-Key Mint Donggua Capsule (246×64dp, R32/R26)
        val capsuleReady = QuickShotStatusState(
            phase = QuickShotPhase.IDLE,
            autoPushToMac = true,
            macReachable = true,
            macAdbReady = true
        )
        val capsuleCapturing = QuickShotStatusState(
            phase = QuickShotPhase.CAPTURING,
            autoPushToMac = true,
            macReachable = true,
            macAdbReady = true
        )
        val capsuleCountdown = QuickShotStatusState(
            phase = QuickShotPhase.COUNTDOWN,
            countdownSeconds = 2,
            statusText = "2s 后截屏...",
            autoPushToMac = true,
            macReachable = true,
            macAdbReady = true
        )
        val capsuleSuccess = QuickShotStatusState(
            phase = QuickShotPhase.SUCCESS,
            statusText = "已存相册 · 已复制到 Mac",
            activeEngine = QuickShotCaptureEngine.MAC_ADB,
            autoPushToMac = true,
            macReachable = true,
            macAdbReady = true,
            lastFeedbackIsSuccess = true
        )
        val capsuleError = QuickShotStatusState(
            phase = QuickShotPhase.ERROR,
            statusText = "未连接 Mac",
            autoPushToMac = true,
            macReachable = false,
            macAdbReady = false
        )

        renderToPng("06_quickshot_capsule.png") {
            BrightLivingRoomStageBackdrop {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(CloudCrystalColors.OverlaySurface)
                                    .border(1.dp, CloudCrystalColors.LineHairline, RoundedCornerShape(22.dp))
                                    .padding(horizontal = 20.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = "v1.2.1 3 键薄荷冬瓜胶囊（246×64dp · R32/R26 · 贴底紧挨拖动手柄）",
                                    style = CloudCrystalTypography.displayTitle().copy(fontSize = 19.sp)
                                )
                                Text(
                                    text = "深烟熏磨砂底 #E6131B28 告别发白肥皂条 · 薄荷青截屏键呼应品牌图标 · 同步开关移至设置默认开启",
                                    style = CloudCrystalTypography.bodySmall().copy(
                                        fontSize = 12.5.sp,
                                        color = CloudCrystalColors.TextSecondary
                                    )
                                )
                            }

                            Spacer(modifier = Modifier.width(16.dp))

                            // Simulated 320×180dp PICO OS clamped window over bright living room
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(320.dp, 180.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .border(1.dp, Color(0x6634D399), RoundedCornerShape(20.dp))
                                ) {
                                    Text(
                                        text = "PICO OS 320×180dp 窗口（透明区）",
                                        style = CloudCrystalTypography.badge().copy(
                                            color = Color(0xCC1E293B),
                                            fontSize = 10.sp
                                        ),
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .padding(top = 8.dp)
                                    )
                                    QuickShotCapsuleWindowContainer(
                                        status = capsuleReady,
                                        onImmediateShot = {},
                                        onDelayedShot = {},
                                        onOpenGallery = {}
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color(0x991E293B))
                                    )
                                    Box(
                                        modifier = Modifier
                                            .width(72.dp)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color(0xB31E293B))
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .cloudCrystalGlass(
                                    cornerRadius = 28.dp,
                                    topColor = CloudCrystalColors.OverlaySurface,
                                    bottomColor = CloudCrystalColors.OverlaySurface,
                                    bordered = true
                                )
                                .padding(20.dp),
                            verticalArrangement = Arrangement.SpaceEvenly
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CapsuleStateShowcaseCard(
                                    title = "① 就绪态 · 3 键高对比薄荷胶囊",
                                    subtitle = "截屏键薄荷微光呼应图标，2s 延时与打开相册纯白锐利",
                                    status = capsuleReady
                                )
                                CapsuleStateShowcaseCard(
                                    title = "② 静默截屏态 · 薄荷青转环",
                                    subtitle = "按钮紧凑圆润 76×54dp，截屏中平滑旋转反馈",
                                    status = capsuleCapturing
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CapsuleStateShowcaseCard(
                                    title = "③ 2s 延时倒计时态 · 薄荷进度弧 + 数字",
                                    subtitle = "点击「取消」随时中止，顺时针扫满 360°",
                                    status = capsuleCountdown
                                )
                                CapsuleStateShowcaseCard(
                                    title = "④ 截屏成功 · 绿勾「已存」脉冲",
                                    subtitle = "默认静默同步 Mac 剪贴板，1.2s 自动复原",
                                    status = capsuleSuccess
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CapsuleStateShowcaseCard(
                                    title = "⑤ 异常 / Mac 未连 · 红 ! 提示",
                                    subtitle = "无残留无障碍引导，支持系统快捷键截屏自动收录",
                                    status = capsuleError
                                )
                                CapsuleStateShowcaseCard(
                                    title = "⑥ 亮色客厅对比度实测（浅底模拟）",
                                    subtitle = "90% 深烟熏玻璃底 #E6131B28 在明亮墙面前依旧锐利",
                                    status = capsuleReady,
                                    lightPreviewCard = true
                                )
                            }
                        }
                    }
                }
            }
        }

        // 7. Post-Capture Compact Cloud Crystal Instant Share + Free-Drag Crop Sheet
        val recentShot = MediaItem(
            id = 801L,
            contentUri = Uri.parse("content://preview/801"),
            displayName = "Screenshot_20261230_113520_SpacePro.png",
            mimeType = "image/png",
            dateTakenMs = nowMs,
            dateModifiedSec = nowMs / 1000L,
            sizeBytes = 3_680_000L,
            width = 2560,
            height = 1440,
            relativePath = "Pictures/Screenshots/",
            mediaType = MediaType.PHOTO,
            isScreenshot = true,
            previewBitmap = drawScenicPhoto(SceneKind.XR_STUDIO, 960, 540)
        )

        renderToPng("07_quickshot_instant_share.png") {
            SpatialRoomStageBackdrop {
                Box(modifier = Modifier.fillMaxSize()) {
                    GalleryMainScreen(
                        state = baseState,
                        onSelectCategory = {},
                        onToggleSearch = {},
                        onSearchQueryChange = {},
                        onSizeFilterChange = {},
                        onToggleSpatialFilter = {},
                        onToggleSelectionMode = {},
                        onExitSelectionMode = {},
                        onItemClick = {},
                        onItemLongClick = {},
                        onToggleSectionSelected = {},
                        onRefresh = {},
                        onOpenSettings = {},
                        onRequestPermissions = {},
                        onShareSelected = {},
                        onToggleFavoriteSelected = {},
                        onDeleteSelected = {}
                    )
                    QuickShotInstantShareSheet(
                        state = QuickShotInstantShareState(
                            screenshot = recentShot,
                            cropRegion = CropRegion(0.14f, 0.16f, 0.84f, 0.82f),
                            capturedAgoLabel = "0.4s 前捕获 · 5s 防抖去重",
                            isDispatching = false,
                            qrSession = QrTransferSessionUi()
                        ),
                        pinnedChannels = mockPinned,
                        autoPushToMac = false,
                        onCropChange = {},
                        onResetCrop = {},
                        onShareToChannel = {},
                        onPushToMac = {},
                        onStartQrTransfer = {},
                        onStopQrTransfer = {},
                        onOpenFullShareSheet = {},
                        onToggleAutoPushMac = {},
                        onDismiss = {}
                    )
                }
            }
        }

        // 8. Cloud Crystal Frost Settings Screen (Zero Accessibility, Manual Rescan & LAN IP)
        renderToPng("08_settings_frost.png") {
            SpatialRoomStageBackdrop {
                TransferSettingsDialog(
                    macEndpointUrl = "http://127.0.0.1:18765",
                    macHealthStatus = "连通成功：Darwin · ADB 原生截屏就绪",
                    isTestingHealth = false,
                    localLanIp = "192.168.31.88",
                    videoPreset = VideoExportPreset.WECHAT_25MB,
                    quickShot = capsuleReady,
                    onEndpointChange = {},
                    onTestHealth = {},
                    onSelectVideoPreset = {},
                    onToggleAutoPushMac = {},
                    onRefreshMedia = {},
                    onClose = {}
                )
            }
        }

        val expected = listOf(
            "01_gallery_main.png",
            "02_gallery_multiselect.png",
            "03_immersive_preview.png",
            "04_share_cloud_sheet.png",
            "05_video_preview.png",
            "06_quickshot_capsule.png",
            "07_quickshot_instant_share.png",
            "08_settings_frost.png"
        )
        expected.forEach { name ->
            val file = File(outputDir, name)
            assertTrue("Missing preview $name", file.exists() && file.length() > 15_000L)
        }
    }

    @Test
    fun quickShotCapsulePanelMeasuresExactly246x64Dp() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        val composeView = ComposeView(activity).apply {
            setContent {
                com.yky.pico.gallery.ui.theme.SafePicoTheme {
                    CloudCrystalTheme(fontFamily = cjkFontFamily) {
                        QuickShotCapsulePanel(
                            status = QuickShotStatusState(
                                phase = QuickShotPhase.IDLE,
                                autoPushToMac = true,
                                macReachable = true,
                                macAdbReady = true
                            ),
                            onImmediateShot = {},
                            onDelayedShot = {},
                            onOpenGallery = {}
                        )
                    }
                }
            }
        }
        activity.setContentView(composeView)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val wSpec = View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.AT_MOST)
        val hSpec = View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.AT_MOST)
        composeView.measure(wSpec, hSpec)
        composeView.layout(0, 0, composeView.measuredWidth, composeView.measuredHeight)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        // At mdpi (1dp = 1px), the compact 3-key Mint pill must measure exactly 246x64dp
        org.junit.Assert.assertEquals(246, composeView.measuredWidth)
        org.junit.Assert.assertEquals(64, composeView.measuredHeight)
        controller.pause().stop().destroy()
    }

    @Test
    fun quickShotCapsuleWindowBottomAlignsIn320x180ClampedWindow() {
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        var pillLeft = -1f
        var pillTop = -1f
        var pillRight = -1f
        var pillBottom = -1f
        val composeView = ComposeView(activity).apply {
            layoutParams = ViewGroup.LayoutParams(1360, 820)
            setContent {
                com.yky.pico.gallery.ui.theme.SafePicoTheme {
                    CloudCrystalTheme(fontFamily = cjkFontFamily) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopStart
                        ) {
                            Box(modifier = Modifier.size(320.dp, 180.dp)) {
                                QuickShotCapsuleWindowContainer(
                                    status = QuickShotStatusState(),
                                    onImmediateShot = {},
                                    onDelayedShot = {},
                                    onOpenGallery = {},
                                    panelModifier = Modifier.onGloballyPositioned { coords ->
                                        val rect = coords.boundsInRoot()
                                        pillLeft = rect.left
                                        pillTop = rect.top
                                        pillRight = rect.right
                                        pillBottom = rect.bottom
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
        activity.setContentView(composeView)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val wSpec = View.MeasureSpec.makeMeasureSpec(1360, View.MeasureSpec.EXACTLY)
        val hSpec = View.MeasureSpec.makeMeasureSpec(820, View.MeasureSpec.EXACTLY)
        composeView.measure(wSpec, hSpec)
        composeView.layout(0, 0, 1360, 820)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        composeView.measure(wSpec, hSpec)
        composeView.layout(0, 0, 1360, 820)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        // Inside the 320×180dp clamped window at (0,0):
        // horizontally centered -> left=(320-246)/2=37, right=283;
        // bottom-aligned with 12dp bottom padding -> bottom=180-12=168, top=168-64=104
        org.junit.Assert.assertEquals(37f, pillLeft, 1f)
        org.junit.Assert.assertEquals(283f, pillRight, 1f)
        org.junit.Assert.assertEquals(104f, pillTop, 1f)
        org.junit.Assert.assertEquals(168f, pillBottom, 1f)
        controller.pause().stop().destroy()
    }

    @Composable
    private fun CapsuleStateShowcaseCard(
        title: String,
        subtitle: String,
        status: QuickShotStatusState,
        lightPreviewCard: Boolean = false
    ) {
        val cardBg = if (lightPreviewCard) Color(0xFFDCE4E8) else CloudCrystalColors.CardSurface
        val titleColor = if (lightPreviewCard) Color(0xFF0F172A) else CloudCrystalColors.TextPrimary
        val subColor = if (lightPreviewCard) Color(0xFF334155) else CloudCrystalColors.TextTertiary
        Column(
            modifier = Modifier
                .width(560.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(cardBg)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = CloudCrystalTypography.labelMedium().copy(fontSize = 13.sp, color = titleColor)
                )
                Text(
                    text = subtitle,
                    style = CloudCrystalTypography.bodySmall().copy(fontSize = 11.sp, color = subColor)
                )
            }
            QuickShotCapsulePanel(
                status = status,
                onImmediateShot = {},
                onDelayedShot = {},
                onOpenGallery = {}
            )
        }
    }

    @Composable
    private fun BrightLivingRoomStageBackdrop(content: @Composable () -> Unit) {
        // Simulates PICO OS 6 bright sunlit living room passthrough wall + soft sage accent
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFFDCD9D1),
                            Color(0xFFCFD4D2),
                            Color(0xFFB5C7C4)
                        )
                    )
                )
                .padding(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(28.dp))
            ) {
                content()
            }
        }
    }

    private fun renderToPng(filename: String, content: @Composable () -> Unit) {
        val widthPx = 1360
        val heightPx = 820
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()

        val composeView = ComposeView(activity).apply {
            layoutParams = ViewGroup.LayoutParams(widthPx, heightPx)
            setContent {
                com.yky.pico.gallery.ui.theme.SafePicoTheme {
                    CloudCrystalTheme(fontFamily = cjkFontFamily) {
                        content()
                    }
                }
            }
        }
        activity.setContentView(composeView)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val wSpec = View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY)
        val hSpec = View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
        composeView.measure(wSpec, hSpec)
        composeView.layout(0, 0, widthPx, heightPx)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        composeView.measure(wSpec, hSpec)
        composeView.layout(0, 0, widthPx, heightPx)

        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        composeView.draw(canvas)

        val outFile = File(outputDir, filename)
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }
        bitmap.recycle()
        controller.pause().stop().destroy()
    }

    @Composable
    private fun SpatialRoomStageBackdrop(content: @Composable () -> Unit) {
        // Subtle ambient MR dark-room living space backdrop simulating PICO Space Pro passthrough
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF28344B),
                            Color(0xFF171E2C),
                            Color(0xFF0C1018)
                        )
                    )
                )
                .padding(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(28.dp))
            ) {
                content()
            }
        }
    }

    private fun buildSampleGalleryItems(): List<MediaItem> {
        val zone = ZoneId.of("Asia/Shanghai")
        fun ts(month: Int, day: Int, hour: Int, min: Int): Long =
            LocalDateTime.of(2026, month, day, hour, min).atZone(zone).toInstant().toEpochMilli()

        return listOf(
            MediaItem(
                id = 1L,
                contentUri = Uri.parse("content://preview/1"),
                displayName = "PICO_Spatial_AlpineSunset.heic",
                mimeType = "image/heic",
                dateTakenMs = ts(12, 29, 21, 45),
                dateModifiedSec = ts(12, 29, 21, 45) / 1000L,
                sizeBytes = 8_640_000L,
                width = 4096,
                height = 2048,
                relativePath = "DCIM/PICO/Spatial/",
                mediaType = MediaType.PHOTO,
                spatialFormat = SpatialFormat.SPATIAL_PHOTO,
                isHdr = true,
                isFavorite = true,
                diagnosticTags = listOf("ftyp:heic", "ISOBMFF:stvi", "ISOBMFF:iref", "HDR:PQ"),
                previewBitmap = drawScenicPhoto(SceneKind.ALPINE_SUNSET, 640, 480)
            ),
            MediaItem(
                id = 2L,
                contentUri = Uri.parse("content://preview/2"),
                displayName = "MVHEVC_TokyoNight_3D.mp4",
                mimeType = "video/mp4",
                dateTakenMs = ts(12, 29, 19, 20),
                dateModifiedSec = ts(12, 29, 19, 20) / 1000L,
                sizeBytes = 46_200_000L,
                width = 3840,
                height = 2160,
                durationMs = 84_000L,
                relativePath = "DCIM/PICO/Spatial/",
                mediaType = MediaType.VIDEO,
                spatialFormat = SpatialFormat.SPATIAL_VIDEO,
                isHdr = true,
                diagnosticTags = listOf("ftyp:mp42", "ISOBMFF:lhvC", "ISOBMFF:vexu", "HDR:HLG"),
                previewBitmap = drawScenicPhoto(SceneKind.CYBER_CITY, 480, 480)
            ),
            MediaItem(
                id = 3L,
                contentUri = Uri.parse("content://preview/3"),
                displayName = "VR360_StarryDesert.jpg",
                mimeType = "image/jpeg",
                dateTakenMs = ts(12, 29, 16, 10),
                dateModifiedSec = ts(12, 29, 16, 10) / 1000L,
                sizeBytes = 14_800_000L,
                width = 7680,
                height = 3840,
                relativePath = "Pictures/PICO/Panorama/",
                mediaType = MediaType.PHOTO,
                spatialFormat = SpatialFormat.PANORAMA_360,
                diagnosticTags = listOf("XMP:GPano"),
                previewBitmap = drawScenicPhoto(SceneKind.STARRY_DESERT, 480, 480)
            ),
            MediaItem(
                id = 4L,
                contentUri = Uri.parse("content://preview/4"),
                displayName = "ScreenRecord_SpacePro_UI.mp4",
                mimeType = "video/mp4",
                dateTakenMs = ts(12, 29, 14, 5),
                dateModifiedSec = ts(12, 29, 14, 5) / 1000L,
                sizeBytes = 31_500_000L,
                width = 2560,
                height = 1440,
                durationMs = 52_000L,
                relativePath = "Movies/PICO/ScreenRecords/",
                mediaType = MediaType.VIDEO,
                isScreenRecord = true,
                isFavorite = true,
                diagnosticTags = listOf("Path:ScreenRecord"),
                previewBitmap = drawScenicPhoto(SceneKind.XR_STUDIO, 480, 480)
            ),
            MediaItem(
                id = 5L,
                contentUri = Uri.parse("content://preview/5"),
                displayName = "IMG_CoastalAurora.jpg",
                mimeType = "image/jpeg",
                dateTakenMs = ts(12, 29, 11, 30),
                dateModifiedSec = ts(12, 29, 11, 30) / 1000L,
                sizeBytes = 5_120_000L,
                width = 4032,
                height = 3024,
                relativePath = "DCIM/Camera/",
                mediaType = MediaType.PHOTO,
                previewBitmap = drawScenicPhoto(SceneKind.AURORA_COAST, 480, 480)
            ),
            MediaItem(
                id = 6L,
                contentUri = Uri.parse("content://preview/6"),
                displayName = "PICO_Spatial_ZenGarden.heic",
                mimeType = "image/heic",
                dateTakenMs = ts(12, 28, 20, 15),
                dateModifiedSec = ts(12, 28, 20, 15) / 1000L,
                sizeBytes = 7_900_000L,
                width = 4096,
                height = 2048,
                relativePath = "DCIM/PICO/Spatial/",
                mediaType = MediaType.PHOTO,
                spatialFormat = SpatialFormat.SPATIAL_PHOTO,
                isFavorite = true,
                previewBitmap = drawScenicPhoto(SceneKind.GOLDEN_FOREST, 480, 480)
            ),
            MediaItem(
                id = 7L,
                contentUri = Uri.parse("content://preview/7"),
                displayName = "VID_OceanWave_4K.mp4",
                mimeType = "video/mp4",
                dateTakenMs = ts(12, 28, 17, 40),
                dateModifiedSec = ts(12, 28, 17, 40) / 1000L,
                sizeBytes = 22_400_000L,
                width = 3840,
                height = 2160,
                durationMs = 29_000L,
                relativePath = "Movies/PICO/",
                mediaType = MediaType.VIDEO,
                previewBitmap = drawScenicPhoto(SceneKind.OCEAN_HORIZON, 480, 480)
            ),
            MediaItem(
                id = 8L,
                contentUri = Uri.parse("content://preview/8"),
                displayName = "Screenshot_CloudCrystal.png",
                mimeType = "image/png",
                dateTakenMs = ts(12, 28, 14, 12),
                dateModifiedSec = ts(12, 28, 14, 12) / 1000L,
                sizeBytes = 3_400_000L,
                width = 2560,
                height = 1440,
                relativePath = "Pictures/Screenshots/",
                mediaType = MediaType.PHOTO,
                isScreenshot = true,
                previewBitmap = drawScenicPhoto(SceneKind.NEBULA_GLASS, 480, 480)
            ),
            MediaItem(
                id = 9L,
                contentUri = Uri.parse("content://preview/9"),
                displayName = "VR360_MountainPeak.jpg",
                mimeType = "image/jpeg",
                dateTakenMs = ts(12, 28, 10, 5),
                dateModifiedSec = ts(12, 28, 10, 5) / 1000L,
                sizeBytes = 12_900_000L,
                width = 7680,
                height = 3840,
                relativePath = "Pictures/PICO/Panorama/",
                mediaType = MediaType.PHOTO,
                spatialFormat = SpatialFormat.PANORAMA_360,
                previewBitmap = drawScenicPhoto(SceneKind.GLACIER_PEAK, 480, 480)
            ),
            MediaItem(
                id = 10L,
                contentUri = Uri.parse("content://preview/10"),
                displayName = "ScreenRecord_SpatialDemo.mp4",
                mimeType = "video/mp4",
                dateTakenMs = ts(12, 28, 9, 0),
                dateModifiedSec = ts(12, 28, 9, 0) / 1000L,
                sizeBytes = 19_800_000L,
                width = 2560,
                height = 1440,
                durationMs = 38_000L,
                relativePath = "Movies/PICO/ScreenRecords/",
                mediaType = MediaType.VIDEO,
                isScreenRecord = true,
                previewBitmap = drawScenicPhoto(SceneKind.SOLAR_DOME, 480, 480)
            ),
            MediaItem(
                id = 11L,
                contentUri = Uri.parse("content://preview/11"),
                displayName = "IMG_WinterLake.jpg",
                mimeType = "image/jpeg",
                dateTakenMs = ts(12, 15, 18, 0),
                dateModifiedSec = ts(12, 15, 18, 0) / 1000L,
                sizeBytes = 6_200_000L,
                width = 4032,
                height = 3024,
                relativePath = "DCIM/Camera/",
                mediaType = MediaType.PHOTO,
                previewBitmap = drawScenicPhoto(SceneKind.ALPINE_SUNSET, 480, 480)
            ),
            MediaItem(
                id = 12L,
                contentUri = Uri.parse("content://preview/12"),
                displayName = "MVHEVC_ConcertStage.mp4",
                mimeType = "video/mp4",
                dateTakenMs = ts(12, 12, 21, 0),
                dateModifiedSec = ts(12, 12, 21, 0) / 1000L,
                sizeBytes = 58_400_000L,
                width = 3840,
                height = 2160,
                durationMs = 112_000L,
                relativePath = "DCIM/PICO/Spatial/",
                mediaType = MediaType.VIDEO,
                spatialFormat = SpatialFormat.SPATIAL_VIDEO,
                isHdr = true,
                previewBitmap = drawScenicPhoto(SceneKind.CYBER_CITY, 480, 480)
            )
        )
    }

    private enum class SceneKind {
        ALPINE_SUNSET, CYBER_CITY, STARRY_DESERT, XR_STUDIO, AURORA_COAST,
        GOLDEN_FOREST, OCEAN_HORIZON, NEBULA_GLASS, GLACIER_PEAK, SOLAR_DOME
    }

    private fun drawScenicPhoto(kind: SceneKind, w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        val palette = when (kind) {
            SceneKind.ALPINE_SUNSET -> intArrayOf(0xFF1D2452.toInt(), 0xFFD95B7A.toInt(), 0xFFFFB469.toInt(), 0xFFFFF1C1.toInt(), 0xFF33264A.toInt(), 0xFF1A1630.toInt())
            SceneKind.CYBER_CITY -> intArrayOf(0xFF0A0F2C.toInt(), 0xFF281959.toInt(), 0xFF0F4C81.toInt(), 0xFF4FD1FF.toInt(), 0xFF131D3E.toInt(), 0xFF090F22.toInt())
            SceneKind.STARRY_DESERT -> intArrayOf(0xFF070C1F.toInt(), 0xFF1B2E5E.toInt(), 0xFF8C5A4C.toInt(), 0xFFE6F0FF.toInt(), 0xFF4B3038.toInt(), 0xFF261822.toInt())
            SceneKind.XR_STUDIO -> intArrayOf(0xFF14223E.toInt(), 0xFF234B88.toInt(), 0xFF1D2A44.toInt(), 0xFF6BCBFF.toInt(), 0xFF1A3058.toInt(), 0xFF111C33.toInt())
            SceneKind.AURORA_COAST -> intArrayOf(0xFF071B2E.toInt(), 0xFF168A7E.toInt(), 0xFF1E3F66.toInt(), 0xFF8CFFE0.toInt(), 0xFF0F2D46.toInt(), 0xFF081B2C.toInt())
            SceneKind.GOLDEN_FOREST -> intArrayOf(0xFF2B2219.toInt(), 0xFFB86B2B.toInt(), 0xFFF2B857.toInt(), 0xFFFFE7A6.toInt(), 0xFF4D2E1B.toInt(), 0xFF2A180F.toInt())
            SceneKind.OCEAN_HORIZON -> intArrayOf(0xFF0D3B66.toInt(), 0xFF1D7FA8.toInt(), 0xFF67C6D9.toInt(), 0xFFFFF3CC.toInt(), 0xFF0E4B70.toInt(), 0xFF092E4A.toInt())
            SceneKind.NEBULA_GLASS -> intArrayOf(0xFF1C1438.toInt(), 0xFF4E2A84.toInt(), 0xFF235FA4.toInt(), 0xFFB48EFF.toInt(), 0xFF261C4D.toInt(), 0xFF14112E.toInt())
            SceneKind.GLACIER_PEAK -> intArrayOf(0xFF18304F.toInt(), 0xFF4E7CA8.toInt(), 0xFFD9ECFF.toInt(), 0xFFFFFFFF.toInt(), 0xFF3E6184.toInt(), 0xFF1F3854.toInt())
            SceneKind.SOLAR_DOME -> intArrayOf(0xFF1E1A36.toInt(), 0xFF5D3A7A.toInt(), 0xFFE87A64.toInt(), 0xFFFFD8A8.toInt(), 0xFF35234A.toInt(), 0xFF1B142C.toInt())
        }
        val topColor = palette[0]
        val midColor = palette[1]
        val botColor = palette[2]
        val sunColor = palette[3]
        val ridge1 = palette[4]
        val ridge2 = palette[5]

        // Rich multi-stop sky gradient
        p.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(topColor, midColor, botColor),
            floatArrayOf(0f, 0.56f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)

        // Luminous orb / glow
        val orbX = w * 0.68f
        val orbY = h * 0.34f
        p.shader = RadialGradient(
            orbX, orbY, w * 0.34f,
            intArrayOf(sunColor, AndroidColor.argb(60, 255, 255, 255), AndroidColor.TRANSPARENT),
            floatArrayOf(0f, 0.32f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawCircle(orbX, orbY, w * 0.34f, p)

        p.shader = null
        if (kind == SceneKind.XR_STUDIO || kind == SceneKind.NEBULA_GLASS) {
            // Floating glass UI cards inside the synthetic XR screenshot
            p.color = AndroidColor.argb(72, 255, 255, 255)
            c.drawRoundRect(RectF(w * 0.14f, h * 0.24f, w * 0.62f, h * 0.72f), 26f, 26f, p)
            p.color = AndroidColor.argb(95, 110, 195, 255)
            c.drawRoundRect(RectF(w * 0.54f, h * 0.32f, w * 0.88f, h * 0.76f), 24f, 24f, p)
            p.color = AndroidColor.argb(140, 255, 255, 255)
            c.drawRoundRect(RectF(w * 0.26f, h * 0.79f, w * 0.74f, h * 0.87f), 22f, 22f, p)
        } else {
            // Distant mountain range / horizon silhouette
            val backPath = Path().apply {
                moveTo(0f, h * 0.72f)
                lineTo(w * 0.22f, h * 0.48f)
                lineTo(w * 0.44f, h * 0.64f)
                lineTo(w * 0.70f, h * 0.43f)
                lineTo(w.toFloat(), h * 0.62f)
                lineTo(w.toFloat(), h.toFloat())
                lineTo(0f, h.toFloat())
                close()
            }
            p.color = ridge1
            c.drawPath(backPath, p)

            val frontPath = Path().apply {
                moveTo(0f, h * 0.82f)
                lineTo(w * 0.30f, h * 0.62f)
                lineTo(w * 0.58f, h * 0.78f)
                lineTo(w * 0.86f, h * 0.58f)
                lineTo(w.toFloat(), h * 0.74f)
                lineTo(w.toFloat(), h.toFloat())
                lineTo(0f, h.toFloat())
                close()
            }
            p.color = ridge2
            c.drawPath(frontPath, p)
        }

        // Crisp starlight/bokeh accents
        p.color = AndroidColor.argb(180, 255, 255, 255)
        for (i in 0 until 14) {
            val sx = ((i * 73 + 29) % 92) / 100f * w
            val sy = ((i * 41 + 11) % 36) / 100f * h
            c.drawCircle(sx, sy, (i % 3 + 1.2f), p)
        }
        return bmp
    }
}

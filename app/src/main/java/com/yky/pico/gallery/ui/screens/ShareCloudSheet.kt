package com.yky.pico.gallery.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.icons.PicoIcons
import com.pico.spatial.ui.design.icons.outlined.Wifi
import com.yky.pico.gallery.export.ExportProgress
import com.yky.pico.gallery.export.ShareMode
import com.yky.pico.gallery.export.VideoExportPreset
import com.yky.pico.gallery.media.MediaItem
import com.yky.pico.gallery.share.DynamicShareApp
import com.yky.pico.gallery.share.PinnedChannelId
import com.yky.pico.gallery.share.ResolvedPinnedChannel
import com.yky.pico.gallery.share.ShareGuardrail
import com.yky.pico.gallery.share.SharePreflightAnalyzer
import com.yky.pico.gallery.ui.components.BrandChannelAvatar
import com.yky.pico.gallery.ui.components.CloudCrystalActionPill
import com.yky.pico.gallery.ui.components.CloudCrystalIconCircleButton
import com.yky.pico.gallery.ui.components.GalleryVectors
import com.yky.pico.gallery.ui.components.GlassTagBadge
import com.yky.pico.gallery.ui.components.MediaThumbnailImage
import com.yky.pico.gallery.ui.theme.CloudCrystalColors
import com.yky.pico.gallery.ui.theme.CloudCrystalTypography
import com.yky.pico.gallery.ui.theme.cloudCrystalGlass
import com.yky.pico.gallery.ui.theme.consumePointerClicks
import com.yky.pico.gallery.ui.theme.picoHoverEffect
import com.yky.pico.gallery.viewmodel.PendingGuardrailPrompt
import com.yky.pico.gallery.viewmodel.QrTransferSessionUi
import java.util.Locale

@Composable
fun ShareCloudSheet(
    items: List<MediaItem>,
    shareMode: ShareMode,
    videoPreset: VideoExportPreset,
    pinnedChannels: List<ResolvedPinnedChannel>,
    dynamicApps: List<DynamicShareApp>,
    isLocalSendInstalled: Boolean,
    exportProgress: ExportProgress,
    qrSession: QrTransferSessionUi,
    pendingGuardrail: PendingGuardrailPrompt?,
    macEndpointUrl: String,
    isPushingToMac: Boolean,
    onSelectShareMode: (ShareMode) -> Unit,
    onSelectVideoPreset: (VideoExportPreset) -> Unit,
    onCancelExport: () -> Unit,
    onPinnedChannelClick: (ResolvedPinnedChannel) -> Unit,
    onDynamicAppClick: (DynamicShareApp) -> Unit,
    onSystemChooserClick: () -> Unit,
    onStartQrTransfer: () -> Unit,
    onStopQrTransfer: () -> Unit,
    onPushToMac: () -> Unit,
    onLocalSendClick: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismissGuardrail: () -> Unit,
    onResolveWeChat24Mb: () -> Unit,
    onResolveSendSubset: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val totalBytes = remember(items) { items.sumOf { it.sizeBytes } }
    val hasVideos = remember(items) { items.any { it.isVideo } }
    val hasSpatial = remember(items) { items.any { it.isSpatial || it.isPanorama } }
    val hasHdr = remember(items) { items.any { it.isHdr } }
    val compatibilityHint = remember(items, shareMode) {
        SharePreflightAnalyzer.buildCompatibilityHint(items, shareMode)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(10f)
            .background(CloudCrystalColors.Scrim)
            .clickable(onClick = onClose),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(940.dp)
                .consumePointerClicks()
                .cloudCrystalGlass(
                    cornerRadius = 32.dp,
                    topColor = CloudCrystalColors.OverlaySurface,
                    bottomColor = CloudCrystalColors.OverlaySurface,
                    bordered = true,
                    useNativeMaterial = false
                )
                .padding(horizontal = 24.dp, vertical = 20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // S14: Clean Header — Thumbnail Stack + Summary + Dual-Mode Toggle + Close
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ThumbnailStack(items = items)

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "分享 · ${items.size} 项",
                            style = CloudCrystalTypography.sectionTitle().copy(fontSize = 18.sp)
                        )
                        Text(
                            text = formatTotalBytes(totalBytes),
                            style = CloudCrystalTypography.bodySmall().copy(
                                color = CloudCrystalColors.TextTertiary,
                                fontFeatureSettings = "tnum"
                            )
                        )
                    }
                    if (hasSpatial || hasHdr) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (hasSpatial) {
                                GlassTagBadge(
                                    text = "空间/全景",
                                    accentDot = CloudCrystalColors.AccentSpatial,
                                    backgroundColor = CloudCrystalColors.CardSurface
                                )
                            }
                            if (hasHdr) {
                                GlassTagBadge(
                                    text = "HDR",
                                    accentDot = CloudCrystalColors.AccentAlert,
                                    backgroundColor = CloudCrystalColors.CardSurface
                                )
                            }
                        }
                    }
                }

                DualModeToggleCapsule(
                    selectedMode = shareMode,
                    onSelect = onSelectShareMode
                )

                CloudCrystalIconCircleButton(
                    icon = GalleryVectors.Close,
                    contentDescription = "关闭分享",
                    size = 38.dp,
                    onClick = onClose
                )
            }

            // Compatibility Hint & Video Preset Selector
            if (compatibilityHint != null || (shareMode == ShareMode.COMPATIBLE_2D && hasVideos)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (shareMode == ShareMode.COMPATIBLE_2D) CloudCrystalColors.AccentPrimarySoft else CloudCrystalColors.CardSurface
                        )
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = compatibilityHint ?: shareMode.subtitle,
                        style = CloudCrystalTypography.bodySmall().copy(
                            color = CloudCrystalColors.TextSecondary,
                            fontSize = 12.sp
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    if (shareMode == ShareMode.COMPATIBLE_2D && hasVideos) {
                        VideoExportPreset.entries.forEach { preset ->
                            val active = preset == videoPreset
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (active) CloudCrystalColors.SelectedSurface else CloudCrystalColors.ControlFill)
                                    .clickable { onSelectVideoPreset(preset) }
                                    .padding(horizontal = 11.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = preset.title,
                                    style = CloudCrystalTypography.badge().copy(
                                        fontSize = 11.sp,
                                        color = if (active) CloudCrystalColors.TextPrimary else CloudCrystalColors.TextSecondary
                                    )
                                )
                            }
                        }
                    }
                }
            }

            if (exportProgress.isRunning) {
                ExportProgressStrip(
                    progress = exportProgress,
                    onCancel = onCancelExport
                )
            }

            // Section 1: Pinned Direct Channels
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "常用直达",
                    style = CloudCrystalTypography.labelMedium().copy(
                        color = CloudCrystalColors.TextSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                )

                val firstRow = pinnedChannels.take(6)
                val secondRow = pinnedChannels.drop(6)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        firstRow.forEach { ch ->
                            PinnedChannelTile(
                                channel = ch,
                                onClick = { onPinnedChannelClick(ch) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (secondRow.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            secondRow.forEach { ch ->
                                PinnedChannelTile(
                                    channel = ch,
                                    onClick = { onPinnedChannelClick(ch) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            repeat((6 - secondRow.size).coerceAtLeast(0)) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // Section 2: Dynamic Installed Apps + System Chooser
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "已安装应用 · ${dynamicApps.size}",
                    style = CloudCrystalTypography.labelMedium().copy(
                        color = CloudCrystalColors.TextSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    dynamicApps.forEach { app ->
                        DynamicAppChip(
                            app = app,
                            onClick = { onDynamicAppClick(app) }
                        )
                    }
                    Row(
                        modifier = Modifier
                            .picoHoverEffect(RoundedCornerShape(16.dp))
                            .clip(RoundedCornerShape(16.dp))
                            .background(CloudCrystalColors.ControlFill)
                            .clickable(onClick = onSystemChooserClick)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(CloudCrystalColors.SelectedSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = GalleryVectors.MoreApps,
                                contentDescription = null,
                                tint = CloudCrystalColors.TextPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = "系统更多分享",
                            style = CloudCrystalTypography.labelMedium()
                        )
                    }
                }
            }

            // Section 3: Cross-Device Instant Transfer (QR Server + Mac Clipboard + LocalSend)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "跨端直传",
                    style = CloudCrystalTypography.labelMedium().copy(
                        color = CloudCrystalColors.TextSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FastTransferCard(
                        title = "手机扫码直传",
                        subtitle = if (qrSession.isActive) "服务运行中 · 点击刷新" else "局域网直下原图/视频",
                        icon = GalleryVectors.QrCode,
                        accentColor = CloudCrystalColors.AccentPrimaryOnGlass,
                        highlighted = qrSession.isActive,
                        onClick = onStartQrTransfer,
                        modifier = Modifier.weight(1f)
                    )

                    FastTransferCard(
                        title = if (isPushingToMac) "正在复制到 Mac..." else "复制到 Mac 剪贴板",
                        subtitle = "USB / 局域网秒推 · Cmd+V",
                        icon = GalleryVectors.LaptopMac,
                        accentColor = CloudCrystalColors.AccentPrimaryOnGlass,
                        highlighted = isPushingToMac,
                        onClick = onPushToMac,
                        modifier = Modifier.weight(1f)
                    )

                    FastTransferCard(
                        title = "LocalSend",
                        subtitle = if (isLocalSendInstalled) "已安装 · 局域网快传" else "未安装 · 改走扫码直传",
                        icon = PicoIcons.Outlined.Wifi,
                        accentColor = CloudCrystalColors.AccentSuccess,
                        highlighted = false,
                        onClick = onLocalSendClick,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (qrSession.isActive && qrSession.qrBitmap != null) {
                    LiveQrTransferBanner(
                        session = qrSession,
                        onStop = onStopQrTransfer,
                        onOpenSettings = onOpenSettings
                    )
                }
            }
        }

        if (pendingGuardrail != null) {
            ShareGuardrailDialog(
                prompt = pendingGuardrail,
                onDismiss = onDismissGuardrail,
                onSwitchWeChat24Mb = onResolveWeChat24Mb,
                onSendSubset = onResolveSendSubset,
                onUseQrTransfer = onStartQrTransfer,
                onUseMacPush = onPushToMac
            )
        }
    }
}

@Composable
private fun ThumbnailStack(items: List<MediaItem>) {
    val shown = items.take(3)
    Box(
        modifier = Modifier
            .width(if (shown.size == 1) 50.dp else 70.dp)
            .height(50.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        shown.forEachIndexed { idx, mediaItem ->
            Box(
                modifier = Modifier
                    .offset(x = (idx * 12).dp)
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(CloudCrystalColors.CardSurface)
                    .border(1.dp, CloudCrystalColors.LineHairline, RoundedCornerShape(12.dp))
            ) {
                MediaThumbnailImage(
                    item = mediaItem,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
        }
    }
}

@Composable
private fun DualModeToggleCapsule(
    selectedMode: ShareMode,
    onSelect: (ShareMode) -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(CloudCrystalColors.CardSurface)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ShareMode.entries.forEach { mode ->
            val active = mode == selectedMode
            Box(
                modifier = Modifier
                    .picoHoverEffect(RoundedCornerShape(999.dp))
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (active) CloudCrystalColors.AccentPrimary else Color.Transparent)
                    .clickable { onSelect(mode) }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = mode.title,
                    style = CloudCrystalTypography.labelMedium().copy(
                        fontSize = 12.5.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (active) CloudCrystalColors.OnAccentPrimary else CloudCrystalColors.TextTertiary
                    )
                )
            }
        }
    }
}

@Composable
private fun ExportProgressStrip(
    progress: ExportProgress,
    onCancel: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CloudCrystalColors.AccentPrimarySoft)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = progress.stageLabel.ifBlank { "正在处理媒体..." },
                style = CloudCrystalTypography.labelMedium().copy(fontSize = 12.5.sp)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(CloudCrystalColors.ControlFill)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.overallFraction.coerceIn(0.06f, 1f))
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(CloudCrystalColors.AccentPrimary)
                )
            }
        }
        CloudCrystalActionPill(
            label = "取消",
            destructive = true,
            onClick = onCancel
        )
    }
}

private fun brandVectorFor(id: PinnedChannelId): ImageVector? = when (id) {
    PinnedChannelId.FEISHU, PinnedChannelId.LARK -> GalleryVectors.BrandFeishuWing
    PinnedChannelId.WECHAT -> GalleryVectors.BrandWeChatBubbles
    PinnedChannelId.WHATSAPP -> GalleryVectors.BrandWhatsApp
    PinnedChannelId.INSTAGRAM -> GalleryVectors.BrandInstagram
    PinnedChannelId.INSTAGRAM_STORY -> GalleryVectors.BrandInstagramStory
    PinnedChannelId.MESSENGER -> GalleryVectors.BrandMessenger
    PinnedChannelId.META_HORIZON -> GalleryVectors.BrandMetaInfinity
    PinnedChannelId.META_AI -> GalleryVectors.BrandMetaAiRing
    PinnedChannelId.FACEBOOK, PinnedChannelId.THREADS -> null
}

@Composable
private fun PinnedChannelTile(
    channel: ResolvedPinnedChannel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .picoHoverEffect(shape)
            .clip(shape)
            .background(if (channel.isInstalled) CloudCrystalColors.CardSurface else CloudCrystalColors.SidebarSurface)
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BrandChannelAvatar(
                appIcon = channel.appIcon,
                shortBadge = channel.spec.shortBadge,
                brandColor = Color(channel.spec.brandColorHex),
                accentColor = Color(channel.spec.accentColorHex),
                installed = channel.isInstalled,
                brandVector = brandVectorFor(channel.spec.id),
                size = 42.dp
            )
            Text(
                text = channel.spec.displayName,
                style = CloudCrystalTypography.labelMedium().copy(
                    fontSize = 12.sp,
                    color = if (channel.isInstalled) CloudCrystalColors.TextPrimary else CloudCrystalColors.TextDisabled
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }

        if (!channel.isInstalled) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0x66000000))
                    .padding(horizontal = 5.dp, vertical = 1.5.dp)
            ) {
                Text(
                    text = "未安装",
                    style = CloudCrystalTypography.badge().copy(
                        fontSize = 8.5.sp,
                        color = CloudCrystalColors.TextTertiary
                    )
                )
            }
        }
    }
}

private fun compactAppBadge(label: String): String {
    val trimmed = label.trim()
    if (trimmed.isEmpty()) return "?"
    val first = trimmed.first()
    return if (first.code > 127) first.toString() else trimmed.take(2).uppercase(Locale.US)
}

@Composable
private fun DynamicAppChip(
    app: DynamicShareApp,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .picoHoverEffect(shape)
            .clip(shape)
            .background(CloudCrystalColors.CardSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        BrandChannelAvatar(
            appIcon = app.icon,
            shortBadge = compactAppBadge(app.label),
            brandColor = Color(0xFF42629E),
            accentColor = Color(0xFF283A61),
            installed = true,
            size = 28.dp
        )
        Text(
            text = app.label,
            style = CloudCrystalTypography.labelMedium().copy(fontSize = 12.5.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FastTransferCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = modifier
            .picoHoverEffect(shape)
            .clip(shape)
            .background(if (highlighted) CloudCrystalColors.AccentPrimarySoft else CloudCrystalColors.CardSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(CloudCrystalColors.ControlFill),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accentColor,
                modifier = Modifier.size(19.dp)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = CloudCrystalTypography.labelMedium().copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = CloudCrystalTypography.bodySmall().copy(fontSize = 11.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LiveQrTransferBanner(
    session: QrTransferSessionUi,
    onStop: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val qrImg = remember(session.qrBitmap) { session.qrBitmap?.asImageBitmap() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(CloudCrystalColors.CardSurface)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (qrImg != null) {
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White)
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = qrImg,
                    contentDescription = "手机扫码直传二维码",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GlassTagBadge(
                    text = "局域网扫码服务运行中",
                    accentDot = CloudCrystalColors.AccentSuccess,
                    backgroundColor = CloudCrystalColors.AccentSuccessSoft
                )
                Text(
                    text = "共 ${session.fileCount} 个文件",
                    style = CloudCrystalTypography.bodySmall()
                )
            }
            Text(
                text = session.url,
                style = CloudCrystalTypography.sectionTitle().copy(
                    fontSize = 15.sp,
                    color = CloudCrystalColors.AccentPrimaryOnGlass
                )
            )
            Text(
                text = "手机连同一 Wi-Fi 扫码下载原图或视频，不经第三方服务器。",
                style = CloudCrystalTypography.bodySmall().copy(color = CloudCrystalColors.TextSecondary)
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CloudCrystalActionPill(
                label = "停止服务",
                destructive = true,
                onClick = onStop
            )
            CloudCrystalActionPill(
                label = "快传设置",
                onClick = onOpenSettings
            )
        }
    }
}

@Composable
private fun ShareGuardrailDialog(
    prompt: PendingGuardrailPrompt,
    onDismiss: () -> Unit,
    onSwitchWeChat24Mb: () -> Unit,
    onSendSubset: (Int) -> Unit,
    onUseQrTransfer: () -> Unit,
    onUseMacPush: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CloudCrystalColors.Scrim)
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(500.dp)
                .consumePointerClicks()
                .cloudCrystalGlass(
                    cornerRadius = 24.dp,
                    topColor = CloudCrystalColors.OverlaySurface,
                    bottomColor = CloudCrystalColors.OverlaySurface,
                    bordered = true,
                    useNativeMaterial = false
                )
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (val g = prompt.guardrail) {
                is ShareGuardrail.WeChatVideoSizeExceeded -> {
                    Text(text = "视频超过微信 25MB 限制", style = CloudCrystalTypography.sectionTitle())
                    Text(
                        text = "当前选中的视频大于 25MB，推荐切到「24MB 兼容档」或改用「手机扫码直传」无损发送。",
                        style = CloudCrystalTypography.bodyMedium()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CloudCrystalActionPill(
                            label = "切 24MB 发送",
                            primary = true,
                            onClick = onSwitchWeChat24Mb
                        )
                        CloudCrystalActionPill(
                            label = "扫码直传",
                            onClick = onUseQrTransfer
                        )
                        CloudCrystalActionPill(label = "取消", onClick = onDismiss)
                    }
                }

                is ShareGuardrail.WeChatImageCountExceeded -> {
                    Text(text = "微信单次最多分享 ${g.maxAllowed} 张图片", style = CloudCrystalTypography.sectionTitle())
                    Text(
                        text = "当前已选 ${g.selectedCount} 张，可先发前 ${g.maxAllowed} 张，或用「手机扫码直传」一次传全部。",
                        style = CloudCrystalTypography.bodyMedium()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CloudCrystalActionPill(
                            label = "仅发前 ${g.maxAllowed} 张",
                            primary = true,
                            onClick = { onSendSubset(g.maxAllowed) }
                        )
                        CloudCrystalActionPill(
                            label = "扫码传全部",
                            onClick = onUseQrTransfer
                        )
                        CloudCrystalActionPill(label = "取消", onClick = onDismiss)
                    }
                }

                is ShareGuardrail.TargetNotInstalled -> {
                    Text(text = "头显尚未安装 ${g.channelName}", style = CloudCrystalTypography.sectionTitle())
                    Text(
                        text = "未检测到 ${g.channelName}，可使用「手机扫码直传」或「复制到 Mac 剪贴板」。",
                        style = CloudCrystalTypography.bodyMedium()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CloudCrystalActionPill(
                            label = "手机扫码直传",
                            primary = true,
                            onClick = onUseQrTransfer
                        )
                        CloudCrystalActionPill(
                            label = "复制到 Mac",
                            onClick = onUseMacPush
                        )
                        CloudCrystalActionPill(label = "关闭", onClick = onDismiss)
                    }
                }

                is ShareGuardrail.SingleItemOnlyChannel -> {
                    Text(text = "${g.channelName} 仅支持单条发布", style = CloudCrystalTypography.sectionTitle())
                    Text(
                        text = "当前已选 ${g.selectedCount} 项，是否发送第 1 项到 ${g.channelName}？",
                        style = CloudCrystalTypography.bodyMedium()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CloudCrystalActionPill(
                            label = "发送第 1 项",
                            primary = true,
                            onClick = { onSendSubset(1) }
                        )
                        CloudCrystalActionPill(label = "取消", onClick = onDismiss)
                    }
                }

                ShareGuardrail.Clear -> Unit
            }
        }
    }
}

private fun formatTotalBytes(bytes: Long): String {
    val mb = 1024.0 * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes >= gb -> String.format(Locale.US, "共 %.2f GB", bytes / gb)
        bytes >= mb -> String.format(Locale.US, "共 %.1f MB", bytes / mb)
        bytes >= 1024 -> String.format(Locale.US, "共 %.0f KB", bytes / 1024.0)
        else -> "共 $bytes B"
    }
}

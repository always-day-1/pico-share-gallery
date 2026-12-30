package com.yky.pico.gallery.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.Text
import com.yky.pico.gallery.quickshot.CropHandle
import com.yky.pico.gallery.quickshot.CropRegion
import com.yky.pico.gallery.quickshot.QuickShotInstantShareState
import com.yky.pico.gallery.share.PinnedChannelId
import com.yky.pico.gallery.share.ResolvedPinnedChannel
import com.yky.pico.gallery.ui.components.BrandChannelAvatar
import com.yky.pico.gallery.ui.components.CloudCrystalIconCircleButton
import com.yky.pico.gallery.ui.components.GalleryVectors
import com.yky.pico.gallery.ui.components.GlassTagBadge
import com.yky.pico.gallery.ui.components.MediaThumbnailImage
import com.yky.pico.gallery.ui.theme.CloudCrystalColors
import com.yky.pico.gallery.ui.theme.CloudCrystalTypography
import com.yky.pico.gallery.ui.theme.cloudCrystalGlass
import com.yky.pico.gallery.ui.theme.consumePointerClicks
import com.yky.pico.gallery.ui.theme.picoHoverEffect

/**
 * Compact post-capture Cloud Crystal Frost overlay ("刚截的图") featuring:
 * - Pure Compose `Canvas` interactive free-drag cropping (4 corners + 4 edges + interior drag)
 * - Direct one-tap sharing to Feishu / WeChat / WhatsApp / Instagram / Mac Clipboard / Phone QR
 * - Seamless handoff to the full Omnichannel Share Cloud Sheet
 */
@Composable
fun QuickShotInstantShareSheet(
    state: QuickShotInstantShareState,
    pinnedChannels: List<ResolvedPinnedChannel>,
    autoPushToMac: Boolean,
    onCropChange: (CropRegion) -> Unit,
    onResetCrop: () -> Unit,
    onShareToChannel: (PinnedChannelId) -> Unit,
    onPushToMac: () -> Unit,
    onStartQrTransfer: () -> Unit,
    onStopQrTransfer: () -> Unit,
    onOpenFullShareSheet: () -> Unit,
    onToggleAutoPushMac: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shot = state.screenshot
    val crop = state.cropRegion.clamped()
    val isCropped = !crop.isFullFrame()
    val quickChannelIds = remember {
        listOf(
            PinnedChannelId.FEISHU,
            PinnedChannelId.WECHAT,
            PinnedChannelId.WHATSAPP,
            PinnedChannelId.INSTAGRAM
        )
    }
    val resolvedMap = remember(pinnedChannels) {
        pinnedChannels.associateBy { it.spec.id }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(10f)
            .background(CloudCrystalColors.Scrim)
            .clickable(onClick = onDismiss),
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
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // S14: Clean Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassTagBadge(
                    text = "刚截的图",
                    accentDot = CloudCrystalColors.AccentSuccess,
                    backgroundColor = CloudCrystalColors.AccentSuccessSoft
                )
                Text(
                    text = shot.displayName,
                    style = CloudCrystalTypography.sectionTitle().copy(fontSize = 16.5.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                // Quick toggle to switch future shots to silent Mac push
                Row(
                    modifier = Modifier
                        .picoHoverEffect(RoundedCornerShape(999.dp))
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (autoPushToMac) CloudCrystalColors.AccentSuccessSoft else CloudCrystalColors.ControlFill
                        )
                        .clickable(onClick = onToggleAutoPushMac)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(
                                if (autoPushToMac) CloudCrystalColors.AccentSuccess else CloudCrystalColors.TextDisabled
                            )
                    )
                    Text(
                        text = if (autoPushToMac) "自动同步 Mac：开" else "自动同步 Mac：关",
                        style = CloudCrystalTypography.badge().copy(
                            fontSize = 11.sp,
                            color = if (autoPushToMac) CloudCrystalColors.AccentSuccess else CloudCrystalColors.TextSecondary
                        )
                    )
                }

                CloudCrystalIconCircleButton(
                    icon = GalleryVectors.Close,
                    contentDescription = "关闭刚截的图",
                    size = 36.dp,
                    onClick = onDismiss
                )
            }

            // Main Split Body: Left Interactive Free-Crop Canvas | Right Direct Share Rail
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(404.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.Top
            ) {
                // Left: Pure Compose Canvas Free-Drag Crop Workspace
                Column(
                    modifier = Modifier
                        .weight(1.38f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xFF0C101A))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val imageAspect = remember(shot.width, shot.height) {
                            if (shot.width > 0 && shot.height > 0) {
                                (shot.width.toFloat() / shot.height.toFloat()).coerceIn(0.65f, 2.2f)
                            } else {
                                16f / 9f
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(imageAspect, matchHeightConstraintsFirst = true)
                                    .clip(RoundedCornerShape(14.dp))
                            ) {
                                MediaThumbnailImage(
                                    item = shot,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.FillBounds
                                )

                                InteractiveCropCanvasOverlay(
                                    cropRegion = crop,
                                    onCropChange = onCropChange,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(CloudCrystalColors.CardSurface)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Icon(
                                imageVector = GalleryVectors.CropFrame,
                                contentDescription = null,
                                tint = CloudCrystalColors.AccentPrimaryOnGlass,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (isCropped) {
                                    "局部裁剪 ${crop.pixelDimensionsLabel(shot.width, shot.height)}"
                                } else {
                                    "拖拽四角或边框裁剪局部画面，或保持全图发送"
                                },
                                style = CloudCrystalTypography.badge().copy(
                                    fontSize = 10.5.sp,
                                    color = CloudCrystalColors.TextSecondary
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Crop quick presets
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CropPresetChip(
                            label = "全图直发",
                            selected = !isCropped,
                            onClick = onResetCrop
                        )
                        CropPresetChip(
                            label = "居中窗口",
                            selected = false,
                            onClick = { onCropChange(CropRegion(0.14f, 0.14f, 0.86f, 0.86f)) }
                        )
                        CropPresetChip(
                            label = "左半屏",
                            selected = false,
                            onClick = { onCropChange(CropRegion(0.05f, 0.10f, 0.56f, 0.90f)) }
                        )
                        CropPresetChip(
                            label = "右半屏",
                            selected = false,
                            onClick = { onCropChange(CropRegion(0.44f, 0.10f, 0.95f, 0.90f)) }
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        if (isCropped) {
                            Text(
                                text = "${(crop.widthFraction * 100).toInt()}%×${(crop.heightFraction * 100).toInt()}%",
                                style = CloudCrystalTypography.badge().copy(
                                    fontSize = 11.sp,
                                    color = CloudCrystalColors.AccentPrimaryOnGlass
                                )
                            )
                        }
                    }
                }

                // Right: Compact One-Tap Direct Share Rail
                Column(
                    modifier = Modifier
                        .weight(0.92f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isCropped) "发送裁剪图" else "快捷分享",
                        style = CloudCrystalTypography.labelMedium().copy(
                            color = CloudCrystalColors.TextSecondary,
                            fontWeight = FontWeight.SemiBold
                        )
                    )

                    // 2×2 Brand Direct Grid
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QuickShareBrandButton(
                                resolved = resolvedMap[quickChannelIds[0]],
                                fallbackName = "飞书",
                                fallbackBadge = "飞",
                                fallbackColor = Color(0xFF00D6B9),
                                fallbackAccent = Color(0xFF3370FF),
                                fallbackVector = GalleryVectors.BrandFeishuWing,
                                enabled = !state.isDispatching,
                                onClick = { onShareToChannel(quickChannelIds[0]) },
                                modifier = Modifier.weight(1f)
                            )
                            QuickShareBrandButton(
                                resolved = resolvedMap[quickChannelIds[1]],
                                fallbackName = "微信",
                                fallbackBadge = "微",
                                fallbackColor = Color(0xFF07C160),
                                fallbackAccent = Color(0xFF28D17C),
                                fallbackVector = GalleryVectors.BrandWeChatBubbles,
                                enabled = !state.isDispatching,
                                onClick = { onShareToChannel(quickChannelIds[1]) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QuickShareBrandButton(
                                resolved = resolvedMap[quickChannelIds[2]],
                                fallbackName = "WhatsApp",
                                fallbackBadge = "WA",
                                fallbackColor = Color(0xFF25D366),
                                fallbackAccent = Color(0xFF128C7E),
                                fallbackVector = GalleryVectors.BrandWhatsApp,
                                enabled = !state.isDispatching,
                                onClick = { onShareToChannel(quickChannelIds[2]) },
                                modifier = Modifier.weight(1f)
                            )
                            QuickShareBrandButton(
                                resolved = resolvedMap[quickChannelIds[3]],
                                fallbackName = "Instagram",
                                fallbackBadge = "IG",
                                fallbackColor = Color(0xFFE1306C),
                                fallbackAccent = Color(0xFFF77737),
                                fallbackVector = GalleryVectors.BrandInstagram,
                                enabled = !state.isDispatching,
                                onClick = { onShareToChannel(quickChannelIds[3]) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Sole Primary Button on Screen: Push to Mac Clipboard
                    QuickActionStripButton(
                        title = if (state.isDispatching) "正在复制到 Mac..." else "复制到 Mac 剪贴板",
                        subtitle = if (isCropped) "同步裁剪图 · 直接 Cmd+V" else "同步原图 · 直接 Cmd+V",
                        icon = GalleryVectors.LaptopMac,
                        accentColor = CloudCrystalColors.AccentPrimaryOnGlass,
                        primary = true,
                        enabled = !state.isDispatching,
                        onClick = onPushToMac
                    )

                    if (state.qrSession.isActive && state.qrSession.qrBitmap != null) {
                        val qrImg = remember(state.qrSession.qrBitmap) {
                            state.qrSession.qrBitmap.asImageBitmap()
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(CloudCrystalColors.CardSurface)
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White)
                                    .padding(4.dp)
                            ) {
                                Image(
                                    bitmap = qrImg,
                                    contentDescription = "扫码下载截图",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "手机扫码保存",
                                    style = CloudCrystalTypography.labelMedium().copy(fontSize = 12.5.sp)
                                )
                                Text(
                                    text = state.qrSession.url,
                                    style = CloudCrystalTypography.badge().copy(
                                        fontSize = 9.5.sp,
                                        color = CloudCrystalColors.AccentPrimaryOnGlass
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "停止扫码",
                                    style = CloudCrystalTypography.badge().copy(
                                        fontSize = 10.sp,
                                        color = CloudCrystalColors.AccentDanger
                                    ),
                                    modifier = Modifier.clickable(onClick = onStopQrTransfer)
                                )
                            }
                        }
                    } else {
                        QuickActionStripButton(
                            title = "手机扫码直传",
                            subtitle = "局域网直下原图，不经第三方",
                            icon = GalleryVectors.QrCode,
                            accentColor = CloudCrystalColors.AccentPrimaryOnGlass,
                            primary = false,
                            enabled = !state.isDispatching,
                            onClick = onStartQrTransfer
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .picoHoverEffect(RoundedCornerShape(999.dp))
                            .clip(RoundedCornerShape(999.dp))
                            .background(CloudCrystalColors.ControlFill)
                            .clickable(enabled = !state.isDispatching, onClick = onOpenFullShareSheet)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                    ) {
                        Icon(
                            imageVector = GalleryVectors.MoreApps,
                            contentDescription = null,
                            tint = CloudCrystalColors.TextPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "完整分享面板",
                            style = CloudCrystalTypography.labelMedium(),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun InteractiveCropCanvasOverlay(
    cropRegion: CropRegion,
    onCropChange: (CropRegion) -> Unit,
    modifier: Modifier = Modifier
) {
    val latestCrop by rememberUpdatedState(cropRegion.clamped())
    val latestOnChange by rememberUpdatedState(onCropChange)
    var activeHandle by remember { mutableStateOf<CropHandle?>(null) }

    Box(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val nx = (startOffset.x / w).coerceIn(0f, 1f)
                            val ny = (startOffset.y / h).coerceIn(0f, 1f)
                            activeHandle = CropRegion.hitTestHandle(latestCrop, nx, ny)
                                ?: CropHandle.MOVE
                        },
                        onDragEnd = { activeHandle = null },
                        onDragCancel = { activeHandle = null },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val dx = dragAmount.x / w
                            val dy = dragAmount.y / h
                            val handle = activeHandle ?: CropHandle.MOVE
                            latestOnChange(latestCrop.resizeHandle(handle, dx, dy))
                        }
                    )
                }
        ) {
            val w = size.width
            val h = size.height
            val c = latestCrop
            val leftPx = c.left * w
            val topPx = c.top * h
            val rightPx = c.right * w
            val bottomPx = c.bottom * h
            val cropW = (rightPx - leftPx).coerceAtLeast(1f)
            val cropH = (bottomPx - topPx).coerceAtLeast(1f)

            val scrim = Color(0x88000000)
            if (topPx > 0f) {
                drawRect(color = scrim, topLeft = Offset.Zero, size = Size(w, topPx))
            }
            if (bottomPx < h) {
                drawRect(color = scrim, topLeft = Offset(0f, bottomPx), size = Size(w, h - bottomPx))
            }
            if (leftPx > 0f) {
                drawRect(color = scrim, topLeft = Offset(0f, topPx), size = Size(leftPx, cropH))
            }
            if (rightPx < w) {
                drawRect(color = scrim, topLeft = Offset(rightPx, topPx), size = Size(w - rightPx, cropH))
            }

            val gridColor = Color(0x40FFFFFF)
            for (i in 1..2) {
                val gx = leftPx + cropW * (i / 3f)
                val gy = topPx + cropH * (i / 3f)
                drawLine(gridColor, Offset(gx, topPx), Offset(gx, bottomPx), strokeWidth = 1.dp.toPx())
                drawLine(gridColor, Offset(leftPx, gy), Offset(rightPx, gy), strokeWidth = 1.dp.toPx())
            }

            drawRect(
                color = CloudCrystalColors.AccentPrimaryOnGlass,
                topLeft = Offset(leftPx, topPx),
                size = Size(cropW, cropH),
                style = Stroke(width = 1.8.dp.toPx())
            )

            val cornerLen = 20.dp.toPx().coerceAtMost(minOf(cropW, cropH) * 0.35f)
            val cornerStroke = 3.2.dp.toPx()
            val handleColor = Color.White

            drawLine(handleColor, Offset(leftPx, topPx), Offset(leftPx + cornerLen, topPx), cornerStroke, StrokeCap.Round)
            drawLine(handleColor, Offset(leftPx, topPx), Offset(leftPx, topPx + cornerLen), cornerStroke, StrokeCap.Round)
            drawLine(handleColor, Offset(rightPx - cornerLen, topPx), Offset(rightPx, topPx), cornerStroke, StrokeCap.Round)
            drawLine(handleColor, Offset(rightPx, topPx), Offset(rightPx, topPx + cornerLen), cornerStroke, StrokeCap.Round)
            drawLine(handleColor, Offset(leftPx, bottomPx), Offset(leftPx + cornerLen, bottomPx), cornerStroke, StrokeCap.Round)
            drawLine(handleColor, Offset(leftPx, bottomPx - cornerLen), Offset(leftPx, bottomPx), cornerStroke, StrokeCap.Round)
            drawLine(handleColor, Offset(rightPx - cornerLen, bottomPx), Offset(rightPx, bottomPx), cornerStroke, StrokeCap.Round)
            drawLine(handleColor, Offset(rightPx, bottomPx - cornerLen), Offset(rightPx, bottomPx), cornerStroke, StrokeCap.Round)

            val edgeTick = 12.dp.toPx()
            val midX = (leftPx + rightPx) * 0.5f
            val midY = (topPx + bottomPx) * 0.5f
            val edgeColor = CloudCrystalColors.AccentPrimaryOnGlass
            val edgeStroke = 2.6.dp.toPx()
            drawLine(edgeColor, Offset(midX - edgeTick, topPx), Offset(midX + edgeTick, topPx), edgeStroke, StrokeCap.Round)
            drawLine(edgeColor, Offset(midX - edgeTick, bottomPx), Offset(midX + edgeTick, bottomPx), edgeStroke, StrokeCap.Round)
            drawLine(edgeColor, Offset(leftPx, midY - edgeTick), Offset(leftPx, midY + edgeTick), edgeStroke, StrokeCap.Round)
            drawLine(edgeColor, Offset(rightPx, midY - edgeTick), Offset(rightPx, midY + edgeTick), edgeStroke, StrokeCap.Round)
        }
    }
}

@Composable
private fun CropPresetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = Modifier
            .picoHoverEffect(shape)
            .clip(shape)
            .background(if (selected) CloudCrystalColors.SelectedSurface else CloudCrystalColors.ControlFill)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            style = CloudCrystalTypography.badge().copy(
                fontSize = 11.sp,
                color = if (selected) CloudCrystalColors.TextPrimary else CloudCrystalColors.TextSecondary
            )
        )
    }
}

@Composable
private fun QuickShareBrandButton(
    resolved: ResolvedPinnedChannel?,
    fallbackName: String,
    fallbackBadge: String,
    fallbackColor: Color,
    fallbackAccent: Color,
    fallbackVector: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val installed = resolved?.isInstalled ?: true
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .picoHoverEffect(shape)
            .clip(shape)
            .background(if (installed) CloudCrystalColors.CardSurface else CloudCrystalColors.SidebarSurface)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        BrandChannelAvatar(
            appIcon = resolved?.appIcon,
            shortBadge = resolved?.spec?.shortBadge ?: fallbackBadge,
            brandColor = resolved?.spec?.brandColorHex?.let { Color(it) } ?: fallbackColor,
            accentColor = resolved?.spec?.accentColorHex?.let { Color(it) } ?: fallbackAccent,
            installed = installed,
            brandVector = fallbackVector,
            size = 34.dp
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = resolved?.spec?.displayName ?: fallbackName,
                style = CloudCrystalTypography.labelMedium().copy(
                    fontSize = 13.sp,
                    color = if (installed) CloudCrystalColors.TextPrimary else CloudCrystalColors.TextTertiary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = if (installed) "直达" else "可扫码",
                style = CloudCrystalTypography.badge().copy(
                    fontSize = 9.5.sp,
                    color = if (installed) CloudCrystalColors.TextTertiary else CloudCrystalColors.TextDisabled
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun QuickActionStripButton(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    primary: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    val bgColor = if (primary) CloudCrystalColors.AccentPrimary else CloudCrystalColors.CardSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .picoHoverEffect(shape)
            .clip(shape)
            .background(bgColor, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(if (primary) Color(0x26061E1A) else CloudCrystalColors.ControlFill),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (primary) CloudCrystalColors.OnAccentPrimary else accentColor,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = CloudCrystalTypography.labelMedium().copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (primary) CloudCrystalColors.OnAccentPrimary else Color.White
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = CloudCrystalTypography.bodySmall().copy(
                    fontSize = 10.5.sp,
                    color = if (primary) CloudCrystalColors.OnAccentPrimary.copy(alpha = 0.80f) else CloudCrystalColors.TextTertiary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

package com.yky.pico.gallery.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.pico.spatial.ui.design.Text
import com.yky.pico.gallery.export.VideoExportPreset
import com.yky.pico.gallery.media.MediaItem
import com.yky.pico.gallery.quickshot.QuickShotStatusState
import com.yky.pico.gallery.transfer.MacClipboardPusher
import com.yky.pico.gallery.ui.components.CloudCrystalActionPill
import com.yky.pico.gallery.ui.components.CloudCrystalIconCircleButton
import com.yky.pico.gallery.ui.components.GalleryVectors
import com.yky.pico.gallery.ui.components.GlassTagBadge
import com.yky.pico.gallery.ui.theme.CloudCrystalColors
import com.yky.pico.gallery.ui.theme.CloudCrystalTypography
import com.yky.pico.gallery.ui.theme.cloudCrystalGlass
import com.yky.pico.gallery.ui.theme.consumePointerClicks

@Composable
fun TransferSettingsDialog(
    macEndpointUrl: String,
    macHealthStatus: String,
    isTestingHealth: Boolean,
    localLanIp: String,
    videoPreset: VideoExportPreset,
    quickShot: QuickShotStatusState = QuickShotStatusState(),
    onEndpointChange: (String) -> Unit,
    onTestHealth: () -> Unit,
    onSelectVideoPreset: (VideoExportPreset) -> Unit,
    onToggleAutoPushMac: () -> Unit = {},
    onRefreshMedia: () -> Unit = {},
    onClose: () -> Unit
) {
    // Full-window Cloud Crystal Frost Settings page: zero underlying photo grid & zero nested 3D material
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CloudCrystalColors.OverlaySurface)
            .padding(horizontal = 28.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // S14: Clean top header without decorative subtitle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CloudCrystalActionPill(
                    label = "返回相册",
                    icon = GalleryVectors.ArrowBack,
                    onClick = onClose
                )
                Text(
                    text = "快传与截屏设置",
                    style = CloudCrystalTypography.sectionTitle().copy(fontSize = 19.sp)
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // S5: Manual library rescan relocated from main toolbar into Settings
                CloudCrystalActionPill(
                    label = "重新扫描相册",
                    icon = GalleryVectors.Refresh,
                    onClick = {
                        onRefreshMedia()
                        onClose()
                    }
                )
                CloudCrystalIconCircleButton(
                    icon = GalleryVectors.Close,
                    contentDescription = "关闭设置",
                    size = 38.dp,
                    onClick = onClose
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Scrollable settings body
        Column(
            modifier = Modifier
                .width(780.dp)
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Card 1: Auto push to Mac clipboard toggle (default ON in v1.2.1; relocated from capsule)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(CloudCrystalColors.CardSurface)
                    .border(
                        width = 1.dp,
                        color = if (quickShot.autoPushToMac) CloudCrystalColors.AccentPrimaryBorder else CloudCrystalColors.LineSubtleControl,
                        shape = RoundedCornerShape(24.dp)
                    )
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "截屏后自动复制到 Mac 剪贴板",
                            style = CloudCrystalTypography.titleMedium().copy(
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = if (quickShot.autoPushToMac) {
                                "默认开启 · 截屏存相册后静默同步到 Mac，直接按 Cmd+V 粘贴（随时可在此关闭）"
                            } else {
                                "已关闭 · 截屏存相册后弹出「刚截的图」自由裁剪与全渠道分享"
                            },
                            style = CloudCrystalTypography.bodySmall().copy(
                                color = if (quickShot.autoPushToMac) CloudCrystalColors.AccentPrimaryOnGlass else CloudCrystalColors.TextTertiary,
                                fontSize = 12.5.sp
                            )
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (quickShot.autoPushToMac) CloudCrystalColors.AccentPrimary else CloudCrystalColors.ControlFill
                            )
                            .border(
                                width = 0.75.dp,
                                color = if (quickShot.autoPushToMac) CloudCrystalColors.AccentMint else CloudCrystalColors.LineHairline,
                                shape = RoundedCornerShape(999.dp)
                            )
                            .clickable(onClick = onToggleAutoPushMac)
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (quickShot.autoPushToMac) CloudCrystalColors.OnAccentPrimary else CloudCrystalColors.TextDisabled
                                )
                        )
                        Text(
                            text = if (quickShot.autoPushToMac) "已开启" else "已关闭",
                            style = CloudCrystalTypography.labelMedium().copy(
                                color = if (quickShot.autoPushToMac) CloudCrystalColors.OnAccentPrimary else CloudCrystalColors.TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }

            // Card 2: Mac USB / LAN Connection (single primary button on screen)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(CloudCrystalColors.CardSurface)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Mac 接收端连接",
                        style = CloudCrystalTypography.titleMedium().copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    GlassTagBadge(
                        text = if (quickShot.macReachable && quickShot.macAdbReady) "Mac 已连通" else "Mac 未连通",
                        accentDot = if (quickShot.macReachable && quickShot.macAdbReady) {
                            CloudCrystalColors.AccentSuccess
                        } else {
                            CloudCrystalColors.AccentAlert
                        },
                        backgroundColor = if (quickShot.macReachable && quickShot.macAdbReady) {
                            CloudCrystalColors.AccentSuccessSoft
                        } else {
                            CloudCrystalColors.AccentAlertSoft
                        }
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(CloudCrystalColors.ControlFill)
                        .padding(horizontal = 14.dp, vertical = 11.dp)
                ) {
                    BasicTextField(
                        value = macEndpointUrl,
                        onValueChange = onEndpointChange,
                        singleLine = true,
                        textStyle = CloudCrystalTypography.bodyMedium().copy(color = CloudCrystalColors.TextPrimary),
                        cursorBrush = SolidColor(CloudCrystalColors.AccentPrimaryOnGlass),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CloudCrystalActionPill(
                        label = "恢复默认",
                        onClick = { onEndpointChange(MacClipboardPusher.DEFAULT_ENDPOINT_URL) }
                    )
                    CloudCrystalActionPill(
                        label = if (isTestingHealth) "检测中..." else "测试连接",
                        primary = true,
                        enabled = !isTestingHealth,
                        onClick = onTestHealth
                    )
                    Text(
                        text = macHealthStatus,
                        style = CloudCrystalTypography.bodySmall().copy(color = CloudCrystalColors.TextSecondary),
                        modifier = Modifier.weight(1f)
                    )
                }

                // S11: Local LAN IP & Mac bridge command displayed cleanly here
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(CloudCrystalColors.SidebarSurface)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "Mac 终端：adb reverse tcp:18765 tcp:18765 && python3 tools/mac_clipboard_receiver.py",
                        style = CloudCrystalTypography.bodySmall().copy(
                            color = CloudCrystalColors.AccentPrimaryOnGlass,
                            fontSize = 11.sp
                        )
                    )
                    if (localLanIp.isNotBlank()) {
                        Text(
                            text = "本机局域网 IP：$localLanIp",
                            style = CloudCrystalTypography.bodySmall().copy(fontSize = 11.sp)
                        )
                    }
                }
            }

            // Card 3: Native System Screenshot Auto-Capture Info (Zero Accessibility)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(CloudCrystalColors.CardSurface)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "系统截屏自动收录",
                    style = CloudCrystalTypography.titleMedium().copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Text(
                    text = "连接 Mac 时可在悬浮胶囊一键极速截屏；独立使用头显时，直接按下系统截屏快捷键，空间相册+ 将在 5 秒内自动识别新截图并提供自由裁剪、全渠道分享或局域网扫码直传。",
                    style = CloudCrystalTypography.bodySmall().copy(
                        color = CloudCrystalColors.TextSecondary,
                        fontSize = 12.5.sp
                    )
                )
            }

            // Card 4: Default HDR / Spatial Video Export Preset
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(CloudCrystalColors.CardSurface)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "默认 HDR / 空间视频兼容转码档位",
                    style = CloudCrystalTypography.titleMedium().copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    VideoExportPreset.entries.forEach { preset ->
                        val selected = preset == videoPreset
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (selected) CloudCrystalColors.SelectedSurface else CloudCrystalColors.ControlFill
                                )
                                .border(
                                    width = 0.75.dp,
                                    color = if (selected) CloudCrystalColors.AccentPrimaryBorder else CloudCrystalColors.LineSubtleControl,
                                    shape = RoundedCornerShape(999.dp)
                                )
                                .clickable { onSelectVideoPreset(preset) }
                                .padding(horizontal = 16.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = preset.title,
                                style = CloudCrystalTypography.labelMedium().copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) CloudCrystalColors.AccentPrimaryOnGlass else CloudCrystalColors.TextSecondary
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DeleteConfirmDialog(
    items: List<MediaItem>,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(10f)
            .background(CloudCrystalColors.Scrim)
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(440.dp)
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
            Text(
                text = "确认删除 ${items.size} 项媒体？",
                style = CloudCrystalTypography.sectionTitle().copy(fontWeight = FontWeight.SemiBold)
            )
            Text(
                text = "确认后将调用系统媒体库执行删除（系统会弹出最终安全确认）。",
                style = CloudCrystalTypography.bodyMedium()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CloudCrystalActionPill(label = "取消", onClick = onDismiss)
                Box(modifier = Modifier.width(10.dp))
                CloudCrystalActionPill(
                    label = "确认删除",
                    destructive = true,
                    onClick = onConfirm
                )
            }
        }
    }
}

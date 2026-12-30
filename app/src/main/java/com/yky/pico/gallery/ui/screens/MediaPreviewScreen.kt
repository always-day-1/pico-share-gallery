package com.yky.pico.gallery.ui.screens

import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as Media3MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.icons.PicoIcons
import com.pico.spatial.ui.design.icons.filled.Mute
import com.pico.spatial.ui.design.icons.filled.VolumeLoud
import com.pico.spatial.ui.design.icons.outlined.Delete
import com.pico.spatial.ui.design.icons.outlined.Info
import com.pico.spatial.ui.design.icons.outlined.PlayerPause
import com.pico.spatial.ui.design.icons.outlined.PlayerPlay
import com.pico.spatial.ui.design.icons.outlined.Share
import com.yky.pico.gallery.media.MediaItem
import com.yky.pico.gallery.media.SpatialFormat
import com.yky.pico.gallery.ui.components.CloudCrystalActionPill
import com.yky.pico.gallery.ui.components.CloudCrystalIconCircleButton
import com.yky.pico.gallery.ui.components.GalleryVectors
import com.yky.pico.gallery.ui.components.GlassTagBadge
import com.yky.pico.gallery.ui.components.MediaThumbnailImage
import com.yky.pico.gallery.ui.theme.CloudCrystalColors
import com.yky.pico.gallery.ui.theme.CloudCrystalTypography
import com.yky.pico.gallery.ui.theme.cloudCrystalGlass
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun MediaPreviewScreen(
    item: MediaItem,
    currentIndex: Int,
    totalCount: Int,
    isDetailsOpen: Boolean,
    onBack: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onShare: () -> Unit,
    onPushToMac: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    onToggleDetails: () -> Unit,
    modifier: Modifier = Modifier
) {
    var chromeVisible by remember { mutableStateOf(true) }
    var zoomScale by remember(item.id) { mutableFloatStateOf(1f) }
    var panOffset by remember(item.id) { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CloudCrystalColors.ViewerBackdrop)
    ) {
        // Center Immersive Media Stage
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(item.id, item.isPhoto) {
                    detectTapGestures(
                        onTap = { chromeVisible = !chromeVisible },
                        onDoubleTap = {
                            if (item.isPhoto) {
                                if (zoomScale > 1.2f) {
                                    zoomScale = 1f
                                    panOffset = Offset.Zero
                                } else {
                                    zoomScale = 2.4f
                                }
                            }
                        }
                    )
                }
                .then(
                    if (item.isPhoto) {
                        Modifier.pointerInput(item.id) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val nextScale = (zoomScale * zoom).coerceIn(1f, 4f)
                                zoomScale = nextScale
                                panOffset = if (nextScale <= 1.01f) {
                                    Offset.Zero
                                } else {
                                    Offset(
                                        x = (panOffset.x + pan.x).coerceIn(-600f, 600f),
                                        y = (panOffset.y + pan.y).coerceIn(-400f, 400f)
                                    )
                                }
                            }
                        }
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            if (item.isVideo) {
                ImmersiveVideoViewport(
                    item = item,
                    chromeVisible = chromeVisible,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                MediaThumbnailImage(
                    item = item,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 36.dp, vertical = 24.dp)
                        .graphicsLayer {
                            scaleX = zoomScale
                            scaleY = zoomScale
                            translationX = panOffset.x
                            translationY = panOffset.y
                        }
                )
            }
        }

        // Top Translucent Header Bar
        AnimatedVisibility(
            visible = chromeVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xCC0A0E18), Color(0x550A0E18), Color.Transparent)
                        )
                    )
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CloudCrystalIconCircleButton(
                    icon = GalleryVectors.ArrowBack,
                    contentDescription = "返回相册",
                    size = 40.dp,
                    onClick = onBack
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.displayName,
                        style = CloudCrystalTypography.sectionTitle(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = formatDateTime(item.dateTakenMs),
                            style = CloudCrystalTypography.bodySmall()
                        )
                        if (totalCount > 0 && currentIndex >= 0) {
                            Text(
                                text = "· ${currentIndex + 1} / $totalCount",
                                style = CloudCrystalTypography.bodySmall().copy(
                                    color = CloudCrystalColors.TextTertiary,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                    }
                }

                // Format / Resolution / Spatial Metadata Pills (S15)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassTagBadge(text = item.resolutionLabel(), accentDot = null)
                    GlassTagBadge(text = item.formatExtension(), accentDot = null)
                    GlassTagBadge(text = item.formattedSize(), accentDot = null)
                    when (item.spatialFormat) {
                        SpatialFormat.SPATIAL_PHOTO, SpatialFormat.SPATIAL_VIDEO ->
                            GlassTagBadge(
                                text = "3D 空间",
                                accentDot = CloudCrystalColors.AccentSpatial
                            )
                        SpatialFormat.PANORAMA_360 ->
                            GlassTagBadge(
                                text = "360°",
                                accentDot = CloudCrystalColors.AccentSpatial
                            )
                        SpatialFormat.NONE -> Unit
                    }
                    if (item.isHdr) {
                        GlassTagBadge(text = "HDR", accentDot = null)
                    }
                }

                CloudCrystalIconCircleButton(
                    icon = PicoIcons.Outlined.Info,
                    contentDescription = "文件详情",
                    active = isDetailsOpen,
                    size = 40.dp,
                    onClick = onToggleDetails
                )
            }
        }

        // Left / Right Edge Navigation Arrows
        if (chromeVisible && currentIndex > 0) {
            CloudCrystalIconCircleButton(
                icon = GalleryVectors.ArrowBack,
                contentDescription = "上一项",
                size = 44.dp,
                onClick = onPrevious,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 18.dp)
            )
        }
        if (chromeVisible && currentIndex in 0 until (totalCount - 1)) {
            CloudCrystalIconCircleButton(
                icon = GalleryVectors.ArrowForward,
                contentDescription = "下一项",
                size = 44.dp,
                onClick = onNext,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = if (isDetailsOpen) 346.dp else 18.dp)
            )
        }

        // Right-Side Sliding File Details Drawer
        AnimatedVisibility(
            visible = isDetailsOpen,
            enter = fadeIn() + slideInHorizontally(initialOffsetX = { it }),
            exit = fadeOut() + slideOutHorizontally(targetOffsetX = { it }),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(top = 78.dp, bottom = 92.dp, end = 18.dp)
        ) {
            MediaDetailsDrawer(
                item = item,
                onClose = onToggleDetails,
                modifier = Modifier
                    .width(316.dp)
                    .fillMaxHeight()
            )
        }

        // Bottom Centered Floating Action Dock
        AnimatedVisibility(
            visible = chromeVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp)
        ) {
            Row(
                modifier = Modifier
                    .cloudCrystalGlass(
                        cornerRadius = 32.dp,
                        topColor = CloudCrystalColors.OverlaySurface,
                        bottomColor = CloudCrystalColors.OverlaySurface,
                        bordered = true
                    )
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CloudCrystalActionPill(
                    label = "分享",
                    icon = PicoIcons.Outlined.Share,
                    primary = true,
                    onClick = onShare
                )
                CloudCrystalActionPill(
                    label = "快传 Mac",
                    icon = GalleryVectors.LaptopMac,
                    onClick = onPushToMac
                )
                CloudCrystalActionPill(
                    label = if (item.isFavorite) "已收藏" else "收藏",
                    icon = if (item.isFavorite) GalleryVectors.HeartFilled else GalleryVectors.HeartOutlined,
                    onClick = onToggleFavorite
                )
                CloudCrystalActionPill(
                    label = "删除",
                    icon = PicoIcons.Outlined.Delete,
                    destructive = true,
                    onClick = onDelete
                )
            }
        }
    }
}

@Composable
private fun ImmersiveVideoViewport(
    item: MediaItem,
    chromeVisible: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val speeds = remember { listOf(0.5f, 1.0f, 1.5f, 2.0f) }
    var speedIndex by remember(item.id) { mutableStateOf(1) }
    var isMuted by remember(item.id) { mutableStateOf(false) }
    var isPlaying by remember(item.id) { mutableStateOf(true) }
    var positionMs by remember(item.id) { mutableLongStateOf(0L) }
    var durationMs by remember(item.id) { mutableLongStateOf(item.durationMs.coerceAtLeast(1000L)) }

    if (item.previewBitmap != null) {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            MediaThumbnailImage(
                item = item,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 42.dp, vertical = 28.dp)
            )
            if (chromeVisible) {
                VideoPlaybackBar(
                    isPlaying = isPlaying,
                    positionMs = (durationMs * 0.34f).toLong(),
                    durationMs = durationMs,
                    isMuted = isMuted,
                    speed = speeds[speedIndex],
                    onTogglePlay = { isPlaying = !isPlaying },
                    onSeekFraction = { frac -> positionMs = (durationMs * frac).toLong() },
                    onToggleMute = { isMuted = !isMuted },
                    onCycleSpeed = { speedIndex = (speedIndex + 1) % speeds.size },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 86.dp, start = 140.dp, end = 140.dp)
                )
            }
        }
        return
    }

    val exoPlayer = remember(item.id) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(Media3MediaItem.fromUri(item.contentUri))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (exoPlayer.duration > 0L) {
                    durationMs = exoPlayer.duration
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (exoPlayer.duration > 0L) {
                durationMs = exoPlayer.duration
            }
            delay(250L)
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { view -> view.player = exoPlayer },
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 36.dp, vertical = 20.dp)
        )

        if (chromeVisible) {
            VideoPlaybackBar(
                isPlaying = isPlaying,
                positionMs = positionMs,
                durationMs = durationMs,
                isMuted = isMuted,
                speed = speeds[speedIndex],
                onTogglePlay = {
                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                },
                onSeekFraction = { frac ->
                    val target = (durationMs * frac).toLong().coerceIn(0L, durationMs)
                    exoPlayer.seekTo(target)
                    positionMs = target
                },
                onToggleMute = {
                    isMuted = !isMuted
                    exoPlayer.volume = if (isMuted) 0f else 1f
                },
                onCycleSpeed = {
                    speedIndex = (speedIndex + 1) % speeds.size
                    exoPlayer.setPlaybackSpeed(speeds[speedIndex])
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 86.dp, start = 140.dp, end = 140.dp)
            )
        }
    }
}

@Composable
private fun VideoPlaybackBar(
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    isMuted: Boolean,
    speed: Float,
    onTogglePlay: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onCycleSpeed: () -> Unit,
    modifier: Modifier = Modifier
) {
    val progress = (positionMs.toFloat() / durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .cloudCrystalGlass(
                cornerRadius = 24.dp,
                topColor = CloudCrystalColors.OverlaySurface,
                bottomColor = CloudCrystalColors.OverlaySurface,
                bordered = true
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CloudCrystalIconCircleButton(
            icon = if (isPlaying) PicoIcons.Outlined.PlayerPause else PicoIcons.Outlined.PlayerPlay,
            contentDescription = if (isPlaying) "暂停" else "播放",
            size = 36.dp,
            onClick = onTogglePlay
        )

        Text(
            text = formatDurationMs(positionMs),
            style = CloudCrystalTypography.badge().copy(fontSize = 11.5.sp)
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .height(24.dp)
                .pointerInput(durationMs) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        onSeekFraction(frac)
                    }
                },
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(CloudCrystalColors.ControlFill)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .height(5.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(CloudCrystalColors.AccentPrimary)
            )
        }

        Text(
            text = formatDurationMs(durationMs),
            style = CloudCrystalTypography.badge().copy(
                fontSize = 11.5.sp,
                color = CloudCrystalColors.TextTertiary
            )
        )

        CloudCrystalIconCircleButton(
            icon = if (isMuted) PicoIcons.Filled.Mute else PicoIcons.Filled.VolumeLoud,
            contentDescription = if (isMuted) "取消静音" else "静音",
            size = 34.dp,
            iconSize = 16.dp,
            onClick = onToggleMute
        )

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(CloudCrystalColors.ControlFill)
                .clickable(onClick = onCycleSpeed)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = "${speed}x",
                style = CloudCrystalTypography.badge().copy(fontSize = 11.5.sp)
            )
        }
    }
}

@Composable
private fun MediaDetailsDrawer(
    item: MediaItem,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .cloudCrystalGlass(
                cornerRadius = 24.dp,
                topColor = CloudCrystalColors.OverlaySurface,
                bottomColor = CloudCrystalColors.OverlaySurface,
                bordered = true
            )
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = "媒体信息", style = CloudCrystalTypography.sectionTitle())
            CloudCrystalIconCircleButton(
                icon = GalleryVectors.Close,
                contentDescription = "关闭详情",
                size = 32.dp,
                iconSize = 15.dp,
                onClick = onClose
            )
        }

        DetailField("文件名", item.displayName)
        DetailField("拍摄/修改时间", formatDateTime(item.dateTakenMs))
        DetailField("分辨率与大小", "${item.resolutionLabel()} · ${item.formattedSize()}")
        DetailField("媒体格式", "${item.formatExtension()} (${item.mimeType})")
        if (item.isVideo && item.durationMs > 0L) {
            DetailField("视频时长", item.formattedDuration())
        }
        DetailField(
            "空间 / 色彩属性",
            buildList {
                when (item.spatialFormat) {
                    SpatialFormat.SPATIAL_PHOTO -> add("3D 空间照片 (HEIC Stereo)")
                    SpatialFormat.SPATIAL_VIDEO -> add("3D 空间视频 (MV-HEVC)")
                    SpatialFormat.PANORAMA_360 -> add("360° 全景媒体")
                    SpatialFormat.NONE -> add("标准 2D 媒体")
                }
                if (item.isHdr) add("HDR 高动态范围")
                if (item.isScreenRecord) add("PICO 录屏")
            }.joinToString(" · ")
        )
        if (item.relativePath.isNotBlank()) {
            DetailField("存储路径", item.relativePath)
        }
        if (item.diagnosticTags.isNotEmpty()) {
            DetailField("文件头特征 (≤64KB)", item.diagnosticTags.take(5).joinToString(", "))
        }
    }
}

@Composable
private fun DetailField(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = CloudCrystalTypography.bodySmall().copy(color = CloudCrystalColors.TextTertiary)
        )
        Text(
            text = value,
            style = CloudCrystalTypography.bodyMedium().copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            ),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatDateTime(epochMs: Long): String {
    return try {
        val formatter = DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm", Locale.CHINA)
        Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(formatter)
    } catch (_: Throwable) {
        ""
    }
}

private fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", min, sec)
}

package com.yky.pico.gallery.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.icons.PicoIcons
import com.pico.spatial.ui.design.icons.filled.Image as PicoImageIcon
import com.pico.spatial.ui.design.icons.outlined.Camera3d
import com.pico.spatial.ui.design.icons.outlined.Delete
import com.pico.spatial.ui.design.icons.outlined.Grid
import com.pico.spatial.ui.design.icons.outlined.PlayerPlay
import com.pico.spatial.ui.design.icons.outlined.Recording
import com.pico.spatial.ui.design.icons.outlined.Share
import com.pico.spatial.ui.design.icons.outlined.Vr360
import com.yky.pico.gallery.media.GalleryCategory
import com.yky.pico.gallery.media.MediaItem
import com.yky.pico.gallery.media.SpatialFormat
import com.yky.pico.gallery.ui.theme.CloudCrystalColors
import com.yky.pico.gallery.ui.theme.CloudCrystalTypography
import com.yky.pico.gallery.ui.theme.cloudCrystalGlass
import com.yky.pico.gallery.ui.theme.picoHoverEffect

private val MediaBadgeBackdrop = Color(0x66000000)

fun categoryIcon(category: GalleryCategory): ImageVector = when (category) {
    GalleryCategory.ALL -> PicoIcons.Outlined.Grid
    GalleryCategory.PHOTOS -> PicoIcons.Filled.PicoImageIcon
    GalleryCategory.VIDEOS -> GalleryVectors.VideoFilm
    GalleryCategory.SPATIAL -> PicoIcons.Outlined.Camera3d
    GalleryCategory.PANORAMA -> PicoIcons.Outlined.Vr360
    GalleryCategory.SCREEN_RECORD -> PicoIcons.Outlined.Recording
    GalleryCategory.FAVORITES -> GalleryVectors.HeartOutlined
}

@Composable
fun MediaThumbnailImage(
    item: MediaItem,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    if (item.previewBitmap != null) {
        val imageBitmap = remember(item.previewBitmap) { item.previewBitmap.asImageBitmap() }
        Image(
            bitmap = imageBitmap,
            contentDescription = item.displayName,
            modifier = modifier,
            contentScale = contentScale
        )
    } else {
        val context = LocalContext.current
        val request = remember(item.contentUri, item.isVideo) {
            ImageRequest.Builder(context)
                .data(item.contentUri)
                .crossfade(160)
                .apply {
                    if (item.isVideo) {
                        videoFrameMillis(500L)
                    }
                }
                .build()
        }
        AsyncImage(
            model = request,
            contentDescription = item.displayName,
            modifier = modifier,
            contentScale = contentScale
        )
    }
}

@Composable
fun MediaGridTile(
    item: MediaItem,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scale by animateFloatAsState(
        targetValue = if (selectionMode && isSelected) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "tileScale"
    )
    val tileShape = RoundedCornerShape(16.dp)
    val selectedRingMod = if (selectionMode && isSelected) {
        Modifier.border(2.dp, CloudCrystalColors.AccentMint, tileShape)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .scale(scale)
            .picoHoverEffect(tileShape)
            .clip(tileShape)
            .background(CloudCrystalColors.CardSurface)
            .then(selectedRingMod)
            .clickable(onClick = onClick)
    ) {
        MediaThumbnailImage(
            item = item,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )

        // Subtle top scrim for badge legibility
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0x52000000), Color.Transparent)
                    )
                )
        )

        // Top-left spatial / panorama / screen-record / HDR clean dark-pill badges (S15)
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when {
                item.spatialFormat == SpatialFormat.SPATIAL_PHOTO ||
                    item.spatialFormat == SpatialFormat.SPATIAL_VIDEO -> {
                    GlassTagBadge(
                        text = "3D 空间",
                        accentDot = CloudCrystalColors.AccentSpatial,
                        backgroundColor = MediaBadgeBackdrop
                    )
                }
                item.spatialFormat == SpatialFormat.PANORAMA_360 -> {
                    GlassTagBadge(
                        text = "360°",
                        accentDot = CloudCrystalColors.AccentSpatial,
                        backgroundColor = MediaBadgeBackdrop
                    )
                }
                item.isScreenRecord -> {
                    GlassTagBadge(
                        text = "录屏",
                        accentDot = CloudCrystalColors.AccentDanger,
                        backgroundColor = MediaBadgeBackdrop
                    )
                }
            }

            if (item.isHdr) {
                GlassTagBadge(
                    text = "HDR",
                    accentDot = null,
                    backgroundColor = MediaBadgeBackdrop
                )
            }
        }

        // Top-right selection checkbox (in selection mode) OR favorite heart
        if (selectionMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSelected) CloudCrystalColors.AccentPrimary else Color(0x66000000)
                    )
                    .border(
                        width = 1.5.dp,
                        color = if (isSelected) CloudCrystalColors.AccentPrimaryOnGlass else Color(0xB3FFFFFF),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = GalleryVectors.Checkmark,
                        contentDescription = "已选中",
                        tint = CloudCrystalColors.OnAccentPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        } else if (item.isFavorite) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(MediaBadgeBackdrop),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = GalleryVectors.HeartFilled,
                    contentDescription = "已收藏",
                    tint = CloudCrystalColors.AccentDanger,
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        // Bottom scrim + duration capsule for videos
        if (item.isVideo) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0x99000000))
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MediaBadgeBackdrop)
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = PicoIcons.Outlined.PlayerPlay,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(9.dp)
                )
                Text(
                    text = item.formattedDuration().ifBlank { "视频" },
                    style = CloudCrystalTypography.badge()
                )
            }
        }

        // Selected subtle Mint tint wash
        if (selectionMode && isSelected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x1F2DD4BF))
            )
        }
    }
}

@Composable
fun GlassTagBadge(
    text: String,
    accentDot: Color?,
    backgroundColor: Color = MediaBadgeBackdrop,
    borderColor: Color = Color.Transparent
) {
    val shape = RoundedCornerShape(999.dp)
    val base = Modifier
        .clip(shape)
        .background(backgroundColor, shape)
    val decorated = if (borderColor.alpha > 0f) {
        base.border(0.75.dp, borderColor, shape)
    } else {
        base
    }

    Row(
        modifier = decorated.padding(horizontal = 7.dp, vertical = 2.5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (accentDot != null) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(accentDot)
            )
        }
        Text(
            text = text,
            style = CloudCrystalTypography.badge().copy(fontSize = 10.sp)
        )
    }
}

@Composable
fun CloudCrystalActionPill(
    label: String,
    icon: ImageVector? = null,
    primary: Boolean = false,
    destructive: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(999.dp)
    val fillColor = when {
        !enabled -> CloudCrystalColors.CardSurface
        primary -> CloudCrystalColors.AccentPrimary
        destructive -> CloudCrystalColors.AccentDangerSoft
        else -> CloudCrystalColors.ControlFill
    }
    val contentColor = when {
        !enabled -> CloudCrystalColors.TextDisabled
        primary -> CloudCrystalColors.OnAccentPrimary
        destructive -> CloudCrystalColors.AccentDanger
        else -> CloudCrystalColors.TextPrimary
    }
    val borderMod = when {
        !enabled || primary -> Modifier
        destructive -> Modifier.border(0.75.dp, CloudCrystalColors.AccentDanger.copy(alpha = 0.35f), shape)
        else -> Modifier.border(0.75.dp, CloudCrystalColors.LineSubtleControl, shape)
    }

    Row(
        modifier = modifier
            .picoHoverEffect(shape, enabled = enabled)
            .clip(shape)
            .background(fillColor, shape)
            .then(borderMod)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = label,
            style = CloudCrystalTypography.labelMedium().copy(
                color = contentColor,
                fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun CloudCrystalIconCircleButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean = false,
    badgeDotColor: Color? = null,
    tint: Color = CloudCrystalColors.TextPrimary,
    size: Dp = 40.dp,
    iconSize: Dp = 18.dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (active) CloudCrystalColors.AccentPrimarySoft else CloudCrystalColors.ControlFill
    val rimColor = if (active) CloudCrystalColors.AccentPrimaryBorder else CloudCrystalColors.LineSubtleControl
    Box(
        modifier = modifier
            .size(size)
            .picoHoverEffect(CircleShape)
            .clip(CircleShape)
            .background(bg, CircleShape)
            .border(if (active) 1.dp else 0.75.dp, rimColor, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) CloudCrystalColors.AccentPrimaryOnGlass else tint,
            modifier = Modifier.size(iconSize)
        )
        if (badgeDotColor != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 6.dp)
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(badgeDotColor)
            )
        }
    }
}

@Composable
fun CloudCrystalSelectionDock(
    selectedCount: Int,
    allSelectedFavorited: Boolean,
    onShare: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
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
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(CloudCrystalColors.AccentPrimarySoft)
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            Text(
                text = "已选 $selectedCount 项",
                style = CloudCrystalTypography.labelMedium().copy(
                    color = CloudCrystalColors.AccentPrimaryOnGlass,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                )
            )
        }

        Box(
            modifier = Modifier
                .width(1.dp)
                .height(20.dp)
                .background(CloudCrystalColors.Divider)
        )

        CloudCrystalActionPill(
            label = "分享",
            icon = PicoIcons.Outlined.Share,
            primary = true,
            enabled = selectedCount > 0,
            onClick = onShare
        )

        CloudCrystalActionPill(
            label = if (allSelectedFavorited) "取消收藏" else "收藏",
            icon = if (allSelectedFavorited) GalleryVectors.HeartFilled else GalleryVectors.HeartOutlined,
            enabled = selectedCount > 0,
            onClick = onToggleFavorite
        )

        CloudCrystalActionPill(
            label = "删除",
            icon = PicoIcons.Outlined.Delete,
            destructive = true,
            enabled = selectedCount > 0,
            onClick = onDelete
        )

        Spacer(modifier = Modifier.width(2.dp))

        CloudCrystalActionPill(
            label = "取消",
            onClick = onCancel
        )
    }
}

fun drawableToBitmapOrNull(drawable: Drawable?, sizePx: Int = 96): Bitmap? {
    if (drawable == null) return null
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
        return drawable.bitmap
    }
    return try {
        val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: sizePx
        val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: sizePx
        val bitmap = Bitmap.createBitmap(width.coerceAtMost(sizePx), height.coerceAtMost(sizePx), Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        bitmap
    } catch (_: Throwable) {
        null
    }
}

@Composable
fun BrandChannelAvatar(
    appIcon: Drawable?,
    shortBadge: String,
    brandColor: Color,
    accentColor: Color,
    installed: Boolean,
    brandVector: ImageVector? = null,
    size: Dp = 54.dp
) {
    val iconBitmap = remember(appIcon) { drawableToBitmapOrNull(appIcon, 128) }
    val corner = (size.value * 0.30f).dp
    val shape = RoundedCornerShape(corner)
    val textSizeSp = when {
        shortBadge.length <= 1 -> (size.value * 0.44f).sp
        else -> (size.value * 0.32f).sp
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = if (installed) {
                        listOf(brandColor, accentColor)
                    } else {
                        listOf(brandColor.copy(alpha = 0.28f), accentColor.copy(alpha = 0.22f))
                    }
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        when {
            iconBitmap != null -> {
                Image(
                    bitmap = iconBitmap.asImageBitmap(),
                    contentDescription = shortBadge,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(shape),
                    contentScale = ContentScale.Crop,
                    alpha = if (installed) 1f else 0.42f
                )
            }
            brandVector != null -> {
                Icon(
                    imageVector = brandVector,
                    contentDescription = shortBadge,
                    tint = if (installed) Color.White else CloudCrystalColors.TextTertiary,
                    modifier = Modifier.size((size.value * 0.56f).dp)
                )
            }
            else -> {
                Text(
                    text = shortBadge,
                    style = CloudCrystalTypography.titleMedium().copy(
                        fontSize = textSizeSp,
                        fontWeight = FontWeight.Bold,
                        color = if (installed) Color.White else CloudCrystalColors.TextTertiary
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

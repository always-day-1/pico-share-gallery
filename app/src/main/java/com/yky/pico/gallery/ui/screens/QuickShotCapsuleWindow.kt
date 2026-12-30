package com.yky.pico.gallery.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.material.backgroundMaterial
import com.pico.spatial.ui.platform.Material
import com.pico.spatial.ui.platform.MaterialHighlight
import com.yky.pico.gallery.quickshot.QuickShotCoordinator
import com.yky.pico.gallery.quickshot.QuickShotPhase
import com.yky.pico.gallery.quickshot.QuickShotStatusState
import com.yky.pico.gallery.quickshot.SpatialWindowController
import com.yky.pico.gallery.ui.components.GalleryVectors
import com.yky.pico.gallery.ui.theme.CapsuleTokens
import com.yky.pico.gallery.ui.theme.CloudCrystalColors
import com.yky.pico.gallery.ui.theme.CloudCrystalTheme
import com.yky.pico.gallery.ui.theme.CloudCrystalTypography
import com.yky.pico.gallery.ui.theme.isHeadlessTestHost
import com.yky.pico.gallery.ui.theme.picoHoverEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal val CAPSULE_WIDTH = 246.dp
internal val CAPSULE_HEIGHT = 64.dp
internal val CAPSULE_BOTTOM_PADDING = 12.dp

private val CapsuleShape = RoundedCornerShape(32.dp)
private val TileShape = RoundedCornerShape(26.dp)

/**
 * High-contrast deep smoked frosted glass surface (`#E6131B28` over subtle native blur)
 * so the floating pill remains crisp and legible even in bright PICO OS 6 living rooms.
 */
private fun buildCapsuleBackgroundModifier(): Modifier {
    val smokedTint = Modifier.background(CapsuleTokens.SurfaceFill, CapsuleShape)
    if (isHeadlessTestHost()) {
        return smokedTint
    }
    return runCatching {
        Modifier
            .backgroundMaterial(
                enable = true,
                style = Material.Thin,
                highlight = MaterialHighlight.Automatic
            )
            .then(smokedTint)
    }.getOrElse {
        smokedTint
    }
}

/**
 * Independent second spatial window root composable (`QuickShotCapsule`).
 *
 * PICO OS 6 clamps floating window minimums to `320×180dp` and attaches the system drag handle
 * & close control along the bottom edge. Keeping `enableMaterialBackground = false` leaves excess
 * window area fully transparent while `Alignment.BottomCenter` + `padding(bottom = 12.dp)` seats
 * the `246×64dp` capsule snugly right above the system drag handle with zero floating gap.
 */
@Composable
fun QuickShotCapsuleWindow(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coordinator = remember(context) { QuickShotCoordinator.getInstance(context) }
    val status by coordinator.statusState.collectAsStateWithLifecycle()

    LaunchedEffect(coordinator) {
        coordinator.ensureObservingMediaStore()
    }

    CloudCrystalTheme {
        QuickShotCapsuleWindowContainer(
            status = status,
            onImmediateShot = { coordinator.triggerImmediateShot(fromCapsuleWindow = true) },
            onDelayedShot = { coordinator.triggerDelayedShot(delaySeconds = 2, fromCapsuleWindow = true) },
            onOpenGallery = { SpatialWindowController.openMainGallery(context) },
            modifier = modifier
        )
    }
}

/**
 * Bottom-anchored layout container separating window placement from coordinator wiring so both
 * runtime (`QuickShotCapsuleWindow`) and JVM layout tests can verify exact 320×180dp seating.
 */
@Composable
internal fun QuickShotCapsuleWindowContainer(
    status: QuickShotStatusState,
    onImmediateShot: () -> Unit,
    onDelayedShot: () -> Unit,
    onOpenGallery: () -> Unit,
    modifier: Modifier = Modifier,
    panelModifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter
    ) {
        val bottomGap = if (maxHeight >= CAPSULE_HEIGHT + CAPSULE_BOTTOM_PADDING) {
            CAPSULE_BOTTOM_PADDING
        } else {
            0.dp
        }
        QuickShotCapsulePanel(
            status = status,
            onImmediateShot = onImmediateShot,
            onDelayedShot = onDelayedShot,
            onOpenGallery = onOpenGallery,
            modifier = Modifier
                .padding(bottom = bottomGap)
                .then(panelModifier)
        )
    }
}

/**
 * Compact 3-button high-contrast Mint Donggua QuickShot Capsule (`246×64dp`, concentric R32/R26):
 * 1) `截屏` (Mint signature glow key echoing the Mint Smiling Camera icon)
 * 2) `2s 延时` (Crisp white icon + 360° Mint countdown progress arc)
 * 3) `打开相册` (Crisp white icon + 800ms debounce guard)
 */
@Composable
fun QuickShotCapsulePanel(
    status: QuickShotStatusState,
    onImmediateShot: () -> Unit,
    onDelayedShot: () -> Unit,
    onOpenGallery: () -> Unit,
    modifier: Modifier = Modifier,
    onCloseFallback: (() -> Unit)? = null
) {
    val isCapturing = status.phase == QuickShotPhase.CAPTURING ||
        status.phase == QuickShotPhase.PUSHING_TO_MAC
    val isSuccess = status.phase == QuickShotPhase.SUCCESS
    val isError = status.phase == QuickShotPhase.ERROR
    val isCountdown = status.phase == QuickShotPhase.COUNTDOWN && status.countdownSeconds > 0
    val statusSummary = status.engineSummaryBadge()

    val coroutineScope = rememberCoroutineScope()
    var openGalleryCoolingDown by remember { mutableStateOf(false) }

    // 1. Success scale pulse (1 -> 1.06 -> 1 in 180ms)
    val shotScale = remember { Animatable(1f) }
    LaunchedEffect(isSuccess) {
        if (isSuccess && !isHeadlessTestHost()) {
            shotScale.snapTo(1f)
            shotScale.animateTo(1.06f, tween(durationMillis = 90, easing = FastOutSlowInEasing))
            shotScale.animateTo(1f, tween(durationMillis = 90, easing = FastOutSlowInEasing))
        } else {
            shotScale.snapTo(1f)
        }
    }

    // 2. Error horizontal shake (3dp × 2 cycles in 240ms)
    val shotShakeDp = remember { Animatable(0f) }
    LaunchedEffect(isError) {
        if (isError && !isHeadlessTestHost()) {
            shotShakeDp.snapTo(0f)
            repeat(2) {
                shotShakeDp.animateTo(-3f, tween(30, easing = LinearEasing))
                shotShakeDp.animateTo(3f, tween(60, easing = LinearEasing))
                shotShakeDp.animateTo(0f, tween(30, easing = LinearEasing))
            }
        } else {
            shotShakeDp.snapTo(0f)
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier
                .size(CAPSULE_WIDTH, CAPSULE_HEIGHT)
                .clip(CapsuleShape)
                .then(buildCapsuleBackgroundModifier())
                .border(1.dp, CapsuleTokens.BorderSheen, CapsuleShape)
                .padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. 截屏 (Mint signature glow tile / Mint spinner / Green check pulse / Red alert shake)
            val shotBg = when {
                isSuccess -> CloudCrystalColors.AccentSuccessSoft
                isError -> CloudCrystalColors.AccentDangerSoft
                else -> CapsuleTokens.PrimaryShotFill
            }
            val shotBorder = when {
                isSuccess -> CloudCrystalColors.AccentMint.copy(alpha = 0.62f)
                isError -> CloudCrystalColors.AccentDanger.copy(alpha = 0.58f)
                else -> CapsuleTokens.PrimaryShotBorder
            }
            val shotLabel = when {
                isSuccess -> "已存"
                else -> "截屏"
            }
            val shotIconTint = when {
                isSuccess -> CloudCrystalColors.AccentSuccess
                isError -> CloudCrystalColors.AccentDanger
                else -> CapsuleTokens.PrimaryShotIcon
            }
            val shotTextColor = when {
                isSuccess -> CloudCrystalColors.AccentSuccess
                isError -> CloudCrystalColors.AccentDanger
                else -> CapsuleTokens.PrimaryShotText
            }

            CapsuleActionTile(
                label = shotLabel,
                contentDesc = "截屏，$statusSummary",
                backgroundColor = shotBg,
                borderColor = shotBorder,
                textColor = shotTextColor,
                emphasized = true,
                onClick = onImmediateShot,
                modifier = Modifier
                    .size(76.dp, 54.dp)
                    .scale(shotScale.value)
                    .offset { IntOffset(shotShakeDp.value.dp.roundToPx(), 0) },
                iconContent = {
                    when {
                        isCapturing -> SilentCapturingSpinner(
                            color = CloudCrystalColors.AccentMint
                        )
                        isSuccess -> Icon(
                            imageVector = GalleryVectors.Checkmark,
                            contentDescription = null,
                            tint = shotIconTint,
                            modifier = Modifier.size(21.dp)
                        )
                        isError -> Icon(
                            imageVector = GalleryVectors.AlertExclamation,
                            contentDescription = null,
                            tint = shotIconTint,
                            modifier = Modifier.size(21.dp)
                        )
                        else -> Icon(
                            imageVector = GalleryVectors.CameraShutter,
                            contentDescription = null,
                            tint = shotIconTint,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            )

            // 2. 2s 延时 (Crisp white timer / 16sp tabular countdown digit + 360deg Mint sweep ring + "取消")
            CapsuleActionTile(
                label = if (isCountdown) "取消" else "2s 延时",
                contentDesc = if (isCountdown) "取消延时截屏，$statusSummary" else "2秒延时截屏，$statusSummary",
                backgroundColor = if (isCountdown) CapsuleTokens.CountdownSoft else CapsuleTokens.TileDefaultFill,
                borderColor = if (isCountdown) CapsuleTokens.PrimaryShotBorder else Color.Transparent,
                textColor = Color.White,
                emphasized = isCountdown,
                onClick = onDelayedShot,
                modifier = Modifier.size(76.dp, 54.dp),
                iconContent = {
                    if (isCountdown) {
                        CountdownSweepBadge(seconds = status.countdownSeconds)
                    } else {
                        Icon(
                            imageVector = GalleryVectors.TimerCountdown,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            )

            // 3. 打开相册 (Crisp white album icon + 800ms debounce guard + 0.6 alpha cooldown)
            CapsuleActionTile(
                label = "打开相册",
                contentDesc = "打开相册，$statusSummary",
                backgroundColor = CapsuleTokens.TileDefaultFill,
                borderColor = Color.Transparent,
                textColor = Color.White,
                emphasized = false,
                enabled = !openGalleryCoolingDown,
                onClick = {
                    if (!openGalleryCoolingDown) {
                        openGalleryCoolingDown = true
                        onOpenGallery()
                        coroutineScope.launch {
                            delay(800L)
                            openGalleryCoolingDown = false
                        }
                    }
                },
                modifier = Modifier.size(76.dp, 54.dp),
                iconContent = {
                    Icon(
                        imageVector = GalleryVectors.PhotoAlbum,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .size(20.dp)
                            .alpha(if (openGalleryCoolingDown) 0.6f else 1f)
                    )
                }
            )
        }

        // Non-PICO fallback close micro-badge overlaid on top-right corner (occupies zero pill space)
        if (onCloseFallback != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-4).dp)
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(CloudCrystalColors.OverlaySurface)
                    .border(0.75.dp, CloudCrystalColors.LineHairline, CircleShape)
                    .clickable(onClick = onCloseFallback),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = GalleryVectors.Close,
                    contentDescription = "收起悬浮胶囊",
                    tint = CloudCrystalColors.TextSecondary,
                    modifier = Modifier.size(9.dp)
                )
            }
        }
    }
}

@Composable
private fun CapsuleActionTile(
    label: String,
    contentDesc: String,
    backgroundColor: Color,
    borderColor: Color,
    textColor: Color,
    emphasized: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    iconContent: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "capsuleTilePressScale"
    )
    val resolvedBg = if (isPressed) CapsuleTokens.TilePressedFill else backgroundColor
    val borderMod = if (borderColor.alpha > 0f) {
        Modifier.border(0.75.dp, borderColor, TileShape)
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .scale(pressScale)
            .picoHoverEffect(TileShape, enabled = enabled)
            .clip(TileShape)
            .background(resolvedBg, TileShape)
            .then(borderMod)
            .semantics { contentDescription = contentDesc }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 3.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.size(26.dp),
                contentAlignment = Alignment.Center
            ) {
                iconContent()
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = CloudCrystalTypography.badge().copy(
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = if (emphasized) FontWeight.SemiBold else FontWeight.Medium,
                    color = textColor
                ),
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
        }
    }
}

@Composable
private fun SilentCapturingSpinner(color: Color) {
    val startAngle = if (isHeadlessTestHost()) {
        35f
    } else {
        val transition = rememberInfiniteTransition(label = "silentCaptureSpin")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "silentCaptureAngle"
        )
        animated
    }
    Canvas(modifier = Modifier.size(19.dp)) {
        val strokePx = 2.2.dp.toPx()
        val inset = strokePx / 2f
        val arcSize = Size(size.width - strokePx, size.height - strokePx)
        drawArc(
            color = color.copy(alpha = 0.24f),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
        drawArc(
            color = color,
            startAngle = startAngle - 90f,
            sweepAngle = 115f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun CountdownSweepBadge(seconds: Int) {
    val sweepAngle = if (isHeadlessTestHost()) {
        220f
    } else {
        val sweep = remember(seconds) { Animatable(0f) }
        LaunchedEffect(seconds) {
            sweep.snapTo(0f)
            sweep.animateTo(360f, animationSpec = tween(durationMillis = 1000, easing = LinearEasing))
        }
        sweep.value.coerceAtLeast(18f)
    }

    Box(
        modifier = Modifier.size(26.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 2.2.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            drawArc(
                color = CapsuleTokens.CountdownAccent.copy(alpha = 0.28f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            drawArc(
                color = CapsuleTokens.CountdownAccent,
                startAngle = -90f,
                sweepAngle = sweepAngle,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
        }
        Text(
            text = seconds.toString(),
            style = CloudCrystalTypography.labelMedium().copy(
                fontSize = 16.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                fontFeatureSettings = "tnum"
            )
        )
    }
}

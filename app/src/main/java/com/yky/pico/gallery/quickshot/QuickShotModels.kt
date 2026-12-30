package com.yky.pico.gallery.quickshot

import android.graphics.Rect
import com.yky.pico.gallery.media.MediaItem
import com.yky.pico.gallery.viewmodel.QrTransferSessionUi
import kotlin.math.abs
import kotlin.math.roundToInt

enum class QuickShotCaptureEngine(val displayLabel: String) {
    MAC_ADB("Mac 原生截屏桥接")
}

enum class QuickShotPhase {
    IDLE,
    COUNTDOWN,
    CAPTURING,
    PUSHING_TO_MAC,
    SUCCESS,
    ERROR
}

data class QuickShotStatusState(
    val phase: QuickShotPhase = QuickShotPhase.IDLE,
    val countdownSeconds: Int = 0,
    val statusText: String = "就绪",
    val activeEngine: QuickShotCaptureEngine? = null,
    val autoPushToMac: Boolean = true,
    val macReachable: Boolean = false,
    val macAdbReady: Boolean = false,
    val lastFeedbackIsSuccess: Boolean = false,
    val isInWindowCapsuleVisible: Boolean = false,
    val capsulePinnedEnabled: Boolean = false
) {
    val isBusy: Boolean
        get() = phase == QuickShotPhase.COUNTDOWN ||
            phase == QuickShotPhase.CAPTURING ||
            phase == QuickShotPhase.PUSHING_TO_MAC

    fun engineSummaryBadge(): String = when {
        phase == QuickShotPhase.COUNTDOWN && countdownSeconds > 0 -> "倒计时 ${countdownSeconds}s · 再点取消"
        phase == QuickShotPhase.CAPTURING -> "正在截屏并保存到相册..."
        phase == QuickShotPhase.PUSHING_TO_MAC -> "已存相册 · 正在复制到 Mac 剪贴板..."
        phase == QuickShotPhase.SUCCESS -> statusText
        phase == QuickShotPhase.ERROR -> statusText
        macReachable && macAdbReady -> if (autoPushToMac) {
            "连 Mac 就绪 · 截后存相册并复制到 Mac 剪贴板"
        } else {
            "连 Mac 就绪 · 截后存相册并弹出裁剪分享"
        }
        else -> QuickScreenshotEngine.FRIENDLY_OFFLINE_HINT
    }
}

sealed class QuickShotTriggerOutcome {
    data class Triggered(
        val engine: QuickShotCaptureEngine,
        val detail: String,
        val latencyMs: Long = 0L
    ) : QuickShotTriggerOutcome()

    data class MacBridgeUnavailable(
        val macReachable: Boolean,
        val macAdbReady: Boolean,
        val reason: String
    ) : QuickShotTriggerOutcome()

    data class Failed(
        val reason: String
    ) : QuickShotTriggerOutcome()
}

/**
 * Normalized image crop rectangle in [0f..1f] coordinates with strict clamping and minimum span enforcement.
 */
data class CropRegion(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    val widthFraction: Float get() = (right - left).coerceAtLeast(0f)
    val heightFraction: Float get() = (bottom - top).coerceAtLeast(0f)

    fun isFullFrame(epsilon: Float = 0.01f): Boolean {
        return left <= epsilon && top <= epsilon && right >= 1f - epsilon && bottom >= 1f - epsilon
    }

    fun clamped(minSpan: Float = MIN_SPAN): CropRegion {
        val safeMin = minSpan.coerceIn(0.05f, 0.5f)
        var l = minOf(left, right).coerceIn(0f, 1f)
        var r = maxOf(left, right).coerceIn(0f, 1f)
        var t = minOf(top, bottom).coerceIn(0f, 1f)
        var b = maxOf(top, bottom).coerceIn(0f, 1f)

        if (r - l < safeMin) {
            val mid = ((l + r) * 0.5f).coerceIn(safeMin * 0.5f, 1f - safeMin * 0.5f)
            l = (mid - safeMin * 0.5f).coerceIn(0f, 1f - safeMin)
            r = (l + safeMin).coerceAtMost(1f)
        }
        if (b - t < safeMin) {
            val mid = ((t + b) * 0.5f).coerceIn(safeMin * 0.5f, 1f - safeMin * 0.5f)
            t = (mid - safeMin * 0.5f).coerceIn(0f, 1f - safeMin)
            b = (t + safeMin).coerceAtMost(1f)
        }
        return CropRegion(l, t, r, b)
    }

    fun translate(dx: Float, dy: Float): CropRegion {
        val norm = clamped()
        val w = norm.widthFraction
        val h = norm.heightFraction
        val nextLeft = (norm.left + dx).coerceIn(0f, (1f - w).coerceAtLeast(0f))
        val nextTop = (norm.top + dy).coerceIn(0f, (1f - h).coerceAtLeast(0f))
        return CropRegion(
            left = nextLeft,
            top = nextTop,
            right = (nextLeft + w).coerceAtMost(1f),
            bottom = (nextTop + h).coerceAtMost(1f)
        )
    }

    fun resizeHandle(
        handle: CropHandle,
        dx: Float,
        dy: Float,
        minSpan: Float = MIN_SPAN
    ): CropRegion {
        val norm = clamped(minSpan)
        val safeMin = minSpan.coerceIn(0.05f, 0.5f)
        var l = norm.left
        var t = norm.top
        var r = norm.right
        var b = norm.bottom

        when (handle) {
            CropHandle.TOP_LEFT -> {
                l = (l + dx).coerceIn(0f, r - safeMin)
                t = (t + dy).coerceIn(0f, b - safeMin)
            }
            CropHandle.TOP_RIGHT -> {
                r = (r + dx).coerceIn(l + safeMin, 1f)
                t = (t + dy).coerceIn(0f, b - safeMin)
            }
            CropHandle.BOTTOM_LEFT -> {
                l = (l + dx).coerceIn(0f, r - safeMin)
                b = (b + dy).coerceIn(t + safeMin, 1f)
            }
            CropHandle.BOTTOM_RIGHT -> {
                r = (r + dx).coerceIn(l + safeMin, 1f)
                b = (b + dy).coerceIn(t + safeMin, 1f)
            }
            CropHandle.LEFT -> {
                l = (l + dx).coerceIn(0f, r - safeMin)
            }
            CropHandle.RIGHT -> {
                r = (r + dx).coerceIn(l + safeMin, 1f)
            }
            CropHandle.TOP -> {
                t = (t + dy).coerceIn(0f, b - safeMin)
            }
            CropHandle.BOTTOM -> {
                b = (b + dy).coerceIn(t + safeMin, 1f)
            }
            CropHandle.MOVE -> {
                return norm.translate(dx, dy)
            }
        }
        return CropRegion(l, t, r, b).clamped(safeMin)
    }

    fun toPixelRect(bitmapWidth: Int, bitmapHeight: Int): Rect {
        val safeW = bitmapWidth.coerceAtLeast(1)
        val safeH = bitmapHeight.coerceAtLeast(1)
        val norm = clamped()
        val pxLeft = (norm.left * safeW).roundToInt().coerceIn(0, safeW - 1)
        val pxTop = (norm.top * safeH).roundToInt().coerceIn(0, safeH - 1)
        val pxRight = (norm.right * safeW).roundToInt().coerceIn(pxLeft + 1, safeW)
        val pxBottom = (norm.bottom * safeH).roundToInt().coerceIn(pxTop + 1, safeH)
        return Rect(pxLeft, pxTop, pxRight, pxBottom)
    }

    fun pixelDimensionsLabel(sourceWidth: Int, sourceHeight: Int): String {
        if (sourceWidth <= 0 || sourceHeight <= 0) {
            return if (isFullFrame()) "原图整帧" else "${(widthFraction * 100).roundToInt()}% × ${(heightFraction * 100).roundToInt()}%"
        }
        val rect = toPixelRect(sourceWidth, sourceHeight)
        return "${rect.width()}×${rect.height()}"
    }

    companion object {
        const val MIN_SPAN: Float = 0.12f
        val FULL = CropRegion(0f, 0f, 1f, 1f)

        fun fromDragPoints(x1: Float, y1: Float, x2: Float, y2: Float): CropRegion {
            return CropRegion(
                left = minOf(x1, x2),
                top = minOf(y1, y2),
                right = maxOf(x1, x2),
                bottom = maxOf(y1, y2)
            ).clamped()
        }

        fun hitTestHandle(
            region: CropRegion,
            nx: Float,
            ny: Float,
            cornerTolerance: Float = 0.08f,
            edgeTolerance: Float = 0.055f
        ): CropHandle? {
            val norm = region.clamped()
            val nearL = abs(nx - norm.left) <= cornerTolerance
            val nearR = abs(nx - norm.right) <= cornerTolerance
            val nearT = abs(ny - norm.top) <= cornerTolerance
            val nearB = abs(ny - norm.bottom) <= cornerTolerance

            return when {
                nearL && nearT -> CropHandle.TOP_LEFT
                nearR && nearT -> CropHandle.TOP_RIGHT
                nearL && nearB -> CropHandle.BOTTOM_LEFT
                nearR && nearB -> CropHandle.BOTTOM_RIGHT
                abs(nx - norm.left) <= edgeTolerance && ny in norm.top..norm.bottom -> CropHandle.LEFT
                abs(nx - norm.right) <= edgeTolerance && ny in norm.top..norm.bottom -> CropHandle.RIGHT
                abs(ny - norm.top) <= edgeTolerance && nx in norm.left..norm.right -> CropHandle.TOP
                abs(ny - norm.bottom) <= edgeTolerance && nx in norm.left..norm.right -> CropHandle.BOTTOM
                nx in norm.left..norm.right && ny in norm.top..norm.bottom -> CropHandle.MOVE
                else -> null
            }
        }
    }
}

enum class CropHandle {
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    LEFT,
    RIGHT,
    TOP,
    BOTTOM,
    MOVE
}

data class QuickShotInstantShareState(
    val screenshot: MediaItem,
    val cropRegion: CropRegion = CropRegion.FULL,
    val capturedAgoLabel: String = "刚刚捕获",
    val isDispatching: Boolean = false,
    val qrSession: QrTransferSessionUi = QrTransferSessionUi()
)

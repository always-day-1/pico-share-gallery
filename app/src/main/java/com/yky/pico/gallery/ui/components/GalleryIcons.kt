package com.yky.pico.gallery.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Clean geometric Cloud Crystal vector icons supplementing PICO Spatial SDK's built-in `PicoIcons`.
 */
object GalleryVectors {

    val HeartFilled: ImageVector by lazy {
        ImageVector.Builder("HeartFilled", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 21.35f)
                lineTo(10.55f, 20.03f)
                curveTo(5.4f, 15.36f, 2f, 12.28f, 2f, 8.5f)
                curveTo(2f, 5.42f, 4.42f, 3f, 7.5f, 3f)
                curveTo(9.24f, 3f, 10.91f, 3.81f, 12f, 5.09f)
                curveTo(13.09f, 3.81f, 14.76f, 3f, 16.5f, 3f)
                curveTo(19.58f, 3f, 22f, 5.42f, 22f, 8.5f)
                curveTo(22f, 12.28f, 18.6f, 15.36f, 13.45f, 20.04f)
                lineTo(12f, 21.35f)
                close()
            }
        }.build()
    }

    val HeartOutlined: ImageVector by lazy {
        ImageVector.Builder("HeartOutlined", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 20.2f)
                curveTo(12f, 20.2f, 3.5f, 14.8f, 3.5f, 8.8f)
                curveTo(3.5f, 5.9f, 5.7f, 3.8f, 8.4f, 3.8f)
                curveTo(10.0f, 3.8f, 11.3f, 4.6f, 12f, 5.8f)
                curveTo(12.7f, 4.6f, 14.0f, 3.8f, 15.6f, 3.8f)
                curveTo(18.3f, 3.8f, 20.5f, 5.9f, 20.5f, 8.8f)
                curveTo(20.5f, 14.8f, 12f, 20.2f, 12f, 20.2f)
                close()
            }
        }.build()
    }

    val Close: ImageVector by lazy {
        ImageVector.Builder("Close", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(6f, 6f)
                lineTo(18f, 18f)
                moveTo(18f, 6f)
                lineTo(6f, 18f)
            }
        }.build()
    }

    val ArrowBack: ImageVector by lazy {
        ImageVector.Builder("ArrowBack", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15.5f, 5.5f)
                lineTo(9f, 12f)
                lineTo(15.5f, 18.5f)
            }
        }.build()
    }

    val ArrowForward: ImageVector by lazy {
        ImageVector.Builder("ArrowForward", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(8.5f, 5.5f)
                lineTo(15f, 12f)
                lineTo(8.5f, 18.5f)
            }
        }.build()
    }

    val Refresh: ImageVector by lazy {
        ImageVector.Builder("Refresh", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(20f, 12f)
                arcTo(8f, 8f, 0f, true, true, 17.6f, 6.3f)
                moveTo(20f, 4.5f)
                lineTo(20f, 8.5f)
                lineTo(16f, 8.5f)
            }
        }.build()
    }

    val LaptopMac: ImageVector by lazy {
        ImageVector.Builder("LaptopMac", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 6.5f)
                curveTo(5f, 5.7f, 5.7f, 5f, 6.5f, 5f)
                lineTo(17.5f, 5f)
                curveTo(18.3f, 5f, 19f, 5.7f, 19f, 6.5f)
                lineTo(19f, 15.5f)
                lineTo(5f, 15.5f)
                close()
                moveTo(2.5f, 18.5f)
                lineTo(21.5f, 18.5f)
            }
        }.build()
    }

    val QrCode: ImageVector by lazy {
        ImageVector.Builder("QrCode", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 4f); lineTo(10f, 4f); lineTo(10f, 10f); lineTo(4f, 10f); close()
                moveTo(14f, 4f); lineTo(20f, 4f); lineTo(20f, 10f); lineTo(14f, 10f); close()
                moveTo(4f, 14f); lineTo(10f, 14f); lineTo(10f, 20f); lineTo(4f, 20f); close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(14f, 14f); lineTo(17f, 14f); lineTo(17f, 17f); lineTo(14f, 17f); close()
                moveTo(18f, 14f); lineTo(20.5f, 14f); lineTo(20.5f, 16.5f); lineTo(18f, 16.5f); close()
                moveTo(14f, 18f); lineTo(16.5f, 18f); lineTo(16.5f, 20.5f); lineTo(14f, 20.5f); close()
                moveTo(18f, 18f); lineTo(20.5f, 18f); lineTo(20.5f, 20.5f); lineTo(18f, 20.5f); close()
            }
        }.build()
    }

    val VideoFilm: ImageVector by lazy {
        ImageVector.Builder("VideoFilm", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4.5f, 6.5f)
                curveTo(4.5f, 5.4f, 5.4f, 4.5f, 6.5f, 4.5f)
                lineTo(14.5f, 4.5f)
                curveTo(15.6f, 4.5f, 16.5f, 5.4f, 16.5f, 6.5f)
                lineTo(16.5f, 17.5f)
                curveTo(16.5f, 18.6f, 15.6f, 19.5f, 14.5f, 19.5f)
                lineTo(6.5f, 19.5f)
                curveTo(5.4f, 19.5f, 4.5f, 18.6f, 4.5f, 17.5f)
                close()
                moveTo(16.5f, 10f)
                lineTo(20.5f, 7.5f)
                lineTo(20.5f, 16.5f)
                lineTo(16.5f, 14f)
            }
        }.build()
    }

    val FilterSliders: ImageVector by lazy {
        ImageVector.Builder("FilterSliders", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(4f, 7f); lineTo(20f, 7f)
                moveTo(7f, 12f); lineTo(17f, 12f)
                moveTo(10f, 17f); lineTo(14f, 17f)
            }
        }.build()
    }

    val MoreApps: ImageVector by lazy {
        ImageVector.Builder("MoreApps", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(6f, 12f); arcTo(2f, 2f, 0f, true, true, 5.99f, 12f)
                moveTo(12f, 12f); arcTo(2f, 2f, 0f, true, true, 11.99f, 12f)
                moveTo(18f, 12f); arcTo(2f, 2f, 0f, true, true, 17.99f, 12f)
            }
        }.build()
    }

    val Checkmark: ImageVector by lazy {
        ImageVector.Builder("Checkmark", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.6f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5.5f, 12.5f)
                lineTo(10f, 17f)
                lineTo(18.5f, 7.5f)
            }
        }.build()
    }

    val SparkleSpatial: ImageVector by lazy {
        ImageVector.Builder("SparkleSpatial", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3f)
                lineTo(20f, 7.5f)
                lineTo(20f, 16.5f)
                lineTo(12f, 21f)
                lineTo(4f, 16.5f)
                lineTo(4f, 7.5f)
                close()
                moveTo(12f, 12f)
                lineTo(20f, 7.5f)
                moveTo(12f, 12f)
                lineTo(4f, 7.5f)
                moveTo(12f, 12f)
                lineTo(12f, 21f)
            }
        }.build()
    }

    // Crisp brand emblems for pinned share channels (fallback when system app icon isn't loaded)
    val BrandFeishuWing: ImageVector by lazy {
        ImageVector.Builder("BrandFeishuWing", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.White)) {
                moveTo(4.5f, 5.5f)
                lineTo(12.2f, 10.6f)
                lineTo(19.5f, 6.2f)
                lineTo(15.8f, 17.8f)
                lineTo(10.8f, 14.5f)
                lineTo(7.2f, 18.8f)
                close()
            }
        }.build()
    }

    val BrandWeChatBubbles: ImageVector by lazy {
        ImageVector.Builder("BrandWeChatBubbles", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.White)) {
                // Back larger bubble
                moveTo(9.8f, 4.5f)
                curveTo(6.1f, 4.5f, 3.2f, 7.0f, 3.2f, 10.1f)
                curveTo(3.2f, 11.9f, 4.2f, 13.5f, 5.8f, 14.5f)
                lineTo(5.1f, 16.8f)
                lineTo(7.6f, 15.5f)
                curveTo(8.3f, 15.7f, 9.0f, 15.8f, 9.8f, 15.8f)
                curveTo(13.5f, 15.8f, 16.4f, 13.3f, 16.4f, 10.1f)
                curveTo(16.4f, 7.0f, 13.5f, 4.5f, 9.8f, 4.5f)
                close()
            }
            path(fill = SolidColor(Color(0xE0E6FFF0))) {
                // Front overlapping bubble
                moveTo(15.2f, 10.3f)
                curveTo(12.1f, 10.3f, 9.6f, 12.3f, 9.6f, 14.9f)
                curveTo(9.6f, 17.5f, 12.1f, 19.5f, 15.2f, 19.5f)
                curveTo(15.9f, 19.5f, 16.6f, 19.4f, 17.2f, 19.2f)
                lineTo(19.3f, 20.3f)
                lineTo(18.7f, 18.4f)
                curveTo(20.0f, 17.5f, 20.8f, 16.3f, 20.8f, 14.9f)
                curveTo(20.8f, 12.3f, 18.3f, 10.3f, 15.2f, 10.3f)
                close()
            }
        }.build()
    }

    val BrandWhatsApp: ImageVector by lazy {
        ImageVector.Builder("BrandWhatsApp", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3.8f)
                arcTo(8.2f, 8.2f, 0f, true, true, 5.2f, 16.6f)
                lineTo(3.8f, 20.2f)
                lineTo(7.6f, 18.9f)
                arcTo(8.2f, 8.2f, 0f, false, true, 12f, 3.8f)
            }
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(9.3f, 8.8f)
                curveTo(9.0f, 11.4f, 12.2f, 14.8f, 15.0f, 14.6f)
            }
        }.build()
    }

    val BrandInstagram: ImageVector by lazy {
        ImageVector.Builder("BrandInstagram", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f
            ) {
                moveTo(7.2f, 4.2f)
                lineTo(16.8f, 4.2f)
                curveTo(18.5f, 4.2f, 19.8f, 5.5f, 19.8f, 7.2f)
                lineTo(19.8f, 16.8f)
                curveTo(19.8f, 18.5f, 18.5f, 19.8f, 16.8f, 19.8f)
                lineTo(7.2f, 19.8f)
                curveTo(5.5f, 19.8f, 4.2f, 18.5f, 4.2f, 16.8f)
                lineTo(4.2f, 7.2f)
                curveTo(4.2f, 5.5f, 5.5f, 4.2f, 7.2f, 4.2f)
                close()
            }
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.0f
            ) {
                moveTo(12f, 8.3f)
                arcTo(3.7f, 3.7f, 0f, true, true, 11.99f, 8.3f)
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(16.6f, 7.4f)
                arcTo(1.0f, 1.0f, 0f, true, true, 16.59f, 7.4f)
            }
        }.build()
    }

    val BrandInstagramStory: ImageVector by lazy {
        ImageVector.Builder("BrandInstagramStory", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(12f, 4.0f)
                arcTo(8.0f, 8.0f, 0f, true, true, 11.99f, 4.0f)
                moveTo(12f, 8.5f)
                lineTo(12f, 15.5f)
                moveTo(8.5f, 12f)
                lineTo(15.5f, 12f)
            }
        }.build()
    }

    val BrandMessenger: ImageVector by lazy {
        ImageVector.Builder("BrandMessenger", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.EvenOdd
            ) {
                // Outer bubble
                moveTo(12f, 3.8f)
                curveTo(7.4f, 3.8f, 3.8f, 7.2f, 3.8f, 11.5f)
                curveTo(3.8f, 14.0f, 5.0f, 16.2f, 7.0f, 17.6f)
                lineTo(7.0f, 20.6f)
                lineTo(9.9f, 19.0f)
                curveTo(10.6f, 19.2f, 11.3f, 19.3f, 12f, 19.3f)
                curveTo(16.6f, 19.3f, 20.2f, 15.9f, 20.2f, 11.5f)
                curveTo(20.2f, 7.2f, 16.6f, 3.8f, 12f, 3.8f)
                close()
                // Cut-out lightning bolt
                moveTo(7.2f, 13.6f)
                lineTo(11.1f, 9.2f)
                lineTo(13.0f, 11.3f)
                lineTo(16.8f, 9.2f)
                lineTo(12.9f, 13.7f)
                lineTo(11.0f, 11.6f)
                close()
            }
        }.build()
    }

    val BrandMetaInfinity: ImageVector by lazy {
        ImageVector.Builder("BrandMetaInfinity", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5.2f, 14.8f)
                curveTo(4.0f, 12.2f, 5.2f, 8.2f, 7.8f, 8.2f)
                curveTo(10.1f, 8.2f, 11.4f, 11.0f, 12.0f, 12.2f)
                curveTo(12.6f, 13.4f, 13.9f, 16.2f, 16.2f, 16.2f)
                curveTo(18.8f, 16.2f, 20.0f, 12.2f, 18.8f, 9.6f)
                curveTo(17.7f, 7.4f, 15.0f, 7.6f, 13.2f, 10.6f)
                curveTo(11.4f, 13.6f, 8.7f, 17.0f, 6.2f, 15.8f)
                close()
            }
        }.build()
    }

    val BrandMetaAiRing: ImageVector by lazy {
        ImageVector.Builder("BrandMetaAiRing", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.8f
            ) {
                moveTo(12f, 4.6f)
                arcTo(7.4f, 7.4f, 0f, true, true, 11.99f, 4.6f)
            }
        }.build()
    }

    val CameraShutter: ImageVector by lazy {
        ImageVector.Builder("CameraShutter", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 8.2f)
                curveTo(4f, 7.1f, 4.9f, 6.2f, 6f, 6.2f)
                lineTo(8.3f, 6.2f)
                lineTo(9.7f, 4.4f)
                lineTo(14.3f, 4.4f)
                lineTo(15.7f, 6.2f)
                lineTo(18f, 6.2f)
                curveTo(19.1f, 6.2f, 20f, 7.1f, 20f, 8.2f)
                lineTo(20f, 17.6f)
                curveTo(20f, 18.7f, 19.1f, 19.6f, 18f, 19.6f)
                lineTo(6f, 19.6f)
                curveTo(4.9f, 19.6f, 4f, 18.7f, 4f, 17.6f)
                close()
                moveTo(12f, 9.2f)
                arcTo(3.6f, 3.6f, 0f, true, true, 11.99f, 9.2f)
            }
        }.build()
    }

    val TimerCountdown: ImageVector by lazy {
        ImageVector.Builder("TimerCountdown", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9.5f, 3.2f); lineTo(14.5f, 3.2f)
                moveTo(12f, 5.8f)
                arcTo(7.4f, 7.4f, 0f, true, true, 11.99f, 5.8f)
                moveTo(12f, 13.2f); lineTo(15.4f, 9.8f)
            }
        }.build()
    }

    val FloatingCapsule: ImageVector by lazy {
        ImageVector.Builder("FloatingCapsule", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6.5f, 7f)
                lineTo(17.5f, 7f)
                curveTo(19.7f, 7f, 21.5f, 8.8f, 21.5f, 11f)
                lineTo(21.5f, 13f)
                curveTo(21.5f, 15.2f, 19.7f, 17f, 17.5f, 17f)
                lineTo(6.5f, 17f)
                curveTo(4.3f, 17f, 2.5f, 15.2f, 2.5f, 13f)
                lineTo(2.5f, 11f)
                curveTo(2.5f, 8.8f, 4.3f, 7f, 6.5f, 7f)
                close()
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(7.8f, 12f); arcTo(1.4f, 1.4f, 0f, true, true, 7.79f, 12f)
                moveTo(12f, 12f); arcTo(1.4f, 1.4f, 0f, true, true, 11.99f, 12f)
                moveTo(16.2f, 12f); arcTo(1.4f, 1.4f, 0f, true, true, 16.19f, 12f)
            }
        }.build()
    }

    val CropFrame: ImageVector by lazy {
        ImageVector.Builder("CropFrame", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.95f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7f, 3.5f); lineTo(7f, 17f); lineTo(20.5f, 17f)
                moveTo(3.5f, 7f); lineTo(17f, 7f); lineTo(17f, 20.5f)
            }
        }.build()
    }

    val PhotoAlbum: ImageVector by lazy {
        ImageVector.Builder("PhotoAlbum", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4.5f, 5.5f)
                curveTo(4.5f, 4.4f, 5.4f, 3.5f, 6.5f, 3.5f)
                lineTo(17.5f, 3.5f)
                curveTo(18.6f, 3.5f, 19.5f, 4.4f, 19.5f, 5.5f)
                lineTo(19.5f, 18.5f)
                curveTo(19.5f, 19.6f, 18.6f, 20.5f, 17.5f, 20.5f)
                lineTo(6.5f, 20.5f)
                curveTo(5.4f, 20.5f, 4.5f, 19.6f, 4.5f, 18.5f)
                close()
                moveTo(5.5f, 16.8f)
                lineTo(10.2f, 12.2f)
                lineTo(13.4f, 15.2f)
                lineTo(15.8f, 12.8f)
                lineTo(18.8f, 16.2f)
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(9.2f, 8.6f); arcTo(1.3f, 1.3f, 0f, true, true, 9.19f, 8.6f)
            }
        }.build()
    }

    val AlertExclamation: ImageVector by lazy {
        ImageVector.Builder("AlertExclamation", 24.dp, 24.dp, 24f, 24f).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.4f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(12f, 5.5f)
                lineTo(12f, 13.5f)
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 17.5f)
                arcTo(1.4f, 1.4f, 0f, true, true, 11.99f, 17.5f)
            }
        }.build()
    }
}

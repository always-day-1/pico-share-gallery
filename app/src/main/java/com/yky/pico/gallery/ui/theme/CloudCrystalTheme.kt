package com.yky.pico.gallery.ui.theme

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.hover.disableSpatialHoverEffect
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import com.pico.spatial.ui.foundation.material.backgroundMaterial
import com.pico.spatial.ui.platform.Material
import com.pico.spatial.ui.platform.MaterialHighlight

/**
 * Cloud Crystal Smoked Mint v1.2.1 Design Tokens calibrated for PICO OS 6.4.0 bright & dark
 * passthrough environments and harmonized with the "Mint Smiling Camera" brand icon.
 *
 * Principle: use high-contrast deep smoked blue-slate glass (~75–83% opaque) over PICO OS spatial
 * window material so white text stays razor-sharp in bright living rooms while retaining ambient
 * glass depth, paired with a unified Mint Teal / Emerald (`#34D399` / `#2DD4BF`) brand family.
 */
object CloudCrystalColors {
    // v1.2.1 High-Contrast Deep Smoked Cloud Crystal Glass Surfaces
    val WindowTint = Color(0xBF101826)          // 75% deep smoked sea-slate over OS spatial material
    val WindowFallback = Color(0xEB101826)      // 92% fallback for non-PICO / Robolectric hosts
    val SidebarSurface = Color(0xD40C1320)      // 83% deeper smoked slate sidebar rail
    val CardSurface = Color(0x18FFFFFF)         // elevated translucent card fill on smoked glass
    val ControlFill = Color(0x24FFFFFF)         // crisp interactive control fill
    val ControlFillHover = Color(0x33FFFFFF)
    val ControlFillPressed = Color(0x42FFFFFF)
    val SelectedSurface = Color(0x2B34D399)     // 17% Mint glass highlight for selected nav & chips
    val OverlaySurface = Color(0xEA0E1624)      // 92% unified deep smoked overlay (settings / share / dialogs)
    val Scrim = Color(0x8004080F)               // 50% smoked modal scrim
    val ViewerBackdrop = Color(0xF0090E18)

    // v1.2.1 Mint Teal / Emerald Brand Accents (harmonized with Mint Smiling Camera icon)
    val AccentPrimary = Color(0xFF2DD4BF)       // luminous Mint Teal primary action fill
    val AccentMint = Color(0xFF34D399)          // signature Mint Emerald brand highlight
    val OnAccentPrimary = Color(0xFF061E1A)     // deep pine-ink foreground on solid Mint buttons (>10:1 contrast)
    val AccentPrimaryOnGlass = Color(0xFF5EEAD4) // crisp luminous Mint foreground on dark smoked glass
    val AccentPrimarySoft = Color(0x2E2DD4BF)   // 18% soft Mint glass glow fill
    val AccentPrimaryBorder = Color(0x5234D399) // 32% subtle Mint rim stroke
    val AccentSuccess = Color(0xFF34D399)
    val AccentSuccessSoft = Color(0x3334D399)
    val AccentAlert = Color(0xFFFFBF00)
    val AccentAlertSoft = Color(0x29FFBF00)
    val AccentDanger = Color(0xFFFF5C5C)
    val AccentDangerSoft = Color(0x33FF4D4D)
    val AccentSpatial = Color(0xFFA99BFF)       // exclusively for 3D / 360 badges

    // v1.2.1 High-Contrast Text Hierarchy
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xE8F1F5F9)
    val TextTertiary = Color(0xB3CBD5E1)
    val TextDisabled = Color(0x66FFFFFF)

    // Subtle glass hairlines & Mint top sheen
    val LineHairline = Color(0x2EFFFFFF)        // 18% crisp glass edge
    val LineSubtleControl = Color(0x1FFFFFFF)   // 12% subtle control rim
    val LineTopSheen = Color(0x38A7F3D0)        // pale mint-white top highlight
    val Divider = Color(0x22FFFFFF)

    // Deprecated v1.1 aliases kept mapped to Frost v1.2 tokens for seamless migration
    @Deprecated("Use AccentPrimary", ReplaceWith("AccentPrimary"))
    val PicoBlue = AccentPrimary
    @Deprecated("Use AccentPrimaryOnGlass", ReplaceWith("AccentPrimaryOnGlass"))
    val PicoBlueBright = AccentPrimaryOnGlass
    @Deprecated("Use AccentPrimarySoft", ReplaceWith("AccentPrimarySoft"))
    val PicoBlueGlow = AccentPrimarySoft
    @Deprecated("Use AccentPrimaryOnGlass", ReplaceWith("AccentPrimaryOnGlass"))
    val PicoCyan = AccentPrimaryOnGlass
    @Deprecated("Use AccentSpatial", ReplaceWith("AccentSpatial"))
    val PicoPurple = AccentSpatial
    @Deprecated("Use AccentDanger", ReplaceWith("AccentDanger"))
    val PicoRed = AccentDanger
    @Deprecated("Use AccentAlert", ReplaceWith("AccentAlert"))
    val PicoAmber = AccentAlert
    @Deprecated("Use AccentSuccess", ReplaceWith("AccentSuccess"))
    val PicoGreen = AccentSuccess

    @Deprecated("Use WindowTint / WindowFallback")
    val WindowGlassTop = WindowFallback
    @Deprecated("Use WindowTint / WindowFallback")
    val WindowGlassBottom = WindowFallback
    @Deprecated("Use SidebarSurface")
    val SidebarGlassTop = SidebarSurface
    @Deprecated("Use SidebarSurface")
    val SidebarGlassBottom = SidebarSurface
    @Deprecated("Use OverlaySurface")
    val ElevatedGlass = OverlaySurface
    @Deprecated("Use OverlaySurface")
    val DockGlassTop = OverlaySurface
    @Deprecated("Use OverlaySurface")
    val DockGlassBottom = OverlaySurface
    @Deprecated("Use SelectedSurface")
    val ControlFillSelected = SelectedSurface
    @Deprecated("Use AccentPrimarySoft")
    val ActiveBlueSurface = AccentPrimarySoft
    @Deprecated("Use AccentDangerSoft")
    val DangerSurface = AccentDangerSoft
    @Deprecated("Use Scrim")
    val ScrimDark = Scrim
    @Deprecated("Use LineHairline")
    val BorderBright = LineHairline
    @Deprecated("Use LineHairline")
    val BorderMedium = LineHairline
    @Deprecated("Use Color.Transparent or LineHairline")
    val BorderSubtle = LineHairline
    @Deprecated("Use TextDisabled")
    val TextMuted = TextDisabled
}

/**
 * Dedicated tokens for the v1.2.1 compact 3-key Mint Donggua QuickShot Capsule (246×64dp, R32/R26).
 */
object CapsuleTokens {
    val SurfaceFill = Color(0xE6131B28)         // 90% deep smoked frosted slate (zero white soap-bar washout)
    val FallbackFill = SurfaceFill
    val BorderSheen: Brush = Brush.verticalGradient(
        colors = listOf(Color(0x3BA7F3D0), Color(0x2BFFFFFF), Color(0x16FFFFFF))
    )
    val PrimaryShotFill = Color(0x2E2DD4BF)     // 18% soft Mint teal brand glow for primary 截屏 tile
    val PrimaryShotBorder = Color(0x5734D399)   // 34% crisp Mint accent rim
    val PrimaryShotIcon = Color(0xFF5EEAD4)
    val PrimaryShotText = Color(0xFFECFDF5)
    val TileDefaultFill = Color(0x16FFFFFF)     // subtle dark-glass button surface
    val TileHoverFill = Color(0x26FFFFFF)
    val TilePressedFill = Color(0x38FFFFFF)
    val CountdownSoft = Color(0x362DD4BF)
    val CountdownAccent = Color(0xFF34D399)
}

val LocalGalleryFontFamily = compositionLocalOf<FontFamily> { FontFamily.SansSerif }
val LocalSpatialHoverEnabled = compositionLocalOf { true }

object CloudCrystalTypography {
    @Composable
    fun displayTitle(): TextStyle = TextStyle(
        fontFamily = LocalGalleryFontFamily.current,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.2).sp,
        color = CloudCrystalColors.TextPrimary
    )

    @Composable
    fun sectionTitle(): TextStyle = TextStyle(
        fontFamily = LocalGalleryFontFamily.current,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        color = CloudCrystalColors.TextPrimary
    )

    @Composable
    fun titleMedium(): TextStyle = TextStyle(
        fontFamily = LocalGalleryFontFamily.current,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        color = CloudCrystalColors.TextPrimary
    )

    @Composable
    fun bodyMedium(): TextStyle = TextStyle(
        fontFamily = LocalGalleryFontFamily.current,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = CloudCrystalColors.TextSecondary
    )

    @Composable
    fun bodySmall(): TextStyle = TextStyle(
        fontFamily = LocalGalleryFontFamily.current,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = CloudCrystalColors.TextTertiary
    )

    @Composable
    fun labelMedium(): TextStyle = TextStyle(
        fontFamily = LocalGalleryFontFamily.current,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = CloudCrystalColors.TextPrimary
    )

    @Composable
    fun badge(): TextStyle = TextStyle(
        fontFamily = LocalGalleryFontFamily.current,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        fontFeatureSettings = "tnum",
        color = CloudCrystalColors.TextPrimary
    )
}

@Composable
fun CloudCrystalTheme(
    fontFamily: FontFamily = FontFamily.SansSerif,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalGalleryFontFamily provides fontFamily) {
        content()
    }
}

private val hasPicoOsSpatialFramework: Boolean by lazy {
    try {
        Class.forName("android.view.ISpaceWindowAttributes")
        true
    } catch (_: Throwable) {
        false
    }
}

/**
 * Wraps content in native PICO OS 6 `PicoTheme` on PICO Space Pro devices where
 * `android.view.ISpaceWindowAttributes` is present on the OS bootclasspath, and
 * gracefully degrades on standard Android / Robolectric hosts without crashing.
 */
@Composable
fun SafePicoTheme(content: @Composable () -> Unit) {
    if (hasPicoOsSpatialFramework) {
        PicoTheme(content = content)
    } else {
        content()
    }
}

internal fun isHeadlessTestHost(): Boolean {
    return !hasPicoOsSpatialFramework ||
        Build.FINGERPRINT.equals("robolectric", ignoreCase = true) ||
        Build.HARDWARE.equals("robolectric", ignoreCase = true)
}

/**
 * Applies Cloud Crystal Frost overlay/container styling.
 *
 * PICO OS 6.4.0 stability rule:
 * - `useNativeMaterial` defaults to `false` so inner panels and modal cards never create coplanar
 *   3D `SpatialBackgroundMaterial` depth planes at Z=0 that Z-fight and flicker against photos.
 * - `bordered` defaults to `false` per v1.2 Frost guidelines; pass `bordered = true` only on
 *   elevated overlays or floating docks for a single 1dp `LineHairline` outline.
 */
fun Modifier.cloudCrystalGlass(
    cornerRadius: Dp = 24.dp,
    material: Material = Material.Regular,
    topColor: Color = CloudCrystalColors.OverlaySurface,
    bottomColor: Color = topColor,
    borderWidth: Dp = 1.dp,
    brightBorder: Boolean = false,
    bordered: Boolean = false,
    useNativeMaterial: Boolean = false
): Modifier = composed {
    val shape = RoundedCornerShape(cornerRadius)
    val nativeMod = if (useNativeMaterial && !isHeadlessTestHost()) {
        try {
            Modifier.backgroundMaterial(
                enable = true,
                style = material,
                highlight = MaterialHighlight.Automatic
            )
        } catch (_: Throwable) {
            Modifier
        }
    } else {
        Modifier
    }

    val bgMod = if (topColor == bottomColor) {
        Modifier.background(color = topColor, shape = shape)
    } else {
        val bgBrush = remember(topColor, bottomColor) {
            Brush.verticalGradient(colors = listOf(topColor, bottomColor))
        }
        Modifier.background(brush = bgBrush, shape = shape)
    }

    val borderMod = if (bordered) {
        val borderColor = if (brightBorder) CloudCrystalColors.LineHairline else CloudCrystalColors.LineHairline
        Modifier.border(width = borderWidth, color = borderColor, shape = shape)
    } else {
        Modifier
    }

    this
        .clip(shape)
        .then(nativeMod)
        .then(bgMod)
        .then(borderMod)
}

fun Modifier.cloudCrystalPill(
    fillColor: Color = CloudCrystalColors.ControlFill,
    borderColor: Color = Color.Transparent,
    cornerRadius: Dp = 999.dp
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    val base = this
        .clip(shape)
        .background(fillColor, shape)
    return if (borderColor.alpha > 0f) {
        base.border(1.dp, borderColor, shape)
    } else {
        base
    }
}

fun Modifier.picoHoverEffect(
    shape: Shape = RoundedCornerShape(16.dp),
    enabled: Boolean = true
): Modifier = composed {
    val base = this.clip(shape)
    val hoverAllowed = enabled && LocalSpatialHoverEnabled.current
    if (hoverAllowed && !isHeadlessTestHost()) {
        try {
            base.spatialHoverEffect()
        } catch (_: Throwable) {
            base
        }
    } else {
        base
    }
}

fun Modifier.picoDisableHover(disabled: Boolean): Modifier = composed {
    if (!isHeadlessTestHost()) {
        try {
            this.disableSpatialHoverEffect(disabled)
        } catch (_: Throwable) {
            this
        }
    } else {
        this
    }
}

/**
 * Truly consumes pointer clicks without ripple so modal card interiors never leak
 * clicks or gaze hover through to underlying gallery grids (unlike `clickable(enabled = false)`).
 */
fun Modifier.consumePointerClicks(): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    this.clickable(
        interactionSource = interactionSource,
        indication = null,
        onClick = {}
    )
}

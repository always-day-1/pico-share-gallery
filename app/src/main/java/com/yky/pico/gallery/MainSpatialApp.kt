package com.yky.pico.gallery

import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.foundation.dsl.ContainerProxy
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.Form
import com.pico.spatial.ui.foundation.dsl.Placement
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.spatial.ui.foundation.dsl.WindowContainer
import com.pico.spatial.ui.foundation.dsl.WindowContainerSize
import com.pico.spatial.ui.foundation.dsl.WorldScale
import com.pico.spatial.ui.platform.resize.CaptionBarType
import com.pico.spatial.ui.platform.resize.ContainerResizeRestriction
import com.pico.spatial.ui.platform.resize.ContainerResizeType
import com.yky.pico.gallery.quickshot.SpatialWindowController
import com.yky.pico.gallery.ui.GalleryAppRoot
import com.yky.pico.gallery.ui.screens.QuickShotCapsuleWindow
import com.yky.pico.gallery.ui.theme.SafePicoTheme

internal val CAPSULE_SIDE_OFFSET = 10.dp

/**
 * Anchors the QuickShot Capsule snugly to the right side of the primary gallery window (+10dp)
 * so it stays naturally visible beside the gallery without floating out of the default FOV or
 * spawning centered behind the main window (`occlusionRatio = 1.0`).
 *
 * Matches `"Default"` first and also falls back to any onstage non-capsule container in case
 * PICO OS maps the launcher window to `PICO_SYSTEM_DEFAULT_WINDOWCONTAINER`.
 */
internal fun resolveCapsulePlacement(containers: List<ContainerProxy>): Placement {
    val anchor = containers.firstOrNull {
        it.id == SpatialWindowController.MAIN_GALLERY_WINDOW_ID && it.state.isOnstage
    } ?: containers.firstOrNull {
        it.id == SpatialWindowController.MAIN_GALLERY_WINDOW_ID
    } ?: containers.firstOrNull {
        it.id != SpatialWindowController.QUICK_SHOT_CAPSULE_WINDOW_ID && it.state.isOnstage
    } ?: containers.firstOrNull {
        it.id != SpatialWindowController.QUICK_SHOT_CAPSULE_WINDOW_ID
    }

    return if (anchor != null) {
        Placement.right(anchorContainer = anchor, offset = CAPSULE_SIDE_OFFSET)
    } else {
        Placement.none()
    }
}

fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        DefaultWindowContainer {
            SafePicoTheme {
                GalleryAppRoot(
                    modifier = Modifier.windowConstraints(
                        minWidth = 960.dp,
                        minHeight = 600.dp
                    )
                )
            }
        }

        WindowContainer(
            id = SpatialWindowController.QUICK_SHOT_CAPSULE_WINDOW_ID,
            form = Form.Planar,
            properties = {
                defaultSize = WindowContainerSize(width = 246.dp, height = 64.dp)
                resizeType = ContainerResizeType.ContentSize
                defaultResizeRestriction = ContainerResizeRestriction.UniformResizable
                worldScale = WorldScale.Dynamic
                enableMaterialBackground = false
                defaultCaptionBarType = CaptionBarType.AutomaticHide
                placement = { resolveCapsulePlacement(containers) }
                targetActivity = QuickShotCapsuleActivity::class.java
            }
        ) {
            SafePicoTheme {
                QuickShotCapsuleWindow(
                    modifier = Modifier.windowConstraints(
                        minWidth = 246.dp,
                        maxWidth = 320.dp,
                        minHeight = 64.dp,
                        maxHeight = 180.dp
                    )
                )
            }
        }
    }

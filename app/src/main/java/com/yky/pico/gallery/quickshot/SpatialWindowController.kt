package com.yky.pico.gallery.quickshot

import android.content.Context
import android.content.Intent
import android.util.Log
import com.pico.spatial.ui.platform.containers.closeWindowContainer
import com.pico.spatial.ui.platform.containers.openWindowContainer
import com.yky.pico.gallery.LaunchActivity
import com.yky.pico.gallery.window.WindowInstanceArbiter
import com.yky.pico.gallery.window.WindowInstanceArbiter.Role

/**
 * Multi-window coordinator enforcing strict single-instance semantics (max 1 Main Gallery window +
 * max 1 QuickShot Capsule window) via [WindowInstanceArbiter], Manifest `singleTask` + isolated
 * `taskAffinity`, right-side `Placement` anchoring (+10dp), and Launcher-equivalent root intents.
 *
 * Gracefully degrades on non-PICO / Robolectric hosts without crashing.
 */
object SpatialWindowController {
    private const val TAG = "SpatialWindowCtrl"

    const val MAIN_GALLERY_WINDOW_ID = "Default"
    const val QUICK_SHOT_CAPSULE_WINDOW_ID = "QuickShotCapsule"
    const val QUICK_SHOT_CAPSULE_TAG = "quick_shot_capsule_primary"

    private val detectedPicoSpatialRuntime: Boolean by lazy {
        try {
            Class.forName("android.view.ISpaceWindowAttributes")
            true
        } catch (_: Throwable) {
            false
        }
    }

    @Volatile
    internal var spatialRuntimeOverrideForTesting: Boolean? = null

    @Volatile
    internal var openCapsuleContainerAction: (Context) -> Unit = { ctx ->
        ctx.openWindowContainer(
            id = QUICK_SHOT_CAPSULE_WINDOW_ID,
            tag = QUICK_SHOT_CAPSULE_TAG
        )
    }

    private val hasPicoSpatialRuntime: Boolean
        get() = spatialRuntimeOverrideForTesting ?: detectedPicoSpatialRuntime

    fun isSpatialRuntimeAvailable(): Boolean = hasPicoSpatialRuntime

    /**
     * Brings forward the existing floating capsule window, or opens the sole instance anchored
     * snugly to the right side (+10dp) of the main gallery window if absent.
     *
     * Returns `true` if handled as an independent PICO Spatial window; returns `false` on non-PICO
     * hosts so callers can toggle the in-window fallback capsule.
     */
    fun openQuickShotCapsule(context: Context): Boolean {
        if (!hasPicoSpatialRuntime) return false
        if (WindowInstanceArbiter.bringToFront(context, Role.CAPSULE)) return true
        if (!WindowInstanceArbiter.tryBeginOpen(Role.CAPSULE)) return true
        return runCatching {
            openCapsuleContainerAction(context)
            true
        }.getOrElse {
            Log.w(TAG, "Spatial capsule window open failed, using in-window fallback: ${it.message}")
            false
        }
    }

    /**
     * Restores or re-opens the floating capsule on cold-start / wake-up when the user has kept
     * the pinned capsule preference enabled.
     *
     * - If the sole capsule instance is already alive (possibly hidden/occluded after wake-up),
     *   raises it to the foreground.
     * - If the capsule task was reclaimed while asleep/rebooted, spawns the sole instance at
     *   its right-side (+10dp) anchor, respecting the 1.5s single-instance debounce guard.
     */
    fun restoreOrOpenPinnedCapsule(context: Context): Boolean {
        if (!hasPicoSpatialRuntime) return false
        if (WindowInstanceArbiter.bringToFront(context, Role.CAPSULE)) return true
        if (!WindowInstanceArbiter.tryBeginOpen(Role.CAPSULE)) return false
        return runCatching {
            openCapsuleContainerAction(context)
            true
        }.getOrElse {
            Log.w(TAG, "Auto-restore spatial capsule failed: ${it.message}")
            false
        }
    }

    fun closeQuickShotCapsule(context: Context): Boolean {
        if (!hasPicoSpatialRuntime) return false
        return try {
            context.closeWindowContainer(
                id = QUICK_SHOT_CAPSULE_WINDOW_ID,
                tag = QUICK_SHOT_CAPSULE_TAG
            )
            true
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Builds the canonical Launcher-equivalent Intent for [LaunchActivity] so `filterEquals`
     * matches the system Launcher's root Intent and OS `singleTask` routing always reuses the
     * single primary task instead of creating a second window.
     */
    fun buildMainGalleryLaunchIntent(context: Context): Intent {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(context, LaunchActivity::class.java)
                .setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
        return launch.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        )
    }

    /**
     * Explicit user intent to open/return to the primary 空间相册+ window (`LaunchActivity`).
     * Reuses the existing window if alive; otherwise launches the sole instance with 1.5s debounce.
     */
    fun openMainGallery(context: Context): Boolean {
        if (WindowInstanceArbiter.bringToFront(context, Role.MAIN)) return true
        if (!WindowInstanceArbiter.tryBeginOpen(Role.MAIN)) return true
        val launch = buildMainGalleryLaunchIntent(context)
        return runCatching {
            context.startActivity(launch)
            true
        }.getOrElse {
            Log.w(TAG, "Failed to launch main gallery activity: ${it.message}")
            false
        }
    }

    /**
     * Background callback helper: brings forward an already-running primary gallery window
     * without ever spawning a brand-new window.
     */
    fun bringMainGalleryToFrontIfAlive(context: Context): Boolean =
        WindowInstanceArbiter.bringToFront(context, Role.MAIN)

    internal fun resetForTesting() {
        spatialRuntimeOverrideForTesting = null
        openCapsuleContainerAction = { ctx ->
            ctx.openWindowContainer(
                id = QUICK_SHOT_CAPSULE_WINDOW_ID,
                tag = QUICK_SHOT_CAPSULE_TAG
            )
        }
    }
}

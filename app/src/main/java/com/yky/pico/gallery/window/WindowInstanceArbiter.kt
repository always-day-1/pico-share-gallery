package com.yky.pico.gallery.window

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.pico.spatial.ui.platform.containers.restoreWindowContainer
import com.yky.pico.gallery.LaunchActivity
import com.yky.pico.gallery.QuickShotCapsuleActivity
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap

/**
 * Process-wide strict single-instance arbiter for PICO OS 6 spatial windows.
 *
 * Guarantees at most 1 primary gallery window (`LaunchActivity`) and at most 1 floating capsule
 * window (`QuickShotCapsuleActivity`) coexist throughout the entire app lifecycle, regardless of
 * whether launch originates from the Launcher icon, the capsule's "打开相册" button, the gallery's
 * capsule toggle, wake-up auto-restore, or post-capture callbacks.
 */
object WindowInstanceArbiter {
    enum class Role(
        val activityClassName: String,
        val containerId: String,
        val tag: String?
    ) {
        MAIN(
            activityClassName = "com.yky.pico.gallery.LaunchActivity",
            containerId = "Default",
            tag = null
        ),
        CAPSULE(
            activityClassName = "com.yky.pico.gallery.QuickShotCapsuleActivity",
            containerId = "QuickShotCapsule",
            tag = "quick_shot_capsule_primary"
        )
    }

    internal const val OPEN_DEBOUNCE_MS = 1_500L

    private val live = ConcurrentHashMap<Role, WeakReference<Activity>>()
    private val lastOpenAt = ConcurrentHashMap<Role, Long>()

    @Volatile
    internal var elapsedRealtimeProvider: () -> Long = { SystemClock.elapsedRealtime() }

    /**
     * In PICO Spatial SDK 6.3.4, `ctx.restoreWindowContainer(...)` is only valid when an
     * immersive Stage is open; invoking it in Shared Space throws and logs noisy
     * `IllegalStateException: There is no stage open` traces on every raise. Since 空间相册+
     * runs purely in Shared Space Planar WindowContainers, default to `false` unless an active
     * Stage is explicitly present, and raise cleanly via `AppTask.moveToFront()` / `singleTask`.
     */
    @Volatile
    internal var stageOpenProvider: () -> Boolean = { false }

    @Volatile
    internal var restoreContainerAction: (Context, Role) -> Boolean = { ctx, role ->
        if (stageOpenProvider()) {
            runCatching {
                ctx.restoreWindowContainer(id = role.containerId, tag = role.tag)
            }.getOrDefault(false)
        } else {
            false
        }
    }

    @Volatile
    internal var fallbackRaiseSingleTaskAction: (Context, Role) -> Boolean = { ctx, role ->
        runCatching {
            val intent = buildBringToFrontIntent(ctx, role)
            ctx.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    internal fun buildBringToFrontIntent(ctx: Context, role: Role): Intent {
        return when (role) {
            Role.MAIN -> {
                (ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
                    ?: Intent(ctx, LaunchActivity::class.java)
                        .setAction(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_LAUNCHER))
                    .addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED or
                            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                    )
            }

            Role.CAPSULE -> {
                Intent(ctx, QuickShotCapsuleActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                    )
                }
            }
        }
    }

    private fun liveActivity(role: Role): Activity? =
        live[role]?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }

    /**
     * Must be invoked in `Activity.onCreate` before `super.onCreate`.
     * Returns `false` if this instance is a duplicate and must immediately call `finish()`.
     */
    @Synchronized
    fun claim(activity: Activity, role: Role): Boolean {
        val existing = liveActivity(role)
        if (existing != null && existing !== activity) {
            bringToFront(activity, role)
            return false
        }
        live[role] = WeakReference(activity)
        return true
    }

    @Synchronized
    fun release(activity: Activity, role: Role) {
        if (live[role]?.get() === activity) {
            live.remove(role)
        }
    }

    /**
     * Finds all OS AppTasks owned by this app belonging to [role] (survives process restart).
     */
    fun findTasks(ctx: Context, role: Role): List<ActivityManager.AppTask> {
        val am = ctx.getSystemService(ActivityManager::class.java) ?: return emptyList()
        return runCatching {
            am.appTasks.filter { task ->
                val info = task.taskInfo
                info.baseActivity?.className == role.activityClassName ||
                    info.topActivity?.className == role.activityClassName
            }
        }.getOrDefault(emptyList())
    }

    fun isAlive(ctx: Context, role: Role): Boolean =
        liveActivity(role) != null || findTasks(ctx, role).isNotEmpty()

    /**
     * Brings an existing instance of [role] to the foreground and returns `true`.
     *
     * Shared Space resilience:
     * 1. Calls `restoreWindowContainer` (un-minimizes / sets container visible);
     * 2. Calls `AppTask.moveToFront()` (raises Z-order & focus);
     * 3. If both return false while an instance is still alive (common in Shared Space when
     *    a small capsule is occluded behind the main window or excluded from recents), falls back
     *    to a `singleTask`-safe raise intent (guarded by [tryBeginOpen] debounce) so the existing
     *    sole instance is genuinely raised to foreground without ever creating a duplicate.
     *
     * Returns `false` if no instance exists; never creates a brand-new window.
     */
    fun bringToFront(ctx: Context, role: Role): Boolean {
        val liveAct = liveActivity(role)
        val tasks = findTasks(ctx, role)
        if (liveAct == null && tasks.isEmpty()) return false

        val restored = runCatching { restoreContainerAction(ctx, role) }.getOrDefault(false)
        val movedTask = tasks.firstOrNull()?.let { task ->
            runCatching {
                task.moveToFront()
                true
            }.getOrDefault(false)
        } ?: false

        if (!restored && !movedTask) {
            // Shared Space fallback: raise the already-running singleTask activity to foreground
            if (tryBeginOpen(role)) {
                fallbackRaiseSingleTaskAction(ctx, role)
            }
        }
        return true
    }

    /**
     * Called by the active owner in `onResume` to remove any stray duplicate tasks of [role].
     */
    fun dedupe(owner: Activity, role: Role) {
        findTasks(owner, role)
            .filter { task ->
                runCatching { task.taskInfo.taskId != owner.taskId }.getOrDefault(false)
            }
            .forEach { duplicateTask ->
                runCatching { duplicateTask.finishAndRemoveTask() }
            }
    }

    /**
     * Debounces rapid open/raise requests within [OPEN_DEBOUNCE_MS] so double-taps cannot spawn
     * concurrent creation races before the first Activity reaches `onCreate`.
     */
    @Synchronized
    fun tryBeginOpen(role: Role): Boolean {
        val now = elapsedRealtimeProvider()
        val prev = lastOpenAt[role]
        if (prev != null && now - prev < OPEN_DEBOUNCE_MS) return false
        lastOpenAt[role] = now
        return true
    }

    @Synchronized
    internal fun resetForTesting() {
        live.clear()
        lastOpenAt.clear()
        elapsedRealtimeProvider = { SystemClock.elapsedRealtime() }
        stageOpenProvider = { false }
        restoreContainerAction = { ctx, role ->
            if (stageOpenProvider()) {
                runCatching {
                    ctx.restoreWindowContainer(id = role.containerId, tag = role.tag)
                }.getOrDefault(false)
            } else {
                false
            }
        }
        fallbackRaiseSingleTaskAction = { ctx, role ->
            runCatching {
                ctx.startActivity(buildBringToFrontIntent(ctx, role))
                true
            }.getOrDefault(false)
        }
    }
}

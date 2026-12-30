package com.yky.pico.gallery.window

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Looper
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.pico.spatial.core.container.SpatialContainerState
import com.pico.spatial.ui.foundation.dsl.ContainerProxy
import com.pico.spatial.ui.foundation.dsl.Placement
import com.yky.pico.gallery.CAPSULE_SIDE_OFFSET
import com.yky.pico.gallery.LaunchActivity
import com.yky.pico.gallery.QuickShotCapsuleActivity
import com.yky.pico.gallery.media.MediaItem
import com.yky.pico.gallery.media.MediaType
import com.yky.pico.gallery.quickshot.QuickShotCoordinator
import com.yky.pico.gallery.quickshot.SpatialWindowController
import com.yky.pico.gallery.resolveCapsulePlacement
import com.yky.pico.gallery.viewmodel.GalleryViewModel
import com.yky.pico.gallery.window.WindowInstanceArbiter.Role
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * Pure JVM / Robolectric verification suite for v1.2.1:
 * - Strict single-instance spatial windows (max 1 Main + max 1 Capsule)
 * - Right-side Placement (+10dp) anchoring & occlusion prevention
 * - Shared Space silent raise without noisy `restoreWindowContainer` stage exceptions
 * - Pinned capsule persistence & wake-up auto-restore
 * - Manifest task retention, 246x64 3-key pill metadata & Vibe Lab security compliance
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SingleInstanceWindowTest {

    private lateinit var app: Application

    private data class FakeContainerState(
        override val isFocused: Boolean = true,
        override val isOnstage: Boolean = true,
        override val isSighted: Boolean = true
    ) : SpatialContainerState

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        WindowInstanceArbiter.resetForTesting()
        SpatialWindowController.resetForTesting()
        QuickShotCoordinator.getInstance(app).setCapsulePinnedEnabled(false)
        val shadowApp = Shadows.shadowOf(app)
        while (shadowApp.nextStartedActivity != null) {
            // drain stale started activities
        }
    }

    @After
    fun tearDown() {
        QuickShotCoordinator.getInstance(app).setCapsulePinnedEnabled(false)
        WindowInstanceArbiter.resetForTesting()
        SpatialWindowController.resetForTesting()
    }

    // region 1. Manifest Single-Instance, Task Retention & Vibe Lab Security Compliance

    @Test
    fun manifestDeclaresSingleTaskIsolatedAffinityTaskRetentionAndCapsulePillMetadata() {
        val pm = app.packageManager
        val pkg = app.packageName

        val appInfo = pm.getApplicationInfo(pkg, 0)
        assertEquals(0, appInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
        assertEquals(0, appInfo.flags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC)

        val mainInfo = pm.getActivityInfo(
            ComponentName(pkg, LaunchActivity::class.java.name),
            PackageManager.GET_META_DATA
        )
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TASK, mainInfo.launchMode)
        assertTrue((mainInfo.flags and ActivityInfo.FLAG_ALWAYS_RETAIN_TASK_STATE) != 0)
        assertEquals("Default", mainInfo.metaData.getString("pico.spatial.windowcontainer.id"))
        assertEquals("1360x820", mainInfo.metaData.getString("pico.spatial.windowcontainer.defaultsize"))
        assertEquals(1, mainInfo.metaData.getInt("pico.spatial.windowcontainer.materialbackground"))

        val capsuleInfo = pm.getActivityInfo(
            ComponentName(pkg, QuickShotCapsuleActivity::class.java.name),
            PackageManager.GET_META_DATA
        )
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TASK, capsuleInfo.launchMode)
        assertEquals("$pkg.capsule", capsuleInfo.taskAffinity)
        assertNotEquals(mainInfo.taskAffinity, capsuleInfo.taskAffinity)
        assertTrue((capsuleInfo.flags and ActivityInfo.FLAG_ALWAYS_RETAIN_TASK_STATE) != 0)
        assertTrue((capsuleInfo.flags and ActivityInfo.FLAG_EXCLUDE_FROM_RECENTS) != 0)
        assertEquals(0, capsuleInfo.flags and ActivityInfo.FLAG_ALLOW_TASK_REPARENTING)
        assertEquals(ActivityInfo.DOCUMENT_LAUNCH_NEVER, capsuleInfo.documentLaunchMode)
        assertEquals("QuickShotCapsule", capsuleInfo.metaData.getString("pico.spatial.windowcontainer.id"))
        assertEquals("246x64", capsuleInfo.metaData.getString("pico.spatial.windowcontainer.defaultsize"))
        assertEquals(0, capsuleInfo.metaData.getInt("pico.spatial.windowcontainer.materialbackground"))

        val pkgInfo = pm.getPackageInfo(pkg, PackageManager.GET_SERVICES)
        val services = pkgInfo.services.orEmpty()
        assertTrue(
            "No AccessibilityService should be declared in Vibe Lab build",
            services.none { it.permission == android.Manifest.permission.BIND_ACCESSIBILITY_SERVICE }
        )
    }

    // endregion

    // region 2. Right-Side Placement Anchoring (+10dp)

    private fun newContainerProxy(
        id: String,
        tag: String?,
        state: SpatialContainerState,
        containerId: Int
    ): ContainerProxy {
        val ctor = ContainerProxy::class.java.getDeclaredConstructor(
            String::class.java,
            String::class.java,
            SpatialContainerState::class.java,
            Int::class.javaPrimitiveType
        )
        ctor.isAccessible = true
        return ctor.newInstance(id, tag, state, containerId)
    }

    @Test
    fun capsulePlacementAnchorsRightOfMainWindowWith10DpOffset() {
        val defaultMain = newContainerProxy(
            id = SpatialWindowController.MAIN_GALLERY_WINDOW_ID,
            tag = null,
            state = FakeContainerState(isOnstage = true),
            containerId = 101
        )
        val systemUnnamedMain = newContainerProxy(
            id = "PICO_SYSTEM_DEFAULT_WINDOWCONTAINER",
            tag = null,
            state = FakeContainerState(isOnstage = true),
            containerId = 102
        )
        val selfCapsule = newContainerProxy(
            id = SpatialWindowController.QUICK_SHOT_CAPSULE_WINDOW_ID,
            tag = SpatialWindowController.QUICK_SHOT_CAPSULE_TAG,
            state = FakeContainerState(isOnstage = true),
            containerId = 201
        )

        // 1. Prefers Default onstage window + 10dp tight right offset
        val p1 = resolveCapsulePlacement(listOf(selfCapsule, defaultMain))
        assertEquals(Placement.right(defaultMain, 10.dp), p1)
        assertEquals(10.dp, CAPSULE_SIDE_OFFSET)

        // 2. Falls back to system-mapped default window when id is PICO_SYSTEM_DEFAULT_WINDOWCONTAINER
        val p2 = resolveCapsulePlacement(listOf(selfCapsule, systemUnnamedMain))
        assertEquals(Placement.right(systemUnnamedMain, 10.dp), p2)

        // 3. Returns Placement.none() when no gallery anchor exists
        assertEquals(Placement.none(), resolveCapsulePlacement(listOf(selfCapsule)))
        assertEquals(Placement.none(), resolveCapsulePlacement(emptyList()))
    }

    // endregion

    // region 3. WindowInstanceArbiter Claim, Release, Shared Space Raise Fallback & Debounce

    @Test
    fun arbiterRejectsDuplicateClaimBringsExistingToFrontAndAllowsReclaimAfterRelease() {
        val restoredRoles = mutableListOf<Role>()
        WindowInstanceArbiter.restoreContainerAction = { _, role ->
            restoredRoles.add(role)
            true
        }

        val firstMain = Robolectric.buildActivity(Activity::class.java).create().get()
        val duplicateMain = Robolectric.buildActivity(Activity::class.java).create().get()
        val soleCapsule = Robolectric.buildActivity(Activity::class.java).create().get()

        assertTrue(WindowInstanceArbiter.claim(firstMain, Role.MAIN))
        assertTrue(WindowInstanceArbiter.claim(soleCapsule, Role.CAPSULE))
        assertTrue(WindowInstanceArbiter.isAlive(app, Role.MAIN))
        assertTrue(WindowInstanceArbiter.isAlive(app, Role.CAPSULE))

        assertFalse(WindowInstanceArbiter.claim(duplicateMain, Role.MAIN))
        assertEquals(listOf(Role.MAIN), restoredRoles)

        // Releasing the rejected duplicate must NOT drop ownership of firstMain
        WindowInstanceArbiter.release(duplicateMain, Role.MAIN)
        assertTrue(WindowInstanceArbiter.isAlive(app, Role.MAIN))
        assertFalse(WindowInstanceArbiter.claim(duplicateMain, Role.MAIN))

        // Releasing firstMain allows a fresh instance to claim ownership
        WindowInstanceArbiter.release(firstMain, Role.MAIN)
        assertFalse(WindowInstanceArbiter.isAlive(app, Role.MAIN))
        assertTrue(WindowInstanceArbiter.claim(duplicateMain, Role.MAIN))
        assertTrue(WindowInstanceArbiter.isAlive(app, Role.MAIN))
    }

    @Test
    fun bringToFrontFallsBackToSingleTaskRaiseWhenRestoreFailsInSharedSpace() {
        var nowMs = 50_000L
        val raisedRoles = mutableListOf<Role>()
        WindowInstanceArbiter.elapsedRealtimeProvider = { nowMs }
        // Simulate Shared Space where restoreWindowContainer returns false and appTasks is empty
        WindowInstanceArbiter.restoreContainerAction = { _, _ -> false }
        WindowInstanceArbiter.fallbackRaiseSingleTaskAction = { _, role ->
            raisedRoles.add(role)
            true
        }

        val capsule = Robolectric.buildActivity(Activity::class.java).create().get()
        assertTrue(WindowInstanceArbiter.claim(capsule, Role.CAPSULE))

        // First bringToFront triggers singleTask raise fallback so occluded capsule surfaces
        assertTrue(WindowInstanceArbiter.bringToFront(app, Role.CAPSULE))
        assertEquals(listOf(Role.CAPSULE), raisedRoles)

        // Rapid second tap within 1500ms is debounced and does not spam startActivity
        nowMs += 300L
        assertTrue(WindowInstanceArbiter.bringToFront(app, Role.CAPSULE))
        assertEquals(1, raisedRoles.size)

        // Verify the raise Intent targets QuickShotCapsuleActivity with singleTask-safe flags
        val raiseIntent = WindowInstanceArbiter.buildBringToFrontIntent(app, Role.CAPSULE)
        assertEquals(QuickShotCapsuleActivity::class.java.name, raiseIntent.component?.className)
        assertTrue((raiseIntent.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
        assertTrue((raiseIntent.flags and Intent.FLAG_ACTIVITY_REORDER_TO_FRONT) != 0)
        assertTrue((raiseIntent.flags and Intent.FLAG_ACTIVITY_SINGLE_TOP) != 0)
    }

    @Test
    fun sharedSpaceBringToFrontSkipsRestoreWindowContainerWithoutStageNoise() {
        var stageChecked = 0
        val raisedRoles = mutableListOf<Role>()
        WindowInstanceArbiter.stageOpenProvider = {
            stageChecked++
            false
        }
        WindowInstanceArbiter.fallbackRaiseSingleTaskAction = { _, role ->
            raisedRoles.add(role)
            true
        }

        val capsule = Robolectric.buildActivity(Activity::class.java).create().get()
        assertTrue(WindowInstanceArbiter.claim(capsule, Role.CAPSULE))
        assertTrue(WindowInstanceArbiter.bringToFront(app, Role.CAPSULE))
        assertEquals("Default restoreContainerAction should check stage presence first", 1, stageChecked)
        assertEquals(listOf(Role.CAPSULE), raisedRoles)
    }

    @Test
    fun arbiterDebouncesRapidOpenRequestsWithin1500Ms() {
        var nowMs = 10_000L
        WindowInstanceArbiter.elapsedRealtimeProvider = { nowMs }

        assertTrue(WindowInstanceArbiter.tryBeginOpen(Role.MAIN))
        nowMs += 500L
        assertFalse(WindowInstanceArbiter.tryBeginOpen(Role.MAIN))
        assertTrue(WindowInstanceArbiter.tryBeginOpen(Role.CAPSULE))

        nowMs += 999L
        assertFalse(WindowInstanceArbiter.tryBeginOpen(Role.MAIN))

        nowMs += 1L
        assertTrue(WindowInstanceArbiter.tryBeginOpen(Role.MAIN))
    }

    // endregion

    // region 4. SpatialWindowController Launch Flags & Strict Single-Instance Routing

    @Test
    fun buildMainGalleryLaunchIntentMatchesLauncherRootIntentAndFlags() {
        val intent = SpatialWindowController.buildMainGalleryLaunchIntent(app)
        assertEquals(Intent.ACTION_MAIN, intent.action)
        assertTrue(intent.hasCategory(Intent.CATEGORY_LAUNCHER))
        assertTrue((intent.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
        assertTrue((intent.flags and Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED) != 0)
        assertEquals(LaunchActivity::class.java.name, intent.component?.className)
    }

    @Test
    fun openMainGalleryNeverStartsSecondActivityWhenAlreadyAlive() {
        val restored = mutableListOf<Role>()
        WindowInstanceArbiter.restoreContainerAction = { _, role ->
            restored.add(role)
            true
        }

        val existingMain = Robolectric.buildActivity(Activity::class.java).create().get()
        assertTrue(WindowInstanceArbiter.claim(existingMain, Role.MAIN))

        assertTrue(SpatialWindowController.openMainGallery(app))
        assertEquals(listOf(Role.MAIN), restored)
        assertNull(
            "Must NOT call startActivity when LaunchActivity is already alive",
            Shadows.shadowOf(app).nextStartedActivity
        )
    }

    @Test
    fun openMainGalleryWhenAbsentStartsExactlyOnceAcrossRapidTripleTap() {
        var nowMs = 20_000L
        WindowInstanceArbiter.elapsedRealtimeProvider = { nowMs }

        assertTrue(SpatialWindowController.openMainGallery(app))
        nowMs += 200L
        assertTrue(SpatialWindowController.openMainGallery(app))
        nowMs += 200L
        assertTrue(SpatialWindowController.openMainGallery(app))

        val shadowApp = Shadows.shadowOf(app)
        val firstIntent = shadowApp.nextStartedActivity
        assertNotNull("First openMainGallery should start LaunchActivity", firstIntent)
        assertEquals(Intent.ACTION_MAIN, firstIntent!!.action)
        assertTrue(firstIntent.hasCategory(Intent.CATEGORY_LAUNCHER))
        assertNull("Rapid 2nd and 3rd calls must be debounced", shadowApp.nextStartedActivity)
    }

    @Test
    fun bringMainGalleryToFrontIfAliveNeverSpawnsNewWindow() {
        WindowInstanceArbiter.restoreContainerAction = { _, _ -> true }
        assertFalse(SpatialWindowController.bringMainGalleryToFrontIfAlive(app))
        assertNull(Shadows.shadowOf(app).nextStartedActivity)

        val existingMain = Robolectric.buildActivity(Activity::class.java).create().get()
        WindowInstanceArbiter.claim(existingMain, Role.MAIN)
        assertTrue(SpatialWindowController.bringMainGalleryToFrontIfAlive(app))
        assertNull(Shadows.shadowOf(app).nextStartedActivity)
    }

    @Test
    fun openQuickShotCapsuleDeduplicatesRapidCallsAndReusesLiveCapsule() {
        var nowMs = 30_000L
        var openContainerCalls = 0
        val restoredRoles = mutableListOf<Role>()
        WindowInstanceArbiter.elapsedRealtimeProvider = { nowMs }
        WindowInstanceArbiter.restoreContainerAction = { _, role ->
            restoredRoles.add(role)
            true
        }
        SpatialWindowController.spatialRuntimeOverrideForTesting = true
        SpatialWindowController.openCapsuleContainerAction = { openContainerCalls++ }

        assertTrue(SpatialWindowController.openQuickShotCapsule(app))
        nowMs += 300L
        assertTrue(SpatialWindowController.openQuickShotCapsule(app))
        nowMs += 300L
        assertTrue(SpatialWindowController.openQuickShotCapsule(app))
        assertEquals(1, openContainerCalls)

        val capsule = Robolectric.buildActivity(Activity::class.java).create().get()
        assertTrue(WindowInstanceArbiter.claim(capsule, Role.CAPSULE))
        nowMs += 5_000L
        assertTrue(SpatialWindowController.openQuickShotCapsule(app))
        assertEquals(1, openContainerCalls)
        assertEquals(listOf(Role.CAPSULE), restoredRoles)
    }

    // endregion

    // region 5. Persistent Pinned Capsule State & Wake-Up / Reopen Auto-Restore

    @Test
    fun pinnedCapsuleAutoRestoresAfterReclaimAndStopsAfterExplicitClose() {
        var nowMs = 40_000L
        var openContainerCalls = 0
        val restoredRoles = mutableListOf<Role>()
        WindowInstanceArbiter.elapsedRealtimeProvider = { nowMs }
        WindowInstanceArbiter.restoreContainerAction = { _, role ->
            restoredRoles.add(role)
            true
        }
        SpatialWindowController.spatialRuntimeOverrideForTesting = true
        SpatialWindowController.openCapsuleContainerAction = { openContainerCalls++ }

        val coordinator = QuickShotCoordinator.getInstance(app)
        val viewModel = GalleryViewModel(app).apply {
            capsuleAutoRestoreDelayMs = 0L
        }

        // 1. Default unpinned -> onHostResumed must NOT spawn capsule
        assertFalse(coordinator.isCapsulePinnedEnabled())
        viewModel.onHostResumed(app)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, openContainerCalls)

        // 2. User opens capsule -> pinned preference becomes true & opens once
        viewModel.openOrToggleQuickShotCapsule(app)
        assertTrue(coordinator.isCapsulePinnedEnabled())
        assertEquals(1, openContainerCalls)

        // 3. Simulate sleep/reclaim (no live capsule instance, debounce window elapsed)
        nowMs += 5_000L
        viewModel.onHostResumed(app)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals("Pinned capsule must auto-reopen on gallery resume after reclaim", 2, openContainerCalls)

        // 4. Simulate wake-up when capsule IS still alive (occluded behind main window) -> raise only, never spawn new
        val liveCapsule = Robolectric.buildActivity(Activity::class.java).create().get()
        assertTrue(WindowInstanceArbiter.claim(liveCapsule, Role.CAPSULE))
        nowMs += 5_000L
        viewModel.onHostResumed(app)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals("Alive capsule must be raised rather than duplicated", 2, openContainerCalls)
        assertEquals(listOf(Role.CAPSULE), restoredRoles)

        // 5. Simulate explicit user close of capsule -> preference cleared, resume no longer auto-opens
        WindowInstanceArbiter.release(liveCapsule, Role.CAPSULE)
        coordinator.setCapsulePinnedEnabled(false)
        nowMs += 5_000L
        viewModel.onHostResumed(app)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals("Explicitly closed capsule must NOT auto-open on resume", 2, openContainerCalls)
    }

    // endregion

    // region 6. Post-Capture Flow Never Auto-Spawns Duplicate Main Window

    @Test
    fun capsuleScreenshotCaptureDoesNotAutoSpawnMainGalleryWhenAbsent() {
        val coordinator = QuickShotCoordinator.getInstance(app)
        val t0 = 1_767_100_000_000L

        // Exercise immediate Instant Share path (autoPushToMac=false) synchronously
        coordinator.setAutoPushToMac(false)
        try {
            coordinator.onMediaItemsLoaded(emptyList(), nowMs = t0)
            coordinator.dismissInstantShare()

            val freshShot = MediaItem(
                id = 9001L,
                contentUri = Uri.parse("content://media/external/images/9001"),
                displayName = "Screenshot_20261230_141000.png",
                mimeType = "image/png",
                dateTakenMs = t0 + 1_000L,
                dateModifiedSec = (t0 + 1_000L) / 1000L,
                sizeBytes = 2_400_000L,
                width = 2560,
                height = 1440,
                relativePath = "Pictures/Screenshots/",
                mediaType = MediaType.PHOTO,
                isScreenshot = true
            )

            val captured = coordinator.onMediaItemsLoaded(listOf(freshShot), nowMs = t0 + 1_500L)
            assertTrue("Fresh screenshot should be captured", captured)
            assertNotNull("Instant share state should be prepared", coordinator.instantShareState.value)
            assertNull(
                "Screenshot capture must NEVER auto-spawn a new LaunchActivity when main window is absent",
                Shadows.shadowOf(app).nextStartedActivity
            )
            coordinator.dismissInstantShare()
        } finally {
            coordinator.setAutoPushToMac(true)
        }
    }

    // endregion
}

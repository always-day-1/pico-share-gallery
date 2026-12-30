package com.yky.pico.gallery.quickshot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.yky.pico.gallery.media.MediaItem
import com.yky.pico.gallery.media.MediaType
import com.yky.pico.gallery.transfer.MacBridgeClient
import com.yky.pico.gallery.transfer.MacClipboardPusher
import com.yky.pico.gallery.transfer.MacHealthInfo
import com.yky.pico.gallery.transfer.MacPushResult
import com.yky.pico.gallery.transfer.MacTriggerScreenshotResult
import com.yky.pico.gallery.transfer.TransferableFile
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import java.nio.charset.StandardCharsets

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QuickShotEngineAndStateTest {

    private class FakeMacBridgeClient(
        var health: MacHealthInfo = MacHealthInfo(reachable = false),
        var triggerResult: MacTriggerScreenshotResult = MacTriggerScreenshotResult(success = false)
    ) : MacBridgeClient {
        var triggerCalls = 0
        private var url = MacClipboardPusher.DEFAULT_ENDPOINT_URL
        override fun getEndpointUrl(): String = url
        override fun setEndpointUrl(url: String) { this.url = url }
        override suspend fun checkHealth(endpointUrl: String): MacHealthInfo = health
        override suspend fun triggerMacScreenshot(endpointUrl: String, mode: String): MacTriggerScreenshotResult {
            triggerCalls++
            return triggerResult
        }
        override suspend fun pushFiles(
            files: List<TransferableFile>,
            endpointUrl: String,
            onFileProgress: (Int, Int) -> Unit
        ): MacPushResult = MacPushResult(files.size, files.size, "ok", true)
    }

    // region 1. Mac Companion Screenshot Routing (Zero Accessibility)

    @Test
    fun engineTriggersMacNativeScreenshotWhenOnlineAndReady() = runTest {
        val mac = FakeMacBridgeClient(
            health = MacHealthInfo(reachable = true, adbReady = true, adbScreenshotSupported = true),
            triggerResult = MacTriggerScreenshotResult(success = true, method = "app_function", latencyMs = 46L)
        )
        val engine = QuickScreenshotEngine(mac)

        val outcome = engine.triggerScreenshot()
        assertTrue(outcome is QuickShotTriggerOutcome.Triggered)
        val triggered = outcome as QuickShotTriggerOutcome.Triggered
        assertEquals(QuickShotCaptureEngine.MAC_ADB, triggered.engine)
        assertEquals(46L, triggered.latencyMs)
        assertEquals(1, mac.triggerCalls)
    }

    @Test
    fun engineReturnsFriendlyOfflineHintWhenMacOfflineOrAdbNotReady() = runTest {
        // Case A: Mac offline
        val offlineMac = FakeMacBridgeClient(health = MacHealthInfo(reachable = false))
        val outA = QuickScreenshotEngine(offlineMac).triggerScreenshot()
        assertTrue(outA is QuickShotTriggerOutcome.MacBridgeUnavailable)
        val unavailableA = outA as QuickShotTriggerOutcome.MacBridgeUnavailable
        assertFalse(unavailableA.macReachable)
        assertEquals(QuickScreenshotEngine.FRIENDLY_OFFLINE_HINT, unavailableA.reason)
        assertEquals(0, offlineMac.triggerCalls)

        // Case B: Mac reachable but ADB not ready
        val noAdbMac = FakeMacBridgeClient(
            health = MacHealthInfo(reachable = true, adbReady = false, adbScreenshotSupported = false)
        )
        val outB = QuickScreenshotEngine(noAdbMac).triggerScreenshot()
        assertTrue(outB is QuickShotTriggerOutcome.MacBridgeUnavailable)
        val unavailableB = outB as QuickShotTriggerOutcome.MacBridgeUnavailable
        assertTrue(unavailableB.macReachable)
        assertFalse(unavailableB.macAdbReady)
        assertEquals(QuickScreenshotEngine.FRIENDLY_OFFLINE_HINT, unavailableB.reason)
        assertEquals(0, noAdbMac.triggerCalls)

        // Case C: Mac ADB ready but trigger fails -> Failed outcome (no crash, no accessibility prompt)
        val failMac = FakeMacBridgeClient(
            health = MacHealthInfo(reachable = true, adbReady = true, adbScreenshotSupported = true),
            triggerResult = MacTriggerScreenshotResult(success = false, message = "adb error")
        )
        val outC = QuickScreenshotEngine(failMac).triggerScreenshot()
        assertTrue(outC is QuickShotTriggerOutcome.Failed)
        assertEquals("adb error", (outC as QuickShotTriggerOutcome.Failed).reason)
        assertEquals(1, failMac.triggerCalls)
    }

    // endregion

    // region 2. 5-Second Debounced & Deduplicated Screenshot Capture

    private fun makeShot(
        id: Long,
        name: String,
        tsMs: Long,
        isScreenshot: Boolean = true,
        sizeBytes: Long = 2_000_000L
    ): MediaItem = MediaItem(
        id = id,
        contentUri = Uri.parse("content://media/external/images/$id"),
        displayName = name,
        mimeType = "image/png",
        dateTakenMs = tsMs,
        dateModifiedSec = tsMs / 1000L,
        sizeBytes = sizeBytes,
        width = 2560,
        height = 1440,
        relativePath = if (isScreenshot) "Pictures/Screenshots/" else "DCIM/Camera/",
        mediaType = MediaType.PHOTO,
        isScreenshot = isScreenshot
    )

    @Test
    fun screenshotTrackerIgnoresHistoryCapturesWithin5sAndDeduplicates() {
        val tracker = RecentScreenshotCaptureTracker(freshWindowMs = 5_000L)
        val t0 = 1_767_000_000_000L

        val existing = listOf(makeShot(10L, "Screenshot_existing.png", t0 - 1_000L))
        assertNull(tracker.detectNewScreenshot(existing, nowMs = t0))
        assertTrue(tracker.isSeeded())

        val regularPhoto = makeShot(11L, "IMG_normal.jpg", t0 + 1_000L, isScreenshot = false)
        assertNull(tracker.detectNewScreenshot(existing + regularPhoto, nowMs = t0 + 1_200L))

        val pendingShot = makeShot(12L, ".pending-123-Screenshot.png", t0 + 2_000L)
        val emptyShot = makeShot(13L, "Screenshot_empty.png", t0 + 2_000L, sizeBytes = 0L)
        assertNull(tracker.detectNewScreenshot(existing + pendingShot + emptyShot, nowMs = t0 + 2_200L))

        val freshShot = makeShot(14L, "Screenshot_20261230_120000.png", t0 + 3_000L)
        val firstCapture = tracker.detectNewScreenshot(existing + freshShot, nowMs = t0 + 4_500L)
        assertNotNull(firstCapture)
        assertEquals(14L, firstCapture!!.id)

        assertNull(tracker.detectNewScreenshot(existing + freshShot, nowMs = t0 + 4_800L))

        val duplicateRow = makeShot(15L, "Screenshot_20261230_120000.png", t0 + 3_500L)
        assertNull(tracker.detectNewScreenshot(existing + freshShot + duplicateRow, nowMs = t0 + 4_900L))

        val oldSyncShot = makeShot(16L, "Screenshot_old_backup.png", t0 - 60_000L)
        assertNull(tracker.detectNewScreenshot(existing + freshShot + oldSyncShot, nowMs = t0 + 6_000L))

        tracker.markUserTriggered(nowMs = t0 + 20_000L)
        val triggeredShot = makeShot(17L, "Screenshot_triggered.png", t0 + 20_600L)
        val secondCapture = tracker.detectNewScreenshot(existing + freshShot + triggeredShot, nowMs = t0 + 26_200L)
        assertNotNull(secondCapture)
        assertEquals(17L, secondCapture!!.id)
    }

    // endregion

    // region 3. QuickShot Countdown State Machine

    @Test
    fun countdownControllerRuns2To1SequenceAndSupportsCancelAndReentryGuard() = runTest {
        val controller = QuickShotCountdownController(
            scope = this,
            tickIntervalMs = 1_000L,
            immediateDelayMs = 100L
        )
        val ticks = mutableListOf<Int>()
        var capturingCount = 0
        var fireCount = 0

        val started = controller.start(
            delaySeconds = 2,
            onTick = { ticks.add(it) },
            onCapturing = { capturingCount++ },
            onFire = { fireCount++ }
        )
        assertTrue(started)
        assertFalse(
            controller.start(
                delaySeconds = 2,
                onTick = {},
                onCapturing = {},
                onFire = {}
            )
        )

        advanceTimeBy(1_050L)
        assertEquals(listOf(2, 1), ticks)
        assertEquals(0, fireCount)

        advanceTimeBy(1_050L)
        advanceUntilIdle()
        assertEquals(listOf(2, 1), ticks)
        assertEquals(1, capturingCount)
        assertEquals(1, fireCount)
        assertFalse(controller.isActive)

        var cancelledFired = false
        var fireAfterCancel = false
        assertTrue(
            controller.start(
                delaySeconds = 2,
                onTick = {},
                onCapturing = {},
                onFire = { fireAfterCancel = true },
                onCancelled = { cancelledFired = true }
            )
        )
        advanceTimeBy(500L)
        assertTrue(controller.cancel())
        advanceUntilIdle()
        assertTrue(cancelledFired)
        assertFalse(fireAfterCancel)
    }

    // endregion

    // region 4. CropRegion Normalization, Clamping & Bitmap Crop Export

    @Test
    fun cropRegionNormalizesClampsEnforcesMinSpanAndConvertsToPixelRect() {
        val raw = CropRegion(left = 1.4f, top = -0.3f, right = -0.2f, bottom = 1.5f).clamped()
        assertEquals(0f, raw.left, 0.001f)
        assertEquals(0f, raw.top, 0.001f)
        assertEquals(1f, raw.right, 0.001f)
        assertEquals(1f, raw.bottom, 0.001f)
        assertTrue(raw.isFullFrame())

        val tiny = CropRegion(0.50f, 0.50f, 0.51f, 0.51f).clamped()
        assertTrue(tiny.widthFraction >= CropRegion.MIN_SPAN - 0.001f)
        assertTrue(tiny.heightFraction >= CropRegion.MIN_SPAN - 0.001f)

        val box = CropRegion(0.2f, 0.2f, 0.7f, 0.6f)
        val shiftedRight = box.translate(dx = 0.8f, dy = -0.5f)
        assertEquals(0.5f, shiftedRight.left, 0.001f)
        assertEquals(1.0f, shiftedRight.right, 0.001f)
        assertEquals(0.0f, shiftedRight.top, 0.001f)
        assertEquals(0.4f, shiftedRight.bottom, 0.001f)

        val resized = box.resizeHandle(CropHandle.TOP_LEFT, dx = 0.9f, dy = 0.9f)
        assertTrue(resized.right - resized.left >= CropRegion.MIN_SPAN - 0.001f)
        assertTrue(resized.bottom - resized.top >= CropRegion.MIN_SPAN - 0.001f)

        val rect = CropRegion(0.25f, 0.25f, 0.75f, 0.75f).toPixelRect(2560, 1440)
        assertEquals(640, rect.left)
        assertEquals(360, rect.top)
        assertEquals(1920, rect.right)
        assertEquals(1080, rect.bottom)
        assertEquals(1280, rect.width())
        assertEquals(720, rect.height())

        assertEquals(CropHandle.TOP_LEFT, CropRegion.hitTestHandle(box, 0.21f, 0.21f))
        assertEquals(CropHandle.BOTTOM_RIGHT, CropRegion.hitTestHandle(box, 0.69f, 0.59f))
        assertEquals(CropHandle.MOVE, CropRegion.hitTestHandle(box, 0.45f, 0.40f))
    }

    @Test
    fun screenshotCropperProducesValidCroppedFileProviderJpeg() = runTest {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val sourceBmp = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(32, 118, 255))
        }
        val item = MediaItem(
            id = 88L,
            contentUri = Uri.parse("content://preview/88"),
            displayName = "Screenshot_TestCrop.png",
            mimeType = "image/png",
            dateTakenMs = 1_767_000_000_000L,
            dateModifiedSec = 1_767_000_000L,
            sizeBytes = 120_000L,
            width = 400,
            height = 200,
            mediaType = MediaType.PHOTO,
            isScreenshot = true,
            previewBitmap = sourceBmp
        )

        val cropper = ScreenshotCropper(context)
        val exported = cropper.cropToCacheJpeg(
            item = item,
            region = CropRegion(0.10f, 0.20f, 0.60f, 0.70f)
        )
        assertTrue(exported.file.exists())
        assertTrue(exported.sizeBytes > 0L)
        assertEquals("image/jpeg", exported.mimeType)
        assertTrue(exported.fileProviderUri.toString().startsWith("content://com.yky.pico.gallery.fileprovider/"))

        val decoded = BitmapFactory.decodeFile(exported.file.absolutePath)
        assertNotNull(decoded)
        assertEquals(200, decoded.width)
        assertEquals(100, decoded.height)
        decoded.recycle()
        exported.file.delete()
    }

    // endregion

    // region 5. MacClipboardPusher /health & /trigger-screenshot Loopback

    @Test
    fun macClipboardPusherParsesHealthAdbFlagsAndTriggersScreenshotOverLoopback() = runTest {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val server = ServerSocket(0)
        val port = server.localPort
        val worker = Thread {
            repeat(2) {
                try {
                    server.accept().use { client ->
                        val reader = BufferedReader(InputStreamReader(client.getInputStream()))
                        val reqLine = reader.readLine().orEmpty()
                        var contentLen = 0
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            if (line.lowercase().startsWith("content-length:")) {
                                contentLen = line.substringAfter(':').trim().toInt()
                            }
                        }
                        if (contentLen > 0) {
                            val buf = CharArray(contentLen)
                            reader.read(buf, 0, contentLen)
                        }
                        val body = if (reqLine.startsWith("GET /health")) {
                            """{"ok":true,"adb_ready":true,"adb_screenshot_supported":true,"adb_device_count":1,"platform":"Darwin","screenshot_mode":"auto"}"""
                        } else {
                            """{"ok":true,"engine":"mac_adb","method":"app_function","latency_ms":42,"message":"已触发原生截屏"}"""
                        }
                        val raw = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.toByteArray(StandardCharsets.UTF_8).size}\r\nConnection: close\r\n\r\n$body"
                        client.getOutputStream().write(raw.toByteArray(StandardCharsets.UTF_8))
                        client.getOutputStream().flush()
                    }
                } catch (_: Throwable) {
                }
            }
        }.apply { isDaemon = true; start() }

        try {
            val pusher = MacClipboardPusher(context)
            val endpoint = "http://127.0.0.1:$port"

            val health = pusher.checkHealth(endpoint)
            assertTrue(health.reachable)
            assertTrue(health.adbReady)
            assertTrue(health.adbScreenshotSupported)
            assertEquals(1, health.adbDeviceCount)
            assertEquals("Darwin", health.platform)

            val trig = pusher.triggerMacScreenshot(endpoint, mode = "auto")
            assertTrue(trig.success)
            assertEquals("app_function", trig.method)
            assertEquals(42L, trig.latencyMs)
            worker.join(3000)
        } finally {
            server.close()
        }
    }

    // region 6. Auto-Copy to Mac Default-ON & Legacy Upgrade Persistence (v1.2.1)

    @Test
    fun autoPushToMacDefaultsToTrueUpgradesLegacyAndPersistsExplicitDisable() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // 1. Data model default is true
        assertTrue(QuickShotStatusState().autoPushToMac)

        // 2. Fresh empty SharedPreferences -> default true
        val prefs = context.getSharedPreferences("test_auto_push_prefs_v121", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        assertTrue(QuickShotCoordinator.resolveInitialAutoPushToMac(prefs))

        // 3. Upgrade from v1.2.0 where legacy key was false (user had not set v2 preference) -> default true
        prefs.edit()
            .clear()
            .putBoolean(QuickShotCoordinator.KEY_AUTO_PUSH_MAC_LEGACY, false)
            .commit()
        assertTrue(QuickShotCoordinator.resolveInitialAutoPushToMac(prefs))

        // 4. User explicitly disables -> persisted false across restarts
        prefs.edit()
            .putBoolean(QuickShotCoordinator.KEY_AUTO_PUSH_MAC_V2, false)
            .putBoolean(QuickShotCoordinator.KEY_AUTO_PUSH_USER_EXPLICIT, true)
            .commit()
        assertFalse(QuickShotCoordinator.resolveInitialAutoPushToMac(prefs))

        // 5. Coordinator toggle & explicit setter persist cleanly
        val coordinator = QuickShotCoordinator.getInstance(context)
        coordinator.setAutoPushToMac(true)
        assertTrue(coordinator.statusState.value.autoPushToMac)
        coordinator.toggleAutoPushToMac()
        assertFalse(coordinator.statusState.value.autoPushToMac)
        val prodPrefs = context.getSharedPreferences(QuickShotCoordinator.PREFS_NAME, Context.MODE_PRIVATE)
        assertFalse(QuickShotCoordinator.resolveInitialAutoPushToMac(prodPrefs))
        assertTrue(prodPrefs.getBoolean(QuickShotCoordinator.KEY_AUTO_PUSH_USER_EXPLICIT, false))

        // Restore default true after test
        coordinator.setAutoPushToMac(true)
        assertTrue(QuickShotCoordinator.resolveInitialAutoPushToMac(prodPrefs))
    }

    // endregion
}

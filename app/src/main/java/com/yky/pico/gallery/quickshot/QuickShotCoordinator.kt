package com.yky.pico.gallery.quickshot

import android.content.Context
import android.content.SharedPreferences
import com.yky.pico.gallery.export.MediaCompatibilityExporter
import com.yky.pico.gallery.export.ShareMode
import com.yky.pico.gallery.export.VideoExportPreset
import com.yky.pico.gallery.media.MediaItem
import com.yky.pico.gallery.media.MediaRepository
import com.yky.pico.gallery.transfer.MacClipboardPusher
import com.yky.pico.gallery.transfer.TransferableFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed class QuickShotEvent {
    data class ShowBanner(val message: String) : QuickShotEvent()
    data class MediaLibraryUpdated(val items: List<MediaItem>) : QuickShotEvent()
}

/**
 * Process-scoped coordinator shared by both the main Gallery window (`LaunchActivity`)
 * and the independent second spatial window (`QuickShotCapsuleActivity`).
 *
 * Owns:
 * - Mac companion native screenshot trigger (`QuickScreenshotEngine`)
 * - Countdown state machine (`QuickShotCountdownController`)
 * - 5-second debounced & deduplicated MediaStore screenshot capture (`RecentScreenshotCaptureTracker`)
 * - Post-capture routing: silent push to Mac clipboard OR preparing the compact Quick Share + Crop sheet
 */
class QuickShotCoordinator private constructor(private val appContext: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val repository = MediaRepository(appContext)
    private val exporter = MediaCompatibilityExporter(appContext)
    val macPusher = MacClipboardPusher(appContext)
    val cropper = ScreenshotCropper(appContext)
    private val engine = QuickScreenshotEngine(macPusher)
    private val countdownController = QuickShotCountdownController(scope)
    private val captureTracker = RecentScreenshotCaptureTracker()

    private val _statusState = MutableStateFlow(loadInitialStatus())
    val statusState: StateFlow<QuickShotStatusState> = _statusState.asStateFlow()

    private val _instantShareState = MutableStateFlow<QuickShotInstantShareState?>(null)
    val instantShareState: StateFlow<QuickShotInstantShareState?> = _instantShareState.asStateFlow()

    private val _events = MutableSharedFlow<QuickShotEvent>(extraBufferCapacity = 12)
    val events: SharedFlow<QuickShotEvent> = _events.asSharedFlow()

    private var observerJob: Job? = null
    private var postTriggerPollJob: Job? = null
    private var resetStatusJob: Job? = null
    private var debounceScanJob: Job? = null
    private var triggeredFromCapsuleWindow: Boolean = false

    private fun loadInitialStatus(): QuickShotStatusState {
        val autoPush = resolveInitialAutoPushToMac(prefs)
        val capsulePinned = prefs.getBoolean(KEY_CAPSULE_PINNED, false)
        return QuickShotStatusState(
            autoPushToMac = autoPush,
            capsulePinnedEnabled = capsulePinned
        )
    }

    fun setAutoPushToMac(enabled: Boolean) {
        prefs.edit()
            .putBoolean(KEY_AUTO_PUSH_MAC_V2, enabled)
            .putBoolean(KEY_AUTO_PUSH_USER_EXPLICIT, true)
            .apply()
        _statusState.update { it.copy(autoPushToMac = enabled) }
    }

    fun isCapsulePinnedEnabled(): Boolean = prefs.getBoolean(KEY_CAPSULE_PINNED, false)

    fun setCapsulePinnedEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CAPSULE_PINNED, enabled).apply()
        _statusState.update { it.copy(capsulePinnedEnabled = enabled) }
    }

    fun ensureObservingMediaStore() {
        if (observerJob?.isActive == true) return
        scope.launch {
            if (!captureTracker.isSeeded()) {
                val initial = repository.loadAllMedia()
                captureTracker.seedInitialItems(initial)
            }
        }
        observerJob = scope.launch {
            repository.observeMediaStoreChanges().collect {
                debounceScanJob?.cancel()
                debounceScanJob = launch {
                    delay(280L)
                    val freshItems = repository.loadAllMedia()
                    _events.tryEmit(QuickShotEvent.MediaLibraryUpdated(freshItems))
                    onMediaItemsLoaded(freshItems)
                }
            }
        }
        refreshEnvironmentStatus()
    }

    fun refreshEnvironmentStatus() {
        scope.launch {
            val health = macPusher.checkHealth()
            _statusState.update {
                it.copy(
                    macReachable = health.reachable,
                    macAdbReady = health.adbReady && health.adbScreenshotSupported
                )
            }
        }
    }

    fun toggleAutoPushToMac() {
        val next = !_statusState.value.autoPushToMac
        setAutoPushToMac(next)
        _events.tryEmit(
            QuickShotEvent.ShowBanner(
                if (next) {
                    "已开启自动同步 Mac：截屏存相册后自动复制到 Mac 剪贴板"
                } else {
                    "已关闭自动同步 Mac：截屏存相册后弹出「刚截的图」裁剪与分享"
                }
            )
        )
    }

    fun setInWindowCapsuleVisible(visible: Boolean) {
        _statusState.update { it.copy(isInWindowCapsuleVisible = visible) }
    }

    fun triggerImmediateShot(fromCapsuleWindow: Boolean = false) {
        if (countdownController.isActive) {
            cancelCountdown()
            return
        }
        triggeredFromCapsuleWindow = fromCapsuleWindow
        startCaptureFlow(delaySeconds = 0)
    }

    fun triggerDelayedShot(delaySeconds: Int = 2, fromCapsuleWindow: Boolean = false) {
        if (countdownController.isActive) {
            cancelCountdown()
            return
        }
        triggeredFromCapsuleWindow = fromCapsuleWindow
        startCaptureFlow(delaySeconds = delaySeconds)
    }

    fun cancelCountdown() {
        if (countdownController.cancel()) {
            _statusState.update {
                it.copy(
                    phase = QuickShotPhase.IDLE,
                    countdownSeconds = 0,
                    statusText = "已取消延时截屏",
                    lastFeedbackIsSuccess = false
                )
            }
            scheduleResetToIdle(1600L)
        }
    }

    private fun startCaptureFlow(delaySeconds: Int) {
        resetStatusJob?.cancel()
        countdownController.start(
            delaySeconds = delaySeconds,
            onTick = { remaining ->
                _statusState.update {
                    it.copy(
                        phase = QuickShotPhase.COUNTDOWN,
                        countdownSeconds = remaining,
                        statusText = "${remaining}s 后截屏...",
                        lastFeedbackIsSuccess = false
                    )
                }
            },
            onCapturing = {
                captureTracker.markUserTriggered(System.currentTimeMillis())
                _statusState.update {
                    it.copy(
                        phase = QuickShotPhase.CAPTURING,
                        countdownSeconds = 0,
                        statusText = "正在触发原生截屏...",
                        lastFeedbackIsSuccess = false
                    )
                }
            },
            onFire = {
                if (!captureTracker.isSeeded()) {
                    captureTracker.seedInitialItems(repository.loadAllMedia())
                }
                captureTracker.markUserTriggered(System.currentTimeMillis())
                val outcome = engine.triggerScreenshot(macPusher.getEndpointUrl())
                handleTriggerOutcome(outcome)
            },
            onCancelled = {
                _statusState.update {
                    it.copy(
                        phase = QuickShotPhase.IDLE,
                        countdownSeconds = 0,
                        statusText = "就绪"
                    )
                }
            }
        )
    }

    private fun handleTriggerOutcome(outcome: QuickShotTriggerOutcome) {
        when (outcome) {
            is QuickShotTriggerOutcome.Triggered -> {
                _statusState.update {
                    it.copy(
                        phase = QuickShotPhase.CAPTURING,
                        activeEngine = outcome.engine,
                        macReachable = true,
                        macAdbReady = true,
                        statusText = "原生截屏中..."
                    )
                }
                startPostTriggerMediaPoll()
            }

            is QuickShotTriggerOutcome.MacBridgeUnavailable -> {
                _statusState.update {
                    it.copy(
                        phase = QuickShotPhase.ERROR,
                        countdownSeconds = 0,
                        macReachable = outcome.macReachable,
                        macAdbReady = outcome.macAdbReady,
                        statusText = outcome.reason,
                        lastFeedbackIsSuccess = false
                    )
                }
                _events.tryEmit(QuickShotEvent.ShowBanner(outcome.reason))
                scheduleResetToIdle(1600L)
            }

            is QuickShotTriggerOutcome.Failed -> {
                _statusState.update {
                    it.copy(
                        phase = QuickShotPhase.ERROR,
                        countdownSeconds = 0,
                        statusText = outcome.reason,
                        lastFeedbackIsSuccess = false
                    )
                }
                _events.tryEmit(QuickShotEvent.ShowBanner(outcome.reason))
                scheduleResetToIdle(1600L)
            }
        }
    }

    private fun startPostTriggerMediaPoll() {
        postTriggerPollJob?.cancel()
        postTriggerPollJob = scope.launch {
            val pollDelays = listOf(350L, 550L, 800L, 1000L, 1200L, 1500L)
            for (waitMs in pollDelays) {
                delay(waitMs)
                val items = repository.loadAllMedia()
                _events.tryEmit(QuickShotEvent.MediaLibraryUpdated(items))
                if (onMediaItemsLoaded(items)) {
                    return@launch
                }
            }
            if (_statusState.value.phase == QuickShotPhase.CAPTURING) {
                _statusState.update {
                    it.copy(
                        phase = QuickShotPhase.ERROR,
                        statusText = "未检测到新截图保存",
                        lastFeedbackIsSuccess = false
                    )
                }
                _events.tryEmit(
                    QuickShotEvent.ShowBanner(QuickScreenshotEngine.FRIENDLY_OFFLINE_HINT)
                )
                scheduleResetToIdle(1600L)
            }
        }
    }

    /**
     * Feeds refreshed MediaStore items into the 5-second debounced & deduplicated capture tracker.
     * Returns `true` when a brand-new screenshot was captured and routed.
     */
    fun onMediaItemsLoaded(items: List<MediaItem>, nowMs: Long = System.currentTimeMillis()): Boolean {
        val captured = captureTracker.detectNewScreenshot(items, nowMs) ?: return false
        postTriggerPollJob?.cancel()
        handleCapturedScreenshot(captured)
        return true
    }

    private fun handleCapturedScreenshot(screenshot: MediaItem) {
        val autoPush = _statusState.value.autoPushToMac
        if (!autoPush) {
            openInstantShareFor(screenshot, statusMessage = "截图已保存到相册，可裁剪或分享")
            return
        }

        scope.launch {
            _statusState.update {
                it.copy(
                    phase = QuickShotPhase.PUSHING_TO_MAC,
                    statusText = "已存相册 · 正在复制到 Mac 剪贴板..."
                )
            }
            val health = macPusher.checkHealth()
            _statusState.update {
                it.copy(
                    macReachable = health.reachable,
                    macAdbReady = health.adbReady && health.adbScreenshotSupported
                )
            }
            if (!health.reachable) {
                openInstantShareFor(
                    screenshot = screenshot,
                    statusMessage = "截图已存相册（Mac 未连，可裁剪或扫码分享）"
                )
                return@launch
            }

            try {
                val exported = exporter.prepareForShare(
                    items = listOf(screenshot),
                    mode = ShareMode.ORIGINAL,
                    videoPreset = VideoExportPreset.WECHAT_25MB,
                    onProgress = {}
                )
                val files = exported.map {
                    TransferableFile.fromFile(it.file, it.mimeType, it.displayName)
                }
                val pushRes = macPusher.pushFiles(files)
                if (pushRes.isSuccess) {
                    _statusState.update {
                        it.copy(
                            phase = QuickShotPhase.SUCCESS,
                            statusText = "已存相册 · 已复制到 Mac",
                            lastFeedbackIsSuccess = true
                        )
                    }
                    _events.tryEmit(QuickShotEvent.ShowBanner("✓ 截图已存相册，并复制到 Mac 剪贴板（直接 Cmd+V）"))
                    scheduleResetToIdle(1200L)
                } else {
                    openInstantShareFor(
                        screenshot = screenshot,
                        statusMessage = "截图已存相册（同步 Mac 失败，已弹出裁剪分享）"
                    )
                }
            } catch (_: Throwable) {
                openInstantShareFor(
                    screenshot = screenshot,
                    statusMessage = "截图已存相册（同步 Mac 异常，已弹出裁剪分享）"
                )
            }
        }
    }

    private fun openInstantShareFor(screenshot: MediaItem, statusMessage: String) {
        _statusState.update {
            it.copy(
                phase = QuickShotPhase.SUCCESS,
                statusText = "已存相册 · 可裁剪分享",
                lastFeedbackIsSuccess = true
            )
        }
        _instantShareState.value = QuickShotInstantShareState(
            screenshot = screenshot,
            cropRegion = CropRegion.FULL,
            capturedAgoLabel = "刚刚捕获 · 5s 内自动识别"
        )
        _events.tryEmit(QuickShotEvent.ShowBanner(statusMessage))
        if (triggeredFromCapsuleWindow) {
            SpatialWindowController.bringMainGalleryToFrontIfAlive(appContext)
        }
        scheduleResetToIdle(1200L)
    }

    fun updateInstantCropRegion(region: CropRegion) {
        _instantShareState.update { current ->
            current?.copy(cropRegion = region.clamped())
        }
    }

    fun resetInstantCropRegion() {
        _instantShareState.update { current ->
            current?.copy(cropRegion = CropRegion.FULL)
        }
    }

    fun updateInstantShareState(transform: (QuickShotInstantShareState?) -> QuickShotInstantShareState?) {
        _instantShareState.update(transform)
    }

    fun dismissInstantShare() {
        _instantShareState.value = null
    }

    private fun scheduleResetToIdle(delayMs: Long) {
        resetStatusJob?.cancel()
        resetStatusJob = scope.launch {
            delay(delayMs)
            _statusState.update { current ->
                if (current.phase == QuickShotPhase.SUCCESS || current.phase == QuickShotPhase.ERROR) {
                    current.copy(
                        phase = QuickShotPhase.IDLE,
                        countdownSeconds = 0,
                        statusText = "就绪",
                        lastFeedbackIsSuccess = false
                    )
                } else {
                    current
                }
            }
        }
    }

    companion object {
        internal const val PREFS_NAME = "pico_gallery_quickshot_prefs"
        internal const val KEY_AUTO_PUSH_MAC_LEGACY = "auto_push_to_mac"
        internal const val KEY_AUTO_PUSH_MAC_V2 = "auto_copy_to_mac_v2"
        internal const val KEY_AUTO_PUSH_USER_EXPLICIT = "auto_copy_to_mac_user_explicit"
        private const val KEY_CAPSULE_PINNED = "capsule_pinned_enabled"

        /**
         * Upgrade-safe default resolver for `autoPushToMac` (v1.2.1):
         * - Fresh installs and upgrades from v1.2.0 (where `auto_copy_to_mac_v2` was not explicitly
         *   set) default to `true` (auto-copy to Mac clipboard ON).
         * - Once the user explicitly toggles the switch in Settings (or Instant Share),
         *   `auto_copy_to_mac_v2` persists their explicit choice (`true` or `false`).
         */
        internal fun resolveInitialAutoPushToMac(prefs: SharedPreferences): Boolean {
            return if (prefs.contains(KEY_AUTO_PUSH_MAC_V2)) {
                prefs.getBoolean(KEY_AUTO_PUSH_MAC_V2, true)
            } else {
                true
            }
        }

        @Volatile
        private var instance: QuickShotCoordinator? = null

        fun getInstance(context: Context): QuickShotCoordinator {
            return instance ?: synchronized(this) {
                instance ?: QuickShotCoordinator(context.applicationContext).also { instance = it }
            }
        }
    }
}

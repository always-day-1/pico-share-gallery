package com.yky.pico.gallery.quickshot

import com.yky.pico.gallery.transfer.MacBridgeClient

/**
 * Privacy-first, zero-accessibility screenshot trigger engine for Vibe Lab compliance.
 *
 * - When the local Mac companion bridge (`adb reverse tcp:18765 tcp:18765`) is reachable and ready,
 *   triggers PICO OS native `execute-app-function` full-FOV screenshot with zero dialogs.
 * - When offline or Mac bridge is unreachable, gracefully returns [QuickShotTriggerOutcome.MacBridgeUnavailable]
 *   with a friendly guidance hint (never crashes, never requires Accessibility permissions).
 */
class QuickScreenshotEngine(
    private val macClient: MacBridgeClient
) {

    suspend fun triggerScreenshot(
        endpointUrl: String = macClient.getEndpointUrl()
    ): QuickShotTriggerOutcome {
        val health = macClient.checkHealth(endpointUrl)
        if (health.reachable && health.adbReady && health.adbScreenshotSupported) {
            val macResult = macClient.triggerMacScreenshot(endpointUrl = endpointUrl, mode = "auto")
            if (macResult.success) {
                return QuickShotTriggerOutcome.Triggered(
                    engine = QuickShotCaptureEngine.MAC_ADB,
                    detail = macResult.message.ifBlank { "Mac 原生截屏已触发" },
                    latencyMs = macResult.latencyMs
                )
            }
            return QuickShotTriggerOutcome.Failed(
                macResult.message.ifBlank { FRIENDLY_OFFLINE_HINT }
            )
        }

        return QuickShotTriggerOutcome.MacBridgeUnavailable(
            macReachable = health.reachable,
            macAdbReady = health.adbReady,
            reason = FRIENDLY_OFFLINE_HINT
        )
    }

    companion object {
        const val FRIENDLY_OFFLINE_HINT =
            "连接 Mac 即可一键极速截屏，或使用头显系统快捷键截屏并自动收录"
    }
}

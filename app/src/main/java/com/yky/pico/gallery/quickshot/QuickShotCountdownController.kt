package com.yky.pico.gallery.quickshot

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Deterministic countdown state machine supporting:
 * - Immediate shot (`delaySeconds = 0`, optional short pre-capture settle delay)
 * - 2-second delayed shot (`2 -> 1 -> fire`) so user can look back at target window
 * - Cancellation during countdown & re-entry guard while active
 */
class QuickShotCountdownController(
    private val scope: CoroutineScope,
    private val tickIntervalMs: Long = 1_000L,
    private val immediateDelayMs: Long = 220L
) {
    private var activeJob: Job? = null

    val isActive: Boolean
        get() = activeJob?.isActive == true

    fun start(
        delaySeconds: Int,
        onTick: (secondsRemaining: Int) -> Unit,
        onCapturing: () -> Unit,
        onFire: suspend () -> Unit,
        onCancelled: () -> Unit = {}
    ): Boolean {
        if (isActive) return false
        val safeSeconds = delaySeconds.coerceAtLeast(0)
        activeJob = scope.launch {
            try {
                if (safeSeconds > 0) {
                    for (remaining in safeSeconds downTo 1) {
                        onTick(remaining)
                        delay(tickIntervalMs)
                    }
                } else if (immediateDelayMs > 0L) {
                    delay(immediateDelayMs)
                }
                onCapturing()
                onFire()
            } catch (ce: CancellationException) {
                onCancelled()
                throw ce
            } finally {
                activeJob = null
            }
        }
        return true
    }

    fun cancel(): Boolean {
        val job = activeJob ?: return false
        if (!job.isActive) {
            activeJob = null
            return false
        }
        job.cancel()
        activeJob = null
        return true
    }
}

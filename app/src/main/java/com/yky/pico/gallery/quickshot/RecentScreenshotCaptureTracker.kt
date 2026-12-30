package com.yky.pico.gallery.quickshot

import com.yky.pico.gallery.media.MediaItem
import java.util.Locale

/**
 * 5-second debounced & deduplicated fresh-screenshot capture tracker.
 *
 * Guarantees:
 * 1. Historical screenshots present during initial gallery load are seeded as known and never pop up.
 * 2. Rapid duplicate MediaStore ContentObserver callbacks for the same screenshot ID (or near-identical
 *    timestamp within the debounce window) are deduplicated so the quick-share / auto-push fires once.
 * 3. Distinguishes recent screenshots captured within [freshWindowMs] (5s) or inside an active
 *    user-initiated capture window from ordinary background MediaStore rescans.
 * 4. Skips Android pending/incomplete files (`.pending-*` or zero byte size).
 */
class RecentScreenshotCaptureTracker(
    private val freshWindowMs: Long = DEFAULT_FRESH_WINDOW_MS,
    private val userTriggerGraceMs: Long = DEFAULT_USER_TRIGGER_GRACE_MS,
    private val duplicateTimestampDebounceMs: Long = DEFAULT_DUPLICATE_DEBOUNCE_MS
) {
    private var seeded = false
    private val knownMediaIds = HashSet<Long>()
    private val handledMediaIds = HashSet<Long>()
    private var lastUserTriggerAtMs: Long? = null
    private var lastCapturedItemTimestampMs: Long = 0L
    private var lastCapturedDisplayName: String = ""

    @Synchronized
    fun isSeeded(): Boolean = seeded

    @Synchronized
    fun seedInitialItems(items: List<MediaItem>) {
        items.forEach { knownMediaIds.add(it.id) }
        seeded = true
    }

    @Synchronized
    fun markUserTriggered(nowMs: Long) {
        lastUserTriggerAtMs = nowMs
    }

    @Synchronized
    fun detectNewScreenshot(
        items: List<MediaItem>,
        nowMs: Long
    ): MediaItem? {
        if (!seeded) {
            seedInitialItems(items)
            return null
        }

        val triggerTs = lastUserTriggerAtMs
        val hasRecentUserTrigger = triggerTs != null && (nowMs - triggerTs) in 0L..userTriggerGraceMs

        val candidates = items
            .asSequence()
            .filter { it.isScreenshot && it.isPhoto }
            .filter { it.sizeBytes > 0L }
            .filter { !it.displayName.lowercase(Locale.US).startsWith(".pending-") }
            .filter { it.id !in knownMediaIds && it.id !in handledMediaIds }
            .sortedByDescending { effectiveTimestampMs(it) }
            .toList()

        // Mark all currently visible non-candidate items as known so subsequent scans stay clean
        items.forEach { item ->
            if (!item.isScreenshot || item.id in handledMediaIds) {
                knownMediaIds.add(item.id)
            }
        }

        val chosen = candidates.firstOrNull { item ->
            val itemTs = effectiveTimestampMs(item)
            val ageMs = nowMs - itemTs
            val withinFreshWindow = ageMs in -CLOCK_SKEW_TOLERANCE_MS..freshWindowMs
            val capturedAfterUserTrigger = hasRecentUserTrigger &&
                itemTs >= triggerTs!! - CLOCK_SKEW_TOLERANCE_MS &&
                ageMs <= userTriggerGraceMs
            withinFreshWindow || capturedAfterUserTrigger
        }

        // Any older unseen screenshot (e.g. from bulk sync/restore) is silently absorbed as history
        candidates.forEach { item ->
            if (item.id != chosen?.id) {
                knownMediaIds.add(item.id)
            }
        }

        if (chosen == null) return null

        val chosenTs = effectiveTimestampMs(chosen)
        knownMediaIds.add(chosen.id)
        handledMediaIds.add(chosen.id)

        // Timestamp + filename debounce guard against duplicated MediaStore rows for the same shot
        val isDuplicateBurst = lastCapturedItemTimestampMs > 0L &&
            kotlin.math.abs(chosenTs - lastCapturedItemTimestampMs) <= duplicateTimestampDebounceMs &&
            chosen.displayName == lastCapturedDisplayName
        if (isDuplicateBurst) {
            return null
        }

        lastCapturedItemTimestampMs = chosenTs
        lastCapturedDisplayName = chosen.displayName
        lastUserTriggerAtMs = null
        return chosen
    }

    private fun effectiveTimestampMs(item: MediaItem): Long {
        val modifiedMs = if (item.dateModifiedSec > 0L) item.dateModifiedSec * 1000L else 0L
        return maxOf(item.dateTakenMs, modifiedMs)
    }

    companion object {
        const val DEFAULT_FRESH_WINDOW_MS: Long = 5_000L
        const val DEFAULT_USER_TRIGGER_GRACE_MS: Long = 10_000L
        const val DEFAULT_DUPLICATE_DEBOUNCE_MS: Long = 1_500L
        private const val CLOCK_SKEW_TOLERANCE_MS: Long = 3_000L
    }
}

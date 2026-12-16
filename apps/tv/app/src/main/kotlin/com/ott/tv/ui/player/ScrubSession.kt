package com.ott.tv.ui.player

/** A held Left/Right key repeats faster than anyone can read a time bubble; one step per 150 ms. */
const val SCRUB_REPEAT_INTERVAL_MS = 150L

/** How long after the last scrub key the video actually jumps to the chosen time. */
const val SCRUB_COMMIT_DELAY_MS = 700L

/** How far one scrub step moves, by how long the key has been held: 10 s, then 30 s, 1 min, 2 min. */
fun scrubStepMs(heldMs: Long): Long = when {
    heldMs < 1_500 -> 10_000L
    heldMs < 3_000 -> 30_000L
    heldMs < 5_000 -> 60_000L
    else -> 120_000L
}

/**
 * A pending scrub: where the viewer has moved the marker to, not where the video is. The video
 * only jumps when the scrub is committed, so playback carries on underneath while they choose.
 *
 * Feed every Left/Right key-down to [onPress]. A fresh press, or a press in the other direction,
 * starts a new hold at the smallest step; repeats in the same direction ramp up with the hold time.
 */
class ScrubSession(startMs: Long, durationMs: Long) {
    private val maxMs = durationMs.coerceAtLeast(0)

    var targetMs: Long = startMs.coerceIn(0, maxMs)
        private set

    private var holdDirection = 0
    private var holdStartMs = 0L
    private var lastAppliedMs = 0L

    /** [direction] is -1 (back) or +1 (forward). Returns whether [targetMs] changed. */
    fun onPress(direction: Int, isRepeat: Boolean, nowMs: Long): Boolean {
        val step = if (!isRepeat || direction != holdDirection) {
            holdDirection = direction
            holdStartMs = nowMs
            lastAppliedMs = nowMs
            scrubStepMs(0)
        } else {
            if (nowMs - lastAppliedMs < SCRUB_REPEAT_INTERVAL_MS) return false
            lastAppliedMs = nowMs
            scrubStepMs(nowMs - holdStartMs)
        }
        val moved = (targetMs + direction * step).coerceIn(0, maxMs)
        val changed = moved != targetMs
        targetMs = moved
        return changed
    }
}

package com.ott.tv.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrubSessionTest {

    @Test
    fun `scrubStepMs ramps at the agreed hold times`() {
        val expected = listOf(
            0L to 10_000L,
            1_499L to 10_000L,
            1_500L to 30_000L,
            2_999L to 30_000L,
            3_000L to 60_000L,
            4_999L to 60_000L,
            5_000L to 120_000L,
            60_000L to 120_000L,
        )
        expected.forEach { (heldMs, step) -> assertEquals("held $heldMs", step, scrubStepMs(heldMs)) }
    }

    @Test
    fun `first press forward moves ten seconds`() {
        val session = ScrubSession(startMs = 60_000, durationMs = 600_000)

        assertTrue(session.onPress(direction = 1, isRepeat = false, nowMs = 1_000))
        assertEquals(70_000L, session.targetMs)
    }

    @Test
    fun `first press back moves ten seconds back`() {
        val session = ScrubSession(startMs = 60_000, durationMs = 600_000)

        session.onPress(direction = -1, isRepeat = false, nowMs = 0)
        assertEquals(50_000L, session.targetMs)
    }

    @Test
    fun `back press clamps at zero`() {
        val session = ScrubSession(startMs = 4_000, durationMs = 600_000)

        session.onPress(direction = -1, isRepeat = false, nowMs = 0)
        assertEquals(0L, session.targetMs)
        assertFalse(session.onPress(direction = -1, isRepeat = false, nowMs = 500))
        assertEquals(0L, session.targetMs)
    }

    @Test
    fun `forward press clamps at duration`() {
        val session = ScrubSession(startMs = 595_000, durationMs = 600_000)

        session.onPress(direction = 1, isRepeat = false, nowMs = 0)
        assertEquals(600_000L, session.targetMs)
    }

    @Test
    fun `repeats closer than 150 ms are ignored`() {
        val session = ScrubSession(startMs = 0, durationMs = 600_000)

        session.onPress(direction = 1, isRepeat = false, nowMs = 0)
        assertEquals(10_000L, session.targetMs)
        assertFalse(session.onPress(direction = 1, isRepeat = true, nowMs = 100))
        assertEquals(10_000L, session.targetMs)
        assertTrue(session.onPress(direction = 1, isRepeat = true, nowMs = 150))
        assertEquals(20_000L, session.targetMs)
    }

    @Test
    fun `holding speeds up`() {
        val session = ScrubSession(startMs = 0, durationMs = 7_200_000)
        session.onPress(direction = 1, isRepeat = false, nowMs = 0)

        // Repeats arrive every 150 ms. The step grows at the first repeat at or past each
        // boundary: 1500 ms -> 30 s, 3000 ms -> 60 s, and 5100 ms (4950 is still under 5000) -> 2 min.
        val increments = mutableMapOf<Long, Long>()
        var t = 150L
        while (t <= 5_100L) {
            val before = session.targetMs
            session.onPress(direction = 1, isRepeat = true, nowMs = t)
            increments[t] = session.targetMs - before
            t += 150
        }

        assertEquals(10_000L, increments.getValue(1_350))
        assertEquals(30_000L, increments.getValue(1_500))
        assertEquals(30_000L, increments.getValue(2_850))
        assertEquals(60_000L, increments.getValue(3_000))
        assertEquals(60_000L, increments.getValue(4_950))
        assertEquals(120_000L, increments.getValue(5_100))
    }

    @Test
    fun `changing direction restarts the ramp`() {
        val session = ScrubSession(startMs = 3_600_000, durationMs = 7_200_000)
        session.onPress(direction = 1, isRepeat = false, nowMs = 0)
        var t = 150L
        while (t <= 5_100L) {
            session.onPress(direction = 1, isRepeat = true, nowMs = t)
            t += 150
        }

        val before = session.targetMs
        session.onPress(direction = -1, isRepeat = true, nowMs = 5_250)

        assertEquals(before - 10_000L, session.targetMs)
    }

    @Test
    fun `zero duration clamps to zero`() {
        val session = ScrubSession(startMs = 5_000, durationMs = 0)

        assertEquals(0L, session.targetMs)
        assertFalse(session.onPress(direction = 1, isRepeat = false, nowMs = 0))
        assertEquals(0L, session.targetMs)
    }
}

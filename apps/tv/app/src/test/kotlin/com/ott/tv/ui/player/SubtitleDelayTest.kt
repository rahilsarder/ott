package com.ott.tv.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class SubtitleDelayTest {
    @Test
    fun `steps add up and stop at ten seconds either way`() {
        assertEquals(500L, nudgeSubtitleDelay(0, SUBTITLE_STEP_MS))
        assertEquals(10_000L, nudgeSubtitleDelay(9_800, SUBTITLE_STEP_MS))
        assertEquals(-10_000L, nudgeSubtitleDelay(-10_000, -SUBTITLE_STEP_MS))
    }

    @Test
    fun `label carries the sign`() {
        assertEquals("0.0 s", subtitleDelayLabel(0))
        assertEquals("+1.5 s", subtitleDelayLabel(1_500))
        assertEquals("−0.5 s", subtitleDelayLabel(-500))
    }
}

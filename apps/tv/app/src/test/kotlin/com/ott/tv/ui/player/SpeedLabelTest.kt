package com.ott.tv.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeedLabelTest {

    @Test
    fun `listed speeds use their menu label`() {
        assertEquals(
            listOf("1x", "1.25x", "1.5x", "1.75x", "2x"),
            listOf(1f, 1.25f, 1.5f, 1.75f, 2f).map(::speedLabel),
        )
    }

    @Test
    fun `unlisted speeds drop trailing zeros`() {
        assertEquals("0.5x", speedLabel(0.5f))
        assertEquals("3x", speedLabel(3f))
    }

    @Test
    fun `labels never use a comma decimal`() {
        val saved = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.GERMANY)
            assertEquals("1.25x", speedLabel(1.25f))
            assertEquals("0.75x", speedLabel(0.75f))
        } finally {
            java.util.Locale.setDefault(saved)
        }
    }
}

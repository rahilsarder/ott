package com.ott.tv.ui.search

import org.junit.Assert.assertEquals
import org.junit.Test

class RecentSearchesTest {
    @Test
    fun `newest goes first and a repeat moves up instead of doubling`() {
        assertEquals(listOf("Love", "money"), addRecent(listOf("money", "love"), "Love "))
    }

    @Test
    fun `keeps five and ignores anything too short to search`() {
        assertEquals(listOf("ff", "aa", "bb", "cc", "dd"), addRecent(listOf("aa", "bb", "cc", "dd", "ee"), "ff"))
        assertEquals(listOf("aa"), addRecent(listOf("aa"), "b"))
    }
}

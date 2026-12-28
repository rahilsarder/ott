package com.ott.tv.ui.components

import com.ott.tv.data.model.TitleCard
import org.junit.Assert.assertEquals
import org.junit.Test

class TitleFactsTest {
    private fun title(type: String, duration: Int?, rating: String? = null) =
        TitleCard(id = "1", type = type, slug = "s", name = "n", year = 2026, durationSec = duration, rating = rating)

    @Test
    fun movieShowsHoursMinutesAndHyphenatedRating() {
        assertEquals("Movie  ·  2026  ·  1h 30m  ·  PG-13", titleFacts(title("MOVIE", 5400, "PG_13")))
    }

    @Test
    fun timeLeftReadsInMinutesThenHoursAndStopsNearTheEnd() {
        assertEquals("34 min left", timeLeft(positionSec = 1000, durationSec = 3040))
        assertEquals("1h 52m left", timeLeft(positionSec = 0, durationSec = 6720))
        assertEquals(null, timeLeft(positionSec = 3000, durationSec = 3040))
        assertEquals(null, timeLeft(positionSec = 10, durationSec = 0))
    }

    @Test
    fun seriesHidesDurationAndShortFilmsSkipHours() {
        assertEquals("Series  ·  2026", titleFacts(title("SERIES", 5400)))
        assertEquals("Movie  ·  2026  ·  45m", titleFacts(title("MOVIE", 2700)))
    }
}

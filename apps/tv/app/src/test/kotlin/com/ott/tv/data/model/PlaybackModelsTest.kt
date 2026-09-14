package com.ott.tv.data.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackModelsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `parses a movie playback session`() {
        val payload = """
            {
              "kind": "movie", "id": "t1", "manifestUrl": "https://cdn/playlist.m3u8?token=abc",
              "isLive": false, "expiresAt": 1789400000000, "startPositionSec": 300,
              "durationSec": 7200, "title": "Some Movie", "subtitle": null, "backdropUrl": null,
              "subtitles": [
                {"label": "English", "language": "en", "url": "https://cdn/en.vtt"}
              ],
              "nextEpisodeId": null, "creditsLeadSec": null
            }
        """.trimIndent()

        val session = json.decodeFromString<PlaybackSession>(payload)

        assertEquals("Some Movie", session.title)
        assertTrue(!session.isLive)
        assertEquals(300, session.startPositionSec)
        assertEquals("English", session.subtitles.first().label)
        assertNull(session.nextEpisodeId)
    }

    @Test
    fun `parses a series episode session with a next episode`() {
        val payload = """
            {
              "kind": "episode", "id": "e1", "manifestUrl": "https://cdn/playlist.m3u8?token=xyz",
              "isLive": false, "expiresAt": 1789400000000, "startPositionSec": 0,
              "durationSec": 1500, "title": "Some Series", "subtitle": "S1 E2 · Episode 2",
              "backdropUrl": null, "subtitles": [], "nextEpisodeId": "e2", "creditsLeadSec": 45
            }
        """.trimIndent()

        val session = json.decodeFromString<PlaybackSession>(payload)

        assertEquals("e2", session.nextEpisodeId)
        assertEquals(45, session.creditsLeadSec)
        assertEquals("S1 E2 · Episode 2", session.subtitle)
        assertTrue(session.subtitles.isEmpty())
    }
}

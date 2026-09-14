package com.ott.tv.data.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleDetailModelsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `parses a movie detail payload`() {
        val payload = """
            {
              "id": "t1", "type": "MOVIE", "slug": "some-movie", "name": "Some Movie",
              "year": 2024, "rating": "PG_13", "durationSec": 7200,
              "posterUrl": "https://img/p.jpg", "backdropUrl": "https://img/b.jpg",
              "logoUrl": null, "synopsis": "A synopsis.",
              "genres": [{"id": "g1", "slug": "drama", "name": "Drama"}],
              "isPublished": true, "trailerYoutubeId": "abc123", "streamPath": "/movies/t1",
              "seasons": [], "inWatchlist": true,
              "resume": {"kind": "movie", "id": "t1", "positionSec": 300, "label": "Resume"},
              "cast": [{"personId": "p1", "tmdbId": 1, "name": "Actor One", "role": "Hero", "profileUrl": null, "kind": "CAST"}],
              "crew": [{"personId": "p2", "tmdbId": 2, "name": "Director One", "role": "Director", "profileUrl": null, "kind": "CREW"}]
            }
        """.trimIndent()

        val detail = json.decodeFromString<TitleDetail>(payload)

        assertEquals("Some Movie", detail.name)
        assertTrue(detail.seasons.isEmpty())
        assertTrue(detail.inWatchlist)
        assertEquals("movie", detail.resume?.kind)
        assertEquals(300, detail.resume?.positionSec)
        assertEquals("Actor One", detail.cast.first().name)
        assertEquals("Director One", detail.crew.first().name)
    }

    @Test
    fun `parses a series detail payload with seasons and episodes`() {
        val payload = """
            {
              "id": "t2", "type": "SERIES", "slug": "some-series", "name": "Some Series",
              "year": 2022, "rating": null, "durationSec": null,
              "posterUrl": null, "backdropUrl": null, "logoUrl": null,
              "synopsis": "", "genres": [],
              "isPublished": true, "trailerYoutubeId": null, "streamPath": null,
              "seasons": [
                {
                  "id": "s1", "number": 1, "name": "Season 1",
                  "episodes": [
                    {
                      "id": "e1", "number": 1, "name": "Pilot", "synopsis": "The start.",
                      "stillUrl": "https://img/still.jpg", "durationSec": 1500,
                      "progressSec": 750, "playable": true
                    }
                  ]
                }
              ],
              "inWatchlist": false, "resume": null, "cast": [], "crew": []
            }
        """.trimIndent()

        val detail = json.decodeFromString<TitleDetail>(payload)

        assertEquals(1, detail.seasons.size)
        assertEquals("Pilot", detail.seasons.first().episodes.first().name)
        assertEquals(750, detail.seasons.first().episodes.first().progressSec)
        assertNull(detail.resume)
    }

    @Test
    fun `parses a paginated browse response`() {
        val payload = """
            {
              "items": [
                {
                  "id": "t3", "type": "MOVIE", "slug": "another", "name": "Another",
                  "year": null, "rating": null, "durationSec": null,
                  "posterUrl": null, "backdropUrl": null, "logoUrl": null,
                  "synopsis": "", "genres": []
                }
              ],
              "page": 1, "perPage": 12, "total": 1, "totalPages": 1
            }
        """.trimIndent()

        val page = json.decodeFromString<Paginated<TitleCard>>(payload)

        assertEquals(1, page.items.size)
        assertEquals("Another", page.items.first().name)
        assertEquals(1, page.total)
    }
}

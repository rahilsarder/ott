package com.ott.tv.data.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogModelsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `parses a home payload with all three rail shapes`() {
        val payload = """
            {
              "billboard": {
                "id": "t1", "type": "MOVIE", "slug": "some-movie", "name": "Some Movie",
                "year": 2024, "rating": "PG_13", "durationSec": 7200,
                "posterUrl": "https://img/p.jpg", "backdropUrl": "https://img/b.jpg",
                "logoUrl": null, "synopsis": "A synopsis.",
                "genres": [{"id": "g1", "slug": "drama", "name": "Drama"}]
              },
              "rails": [
                {
                  "kind": "continue", "id": "continue", "title": "Carry on watching",
                  "meta": "2 in progress",
                  "continueItems": [
                    {
                      "kind": "episode", "id": "e1",
                      "title": {
                        "id": "t2", "type": "SERIES", "slug": "some-series", "name": "Some Series",
                        "year": 2022, "rating": null, "durationSec": null,
                        "posterUrl": null, "backdropUrl": null, "logoUrl": null,
                        "synopsis": "", "genres": []
                      },
                      "label": "S1 E2 · Episode 2", "positionSec": 300, "durationSec": 1200, "percent": 25
                    }
                  ]
                },
                {
                  "kind": "trending", "id": "trending", "title": "Trending now",
                  "titles": [
                    {
                      "id": "t3", "type": "MOVIE", "slug": "another", "name": "Another",
                      "year": null, "rating": null, "durationSec": null,
                      "posterUrl": null, "backdropUrl": null, "logoUrl": null,
                      "synopsis": "", "genres": []
                    }
                  ]
                },
                {
                  "kind": "live", "id": "live", "title": "On air",
                  "channels": [
                    {
                      "id": "c1", "slug": "news-24", "name": "News 24", "description": "",
                      "category": "News", "logoUrl": null, "hasDvr": false, "sortOrder": 0,
                      "now": {"id": "p1", "title": "Headlines", "description": "",
                              "startsAt": "2026-09-13T10:00:00.000Z", "endsAt": "2026-09-13T10:30:00.000Z"},
                      "next": null
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val home = json.decodeFromString<HomeResponse>(payload)

        assertEquals("Some Movie", home.billboard?.name)
        assertEquals("Drama", home.billboard?.genres?.first()?.name)
        assertEquals(3, home.rails.size)

        val continueRail = home.rails[0]
        assertEquals("continue", continueRail.kind)
        assertEquals(25, continueRail.continueItems?.first()?.percent)
        assertEquals("Some Series", continueRail.continueItems?.first()?.title?.name)
        assertTrue(continueRail.titles.isNullOrEmpty())

        assertEquals("Another", home.rails[1].titles?.first()?.name)
        assertEquals("News 24", home.rails[2].channels?.first()?.name)
        assertEquals("Headlines", home.rails[2].channels?.first()?.now?.title)
        assertNull(home.rails[2].channels?.first()?.next)
    }

    @Test
    fun `tolerates a null billboard and a rail with no items`() {
        val payload = """
            {"billboard": null, "rails": [{"kind": "genre", "id": "g-drama", "title": "Drama"}]}
        """.trimIndent()

        val home = json.decodeFromString<HomeResponse>(payload)

        assertNull(home.billboard)
        assertEquals("Drama", home.rails.first().title)
        assertNull(home.rails.first().titles)
        assertNull(home.rails.first().meta)
    }
}

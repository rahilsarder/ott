package com.ott.tv.data.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowseModelsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `parses a browse response with facets and a next cursor`() {
        val payload = """
            {
              "items": [
                {"id": "t1", "type": "MOVIE", "slug": "some-movie", "name": "Some Movie"}
              ],
              "nextCursor": "t1",
              "total": 42,
              "facets": {
                "type": [{"value": "MOVIE", "label": "Movies", "count": 42}],
                "genre": [{"value": "comedy", "label": "Comedy", "count": 10}],
                "language": [{"value": "en", "label": "English", "count": 30}]
              }
            }
        """.trimIndent()

        val response = json.decodeFromString<BrowseResponse>(payload)

        assertEquals(1, response.items.size)
        assertEquals("Some Movie", response.items.first().name)
        assertEquals("t1", response.nextCursor)
        assertEquals(42, response.total)
        assertEquals("Comedy", response.facets.genre.first().label)
        assertEquals(10, response.facets.genre.first().count)
    }

    @Test
    fun `parses a final page with a null next cursor`() {
        val payload = """
            {
              "items": [],
              "nextCursor": null,
              "total": 0,
              "facets": {"type": [], "genre": [], "language": []}
            }
        """.trimIndent()

        val response = json.decodeFromString<BrowseResponse>(payload)

        assertTrue(response.items.isEmpty())
        assertNull(response.nextCursor)
        assertTrue(response.facets.genre.isEmpty())
    }
}

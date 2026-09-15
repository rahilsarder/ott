package com.ott.tv.data.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchModelsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `parses titles and ignores the channels the TV app does not render`() {
        val payload = """
            {
              "query": "spider",
              "titles": [
                {
                  "id": "t1",
                  "type": "MOVIE",
                  "slug": "spider-man",
                  "name": "Spider-Man",
                  "year": 2002
                }
              ],
              "channels": [
                { "id": "c1", "slug": "chan-one", "name": "Channel One" }
              ]
            }
        """.trimIndent()

        val parsed = json.decodeFromString<SearchResponse>(payload)

        assertEquals("spider", parsed.query)
        assertEquals(1, parsed.titles.size)
        assertEquals("Spider-Man", parsed.titles.first().name)
        assertEquals(2002, parsed.titles.first().year)
    }

    @Test
    fun `defaults to an empty result set when the payload omits everything`() {
        val parsed = json.decodeFromString<SearchResponse>("{}")

        assertEquals("", parsed.query)
        assertTrue(parsed.titles.isEmpty())
    }
}

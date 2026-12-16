package com.ott.tv.ui.browse

import com.ott.tv.data.model.FacetBucket
import org.junit.Assert.assertEquals
import org.junit.Test

class LanguageShortlistTest {

    private fun bucket(value: String, count: Int, label: String = value) = FacetBucket(value, label, count)

    @Test
    fun `keeps only shortlisted languages in shortlist order`() {
        val input = listOf(
            bucket("en", 8730),
            bucket("hi", 2099),
            bucket("bn", 675),
            bucket("fr", 129),
            bucket("cn", 66),
            bucket("ja", 206),
        )

        assertEquals(listOf("bn", "en", "hi", "ja"), shortlistLanguages(input).map { it.value })
    }

    @Test
    fun `keeps the api label and count untouched`() {
        val input = listOf(FacetBucket("bn", "বাংলা", 675))

        assertEquals(listOf(FacetBucket("bn", "বাংলা", 675)), shortlistLanguages(input))
    }

    @Test
    fun `skips shortlisted languages the facet does not have`() {
        assertEquals(listOf("ko"), shortlistLanguages(listOf(bucket("ko", 166))).map { it.value })
    }

    @Test
    fun `empty facet gives empty list`() {
        assertEquals(emptyList<FacetBucket>(), shortlistLanguages(emptyList()))
    }

    @Test
    fun `shortlist is exactly the eight agreed languages`() {
        assertEquals(listOf("bn", "en", "hi", "ta", "te", "ml", "ko", "ja"), SHORTLIST_LANGUAGES)
    }
}

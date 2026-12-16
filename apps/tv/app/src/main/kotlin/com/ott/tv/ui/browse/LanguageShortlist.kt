package com.ott.tv.ui.browse

import com.ott.tv.data.model.FacetBucket

/**
 * The owner's fixed language list for the TV Movies/Series filter, in display order. Every other
 * language the catalogue carries (55 for Movies, 28 for Series) is hidden on TV only; the API
 * facet itself is unchanged.
 */
val SHORTLIST_LANGUAGES = listOf("bn", "en", "hi", "ta", "te", "ml", "ko", "ja")

/** The shortlisted languages that the current facet actually has, in shortlist order, with the
 *  API's own label and count untouched. */
fun shortlistLanguages(buckets: List<FacetBucket>): List<FacetBucket> =
    SHORTLIST_LANGUAGES.mapNotNull { code -> buckets.firstOrNull { it.value == code } }

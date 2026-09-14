package com.ott.tv.data.model

import kotlinx.serialization.Serializable

/** Mirrors packages/shared/src/browse.ts exactly. */
@Serializable
data class FacetBucket(
    val value: String,
    val label: String,
    val count: Int,
)

@Serializable
data class BrowseFacets(
    val type: List<FacetBucket> = emptyList(),
    val genre: List<FacetBucket> = emptyList(),
    val language: List<FacetBucket> = emptyList(),
)

@Serializable
data class BrowseResponse(
    val items: List<TitleCard>,
    val nextCursor: String? = null,
    val total: Int,
    val facets: BrowseFacets,
)

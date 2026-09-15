package com.ott.tv.data.model

import kotlinx.serialization.Serializable

/**
 * Mirrors the SearchResults interface in apps/api/src/search/search.service.ts.
 *
 * The endpoint also returns a `channels` array, deliberately not declared here: the TV app
 * cannot play a channel yet (Live is still a stub and the home rail's channel cards have an
 * empty onClick), so a channel result would be a dead end. The Json instance is configured with
 * ignoreUnknownKeys, so the array is simply ignored rather than a parse failure — when the Live
 * milestone lands, adding the field here is all this side needs.
 */
@Serializable
data class SearchResponse(
    val query: String = "",
    val titles: List<TitleCard> = emptyList(),
)

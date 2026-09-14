package com.ott.tv.data.model

import kotlinx.serialization.Serializable

/**
 * Mirrors packages/shared/src/catalog.ts's TitleDetail and tmdb.ts's CreditSummary —
 * the fuller payload behind GET /catalog/titles/{slug}, distinct from the lighter
 * TitleCard used in rails (see CatalogModels.kt).
 */
@Serializable
data class SeasonSummary(
    val id: String,
    val number: Int,
    val name: String,
    val episodes: List<EpisodeSummary> = emptyList(),
)

@Serializable
data class EpisodeSummary(
    val id: String,
    val number: Int,
    val name: String,
    val synopsis: String = "",
    val stillUrl: String? = null,
    val durationSec: Int? = null,
    val progressSec: Int? = null,
    val playable: Boolean = false,
)

@Serializable
data class CreditSummary(
    val personId: String,
    val tmdbId: Int,
    val name: String,
    val role: String,
    val profileUrl: String? = null,
    /** "CAST" or "CREW" — TitleDetail already splits these into separate lists, so
     *  nothing in this app needs to filter by this field itself. */
    val kind: String,
)

@Serializable
data class Resume(
    /** "movie" or "episode" — which playable this resolves to. */
    val kind: String,
    val id: String,
    val positionSec: Int,
    val label: String,
)

@Serializable
data class TitleDetail(
    val id: String,
    val type: String,
    val slug: String,
    val name: String,
    val year: Int? = null,
    val rating: String? = null,
    val durationSec: Int? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val logoUrl: String? = null,
    val synopsis: String = "",
    val genres: List<Genre> = emptyList(),
    val isPublished: Boolean = false,
    val trailerYoutubeId: String? = null,
    val streamPath: String? = null,
    val seasons: List<SeasonSummary> = emptyList(),
    val inWatchlist: Boolean = false,
    val resume: Resume? = null,
    val cast: List<CreditSummary> = emptyList(),
    val crew: List<CreditSummary> = emptyList(),
)

@Serializable
data class Paginated<T>(
    val items: List<T>,
    val page: Int,
    val perPage: Int,
    val total: Int,
    val totalPages: Int,
)

@Serializable
data class WatchlistRequest(val titleId: String)

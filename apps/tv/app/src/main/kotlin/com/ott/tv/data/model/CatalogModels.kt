package com.ott.tv.data.model

import kotlinx.serialization.Serializable

/**
 * Mirrors packages/shared/src/catalog.ts, rails.ts and channel.ts. Only the fields
 * the TV app renders are declared — the Json instance is configured with
 * ignoreUnknownKeys, so the rest of each payload is ignored rather than fatal.
 */
@Serializable
data class Genre(
    val id: String,
    val slug: String,
    val name: String,
)

@Serializable
data class TitleCard(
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
)

@Serializable
data class ContinueItem(
    /** "movie" or "episode" — which playable this resumes. */
    val kind: String,
    val id: String,
    val title: TitleCard,
    val label: String,
    val positionSec: Int,
    val durationSec: Int,
    val percent: Int,
)

@Serializable
data class Programme(
    val id: String,
    val title: String,
    val description: String = "",
    val startsAt: String,
    val endsAt: String,
)

@Serializable
data class Channel(
    val id: String,
    val slug: String,
    val name: String,
    val description: String = "",
    val category: String = "",
    val logoUrl: String? = null,
    val hasDvr: Boolean = false,
    val sortOrder: Int = 0,
    val now: Programme? = null,
    val next: Programme? = null,
)

/** GET /channels answers with channels grouped by category. */
@Serializable
data class ChannelGroup(
    val category: String = "",
    val channels: List<Channel> = emptyList(),
)

/**
 * One rail carries exactly one of titles/continueItems/channels, chosen by [kind]
 * ("continue", "trending", "new", "because", "genre", "watchlist", "live").
 */
@Serializable
data class Rail(
    val kind: String,
    val id: String,
    val title: String,
    val meta: String? = null,
    val href: String? = null,
    val titles: List<TitleCard>? = null,
    val continueItems: List<ContinueItem>? = null,
    val channels: List<Channel>? = null,
)

@Serializable
data class HomeResponse(
    val billboard: TitleCard? = null,
    val rails: List<Rail> = emptyList(),
)

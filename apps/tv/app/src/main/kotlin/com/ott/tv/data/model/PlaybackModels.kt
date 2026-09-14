package com.ott.tv.data.model

import kotlinx.serialization.Serializable

/** Mirrors packages/shared/src/playback.ts and progress.ts's heartbeat payload. */
@Serializable
data class PlaybackTrack(
    val label: String,
    val language: String,
    val url: String,
)

@Serializable
data class PlaybackSession(
    /** "movie" or "episode" — matches what was requested at the watch/{kind}/{id} route. */
    val kind: String,
    val id: String,
    /** Signed Flussonic HLS manifest URL — expires at [expiresAt]. */
    val manifestUrl: String,
    val isLive: Boolean = false,
    /** Unix epoch millis. Compare against System.currentTimeMillis() to decide re-minting. */
    val expiresAt: Long,
    val startPositionSec: Int = 0,
    val durationSec: Int? = null,
    val title: String,
    val subtitle: String? = null,
    val backdropUrl: String? = null,
    val subtitles: List<PlaybackTrack> = emptyList(),
    /** Series only — the episode to auto-advance to / offer via the next-episode prompt. */
    val nextEpisodeId: String? = null,
    /** Seconds before the end to start showing the next-episode prompt. Null means use the
     *  60s default (matches the web player's own DEFAULT_CREDITS_LEAD_SEC). */
    val creditsLeadSec: Int? = null,
)

@Serializable
data class HeartbeatRequest(
    val kind: String,
    val id: String,
    val positionSec: Int,
    val durationSec: Int,
)

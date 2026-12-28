package com.ott.tv.ui.player

import com.ott.tv.data.model.EpisodeSummary
import java.util.concurrent.ConcurrentHashMap

/**
 * Names and stills of episodes the viewer has seen on a title page, so the next-episode card
 * can show them. A playback session only carries the next episode's id; when the card has
 * nothing here it falls back to the series artwork.
 */
object EpisodeCatalog {
    private val episodes = ConcurrentHashMap<String, EpisodeSummary>()

    fun remember(list: List<EpisodeSummary>) = list.forEach { episodes[it.id] = it }

    fun find(id: String?): EpisodeSummary? = id?.let { episodes[it] }
}

package com.ott.tv.ui.components

import com.ott.tv.data.model.TitleCard

/** "Movie · 2026 · 1h 30m · PG-13": the line under a title's name. */
fun titleFacts(title: TitleCard): String = listOfNotNull(
    if (title.type == "SERIES") "Series" else "Movie",
    title.year?.toString(),
    title.durationSec?.takeIf { title.type != "SERIES" && it >= 60 }?.let(::hoursAndMinutes),
    title.rating?.replace('_', '-'),
).joinToString("  ·  ")

private fun hoursAndMinutes(seconds: Int): String {
    val minutes = seconds / 60
    return if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"
}

/** "34 min left" / "1h 52m left" for a Carry on watching card; null once it is (nearly) done. */
fun timeLeft(positionSec: Int, durationSec: Int): String? {
    val left = durationSec - positionSec
    if (durationSec <= 0 || left < 60) return null
    return if (left < 3600) "${left / 60} min left" else "${hoursAndMinutes(left)} left"
}

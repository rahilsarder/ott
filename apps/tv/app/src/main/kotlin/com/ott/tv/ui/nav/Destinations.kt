package com.ott.tv.ui.nav

import androidx.compose.ui.unit.dp

/** The collapsed left rail is a persistent overlay, not a reflow (see the milestone
 *  spec's modal-vs-standard-drawer decision) — content that starts flush at the
 *  screen edge renders clipped behind it. Screen content should start its own
 *  leading inset at this width, measured against the rail's real collapsed size
 *  on-device rather than assumed. */
val NavRailContentInset = 96.dp

/**
 * Mirrors the web app's nav (apps/web/src/projection/shell.tsx). Home is the only
 * real destination this milestone; the rest render StubScreen so nothing in the
 * rail swallows a keypress.
 */
enum class Destination(val route: String, val label: String) {
    Home("home", "Home"),
    Live("live", "Live"),
    Movies("movies", "Movies"),
    Series("series", "Series"),
    Search("search", "Search"),
}

/** Title detail takes a slug; it is a stub until its own milestone. */
const val TITLE_ROUTE = "title/{slug}"

fun titleRoute(slug: String): String = "title/$slug"

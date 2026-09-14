package com.ott.tv.ui.nav

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** The rail is a persistent overlay, not a reflow (see the milestone spec's
 *  modal-vs-standard-drawer decision) — content that starts flush at the screen
 *  edge renders clipped or unreachable-by-focus behind it. Screen content should
 *  start its own leading inset at this width, measured on-device against the
 *  rail's real EXPANDED size (wider than its collapsed size) — sizing to the
 *  collapsed rail alone left content reachable while collapsed but still covered,
 *  and unreachable by D-pad focus, while the rail was expanded. */
val NavRailContentInset = 280.dp

/**
 * Mirrors the web app's nav (apps/web/src/projection/shell.tsx). Home is the only
 * real destination this milestone; the rest render StubScreen so nothing in the
 * rail swallows a keypress.
 */
enum class Destination(val route: String, val label: String, val icon: ImageVector) {
    Home("home", "Home", Icons.Filled.Home),
    Live("live", "Live", Icons.Filled.LiveTv),
    Movies("movies", "Movies", Icons.Filled.Movie),
    Series("series", "Series", Icons.Filled.VideoLibrary),
    Search("search", "Search", Icons.Filled.Search),
}

/** Title detail takes a slug; it is a stub until its own milestone. */
const val TITLE_ROUTE = "title/{slug}"

fun titleRoute(slug: String): String = "title/$slug"

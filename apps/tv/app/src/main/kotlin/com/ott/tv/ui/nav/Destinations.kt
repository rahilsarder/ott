package com.ott.tv.ui.nav

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/** The rail is a persistent overlay, not a reflow (see the milestone spec's
 *  modal-vs-standard-drawer decision): content keeps this one fixed inset — sized
 *  to clear the rail's COLLAPSED width (56.dp, measured on-device) plus breathing
 *  room — in both drawer states. While expanded, the wider rail overlays on top of
 *  and covers part of the content underneath, by design; content must not shift to
 *  accommodate it, or the rail is a reflow, not an overlay. (An earlier version of
 *  this constant was widened to the rail's expanded size to dodge a D-pad-focus bug
 *  where Right couldn't escape the drawer — that pushed all content rightward even
 *  while collapsed. The real fix was forcing focus into content explicitly on
 *  Right, in MainScaffold; this stays at its original, collapsed-clearing size.) */
val NavRailContentInset = 96.dp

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
    Watchlist("watchlist", "Watchlist", Icons.Filled.Bookmark),
    Search("search", "Search", Icons.Filled.Search),
    /** Rendered separately, pinned to the rail's bottom — see NavRail. */
    Profile("profile", "Profile", Icons.Filled.Person),
}

/** Title detail takes a slug. */
const val TITLE_ROUTE = "title/{slug}"

fun titleRoute(slug: String): String = "title/$slug"

/** What to play; PlayerStub until the real Player milestone. */
const val WATCH_ROUTE = "watch/{kind}/{id}"

fun watchRoute(kind: String, id: String): String = "watch/$kind/$id"

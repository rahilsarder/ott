package com.ott.tv.ui.nav

import com.ott.tv.ui.live.LiveScreen
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.SolidColor
import com.ott.tv.ui.components.PillShape
import com.ott.tv.ui.components.glass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.tv.material3.DrawerState
import androidx.tv.material3.DrawerValue
import androidx.tv.material3.Icon
import androidx.tv.material3.ModalNavigationDrawer
import androidx.tv.material3.NavigationDrawerItem
import androidx.tv.material3.NavigationDrawerItemDefaults
import androidx.tv.material3.NavigationDrawerScope
import androidx.tv.material3.Text
import androidx.tv.material3.rememberDrawerState
import com.ott.tv.R
import com.ott.tv.ui.browse.BrowseScreen
import com.ott.tv.ui.home.HomeScreen
import com.ott.tv.ui.player.PlayerScreen
import com.ott.tv.ui.profiles.ProfileScreen
import com.ott.tv.ui.search.SearchScreen
import com.ott.tv.ui.watchlist.WatchlistScreen
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Brass
import com.ott.tv.ui.theme.BrassHot
import com.ott.tv.ui.theme.Night
import com.ott.tv.ui.theme.Night2
import com.ott.tv.ui.theme.Night3
import com.ott.tv.ui.titledetail.TitleDetailScreen

/**
 * The signed-in shell: a left rail that expands on focus, overlaying the content
 * rather than reflowing it (see the milestone spec for why), wrapped around the
 * app's NavHost. Home is the start destination, so BACK from any other
 * destination returns here and BACK at Home exits the app.
 */
@Composable
fun MainScaffold() {
    val navController = rememberNavController()
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    // ModalNavigationDrawer only closes when focus actually leaves the drawer's own
    // subtree (it derives DrawerValue from onFocusChanged internally) — arrow-key
    // focus search normally does that for us, but it doesn't for the currently
    // *selected* item specifically (confirmed live: Right from an unselected item
    // closes the drawer; Right from the selected one leaves it stuck open forever,
    // since that item never loses focus through directional search). Forcing focus
    // into content explicitly sidesteps that rather than depending on it.
    val contentFocusRequester = remember { FocusRequester() }

    // The rail always reflows the content by its own measured width — even collapsed,
    // it is not a true overlay (confirmed live: video in the player was inset by the
    // rail's width instead of running edge to edge). The player is meant to always be
    // fullscreen with zero chrome (see the milestone spec), so it skips the rail
    // entirely rather than fighting the drawer's focus-driven open/close state: an
    // empty drawerContent measures to zero width, and forcing the state Closed here
    // also covers the case where the player's own content has nothing focusable yet
    // (while its session is still loading) and focus would otherwise have nowhere to
    // land, potentially leaving the drawer looking "open".
    val backStackEntry by navController.currentBackStackEntryAsState()
    val isPlayerRoute = backStackEntry?.destination?.route == WATCH_ROUTE
    LaunchedEffect(isPlayerRoute) {
        if (isPlayerRoute) drawerState.setValue(DrawerValue.Closed)
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        scrimBrush = SolidColor(Night.copy(alpha = 0.6f)),
        drawerContent = {
            if (!isPlayerRoute) {
                NavRail(navController = navController, contentFocusRequester = contentFocusRequester, drawerState = drawerState)
            }
        },
    ) {
        AppNavHost(navController = navController, contentFocusRequester = contentFocusRequester)
    }
}

/** NavigationDrawerItem is an extension on NavigationDrawerScope, so this carries
 *  that receiver rather than being a plain composable. */
@Composable
private fun NavigationDrawerScope.NavRail(
    navController: NavHostController,
    contentFocusRequester: FocusRequester,
    drawerState: DrawerState,
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    // Restores focus to the CURRENT destination when the rail opens, not wherever it last was.
    // focusRestorer's declarative onEnter fallback was tried first but lost to directional
    // (spatial) entry search every time — confirmed live that opening the rail from Home
    // landed focus on whichever item happened to sit closest, vertically, to the button that
    // had focus in the content area, never on the selected destination itself. Driving it
    // imperatively after the drawer opens — the same retry-loop pattern already used for
    // NavigableMenu and the player's play/pause button — reliably wins because it runs after
    // that automatic entry has already resolved, not as a competing candidate for it.
    val selectedItemFocusRequester = remember { FocusRequester() }
    LaunchedEffect(drawerState.currentValue) {
        if (drawerState.currentValue != DrawerValue.Open) return@LaunchedEffect
        repeat(10) {
            if (runCatching { selectedItemFocusRequester.requestFocus() }.isSuccess) return@LaunchedEffect
            withFrameNanos { }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .padding(10.dp)
            .glass(RoundedCornerShape(28.dp))
            .padding(vertical = 14.dp)
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight) {
                    contentFocusRequester.requestFocus()
                    true
                } else {
                    false
                }
            }
            .focusGroup(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Not focusable, so it takes no part in the rail's focus handling. The full logo while
        // the rail is open; just the play mark while it is collapsed to an icon strip, where
        // the whole logo would not fit.
        val railOpen = drawerState.currentValue == DrawerValue.Open
        Image(
            painter = painterResource(if (railOpen) R.drawable.ihub_logo else R.drawable.ihub_mark),
            contentDescription = "iHub",
            modifier = Modifier
                .padding(start = 14.dp, bottom = 8.dp)
                .height(if (railOpen) 36.dp else 28.dp),
        )
        Destination.entries.forEach { destination ->
            // Keeps Profile visually pinned to the rail's bottom, same as before it
            // was a real destination — everything else about rendering it is now
            // identical to every other item, so one Spacer is the only special case.
            if (destination == Destination.Profile) {
                Spacer(modifier = Modifier.weight(1f))
            }
            val isSelected = currentRoute == destination.route
            NavigationDrawerItem(
                selected = isSelected,
                onClick = {
                    if (currentRoute != destination.route) {
                        navController.navigate(destination.route) {
                            popUpTo(Destination.Home.route)
                            launchSingleTop = true
                        }
                    }
                    // Closing the drawer here, rather than only relying on the focus-based
                    // auto-close, is what makes clicking the currently selected destination
                    // actually close it. That branch above is a no-op (same route, so no
                    // navigate() call), so no content change ever happens to move focus out of
                    // the drawer's subtree — confirmed live that opening the rail and clicking
                    // whichever destination it opened on left it stuck open with no way out
                    // except pressing Right manually.
                    drawerState.setValue(DrawerValue.Closed)
                    contentFocusRequester.requestFocus()
                },
                // Explicit colors, not tv-material3's defaults: focusedContainerColor defaults to
                // a near-white inverseSurface while selectedContainerColor is a barely-visible
                // tint — the two states read the wrong way round, so the inert Profile row (never
                // selected) could look more "active" than the current destination when it wasn't
                // focused. See NavigableMenu.kt's MenuRow for the same root cause elsewhere.
                colors = NavigationDrawerItemDefaults.colors(
                    containerColor = Color.Transparent,
                    contentColor = Bone,
                    inactiveContentColor = Bone,
                    focusedContainerColor = BrassHot,
                    focusedContentColor = Night,
                    selectedContainerColor = Color(0x24EDE6DA),
                    selectedContentColor = Bone,
                    focusedSelectedContainerColor = BrassHot,
                    focusedSelectedContentColor = Night,
                    pressedContainerColor = BrassHot,
                    pressedContentColor = Night,
                    pressedSelectedContainerColor = BrassHot,
                    pressedSelectedContentColor = Night,
                ),
                shape = NavigationDrawerItemDefaults.shape(shape = PillShape),
                leadingContent = {
                    Icon(imageVector = destination.icon, contentDescription = null)
                },
                modifier = if (isSelected) Modifier.focusRequester(selectedItemFocusRequester) else Modifier,
            ) {
                Text(text = destination.label)
            }
        }
    }
}

@Composable
private fun AppNavHost(navController: NavHostController, contentFocusRequester: FocusRequester) {
    NavHost(
        navController = navController,
        startDestination = Destination.Home.route,
        // focusGroup + focusRestorer: requestFocus() on this node enters whichever
        // descendant last held focus (falling back to the first one), so leaving the
        // drawer returns to where the user actually was — not always the top.
        modifier = Modifier
            .fillMaxSize()
            .background(Night)
            .focusRequester(contentFocusRequester)
            .focusGroup()
            .focusRestorer(),
    ) {
        composable(Destination.Home.route) {
            HomeScreen(
                onTitleClick = { slug -> navController.navigate(titleRoute(slug)) },
                onWatch = { kind, id -> navController.navigate(watchRoute(kind, id)) },
            )
        }
        composable(Destination.Live.route) {
            LiveScreen(onWatch = { id -> navController.navigate(watchRoute("channel", id)) })
        }
        composable(Destination.Movies.route) {
            BrowseScreen(lockedType = "MOVIE", screenTitle = "Movies", onTitleClick = { slug -> navController.navigate(titleRoute(slug)) })
        }
        composable(Destination.Series.route) {
            BrowseScreen(lockedType = "SERIES", screenTitle = "Series", onTitleClick = { slug -> navController.navigate(titleRoute(slug)) })
        }
        composable(Destination.Search.route) {
            SearchScreen(onTitleClick = { slug -> navController.navigate(titleRoute(slug)) })
        }
        composable(Destination.Watchlist.route) {
            WatchlistScreen(
                onTitleClick = { slug -> navController.navigate(titleRoute(slug)) },
                onBrowse = { navController.navigate(Destination.Movies.route) { popUpTo(Destination.Home.route) } },
            )
        }
        composable(Destination.Profile.route) {
            ProfileScreen()
        }
        composable(
            route = TITLE_ROUTE,
            arguments = listOf(navArgument("slug") { type = NavType.StringType }),
        ) {
            TitleDetailScreen(
                onWatch = { kind, id -> navController.navigate(watchRoute(kind, id)) },
                onTitleClick = { slug -> navController.navigate(titleRoute(slug)) },
            )
        }
        composable(
            route = WATCH_ROUTE,
            arguments = listOf(
                navArgument("kind") { type = NavType.StringType },
                navArgument("id") { type = NavType.StringType },
            ),
        ) {
            PlayerScreen(
                // Replaces the current player entry instead of stacking a new one on top of
                // it — every other onWatch in this graph is a first entry into the player (from
                // Home or Title Detail) and pushes normally, but this one fires on every
                // next-episode transition. Without popUpTo here, watching N episodes back to
                // back pushed N player entries, so Back stepped through every previously
                // watched episode's player one at a time before ever reaching Title Detail —
                // confirmed live. popUpTo(WATCH_ROUTE, inclusive = true) pops that single
                // player entry (a no-op the first time, since there isn't one yet) before
                // pushing the new one, so there is always at most one player entry on the
                // stack and Back from the player always goes straight back to wherever
                // playback was actually started from.
                onWatch = { kind, id ->
                    navController.navigate(watchRoute(kind, id)) {
                        popUpTo(WATCH_ROUTE) { inclusive = true }
                    }
                },
            )
        }
    }
}

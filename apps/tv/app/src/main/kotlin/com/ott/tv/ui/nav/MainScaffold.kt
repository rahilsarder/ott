package com.ott.tv.ui.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.tv.material3.DrawerValue
import androidx.tv.material3.ModalNavigationDrawer
import androidx.tv.material3.NavigationDrawerItem
import androidx.tv.material3.NavigationDrawerScope
import androidx.tv.material3.Text
import androidx.tv.material3.rememberDrawerState
import com.ott.tv.ui.home.HomeScreen
import com.ott.tv.ui.stubs.StubScreen
import com.ott.tv.ui.stubs.TitleStubScreen
import com.ott.tv.ui.theme.Ash
import com.ott.tv.ui.theme.Bone
import com.ott.tv.ui.theme.Night
import com.ott.tv.ui.theme.Night2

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

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = { NavRail(navController = navController) },
    ) {
        AppNavHost(navController = navController)
    }
}

/** NavigationDrawerItem is an extension on NavigationDrawerScope, so this carries
 *  that receiver rather than being a plain composable. */
@Composable
private fun NavigationDrawerScope.NavRail(navController: NavHostController) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .background(Night2)
            .padding(vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Destination.entries.forEach { destination ->
            NavigationDrawerItem(
                selected = currentRoute == destination.route,
                onClick = {
                    if (currentRoute != destination.route) {
                        navController.navigate(destination.route) {
                            popUpTo(Destination.Home.route)
                            launchSingleTop = true
                        }
                    }
                },
                leadingContent = {
                    Text(text = destination.label.take(1), color = Bone, fontSize = 16.sp)
                },
            ) {
                Text(text = destination.label)
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // Focusable but inert this milestone — profile switching and sign-out
        // belong to a later settings pass. Present now so the rail's final
        // layout does not shift when they land.
        NavigationDrawerItem(
            selected = false,
            onClick = { },
            leadingContent = { Text(text = "P", color = Ash, fontSize = 16.sp) },
        ) {
            Text(text = "Profile")
        }
    }
}

@Composable
private fun AppNavHost(navController: NavHostController) {
    NavHost(
        navController = navController,
        startDestination = Destination.Home.route,
        modifier = Modifier.fillMaxSize().background(Night),
    ) {
        composable(Destination.Home.route) {
            HomeScreen(onTitleClick = { slug -> navController.navigate(titleRoute(slug)) })
        }
        composable(Destination.Live.route) { StubScreen(title = "Live") }
        composable(Destination.Movies.route) { StubScreen(title = "Movies") }
        composable(Destination.Series.route) { StubScreen(title = "Series") }
        composable(Destination.Search.route) { StubScreen(title = "Search") }
        composable(
            route = TITLE_ROUTE,
            arguments = listOf(navArgument("slug") { type = NavType.StringType }),
        ) { entry ->
            TitleStubScreen(slug = entry.arguments?.getString("slug").orEmpty())
        }
    }
}

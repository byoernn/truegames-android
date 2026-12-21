package io.github.byoernn.truegames.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.model.CatalogEntry
import io.github.byoernn.truegames.ui.detail.DetailScreen
import io.github.byoernn.truegames.ui.discover.DiscoverScreen
import io.github.byoernn.truegames.ui.library.LibraryPlaceholder
import io.github.byoernn.truegames.ui.search.SearchScreen
import io.github.byoernn.truegames.ui.settings.SettingsScreen

/** Bottom tabs and routes per spec appendix B. */
enum class Tab(val route: String, @StringRes val label: Int, val icon: ImageVector) {
    DISCOVER("discover", R.string.tab_discover, Icons.Filled.Home),
    LIBRARY("library", R.string.tab_library, Icons.AutoMirrored.Filled.List),
    SEARCH("search", R.string.tab_search, Icons.Filled.Search),
    SETTINGS("settings", R.string.tab_settings, Icons.Filled.Settings),
}

@Composable
fun TrueGamesRoot(onPlay: (CatalogEntry) -> Unit) {
    val nav = rememberNavController()
    val vm: CatalogViewModel = hiltViewModel()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    val openDetail: (String) -> Unit = { nav.navigate("detail/$it") }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = current == tab.route,
                        onClick = {
                            nav.navigate(tab.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(stringResource(tab.label)) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = Tab.DISCOVER.route, modifier = Modifier.padding(padding)) {
            composable(Tab.DISCOVER.route) { DiscoverScreen(ui, vm::selectCategory, openDetail) }
            composable(Tab.LIBRARY.route) { LibraryPlaceholder() }
            composable(Tab.SEARCH.route) { SearchScreen(ui, openDetail) }
            composable(Tab.SETTINGS.route) { SettingsScreen(ui, refreshing, vm::refreshNow) }
            composable("detail/{catalogId}") { entry ->
                DetailScreen(ui, entry.arguments?.getString("catalogId").orEmpty(), onBack = { nav.popBackStack() }, onPlay = onPlay)
            }
        }
    }
}

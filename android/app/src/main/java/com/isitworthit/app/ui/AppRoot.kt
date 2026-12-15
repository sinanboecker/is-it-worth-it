package com.isitworthit.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.isitworthit.app.AppRequest
import com.isitworthit.app.data.Repository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    Dashboard("dashboard", "Dashboard", Icons.Default.Dashboard),
    NowPlaying("now", "Playing", Icons.Default.PlayArrow),
    Library("library", "Library", Icons.AutoMirrored.Filled.List),
    Journal("journal", "Journal", Icons.AutoMirrored.Filled.MenuBook),
    More("more", "More", Icons.Default.Menu),
}

@Composable
private fun OfflineBanner() {
    Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(
            "Offline: showing saved data", Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

private class SavedServer(val url: String?)

@Composable
fun AppRoot(repository: Repository, requests: MutableStateFlow<AppRequest?>) {
    // null until the saved address has been read; its value is null until one has been saved
    val saved by remember { repository.preferences.serverUrl.map { SavedServer(it) } }.collectAsState(initial = null)
    val serverUrl = (saved ?: return).url
    if (serverUrl == null) {
        Scaffold { padding -> Box(Modifier.padding(padding)) { SettingsScreen(repository, onSaved = {}) } }
        return
    }

    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    fun openTab(tab: Tab) = nav.navigate(tab.route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    val overlays = remember { Overlays() }
    val categories by repository.knownCategories.collectAsState()
    LaunchedEffect(serverUrl) {
        runCatching { repository.categories() }
        repository.loadForOffline()
    }
    val offline by repository.offline.collectAsState()
    val changes by repository.changes.collectAsState()
    CompositionLocalProvider(
        LocalServerUrl provides serverUrl,
        LocalOverlays provides overlays,
        LocalOffline provides offline,
        LocalChanges provides changes,
        LocalRequests provides requests,
        LocalCategoryNames provides categories.associate { it.id to it.name },
    ) {
        Scaffold(
            bottomBar = {
                if (Tab.entries.any { it.route == currentRoute }) Column {
                    TimerBar(repository, openGame = { nav.navigate("game/$it") })
                    if (offline) OfflineBanner()
                    NavigationBar {
                        Tab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = currentRoute == tab.route,
                                onClick = { openTab(tab) },
                                icon = { Icon(tab.icon, contentDescription = null) },
                                label = { Text(tab.label, maxLines = 1) },
                            )
                        }
                    }
                }
            },
        ) { padding ->
            NavHost(nav, startDestination = Tab.Dashboard.route, modifier = Modifier) {
                val openGame = { id: Int -> nav.navigate("game/$id") }
                val openBundle = { id: Int -> nav.navigate("bundle/$id") }
                composable(Tab.Dashboard.route) {
                    DashboardScreen(
                        repository, padding, openGame,
                        openNowPlaying = { openTab(Tab.NowPlaying) },
                        openBundles = { nav.navigate("bundles") },
                    )
                }
                composable(Tab.NowPlaying.route) { NowPlayingScreen(repository, padding, openGame) }
                composable(Tab.Library.route) {
                    LibraryScreen(repository, padding, openGame, addGame = { nav.navigate("add") })
                }
                composable(
                    "add?wishlist={wishlist}",
                    arguments = listOf(navArgument("wishlist") { type = NavType.BoolType; defaultValue = false }),
                ) {
                    AddGameScreen(
                        repository, it.arguments!!.getBoolean("wishlist"),
                        onClose = { nav.popBackStack() },
                        onAdded = { id -> nav.navigate("game/$id") { popUpTo("add?wishlist={wishlist}") { inclusive = true } } },
                    )
                }
                composable(Tab.Journal.route) { JournalScreen(repository, padding, openGame) }
                composable(Tab.More.route) { MoreScreen(padding, open = { nav.navigate(it) }) }
                composable("wishlist") {
                    WishlistScreen(repository, onBack = { nav.popBackStack() }, openGame, addGame = { nav.navigate("add?wishlist=true") })
                }
                composable("favorites") { FavoritesScreen(repository, onBack = { nav.popBackStack() }, openGame) }
                composable("backlog") { BacklogScreen(repository, onBack = { nav.popBackStack() }, openGame) }
                composable("stats") { StatsScreen(repository, onBack = { nav.popBackStack() }, openGame) }
                composable("hardware") { HardwareScreen(repository, onBack = { nav.popBackStack() }, openGame) }
                composable("pc") { PcScreen(repository, onBack = { nav.popBackStack() }, openGame) }
                composable("camera") { CameraScreen(repository, onBack = { nav.popBackStack() }) }
                composable("settings") {
                    Page("Settings", onBack = { nav.popBackStack() }) {
                        SettingsScreen(repository, onSaved = { nav.popBackStack(Tab.Dashboard.route, inclusive = false) }) {
                            ServerSettings(repository, openData = { nav.navigate("data") }, openChangelog = { nav.navigate("changelog") })
                        }
                    }
                }
                composable("changelog") { ChangelogScreen(onBack = { nav.popBackStack() }) }
                composable("data") { DataScreen(repository, onBack = { nav.popBackStack() }) }
                composable("game/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) {
                    GameScreen(repository, it.arguments!!.getInt("id"), onBack = { nav.popBackStack() }, openBundle = openBundle, switchGame = { id ->
                        nav.navigate("game/$id") { popUpTo("game/{id}") { inclusive = true } }
                    }, openGame = openGame)
                }
                composable("bundles") {
                    BundlesScreen(repository, onBack = { nav.popBackStack() }, openBundle = openBundle)
                }
                composable("bundle/{id}", arguments = listOf(navArgument("id") { type = NavType.IntType })) {
                    BundleScreen(repository, it.arguments!!.getInt("id"), onBack = { nav.popBackStack() }, openGame = openGame)
                }
            }
        }
        OverlayHost(overlays)
        AppRequests(repository, requests, openGame = { nav.navigate("game/$it") })
        WhatsNewDialog(repository)
    }
}

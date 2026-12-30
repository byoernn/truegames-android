package io.github.byoernn.truegames.ui

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import io.github.byoernn.truegames.model.ParentalState
import io.github.byoernn.truegames.ui.parental.LocalRestricted
import io.github.byoernn.truegames.ui.parental.LockOnLeave
import io.github.byoernn.truegames.ui.parental.ParentalCard
import io.github.byoernn.truegames.ui.parental.ParentalScreen
import io.github.byoernn.truegames.ui.parental.ParentalViewModel
import io.github.byoernn.truegames.ui.parental.UnlockedBanner
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.data.library.LaunchOrigin
import io.github.byoernn.truegames.data.library.LibraryEntry
import io.github.byoernn.truegames.data.library.LibraryRepository
import io.github.byoernn.truegames.library.PlayGames
import io.github.byoernn.truegames.model.ProgressFile
import io.github.byoernn.truegames.ui.common.AppAchievementsCard
import io.github.byoernn.truegames.ui.common.AppAchievementsViewModel
import androidx.compose.ui.platform.LocalContext
import java.time.Instant
import io.github.byoernn.truegames.ui.add.AddAppScreen
import io.github.byoernn.truegames.ui.add.AddAppViewModel
import io.github.byoernn.truegames.ui.add.AddLinkScreen
import io.github.byoernn.truegames.ui.add.AddLinkViewModel
import io.github.byoernn.truegames.ui.detail.DetailScreen
import io.github.byoernn.truegames.ui.discover.DiscoverScreen
import io.github.byoernn.truegames.ui.library.LibraryActions
import io.github.byoernn.truegames.ui.library.LibraryRoute
import io.github.byoernn.truegames.ui.library.LibraryViewModel
import io.github.byoernn.truegames.ui.search.SearchScreen
import io.github.byoernn.truegames.ui.settings.DataCard
import io.github.byoernn.truegames.ui.settings.LegalCard
import io.github.byoernn.truegames.ui.legal.LegalDoc
import io.github.byoernn.truegames.ui.legal.LegalScreen
import io.github.byoernn.truegames.ui.settings.DataViewModel
import io.github.byoernn.truegames.ui.settings.SettingsScreen
import io.github.byoernn.truegames.update.UpdateBanner
import io.github.byoernn.truegames.update.AvailableUpdate
import io.github.byoernn.truegames.update.InstallWhenDownloaded
import io.github.byoernn.truegames.update.UpdateAction
import io.github.byoernn.truegames.update.UpdateCard
import io.github.byoernn.truegames.update.UpdateViewModel

/** Bottom tabs and routes per spec appendix B. */
enum class Tab(val route: String, @StringRes val label: Int, val icon: ImageVector) {
    DISCOVER("discover", R.string.tab_discover, Icons.Filled.Home),
    LIBRARY("library", R.string.tab_library, Icons.AutoMirrored.Filled.List),
    SEARCH("search", R.string.tab_search, Icons.Filled.Search),
    SETTINGS("settings", R.string.tab_settings, Icons.Filled.Settings),
}

private fun NavHostController.tab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

/**
 * @param onLaunch starts a catalog id or library id through LaunchActivity.
 * @param sharedText text from a share intent (FR-6.1); opens "add link" once.
 */
@Composable
fun TrueGamesRoot(onLaunch: (String, LaunchOrigin) -> Unit, sharedText: String? = null, onSharedConsumed: () -> Unit = {}) {
    val nav = rememberNavController()
    val vm: CatalogViewModel = hiltViewModel()
    val libraryVm: LibraryViewModel = hiltViewModel()
    val ui by vm.ui.collectAsStateWithLifecycle()
    val layout by vm.layout.collectAsStateWithLifecycle()
    val libraryUi by libraryVm.ui.collectAsStateWithLifecycle()
    val libraryAll by libraryVm.all.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val updateVm: UpdateViewModel = hiltViewModel()
    val update by updateVm.available.collectAsStateWithLifecycle()
    val latestUpdate by updateVm.latest.collectAsStateWithLifecycle()
    InstallWhenDownloaded(updateVm)
    val startUpdate by vm.startUpdate.collectAsStateWithLifecycle()
    val parentalVm: ParentalViewModel = hiltViewModel()
    val parentalUi by parentalVm.ui.collectAsStateWithLifecycle()
    val restricted = parentalUi.restricted
    val snackbar = remember { SnackbarHostState() }
    val catalogUpdated = stringResource(R.string.catalog_updated_on_start)
    LaunchedEffect(startUpdate) {
        if (startUpdate != null) { vm.startUpdateShown(); snackbar.showSnackbar(catalogUpdated) }
    }
    val needsPin = stringResource(R.string.parental_needs_pin)
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    val openDetail: (String) -> Unit = { nav.navigate("detail/$it") }
    val addLink: (String) -> Unit = { url -> nav.navigate("add/link?url=" + Uri.encode(url)) }
    val playLibrary: (LibraryEntry) -> Unit = { onLaunch(it.id, LaunchOrigin.LIBRARY) }

    LaunchedEffect(sharedText) {
        if (!sharedText.isNullOrBlank()) {
            if (restricted) snackbar.showSnackbar(needsPin) else addLink(sharedText)
            onSharedConsumed()
        }
    }
    var stayOpen by remember { mutableStateOf(false) }
    LockOnLeave(inside = current?.let { it == PARENTAL_ROUTE }, stayOpen) { lock ->
        if (lock) parentalVm.actions.lock()
        stayOpen = false
    }
    // The parents' area was locked while a screen for adding or editing was open.
    LaunchedEffect(restricted, current) {
        if (restricted && current != null && PARENT_ROUTES.any { current.startsWith(it) }) nav.popBackStack()
    }

    CompositionLocalProvider(LocalRestricted provides restricted) { Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        // The column always exists, so Scaffold takes its height as top padding instead of the status bar inset.
        // It therefore keeps the status bar free itself (edge-to-edge since Android 15).
        topBar = {
            TopBands(diag = {
                io.github.byoernn.truegames.ui.settings.DiagBanner()
                if (parentalUi.state != ParentalState.Off && parentalUi.unlocked && current != PARENTAL_ROUTE) UnlockedBanner(parentalVm.actions.lock)
            }, update = update.takeIf { !restricted }, onLater = updateVm::dismiss, updateAction = { UpdateAction(updateVm, it) })
        },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = current == tab.route,
                        onClick = { nav.tab(tab.route) },
                        icon = {
                            if (tab == Tab.SETTINGS && latestUpdate != null) {
                                val hint = stringResource(R.string.update_badge, latestUpdate!!.version)
                                BadgedBox(badge = { Badge(Modifier.semantics { contentDescription = hint }) }) { Icon(tab.icon, contentDescription = null) }
                            } else Icon(tab.icon, contentDescription = null)
                        },
                        label = { Text(stringResource(tab.label)) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = Tab.DISCOVER.route, modifier = Modifier.padding(padding).consumeWindowInsets(padding)) {
            composable(Tab.DISCOVER.route) { DiscoverScreen(ui, vm::selectSection, openDetail, layout, vm::setLayout) }
            composable(Tab.LIBRARY.route) {
                LibraryRoute(libraryVm, libraryUi, LibraryActions(
                    play = playLibrary,
                    edit = { nav.navigate("entry/${it.id}/edit") },
                    addLink = { addLink("") },
                    addApp = { nav.navigate("add/app") },
                    discover = { nav.tab(Tab.DISCOVER.route) },
                    openCatalogDetail = openDetail,
                    shortcutCreated = libraryVm::shortcutCreated,
                ))
            }
            composable(Tab.SEARCH.route) {
                SearchScreen(ui, libraryAll, libraryUi.iconUrl, openDetail, onPlay = { onLaunch(it.id, LaunchOrigin.SEARCH) }, onAddLink = addLink)
            }
            composable(Tab.SETTINGS.route) {
                val dataVm: DataViewModel = hiltViewModel()
                val achVm: AppAchievementsViewModel = hiltViewModel()
                val achievements by achVm.items.collectAsStateWithLifecycle()
                val context = LocalContext.current
                SettingsScreen(ui, refreshing, vm::refreshNow, data = {
                    if (parentalVm.available) ParentalCard(parentalUi.state) { nav.navigate(PARENTAL_ROUTE) }
                    AppAchievementsCard(achievements, PlayGames.available(context))
                    DataCard(dataVm)
                    io.github.byoernn.truegames.ui.settings.DiagnoseCard()
                    LegalCard { doc -> nav.navigate("legal/${doc.name}") }
                }, update = { if (updateVm.enabled) UpdateCard(updateVm) })
            }
            composable("detail/{catalogId}") { entry ->
                val id = entry.arguments?.getString("catalogId").orEmpty()
                DetailScreen(
                    ui, id, onBack = { nav.popBackStack() },
                    onPlay = { onLaunch(it.id, LaunchOrigin.CATALOG) },
                    watchlisted = libraryAll.any { it.catalogId == id && it.isWatchlisted },
                    onWatchlist = libraryVm::toggleWatchlist,
                    progress = libraryUi.progress[LibraryRepository.catalogKey(id)]?.let { ProgressFile.parse(it.json, Instant.now()) },
                )
            }
            composable("add/link?url={url}", arguments = listOf(navArgument("url") { type = NavType.StringType; defaultValue = "" })) {
                if (!restricted) LinkRoute(ui.lang, onBack = { nav.popBackStack() }, onOpenCatalog = { id -> nav.popBackStack(); openDetail(id) })
            }
            composable("entry/{entryId}/edit") {
                if (!restricted) LinkRoute(ui.lang, onBack = { nav.popBackStack() }, onOpenCatalog = openDetail)
            }
            composable("legal/{doc}") { entry ->
                val doc = LegalDoc.entries.firstOrNull { it.name == entry.arguments?.getString("doc") } ?: LegalDoc.IMPRINT
                LegalScreen(doc, ui.lang, onBack = { nav.popBackStack() })
            }
            composable(PARENTAL_ROUTE) {
                ParentalScreen(parentalUi, parentalVm.actions, onBack = { nav.popBackStack() }, onStayOpen = { stayOpen = true; nav.popBackStack() })
            }
            composable("add/app") {
                val addVm: AddAppViewModel = hiltViewModel()
                val apps by addVm.apps.collectAsStateWithLifecycle()
                val done by addVm.done.collectAsStateWithLifecycle()
                LaunchedEffect(done) { if (done) nav.popBackStack() }
                if (!restricted) AddAppScreen(apps, onAdd = { addVm.add(it) }, onBack = { nav.popBackStack() })
            }
        }
    } }
}

private const val PARENTAL_ROUTE = "parental"

/** Screens only the parents may use while the parental mode is on. */
private val PARENT_ROUTES = listOf("add/", "entry/")

/** Diagnose and update banners above all screens. Keeps the status bar free (edge-to-edge since Android 15). */
@Composable
internal fun TopBands(
    diag: @Composable () -> Unit,
    update: AvailableUpdate?,
    onLater: () -> Unit,
    updateAction: @Composable (AvailableUpdate) -> Unit,
) {
    Column(Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
        diag()
        update?.let { UpdateBanner(it, onLater) { updateAction(it) } }
    }
}

@Composable
private fun LinkRoute(lang: String, onBack: () -> Unit, onOpenCatalog: (String) -> Unit) {
    val vm: AddLinkViewModel = hiltViewModel()
    val form by vm.form.collectAsStateWithLifecycle()
    AddLinkScreen(
        form, lang,
        onUrl = vm::setUrl, onName = vm::setName, onOpenMode = vm::setOpenMode, onOrientation = vm::setOrientation,
        onInspect = vm::inspect, onCancel = vm::cancel, onSave = vm::save, onRemove = { vm.remove() },
        onOpenCatalog = onOpenCatalog, onBack = onBack,
    )
}

package io.github.byoernn.truegames.screens

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.byoernn.truegames.data.catalog.CatalogAcceptance
import io.github.byoernn.truegames.data.catalog.CatalogSource
import io.github.byoernn.truegames.data.catalog.CatalogState
import io.github.byoernn.truegames.data.config.RemoteConfig
import io.github.byoernn.truegames.model.DiscoverBuilder
import io.github.byoernn.truegames.ui.CatalogUi
import io.github.byoernn.truegames.ui.detail.DetailScreen
import io.github.byoernn.truegames.ui.detail.GalleryContent
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.assertIsDisplayed
import io.github.byoernn.truegames.ui.common.GamesLayout
import io.github.byoernn.truegames.ui.discover.DiscoverScreen
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasClickAction
import io.github.byoernn.truegames.model.ParentalSettings
import io.github.byoernn.truegames.model.ParentalState
import io.github.byoernn.truegames.ui.parental.ParentalActions
import io.github.byoernn.truegames.ui.parental.ParentalItem
import io.github.byoernn.truegames.ui.parental.ParentalScreen
import io.github.byoernn.truegames.ui.parental.ParentalUi
import io.github.byoernn.truegames.ui.search.SearchScreen
import io.github.byoernn.truegames.ui.settings.SettingsScreen
import io.github.byoernn.truegames.data.catalog.RefreshResult
import io.github.byoernn.truegames.ui.theme.TrueGamesTheme
import io.github.byoernn.truegames.data.library.EntrySource
import io.github.byoernn.truegames.data.library.GameProgressRow
import io.github.byoernn.truegames.data.library.LibraryEntry
import io.github.byoernn.truegames.data.library.LibraryState
import io.github.byoernn.truegames.data.library.LibraryType
import io.github.byoernn.truegames.ui.add.AddAppScreen
import io.github.byoernn.truegames.model.AppAchievement
import io.github.byoernn.truegames.model.ProgressFile
import io.github.byoernn.truegames.ui.common.AppAchievementUi
import io.github.byoernn.truegames.ui.common.AppAchievementsCard
import io.github.byoernn.truegames.ui.legal.LegalDoc
import io.github.byoernn.truegames.ui.legal.LegalScreen
import io.github.byoernn.truegames.ui.onboarding.OnboardingScreen
import io.github.byoernn.truegames.ui.settings.LegalCard
import io.github.byoernn.truegames.ui.add.AddLinkScreen
import io.github.byoernn.truegames.ui.add.InstalledApp
import io.github.byoernn.truegames.ui.add.LinkForm
import io.github.byoernn.truegames.ui.add.LinkPhase
import io.github.byoernn.truegames.ui.library.LibraryActions
import io.github.byoernn.truegames.ui.library.LibraryFilter
import io.github.byoernn.truegames.ui.library.LibraryScreen
import io.github.byoernn.truegames.ui.library.LibrarySelection
import io.github.byoernn.truegames.ui.library.LibrarySort
import io.github.byoernn.truegames.ui.library.LibraryUi
import kotlinx.coroutines.Dispatchers
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant

/**
 * Renders the main screens with the bundled catalog (no emulator needed).
 * Images land in app/build/outputs/roborazzi. Run: ./gradlew :app:recordRoborazziPlayDebug
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "de-w411dp-h891dp-night-xxhdpi")
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val assets = File("src/main/assets/catalog").absoluteFile

    @Before fun images() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SingletonImageLoader.setUnsafe(
            ImageLoader.Builder(ctx).coroutineContext(Dispatchers.Unconfined).build(),
        )
    }

    private fun ui(online: Boolean = true): CatalogUi {
        val catalog = CatalogAcceptance.parseBundled(File(assets, "catalog.v1.json").readBytes())
        val now = Instant.parse("2026-12-21T12:00:00Z")
        val state = CatalogState(catalog, CatalogSource.BUNDLED, "file://${assets.path}/", false, null, RemoteConfig.defaults())
        return CatalogUi(state, online, null, "de", DiscoverBuilder.build(catalog, now, "de", offline = !online), now)
    }

    private fun shot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent { TrueGamesTheme(dark = true) { androidx.compose.material3.Surface { content() } } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test fun discover() = shot("discover") { DiscoverScreen(ui(), {}, {}) }
    @Test fun discoverOffline() = shot("discover-offline") { DiscoverScreen(ui(online = false), {}, {}) }

    /** The bundled catalog has one game per category; copies fill the rails as in the live catalog. */
    private fun manyGames(section: String? = null): CatalogUi {
        val base = ui()
        val catalog = base.state.catalog.let { c ->
            c.copy(entries = c.entries.flatMap { e -> (1..5).map { n -> if (n == 1) e else e.copy(id = "${e.id}-$n", title = io.github.byoernn.truegames.model.LocText("${e.title.de} $n"), featured = false) } })
        }
        return base.copy(state = base.state.copy(catalog = catalog), section = section, discover = DiscoverBuilder.build(catalog, base.now, "de"))
    }

    @Test fun discoverTiles() = shot("discover-tiles") { DiscoverScreen(manyGames(), {}, {}) }
    @Test fun discoverList() = shot("discover-list") { DiscoverScreen(manyGames(), {}, {}, GamesLayout.LIST) }
    @Test fun discoverSection() = shot("discover-section") { DiscoverScreen(manyGames("cat:denken"), {}, {}) }
    @Test fun discoverSectionList() = shot("discover-section-list") { DiscoverScreen(manyGames("new"), {}, {}, GamesLayout.LIST) }
    @Config(fontScale = 2.0f)
    @Test fun discoverTilesLargeFont() = shot("discover-tiles-font200") { DiscoverScreen(manyGames(), {}, {}) }
    @Config(fontScale = 2.0f)
    @Test fun discoverListLargeFont() = shot("discover-list-font200") { DiscoverScreen(manyGames(), {}, {}, GamesLayout.LIST) }

    @Test fun headingOpensSection_backReturns_layoutSwitches() {
        var section by mutableStateOf<String?>(null)
        var layout by mutableStateOf(GamesLayout.TILES)
        lateinit var back: androidx.activity.OnBackPressedDispatcher
        compose.setContent {
            back = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            TrueGamesTheme(dark = true) { DiscoverScreen(manyGames(section), { section = it }, {}, layout, { layout = it }) }
        }
        val list = compose.onAllNodes(hasScrollAction())[0]
        list.performScrollToNode(hasText("Denken & Puzzle") and hasText("Alle 5"))
        compose.onNode(hasText("Denken & Puzzle") and hasText("Alle 5")).performClick()
        compose.waitForIdle()
        check(section == "cat:denken")
        compose.onNodeWithText("5 Spiele").assertIsDisplayed()
        compose.onNode(hasContentDescription("Als Liste anzeigen")).performClick()
        compose.waitForIdle()
        check(layout == GamesLayout.LIST)
        compose.onNode(hasContentDescription("Als Kacheln anzeigen")).assertIsDisplayed()
        compose.runOnUiThread { back.onBackPressed() }
        compose.waitForIdle()
        check(section == null)
    }

    @Test fun detail() = shot("detail-querschlaeger") { DetailScreen(ui(), "querschlaeger", {}, {}) }
    @Test fun gallery() {
        val u = ui()
        shot("gallery-polimetris") { GalleryContent(u.entry("polimetris")!!.screenshots.map { u.state.imageUrl(it) }, "Polimetris", 0, {}) }
    }

    @Test fun tapScreenshotOpensGalleryAndSwipes() {
        compose.setContent { TrueGamesTheme(dark = true) { androidx.compose.material3.Surface { DetailScreen(ui(), "polimetris", {}, {}) } } }
        val first = hasContentDescription("Bildschirmfoto 1 von Polimetris")
        compose.onAllNodes(hasScrollAction())[0].performScrollToNode(first)
        compose.onNode(first).performClick()
        compose.onNodeWithText("1 / 3").assertIsDisplayed()
        compose.onAllNodes(first).onLast().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.onNodeWithText("2 / 3").assertIsDisplayed()
        compose.onNode(hasContentDescription("Schließen")).performClick()
        compose.waitForIdle()
        check(compose.onAllNodes(hasContentDescription("Bild 2 von 3")).fetchSemanticsNodes().isEmpty())
    }
    @Test fun search() = shot("search") { SearchScreen(ui(), emptyList(), { null }, {}, {}, {}) }

    private fun icon(id: String) = ui().state.catalog.entries.first { it.id == id }.icon

    private fun libraryEntries(): List<LibraryEntry> {
        val day = 86_400_000L
        val now = System.currentTimeMillis()
        return listOf(
            LibraryEntry("cat-querschlaeger", "querschlaeger", EntrySource.CATALOG, LibraryType.WEB, "Querschläger", icon("querschlaeger"),
                addedAt = now - 9 * day, lastPlayedAt = now - 3_600_000, totalActiveMs = 47 * 60_000, launchCount = 6, isFavorite = true),
            LibraryEntry("cat-stack-td", "stack-td", EntrySource.CATALOG, LibraryType.WEB, "Stack & Siege", icon("stack-td"),
                addedAt = now - 5 * day, lastPlayedAt = now - 2 * day, totalActiveMs = 125 * 60_000, launchCount = 4),
            LibraryEntry("url-1", null, EntrySource.USER_URL, LibraryType.PWA, "Mein Sudoku", url = "https://example.org/sudoku", addedAt = now - day),
            LibraryEntry("app-1", null, EntrySource.USER_APP, LibraryType.ANDROID, "Schach", packageName = "com.example.chess",
                addedAt = now - 2 * day, state = LibraryState.NOT_INSTALLED),
        )
    }

    private fun libraryUi(): LibraryUi {
        val all = libraryEntries()
        val state = ui().state
        return LibraryUi(loaded = true, total = all.size, continuePlaying = LibrarySelection.continuePlaying(all),
            items = LibrarySelection.apply(all, LibraryFilter.ALL, LibrarySort.LAST_PLAYED),
            progress = mapOf("cat-querschlaeger" to GameProgressRow("cat-querschlaeger", "{}", 4, 12, 0)),
            iconUrl = { e -> e.iconUri?.let { if (e.source == EntrySource.CATALOG) state.imageUrl(it) else null } })
    }

    private val noActions = LibraryActions({}, {}, {}, {}, {}, {})

    @Test fun library() = shot("library") { LibraryScreen(libraryUi(), noActions, {}, {}, { _, _ -> }, {}, {}, {}) }
    @Test fun libraryList() = shot("library-list") { LibraryScreen(libraryUi(), noActions, {}, {}, { _, _ -> }, {}, {}, {}, GamesLayout.LIST) }
    @Config(fontScale = 2.0f)
    @Test fun libraryListLargeFont() = shot("library-list-font200") { LibraryScreen(libraryUi(), noActions, {}, {}, { _, _ -> }, {}, {}, {}, GamesLayout.LIST) }

    @Test fun librarySwitchesToList_rowPlaysAndOpensMenu() {
        var layout by mutableStateOf(GamesLayout.TILES)
        val played = mutableListOf<String>()
        compose.setContent {
            TrueGamesTheme(dark = true) {
                LibraryScreen(libraryUi(), LibraryActions({ played += it.id }, {}, {}, {}, {}, {}), {}, {}, { _, _ -> }, {}, {}, {}, layout, { layout = it })
            }
        }
        compose.onNode(hasContentDescription("Als Liste anzeigen")).performClick()
        compose.waitForIdle()
        check(layout == GamesLayout.LIST)
        compose.onNode(hasTestTag("library_row") and hasText("Stack & Siege")).performClick()
        check(played == listOf("cat-stack-td"))
        compose.onNode(hasContentDescription("Optionen", substring = true) and hasContentDescription("Mein Sudoku", substring = true) and hasClickAction() and !hasTestTag("library_row")).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Entfernen", substring = true).assertIsDisplayed()
        compose.onNode(hasContentDescription("Als Kacheln anzeigen")).assertExists()
    }

    @Test fun libraryEmpty() = shot("library-empty") { LibraryScreen(LibraryUi(loaded = true), noActions, {}, {}, { _, _ -> }, {}, {}, {}) }
    @Test fun searchResults() = shot("search-results") {
        SearchScreen(ui(), libraryEntries(), libraryUi().iconUrl, {}, {}, {}, initialQuery = "s")
    }
    @Test fun addLink() = shot("add-link") {
        AddLinkScreen(
            LinkForm(url = "https://example.org/sudoku/", name = "Sudoku", phase = LinkPhase.MANIFEST, type = LibraryType.PWA),
            "de", {}, {}, {}, {}, {}, {}, {}, {}, {}, {},
        )
    }
    @Test fun onboarding() = shot("onboarding") { OnboardingScreen {} }
    @Test fun legal() = shot("legal-privacy") { LegalScreen(LegalDoc.PRIVACY, "de", {}) }
    @Test fun settingsFull() = shot("settings-full") {
        SettingsScreen(ui(), false, onRefresh = { RefreshResult.Skipped }, data = {
            AppAchievementsCard(AppAchievement.entries.mapIndexed { i, a -> AppAchievementUi(a, if (i % 3 == 0) java.time.Instant.EPOCH else null) }, false)
            LegalCard {}
        })
    }
    @Test fun detailWithProgress() = shot("detail-progress") {
        val json = """{"v":1,"xp":1840,"level":7,"levelTitle":{"de":"Leutnant"},"achievements":[
            {"id":"w10","title":{"de":"Erreiche Welle 10"},"unlockedAt":"2026-12-20T18:12:00Z"},
            {"id":"w20","title":{"de":"Erreiche Welle 20"},"unlockedAt":null}],
            "stats":{"bestWave":{"label":{"de":"Beste Welle"},"value":23}}}"""
        DetailScreen(ui(), "querschlaeger", {}, {}, progress = ProgressFile.parse(json, java.time.Instant.parse("2026-12-21T12:00:00Z")))
    }

    @Config(qualifiers = "+w411dp-h891dp", fontScale = 2.0f)
    @Test fun libraryLargeFont() = shot("library-font200") { LibraryScreen(libraryUi(), noActions, {}, {}, { _, _ -> }, {}, {}, {}) }

    @Config(fontScale = 2.0f)
    @Test fun detailLargeFont() = shot("detail-font200") { DetailScreen(ui(), "querschlaeger", {}, {}) }

    @Test fun addApp() = shot("add-app") {
        AddAppScreen(listOf(
            InstalledApp("a.chess", "Schach", true, false), InstalledApp("a.sudoku", "Sudoku Klassik", true, true),
            InstalledApp("a.notes", "Notizen", false, false),
        ), {}, {})
    }
    @Test fun parentalSetup() = shot("parental-setup") { ParentalScreen(ParentalUi(catalogMaxAge = 12), ParentalActions(), {}) }
    @Test fun parentalUnlock() = shot("parental-unlock") {
        ParentalScreen(ParentalUi(ParentalState.Active(ParentalSettings(6)), error = io.github.byoernn.truegames.ui.parental.ParentalError.Wrong), ParentalActions(), {})
    }
    @Test fun parentalManage() = shot("parental-manage") {
        val games = ui().state.catalog.entries.map { ParentalItem("cat-${it.id}", it.title.get("de"), it.ageRating.usk, it.ageRating.usk <= 6) }
        ParentalScreen(ParentalUi(ParentalState.Active(ParentalSettings(6)), unlocked = true, items = games, catalogMaxAge = 12), ParentalActions(), {})
    }
    @Config(fontScale = 2.0f)
    @Test fun parentalUnlockLargeFont() = shot("parental-unlock-font200") { ParentalScreen(ParentalUi(ParentalState.Active(ParentalSettings(6))), ParentalActions(), {}) }

    @Test fun settings() = shot("settings") { SettingsScreen(ui(), false, onRefresh = { RefreshResult.Skipped }) }
}

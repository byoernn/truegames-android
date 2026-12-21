package io.github.byoernn.truegames.screens

import androidx.compose.runtime.Composable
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
import io.github.byoernn.truegames.data.library.EntrySource
import io.github.byoernn.truegames.data.library.GameProgressRow
import io.github.byoernn.truegames.data.library.LibraryEntry
import io.github.byoernn.truegames.data.library.LibraryType
import io.github.byoernn.truegames.model.DiscoverBuilder
import io.github.byoernn.truegames.model.ProgressFile
import io.github.byoernn.truegames.ui.CatalogUi
import io.github.byoernn.truegames.ui.detail.DetailScreen
import io.github.byoernn.truegames.ui.discover.DiscoverScreen
import io.github.byoernn.truegames.ui.library.LibraryActions
import io.github.byoernn.truegames.ui.library.LibraryFilter
import io.github.byoernn.truegames.ui.library.LibraryScreen
import io.github.byoernn.truegames.ui.library.LibrarySelection
import io.github.byoernn.truegames.ui.library.LibrarySort
import io.github.byoernn.truegames.ui.library.LibraryUi
import io.github.byoernn.truegames.ui.add.AddLinkScreen
import io.github.byoernn.truegames.ui.add.LinkForm
import io.github.byoernn.truegames.ui.add.LinkPhase
import io.github.byoernn.truegames.ui.onboarding.OnboardingScreen
import io.github.byoernn.truegames.ui.theme.TrueGamesTheme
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
 * Play Store phone screenshots, 1080×1920 (9:16), written into fastlane/metadata.
 * Run: ./gradlew :app:recordRoborazziPlayDebug --tests '*StoreScreenshot*'
 */
abstract class StoreScreenshots(private val lang: String, private val locale: String) {
    @get:Rule val compose = createComposeRule()
    private val assets = File("src/main/assets/catalog").absoluteFile
    private val now = Instant.parse("2026-12-21T12:00:00Z")

    @Before fun images() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        SingletonImageLoader.setUnsafe(ImageLoader.Builder(ctx).coroutineContext(Dispatchers.Unconfined).build())
    }

    private fun ui(): CatalogUi {
        val catalog = CatalogAcceptance.parseBundled(File(assets, "catalog.v1.json").readBytes())
        val state = CatalogState(catalog, CatalogSource.BUNDLED, "file://${assets.path}/", false, null, RemoteConfig.defaults())
        return CatalogUi(state, true, null, lang, DiscoverBuilder.build(catalog, now, lang, offline = false), now)
    }

    private fun shot(name: String, content: @Composable () -> Unit) {
        compose.setContent { TrueGamesTheme(dark = true) { androidx.compose.material3.Surface { content() } } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("../fastlane/metadata/android/$locale/images/phoneScreenshots/$name.png")
    }

    private fun library(): LibraryUi {
        val u = ui()
        val h = 3_600_000L
        val t = System.currentTimeMillis()
        fun cat(id: String, played: Long?, ms: Long, fav: Boolean = false): LibraryEntry {
            val c = u.state.catalog.entries.first { it.id == id }
            return LibraryEntry("cat-$id", id, EntrySource.CATALOG, LibraryType.PWA, c.title.get(lang), c.icon, addedAt = t - 48 * h,
                lastPlayedAt = played, totalActiveMs = ms, launchCount = if (played != null) 3 else 0, isFavorite = fav)
        }
        val all = listOf(
            cat("querschlaeger", t - h, 47 * 60_000, fav = true),
            cat("polimetris", t - 3 * h, 82 * 60_000),
            cat("stack-td", t - 30 * h, 125 * 60_000),
            LibraryEntry("url-1", null, EntrySource.USER_URL, LibraryType.PWA, if (lang == "en") "My sudoku" else "Mein Sudoku",
                url = "https://example.org/sudoku", addedAt = t - 24 * h),
        )
        return LibraryUi(loaded = true, total = all.size, continuePlaying = LibrarySelection.continuePlaying(all),
            items = LibrarySelection.apply(all, LibraryFilter.ALL, LibrarySort.LAST_PLAYED),
            progress = mapOf("cat-querschlaeger" to GameProgressRow("cat-querschlaeger", "{}", 4, 12, 0),
                "cat-polimetris" to GameProgressRow("cat-polimetris", "{}", 6, 11, 0)),
            iconUrl = { e -> e.iconUri?.let { if (e.source == EntrySource.CATALOG) u.state.imageUrl(it) else null } })
    }

    private val progress get() = ProgressFile.parse("""{"v":1,"xp":340,"level":4,"levelTitle":{"de":"Formenkenner","en":"Shape expert"},
        "achievements":[{"id":"a","title":{"de":"A"},"unlockedAt":"2026-12-20T10:00:00Z"},{"id":"b","title":{"de":"B"},"unlockedAt":"2026-12-20T11:00:00Z"},
        {"id":"c","title":{"de":"C"},"unlockedAt":null}],"stats":{"best":{"label":{"de":"Bestwert","en":"Best score"},"value":12840}}}""", now)

    @Test fun s1Discover() = shot("1_discover") { DiscoverScreen(ui(), {}, {}) }
    @Test fun s2Detail() = shot("2_detail") { DetailScreen(ui(), "polimetris", {}, {}, progress = progress) }
    @Test fun s3Library() = shot("3_library") { LibraryScreen(library(), LibraryActions({}, {}, {}, {}, {}, {}), {}, {}, { _, _ -> }, {}, {}, {}) }
    @Test fun s4AddLink() = shot("4_add_link") {
        AddLinkScreen(
            LinkForm(url = "https://example.org/sudoku/", name = if (lang == "en") "My sudoku" else "Mein Sudoku", phase = LinkPhase.MANIFEST, type = LibraryType.PWA),
            lang, {}, {}, {}, {}, {}, {}, {}, {}, {}, {},
        )
    }
    @Test fun s5Promise() = shot("5_promise") { OnboardingScreen {} }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "de-w360dp-h640dp-night-xxhdpi")
class StoreScreenshotDeTest : StoreScreenshots("de", "de-DE")

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-w360dp-h640dp-night-xxhdpi")
class StoreScreenshotEnTest : StoreScreenshots("en", "en-US")

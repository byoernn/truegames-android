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
import io.github.byoernn.truegames.ui.discover.DiscoverScreen
import io.github.byoernn.truegames.ui.search.SearchScreen
import io.github.byoernn.truegames.ui.settings.SettingsScreen
import io.github.byoernn.truegames.data.catalog.RefreshResult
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
 * Renders the main screens with the bundled catalog (no emulator needed).
 * Images land in app/build/outputs/roborazzi. Run: ./gradlew :app:recordRoborazziPlayDebug
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-night-xxhdpi")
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
    @Test fun detail() = shot("detail-querschlaeger") { DetailScreen(ui(), "querschlaeger", {}, {}) }
    @Test fun search() = shot("search") { SearchScreen(ui(), {}) }
    @Test fun settings() = shot("settings") { SettingsScreen(ui(), false) { RefreshResult.Skipped } }
}

package io.github.byoernn.truegames.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.google.common.truth.Truth.assertThat
import io.github.byoernn.truegames.update.AvailableUpdate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Status bar of 40 dp (density 1): neither the title nor the update banner may lie under it. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h800dp-mdpi")
class TopBandsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val update = AvailableUpdate("9.9.9", "https://github.com/x.apk", "https://github.com/x", "")

    private fun show(update: AvailableUpdate?, onLater: () -> Unit = {}) {
        rule.activity.runOnUiThread { WindowCompat.setDecorFitsSystemWindows(rule.activity.window, false) }
        rule.setContent {
            Scaffold(topBar = { TopBands(diag = {}, update = update, onLater = onLater) }) { padding ->
                Text("TrueGames", Modifier.padding(padding).testTag("title"))
            }
        }
        rule.runOnIdle {
            val bars = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 40, 0, 0)).build()
            ViewCompat.dispatchApplyWindowInsets(rule.activity.window.decorView, bars)
        }
        rule.waitForIdle()
    }

    @Test fun titleBelowStatusBarWithoutBanner() {
        show(null)
        assertThat(rule.onNodeWithTag("title").getUnclippedBoundsInRoot().top).isAtLeast(40.dp)
    }

    @Test fun updateBannerBelowStatusBarAndUsable() {
        var later = false
        show(update) { later = true }
        val download = rule.onNodeWithText(rule.activity.getString(io.github.byoernn.truegames.R.string.update_download))
        download.assertHasClickAction()
        assertThat(download.getUnclippedBoundsInRoot().top).isAtLeast(40.dp)
        assertThat(rule.onNodeWithTag("title").getUnclippedBoundsInRoot().top).isGreaterThan(download.getUnclippedBoundsInRoot().top)
        rule.onNodeWithText(rule.activity.getString(io.github.byoernn.truegames.R.string.update_later)).performClick()
        assertThat(later).isTrue()
    }
}

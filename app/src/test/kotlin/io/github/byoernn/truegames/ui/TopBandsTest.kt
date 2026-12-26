package io.github.byoernn.truegames.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import io.github.byoernn.truegames.update.UpdateAction
import io.github.byoernn.truegames.update.UpdateDownload
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Status bar of 40 dp (density 1): neither the title nor the update banner may lie under it. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w400dp-h800dp-mdpi")
class TopBandsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val update = AvailableUpdate("9.9.9", "https://github.com/x.apk", "https://github.com/x", "")

    private fun show(update: AvailableUpdate?, onLater: () -> Unit = {}) {
        rule.activity.runOnUiThread { WindowCompat.setDecorFitsSystemWindows(rule.activity.window, false) }
        rule.setContent {
            Scaffold(topBar = { TopBands(diag = {}, update = update, onLater = onLater, updateAction = { UpdateAction(it, UpdateDownload.Idle, {}, {}, {}) }) }) { padding ->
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

    @Test fun failedDownloadCanBeRepeatedAndFinishedOneInstalled() {
        var state by mutableStateOf<UpdateDownload>(UpdateDownload.Failed)
        val done = mutableListOf<String>()
        val u = update.copy(sha256 = "a", size = 1)
        rule.setContent { UpdateAction(u, state, { done += "load" }, { done += "install" }, { done += "browser" }) }
        rule.onNodeWithText(rule.activity.getString(io.github.byoernn.truegames.R.string.update_retry)).performClick()
        state = UpdateDownload.Ready(File("x.apk"))
        rule.onNodeWithText(rule.activity.getString(io.github.byoernn.truegames.R.string.update_install)).performClick()
        assertThat(done).containsExactly("load", "install").inOrder()
    }
}

package io.github.byoernn.truegames.player

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.ui.test.junit4.createComposeRule
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import io.github.byoernn.truegames.player.PlayerStateMachine.Phase

/**
 * Regression (0.3.0 log): the game view was embedded without a size, so the WebView stayed 0 px and
 * canvas games showed only black – with the load deferral of 0.3.0 nothing loaded at all.
 */
@RunWith(RobolectricTestRunner::class)
class PlayerLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun gameViewFillsTheScreen() {
        lateinit var host: FrameLayout
        lateinit var inner: View
        var rootWidth = 0
        var rootHeight = 0
        compose.setContent {
            val ctx = androidx.compose.ui.platform.LocalContext.current
            host = androidx.compose.runtime.remember {
                FrameLayout(ctx).also { h ->
                    inner = ContentSizedView(ctx)
                    h.addView(inner, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                }
            }
            val view = androidx.compose.ui.platform.LocalView.current
            rootWidth = view.width; rootHeight = view.height
            PlayerScreen(
                title = "Test", phase = Phase.PLAYING, slowLoad = false, showHome = false, canReport = false,
                pendingExternal = null, reportOpen = false, game = host,
                onHandle = {}, onResume = {}, onReload = {}, onHome = {}, onReport = {}, onReportSend = {},
                onReportDismiss = {}, onQuit = {}, onCancelLoad = {}, onRetry = {}, onOpenInBrowser = {},
                onConfirmExternal = {}, onDismissExternal = {},
            )
        }
        compose.waitForIdle()
        val root = host.rootView
        assertThat(inner.width).isGreaterThan(0)
        assertThat(inner.height).isGreaterThan(0)
        assertThat(inner.width).isEqualTo(root.width)
        assertThat(inner.height).isEqualTo(root.height)
    }

    /** Behaves like a WebView before its page is loaded: under AT_MOST it reports its (empty) content size. */
    private class ContentSizedView(ctx: android.content.Context) : View(ctx) {
        override fun onMeasure(w: Int, h: Int) {
            fun size(spec: Int) = if (View.MeasureSpec.getMode(spec) == View.MeasureSpec.EXACTLY) View.MeasureSpec.getSize(spec) else 0
            setMeasuredDimension(size(w), size(h))
        }
    }
}

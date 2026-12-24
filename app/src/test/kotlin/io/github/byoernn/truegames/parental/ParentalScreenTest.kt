package io.github.byoernn.truegames.parental

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.google.common.truth.Truth.assertThat
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.model.ParentalSettings
import io.github.byoernn.truegames.model.ParentalState
import io.github.byoernn.truegames.ui.library.LibraryActions
import io.github.byoernn.truegames.ui.library.LibraryScreen
import io.github.byoernn.truegames.ui.library.LibraryUi
import io.github.byoernn.truegames.ui.parental.LocalRestricted
import io.github.byoernn.truegames.ui.parental.ParentalActions
import io.github.byoernn.truegames.ui.parental.ParentalItem
import io.github.byoernn.truegames.ui.parental.ParentalScreen
import io.github.byoernn.truegames.ui.parental.ParentalUi
import io.github.byoernn.truegames.ui.parental.waitText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-w411dp-h891dp")
class ParentalScreenTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private fun text(id: Int, vararg args: Any) = rule.activity.getString(id, *args)
    private fun type(label: Int, value: String) = rule.onNodeWithText(text(label)).performScrollTo().performTextInput(value)

    @Test fun setupNeedsTwoEqualPinsThatAreNotSimple() {
        var enabled: Pair<String, Int>? = null
        rule.setContent { ParentalScreen(ParentalUi(catalogMaxAge = 12), ParentalActions(enable = { p, a -> enabled = p to a }), {}) }
        rule.onNodeWithText(text(R.string.parental_level_note, 12)).assertExists() // next to USK 16
        rule.onNodeWithText(text(R.string.parental_level_n, 12)).performClick()
        val button = rule.onNodeWithTag("new_pin_button").performScrollTo()
        button.assertIsNotEnabled()
        type(R.string.parental_pin_new, "482915")
        type(R.string.parental_pin_again, "482916")
        button.assertIsNotEnabled()
        rule.onNodeWithText(text(R.string.parental_pin_differs)).assertExists()
        rule.onNodeWithText(text(R.string.parental_pin_again)).performScrollTo().performTextReplacement("482915")
        button.performScrollTo().assertIsEnabled().performClick()
        assertThat(enabled).isEqualTo("482915" to 12)
    }

    @Test fun lockedAreaShowsNoGames() {
        rule.setContent { ParentalScreen(ParentalUi(ParentalState.Active(ParentalSettings(0)), items = listOf(ParentalItem("cat-x", "Geheimspiel", 12, false))), ParentalActions(), {}) }
        rule.onNodeWithText("Geheimspiel").assertDoesNotExist()
        rule.onNodeWithText(text(R.string.parental_unlock)).assertExists()
    }

    @Test fun parentsAllowOneGame() {
        var choice: Pair<String, Boolean>? = null
        rule.setContent {
            ParentalScreen(ParentalUi(ParentalState.Active(ParentalSettings(0)), unlocked = true, items = listOf(ParentalItem("cat-x", "Geheimspiel", 12, false))),
                ParentalActions(setAllowed = { i, on -> choice = i.libraryId to on }), {})
        }
        rule.onNodeWithText("Geheimspiel").performScrollTo().performClick()
        assertThat(choice).isEqualTo("cat-x" to true)
    }

    @Test fun restrictedLibraryOffersNoAdding() {
        rule.setContent {
            CompositionLocalProvider(LocalRestricted provides true) {
                LibraryScreen(LibraryUi(loaded = true), LibraryActions({}, {}, {}, {}, {}, {}), {}, {}, { _, _ -> }, {}, {}, {})
            }
        }
        rule.onNodeWithText(text(R.string.add_link)).assertDoesNotExist()
        rule.onNodeWithText(text(R.string.add_app)).assertDoesNotExist()
    }

    @Test fun waitIsShownInMinutes() {
        assertThat(waitText(30_000)).isEqualTo("0:30")
        assertThat(waitText(299_001)).isEqualTo("5:00")
    }
}

package io.github.byoernn.truegames.parental

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.google.common.truth.Truth.assertThat
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.model.ParentalSettings
import io.github.byoernn.truegames.model.ParentalState
import io.github.byoernn.truegames.ui.library.LibraryActions
import io.github.byoernn.truegames.ui.library.LibraryScreen
import io.github.byoernn.truegames.ui.library.LibraryUi
import io.github.byoernn.truegames.ui.parental.LocalRestricted
import io.github.byoernn.truegames.ui.parental.LockOnLeave
import io.github.byoernn.truegames.ui.parental.ParentalActions
import io.github.byoernn.truegames.ui.parental.ParentalError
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
    private fun pin(value: String) = value.forEach { rule.onNodeWithTag("pin").performTextInput(it.toString()) }
    private fun see(id: Int) = rule.onNodeWithText(text(id)).assertExists()
    private fun click(id: Int) = rule.onNodeWithText(text(id)).performScrollTo().performClick()
    private val active = ParentalState.Active(ParentalSettings(0))

    @Test fun setupLeadsFromAgeToPinToRepeatWithoutFurtherButtons() {
        val enabled = mutableListOf<Pair<String, Int>>()
        rule.setContent { ParentalScreen(ParentalUi(catalogMaxAge = 12), ParentalActions(enable = { p, a -> enabled += p to a }), {}) }
        rule.onNodeWithText(text(R.string.parental_level_note, 12)).assertExists() // next to USK 16
        rule.onNodeWithText(text(R.string.parental_level_n, 12)).performClick()
        click(R.string.parental_next)
        rule.onNodeWithTag("pin").assertIsFocused()
        pin("123456"); see(R.string.parental_pin_simple); see(R.string.parental_pin_new)
        pin("482915"); see(R.string.parental_pin_again)
        rule.onNodeWithTag("pin").assertIsFocused()
        pin("482916"); see(R.string.parental_pin_differs); see(R.string.parental_pin_again)
        assertThat(enabled).isEmpty()
        pin("482915")
        assertThat(enabled).containsExactly("482915" to 12)
    }

    @Test fun lastDigitUnlocksAndAWrongPinCanBeTypedAgainAtOnce() {
        var ui by mutableStateOf(ParentalUi(active))
        val tries = mutableListOf<String>()
        rule.setContent { ParentalScreen(ui, ParentalActions(unlock = { tries += it; ui = ui.copy(error = ParentalError.Wrong) }), {}) }
        rule.onNodeWithTag("pin").assertIsFocused()
        pin("11111")
        rule.onNodeWithTag("pin").performImeAction() // too short: nothing happens
        assertThat(tries).isEmpty()
        pin("1"); see(R.string.parental_wrong)
        pin("482915")
        assertThat(tries).containsExactly("111111", "482915").inOrder()
    }

    @Test fun forgottenPinAsksForCodeThenPinAndReturnsToAWrongCode() {
        var ui by mutableStateOf(ParentalUi(active))
        val calls = mutableListOf<Pair<String, String>>()
        rule.setContent { ParentalScreen(ui, ParentalActions(recover = { c, p -> calls += c to p; ui = ui.copy(error = ParentalError.Wrong) }), {}) }
        click(R.string.parental_forgotten)
        rule.onNodeWithText(text(R.string.parental_code)).performTextInput("ABCD")
        rule.onNodeWithText(text(R.string.parental_code)).performImeAction()
        pin("482915"); pin("482915")
        assertThat(calls).containsExactly("ABCD" to "482915")
        see(R.string.parental_code); see(R.string.parental_wrong)
    }

    @Test fun changedPinLeadsBackToTheList() {
        var ui by mutableStateOf(ParentalUi(active, unlocked = true))
        var left = false
        rule.setContent { ParentalScreen(ui, ParentalActions(changePin = { ui = ui.copy(pinChanged = true) }, clearError = { ui = ui.copy(pinChanged = false) }), { left = true }) }
        click(R.string.parental_change_pin)
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() } // one step back, not out
        see(R.string.parental_level); assertThat(left).isFalse()
        click(R.string.parental_change_pin)
        pin("482915"); pin("482915")
        see(R.string.parental_pin_changed); see(R.string.parental_level)
    }

    @Test fun leavingLocksUnlessKeptOpen() {
        var inside by mutableStateOf<Boolean?>(null)
        var stayOpen by mutableStateOf(false)
        val left = mutableListOf<Boolean>()
        rule.setContent { LockOnLeave(inside, stayOpen) { left += it; stayOpen = false } }
        fun go(to: Boolean) { inside = to; rule.waitForIdle() }
        go(false); assertThat(left).isEmpty()
        go(true); assertThat(left).isEmpty()
        go(false); assertThat(left).containsExactly(true)
        go(true); stayOpen = true; go(false)
        go(true); go(false) // the exception counts once
        assertThat(left).containsExactly(true, false, true).inOrder()
    }

    @Test fun keepingOpenIsAnExplicitChoice() {
        var kept = false
        rule.setContent { ParentalScreen(ParentalUi(active, unlocked = true), ParentalActions(), {}, onStayOpen = { kept = true }) }
        click(R.string.parental_stay_open)
        assertThat(kept).isTrue()
    }

    @Test fun lockedAreaShowsNoGames() {
        rule.setContent { ParentalScreen(ParentalUi(ParentalState.Active(ParentalSettings(0)), items = listOf(ParentalItem("cat-x", "Geheimspiel", 12, false))), ParentalActions(), {}) }
        rule.onNodeWithText("Geheimspiel").assertDoesNotExist()
        see(R.string.parental_unlock_title)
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

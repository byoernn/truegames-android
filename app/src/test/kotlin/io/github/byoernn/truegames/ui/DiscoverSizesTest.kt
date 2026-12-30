package io.github.byoernn.truegames.ui

import com.google.common.truth.Truth.assertWithMessage
import io.github.byoernn.truegames.ui.discover.DiscoverSizes
import org.junit.Test

class DiscoverSizesTest {
    /** The bug: with 200 dp cards, a 432 dp screen ended exactly after the second card. */
    @Test fun nextCardIsAlwaysCutOff() {
        for (screen in 280..1400) for (font in listOf(1f, 1.15f, 1.3f, 1.5f, 2f)) {
            val card = DiscoverSizes.railCardWidth(screen.toFloat(), font)
            // Rest of the screen after all whole cards and their gaps, as a share of one card.
            val visiblePart = (screen - DiscoverSizes.MARGIN) % (card + DiscoverSizes.GAP) / card
            assertWithMessage("$screen dp, Schrift $font").that(visiblePart).isWithin(0.01f).of(DiscoverSizes.PEEK)
            assertWithMessage("$screen dp, Schrift $font").that(card).isAtLeast(120f)
        }
    }

    @Test fun phonesShowTwoColumns_largeFontOne() {
        for (screen in listOf(360f, 411f, 432f)) {
            assertWithMessage("$screen").that(DiscoverSizes.gridColumns(screen, 1f)).isEqualTo(2)
            assertWithMessage("$screen").that(DiscoverSizes.gridColumns(screen, 2f)).isEqualTo(1)
        }
    }
}

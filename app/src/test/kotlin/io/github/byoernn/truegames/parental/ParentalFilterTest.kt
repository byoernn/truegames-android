package io.github.byoernn.truegames.parental

import com.google.common.truth.Truth.assertThat
import io.github.byoernn.truegames.data.catalog.CatalogAcceptance
import io.github.byoernn.truegames.data.catalog.CatalogSource
import io.github.byoernn.truegames.data.catalog.CatalogState
import io.github.byoernn.truegames.data.config.RemoteConfig
import io.github.byoernn.truegames.data.library.EntrySource
import io.github.byoernn.truegames.data.library.LibraryEntry
import io.github.byoernn.truegames.data.library.LibraryType
import io.github.byoernn.truegames.data.library.OpenMode
import io.github.byoernn.truegames.model.ParentalSettings
import io.github.byoernn.truegames.model.ParentalState
import io.github.byoernn.truegames.ui.forChild
import org.junit.Test
import java.io.File

class ParentalFilterTest {
    private val state = CatalogState(CatalogAcceptance.parseBundled(File("src/main/assets/catalog/catalog.v1.json").readBytes()),
        CatalogSource.BUNDLED, "", false, null, RemoteConfig.defaults())

    private fun link(url: String, mode: OpenMode = OpenMode.PLAYER) =
        LibraryEntry("url-1", null, EntrySource.USER_URL, LibraryType.WEB, "Link", url = url, openMode = mode, addedAt = 0)

    @Test fun offShowsEverything() = assertThat(state.forChild(ParentalState.Off)).isEqualTo(state)

    @Test fun catalogHoldsOnlyAllowedGamesAndTheirCategories() {
        val all = state.catalog.entries
        for (age in listOf(0, 6, 12, 16)) {
            val seen = state.forChild(ParentalState.Active(ParentalSettings(age))).catalog
            assertThat(seen.entries).containsExactlyElementsIn(all.filter { it.ageRating.usk <= age }).inOrder()
            seen.categories.forEach { c -> assertThat(seen.entries.any { c.id in it.categories }).isTrue() }
        }
        assertThat(all.any { it.ageRating.usk > 0 }).isTrue() // otherwise this test proves nothing
        assertThat(state.forChild(ParentalState.Damaged).catalog.entries).isEmpty()
    }

    @Test fun browserLinksStayBlockedEvenIfAllowed() {
        val active = ParentalState.Active(ParentalSettings(16, allowedIds = setOf("url-1")))
        assertThat(active.allows(link("https://example.org/"), null)).isTrue()
        assertThat(active.allows(link("https://example.org/", OpenMode.CUSTOM_TAB), null)).isFalse()
        assertThat(active.allows(link("http://example.org/"), null)).isFalse()
        assertThat(ParentalState.Off.allows(link("http://example.org/"), null)).isTrue()
    }
}

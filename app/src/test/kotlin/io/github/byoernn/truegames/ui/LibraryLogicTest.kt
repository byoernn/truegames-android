package io.github.byoernn.truegames.ui

import com.google.common.truth.Truth.assertThat
import io.github.byoernn.truegames.data.catalog.CatalogAcceptance
import io.github.byoernn.truegames.data.library.EntrySource
import io.github.byoernn.truegames.data.library.LibraryEntry
import io.github.byoernn.truegames.data.library.LibraryType
import io.github.byoernn.truegames.ui.library.LibraryFilter
import io.github.byoernn.truegames.ui.library.LibrarySelection
import io.github.byoernn.truegames.ui.library.LibrarySort
import io.github.byoernn.truegames.ui.search.SearchLogic
import org.junit.Test
import java.io.File
import java.util.Locale

class LibraryLogicTest {
    private fun e(id: String, title: String, played: Long? = null, added: Long = 0, source: EntrySource = EntrySource.CATALOG,
                  type: LibraryType = LibraryType.WEB, fav: Boolean = false, watch: Boolean = false) =
        LibraryEntry(id, if (source == EntrySource.CATALOG) id else null, source, type, title, addedAt = added,
            lastPlayedAt = played, launchCount = if (played != null) 1 else 0, isFavorite = fav, isWatchlisted = watch)

    private val list = listOf(
        e("a", "Äpfel", played = 30, added = 1),
        e("b", "Birne", added = 3, fav = true),
        e("c", "apfelmus", played = 50, added = 2, source = EntrySource.USER_URL),
        e("d", "Dame", added = 4, type = LibraryType.ANDROID, source = EntrySource.USER_APP),
        e("w", "Warten", added = 5, watch = true),
    )

    @Test fun continueOnlyWithSessionsNewestFirstMaxTen() {
        assertThat(LibrarySelection.continuePlaying(list).map { it.id }).containsExactly("c", "a").inOrder()
        val many = (1..15).map { e("x$it", "X$it", played = it.toLong()) }
        assertThat(LibrarySelection.continuePlaying(many)).hasSize(10)
    }

    @Test fun filters() {
        fun ids(f: LibraryFilter) = LibrarySelection.apply(list, f, LibrarySort.ADDED).map { it.id }.toSet()
        assertThat(ids(LibraryFilter.ALL)).containsExactly("a", "b", "c", "d")
        assertThat(ids(LibraryFilter.ANDROID)).containsExactly("d")
        assertThat(ids(LibraryFilter.WEB)).containsExactly("a", "b", "c", "w")
        assertThat(ids(LibraryFilter.FAVORITES)).containsExactly("b")
        assertThat(ids(LibraryFilter.OWN)).containsExactly("c", "d")
        assertThat(ids(LibraryFilter.WATCHLIST)).containsExactly("w")
    }

    @Test fun sortAlphaIgnoresCaseAndUmlauts() {
        val sorted = LibrarySelection.apply(list, LibraryFilter.ALL, LibrarySort.ALPHA, Locale.GERMAN).map { it.title }
        assertThat(sorted.take(2)).containsExactly("apfelmus", "Äpfel")
        assertThat(LibrarySelection.apply(list, LibraryFilter.ALL, LibrarySort.LAST_PLAYED).first().id).isEqualTo("c")
    }

    private val catalog = CatalogAcceptance.parseBundled(File("src/main/assets/catalog/catalog.v1.json").readBytes()).entries

    @Test fun searchFoldsDiacritics() {
        val r = SearchLogic.search("querschlager", emptyList(), catalog, emptyList(), "de")
        assertThat(r.catalog.map { it.id }).contains("querschlaeger")
    }

    @Test fun searchOfflineFindsAllOfflineTitles() {
        val r = SearchLogic.search("offline", emptyList(), catalog, emptyList(), "de")
        assertThat(r.catalog.map { it.id }.toSet()).isEqualTo(catalog.filter { it.offline }.map { it.id }.toSet())
    }

    @Test fun libraryHitsHideCatalogDuplicatesAndBlocked() {
        val lib = listOf(e("cat-querschlaeger", "Querschläger").copy(catalogId = "querschlaeger"))
        val r = SearchLogic.search("QUERSCHLÄGER", lib, catalog, emptyList(), "de")
        assertThat(r.library).hasSize(1)
        assertThat(r.catalog.map { it.id }).doesNotContain("querschlaeger")
        assertThat(SearchLogic.search("stack", emptyList(), catalog, listOf("stack-td"), "de").catalog).isEmpty()
    }

    @Test fun searchIsFastFor500Entries() {
        val big = (1..500).map { e("e$it", "Spiel Nummer $it Über") }
        val start = System.nanoTime()
        repeat(10) { SearchLogic.search("uber 4", big, catalog, emptyList(), "de") }
        assertThat((System.nanoTime() - start) / 10 / 1_000_000).isLessThan(100)
    }
}

package io.github.byoernn.truegames.ui.library

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.byoernn.truegames.data.catalog.CatalogRepository
import io.github.byoernn.truegames.data.library.EntrySource
import io.github.byoernn.truegames.data.library.GameProgressRow
import io.github.byoernn.truegames.data.library.LibraryEntry
import io.github.byoernn.truegames.data.library.LibraryRepository
import io.github.byoernn.truegames.data.library.LibraryType
import io.github.byoernn.truegames.data.parental.ParentalStore
import io.github.byoernn.truegames.parental.allows
import io.github.byoernn.truegames.library.LibrarySync
import io.github.byoernn.truegames.model.CatalogEntry
import io.github.byoernn.truegames.ui.common.GamesLayout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.Collator
import java.util.Locale
import javax.inject.Inject

enum class LibraryFilter { ALL, WEB, ANDROID, FAVORITES, OWN, WATCHLIST }
enum class LibrarySort { LAST_PLAYED, ALPHA, ADDED }

data class LibraryUi(
    val loaded: Boolean = false,
    val total: Int = 0,
    val continuePlaying: List<LibraryEntry> = emptyList(),
    val items: List<LibraryEntry> = emptyList(),
    val filter: LibraryFilter = LibraryFilter.ALL,
    val sort: LibrarySort = LibrarySort.LAST_PLAYED,
    val progress: Map<String, GameProgressRow> = emptyMap(),
    /** Resolves catalog image paths; own links keep their absolute icon URL. */
    val iconUrl: (LibraryEntry) -> String? = { null },
)

/** Pure selection logic of FR-5.2, unit-tested. */
object LibrarySelection {
    fun continuePlaying(all: List<LibraryEntry>): List<LibraryEntry> =
        all.filter { it.lastPlayedAt != null && it.launchCount > 0 }.sortedByDescending { it.lastPlayedAt }.take(10)

    fun apply(all: List<LibraryEntry>, filter: LibraryFilter, sort: LibrarySort, locale: Locale = Locale.getDefault()): List<LibraryEntry> {
        val filtered = all.filter {
            when (filter) {
                LibraryFilter.ALL -> !it.isWatchlisted || it.launchCount > 0
                LibraryFilter.WEB -> it.type != LibraryType.ANDROID
                LibraryFilter.ANDROID -> it.type == LibraryType.ANDROID
                LibraryFilter.FAVORITES -> it.isFavorite
                LibraryFilter.OWN -> it.source != EntrySource.CATALOG
                LibraryFilter.WATCHLIST -> it.isWatchlisted
            }
        }
        val collator = Collator.getInstance(locale).apply { strength = Collator.PRIMARY }
        return when (sort) {
            LibrarySort.LAST_PLAYED -> filtered.sortedWith(compareByDescending<LibraryEntry> { it.lastPlayedAt ?: 0L }.thenByDescending { it.addedAt })
            LibrarySort.ALPHA -> filtered.sortedWith { a, b -> collator.compare(a.title, b.title) }
            LibrarySort.ADDED -> filtered.sortedByDescending { it.addedAt }
        }
    }
}

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val repository: LibraryRepository,
    catalog: CatalogRepository,
    parental: ParentalStore,
    private val sync: LibrarySync,
    @param:ApplicationContext private val context: Context,
) : ViewModel() {
    private val filter = MutableStateFlow(LibraryFilter.ALL)
    private val sort = MutableStateFlow(LibrarySort.LAST_PLAYED)

    /** Without the entries the parental mode blocks. */
    private val visible = combine(repository.entries, catalog.state, parental.state) { all, cs, p ->
        val usk = cs.catalog.entries.associate { it.id to it.ageRating.usk }
        all.filter { p.allows(it, usk[it.catalogId]) }
    }

    val ui: StateFlow<LibraryUi> = combine(visible, repository.progress, filter, sort, catalog.state) { all, progress, f, s, cs ->
        LibraryUi(
            loaded = true,
            total = all.size,
            continuePlaying = LibrarySelection.continuePlaying(all),
            items = LibrarySelection.apply(all, f, s),
            filter = f, sort = s, progress = progress,
            iconUrl = { e -> e.iconUri?.let { if (e.source == EntrySource.CATALOG) cs.imageUrl(it) else it } },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUi())

    val all: StateFlow<List<LibraryEntry>> = visible.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun toggleWatchlist(entry: CatalogEntry) = viewModelScope.launch { repository.toggleWatchlist(entry, LibrarySync.lang()) }

    private val _layout = MutableStateFlow(GamesLayout.load(context, GamesLayout.Screen.LIBRARY))
    /** Tiles or list in the library; kept across app starts. */
    val layout: StateFlow<GamesLayout> = _layout

    fun setLayout(value: GamesLayout) { _layout.value = value; value.save(context, GamesLayout.Screen.LIBRARY) }

    fun setFilter(f: LibraryFilter) { filter.value = f }
    fun setSort(s: LibrarySort) { sort.value = s }
    fun setFavorite(e: LibraryEntry, value: Boolean) = viewModelScope.launch { repository.setFavorite(e.id, value) }
    fun remove(e: LibraryEntry) = viewModelScope.launch { repository.remove(e.id) }
    fun undoRemove(e: LibraryEntry) = viewModelScope.launch { repository.undoRemove(e.id) }
    fun purge() = viewModelScope.launch { repository.purgeRemoved() }
    fun onResume() = sync.refreshInstalledAsync()
    fun shortcutCreated() = sync.onShortcutCreated()
}

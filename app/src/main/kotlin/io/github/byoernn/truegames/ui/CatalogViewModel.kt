package io.github.byoernn.truegames.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.byoernn.truegames.data.catalog.CatalogRepository
import io.github.byoernn.truegames.data.catalog.CatalogState
import io.github.byoernn.truegames.data.catalog.RefreshResult
import io.github.byoernn.truegames.model.CatalogEntry
import io.github.byoernn.truegames.model.DiscoverBuilder
import io.github.byoernn.truegames.model.DiscoverContent
import io.github.byoernn.truegames.data.parental.ParentalStore
import io.github.byoernn.truegames.model.ParentalState
import io.github.byoernn.truegames.parental.allows
import io.github.byoernn.truegames.sync.Connectivity
import io.github.byoernn.truegames.ui.common.GamesLayout
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.Locale
import javax.inject.Inject

data class CatalogUi(
    val state: CatalogState,
    val online: Boolean,
    /** Selected section ([io.github.byoernn.truegames.model.RailKind.key]), or null for all. */
    val section: String?,
    val lang: String,
    val discover: DiscoverContent,
    val now: Instant,
) {
    fun entry(id: String): CatalogEntry? = state.catalog.entries.firstOrNull { it.id == id && it.id !in state.config.blockedEntryIds }
}

/** The catalog as the child may see it; unchanged while the parental mode is off. */
fun CatalogState.forChild(parental: ParentalState): CatalogState {
    if (parental == ParentalState.Off) return this
    val entries = catalog.entries.filter { parental.allows(it) }
    val used = entries.flatMap { it.categories }.toSet()
    return copy(catalog = catalog.copy(entries = entries, categories = catalog.categories.filter { it.id in used }))
}

@HiltViewModel
class CatalogViewModel @Inject constructor(
    private val repository: CatalogRepository,
    connectivity: Connectivity,
    parental: ParentalStore,
    @param:ApplicationContext private val context: Context,
) : ViewModel() {

    private val section = MutableStateFlow<String?>(null)
    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing

    private fun lang() = if (Locale.getDefault().language == "en") "en" else "de"

    private fun build(full: CatalogState, online: Boolean, section: String?, parental: ParentalState): CatalogUi {
        // Blocked games are gone for every screen, together with categories that would be empty without them.
        val state = full.forChild(parental)
        val now = Instant.now()
        val lang = lang()
        return CatalogUi(
            state = state, online = online, section = section, lang = lang, now = now,
            discover = DiscoverBuilder.build(state.catalog, now, lang, offline = !online, blocked = state.config.blockedEntryIds),
        )
    }

    val ui: StateFlow<CatalogUi> = combine(repository.state, connectivity.online, section, parental.state, ::build)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), build(repository.state.value, connectivity.isOnline(), null, parental.state.value))

    private val _startUpdate = MutableStateFlow<Long?>(null)
    /** Catalog version loaded at this app start, for a short note; null when nothing changed. */
    val startUpdate: StateFlow<Long?> = _startUpdate

    init {
        // At every app start: cheap thanks to ETag (304 when unchanged).
        viewModelScope.launch {
            (repository.refresh(force = true) as? RefreshResult.Updated)?.let { _startUpdate.value = it.version }
        }
    }

    fun startUpdateShown() { _startUpdate.value = null }

    fun selectSection(key: String?) { section.value = key }

    private val _layout = MutableStateFlow(GamesLayout.load(context, GamesLayout.Screen.DISCOVER))
    /** Tiles or list on the discover screen; kept across app starts. */
    val layout: StateFlow<GamesLayout> = _layout

    fun setLayout(value: GamesLayout) { _layout.value = value; value.save(context, GamesLayout.Screen.DISCOVER) }

    suspend fun refreshNow(): RefreshResult {
        _refreshing.value = true
        return try { repository.refresh(force = true) } finally { _refreshing.value = false }
    }
}

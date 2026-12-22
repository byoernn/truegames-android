package io.github.byoernn.truegames.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.byoernn.truegames.data.catalog.CatalogRepository
import io.github.byoernn.truegames.data.catalog.CatalogState
import io.github.byoernn.truegames.data.catalog.RefreshResult
import io.github.byoernn.truegames.model.CatalogEntry
import io.github.byoernn.truegames.model.DiscoverBuilder
import io.github.byoernn.truegames.model.DiscoverContent
import io.github.byoernn.truegames.sync.Connectivity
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
    val category: String?,
    val lang: String,
    val discover: DiscoverContent,
    val now: Instant,
) {
    fun entry(id: String): CatalogEntry? = state.catalog.entries.firstOrNull { it.id == id && it.id !in state.config.blockedEntryIds }
}

@HiltViewModel
class CatalogViewModel @Inject constructor(
    private val repository: CatalogRepository,
    connectivity: Connectivity,
) : ViewModel() {

    private val category = MutableStateFlow<String?>(null)
    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing

    private fun lang() = if (Locale.getDefault().language == "en") "en" else "de"

    private fun build(state: CatalogState, online: Boolean, cat: String?): CatalogUi {
        val now = Instant.now()
        val lang = lang()
        return CatalogUi(
            state = state, online = online, category = cat, lang = lang, now = now,
            discover = DiscoverBuilder.build(state.catalog, now, lang, offline = !online, blocked = state.config.blockedEntryIds, category = cat),
        )
    }

    val ui: StateFlow<CatalogUi> = combine(repository.state, connectivity.online, category, ::build)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), build(repository.state.value, connectivity.isOnline(), null))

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

    fun selectCategory(id: String?) { category.value = id }

    suspend fun refreshNow(): RefreshResult {
        _refreshing.value = true
        return try { repository.refresh(force = true) } finally { _refreshing.value = false }
    }
}

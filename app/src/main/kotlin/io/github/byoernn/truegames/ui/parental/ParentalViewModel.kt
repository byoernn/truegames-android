package io.github.byoernn.truegames.ui.parental

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.byoernn.truegames.data.catalog.CatalogRepository
import io.github.byoernn.truegames.data.library.EntrySource
import io.github.byoernn.truegames.data.library.LibraryRepository
import io.github.byoernn.truegames.data.parental.ParentalStore
import io.github.byoernn.truegames.data.parental.UnlockResult
import io.github.byoernn.truegames.library.LibrarySync
import io.github.byoernn.truegames.model.EntryStatus
import io.github.byoernn.truegames.model.ParentalSettings
import io.github.byoernn.truegames.model.ParentalState
import io.github.byoernn.truegames.parental.allows
import io.github.byoernn.truegames.parental.opensBrowser
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

/** True while the parental mode is on and locked: screens hide adding, importing, sharing and outside links. */
val LocalRestricted = staticCompositionLocalOf { false }

/** One line in the parents' list. */
data class ParentalItem(
    val libraryId: String,
    val title: String,
    /** null for own links and apps. */
    val usk: Int?,
    val allowed: Boolean,
    /** Opens the browser: cannot be allowed. */
    val browser: Boolean = false,
)

sealed interface ParentalError {
    data object Wrong : ParentalError
    data class Wait(val ms: Long) : ParentalError
    data object Storage : ParentalError
}

data class ParentalUi(
    val state: ParentalState = ParentalState.Off,
    val unlocked: Boolean = false,
    val items: List<ParentalItem> = emptyList(),
    /** Highest rating in the catalog, for the note at higher levels. */
    val catalogMaxAge: Int = 0,
    val error: ParentalError? = null,
    /** Shown until the parents confirm that they wrote it down. */
    val newCode: String? = null,
    val busy: Boolean = false,
    val pinChanged: Boolean = false,
) {
    val restricted: Boolean get() = state != ParentalState.Off && !unlocked
}

data class ParentalActions(
    val enable: (pin: String, maxAge: Int) -> Unit = { _, _ -> },
    val unlock: (pin: String) -> Unit = {},
    val recover: (code: String, newPin: String) -> Unit = { _, _ -> },
    val setMaxAge: (Int) -> Unit = {},
    val setAllowLogin: (Boolean) -> Unit = {},
    val setAllowed: (ParentalItem, Boolean) -> Unit = { _, _ -> },
    val changePin: (String) -> Unit = {},
    val disable: () -> Unit = {},
    val lock: () -> Unit = {},
    val codeNoted: () -> Unit = {},
    val clearError: () -> Unit = {},
)

@HiltViewModel
class ParentalViewModel @Inject constructor(
    private val store: ParentalStore,
    catalog: CatalogRepository,
    library: LibraryRepository,
) : ViewModel() {
    private data class Local(val error: ParentalError? = null, val newCode: String? = null, val busy: Boolean = false, val pinChanged: Boolean = false)

    private val local = MutableStateFlow(Local())
    val available: Boolean get() = store.available

    val ui: StateFlow<ParentalUi> = combine(store.state, store.unlocked, catalog.state, library.entries, local) { state, unlocked, cs, entries, l ->
        val lang = LibrarySync.lang()
        val games = cs.catalog.entries
            .filter { it.status != EntryStatus.REMOVED && it.id !in cs.config.blockedEntryIds }
            .map { ParentalItem(LibraryRepository.catalogKey(it.id), it.title.get(lang), it.ageRating.usk, state.allows(it)) }
            .sortedWith(compareBy({ it.usk }, { it.title.lowercase() }))
        val own = entries.filter { it.source != EntrySource.CATALOG }
            .map { ParentalItem(it.id, it.title, null, state.allows(it, null), it.opensBrowser) }
            .sortedBy { it.title.lowercase() }
        ParentalUi(state, unlocked, games + own, games.maxOfOrNull { it.usk ?: 0 } ?: 0, l.error, l.newCode, l.busy, l.pinChanged)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ParentalUi(store.state.value, store.isUnlocked))

    init {
        viewModelScope.launch {
            store.unlocked.collectLatest { if (it) { delay(ParentalStore.UNLOCK_MS); store.lock() } }
        }
    }

    val actions = ParentalActions(
        enable = { pin, age -> run { val code = store.enable(pin, ParentalSettings(age)); local.update { it.copy(newCode = code) } } },
        unlock = { pin -> run { show(store.unlock(pin)) } },
        recover = { code, pin -> run { val (r, next) = store.recover(code, pin); show(r); if (next != null) local.update { it.copy(newCode = next) } } },
        setMaxAge = { age -> change { it.copy(maxAge = age) } },
        setAllowLogin = { on -> change { it.copy(allowLogin = on) } },
        setAllowed = { item, on -> change { it.withChoice(item.libraryId, item.usk, on) } },
        changePin = { pin -> run { if (store.changePin(pin)) local.update { it.copy(pinChanged = true) } } },
        disable = { run { store.disable() } },
        lock = store::lock,
        codeNoted = { local.update { it.copy(newCode = null) } },
        clearError = { local.update { it.copy(error = null, pinChanged = false) } },
    )

    private fun change(f: (ParentalSettings) -> ParentalSettings) = run {
        (store.state.value as? ParentalState.Active)?.let { store.update(f(it.settings)) }
    }

    private fun show(r: UnlockResult) {
        val error = when (r) {
            is UnlockResult.Wrong -> if (r.waitMs > 0) ParentalError.Wait(r.waitMs) else ParentalError.Wrong
            is UnlockResult.Waiting -> ParentalError.Wait(r.waitMs)
            UnlockResult.NotActive, UnlockResult.Unlocked -> null
        }
        local.update { it.copy(error = error) }
    }

    /** One action at a time; hashing the PIN takes a moment. */
    private fun run(block: suspend () -> Unit) {
        if (local.value.busy) return
        local.update { it.copy(busy = true, error = null, pinChanged = false) }
        viewModelScope.launch {
            try { block() } catch (_: IOException) { local.update { it.copy(error = ParentalError.Storage) } } finally { local.update { it.copy(busy = false) } }
        }
    }
}

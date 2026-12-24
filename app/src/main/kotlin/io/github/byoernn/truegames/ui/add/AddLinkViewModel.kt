package io.github.byoernn.truegames.ui.add

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.byoernn.truegames.data.catalog.CatalogRepository
import io.github.byoernn.truegames.data.library.EntrySource
import io.github.byoernn.truegames.data.parental.ParentalStore
import io.github.byoernn.truegames.data.library.LibraryEntry
import io.github.byoernn.truegames.data.library.LibraryRepository
import io.github.byoernn.truegames.data.library.LibraryType
import io.github.byoernn.truegames.data.library.LinkInspector
import io.github.byoernn.truegames.data.library.OpenMode
import io.github.byoernn.truegames.data.library.SaveResult
import io.github.byoernn.truegames.data.library.UrlInput
import io.github.byoernn.truegames.model.CatalogEntry
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.URI
import javax.inject.Inject

enum class LinkPhase { INPUT, LOADING, MANIFEST, META, UNREACHABLE, NOT_HTML }

data class LinkForm(
    /** Null when adding, the library id when editing (FR-5a). */
    val editId: String? = null,
    val editSource: EntrySource? = null,
    val url: String = "",
    val name: String = "",
    val openMode: OpenMode = OpenMode.PLAYER,
    val orientation: String = "any",
    val iconUrl: String? = null,
    val type: LibraryType = LibraryType.WEB,
    val phase: LinkPhase = LinkPhase.INPUT,
    val urlError: Int? = null,
    val nameError: Int? = null,
    val insecure: Boolean = false,
    val privateHost: Boolean = false,
    val redirectedTo: String? = null,
    val duplicateOf: LibraryEntry? = null,
    val catalogMatch: CatalogEntry? = null,
    val saved: Boolean = false,
    /** Edit view facts: play time, last played. */
    val entry: LibraryEntry? = null,
)

/** Field errors as string resources; the screen maps them. */
object LinkErrors {
    const val INVALID_URL = 1
    const val DUPLICATE = 2
    const val INVALID_NAME = 3
}

@HiltViewModel
class AddLinkViewModel @Inject constructor(
    private val library: LibraryRepository,
    private val inspector: LinkInspector,
    private val catalog: CatalogRepository,
    private val parental: ParentalStore,
    saved: SavedStateHandle,
) : ViewModel() {
    private val _form = MutableStateFlow(LinkForm())
    val form: StateFlow<LinkForm> = _form
    private var job: Job? = null

    init {
        val editId = saved.get<String>("entryId")
        val prefill = saved.get<String>("url")
        if (editId != null) {
            viewModelScope.launch {
                library.byId(editId)?.let { e ->
                    _form.value = LinkForm(editId = e.id, editSource = e.source, url = e.url.orEmpty(), name = e.title, openMode = e.openMode,
                        orientation = e.orientation, iconUrl = e.iconUri, type = e.type, phase = LinkPhase.META, entry = e)
                }
            }
        } else if (!prefill.isNullOrBlank()) {
            _form.value = LinkForm(url = UrlInput.extract(prefill) ?: prefill)
            inspect()
        }
    }

    fun setUrl(v: String) = _form.update { it.copy(url = v, urlError = null, duplicateOf = null, catalogMatch = null) }
    fun setName(v: String) = _form.update { it.copy(name = v.take(LibraryRepository.MAX_NAME), nameError = null) }
    fun setOpenMode(v: OpenMode) = _form.update { if (it.insecure) it else it.copy(openMode = v) }
    fun setOrientation(v: String) = _form.update { it.copy(orientation = v) }

    fun cancel() { job?.cancel(); _form.update { it.copy(phase = LinkPhase.INPUT) } }

    /** Step 1: validate, check duplicates and catalog, then fetch name and icon. */
    fun inspect() {
        val check = UrlInput.check(_form.value.url)
        if (check !is UrlInput.Check.Ok) { _form.update { it.copy(urlError = LinkErrors.INVALID_URL) }; return }
        _form.update { it.copy(url = check.url, insecure = check.insecure, privateHost = check.privateHost,
            openMode = if (check.insecure) OpenMode.CUSTOM_TAB else it.openMode, phase = LinkPhase.LOADING, urlError = null) }
        job?.cancel()
        job = viewModelScope.launch {
            val dup = library.findByUrl(check.url)?.takeIf { it.id != _form.value.editId }
            val match = catalogMatch(check.host)
            _form.update { it.copy(duplicateOf = dup, catalogMatch = match) }
            val r = inspector.inspect(check.url)
            _form.update { f ->
                f.copy(
                    phase = when (r.kind) {
                        LinkInspector.Kind.MANIFEST -> LinkPhase.MANIFEST
                        LinkInspector.Kind.META -> LinkPhase.META
                        LinkInspector.Kind.UNREACHABLE -> LinkPhase.UNREACHABLE
                        LinkInspector.Kind.NOT_HTML -> LinkPhase.NOT_HTML
                    },
                    name = if (f.editId != null && f.name.isNotBlank()) f.name else (r.title ?: f.name.ifBlank { check.host }).take(LibraryRepository.MAX_NAME),
                    iconUrl = r.iconUrl ?: f.iconUrl,
                    orientation = if (f.editId == null) r.orientation ?: f.orientation else f.orientation,
                    type = if (r.kind == LinkInspector.Kind.MANIFEST) LibraryType.PWA else LibraryType.WEB,
                    redirectedTo = r.redirectedTo?.let { runCatching { URI(it).host }.getOrNull() },
                )
            }
        }
    }

    private fun catalogMatch(host: String): CatalogEntry? = catalog.state.value.catalog.entries.firstOrNull { e ->
        e.web?.let { w -> runCatching { URI(w.url).host.equals(host, ignoreCase = true) }.getOrDefault(false) && UrlInput.key(w.url) == UrlInput.key(_form.value.url) } == true
    }

    fun save() {
        val f = _form.value
        viewModelScope.launch {
            val result = if (f.editId == null) {
                library.addLink(f.name, f.url, f.openMode, f.orientation, f.iconUrl, f.type)
                    .also { if (it is SaveResult.Saved) parental.allowNew(listOf(it.id)) }
            } else if (f.editSource == EntrySource.USER_URL) {
                library.updateLink(f.editId, f.name, f.url, f.openMode, f.orientation, f.iconUrl)
            } else {
                library.rename(f.editId, f.name)
            }
            _form.update {
                when (result) {
                    is SaveResult.Saved -> it.copy(saved = true)
                    is SaveResult.Duplicate -> it.copy(urlError = LinkErrors.DUPLICATE)
                    SaveResult.InvalidUrl -> it.copy(urlError = LinkErrors.INVALID_URL)
                    SaveResult.InvalidName -> it.copy(nameError = LinkErrors.INVALID_NAME)
                }
            }
        }
    }

    fun remove() = viewModelScope.launch {
        _form.value.editId?.let { library.remove(it); library.purgeRemoved() }
        _form.update { it.copy(saved = true) }
    }
}

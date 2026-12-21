package io.github.byoernn.truegames.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.data.library.LibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Export/import of the library via the Storage Access Framework (FR-11.3). */
@HiltViewModel
class DataViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val library: LibraryRepository,
) : ViewModel() {
    data class Message(val res: Int, val args: List<Any> = emptyList())

    private val _message = MutableStateFlow<Message?>(null)
    val message: StateFlow<Message?> = _message

    fun export(uri: Uri, includeApps: Boolean) = viewModelScope.launch {
        _message.value = runCatching {
            val text = library.export(includeApps)
            withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }
            Message(R.string.export_done)
        }.getOrElse { Message(R.string.export_failed) }
    }

    fun import(uri: Uri) = viewModelScope.launch {
        _message.value = runCatching {
            val text = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)!!.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        require(out.size() <= MAX_IMPORT) { "too large" }
                    }
                    out.toByteArray().decodeToString()
                }
            }
            val r = library.import(text)
            Message(R.string.import_done, listOf(r.added, r.merged))
        }.getOrElse { Message(R.string.import_failed) }
    }

    companion object { private const val MAX_IMPORT = 2 * 1024 * 1024 }
}

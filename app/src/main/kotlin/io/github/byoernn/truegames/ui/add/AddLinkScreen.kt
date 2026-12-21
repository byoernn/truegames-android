package io.github.byoernn.truegames.ui.add

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.data.library.EntrySource
import io.github.byoernn.truegames.data.library.LibraryRepository
import io.github.byoernn.truegames.data.library.OpenMode
import io.github.byoernn.truegames.ui.library.EntryIcon
import io.github.byoernn.truegames.ui.library.playTime
import io.github.byoernn.truegames.ui.library.relativeDay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddLinkScreen(
    form: LinkForm,
    lang: String,
    onUrl: (String) -> Unit,
    onName: (String) -> Unit,
    onOpenMode: (OpenMode) -> Unit,
    onOrientation: (String) -> Unit,
    onInspect: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    onRemove: () -> Unit,
    onOpenCatalog: (String) -> Unit,
    onBack: () -> Unit,
) {
    LaunchedEffect(form.saved) { if (form.saved) onBack() }
    val context = LocalContext.current
    val editing = form.editId != null
    val isApp = form.editSource == EntrySource.USER_APP
    val ready = form.phase != LinkPhase.INPUT && form.phase != LinkPhase.LOADING

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (editing) R.string.edit_entry else R.string.add_link)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            form.entry?.let { e ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    EntryIcon(e, e.iconUri, 56)
                    Column {
                        Text(if (isApp) e.packageName.orEmpty() else e.url.orEmpty(), style = MaterialTheme.typography.bodySmall, maxLines = 2)
                        Text(stringResource(R.string.own_unchecked), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val played = e.lastPlayedAt?.let { stringResource(R.string.last_started, relativeDay(it)) } ?: stringResource(R.string.never_played)
                        Text(if (e.totalActiveMs > 0) "${playTime(e.totalActiveMs)} · $played" else played, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (!isApp) {
                OutlinedTextField(
                    value = form.url, onValueChange = onUrl, singleLine = true,
                    label = { Text(stringResource(R.string.link_url)) },
                    isError = form.urlError != null,
                    supportingText = {
                        when (form.urlError) {
                            LinkErrors.INVALID_URL -> Text(stringResource(R.string.link_invalid))
                            LinkErrors.DUPLICATE -> Text(stringResource(R.string.link_duplicate))
                            else -> if (!editing && form.phase == LinkPhase.INPUT) Text(stringResource(R.string.link_fetch_hint))
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { onInspect() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Clipboard is read only on this explicit tap (FR-6.2).
                    OutlinedButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.let(onUrl)
                    }) { Text(stringResource(R.string.paste)) }
                    if (form.phase == LinkPhase.LOADING) {
                        TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
                    } else {
                        Button(onClick = onInspect, enabled = form.url.isNotBlank()) { Text(stringResource(R.string.link_check)) }
                    }
                }
            }

            if (form.phase == LinkPhase.LOADING) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text(stringResource(R.string.link_loading))
                }
            }

            form.duplicateOf?.let { Notice(stringResource(R.string.link_duplicate)) }
            form.catalogMatch?.let { c ->
                Notice(stringResource(R.string.link_catalog_match)) {
                    TextButton(onClick = { onOpenCatalog(c.id) }) { Text(stringResource(R.string.link_open_catalog, c.title.get(lang))) }
                }
            }
            if (!editing) when (form.phase) {
                LinkPhase.MANIFEST -> Notice(stringResource(R.string.link_state_manifest))
                LinkPhase.META -> Notice(stringResource(R.string.link_state_meta))
                LinkPhase.UNREACHABLE -> Notice(stringResource(R.string.link_state_unreachable))
                LinkPhase.NOT_HTML -> Notice(stringResource(R.string.link_state_not_html))
                else -> Unit
            }
            form.redirectedTo?.let { Notice(stringResource(R.string.link_redirected, it)) }
            if (form.insecure && ready) Notice(stringResource(R.string.link_http))
            if (form.privateHost && ready) Notice(stringResource(R.string.link_private))

            if (ready || isApp) {
                OutlinedTextField(
                    value = form.name, onValueChange = onName, singleLine = true,
                    label = { Text(stringResource(R.string.link_name)) },
                    isError = form.nameError != null,
                    supportingText = { Text(if (form.nameError != null) stringResource(R.string.link_name_invalid) else "${form.name.length}/${LibraryRepository.MAX_NAME}") },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!isApp) {
                    Text(stringResource(R.string.link_open_as), style = MaterialTheme.typography.titleSmall)
                    Column(Modifier.selectableGroup()) {
                        Choice(stringResource(R.string.open_player), form.openMode == OpenMode.PLAYER, enabled = !form.insecure) { onOpenMode(OpenMode.PLAYER) }
                        Choice(stringResource(R.string.open_custom_tab), form.openMode == OpenMode.CUSTOM_TAB) { onOpenMode(OpenMode.CUSTOM_TAB) }
                    }
                    if (form.openMode == OpenMode.PLAYER) {
                        Text(stringResource(R.string.link_orientation), style = MaterialTheme.typography.titleSmall)
                        Column(Modifier.selectableGroup()) {
                            Choice(stringResource(R.string.orientation_any), form.orientation == "any") { onOrientation("any") }
                            Choice(stringResource(R.string.orientation_portrait), form.orientation == "portrait") { onOrientation("portrait") }
                            Choice(stringResource(R.string.orientation_landscape), form.orientation == "landscape") { onOrientation("landscape") }
                        }
                    }
                    Text(stringResource(R.string.own_unchecked), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(onClick = onSave, modifier = Modifier.fillMaxWidth(), enabled = form.name.isNotBlank()) {
                    Text(stringResource(if (editing) R.string.save else R.string.add_to_library))
                }
                if (editing) OutlinedButton(onClick = onRemove, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.remove_entry)) }
            }
        }
    }
}

@Composable
private fun Notice(text: String, action: @Composable () -> Unit = {}) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            action()
        }
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Text(label, modifier = Modifier.padding(start = 8.dp), color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

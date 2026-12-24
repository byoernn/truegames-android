package io.github.byoernn.truegames.ui.add

import io.github.byoernn.truegames.data.parental.ParentalStore
import kotlinx.coroutines.flow.first
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import androidx.core.graphics.drawable.toBitmap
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
import java.text.Collator
import javax.inject.Inject

data class InstalledApp(val packageName: String, val label: String, val isGame: Boolean, val alreadyAdded: Boolean)

/** Launchable apps via the MAIN/LAUNCHER <queries> entry; no QUERY_ALL_PACKAGES (FR-7.1). */
object InstalledApps {
    fun load(context: Context, added: Set<String>): List<InstalledApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val collator = Collator.getInstance()
        return pm.queryIntentActivities(intent, 0)
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != context.packageName }
            .map { ai ->
                @Suppress("DEPRECATION")
                val game = (Build.VERSION.SDK_INT >= 26 && ai.category == ApplicationInfo.CATEGORY_GAME) || (ai.flags and ApplicationInfo.FLAG_IS_GAME) != 0
                InstalledApp(ai.packageName, ai.loadLabel(pm).toString(), game, ai.packageName in added)
            }
            .sortedWith(compareByDescending<InstalledApp> { it.isGame }.thenComparator { a, b -> collator.compare(a.label, b.label) })
    }
}

@HiltViewModel
class AddAppViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val library: LibraryRepository,
    private val parental: ParentalStore,
) : ViewModel() {
    private val _apps = MutableStateFlow<List<InstalledApp>?>(null)
    val apps: StateFlow<List<InstalledApp>?> = _apps
    private val _done = MutableStateFlow(false)
    val done: StateFlow<Boolean> = _done

    init {
        viewModelScope.launch {
            val added = library.installedPackages()
            _apps.value = withContext(Dispatchers.IO) { InstalledApps.load(context, added) }
        }
    }

    fun add(selected: Set<String>) = viewModelScope.launch {
        val list = _apps.value.orEmpty().filter { it.packageName in selected }.map { it.packageName to it.label }
        library.addApps(list)
        val ids = library.entries.first().filter { it.packageName in selected }.map { it.id }
        parental.allowNew(ids) // chosen by the parents; no effect while the parental mode is off
        _done.value = true
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAppScreen(apps: List<InstalledApp>?, onAdd: (Set<String>) -> Unit, onBack: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableStateOf(setOf<String>()) }
    val q = query.trim()
    val visible = apps.orEmpty().filter { q.isEmpty() || it.label.contains(q, ignoreCase = true) }
    val games = visible.filter { it.isGame }
    val others = visible.filterNot { it.isGame }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.add_app)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Button(onClick = { onAdd(selected) }, enabled = selected.isNotEmpty(), modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(stringResource(R.string.add_apps_count, selected.size))
                }
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            Text(stringResource(R.string.apps_privacy), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                placeholder = { Text(stringResource(R.string.apps_search)) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            if (apps == null) {
                Row(Modifier.padding(24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Text(stringResource(R.string.apps_loading))
                }
                return@Column
            }
            LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                if (games.isNotEmpty()) {
                    item { Header(stringResource(R.string.apps_games)) }
                    items(games, key = { "g" + it.packageName }) { app -> AppRow(app, app.packageName in selected) { on -> selected = if (on) selected + app.packageName else selected - app.packageName } }
                }
                if (others.isNotEmpty()) {
                    item { Header(stringResource(R.string.apps_other)) }
                    items(others, key = { "o" + it.packageName }) { app -> AppRow(app, app.packageName in selected) { on -> selected = if (on) selected + app.packageName else selected - app.packageName } }
                }
            }
        }
    }
}

@Composable
private fun Header(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() })
}

@Composable
private fun AppRow(app: InstalledApp, checked: Boolean, onChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    // Icons load lazily per visible row (FR-7 AK: 150 apps < 1 s).
    val icon by produceState<ImageBitmap?>(null, app.packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(app.packageName).toBitmap(96, 96).asImageBitmap() }.getOrNull()
        }
    }
    Row(
        Modifier.fillMaxWidth()
            .toggleable(value = checked || app.alreadyAdded, enabled = !app.alreadyAdded, role = Role.Checkbox, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        icon?.let { Image(it, null, Modifier.size(40.dp)) } ?: Surface(Modifier.size(40.dp), shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceVariant) {}
        Column(Modifier.weight(1f)) {
            Text(app.label, style = MaterialTheme.typography.bodyLarge)
            if (app.alreadyAdded) Text(stringResource(R.string.apps_already), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Checkbox(checked = checked || app.alreadyAdded, onCheckedChange = null, enabled = !app.alreadyAdded)
    }
}

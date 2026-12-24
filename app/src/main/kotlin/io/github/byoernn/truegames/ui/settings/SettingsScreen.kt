package io.github.byoernn.truegames.ui.settings

import io.github.byoernn.truegames.ui.parental.LocalRestricted
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.byoernn.truegames.BuildConfig
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.data.catalog.CatalogSource
import io.github.byoernn.truegames.data.catalog.RefreshResult
import io.github.byoernn.truegames.ui.CatalogUi
import io.github.byoernn.truegames.ui.common.dayDate
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(ui: CatalogUi, refreshing: Boolean, onRefresh: suspend () -> RefreshResult, data: @Composable () -> Unit = {}, update: @Composable () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<Int?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.settings_promise_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                Text(stringResource(R.string.settings_promise), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.settings_catalog), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                val source = stringResource(
                    when (ui.state.source) {
                        CatalogSource.BUNDLED -> R.string.source_bundled
                        CatalogSource.CACHE -> R.string.source_cache
                        CatalogSource.NETWORK -> R.string.source_network
                    },
                )
                Text(stringResource(R.string.catalog_version, dayDate(ui.state.catalog.generatedAt), source), style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(enabled = !refreshing, onClick = {
                    scope.launch {
                        message = when (onRefresh()) {
                            is RefreshResult.Updated -> R.string.refresh_updated
                            RefreshResult.NotModified -> R.string.refresh_ok
                            RefreshResult.Skipped -> R.string.refresh_disabled
                            else -> R.string.refresh_failed
                        }
                    }
                }) { Text(stringResource(R.string.catalog_refresh)) }
                message?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }
            }
        }
        update()
        data()
        Text(stringResource(R.string.app_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** FR-11.3: export without game data; Android entries only if chosen. */
@Composable
fun DataCard(vm: DataViewModel) {
    val message by vm.message.collectAsStateWithLifecycle()
    var includeApps by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { vm.export(it, includeApps) }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::import) }
    val restricted = LocalRestricted.current
    // The file dialog locks the parents' area. The launchers above must stay, and the result must be visible.
    if (restricted && message == null) return
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.settings_data), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            if (!restricted) {
                Text(stringResource(R.string.export_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    Modifier.fillMaxWidth().toggleable(value = includeApps, role = Role.Switch, onValueChange = { includeApps = it }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.export_include_apps), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = includeApps, onCheckedChange = null)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { exportLauncher.launch("truegames-bibliothek.json") }) { Text(stringResource(R.string.export)) }
                    OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) { Text(stringResource(R.string.import_)) }
                }
            }
            message?.let { m -> Text(stringResource(m.res, *m.args.toTypedArray()), style = MaterialTheme.typography.bodySmall) }
        }
    }
}

/** FR-11.4/11.5: language (system per-app setting on Android 13+) and legal documents. */
@Composable
fun LegalCard(onOpen: (io.github.byoernn.truegames.ui.legal.LegalDoc) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 8.dp)) {
            if (android.os.Build.VERSION.SDK_INT >= 33 && !LocalRestricted.current) {
                SettingsRow(stringResource(R.string.settings_language), stringResource(R.string.settings_language_hint)) {
                    runCatching {
                        io.github.byoernn.truegames.parental.ExternalOpener.start(context, android.content.Intent(android.provider.Settings.ACTION_APP_LOCALE_SETTINGS,
                            android.net.Uri.fromParts("package", context.packageName, null)))
                    }
                }
            }
            io.github.byoernn.truegames.ui.legal.LegalDoc.entries.forEach { doc ->
                SettingsRow(stringResource(doc.title), null) { onOpen(doc) }
            }
        }
    }
}

@Composable
private fun SettingsRow(title: String, subtitle: String?, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

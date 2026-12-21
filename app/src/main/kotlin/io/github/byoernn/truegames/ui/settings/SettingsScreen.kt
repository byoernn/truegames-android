package io.github.byoernn.truegames.ui.settings

import androidx.compose.foundation.layout.Arrangement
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
fun SettingsScreen(ui: CatalogUi, refreshing: Boolean, onRefresh: suspend () -> RefreshResult) {
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<Int?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.settings_promise_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                Text(stringResource(R.string.settings_promise), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Card {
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
        Text(stringResource(R.string.app_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

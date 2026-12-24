package io.github.byoernn.truegames.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.parental.ExternalOpener
import io.github.byoernn.truegames.ui.parental.LocalRestricted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class UpdateViewModel @Inject constructor(private val checker: UpdateChecker) : ViewModel() {
    val enabled get() = checker.enabled
    val available: StateFlow<AvailableUpdate?> = checker.available
    val latest: StateFlow<AvailableUpdate?> = checker.latest

    init {
        viewModelScope.launch { checker.check() } // at app start, at most every 15 min
    }

    fun dismiss() = checker.dismiss()
    suspend fun checkNow() = checker.check(force = true)
}

internal fun openInBrowser(context: Context, url: String) {
    try {
        ExternalOpener.start(context, Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE))
    } catch (_: ActivityNotFoundException) { }
}

/** Slim banner above the screens when a newer GitHub release exists. */
@Composable
fun UpdateBanner(update: AvailableUpdate, onLater: () -> Unit) {
    val context = LocalContext.current
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.update_available, update.version), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onLater) { Text(stringResource(R.string.update_later)) }
            TextButton(onClick = { openInBrowser(context, update.download) }) { Text(stringResource(R.string.update_download)) }
        }
    }
}

/** Settings card of the GitHub build: current state and a manual check. */
@Composable
fun UpdateCard(vm: UpdateViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    val latest by vm.latest.collectAsStateWithLifecycle()
    var checked by remember { mutableStateOf<AvailableUpdate?>(null) }
    val found = checked ?: latest
    var busy by remember { mutableStateOf(false) }
    val upToDate = stringResource(R.string.update_none)
    val failed = stringResource(R.string.update_failed)
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.update_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.update_info), style = MaterialTheme.typography.bodyMedium)
            message?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = !busy, onClick = {
                    busy = true
                    scope.launch {
                        val r = vm.checkNow()
                        checked = r.getOrNull()
                        message = when {
                            r.isFailure -> failed
                            r.getOrNull() == null -> upToDate
                            else -> null
                        }
                        busy = false
                    }
                }) { Text(stringResource(R.string.update_check)) }
                found?.let { u ->
                    if (LocalRestricted.current) Text(stringResource(R.string.parental_needs_pin))
                    else Button(onClick = { openInBrowser(context, u.download) }) { Text(stringResource(R.string.update_download_version, u.version)) }
                }
            }
        }
    }
}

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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.parental.ExternalOpener
import io.github.byoernn.truegames.ui.parental.LocalRestricted
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val checker: UpdateChecker,
    private val installer: UpdateInstaller,
) : ViewModel() {
    val enabled get() = checker.enabled
    val available: StateFlow<AvailableUpdate?> = checker.available
    val latest: StateFlow<AvailableUpdate?> = checker.latest
    val download: StateFlow<UpdateDownload> = installer.state
    val installNow: Flow<File> = installer.installNow

    init {
        if (enabled) viewModelScope.launch {
            // At app start, at most every 15 min. No newer version: a downloaded file is already installed.
            checker.check().onSuccess { if (it == null) installer.clear() }
            checker.latest.filterNotNull().collect(installer::prepare)
        }
    }

    fun startDownload(update: AvailableUpdate) { viewModelScope.launch { installer.download(update) } }
    fun install(context: Context, file: File) {
        try {
            ExternalOpener.start(context, installer.installIntent(file))
        } catch (_: ActivityNotFoundException) { }
    }

    fun dismiss() = checker.dismiss()
    suspend fun checkNow() = checker.check(force = true)
}

internal fun openInBrowser(context: Context, url: String) {
    try {
        ExternalOpener.start(context, Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE))
    } catch (_: ActivityNotFoundException) { }
}

/** The one step that comes next: download, wait, install or try again. Without a checksum the browser takes over. */
@Composable
fun UpdateAction(
    update: AvailableUpdate,
    download: UpdateDownload,
    onDownload: () -> Unit,
    onInstall: (File) -> Unit,
    onBrowser: () -> Unit,
) {
    when {
        !update.installable -> TextButton(onClick = onBrowser) { Text(stringResource(R.string.update_download)) }
        download is UpdateDownload.Loading -> TextButton(onClick = {}, enabled = false) { Text(stringResource(R.string.update_loading, download.percent)) }
        download is UpdateDownload.Ready -> Button(onClick = { onInstall(download.file) }) { Text(stringResource(R.string.update_install)) }
        download is UpdateDownload.Failed -> TextButton(onClick = onDownload) { Text(stringResource(R.string.update_retry)) }
        else -> TextButton(onClick = onDownload) { Text(stringResource(R.string.update_download)) }
    }
}

/** [UpdateAction] with the real steps, for banner and settings card. */
@Composable
fun UpdateAction(vm: UpdateViewModel, update: AvailableUpdate) {
    val context = LocalContext.current
    val download by vm.download.collectAsStateWithLifecycle()
    UpdateAction(
        update, download,
        onDownload = { vm.startDownload(update) },
        onInstall = { vm.install(context, it) },
        onBrowser = { openInBrowser(context, update.download) },
    )
}

/** Opens the installer once a download is finished, or as soon as the app is visible again. */
@Composable
fun InstallWhenDownloaded(vm: UpdateViewModel) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(vm, owner) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) { vm.installNow.collect { vm.install(context, it) } }
    }
}

/** Slim banner above the screens when a newer GitHub release exists. */
@Composable
fun UpdateBanner(update: AvailableUpdate, onLater: () -> Unit, action: @Composable () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.update_available, update.version), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onLater) { Text(stringResource(R.string.update_later)) }
            action()
        }
    }
}

/** Settings card of the GitHub build: current state and a manual check. */
@Composable
fun UpdateCard(vm: UpdateViewModel) {
    val context = LocalContext.current
    val download by vm.download.collectAsStateWithLifecycle()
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
            found?.takeIf { download is UpdateDownload.Failed && !LocalRestricted.current }?.let { u ->
                Text(stringResource(R.string.update_download_failed), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { openInBrowser(context, u.download) }) { Text(stringResource(R.string.update_browser)) }
            }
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
                    else UpdateAction(vm, u)
                }
            }
        }
    }
}

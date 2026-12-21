package io.github.byoernn.truegames.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.byoernn.truegames.BuildConfig
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.player.DiagLog

/** Diagnose mode switch, stored in the main process and handed to the player with each start. */
object DiagSettings {
    private fun prefs(context: Context) = context.getSharedPreferences("diagnose", Context.MODE_PRIVATE)
    fun enabled(context: Context) = prefs(context).getBoolean("enabled", false)
    fun setEnabled(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("enabled", on).apply()
        DiagLog.of(context, true).section(if (on) "Diagnosemodus eingeschaltet" else "Diagnosemodus ausgeschaltet")
    }
    fun log(context: Context) = DiagLog.of(context, enabled(context))

    /** The log with a short header, ready to save or share. */
    fun export(context: Context): String {
        val f = DiagLog.file(context)
        val body = if (f.exists()) f.readText() else ""
        return buildString {
            append("TrueGames Diagnoseprotokoll\n")
            append("App: ${context.packageName} ${BuildConfig.VERSION_NAME}\n")
            append("Gerät: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})\n\n")
            append(body.ifBlank { "(noch keine Einträge)\n" })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiagnoseCard() {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(DiagSettings.enabled(context)) }
    var size by remember { mutableIntStateOf(DiagLog.file(context).length().toInt()) }
    var message by remember { mutableStateOf<String?>(null) }
    val saved = stringResource(R.string.diag_saved)
    val saveFailed = stringResource(R.string.diag_save_failed)
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
        if (uri != null) message = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(DiagSettings.export(context).toByteArray()) }
            saved
        }.getOrElse { saveFailed }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.diag_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Row(
                Modifier.fillMaxWidth().toggleable(value = enabled, role = Role.Switch, onValueChange = {
                    enabled = it; DiagSettings.setEnabled(context, it); size = DiagLog.file(context).length().toInt()
                }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.diag_switch), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Switch(checked = enabled, onCheckedChange = null)
            }
            Text(stringResource(R.string.diag_info), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.diag_size, size / 1024), style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = size > 0, onClick = { saveLauncher.launch("truegames-diagnose.txt") }) { Text(stringResource(R.string.diag_save)) }
                OutlinedButton(enabled = size > 0, onClick = {
                    runCatching {
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_SUBJECT, "TrueGames Diagnoseprotokoll")
                            .putExtra(Intent.EXTRA_TEXT, DiagSettings.export(context)), null))
                    }
                }) { Text(stringResource(R.string.diag_share)) }
                TextButton(enabled = size > 0, onClick = { DiagLog.file(context).delete(); size = 0; message = null }) { Text(stringResource(R.string.diag_clear)) }
            }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.byoernn.truegames.BuildConfig
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.player.DiagLog
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.font.FontFamily
import androidx.webkit.WebViewCompat
import io.github.byoernn.truegames.model.DiagOtlp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Diagnose mode switch, stored in the main process and handed to the player with each start.
 * Shared TrueGames diagnose format: truegames-core docs/diagnose.md (OTLP LogRecords, collector truegames-diag).
 */
object DiagSettings {
    private const val MAX_ON_MS = 24 * 60 * 60_000L
    private fun prefs(context: Context) = context.getSharedPreferences("diagnose", Context.MODE_PRIVATE)

    data class State(val enabled: Boolean, val run: String?)
    private val _state = MutableStateFlow<State?>(null)

    /** Observable state for the settings card and the banner. */
    fun state(context: Context): StateFlow<State?> {
        if (_state.value == null) _state.value = State(enabled(context), runId(context))
        return _state
    }

    /** On only if switched on less than 24 hours ago; turns itself off afterwards (diagnose.md 5.2). */
    fun enabled(context: Context): Boolean {
        val p = prefs(context)
        if (!p.getBoolean("enabled", false)) return false
        val since = p.getLong("since", 0L)
        if (since == 0L || System.currentTimeMillis() - since > MAX_ON_MS) { setEnabled(context, false, auto = true); return false }
        return true
    }

    fun runId(context: Context): String? = prefs(context).getString("run", null)?.takeIf { DiagOtlp.isRunId(it) }

    fun setEnabled(context: Context, on: Boolean, auto: Boolean = false) {
        val run = if (on) DiagOtlp.newRunId() else runId(context)
        prefs(context).edit().putBoolean("enabled", on).putLong("since", if (on) System.currentTimeMillis() else 0L)
            .apply { if (on) putString("run", run) }.apply()
        DiagLog.of(context, true).section(when {
            on -> "Diagnosemodus eingeschaltet, Lauf-ID $run"
            auto -> "Diagnosemodus nach 24 Stunden ausgeschaltet"
            else -> "Diagnosemodus ausgeschaltet"
        })
        _state.value = State(on, run)
    }

    fun log(context: Context) = DiagLog.of(context, enabled(context))

    private fun header(context: Context) = buildString {
        append("TrueGames Diagnoseprotokoll\n")
        append("App: ${context.packageName} ${BuildConfig.VERSION_NAME}\n")
        runId(context)?.let { append("Lauf-ID: $it\n") }
        append("Gerät: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})\n\n")
    }

    /** The log with a short header, ready to save or share. Redacted like a sent log (diagnose.md 4). */
    fun export(context: Context): String {
        val f = DiagLog.file(context)
        val body = if (f.exists()) f.readText() else ""
        return header(context) + (body.lineSequence().joinToString("\n") { DiagOtlp.redact(it, 1200) }.ifBlank { "(noch keine Einträge)\n" })
    }

    fun lines(context: Context): List<DiagOtlp.Line> {
        val f = DiagLog.file(context)
        return if (f.exists()) DiagOtlp.parse(f.readText(), ZoneId.systemDefault()) else emptyList()
    }

    fun resource(context: Context, run: String): Map<String, String> = buildMap {
        put("service.name", DiagOtlp.SERVICE)
        put("service.version", BuildConfig.VERSION_NAME)
        put("truegames.run", run)
        put("os.version", Build.VERSION.RELEASE)
        put("device.model.name", "${Build.MANUFACTURER} ${Build.MODEL}")
        WebViewCompat.getCurrentWebViewPackage(context)?.versionName?.let { put("webview.version", it) }
        put("browser.language", Locale.getDefault().language)
    }

    /** The run id to send with: the current one, or a new one for an old log. */
    fun runForSending(context: Context): String = runId(context) ?: DiagOtlp.newRunId().also {
        prefs(context).edit().putString("run", it).apply(); _state.value = State(enabled(context), it)
    }

    data class SendResult(val accepted: Int, val rejected: Int)

    private val http by lazy { OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).build() }

    /** Sends [requests] to the collector, one after the other. Manual only (diagnose.md 8). */
    suspend fun send(requests: List<String>): Result<SendResult> = withContext(Dispatchers.IO) {
        runCatching {
            var accepted = 0; var rejected = 0
            for (body in requests) {
                val req = Request.Builder().url(DiagOtlp.ENDPOINT).post(body.toRequestBody("application/json".toMediaType())).build()
                http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val json = runCatching { Json.parseToJsonElement(resp.body.string()).jsonObject }.getOrNull()
                    accepted += json?.get("accepted")?.jsonPrimitive?.intOrNull ?: 0
                    rejected += json?.get("rejected")?.jsonPrimitive?.intOrNull ?: 0
                }
            }
            SendResult(accepted, rejected)
        }
    }
}

/** Visible hint while diagnose mode runs (diagnose.md 1), with the run id and a stop button. */
@Composable
fun DiagBanner() {
    val context = LocalContext.current
    val state by DiagSettings.state(context).collectAsState()
    val s = state ?: return
    if (!s.enabled) return
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.diag_active, s.run ?: "–"), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { DiagSettings.setEnabled(context, false) }) { Text(stringResource(R.string.diag_stop)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiagnoseCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by DiagSettings.state(context).collectAsState()
    val enabled = state?.enabled == true
    var size by remember { mutableIntStateOf(DiagLog.file(context).length().toInt()) }
    var message by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<SendPreview?>(null) }
    var busy by remember { mutableStateOf(false) }
    val saved = stringResource(R.string.diag_saved)
    val saveFailed = stringResource(R.string.diag_save_failed)
    val copied = stringResource(R.string.diag_copied)
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
        if (uri != null) message = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(DiagSettings.export(context).toByteArray()) }
            saved
        }.getOrElse { saveFailed }
    }
    // Sending, saving and sharing are for the parents only. The launcher above must stay: its dialog locks the parents' area.
    if (io.github.byoernn.truegames.ui.parental.LocalRestricted.current) return
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.diag_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Row(
                Modifier.fillMaxWidth().toggleable(value = enabled, role = Role.Switch, onValueChange = {
                    DiagSettings.setEnabled(context, it); size = DiagLog.file(context).length().toInt()
                }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.diag_switch), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Switch(checked = enabled, onCheckedChange = null)
            }
            Text(stringResource(R.string.diag_info), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            state?.run?.let { run ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SelectionContainer(Modifier.weight(1f)) { Text(stringResource(R.string.diag_run, run), style = MaterialTheme.typography.bodyMedium) }
                    TextButton(onClick = {
                        val cm = context.getSystemService(ClipboardManager::class.java)
                        cm?.setPrimaryClip(ClipData.newPlainText("Lauf-ID", run)); message = copied
                    }) { Text(stringResource(R.string.diag_copy)) }
                }
            }
            Text(stringResource(R.string.diag_size, size / 1024), style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = size > 0 && !busy, onClick = {
                    val run = DiagSettings.runForSending(context)
                    val lines = DiagSettings.lines(context)
                    val requests = DiagOtlp.requests(lines, DiagSettings.resource(context, run))
                    preview = SendPreview(run, lines.size, requests, lines.takeLast(12).map(DiagOtlp::preview))
                }) { Text(stringResource(R.string.diag_send)) }
                OutlinedButton(enabled = size > 0, onClick = { saveLauncher.launch("truegames-diagnose.txt") }) { Text(stringResource(R.string.diag_save)) }
                OutlinedButton(enabled = size > 0, onClick = {
                    runCatching {
                        io.github.byoernn.truegames.parental.ExternalOpener.start(context, Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_SUBJECT, "TrueGames Diagnoseprotokoll")
                            .putExtra(Intent.EXTRA_TEXT, DiagSettings.export(context)), null))
                    }
                }) { Text(stringResource(R.string.diag_share)) }
                TextButton(enabled = size > 0, onClick = { DiagLog.file(context).delete(); size = 0; message = null }) { Text(stringResource(R.string.diag_clear)) }
            }
            if (busy) Text(stringResource(R.string.diag_sending), style = MaterialTheme.typography.bodySmall)
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
    preview?.let { p ->
        val res = LocalResources.current
        val sentText = { r: DiagSettings.SendResult -> res.getString(R.string.diag_sent, r.accepted, r.rejected, p.run) }
        val failText = { e: Throwable -> res.getString(R.string.diag_send_failed, e.message ?: e.javaClass.simpleName) }
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text(stringResource(R.string.diag_send_title)) },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.diag_send_text, p.count, p.requests.size, p.requests.sumOf { it.length } / 1024 + 1, p.run))
                    Text(p.sample.joinToString("\n"), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    preview = null; busy = true; message = null
                    scope.launch {
                        message = DiagSettings.send(p.requests).fold(sentText, failText)
                        busy = false
                    }
                }) { Text(stringResource(R.string.diag_send_confirm)) }
            },
            dismissButton = { TextButton(onClick = { preview = null }) { Text(stringResource(R.string.diag_cancel)) } },
        )
    }
}

private data class SendPreview(val run: String, val count: Int, val requests: List<String>, val sample: List<String>)

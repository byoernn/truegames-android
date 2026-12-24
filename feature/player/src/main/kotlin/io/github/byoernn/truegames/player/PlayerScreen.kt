package io.github.byoernn.truegames.player

import android.view.View
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import io.github.byoernn.truegames.player.PlayerStateMachine.Phase

@Composable
fun PlayerScreen(
    title: String,
    phase: Phase,
    slowLoad: Boolean,
    showHome: Boolean,
    canReport: Boolean,
    pendingExternal: String?,
    reportOpen: Boolean,
    /** The game's view host; always fills the screen so the page never sees a 0×0 window. */
    game: View,
    onHandle: () -> Unit,
    onResume: () -> Unit,
    onReload: () -> Unit,
    onHome: () -> Unit,
    onReport: () -> Unit,
    onReportSend: (String) -> Unit,
    onReportDismiss: () -> Unit,
    onQuit: () -> Unit,
    onCancelLoad: () -> Unit,
    onRetry: () -> Unit,
    /** null hides the button (parental mode). */
    onOpenInBrowser: (() -> Unit)?,
    onConfirmExternal: (String) -> Unit,
    onDismissExternal: () -> Unit,
) {
    MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF3DDC97), onPrimary = Color(0xFF00210F))) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(factory = { game }, modifier = Modifier.fillMaxSize().testTag(GAME_TAG))
            when (phase) {
                Phase.LOADING -> Loading(title, slowLoad, onCancelLoad)
                Phase.LOAD_ERROR -> Problem(stringResource(R.string.player_load_error), stringResource(R.string.player_retry), onRetry,
                    stringResource(R.string.player_open_browser), onOpenInBrowser, onQuit)
                Phase.CRASHED -> Problem(stringResource(R.string.player_crashed), stringResource(R.string.player_reload), onReload,
                    null, null, onQuit)
                Phase.MENU -> Menu(title, showHome, canReport, onResume, onReload, onHome, onReport, onQuit)
                Phase.PLAYING -> Handle(onHandle)
                Phase.ENDED -> Unit
            }
            pendingExternal?.let { url ->
                AlertDialog(
                    onDismissRequest = onDismissExternal,
                    title = { Text(stringResource(R.string.player_external_title)) },
                    text = { Text(stringResource(R.string.player_external_text, url.take(120))) },
                    confirmButton = { TextButton(onClick = { onConfirmExternal(url) }) { Text(stringResource(R.string.player_external_open)) } },
                    dismissButton = { TextButton(onClick = onDismissExternal) { Text(stringResource(R.string.player_cancel)) } },
                )
            }
            if (reportOpen) ReportDialog(onReportSend, onReportDismiss)
        }
    }
}

/** Draggable handle that opens the menu (FR-4.2). */
@Composable
private fun Handle(onClick: () -> Unit) {
    var offset by remember { mutableStateOf(Offset.Zero) }
    val label = stringResource(R.string.player_menu)
    Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = Alignment.TopEnd) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.35f),
            contentColor = Color.White,
            modifier = Modifier
                .offset { IntOffset(offset.x.roundToInt(), offset.y.roundToInt()) }
                .size(48.dp)
                .pointerInput(Unit) { detectDragGestures { change, drag -> change.consume(); offset += drag } }
                .semantics { contentDescription = label; role = Role.Button },
        ) {
            Box(contentAlignment = Alignment.Center) { Text("⋮", style = MaterialTheme.typography.titleLarge) }
        }
    }
}

@Composable
private fun Loading(title: String, slow: Boolean, onCancel: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Color.Black), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
        CircularProgressIndicator()
        Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium)
        if (slow) {
            Text(stringResource(R.string.player_slow), color = Color.White.copy(alpha = 0.8f))
            OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.player_cancel)) }
        }
    }
}

@Composable
private fun Problem(text: String, primary: String, onPrimary: () -> Unit, secondary: String?, onSecondary: (() -> Unit)?, onQuit: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Color.Black).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
        Text(text, color = Color.White, style = MaterialTheme.typography.titleMedium)
        Button(onClick = onPrimary, modifier = Modifier.widthIn(min = 220.dp).heightIn(min = 48.dp)) { Text(primary) }
        if (secondary != null && onSecondary != null) {
            OutlinedButton(onClick = onSecondary, modifier = Modifier.widthIn(min = 220.dp).heightIn(min = 48.dp)) { Text(secondary) }
        }
        TextButton(onClick = onQuit) { Text(stringResource(R.string.player_quit)) }
    }
}

@Composable
private fun Menu(title: String, showHome: Boolean, canReport: Boolean, onResume: () -> Unit, onReload: () -> Unit,
                 onHome: () -> Unit, onReport: () -> Unit, onQuit: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.widthIn(max = 360.dp).padding(24.dp)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.player_paused), style = MaterialTheme.typography.bodyMedium)
                Button(onClick = onResume, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).focusRequester(focus)) {
                    Text(stringResource(R.string.player_continue))
                }
                OutlinedButton(onClick = onReload, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.player_reload)) }
                if (showHome) OutlinedButton(onClick = onHome, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.player_home)) }
                if (canReport) OutlinedButton(onClick = onReport, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.player_report)) }
                TextButton(onClick = onQuit, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.player_quit)) }
            }
        }
    }
}

@Composable
private fun ReportDialog(onSend: (String) -> Unit, onDismiss: () -> Unit) {
    val reasons = listOf(
        stringResource(R.string.player_report_purchases),
        stringResource(R.string.player_report_ads),
        stringResource(R.string.player_report_broken),
        stringResource(R.string.player_report_content),
    )
    var selected by rememberSaveable { mutableStateOf(0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.player_report)) },
        text = {
            Column {
                reasons.forEachIndexed { i, r ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = selected == i, role = Role.RadioButton) { selected = i },
                        verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = selected == i, onClick = null)
                        Text(r, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSend(reasons[selected]) }) { Text(stringResource(R.string.player_report_send)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.player_cancel)) } },
    )
}

internal const val GAME_TAG = "player-game"

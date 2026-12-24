package io.github.byoernn.truegames.ui.parental

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.data.parental.ParentalPin
import io.github.byoernn.truegames.model.ParentalPolicy
import io.github.byoernn.truegames.model.ParentalSettings
import io.github.byoernn.truegames.model.ParentalState

/** Entry in the settings. The child may see that the mode exists, but not what it hides. */
@Composable
fun ParentalCard(state: ParentalState, onOpen: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Heading(R.string.parental_title)
            Text(stringResource(if (state == ParentalState.Off) R.string.parental_card_off else R.string.parental_card_on), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = onOpen) { Text(stringResource(if (state == ParentalState.Off) R.string.parental_setup else R.string.parental_open)) }
        }
    }
}

/** Band above all screens while the parents have unlocked the mode. */
@Composable
fun UnlockedBanner(onLock: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.parental_unlocked), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onLock) { Text(stringResource(R.string.parental_lock)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParentalScreen(ui: ParentalUi, actions: ParentalActions, onBack: () -> Unit) {
    LaunchedEffect(Unit) { actions.clearError() }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.parental_title)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
        )
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when (val s = ui.state) {
                ParentalState.Off -> Setup(ui, actions)
                ParentalState.Damaged -> Text(stringResource(R.string.parental_damaged), style = MaterialTheme.typography.bodyLarge)
                is ParentalState.Active -> if (ui.unlocked) Manage(s.settings, ui, actions) else Unlock(ui, actions)
            }
        }
    }
    ui.newCode?.let { code ->
        AlertDialog(
            onDismissRequest = {}, // only the button: the code is never shown again
            title = { Text(stringResource(R.string.parental_code_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(code, style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Monospace))
                    Text(stringResource(R.string.parental_code_text))
                }
            },
            confirmButton = { TextButton(onClick = actions.codeNoted) { Text(stringResource(R.string.parental_code_noted)) } },
        )
    }
}

@Composable
private fun Setup(ui: ParentalUi, actions: ParentalActions) {
    var age by remember { mutableIntStateOf(0) }
    Text(stringResource(R.string.parental_intro), style = MaterialTheme.typography.bodyMedium)
    LevelChoice(age, ui.catalogMaxAge) { age = it }
    Heading(R.string.parental_pin)
    Text(stringResource(R.string.parental_pin_hint), style = MaterialTheme.typography.bodyMedium)
    NewPin(R.string.parental_enable, !ui.busy) { actions.enable(it, age) }
    ErrorText(ui.error)
    Text(stringResource(R.string.parental_limits), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Unlock(ui: ParentalUi, actions: ParentalActions) {
    var pin by remember { mutableStateOf("") }
    var forgotten by remember { mutableStateOf(false) }
    if (!forgotten) {
        Text(stringResource(R.string.parental_unlock_text), style = MaterialTheme.typography.bodyMedium)
        PinField(pin, R.string.parental_pin) { pin = it }
        ErrorText(ui.error)
        Button(enabled = !ui.busy && pin.length == ParentalPin.LENGTH, onClick = { actions.unlock(pin); pin = "" },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.parental_unlock)) }
        TextButton(onClick = { forgotten = true; pin = ""; actions.clearError() }) { Text(stringResource(R.string.parental_forgotten)) }
    } else {
        var code by remember { mutableStateOf("") }
        Text(stringResource(R.string.parental_recover_text), style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(value = code, onValueChange = { code = it.take(20) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.parental_code)) })
        NewPin(R.string.parental_recover, !ui.busy && code.isNotBlank()) { actions.recover(code, it) }
        ErrorText(ui.error)
        TextButton(onClick = { forgotten = false; actions.clearError() }) { Text(stringResource(R.string.back)) }
    }
}

@Composable
private fun Manage(settings: ParentalSettings, ui: ParentalUi, actions: ParentalActions) {
    var confirmOff by remember { mutableStateOf(false) }
    ErrorText(ui.error)
    LevelChoice(settings.maxAge, ui.catalogMaxAge, actions.setMaxAge)
    HorizontalDivider()
    Heading(R.string.parental_games)
    Text(stringResource(R.string.parental_games_hint), style = MaterialTheme.typography.bodyMedium)
    val (games, own) = ui.items.partition { it.usk != null }
    Column { games.forEach { ItemRow(it, actions) } }
    if (own.isNotEmpty()) {
        Heading(R.string.parental_own)
        Text(stringResource(R.string.parental_own_hint), style = MaterialTheme.typography.bodyMedium)
        Column { own.forEach { ItemRow(it, actions) } }
    }
    HorizontalDivider()
    SwitchRow(stringResource(R.string.parental_login), stringResource(R.string.parental_login_hint), settings.allowLogin, true, actions.setAllowLogin)
    HorizontalDivider()
    Heading(R.string.parental_change_pin)
    NewPin(R.string.parental_change_pin, !ui.busy, actions.changePin)
    if (ui.pinChanged) Text(stringResource(R.string.parental_pin_changed), style = MaterialTheme.typography.bodyMedium)
    HorizontalDivider()
    OutlinedButton(onClick = { confirmOff = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.parental_disable)) }
    if (confirmOff) {
        AlertDialog(
            onDismissRequest = { confirmOff = false },
            title = { Text(stringResource(R.string.parental_disable_title)) },
            text = { Text(stringResource(R.string.parental_disable_text)) },
            confirmButton = { TextButton(onClick = { confirmOff = false; actions.disable() }) { Text(stringResource(R.string.parental_disable)) } },
            dismissButton = { TextButton(onClick = { confirmOff = false }) { Text(stringResource(R.string.diag_cancel)) } },
        )
    }
}

@Composable
private fun LevelChoice(selected: Int, catalogMaxAge: Int, onSelect: (Int) -> Unit) {
    Heading(R.string.parental_level)
    Column(Modifier.selectableGroup()) {
        ParentalPolicy.LEVELS.forEach { level ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = level == selected, role = Role.RadioButton) { onSelect(level) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RadioButton(selected = level == selected, onClick = null)
                Column {
                    Text(if (level == 0) stringResource(R.string.parental_level_0) else stringResource(R.string.parental_level_n, level))
                    if (level > catalogMaxAge) Text(stringResource(R.string.parental_level_note, catalogMaxAge),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun ItemRow(item: ParentalItem, actions: ParentalActions) = SwitchRow(
    title = item.title,
    subtitle = when {
        item.usk != null -> stringResource(R.string.badge_usk, item.usk)
        item.browser -> stringResource(R.string.parental_browser_link)
        else -> stringResource(R.string.badge_own)
    },
    checked = item.allowed, enabled = !item.browser, onChange = { actions.setAllowed(item, it) },
)

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** PIN twice. The button works only if both match and the PIN is not too simple. */
@Composable
private fun NewPin(button: Int, enabled: Boolean, onPin: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val simple = ParentalPin.check(pin) == ParentalPin.Problem.TOO_SIMPLE
    val differs = again.length == ParentalPin.LENGTH && again != pin
    PinField(pin, R.string.parental_pin_new, if (simple) R.string.parental_pin_simple else null) { pin = it }
    PinField(again, R.string.parental_pin_again, if (differs) R.string.parental_pin_differs else null) { again = it }
    Button(enabled = enabled && ParentalPin.check(pin) == null && pin == again, onClick = { onPin(pin); pin = ""; again = "" },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("new_pin_button")) { Text(stringResource(button)) }
}

@Composable
private fun PinField(value: String, label: Int, error: Int? = null, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = { v -> onChange(v.filter { it in '0'..'9' }.take(ParentalPin.LENGTH)) },
        singleLine = true, label = { Text(stringResource(label)) }, isError = error != null,
        supportingText = error?.let { { Text(stringResource(it)) } },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ErrorText(error: ParentalError?) {
    val text = when (error) {
        null -> return
        ParentalError.Wrong -> stringResource(R.string.parental_wrong)
        is ParentalError.Wait -> stringResource(R.string.parental_wait, waitText(error.ms))
        ParentalError.Storage -> stringResource(R.string.parental_storage)
    }
    Text(text, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
}

/** 30 s → "0:30", 15 min → "15:00". Rounded up, so the attempt after it works. */
internal fun waitText(ms: Long): String {
    val s = (ms + 999) / 1000
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

@Composable
private fun Heading(text: Int) =
    Text(stringResource(text), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })

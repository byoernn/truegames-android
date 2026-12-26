package io.github.byoernn.truegames.ui.parental

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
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
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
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

/**
 * Leaving the parents' area locks it, whichever way: back, a tab, a link. Only [stayOpen] keeps the app unlocked,
 * for adding links, imports or updates.
 */
@Composable
internal fun LockOnLeave(inside: Boolean?, stayOpen: Boolean, onLeft: (lock: Boolean) -> Unit) {
    var wasInside by remember { mutableStateOf(false) }
    LaunchedEffect(inside) {
        if (inside == null) return@LaunchedEffect // no screen yet
        if (wasInside && !inside) onLeft(!stayOpen)
        wasInside = inside
    }
}

/** Band above the other screens while the parents keep the app unlocked. */
@Composable
fun UnlockedBanner(onLock: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.parental_unlocked), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onLock) { Text(stringResource(R.string.parental_lock)) }
        }
    }
}

/** Steps inside the screen. Back leads to [MAIN] first, then out. */
private enum class Page { MAIN, NEW_PIN, FORGOTTEN }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParentalScreen(ui: ParentalUi, actions: ParentalActions, onBack: () -> Unit, onStayOpen: () -> Unit = {}) {
    LaunchedEffect(Unit) { actions.clearError() }
    // Switching on, unlocking and locking all lead back to the first step.
    var page by rememberSaveable(ui.state == ParentalState.Off, ui.unlocked) { mutableStateOf(Page.MAIN) }
    var age by rememberSaveable { mutableIntStateOf(0) }
    val open: (Page) -> Unit = { actions.clearError(); page = it }
    LaunchedEffect(ui.pinChanged) { if (ui.pinChanged) page = Page.MAIN }
    BackHandler(enabled = page != Page.MAIN) { open(Page.MAIN) }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.parental_title)) },
            navigationIcon = {
                IconButton(onClick = { if (page == Page.MAIN) onBack() else open(Page.MAIN) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                }
            },
        )
        key(page) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                when (val s = ui.state) {
                    ParentalState.Off ->
                        if (page == Page.NEW_PIN) NewPin(ui) { actions.enable(it, age) }
                        else Setup(age, ui.catalogMaxAge, { age = it }) { open(Page.NEW_PIN) }
                    ParentalState.Damaged -> Text(stringResource(R.string.parental_damaged), style = MaterialTheme.typography.bodyLarge)
                    is ParentalState.Active -> when {
                        !ui.unlocked && page == Page.FORGOTTEN -> Recover(ui, actions)
                        !ui.unlocked -> Unlock(ui, actions) { open(Page.FORGOTTEN) }
                        page == Page.NEW_PIN -> NewPin(ui, actions.changePin)
                        else -> Manage(s.settings, ui, actions, onStayOpen) { open(Page.NEW_PIN) }
                    }
                }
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
private fun Setup(age: Int, catalogMaxAge: Int, onAge: (Int) -> Unit, onNext: () -> Unit) {
    Text(stringResource(R.string.parental_intro), style = MaterialTheme.typography.bodyMedium)
    LevelChoice(age, catalogMaxAge, onAge)
    WideButton(R.string.parental_next, onClick = onNext)
    Text(stringResource(R.string.parental_limits), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Unlock(ui: ParentalUi, actions: ParentalActions, onForgotten: () -> Unit) {
    PinEntry(R.string.parental_unlock_title, stringResource(R.string.parental_unlock_text), errorText(ui.error), ui.busy, actions.unlock)
    TextButton(onClick = onForgotten) { Text(stringResource(R.string.parental_forgotten)) }
}

/** Recovery code first, then the new PIN. The store checks both together, so a wrong code leads back to the code. */
@Composable
private fun Recover(ui: ParentalUi, actions: ParentalActions) {
    var code by remember { mutableStateOf("") }
    var codeDone by remember { mutableStateOf(false) }
    LaunchedEffect(ui.error) { if (ui.error != null) codeDone = false }
    if (codeDone) {
        NewPin(ui) { actions.recover(code, it) }
    } else {
        val next = { if (code.isNotBlank()) { actions.clearError(); codeDone = true } }
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.requestFocus() }
        Text(stringResource(R.string.parental_recover_text), style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(value = code, onValueChange = { code = it.take(20) }, singleLine = true, modifier = Modifier.fillMaxWidth().focusRequester(focus),
            label = { Text(stringResource(R.string.parental_code)) }, isError = ui.error != null, supportingText = errorText(ui.error)?.let { { Text(it) } },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next), keyboardActions = KeyboardActions(onNext = { next() }))
        WideButton(R.string.parental_next, enabled = code.isNotBlank(), onClick = next)
    }
}

@Composable
private fun Manage(settings: ParentalSettings, ui: ParentalUi, actions: ParentalActions, onStayOpen: () -> Unit, onChangePin: () -> Unit) {
    var confirmOff by remember { mutableStateOf(false) }
    errorText(ui.error)?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
    if (ui.pinChanged) Text(stringResource(R.string.parental_pin_changed), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    Text(stringResource(R.string.parental_auto_lock), style = MaterialTheme.typography.bodyMedium)
    OutlinedButton(onClick = onStayOpen, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.parental_stay_open)) }
    HorizontalDivider()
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
    OutlinedButton(onClick = onChangePin, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.parental_change_pin)) }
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

/** Choose, then repeat, like the PIN setup of the phone. Each step ends with the last digit; equal PINs are saved at once. */
@Composable
private fun NewPin(ui: ParentalUi, onPin: (String) -> Unit) {
    var first by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(ui.error) { if (ui.error != null) first = null }
    val chosen = first
    PinEntry(
        title = if (chosen == null) R.string.parental_pin_new else R.string.parental_pin_again,
        text = stringResource(if (chosen == null) R.string.parental_pin_hint else R.string.parental_pin_again_hint),
        error = problem?.let { stringResource(it) } ?: errorText(ui.error),
        busy = ui.busy,
    ) { pin ->
        problem = null
        when {
            chosen == null -> if (ParentalPin.check(pin) == null) first = pin else problem = R.string.parental_pin_simple
            pin == chosen -> onPin(pin)
            else -> problem = R.string.parental_pin_differs
        }
    }
    if (chosen != null) TextButton(enabled = !ui.busy, onClick = { first = null; problem = null }) { Text(stringResource(R.string.parental_pin_other)) }
}

/** One PIN on its own: the keyboard opens at once, and the last digit submits. No button needed. */
@Composable
private fun PinEntry(title: Int, text: String, error: String?, busy: Boolean, onComplete: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val label = stringResource(title)
    LaunchedEffect(Unit) { focus.requestFocus() }
    Heading(title)
    Text(text, style = MaterialTheme.typography.bodyMedium)
    BasicTextField(
        value = pin,
        onValueChange = { v ->
            val digits = v.filter { it in '0'..'9' }.take(ParentalPin.LENGTH)
            if (busy || digits == pin) return@BasicTextField
            if (digits.length == ParentalPin.LENGTH) { pin = ""; onComplete(digits) } else pin = digits
        },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = {}), // keeps the keyboard open while digits are missing
        modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("pin").semantics { contentDescription = label },
        decorationBox = { PinDots(pin.length, error != null) }, // the digits themselves are never drawn
    )
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (error != null) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Assertive })
}

@Composable
private fun PinDots(filled: Int, error: Boolean) {
    val color = if (error && filled == 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        repeat(ParentalPin.LENGTH) { i ->
            Box(Modifier.size(18.dp).border(2.dp, color, CircleShape).background(if (i < filled) color else Color.Transparent, CircleShape))
        }
    }
}

@Composable
private fun WideButton(text: Int, enabled: Boolean = true, onClick: () -> Unit) =
    Button(enabled = enabled, onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(text)) }

@Composable
private fun errorText(error: ParentalError?): String? = when (error) {
    null -> null
    ParentalError.Wrong -> stringResource(R.string.parental_wrong)
    is ParentalError.Wait -> stringResource(R.string.parental_wait, waitText(error.ms))
    ParentalError.Storage -> stringResource(R.string.parental_storage)
}

/** 30 s → "0:30", 15 min → "15:00". Rounded up, so the attempt after it works. */
internal fun waitText(ms: Long): String {
    val s = (ms + 999) / 1000
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

@Composable
private fun Heading(text: Int) =
    Text(stringResource(text), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })

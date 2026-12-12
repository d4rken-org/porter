package eu.darken.porter.manager.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.StopCircle
import androidx.compose.material.icons.twotone.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.R
import eu.darken.porter.manager.adb.ADB_TCP_PORT_RANGE
import eu.darken.porter.manager.adb.AdbTcpPortChoice
import eu.darken.porter.manager.adb.adbTcpPortChangePending
import eu.darken.porter.manager.adb.adbTcpSwitchPort
import eu.darken.porter.manager.adb.isValidAdbTcpPort
import eu.darken.porter.manager.adb.parseAdbTcpPort
import eu.darken.porter.manager.ui.PorterScaffold
import eu.darken.porter.manager.ui.SettingsCategory
import eu.darken.porter.manager.ui.SettingsDetailSwitch
import eu.darken.porter.manager.ui.SettingsMainSwitch

internal data class AdbTcpModeUiState(
    val adbTcpMode: Boolean,
    /** The port Android reports ADB on, `<= 0` when it is not on TCP. */
    val port: Int,
    val closing: Boolean,
    val startOnBoot: Boolean = false,
    val stopAfterBootStart: Boolean = false,
    val portChoice: AdbTcpPortChoice = AdbTcpPortChoice.DEFAULT,
    val customPort: Int? = null,
)

internal data class AdbTcpModeActions(
    val onBack: () -> Unit,
    val onAdbTcpModeChange: (Boolean) -> Unit,
    val onClose: () -> Unit,
    val onStopAfterBootStartChange: (Boolean) -> Unit = {},
    val onPortChoiceChange: (AdbTcpPortChoice) -> Unit,
    /** Only called with ports that pass [isValidAdbTcpPort]. */
    val onCustomPortChange: (Int) -> Unit,
)

@Composable
internal fun AdbTcpModeContent(state: AdbTcpModeUiState, actions: AdbTcpModeActions, modifier: Modifier = Modifier) {
    // The custom port field's text, saved once typing is done, not on the way: "6553" while typing
    // "65536". Whatever pauses the page first (a rotation, another app) is not done; the page saves
    // before it closes and before the enable dialog names the port.
    var customText by rememberSaveable { mutableStateOf(state.customPort?.toString() ?: "") }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val commitCustom by rememberUpdatedState {
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            parseAdbTcpPort(customText)?.let { if (it != state.customPort) actions.onCustomPortChange(it) }
        }
    }
    val focusManager = LocalFocusManager.current
    val back = {
        commitCustom()
        focusManager.clearFocus()
        actions.onBack()
    }
    BackHandler(onBack = back)
    PorterScaffold(stringResource(R.string.adb_tcp_page_title), onBack = back) { padding ->
        Column(modifier.padding(padding).consumeWindowInsets(padding).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            SettingsMainSwitch(stringResource(R.string.adb_tcp_use), state.adbTcpMode, onCheckedChange = {
                commitCustom()
                focusManager.clearFocus()
                actions.onAdbTcpModeChange(it)
            })
            PageText(stringResource(R.string.settings_adb_tcp_mode_plain))
            if (state.adbTcpMode) {
                val color = MaterialTheme.colorScheme.error
                Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.TwoTone.Warning, null, Modifier.padding(top = 1.dp).size(18.dp), tint = color)
                    Text(stringResource(R.string.settings_adb_tcp_mode_caveat), style = MaterialTheme.typography.bodyMedium, color = color)
                }
            }
            TcpStatus(state, actions.onClose)
            PortChoice(state, actions, customText, { customText = it }, commitCustom)
            BootStartSection(state, actions.onStopAfterBootStartChange)
            SettingsCategory(stringResource(R.string.settings_how_it_works))
            PageText(
                if (state.portChoice == AdbTcpPortChoice.RANDOM) stringResource(R.string.adb_tcp_how_switch_random)
                else stringResource(R.string.adb_tcp_how_switch, adbTcpSwitchPort(state.portChoice, state.customPort)),
                muted = true,
            )
            PageText(stringResource(R.string.adb_tcp_how_approval), muted = true)
            PageText(stringResource(R.string.adb_tcp_how_restart), muted = true)
        }
    }
}

/** Only a start after boot with ADB on TCP has a switch to TCP to stop after. */
@Composable
private fun BootStartSection(state: AdbTcpModeUiState, onStopAfterBootStartChange: (Boolean) -> Unit) {
    SettingsCategory(stringResource(R.string.settings_start_on_boot))
    val needs = listOfNotNull(
        if (state.startOnBoot) null else stringResource(R.string.adb_tcp_stop_after_boot_needs_boot),
        if (state.adbTcpMode) null else stringResource(R.string.adb_tcp_stop_after_boot_needs_tcp),
    )
    SettingsDetailSwitch(stringResource(R.string.adb_tcp_stop_after_boot), Icons.TwoTone.StopCircle, state.stopAfterBootStart,
        stringResource(R.string.adb_tcp_stop_after_boot_summary), onStopAfterBootStartChange,
        enabled = needs.isEmpty(), note = needs.joinToString("\n").ifEmpty { null })
}

@Composable
private fun TcpStatus(state: AdbTcpModeUiState, onClose: () -> Unit) {
    val open = state.port > 0
    val text = when {
        state.closing && open -> stringResource(R.string.adb_tcp_status_closing, state.port)
        open && state.adbTcpMode -> stringResource(R.string.adb_tcp_status_open, state.port)
        open -> stringResource(R.string.adb_tcp_status_open_setting_off, state.port)
        state.adbTcpMode -> stringResource(R.string.adb_tcp_status_pending)
        else -> stringResource(R.string.adb_tcp_status_off)
    }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.padding(top = 6.dp).size(10.dp).clip(CircleShape)
                .background(if (open && !state.closing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline))
            Column(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text, style = MaterialTheme.typography.bodyMedium)
                if (open && state.adbTcpMode && !state.closing) {
                    Text(stringResource(R.string.adb_tcp_status_reopens), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (open) {
            TextButton(onClick = onClose, enabled = !state.closing, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.settings_adb_tcp_mode_close_confirm))
            }
        } else Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun PortChoice(
    state: AdbTcpModeUiState,
    actions: AdbTcpModeActions,
    customText: String,
    onCustomTextChange: (String) -> Unit,
    commitCustom: () -> Unit,
) {
    // The open port Random was chosen for, keyed on it so a later port, even the same number, starts clean.
    var randomChosenFor by rememberSaveable(state.port) { mutableIntStateOf(0) }
    val focusManager = LocalFocusManager.current
    fun select(choice: AdbTcpPortChoice) {
        if (choice == state.portChoice) return
        randomChosenFor = if (choice == AdbTcpPortChoice.RANDOM && state.port > 0) state.port else 0
        actions.onPortChoiceChange(choice)
    }

    SettingsCategory(stringResource(R.string.adb_tcp_port))
    Column(Modifier.selectableGroup()) {
        PortOption(state.portChoice == AdbTcpPortChoice.DEFAULT, stringResource(R.string.adb_tcp_port_default),
            stringResource(R.string.adb_tcp_port_default_summary, PorterSettings.ADB_TCP_MODE_DEFAULT_PORT)) { select(AdbTcpPortChoice.DEFAULT) }
        PortOption(state.portChoice == AdbTcpPortChoice.RANDOM, stringResource(R.string.adb_tcp_port_random),
            stringResource(R.string.adb_tcp_port_random_summary, PorterSettings.ADB_TCP_MODE_DEFAULT_PORT)) { select(AdbTcpPortChoice.RANDOM) }
        PortOption(state.portChoice == AdbTcpPortChoice.CUSTOM, stringResource(R.string.adb_tcp_port_custom),
            stringResource(R.string.adb_tcp_port_custom_summary)) { select(AdbTcpPortChoice.CUSTOM) }
    }
    if (state.portChoice == AdbTcpPortChoice.CUSTOM) {
        val latestCommit by rememberUpdatedState(commitCustom)
        DisposableEffect(Unit) { onDispose { latestCommit() } }
        // Only leaving the field ends typing, not the unfocused state it starts in.
        var focused by remember { mutableStateOf(false) }
        OutlinedTextField(
            value = customText,
            onValueChange = onCustomTextChange,
            modifier = Modifier.padding(start = 56.dp, end = 16.dp, bottom = 4.dp).fillMaxWidth()
                .onFocusChanged {
                    if (focused && !it.isFocused) commitCustom()
                    focused = it.isFocused
                },
            label = { Text(stringResource(R.string.adb_tcp_port)) },
            singleLine = true,
            isError = customText.isNotBlank() && parseAdbTcpPort(customText) == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            supportingText = { Text(stringResource(R.string.adb_tcp_port_custom_hint, ADB_TCP_PORT_RANGE.first, ADB_TCP_PORT_RANGE.last)) },
        )
    }
    if (adbTcpPortChangePending(state.port, state.portChoice, state.customPort, state.port > 0 && randomChosenFor == state.port)) {
        PageText(stringResource(R.string.adb_tcp_port_applies_next), muted = true)
    }
}

@Composable
private fun PortOption(selected: Boolean, title: String, summary: String, onSelect: () -> Unit) {
    Row(Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onSelect)
        .padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.Top) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.padding(start = 16.dp).weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

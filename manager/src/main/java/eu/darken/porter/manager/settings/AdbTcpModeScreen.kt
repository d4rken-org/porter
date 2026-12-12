package eu.darken.porter.manager.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.StopCircle
import androidx.compose.material.icons.twotone.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.R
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
)

internal data class AdbTcpModeActions(
    val onBack: () -> Unit,
    val onAdbTcpModeChange: (Boolean) -> Unit,
    val onClose: () -> Unit,
    val onStopAfterBootStartChange: (Boolean) -> Unit = {},
)

@Composable
internal fun AdbTcpModeContent(state: AdbTcpModeUiState, actions: AdbTcpModeActions, modifier: Modifier = Modifier) {
    PorterScaffold(stringResource(R.string.adb_tcp_page_title), onBack = actions.onBack) { padding ->
        Column(modifier.padding(padding).consumeWindowInsets(padding).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            SettingsMainSwitch(stringResource(R.string.adb_tcp_use), state.adbTcpMode, onCheckedChange = actions.onAdbTcpModeChange)
            PageText(stringResource(R.string.settings_adb_tcp_mode_plain))
            if (state.adbTcpMode) {
                val color = MaterialTheme.colorScheme.error
                Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.TwoTone.Warning, null, Modifier.padding(top = 1.dp).size(18.dp), tint = color)
                    Text(stringResource(R.string.settings_adb_tcp_mode_caveat), style = MaterialTheme.typography.bodyMedium, color = color)
                }
            }
            TcpStatus(state, actions.onClose)
            BootStartSection(state, actions.onStopAfterBootStartChange)
            SettingsCategory(stringResource(R.string.settings_how_it_works))
            PageText(stringResource(R.string.adb_tcp_how_switch, PorterSettings.ADB_TCP_MODE_PORT), muted = true)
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

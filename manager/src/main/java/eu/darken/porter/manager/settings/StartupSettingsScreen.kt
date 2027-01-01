package eu.darken.porter.manager.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.Autorenew
import androidx.compose.material.icons.twotone.Info
import androidx.compose.material.icons.twotone.Link
import androidx.compose.material.icons.twotone.NotificationsOff
import androidx.compose.material.icons.twotone.PlayArrow
import androidx.compose.material.icons.twotone.RestartAlt
import androidx.compose.material.icons.twotone.SettingsEthernet
import androidx.compose.material.icons.twotone.SystemUpdate
import androidx.compose.material.icons.twotone.UsbOff
import androidx.compose.material.icons.twotone.Wifi
import androidx.compose.material.icons.twotone.WifiOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import eu.darken.porter.manager.R
import eu.darken.porter.manager.ui.DetailsSheet
import eu.darken.porter.manager.ui.DetailsSheetToggle
import eu.darken.porter.manager.ui.PorterScaffold
import eu.darken.porter.manager.ui.SettingsCategory
import eu.darken.porter.manager.ui.SettingsDetailSwitch
import eu.darken.porter.manager.ui.SettingsItem

/** Toggle states and already-resolved row labels; the activity owns the preference reads. */
internal data class StartupSettingsUiState(
    val startOnBoot: Boolean,
    /** Final switch availability: turning it off is never blocked. */
    val startOnBootEnabled: Boolean,
    val startOnBootSupported: Boolean = true,
    val primaryUser: Boolean = true,
    /** Requirements start on boot is missing, counted only while it is on. */
    val bootAttention: Int = 0,
    val togglesBusy: Boolean = false,
    val watchdog: Boolean,
    val autoUpdateService: Boolean,
    val autoUpdateServiceEnabled: Boolean,
    val showWirelessDebuggingOff: Boolean = false,
    val wirelessDebuggingOff: Boolean = false,
    val showUsbDebuggingOff: Boolean = false,
    val usbDebuggingOff: Boolean = false,
    val showAdbTcpMode: Boolean = false,
    val adbTcpMode: Boolean = false,
    val showPairingMethod: Boolean,
    val pairingMethodLabel: String,
    val showTcpPort: Boolean,
    val tcpPortLabel: String,
    val tcpPortNeedsRestart: Boolean,
    val showBatteryAction: Boolean = false,
    val showAlertsAction: Boolean = false,
)

internal data class StartupSettingsActions(
    val onBack: () -> Unit,
    val onStartOnBootChange: (Boolean) -> Unit,
    val onStartOnBootDetails: () -> Unit,
    val onWatchdogChange: (Boolean) -> Unit,
    val onAutoUpdateServiceChange: (Boolean) -> Unit,
    val onWirelessDebuggingOffChange: (Boolean) -> Unit,
    val onUsbDebuggingOffChange: (Boolean) -> Unit,
    val onAdbTcpModeChange: (Boolean) -> Unit,
    val onAdbTcpModeDetails: () -> Unit,
    val onPairingMethod: () -> Unit,
    val onTcpPort: () -> Unit,
    val onBatteryOptimization: () -> Unit,
    val onNotificationSettings: () -> Unit,
)

internal fun tcpPortIcon(needsRestart: Boolean): ImageVector =
    if (needsRestart) Icons.TwoTone.RestartAlt else Icons.TwoTone.Wifi

private const val SHEET_AUTO_UPDATE = "auto_update"
private const val SHEET_WIRELESS_OFF = "wireless_off"
private const val SHEET_USB_OFF = "usb_off"

@Composable
internal fun StartupSettingsContent(state: StartupSettingsUiState, actions: StartupSettingsActions, modifier: Modifier = Modifier) {
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }
    PorterScaffold(stringResource(R.string.porter_startup), onBack = actions.onBack) { padding ->
        Column(modifier.padding(padding).consumeWindowInsets(padding).verticalScroll(rememberScrollState())) {
            SettingsDetailSwitch(stringResource(R.string.settings_start_on_boot), Icons.TwoTone.PlayArrow, state.startOnBoot,
                stringResource(R.string.settings_start_on_boot_plain), actions.onStartOnBootChange,
                enabled = state.startOnBootEnabled,
                note = when {
                    !state.startOnBootSupported -> stringResource(R.string.settings_start_on_boot_summary)
                    !state.primaryUser -> stringResource(R.string.start_on_boot_req_user_missing)
                    else -> null
                },
                attention = if (state.bootAttention > 0) pluralStringResource(R.plurals.settings_needs_attention, state.bootAttention, state.bootAttention) else null,
                detailsLabel = stringResource(R.string.settings_start_on_boot_details_link), onDetails = actions.onStartOnBootDetails)
            SettingsDetailSwitch(stringResource(R.string.settings_watchdog), Icons.TwoTone.Autorenew, state.watchdog,
                stringResource(R.string.settings_watchdog_summary), actions.onWatchdogChange, enabled = !state.togglesBusy)
            SettingsDetailSwitch(stringResource(R.string.porter_service_auto_update), Icons.TwoTone.SystemUpdate, state.autoUpdateService,
                stringResource(R.string.porter_service_auto_update_summary), actions.onAutoUpdateServiceChange,
                enabled = state.autoUpdateServiceEnabled,
                note = if (state.autoUpdateServiceEnabled) null else stringResource(R.string.porter_service_update_primary),
                onDetails = { sheet = SHEET_AUTO_UPDATE })
            if (state.showBatteryAction) SettingsItem(stringResource(R.string.porter_background_operation), Icons.TwoTone.Info,
                stringResource(R.string.snackbar_battery_optimization_home), onClick = actions.onBatteryOptimization)
            if (state.showAlertsAction) SettingsItem(stringResource(R.string.settings_alerts_blocked_title), Icons.TwoTone.NotificationsOff,
                stringResource(R.string.settings_alerts_blocked_summary), onClick = actions.onNotificationSettings)
            if (state.showAdbTcpMode || state.showWirelessDebuggingOff || state.showUsbDebuggingOff || state.showPairingMethod || state.showTcpPort) {
                SettingsCategory(stringResource(R.string.settings_advanced))
            }
            if (state.showAdbTcpMode) SettingsDetailSwitch(stringResource(R.string.settings_adb_tcp_mode), Icons.TwoTone.SettingsEthernet,
                state.adbTcpMode, stringResource(R.string.settings_adb_tcp_mode_plain), actions.onAdbTcpModeChange,
                caveat = if (state.adbTcpMode) stringResource(R.string.settings_adb_tcp_mode_caveat) else null,
                detailsLabel = stringResource(R.string.settings_adb_tcp_mode_details_link), onDetails = actions.onAdbTcpModeDetails)
            if (state.showWirelessDebuggingOff) SettingsDetailSwitch(stringResource(R.string.settings_wireless_debugging_off), Icons.TwoTone.WifiOff,
                state.wirelessDebuggingOff, stringResource(R.string.settings_wireless_debugging_off_summary), actions.onWirelessDebuggingOffChange,
                onDetails = { sheet = SHEET_WIRELESS_OFF })
            if (state.showUsbDebuggingOff) SettingsDetailSwitch(stringResource(R.string.settings_usb_debugging_off), Icons.TwoTone.UsbOff,
                state.usbDebuggingOff, stringResource(R.string.settings_usb_debugging_off_summary), actions.onUsbDebuggingOffChange,
                onDetails = { sheet = SHEET_USB_OFF })
            if (state.showPairingMethod) {
                SettingsItem(stringResource(R.string.porter_pairing_method), Icons.TwoTone.Link,
                    stringResource(R.string.settings_pairing_method_summary), value = state.pairingMethodLabel,
                    onClick = actions.onPairingMethod)
            }
            if (state.showTcpPort) {
                SettingsItem(stringResource(R.string.settings_tcp_port), tcpPortIcon(state.tcpPortNeedsRestart),
                    stringResource(R.string.settings_tcp_port_summary), value = state.tcpPortLabel, showValueArrow = false,
                    onClick = actions.onTcpPort)
            }
        }
    }
    val dismiss = { sheet = null }
    when (sheet) {
        SHEET_AUTO_UPDATE -> DetailsSheet(stringResource(R.string.porter_service_auto_update), Icons.TwoTone.SystemUpdate,
            stringResource(R.string.porter_service_auto_update_summary),
            listOf(stringResource(R.string.porter_service_auto_update_details)), dismiss,
            DetailsSheetToggle(state.autoUpdateService, state.autoUpdateServiceEnabled, actions.onAutoUpdateServiceChange))
        SHEET_WIRELESS_OFF -> if (state.showWirelessDebuggingOff) DetailsSheet(stringResource(R.string.settings_wireless_debugging_off),
            Icons.TwoTone.WifiOff, stringResource(R.string.settings_wireless_debugging_off_summary),
            listOf(stringResource(R.string.settings_wireless_debugging_off_details)), dismiss,
            DetailsSheetToggle(state.wirelessDebuggingOff, true, actions.onWirelessDebuggingOffChange))
        SHEET_USB_OFF -> if (state.showUsbDebuggingOff) DetailsSheet(stringResource(R.string.settings_usb_debugging_off),
            Icons.TwoTone.UsbOff, stringResource(R.string.settings_usb_debugging_off_summary),
            listOf(stringResource(R.string.settings_usb_debugging_off_details)), dismiss,
            DetailsSheetToggle(state.usbDebuggingOff, true, actions.onUsbDebuggingOffChange))
    }
}

package eu.darken.porter.manager.settings

import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.darken.porter.manager.BuildConfig
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.R
import eu.darken.porter.manager.adb.AdbTcpMode
import eu.darken.porter.manager.adb.AdbTcpPortChoice
import eu.darken.porter.manager.adb.adbTcpSwitchPort
import eu.darken.porter.manager.ui.ComposeActivity
import eu.darken.porter.manager.ui.MessageDialog
import eu.darken.porter.manager.utils.EnvironmentUtils
import eu.darken.porter.manager.utils.SettingsHelper
import eu.darken.porter.manager.utils.SettingsPage

/**
 * The start on boot, watchdog and ADB over TCP switches with the dialogs they lead through, for
 * every screen that shows one of them. Each screen has its own [SettingsViewModel].
 */
abstract class StartupToggleActivity : ComposeActivity() {
    protected val model: SettingsViewModel by viewModels()
    private val battery = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { model.batteryResult() }

    /**
     * Bumped on every resume. What these screens report can be changed from outside them, so the
     * reads are keyed on this as well as on the preferences.
     */
    protected var resumed by mutableIntStateOf(0)
        private set

    override fun onResume() {
        super.onResume()
        resumed++
        AdbTcpMode.screenShown()
        if (model.awaitingAlerts.value) model.alertsResult()
    }

    override fun onPause() {
        AdbTcpMode.screenHidden()
        super.onPause()
    }

    protected fun setAdbTcpMode(enabled: Boolean) {
        if (enabled) model.show(DIALOG_ADB_TCP_MODE)
        else {
            PorterSettings.setAdbTcpMode(false)
            offerAdbTcpClose()
        }
    }

    /** Offers to close the port, unless it is closed or a close is already running. */
    protected fun offerAdbTcpClose() {
        if (EnvironmentUtils.getAdbTcpPort() > 0 && !AdbTcpMode.isClosing.value) model.show(DIALOG_ADB_TCP_CLOSE)
    }

    /** Opens Android's battery exemption with no toggle waiting on its answer. */
    protected fun requestBatteryExemption() {
        if (!SettingsHelper.requestIgnoreBatteryOptimizations(this)) batteryScreenUnavailable()
    }

    protected fun openNotificationSettings() = SettingsPage.Notifications.NotificationSettings.launch(this)

    /** Whether [ToggleDialogs] draws [dialog]. */
    protected fun isToggleDialog(dialog: String?) = dialog in TOGGLE_DIALOGS

    /** Draws [dialog] when it is one of the toggle dialogs. */
    @Composable
    protected fun ToggleDialogs(dialog: String?) {
        val unreachablePort by AdbTcpMode.unreachablePort.collectAsStateWithLifecycle()
        unreachablePort?.let { AdbUnreachableDialog(it) }
        val dismiss = { model.show(null) }
        when (dialog) {
            DIALOG_ADB_TCP_MODE -> MessageDialog(stringResource(R.string.settings_adb_tcp_mode_enable_title), adbTcpEnableMessage(), dismiss,
                stringResource(R.string.settings_adb_tcp_mode_enable_confirm), onConfirm = { PorterSettings.setAdbTcpMode(true); dismiss() })
            DIALOG_ADB_TCP_CLOSE -> {
                val port = remember { EnvironmentUtils.getAdbTcpPort() }
                AlertDialog(
                    onDismissRequest = dismiss,
                    title = { Text(stringResource(R.string.settings_adb_tcp_mode_close_title, port)) },
                    text = { Text(stringResource(R.string.settings_adb_tcp_mode_close_message)) },
                    confirmButton = {
                        TextButton(onClick = { dismiss(); AdbTcpMode.closeInBackground(this) }) {
                            Text(stringResource(R.string.settings_adb_tcp_mode_close_confirm))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = dismiss) { Text(stringResource(R.string.settings_adb_tcp_mode_close_keep)) }
                    },
                )
            }
            "boot_warning" -> MessageDialog(stringResource(android.R.string.dialog_alert_title), stringResource(R.string.settings_start_on_boot_bug),
                model::cancelToggle, onConfirm = { model.checkBattery() })
            "battery" -> MessageDialog(stringResource(R.string.settings_title), batteryMessage(),
                model::cancelToggle, stringResource(R.string.snackbar_action_fix), onConfirm = {
                    model.show(null)
                    val opened = runCatching { SettingsHelper.requestIgnoreBatteryOptimizations(this, battery) }
                    if (!opened.getOrDefault(false)) {
                        model.cancelToggle()
                        batteryScreenUnavailable()
                    }
                })
            "alerts" -> AlertDialog(
                onDismissRequest = model::cancelToggle,
                title = { Text(stringResource(R.string.settings_alerts_blocked_title)) },
                text = { Text(stringResource(R.string.settings_alerts_blocked_message)) },
                confirmButton = {
                    TextButton(onClick = {
                        model.show(null)
                        model.awaitAlertsChoice()
                        openNotificationSettings()
                    }) { Text(stringResource(R.string.notification_settings)) }
                },
                dismissButton = {
                    TextButton(onClick = model::applyWithoutAlerts) { Text(stringResource(R.string.settings_alerts_blocked_continue)) }
                },
            )
        }
    }

    /** Porter never turns USB debugging on for this itself: doing so would open the port it is asked to close. */
    @Composable
    private fun AdbUnreachableDialog(port: Int) {
        AlertDialog(
            onDismissRequest = AdbTcpMode::dismissUnreachable,
            title = { Text(stringResource(R.string.adb_tcp_close_unreachable_title)) },
            text = { Text(stringResource(R.string.adb_tcp_close_unreachable_message, port)) },
            confirmButton = {
                Row {
                    TextButton(onClick = {
                        AdbTcpMode.dismissUnreachable()
                        SettingsPage.Developer.HighlightUsbDebugging.launch(this@StartupToggleActivity)
                    }) { Text(stringResource(R.string.development_settings)) }
                    TextButton(onClick = { AdbTcpMode.closeInBackground(this@StartupToggleActivity) }) {
                        Text(stringResource(R.string.notification_adb_pairing_retry))
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = AdbTcpMode::dismissUnreachable) { Text(stringResource(android.R.string.cancel)) }
            },
        )
    }

    protected fun batteryScreenUnavailable() =
        Toast.makeText(this, R.string.settings_battery_optimization_unavailable, Toast.LENGTH_LONG).show()
}

private const val DIALOG_ADB_TCP_MODE = "adb_tcp_mode"
private const val DIALOG_ADB_TCP_CLOSE = "adb_tcp_close"
private val TOGGLE_DIALOGS = setOf(DIALOG_ADB_TCP_MODE, DIALOG_ADB_TCP_CLOSE, "boot_warning", "battery", "alerts")

@Composable
private fun adbTcpEnableMessage(): String {
    val choice = PorterSettings.adbTcpPortChoice
    return if (choice == AdbTcpPortChoice.RANDOM) stringResource(R.string.settings_adb_tcp_mode_enable_message_random)
    else stringResource(R.string.settings_adb_tcp_mode_enable_message, adbTcpSwitchPort(choice, PorterSettings.adbTcpCustomPort))
}

/** The Play build opens Android's list rather than a prompt for Porter alone. */
@Composable
private fun batteryMessage(): String {
    val message = stringResource(R.string.snackbar_battery_optimization_settings)
    return if (BuildConfig.IS_FOSS) message else message + "\n\n" + stringResource(R.string.settings_battery_optimization_list)
}

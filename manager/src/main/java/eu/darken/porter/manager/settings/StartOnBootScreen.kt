package eu.darken.porter.manager.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.CheckCircle
import androidx.compose.material.icons.twotone.Error
import androidx.compose.material.icons.twotone.HourglassEmpty
import androidx.compose.material.icons.twotone.Wifi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eu.darken.porter.manager.R
import eu.darken.porter.manager.settings.BootRequirements.StartedOnce
import eu.darken.porter.manager.ui.PorterScaffold
import eu.darken.porter.manager.ui.SettingsCategory
import eu.darken.porter.manager.ui.SettingsMainSwitch

internal data class StartOnBootUiState(
    val startOnBoot: Boolean,
    val switchEnabled: Boolean,
    val requirements: BootRequirements,
    val showNetworkNote: Boolean,
)

internal data class StartOnBootActions(
    val onBack: () -> Unit,
    val onStartOnBootChange: (Boolean) -> Unit,
    val onFixBattery: () -> Unit,
    val onAllowNotifications: () -> Unit,
)

@Composable
internal fun StartOnBootContent(state: StartOnBootUiState, actions: StartOnBootActions, modifier: Modifier = Modifier) {
    val r = state.requirements
    PorterScaffold(stringResource(R.string.settings_start_on_boot), onBack = actions.onBack) { padding ->
        Column(modifier.padding(padding).consumeWindowInsets(padding).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
            SettingsMainSwitch(stringResource(R.string.start_on_boot_use), state.startOnBoot, state.switchEnabled, actions.onStartOnBootChange)
            PageText(stringResource(R.string.settings_start_on_boot_plain))
            SettingsCategory(stringResource(R.string.start_on_boot_requirements))
            RequirementRow(
                when (r.platform) { true -> Check.MET; false -> Check.MISSING; null -> Check.CHECKING },
                stringResource(R.string.start_on_boot_req_platform),
                stringResource(when (r.platform) {
                    true -> R.string.start_on_boot_req_platform_met
                    false -> R.string.settings_start_on_boot_summary
                    null -> R.string.start_on_boot_req_platform_checking
                }),
            )
            if (!r.primaryUser) RequirementRow(Check.MISSING, stringResource(R.string.start_on_boot_req_user),
                stringResource(R.string.start_on_boot_req_user_missing))
            RequirementRow(
                if (r.startedOnce == StartedOnce.MET) Check.MET else Check.MISSING,
                stringResource(R.string.start_on_boot_req_started),
                stringResource(when (r.startedOnce) {
                    StartedOnce.MET -> R.string.start_on_boot_req_started_met
                    StartedOnce.NEVER -> R.string.start_on_boot_req_started_never
                    StartedOnce.PERMISSION_MISSING -> R.string.start_on_boot_req_started_permission
                    StartedOnce.ADB_UNSUPPORTED -> R.string.start_on_boot_req_started_adb
                }),
            )
            r.batteryOk?.let { ok ->
                RequirementRow(if (ok) Check.MET else Check.MISSING, stringResource(R.string.start_on_boot_req_battery),
                    stringResource(if (ok) R.string.start_on_boot_req_battery_met else R.string.start_on_boot_req_battery_missing),
                    action = if (ok) null else stringResource(R.string.snackbar_action_fix), onAction = actions.onFixBattery)
            }
            if (r.notificationsApply || r.waitsForWifi) SettingsCategory(stringResource(R.string.start_on_boot_recommended))
            if (r.notificationsApply) RequirementRow(if (r.notificationsOk) Check.MET else Check.MISSING, stringResource(R.string.start_on_boot_req_notifications),
                stringResource(if (r.notificationsOk) R.string.start_on_boot_req_notifications_met else R.string.start_on_boot_req_notifications_missing),
                action = if (r.notificationsOk) null else stringResource(R.string.start_on_boot_allow), onAction = actions.onAllowNotifications)
            if (r.waitsForWifi) RequirementRow(Check.INFO, stringResource(R.string.start_on_boot_wifi), stringResource(R.string.start_on_boot_wifi_summary))
            SettingsCategory(stringResource(R.string.settings_how_it_works))
            PageText(stringResource(R.string.start_on_boot_how), muted = true)
            if (state.showNetworkNote) PageText(stringResource(R.string.settings_start_on_boot_bug), muted = true)
        }
    }
}

internal enum class Check(val icon: ImageVector) {
    MET(Icons.TwoTone.CheckCircle), MISSING(Icons.TwoTone.Error), CHECKING(Icons.TwoTone.HourglassEmpty), INFO(Icons.TwoTone.Wifi)
}

@Composable
private fun RequirementRow(check: Check, title: String, summary: String, action: String? = null, onAction: () -> Unit = {}) {
    val tint = when (check) {
        Check.MET -> MaterialTheme.colorScheme.primary
        Check.MISSING -> MaterialTheme.colorScheme.error
        Check.CHECKING, Check.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(check.icon, null, Modifier.size(24.dp), tint = tint)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        action?.let { FilledTonalButton(onClick = onAction) { Text(it) } }
    }
}

@Composable
internal fun PageText(text: String, muted: Boolean = false) {
    Text(text, Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
        style = if (muted) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
        color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
}

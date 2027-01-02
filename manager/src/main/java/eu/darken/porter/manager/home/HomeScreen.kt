package eu.darken.porter.manager.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.Adb
import androidx.compose.material.icons.twotone.Apps
import androidx.compose.material.icons.twotone.Info
import androidx.compose.material.icons.twotone.Settings
import androidx.compose.material.icons.twotone.Tag
import androidx.compose.material.icons.twotone.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eu.darken.porter.manager.Helps
import eu.darken.porter.manager.R
import eu.darken.porter.manager.compatibility.CompatibilityRepository
import eu.darken.porter.manager.management.AppsViewModel
import eu.darken.porter.manager.ui.HtmlText
import eu.darken.porter.manager.ui.PorterScaffold
import eu.darken.porter.manager.ui.mascot.PorterMascot

internal data class HomeUiState(
    val statusUi: ServiceStatusUi,
    val appsState: AppsViewModel.State,
    val compatState: CompatibilityRepository.State,
    val buildBadge: String?,
    val showBatteryCard: Boolean,
    val canStart: Boolean = false,
    val primaryUser: Boolean = true,
    val integratedCompatibility: Boolean = true,
    val busy: Boolean = false,
    val wirelessAdbAvailable: Boolean = false,
    val tlsSupported: Boolean = false,
    val update: UpdateCardState? = null,
)

internal data class HomeActions(
    val onOpenSettings: () -> Unit,
    val onOpenApps: () -> Unit,
    val onOpenCompatibility: () -> Unit,
    val onOpenService: () -> Unit,
    val onStartRoot: () -> Unit,
    val onPairWireless: () -> Unit,
    val onStartWireless: () -> Unit,
    val onViewWirelessGuide: () -> Unit,
    val onShowAdbCommand: () -> Unit,
    val onUpdateIgnore: () -> Unit = {},
    val onUpdateChangelog: () -> Unit = {},
    val onUpdateDownload: () -> Unit = {},
    val onOpenStartupSettings: () -> Unit = {},
)

@Composable
internal fun HomeScreenContent(state: HomeUiState, actions: HomeActions, modifier: Modifier = Modifier,
                               listState: LazyListState = rememberLazyListState(),
                               snackbarHostState: SnackbarHostState = remember { SnackbarHostState() }) {
    val resources = LocalContext.current.resources
    val apps = state.appsState
    val compat = state.compatState
    val running = state.statusUi.running
    val countsAvailable = running && !apps.loading && apps.error == null
    val discoveryAvailable = countsAvailable && !apps.legacy && apps.failedUsers.isEmpty()
    PorterScaffold(stringResource(R.string.app_name), subtitle = stringResource(R.string.porter_home_subtitle),
        titleIcon = { PorterMascot(homeMascotMood(running, state.statusUi.restricted)) }, titleBadge = state.buildBadge,
        snackbarHost = { SnackbarHost(snackbarHostState) }, actions = {
            IconButton(onClick = actions.onOpenSettings) {
                Icon(Icons.TwoTone.Settings, stringResource(R.string.settings_title))
            }
        }) { padding ->
        LazyColumn(modifier.padding(padding).consumeWindowInsets(padding), state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { ServiceStatusCard(state.statusUi, onDetails = actions.onOpenService) }
            state.update?.let { update ->
                item { UpdateCard(update, actions.onUpdateIgnore, actions.onUpdateChangelog, actions.onUpdateDownload) }
            }
            if (state.canStart) {
                if (state.wirelessAdbAvailable) item {
                    HomeCard(stringResource(R.string.home_wireless_adb_title), Icons.TwoTone.Wifi) {
                        HtmlText(stringResource(if (state.tlsSupported) R.string.home_wireless_adb_description else R.string.home_wireless_adb_description_pre_11))
                        HomeCardActions {
                            if (state.tlsSupported) TextButton(onClick = actions.onViewWirelessGuide) { Text(stringResource(R.string.home_wireless_adb_view_guide_button)) }
                            if (state.tlsSupported) OutlinedButton(onClick = actions.onPairWireless) { Text(stringResource(R.string.adb_pairing)) }
                            Button(onClick = actions.onStartWireless) { Text(stringResource(R.string.home_root_button_start)) }
                        }
                    }
                }
                item {
                    HomeCard(stringResource(R.string.home_adb_title), Icons.TwoTone.Adb) {
                        HtmlText(stringResource(R.string.home_adb_description, Helps.ADB.get()))
                        HomeCardActions { OutlinedButton(onClick = actions.onShowAdbCommand) { Text(stringResource(R.string.home_adb_button_view_command)) } }
                    }
                }
                item {
                    HomeCard(stringResource(R.string.home_root_title), Icons.TwoTone.Tag) {
                        Text(stringResource(R.string.porter_root_requirement))
                        HomeCardActions { OutlinedButton(onClick = actions.onStartRoot) { Text(stringResource(R.string.home_root_button_start)) } }
                    }
                }
            }
            if (!running && !state.busy && !state.primaryUser) item {
                HomeCard(stringResource(R.string.porter_primary_user_title), Icons.TwoTone.Info) {
                    Text(stringResource(R.string.porter_primary_user_description))
                }
            }
            item {
                HomeCard(stringResource(R.string.porter_applications), Icons.TwoTone.Apps, actions.onOpenApps,
                    subtitle = when {
                        !running -> stringResource(R.string.porter_apps_service_unavailable)
                        !countsAvailable -> stringResource(R.string.porter_apps_counts_unavailable)
                        !discoveryAvailable -> resources.getQuantityString(R.plurals.home_app_management_authorized_apps_count, apps.grantedCount, apps.grantedCount)
                        else -> stringResource(R.string.porter_apps_counts, apps.grantedCount, apps.compatibleCount)
                    }, actionLabel = stringResource(R.string.porter_manage_apps_action)) {
                    if (countsAvailable && apps.effectiveAccessEnabled == false) Text(stringResource(R.string.porter_access_paused),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    if (countsAvailable && apps.failedUsers.isNotEmpty()) Text(stringResource(R.string.porter_discovery_partial), style = MaterialTheme.typography.bodySmall)
                }
            }
            if (compat.isCompanion) item {
                val usage = when {
                    !discoveryAvailable -> null
                    apps.companionCount == 0 -> stringResource(R.string.compat_usage_none)
                    else -> resources.getQuantityString(R.plurals.compat_usage_count, apps.companionCount, apps.companionCount)
                }
                InstalledCompatibilityCard(compatibilitySummary(stringResource(when (compat.status) {
                    CompatibilityRepository.Status.UPDATE -> R.string.compat_status_update
                    CompatibilityRepository.Status.INVALID -> R.string.compat_status_invalid
                    else -> R.string.compat_summary_installed
                }), usage), attention = compat.status != CompatibilityRepository.Status.INSTALLED,
                    onDetails = actions.onOpenCompatibility)
            } else if (countsAvailable && (apps.companionRequiredCount > 0 || apps.pendingCompanionCount > 0)) item {
                val conflict = compat.status == CompatibilityRepository.Status.CONFLICT
                CompatibilityCard(compatibilitySummary(
                    stringResource(if (conflict) R.string.compat_summary_conflict else R.string.compat_summary_missing),
                    if (discoveryAvailable) resources.getQuantityString(R.plurals.compat_needed_count,
                        apps.companionRequiredCount, apps.companionRequiredCount) else null),
                    stringResource(when {
                        !conflict -> R.string.compat_card_description
                        !state.integratedCompatibility -> R.string.compat_other_build
                        !state.primaryUser -> R.string.compat_primary_user
                        compat.otherUsers -> R.string.compat_other_users
                        else -> R.string.compat_conflict_description
                    }),
                    onDownload = actions.onOpenCompatibility)
            }
            if (state.showBatteryCard) item {
                HomeCard(stringResource(R.string.porter_background_operation), Icons.TwoTone.Info,
                    actions.onOpenStartupSettings, actionLabel = stringResource(R.string.settings_title)) {
                    Text(stringResource(R.string.snackbar_battery_optimization_home), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

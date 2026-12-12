package eu.darken.porter.manager.settings

import android.os.Build
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.receiver.LastBootStart
import eu.darken.porter.manager.ui.preferencesRevision
import eu.darken.porter.manager.utils.EnvironmentUtils

class StartOnBootActivity : StartupToggleActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        porterContent { Screen() }
    }

    @Composable
    private fun Screen() {
        val revision = preferencesRevision()
        val dialog by model.dialog.collectAsStateWithLifecycle()
        val canBoot by model.canBoot.collectAsStateWithLifecycle()
        val busy by model.busy.collectAsStateWithLifecycle()
        val requirements = remember(revision, resumed, busy, canBoot) { BootRequirements.of(this, canBoot) }
        val startOnBoot = PorterSettings.isStartOnBoot(this)
        val bootRevision = preferencesRevision(PorterSettings.bootPreferences)
        val lastBootStart = remember(bootRevision, resumed) { LastBootStart.shown(this)?.let { LastBootStartLine.of(this, it) } }
        StartOnBootContent(
            StartOnBootUiState(
                startOnBoot = startOnBoot,
                switchEnabled = startOnBootSwitchEnabled(startOnBoot, canBoot, requirements.primaryUser, busy),
                requirements = requirements,
                showNetworkNote = requirements.networkNoteShown(EnvironmentUtils.isTelevision(), Build.VERSION.SDK_INT),
                lastBootStart = lastBootStart,
            ),
            StartOnBootActions(
                onBack = { finish() },
                onStartOnBootChange = { model.toggle(PorterSettings.Keys.KEY_START_ON_BOOT, it) },
                onFixBattery = ::requestBatteryExemption,
                onAllowNotifications = ::openNotificationSettings,
            ),
        )
        ToggleDialogs(dialog)
    }
}

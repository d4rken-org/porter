package eu.darken.porter.manager.settings

import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.adb.AdbTcpMode
import eu.darken.porter.manager.ui.preferencesRevision
import eu.darken.porter.manager.utils.EnvironmentUtils

class AdbTcpModeActivity : StartupToggleActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        porterContent { Screen() }
    }

    @Composable
    private fun Screen() {
        val revision = preferencesRevision()
        val dialog by model.dialog.collectAsStateWithLifecycle()
        val closing by AdbTcpMode.isClosing.collectAsStateWithLifecycle()
        var port by remember { mutableIntStateOf(EnvironmentUtils.getAdbTcpPort()) }
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        // Starts in the background can open or close the port while this page is in front.
        LaunchedEffect(revision, closing, lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    port = EnvironmentUtils.getAdbTcpPort()
                    delay(PORT_REFRESH_MS)
                }
            }
        }
        AdbTcpModeContent(
            AdbTcpModeUiState(
                adbTcpMode = PorterSettings.preferences.getBoolean(PorterSettings.Keys.KEY_ADB_TCP_MODE, false),
                port = port,
                closing = closing,
                startOnBoot = remember(revision, resumed) { PorterSettings.isStartOnBoot(this) },
                stopAfterBootStart = PorterSettings.stopAfterBootStart,
                portChoice = PorterSettings.adbTcpPortChoice,
                customPort = PorterSettings.adbTcpCustomPort,
            ),
            AdbTcpModeActions(
                onBack = { finish() },
                onAdbTcpModeChange = ::setAdbTcpMode,
                onClose = ::offerAdbTcpClose,
                onStopAfterBootStartChange = PorterSettings::setStopAfterBootStart,
                onPortChoiceChange = PorterSettings::setAdbTcpPortChoice,
                onCustomPortChange = PorterSettings::setAdbTcpCustomPort,
            ),
        )
        ToggleDialogs(dialog)
    }
}

private const val PORT_REFRESH_MS = 2_000L

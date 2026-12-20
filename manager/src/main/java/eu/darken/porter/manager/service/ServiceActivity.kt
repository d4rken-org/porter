package eu.darken.porter.manager.service

import android.os.Bundle
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.darken.porter.manager.adb.UsbDebuggingOff
import eu.darken.porter.manager.starter.ServiceReplacement
import eu.darken.porter.manager.ui.ComposeActivity

class ServiceActivity : ComposeActivity() {
    override val protectTouches = true
    private val repository by lazy { ServiceStatusRepository.get(this) }
    private val replacement by lazy { ServiceReplacement.get(this) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        porterContent {
            val snapshot by repository.state.collectAsStateWithLifecycle()
            var dialog by rememberSaveable { mutableStateOf<String?>(null) }
            LaunchedEffect(snapshot.canStop) { if (!snapshot.canStop && dialog == "stop") dialog = null }
            LaunchedEffect(snapshot.canUpdate) { if (!snapshot.canUpdate && dialog == "update") dialog = null }
            ServiceScreenContent(snapshot, actions = ServiceActions(
                onBack = { finish() },
                onUpdate = { if (repository.state.value.canUpdate) dialog = "update" },
                onStop = { if (repository.state.value.canStop) dialog = "stop" },
            ))
            if (dialog == "update" && snapshot.canUpdate) UpdateServiceDialog(snapshot.failed, { dialog = null }) {
                dialog = null
                if (repository.state.value.canUpdate) replacement.startManual()
            }
            if (dialog == "stop" && snapshot.canStop) StopServiceDialog(!snapshot.primaryUser, { dialog = null }) {
                dialog = null
                if (repository.state.value.canStop) UsbDebuggingOff.stopInBackground(this@ServiceActivity)
            }
        }
    }
    override fun onResume() { super.onResume(); repository.refresh() }
}

package eu.darken.porter.manager.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.SystemClock
import androidx.annotation.VisibleForTesting
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.ServerBinder
import eu.darken.porter.manager.receiver.LastBootStart.Outcome
import eu.darken.porter.manager.service.WatchdogService
import eu.darken.porter.manager.utils.PorterStateMachine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class BootCompleteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val received = SystemClock.elapsedRealtime()
        // A root start blocks on the su shell; that must not happen on the receiver's main thread.
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (BootStart.claim(context)) startAfterBoot(context, received)
                if (PorterSettings.watchdog) WatchdogService.start(context)
            } finally {
                result.finish()
            }
        }
    }

    companion object {
        /**
         * How long after the broadcast arrived a root start may still wait for its server. The
         * command returns once the server process is forked (jni/starter.cpp), so only the binder
         * tells that it came up. The receiver is held while it waits, so this stays well below the
         * 60 s background broadcast timeout (AOSP ActivityManagerService).
         */
        private const val ROOT_SERVER_DEADLINE = 40_000L

        /** Less time than this left proves nothing about the server; it is left to report itself. */
        private const val ROOT_SERVER_MIN_WAIT = 10_000L

        @VisibleForTesting
        internal suspend fun startAfterBoot(
            context: Context,
            received: Long,
            binders: StateFlow<IBinder?> = ServerBinder.binder,
            now: () -> Long = SystemClock::elapsedRealtime,
        ) {
            LastBootStart.begin(context)
            var rootLaunch: Any? = null
            val outcome = PorterReceiverStarter.start(context) { rootLaunch = LastBootStart.launched() }
            if (outcome != null) {
                LastBootStart.launchFailed(rootLaunch)
                LastBootStart.resolve(context, outcome)
                return
            }
            val launch = rootLaunch ?: return
            val wait = ROOT_SERVER_DEADLINE - (now() - received)
            if (wait < ROOT_SERVER_MIN_WAIT) return
            if (withTimeoutOrNull(wait) { binders.first { it != null } } != null) {
                // Recorded here too, so the outcome is stored before the receiver lets go.
                LastBootStart.serverArrived(context)
                return
            }
            LastBootStart.launchFailed(launch)
            LastBootStart.resolve(context, Outcome.ROOT_FAILED)
            PorterStateMachine.instance.update()
        }
    }
}

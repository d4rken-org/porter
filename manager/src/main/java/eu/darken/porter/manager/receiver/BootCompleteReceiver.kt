package eu.darken.porter.manager.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.annotation.VisibleForTesting
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.ServerBinder
import eu.darken.porter.manager.receiver.LastBootStart.Outcome
import eu.darken.porter.manager.service.WatchdogService
import eu.darken.porter.manager.utils.PorterStateMachine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class BootCompleteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        // A root start blocks on the su shell; that must not happen on the receiver's main thread.
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (BootStart.claim(context)) startAfterBoot(context)
                if (PorterSettings.watchdog) WatchdogService.start(context)
            } finally {
                result.finish()
            }
        }
    }

    companion object {
        /**
         * How long a root start waits for its server. The command returns once the server process
         * is forked (jni/starter.cpp), so only the binder tells that it came up.
         * counterpart: Starter.waitForBinder
         */
        private const val ROOT_SERVER_TIMEOUT = 60_000L

        /**
         * Not the receiver's: before Android 14's broadcast queue rework (AOSP BroadcastQueue),
         * apps' BOOT_COMPLETED receivers run one after another, so a wait there would hold up every
         * app after Porter. If the process dies first, the start stays trying and later shows as
         * interrupted.
         */
        private val serverWaits = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** Returns the wait for a root start's server, which runs on after this returns. */
        @VisibleForTesting
        internal fun startAfterBoot(
            context: Context,
            binders: StateFlow<IBinder?> = ServerBinder.binder,
            scope: CoroutineScope = serverWaits,
        ): Job? {
            LastBootStart.begin(context)
            var rootLaunch: Any? = null
            val outcome = PorterReceiverStarter.start(context) { rootLaunch = LastBootStart.launched() }
            if (outcome != null) {
                LastBootStart.launchFailed(rootLaunch)
                LastBootStart.resolve(context, outcome)
                return null
            }
            val launch = rootLaunch ?: return null
            return scope.launch { awaitRootServer(context, launch, binders) }
        }

        private suspend fun awaitRootServer(context: Context, launch: Any, binders: StateFlow<IBinder?>) {
            if (withTimeoutOrNull(ROOT_SERVER_TIMEOUT) { binders.first { it != null } } != null) {
                LastBootStart.serverArrived(context)
                return
            }
            LastBootStart.launchFailed(launch)
            LastBootStart.resolve(context, Outcome.ROOT_FAILED)
            PorterStateMachine.instance.update()
        }
    }
}

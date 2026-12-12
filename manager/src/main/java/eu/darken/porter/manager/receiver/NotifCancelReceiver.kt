package eu.darken.porter.manager.receiver

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.annotation.VisibleForTesting
import androidx.work.WorkManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import eu.darken.porter.manager.worker.AdbStartWorker

class NotifCancelReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val fromNotification = fromNotification(intent)
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Looked up first: only an attempt this ends is stopped by it.
                val attempting = !fromNotification && AdbStartWorker.attempting(context)
                WorkManager.getInstance(context).cancelUniqueWork("adb_start_worker")
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(PorterReceiverStarter.NOTIFICATION_ID)
                nm.cancel(AdbStartWorker.NOTIFICATION_ID)
                if (fromNotification) recordCancel(context) else if (attempting) recordStop(context)
            } finally {
                result.finish()
            }
        }
    }

    companion object {
        const val ACTION_CANCEL_FROM_NOTIFICATION = "eu.darken.porter.manager.action.CANCEL_START_FROM_NOTIFICATION"

        @VisibleForTesting
        internal fun fromNotification(intent: Intent) = intent.action == ACTION_CANCEL_FROM_NOTIFICATION

        /** A launch already sent its command, so its server may still arrive and end the start. */
        @VisibleForTesting
        internal fun recordCancel(context: Context) {
            if (!LastBootStart.launching) LastBootStart.resolve(context, LastBootStart.Outcome.CANCELLED)
        }

        /** Ended from the app, as before a start from it: the server that follows is not this start's. */
        @VisibleForTesting
        internal fun recordStop(context: Context) {
            LastBootStart.abandonLaunch()
            LastBootStart.resolve(context, LastBootStart.Outcome.STOPPED)
        }
    }
}

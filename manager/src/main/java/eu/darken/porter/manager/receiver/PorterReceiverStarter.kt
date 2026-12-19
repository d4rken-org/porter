package eu.darken.porter.manager.receiver

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.core.app.NotificationCompat
import com.topjohnwu.superuser.Shell
import eu.darken.porter.manager.Helps
import eu.darken.porter.manager.R
import eu.darken.porter.manager.AppConstants
import eu.darken.porter.manager.NotificationChannels
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.PorterSettings.LaunchMethod
import eu.darken.porter.manager.ServerBinder
import eu.darken.porter.manager.receiver.LastBootStart.Outcome
import eu.darken.porter.manager.starter.Starter
import eu.darken.porter.manager.utils.EnvironmentUtils
import eu.darken.porter.manager.utils.SettingsPage
import eu.darken.porter.manager.utils.PorterStateMachine
import eu.darken.porter.manager.utils.UserHandleCompat
import eu.darken.porter.manager.worker.AdbStartWorker

object PorterReceiverStarter {

    const val NOTIFICATION_ID = 1447

    enum class WorkerState {
        AWAITING_WIFI,
        AWAITING_RETRY,
        RUNNING,
        STOPPED
    }

    /**
     * A delivered binder can be held while the state machine still reports STOPPED, as in a
     * process the server's own delivery just started. Pinned by
     * PorterReceiverStarterTest.aDeliveredServerIsNotReplacedBeforeTheStateMachineHearsOfIt.
     */
    internal fun isServerRunning(): Boolean = PorterStateMachine.instance.isRunning() || ServerBinder.isAlive

    /**
     * Returns how the start ended when it ended here, or null while an attempt goes on. A root
     * start runs [onRootLaunch] right before its starter command.
     */
    fun start(context: Context, forceStart: Boolean = false, onRootLaunch: () -> Unit = {}): Outcome? {
        if (!forceStart && UserHandleCompat.myUserId() > 0) return Outcome.SECONDARY_USER
        if (!forceStart && isServerRunning()) return Outcome.STARTED_ELSEWHERE

        return if (PorterSettings.lastLaunchMode == LaunchMethod.ROOT) {
            rootStart(onRootLaunch)
        } else if ((Build.VERSION.SDK_INT >= Build.VERSION_CODES.R || EnvironmentUtils.isTelevision() || EnvironmentUtils.getAdbTcpPort() > 0)
            && PorterSettings.lastLaunchMode == LaunchMethod.ADB) {
                if (context.checkSelfPermission(WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED) {
                    // The notification goes up before the request is stored and the check runs
                    // after: a server delivered before the check is caught by it, one delivered
                    // later finds both to end. counterpart: AdbStartWorker.supersede
                    updateNotification(context, WorkerState.AWAITING_WIFI)
                    if (forceStart) AdbStartWorker.enqueue(context, force = true)
                    else AdbStartWorker.enqueue(context) { if (isServerRunning()) AdbStartWorker.cancel(context) }
                    null
                } else {
                    showPermissionErrorNotification(context)
                    Outcome.PERMISSION_MISSING
                }
        } else {
            Log.w(AppConstants.TAG, "Background start not supported")
            Outcome.UNSUPPORTED
        }
    }

    fun buildNotification(context: Context, msg: String? = null): Notification {
        NotificationChannels.create(context, NotificationChannels.ADB_START,
            context.getString(R.string.notification_channel_service_status), NotificationManager.IMPORTANCE_LOW)

        val cancelIntent = Intent(context, NotifCancelReceiver::class.java).setAction(NotifCancelReceiver.ACTION_CANCEL_FROM_NOTIFICATION)
        val cancelPendingIntent = PendingIntent.getBroadcast(
            context, 0, cancelIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val attemptNowIntent = Intent(context, NotifAttemptReceiver::class.java)
        val attemptNowPendingIntent = PendingIntent.getBroadcast(
            context, 0, attemptNowIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val restoreIntent = Intent(context, NotifRestoreReceiver::class.java)
        val restorePendingIntent = PendingIntent.getBroadcast(
            context, 0, restoreIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val wifiIntent = SettingsPage.InternetPanel.buildIntent(context)
        val wifiPendingIntent = PendingIntent.getActivity(
            context, 0, wifiIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val nb = NotificationCompat.Builder(context, NotificationChannels.ADB_START)
        
        if (msg != null) nb.setContentText(msg)

        return nb
            .setSmallIcon(R.drawable.ic_system_icon)
            .setContentTitle(context.getString(R.string.wadb_notification_title))
            .setOngoing(true)
            .setSilent(true)
            .addAction(R.drawable.ic_server_restart, context.getString(R.string.wadb_notification_attempt_now), attemptNowPendingIntent)
            .addAction(R.drawable.ic_close_24, context.getString(android.R.string.cancel), cancelPendingIntent)
            .setDeleteIntent(restorePendingIntent)
            .setContentIntent(wifiPendingIntent)
            .build()
    }

    fun updateNotification(context: Context, state: WorkerState) {
        if (state == WorkerState.STOPPED) return
        val msgId = when (state) {
            WorkerState.AWAITING_WIFI -> R.string.wadb_notification_wifi_required
            WorkerState.AWAITING_RETRY -> R.string.wadb_notification_retry
            else -> null
        }
        val msg = if (msgId != null) context.getString(msgId) else null
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(context, msg))
    }

    private fun rootStart(onLaunch: () -> Unit): Outcome? {
        val root = try {
            hasRoot()
        } catch (e: Exception) {
            Log.e(AppConstants.TAG, "Failed to get a root shell", e)
            false
        }
        if (!root) return Outcome.ROOT_UNAVAILABLE

        PorterStateMachine.instance.set(PorterStateMachine.State.STARTING)
        onLaunch()
        val started = try {
            runRootStarter()
        } catch (e: Exception) {
            Log.e(AppConstants.TAG, "Failed to start Porter with root", e)
            false
        }
        if (started) return null
        PorterStateMachine.instance.update()
        return Outcome.ROOT_FAILED
    }

    @VisibleForTesting
    internal var hasRoot: () -> Boolean = {
        Shell.getShell().isRoot.also { if (!it) Shell.getCachedShell()?.close() }
    }

    @VisibleForTesting
    internal var runRootStarter: () -> Boolean = { Shell.cmd(Starter.internalCommand).exec().isSuccess }

    private fun showPermissionErrorNotification(context: Context) {

        NotificationChannels.create(context, NotificationChannels.ADB_START,
            context.getString(R.string.notification_channel_service_status), NotificationManager.IMPORTANCE_LOW)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val webpageIntent = Intent(Intent.ACTION_VIEW, Uri.parse(Helps.STARTUP))
        val pendingWebpageIntent = PendingIntent.getActivity(
            context, 0, webpageIntent, PendingIntent.FLAG_IMMUTABLE
        )

        val msg = context.getString(R.string.wadb_permission_error_notification_content)

        val notification = NotificationCompat.Builder(context, NotificationChannels.ADB_START)
            .setSmallIcon(R.drawable.ic_system_icon)
            .setContentTitle(context.getString(R.string.wadb_permission_error_notification_title))
            .setContentText(msg)
            .setSilent(true)
            .setContentIntent(pendingWebpageIntent)
            .setStyle(NotificationCompat.BigTextStyle().bigText(msg))
            .build()

        nm.notify(NOTIFICATION_ID, notification)
    }
}
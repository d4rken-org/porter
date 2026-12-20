package eu.darken.porter.manager.worker

import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.annotation.VisibleForTesting
import androidx.core.app.NotificationCompat
import androidx.lifecycle.asFlow
import androidx.work.*
import java.io.EOFException
import java.net.SocketTimeoutException
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import eu.darken.porter.manager.ServerBinder
import eu.darken.porter.manager.R
import eu.darken.porter.manager.NotificationChannels
import eu.darken.porter.manager.adb.AdbMdns
import eu.darken.porter.manager.adb.AdbPairingRequiredException
import eu.darken.porter.manager.adb.AdbStarter
import eu.darken.porter.manager.adb.startOverAdb
import eu.darken.porter.manager.home.HomeActivity
import eu.darken.porter.manager.receiver.LastBootStart
import eu.darken.porter.manager.receiver.PorterReceiverStarter
import eu.darken.porter.manager.receiver.PorterReceiverStarter.WorkerState
import eu.darken.porter.manager.receiver.PorterReceiverStarter.updateNotification
import eu.darken.porter.manager.receiver.StopAfterBootStart
import eu.darken.porter.manager.support.SupportActivity
import eu.darken.porter.manager.utils.EnvironmentUtils
import eu.darken.porter.manager.utils.LOGGER
import eu.darken.porter.manager.utils.PorterStateMachine

class AdbStartWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    /**
     * Set when this run handed the attempt to a replacement, so the cancellation it asked for is
     * not reported as one the user has to wait out. Written from the unlock broadcast on the main
     * thread, read from the coroutine the cancellation lands in.
     */
    @Volatile
    @VisibleForTesting
    internal var handedOff = false

    override suspend fun doWork(): Result {
        // A run again of this request brings its own server.
        if (delivered?.first == id) delivered = null
        // As after WorkManager stopped this request during that stop, and runs it again.
        if (StopAfterBootStart.stoppedBy(id)) {
            cancelStartNotification(applicationContext)
            return Result.success()
        }
        val forced = inputData.getBoolean(KEY_FORCE, false)
        // A server started another way while this request waited, as from root or a computer.
        // Replacing it is for a forced start, which asks for exactly that.
        if (!forced && PorterReceiverStarter.isServerRunning()) {
            cancelStartNotification(applicationContext)
            return Result.success()
        }
        try {
            updateNotification(
                applicationContext,
                WorkerState.RUNNING
            )

            val cr = applicationContext.contentResolver

            Settings.Global.putInt(cr, Settings.Global.ADB_ENABLED, 1)

            // An adbd already listening on TCP (e.g. set up by a computer or another manager) is used as-is.
            val tcpPort = EnvironmentUtils.getAdbTcpPort().takeIf { it > 0 }
            val port = tcpPort ?: callbackFlow {
                // The TLS service this discovers is wireless debugging's, which arrived in Android 11.
                // Earlier, discovery can only run into its timeout, so the attempt ends here the same way,
                // after the same request to turn wireless debugging on.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                    Settings.Global.putInt(cr, "adb_wifi_enabled", 1)
                    throw TimeoutException("No ADB port, and no wireless debugging to discover one")
                }
                val adbMdns = AdbMdns(applicationContext, AdbMdns.TLS_CONNECT) { p ->
                    if (p.second > 0) trySend(p.second)
                }

                var awaitingAuth = false
                var timeoutJob: Job? = null

                // WorkManager promotes a worker to the foreground and takes it back down only when
                // the run ends, so the wait behind the keyguard is the run: the unlock hands the
                // attempt to a replacement, which repeats the enable and the discovery below
                // without holding a foreground service for the rest of the startup.
                val unlockWaiter = UnlockWaiter(applicationContext) {
                    // An unlock that arrives while this run is already being stopped must not put
                    // the work back: a cancel is one of the things that stops it.
                    if (!isStopped) {
                        handedOff = true
                        enqueue(applicationContext, forced)
                    }
                }

                fun startDiscoveryWithTimeout() {
                    adbMdns.start()
                    timeoutJob?.cancel()
                    timeoutJob = launch {
                        delay(15_000)
                        close(TimeoutException("Timed out during mDNS port discovery"))
                    }
                }

                fun handleAuth() {
                    val km = applicationContext.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
                    // Before the branches: whichever one runs decides what waits next, and the
                    // discovery deadline is not it.
                    timeoutJob?.cancel()
                    if (km.isKeyguardLocked) {
                        // Every further write of the setting lands here again while the keyguard is
                        // up, and one wait is all there is to have.
                        if (unlockWaiter.start()) {
                            val notification = PorterReceiverStarter.buildNotification(
                                applicationContext,
                                null
                            )
                            // The type the manifest declares for WorkManager's own foreground
                            // service. Without it the platform refuses to start the service at all
                            // from an app targeting 35 or later.
                            val foregroundInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                ForegroundInfo(
                                    PorterReceiverStarter.NOTIFICATION_ID,
                                    notification,
                                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                                )
                            } else {
                                ForegroundInfo(
                                    PorterReceiverStarter.NOTIFICATION_ID,
                                    notification
                                )
                            }
                            setForegroundAsync(foregroundInfo)
                        }
                    } else {
                        awaitingAuth = true
                        // With the device already unlocked, the only thing that turns the setting
                        // back on is someone in the wireless-debugging screen at this moment. Where
                        // nobody is, nothing else here can end the wait: discovery has stopped and
                        // its deadline is gone, so the flow would sit in "Starting Porter…" until
                        // something outside it intervened. A later change back on replaces this
                        // deadline with the discovery one.
                        timeoutJob = launch {
                            delay(AUTHORIZATION_TIMEOUT)
                            close(TimeoutException("Timed out waiting for the network to be authorized"))
                        }
                    }
                    adbMdns.stop()
                }

                val observer = object : ContentObserver(null) {
                    override fun onChange(selfChange: Boolean) {
                        when (Settings.Global.getInt(cr, "adb_wifi_enabled", 0)) {
                            0 -> if (awaitingAuth) {
                                close(SecurityException("Network is not authorized for wireless debugging"))
                            } else handleAuth()
                            1 -> startDiscoveryWithTimeout()
                        }
                    }
                }

                Settings.Global.putInt(cr, "adb_wifi_enabled", 1)
                cr.registerContentObserver(Settings.Global.getUriFor("adb_wifi_enabled"), false, observer)
                startDiscoveryWithTimeout()

                awaitClose {
                    adbMdns.stop()
                    timeoutJob?.cancel()
                    cr.unregisterContentObserver(observer)
                    unlockWaiter.stop()
                }
            }.first()
            
            var launch: Any? = null
            var launchedOverTcp = false
            var ownLaunch: Launch? = null
            try {
                startServer(applicationContext, port, tcpPort == null) { overTcp ->
                    launch = LastBootStart.launched()
                    launchedOverTcp = overTcp
                    // A run WorkManager already replaced must not take its successor's delivery.
                    if (!isStopped) {
                        ownLaunch = Launch(id, ServerBinder.binder.value).also { launching.set(it) }
                        ServerBinder.onDelivery = { serverDelivered(it) }
                    }
                }
            } catch (e: Throwable) {
                // A launch cancelled after its command may still bring its server.
                if (e !is CancellationException) LastBootStart.launchFailed(launch)
                throw e
            } finally {
                ownLaunch?.let { launching.compareAndSet(it, null) }
            }

            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(PorterReceiverStarter.NOTIFICATION_ID)
            nm.cancel(NOTIFICATION_ID)

            stopAfterBootStart(applicationContext, id, launch, launchedOverTcp)

            return Result.success()
        } catch (e: CancellationException) {
            if (handedOff) {
                // The replacement posts its own state when it starts, but it may sit on an unmet
                // constraint first, and WorkManager takes the foreground notification down with
                // this run. Re-posting it leaves the attempt something to show for itself and the
                // actions to cancel it with.
                updateNotification(applicationContext, WorkerState.RUNNING)
                throw e
            }

            // A server that came up meanwhile leaves nothing to wait or retry for.
            if (PorterReceiverStarter.isServerRunning()) {
                cancelStartNotification(applicationContext)
                throw e
            }

            val state = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                WorkerState.AWAITING_RETRY
            } else {
                when (stopReason) {
                    WorkInfo.STOP_REASON_CONSTRAINT_CONNECTIVITY -> WorkerState.AWAITING_WIFI
                    WorkInfo.STOP_REASON_CANCELLED_BY_APP -> WorkerState.STOPPED
                    else -> WorkerState.AWAITING_RETRY
                }
            }
            updateNotification(applicationContext, state)

            throw e
        } catch (e: AdbPairingRequiredException) {
            // No retry can succeed until the user pairs again.
            LastBootStart.resolve(applicationContext, LastBootStart.Outcome.PAIRING_REQUIRED)
            PorterStateMachine.instance.update()
            val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(PorterReceiverStarter.NOTIFICATION_ID)
            showPairingRequiredNotification(applicationContext)
            return Result.failure()
        } catch (e: Exception) {
            val ignored = listOf(
                EOFException::class,
                SecurityException::class,
                SocketTimeoutException::class,
                TimeoutException::class
            )
            if (ignored.none { it.isInstance(e) }) showErrorNotification(applicationContext, e)

            if (PorterStateMachine.instance.update() == PorterStateMachine.State.RUNNING) {
                // Only the attempt's own notification: an error just posted on NOTIFICATION_ID stays.
                cancelStartNotification(applicationContext)
                return Result.success()
            } else {
                updateNotification(
                    applicationContext,
                    WorkerState.AWAITING_RETRY
                )
                return Result.retry()
            }
        }
    }

    private fun showErrorNotification(context: Context, e: Exception) {
        NotificationChannels.create(context, NotificationChannels.ADB_START,
            context.getString(R.string.notification_channel_service_status), NotificationManager.IMPORTANCE_LOW)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val nb = NotificationCompat.Builder(context, NotificationChannels.ADB_START)

        val msgNotif = "$e. ${context.getString(R.string.wadb_error_notify_dev)}"

        val intent = Intent(context, SupportActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = nb
            .setSmallIcon(R.drawable.ic_system_icon)
            .setContentTitle(context.getString(R.string.wadb_error_title))
            .setContentText(msgNotif)
            .setContentIntent(pendingIntent)
            .setSilent(true)
            .setStyle(NotificationCompat.BigTextStyle().bigText(msgNotif))
            .build()

        nm.notify(NOTIFICATION_ID, notification)
    }

    private fun showPairingRequiredNotification(context: Context) {
        NotificationChannels.create(context, NotificationChannels.ADB_START,
            context.getString(R.string.notification_channel_service_status), NotificationManager.IMPORTANCE_LOW)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val msg = context.getString(R.string.wadb_pair_required_notification)
        val pendingIntent = PendingIntent.getActivity(
            context, NOTIFICATION_ID, HomeActivity.pairingIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, NotificationChannels.ADB_START)
            .setSmallIcon(R.drawable.ic_system_icon)
            .setContentTitle(context.getString(R.string.adb_pair_required_title))
            .setContentText(msg)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setSilent(true)
            .setStyle(NotificationCompat.BigTextStyle().bigText(msg))
            .build()

        nm.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        private const val UNIQUE_WORK = "adb_start_worker"

        @VisibleForTesting
        internal const val KEY_FORCE = "force"

        /**
         * A [force]d attempt replaces a server that already runs, as a changed TCP port needs.
         * [onEnqueued] runs off the caller's thread once WorkManager has stored the request.
         */
        fun enqueue(context: Context, force: Boolean = false, onEnqueued: (() -> Unit)? = null) {
            val cb = Constraints.Builder()
            if (EnvironmentUtils.isWifiRequired())
                cb.setRequiredNetworkType(NetworkType.UNMETERED)
            val constraints = cb.build()

            val request = OneTimeWorkRequestBuilder<AdbStartWorker>()
                .setConstraints(constraints)
                .setInputData(workDataOf(KEY_FORCE to force))
                .build()

            enqueueUnique(context, request, onEnqueued)
        }

        /**
         * Ends an attempt still waiting for its turn, as one waiting for Wi-Fi at boot, once a
         * server runs. A running attempt is left alone: its own start delivers a binder too.
         */
        fun supersede(context: Context) {
            try {
                if (supersedes(workStates(context))) cancel(context)
            } catch (e: Exception) {
                LOGGER.w(e, "End the waiting ADB start")
            }
        }

        /** Whether an attempt is waiting or running. */
        fun attempting(context: Context): Boolean = try {
            workStates(context).any { it == WorkInfo.State.ENQUEUED || it == WorkInfo.State.RUNNING || it == WorkInfo.State.BLOCKED }
        } catch (e: Exception) {
            LOGGER.w(e, "Look up the ADB start")
            false
        }

        /**
         * Whether an attempt other than [except] is waiting or running; null when that could not be
         * looked up. [except] counts only while it runs, as queued again it may bring another server,
         * unless [exceptForGood]: a request that claimed its stop cannot start one again.
         */
        fun otherAttemptPending(context: Context, except: UUID? = null, exceptForGood: Boolean = false): Boolean? = try {
            work(context).any { (id, state) ->
                state in ACTIVE_STATES && (id != except || (!exceptForGood && state != WorkInfo.State.RUNNING))
            }
        } catch (e: Exception) {
            LOGGER.w(e, "Look up the ADB start")
            null
        }

        @Volatile private var delivered: Pair<UUID, IBinder>? = null

        /** [before]: the server held when [run] launched, which is not the one it brings. */
        internal class Launch(val run: UUID, val before: IBinder?)

        private val launching = AtomicReference<Launch?>(null)

        /** From [ServerBinder.deliver], before the state reads RUNNING and a stop can come. */
        internal fun serverDelivered(server: IBinder) {
            val launch = launching.get() ?: return
            if (server !== launch.before) delivered = launch.run to server
        }

        @VisibleForTesting
        internal fun launchingForTest(launch: Launch?) { launching.set(launch) }

        /** The run whose start brought [server]: it still reads as running while it finishes, but brings no other. */
        fun runThatDelivered(server: IBinder): UUID? = delivered?.takeIf { it.second === server }?.first

        @VisibleForTesting
        internal fun deliveredForTest(run: UUID, server: IBinder) { delivered = run to server }

        @VisibleForTesting
        internal fun resetDeliveredForTest() { delivered = null }

        private val ACTIVE_STATES = setOf(WorkInfo.State.ENQUEUED, WorkInfo.State.RUNNING, WorkInfo.State.BLOCKED)

        @VisibleForTesting
        internal fun supersedes(states: List<WorkInfo.State>): Boolean =
            WorkInfo.State.ENQUEUED in states && WorkInfo.State.RUNNING !in states

        /** Ends the attempt, waiting or running, and takes its notification down. */
        internal fun cancel(context: Context) {
            cancelWork(context)
            cancelStartNotification(context)
        }

        private fun cancelStartNotification(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(PorterReceiverStarter.NOTIFICATION_ID)
        }

        /** The last argument runs right before the starter command is sent, with whether it goes over ADB on TCP. */
        @VisibleForTesting
        internal var startServer: suspend (Context, Int, Boolean, (Boolean) -> Unit) -> Unit = { context, port, requireTls, onLaunch ->
            startOverAdb(context, port, requireTls = requireTls, start = { c, p, tls, log -> AdbStarter.startAdb(c, p, tls, log, onLaunch) })
        }

        @VisibleForTesting
        internal var stopAfterBootStart: suspend (Context, UUID, Any?, Boolean) -> Unit = StopAfterBootStart::stopIfDue

        @VisibleForTesting
        internal var enqueueUnique: (Context, OneTimeWorkRequest, (() -> Unit)?) -> Unit = { context, request, onEnqueued ->
            val operation = WorkManager.getInstance(context)
                .enqueueUniqueWork(UNIQUE_WORK, ExistingWorkPolicy.REPLACE, request)
            if (onEnqueued != null) operation.result.addListener({ onEnqueued() }, Dispatchers.IO.asExecutor())
        }

        @VisibleForTesting
        internal var workStates: (Context) -> List<WorkInfo.State> = { context ->
            WorkManager.getInstance(context).getWorkInfosForUniqueWork(UNIQUE_WORK).get().map { it.state }
        }

        @VisibleForTesting
        internal var work: (Context) -> List<Pair<UUID, WorkInfo.State>> = { context ->
            WorkManager.getInstance(context).getWorkInfosForUniqueWork(UNIQUE_WORK).get().map { it.id to it.state }
        }

        @VisibleForTesting
        internal var cancelWork: (Context) -> Unit = { context ->
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK)
        }

        const val NOTIFICATION_ID = 1448

        /**
         * How long a wait for the network to be authorized is given before the attempt is dropped
         * and left to the retry. Long enough for someone already looking at the prompt to answer
         * it, and short enough that a device where no one is looking is not held indefinitely. A
         * grace period, not a measured figure.
         */
        private const val AUTHORIZATION_TIMEOUT = 60_000L
    }
}
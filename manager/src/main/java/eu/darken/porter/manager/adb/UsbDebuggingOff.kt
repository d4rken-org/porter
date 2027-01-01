package eu.darken.porter.manager.adb

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.os.IBinder
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import eu.darken.porter.manager.NotificationChannels
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.R
import eu.darken.porter.manager.ServerBinder
import eu.darken.porter.manager.compatibility.CompatibilityService
import eu.darken.porter.manager.service.ServiceStatusRepository
import eu.darken.porter.manager.utils.EnvironmentUtils
import eu.darken.porter.manager.utils.LOGGER
import eu.darken.porter.manager.utils.NotificationAlerts
import eu.darken.porter.manager.utils.PorterStateMachine
import eu.darken.porter.manager.utils.SettingsHelper
import eu.darken.porter.manager.worker.AdbStartWorker
import eu.darken.porter.sdk.Porter
import eu.darken.porter.server.IPorterService

internal enum class UsbDebuggingOffOutcome(@param:StringRes val message: Int?) {
    NOT_SET(null),
    ROOT(null),
    /** Another server or a start took over, which turning USB debugging off would stop. */
    RESTARTED(null),
    SHIZUKU(R.string.usb_debugging_off_skip_shizuku),
    UNKNOWN(R.string.usb_debugging_off_skip_unknown),
    FAILED(R.string.usb_debugging_off_failed),
    WRITTEN(R.string.usb_debugging_off_done),
}

private const val SHELL_UID = 2000

/** TVs without wireless debugging reach adbd over the network, which turning USB debugging off would end. */
internal fun usbDebuggingOffSupported(
    television: Boolean = EnvironmentUtils.isTelevision(),
    tls: Boolean = EnvironmentUtils.isTlsSupported(),
): Boolean = !(television && !tls)

/** A value restored from a backup does not act where the switch is hidden. */
internal fun usbDebuggingOffActive(supported: Boolean = usbDebuggingOffSupported()): Boolean =
    supported && PorterSettings.usbDebuggingOffAtStop

private const val STOP_POLL_MS = 100L
internal const val GROUP_CHECK_TIMEOUT_S = 5L

/**
 * Stops [target] for the user and, with [PorterSettings.usbDebuggingOffAtStop] on, turns USB
 * debugging off once it is gone, unless [checkBeforeStop] or [turnOffAfterStop] says otherwise.
 * Never throws anything but cancellation.
 */
internal suspend fun stopAndTurnOffUsbDebugging(
    context: Context,
    target: IBinder,
    enabled: () -> Boolean = { usbDebuggingOffActive() },
    serverUid: (IBinder) -> Int? = ::serverUid,
    readGroup: suspend (IBinder) -> AdbGroup = ::readAdbGroupThroughPorter,
    markStopping: () -> Unit = { PorterStateMachine.instance.set(PorterStateMachine.State.STOPPING) },
    stop: (IBinder) -> Unit = { ServiceStatusRepository.stop(it) },
    alive: (IBinder) -> Boolean = { it.pingBinder() },
    held: () -> IBinder? = { ServerBinder.binder.value },
    state: () -> PorterStateMachine.State = { PorterStateMachine.instance.get() },
    startPending: () -> Boolean? = {
        val run = AdbStartWorker.runThatDelivered(target)
        val pending = AdbStartWorker.otherAttemptPending(context, except = run)
        // That request run again during the lookup cleared its record and may bring another server.
        if (pending == false && run != null && AdbStartWorker.runThatDelivered(target) != run) true else pending
    },
    canWrite: () -> Boolean = { canWriteSecureSettings(context) },
    write: (ContentResolver, String, Int) -> Boolean = SettingsHelper::tryPutGlobalInt,
    pause: suspend (Long) -> Unit = { delay(it) },
): UsbDebuggingOffOutcome {
    if (!enabled()) {
        stop(target)
        return UsbDebuggingOffOutcome.NOT_SET
    }
    // Shows the stop as underway while the checks run, so Stop and Update cannot race it.
    markStopping()
    val skip = try {
        checkBeforeStop(target, serverUid, readGroup)
    } catch (e: CancellationException) {
        stop(target)
        throw e
    }
    stop(target)
    if (skip != null) {
        LOGGER.i("USB debugging off: skipped, %s", skip)
        return skip
    }
    var waited = 0L
    while (alive(target) || state() == PorterStateMachine.State.STOPPING) {
        if (waited >= PORTER_STOP_WAIT_MS) {
            LOGGER.w("USB debugging off: Porter did not stop")
            return UsbDebuggingOffOutcome.FAILED
        }
        pause(STOP_POLL_MS)
        waited += STOP_POLL_MS
    }
    return turnOffAfterStop(context, target, enabled, held, state, startPending, canWrite, write)
}

/**
 * While [target] still runs: null when USB debugging may go off once it is gone. Turning it off
 * ends everything in adbd's process group, as for [runStarterOverAdb], so a server not started
 * over ADB, an original Shizuku server in the group, or a group that could not be read skips it.
 * Never throws anything but cancellation.
 */
internal suspend fun checkBeforeStop(
    target: IBinder,
    serverUid: (IBinder) -> Int? = ::serverUid,
    readGroup: suspend (IBinder) -> AdbGroup = ::readAdbGroupThroughPorter,
): UsbDebuggingOffOutcome? = try {
    val uid = serverUid(target)
    when {
        uid == null -> UsbDebuggingOffOutcome.UNKNOWN
        uid != SHELL_UID -> UsbDebuggingOffOutcome.ROOT
        else -> when (val group = readGroup(target)) {
            AdbGroup.Unknown -> UsbDebuggingOffOutcome.UNKNOWN
            is AdbGroup.Known -> if (group.shizuku) UsbDebuggingOffOutcome.SHIZUKU else null
        }
    }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    LOGGER.w(e, "USB debugging off: check failed")
    UsbDebuggingOffOutcome.UNKNOWN
}

/**
 * Once [target] is gone: turns USB debugging off unless a start is pending, another server is
 * held, or Porter no longer reads STOPPED. Never throws.
 */
internal fun turnOffAfterStop(
    context: Context,
    target: IBinder,
    enabled: () -> Boolean = { usbDebuggingOffActive() },
    held: () -> IBinder? = { ServerBinder.binder.value },
    state: () -> PorterStateMachine.State = { PorterStateMachine.instance.get() },
    startPending: () -> Boolean?,
    canWrite: () -> Boolean = { canWriteSecureSettings(context) },
    write: (ContentResolver, String, Int) -> Boolean = SettingsHelper::tryPutGlobalInt,
): UsbDebuggingOffOutcome = try {
    // Before the binder and state checks: the work lookup blocks, and a start can land meanwhile.
    val pending = startPending()
    when {
        pending == null -> UsbDebuggingOffOutcome.FAILED.also { LOGGER.w("USB debugging off: skipped, pending starts unknown") }
        pending -> UsbDebuggingOffOutcome.RESTARTED.also { LOGGER.i("USB debugging off: skipped, an ADB start is pending") }
        held().let { it != null && it !== target } ->
            UsbDebuggingOffOutcome.RESTARTED.also { LOGGER.i("USB debugging off: skipped, another server is running") }
        state() != PorterStateMachine.State.STOPPED ->
            UsbDebuggingOffOutcome.RESTARTED.also { LOGGER.i("USB debugging off: skipped, Porter is %s", state()) }
        !enabled() -> UsbDebuggingOffOutcome.NOT_SET
        !canWrite() -> UsbDebuggingOffOutcome.FAILED.also { LOGGER.w("USB debugging off: WRITE_SECURE_SETTINGS not granted") }
        !write(context.contentResolver, Settings.Global.ADB_ENABLED, 0) ->
            UsbDebuggingOffOutcome.FAILED.also { LOGGER.w("USB debugging off: write denied") }
        else -> UsbDebuggingOffOutcome.WRITTEN.also { LOGGER.i("USB debugging off: written") }
    }
} catch (e: Exception) {
    LOGGER.e(e, "USB debugging off: failed")
    UsbDebuggingOffOutcome.FAILED
}

/** The state follows a server's death on the main thread, a moment after the binder dies. Returns whether it did. */
internal suspend fun awaitStopSettled(
    state: () -> PorterStateMachine.State = { PorterStateMachine.instance.get() },
    pause: suspend (Long) -> Unit = { delay(it) },
): Boolean {
    var waited = 0L
    while (state() == PorterStateMachine.State.STOPPING) {
        if (waited >= PORTER_STOP_WAIT_MS) return false
        pause(STOP_POLL_MS)
        waited += STOP_POLL_MS
    }
    return true
}

private fun canWriteSecureSettings(context: Context): Boolean =
    context.checkSelfPermission(WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

private fun serverUid(binder: IBinder): Int? = try {
    Porter.connection.value?.takeIf { it.binder === binder }?.uid
        ?: IPorterService.Stub.asInterface(binder).uid
} catch (e: Exception) {
    LOGGER.w(e, "USB debugging off: could not read the server's uid")
    null
}

/** Reads adbd's process group through [server] instead of a new ADB connection. */
internal suspend fun readAdbGroupThroughPorter(
    server: IBinder,
    command: suspend (Array<String>, Long, IBinder) -> String = { arguments, timeout, binder ->
        CompatibilityService.command(arguments, timeoutSeconds = timeout, server = binder)
    },
): AdbGroup = try {
    val output = command(arrayOf("sh", "-c", groupCheckScript()), GROUP_CHECK_TIMEOUT_S, server)
    parseAdbGroup(output).also { LOGGER.i("ADB process group check through Porter: $it") }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    LOGGER.w(e, "ADB process group check through Porter failed")
    AdbGroup.Unknown
}

/** stderr would land after the end marker here, unlike on an ADB shell stream. */
internal fun groupCheckScript(): String = "{ ${ADB_GROUP_CHECK_COMMAND.removePrefix("shell:")}; } 2>/dev/null"

/** Whether a stop's result clears a notice an earlier automation STOP left. */
internal fun clearsNotice(outcome: UsbDebuggingOffOutcome): Boolean = outcome == UsbDebuggingOffOutcome.WRITTEN

/** What an automation STOP posts: the user did not watch it, and a success needs no word. */
@StringRes
internal fun automationNotice(outcome: UsbDebuggingOffOutcome): Int? =
    if (outcome == UsbDebuggingOffOutcome.WRITTEN) null else outcome.message

internal const val USB_DEBUGGING_OFF_NOTIFICATION_ID = 1452

private fun showUsbDebuggingOffNotification(context: Context, @StringRes message: Int) {
    try {
        if (!NotificationAlerts.canAlert(context, NotificationChannels.ADB_START)) return
        NotificationChannels.create(context, NotificationChannels.ADB_START,
            context.getString(R.string.notification_channel_service_status), NotificationManager.IMPORTANCE_LOW)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val text = context.getString(message)
        val pendingIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(
                context, USB_DEBUGGING_OFF_NOTIFICATION_ID, it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val notification = NotificationCompat.Builder(context, NotificationChannels.ADB_START)
            .setSmallIcon(R.drawable.ic_system_icon)
            .setContentTitle(context.getString(R.string.settings_usb_debugging_off))
            .setContentText(text)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setSilent(true)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .build()
        nm.notify(USB_DEBUGGING_OFF_NOTIFICATION_ID, notification)
    } catch (e: Exception) {
        LOGGER.w(e, "Could not post the USB debugging notification")
    }
}

private fun cancelUsbDebuggingOffNotification(context: Context) {
    try {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(USB_DEBUGGING_OFF_NOTIFICATION_ID)
    } catch (e: Exception) {
        LOGGER.w(e, "Could not cancel the USB debugging notification")
    }
}

/** The user's stops: the Stop button and the automation STOP broadcast. */
internal object UsbDebuggingOff {

    /** Not tied to a screen: leaving it between the stop and the write would leave the write undone. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val mutex = Mutex()

    /** Stops right away while the setting is off, as a plain stop always did. */
    fun stopInBackground(context: Context) {
        if (!usbDebuggingOffActive()) {
            ServiceStatusRepository.stop()
            return
        }
        val appContext = context.applicationContext
        scope.launch {
            val outcome = serialized { stopAndTurnOffUsbDebugging(appContext, it) } ?: return@launch
            if (clearsNotice(outcome)) cancelUsbDebuggingOffNotification(appContext)
            val message = outcome.message ?: return@launch
            withContext(Dispatchers.Main) { Toast.makeText(appContext, message, Toast.LENGTH_LONG).show() }
        }
    }

    /** For a caller already off the main thread that must not return before the write. */
    fun stopBlocking(context: Context) {
        if (!usbDebuggingOffActive()) {
            ServiceStatusRepository.stop()
            return
        }
        val appContext = context.applicationContext
        val outcome = runBlocking { serialized { stopAndTurnOffUsbDebugging(appContext, it) } } ?: return
        reportUnattended(appContext, outcome)
    }

    /** For a stop nobody watched: a notice when USB debugging stays on, none on success. */
    fun reportUnattended(context: Context, outcome: UsbDebuggingOffOutcome) {
        val message = automationNotice(outcome)
        if (message != null) showUsbDebuggingOffNotification(context, message)
        else if (clearsNotice(outcome)) cancelUsbDebuggingOffNotification(context)
    }

    /** Runs [block] while no user stop is in flight, and keeps the next one waiting until it ends. */
    suspend fun <T> exclusive(block: suspend () -> T): T = mutex.withLock { block() }

    /**
     * One stop at a time; a request that waited acts only on a server still running then, so a
     * second Stop during the first is neither lost nor run against a server already gone.
     */
    internal suspend fun serialized(
        running: () -> Boolean = { PorterStateMachine.instance.isRunning() },
        held: () -> IBinder? = { ServerBinder.binder.value },
        act: suspend (IBinder) -> UsbDebuggingOffOutcome,
    ): UsbDebuggingOffOutcome? = mutex.withLock {
        val target = held()?.takeIf { running() }
        if (target == null) {
            LOGGER.i("USB debugging off: no running server to stop")
            return@withLock null
        }
        act(target)
    }
}

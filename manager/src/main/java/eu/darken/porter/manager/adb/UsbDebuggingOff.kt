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
    TCP(R.string.usb_debugging_off_skip_tcp),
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
 * debugging off once it is gone. Skipped for a server not started over ADB, while ADB is on TCP,
 * unless adbd's group could be read and holds no original Shizuku server (as for
 * [runStarterOverAdb]), and when another server or an ADB start took over meanwhile. The checks
 * need the server, so they run before the stop. Never throws anything but cancellation.
 */
internal suspend fun stopAndTurnOffUsbDebugging(
    context: Context,
    target: IBinder,
    enabled: () -> Boolean = { usbDebuggingOffActive() },
    serverUid: (IBinder) -> Int? = ::serverUid,
    adbTcpPort: () -> Int = EnvironmentUtils::getAdbTcpPort,
    readGroup: suspend (IBinder) -> AdbGroup = ::readAdbGroupThroughPorter,
    markStopping: () -> Unit = { PorterStateMachine.instance.set(PorterStateMachine.State.STOPPING) },
    stop: (IBinder) -> Unit = { ServiceStatusRepository.stop(it) },
    alive: (IBinder) -> Boolean = { it.pingBinder() },
    held: () -> IBinder? = { ServerBinder.binder.value },
    state: () -> PorterStateMachine.State = { PorterStateMachine.instance.get() },
    startPending: () -> Boolean = { AdbStartWorker.attempting(context) },
    canWrite: () -> Boolean = {
        context.checkSelfPermission(WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED
    },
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
        skipBeforeStop(target, serverUid, adbTcpPort, readGroup)
    } catch (e: CancellationException) {
        stop(target)
        throw e
    } catch (e: Exception) {
        LOGGER.w(e, "USB debugging off: check failed")
        UsbDebuggingOffOutcome.UNKNOWN
    }
    stop(target)
    if (skip != null) {
        LOGGER.i("USB debugging off: skipped, %s", skip)
        return skip
    }
    try {
        var waited = 0L
        while (alive(target) || state() == PorterStateMachine.State.STOPPING) {
            if (waited >= PORTER_STOP_WAIT_MS) {
                LOGGER.w("USB debugging off: Porter did not stop")
                return UsbDebuggingOffOutcome.FAILED
            }
            pause(STOP_POLL_MS)
            waited += STOP_POLL_MS
        }
        // Before the binder and state checks: the work lookup blocks, and a start can land meanwhile.
        if (startPending()) {
            LOGGER.i("USB debugging off: skipped, an ADB start is pending")
            return UsbDebuggingOffOutcome.RESTARTED
        }
        val current = held()
        if (current != null && current !== target) {
            LOGGER.i("USB debugging off: skipped, another server is running")
            return UsbDebuggingOffOutcome.RESTARTED
        }
        if (state() != PorterStateMachine.State.STOPPED) {
            LOGGER.i("USB debugging off: skipped, Porter is %s", state())
            return UsbDebuggingOffOutcome.RESTARTED
        }
        if (!enabled()) return UsbDebuggingOffOutcome.NOT_SET
        if (!canWrite()) {
            LOGGER.w("USB debugging off: WRITE_SECURE_SETTINGS not granted")
            return UsbDebuggingOffOutcome.FAILED
        }
        if (!write(context.contentResolver, Settings.Global.ADB_ENABLED, 0)) {
            LOGGER.w("USB debugging off: write denied")
            return UsbDebuggingOffOutcome.FAILED
        }
        LOGGER.i("USB debugging off: written")
        return UsbDebuggingOffOutcome.WRITTEN
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        LOGGER.e(e, "USB debugging off: failed")
        return UsbDebuggingOffOutcome.FAILED
    }
}

private suspend fun skipBeforeStop(
    target: IBinder,
    serverUid: (IBinder) -> Int?,
    adbTcpPort: () -> Int,
    readGroup: suspend (IBinder) -> AdbGroup,
): UsbDebuggingOffOutcome? {
    val uid = serverUid(target) ?: return UsbDebuggingOffOutcome.UNKNOWN
    if (uid != SHELL_UID) return UsbDebuggingOffOutcome.ROOT
    if (adbTcpPort() > 0) return UsbDebuggingOffOutcome.TCP
    return when (val group = readGroup(target)) {
        AdbGroup.Unknown -> UsbDebuggingOffOutcome.UNKNOWN
        is AdbGroup.Known -> if (group.shizuku) UsbDebuggingOffOutcome.SHIZUKU else null
    }
}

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
        val message = automationNotice(outcome)
        if (message != null) showUsbDebuggingOffNotification(appContext, message)
        else if (clearsNotice(outcome)) cancelUsbDebuggingOffNotification(appContext)
    }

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

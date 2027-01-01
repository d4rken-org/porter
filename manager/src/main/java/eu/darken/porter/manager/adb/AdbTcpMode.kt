package eu.darken.porter.manager.adb

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationCompat
import java.io.Closeable
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import eu.darken.porter.manager.NotificationChannels
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.R
import eu.darken.porter.manager.receiver.PorterReceiverStarter
import eu.darken.porter.manager.service.ServiceStatusRepository
import eu.darken.porter.manager.utils.EnvironmentUtils
import eu.darken.porter.manager.utils.LOGGER
import eu.darken.porter.manager.utils.NotificationAlerts
import eu.darken.porter.manager.utils.SettingsHelper

internal sealed interface AdbTcpClose {
    /** ADB was not on TCP. */
    data object NotOpen : AdbTcpClose

    /** [stopped]: names of what else the switch stopped. */
    data class Closed(val port: Int, val stopped: List<String>) : AdbTcpClose

    /** Left open because an original Shizuku server started over ADB runs, or might; a reboot closes it. */
    data class Skipped(val port: Int, val reason: SkipReason) : AdbTcpClose

    data class Failed(val port: Int, val reason: Reason) : AdbTcpClose

    enum class SkipReason { SHIZUKU, UNKNOWN }

    /** [USB_DEBUGGING_OFF]: ADB could not be reached while USB debugging is off, or unreadable as on Android 17. */
    enum class Reason { KEY, CONNECT, USB_DEBUGGING_OFF, PORTER_STILL_RUNNING, STILL_ON_TCP, ERROR }
}

internal object AdbTcpMode {

    /** Not tied to a screen: leaving one between stopping Porter and closing the port would leave both undone. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val closing = MutableStateFlow(false)

    /** True while [closeInBackground] runs. */
    val isClosing: StateFlow<Boolean> = closing.asStateFlow()

    private val screens = AtomicInteger(0)

    private val unreachable = MutableStateFlow<Int?>(null)

    /** The port a close could not reach ADB for while USB debugging was off, for a screen to explain. */
    val unreachablePort: StateFlow<Int?> = unreachable.asStateFlow()

    /** Between a close screen's resume and pause: the explanation then goes to it, not to a toast. */
    fun screenShown() { screens.incrementAndGet() }
    fun screenHidden() { screens.decrementAndGet() }

    fun dismissUnreachable() { unreachable.value = null }

    /** Closes the port and reports the result in a toast. Ignored while a close is still running. */
    fun closeInBackground(context: Context) {
        if (!closing.compareAndSet(false, true)) return
        unreachable.value = null
        val appContext = context.applicationContext
        scope.launch {
            try {
                val result = close(appContext)
                if (result is AdbTcpClose.Failed && result.reason == AdbTcpClose.Reason.USB_DEBUGGING_OFF && screens.get() > 0) {
                    unreachable.value = result.port
                    return@launch
                }
                withContext(Dispatchers.Main) {
                    Toast.makeText(appContext, adbTcpCloseMessage(appContext, result), Toast.LENGTH_LONG).show()
                }
            } finally {
                closing.value = false
            }
        }
    }

    suspend fun close(context: Context): AdbTcpClose = withContext(Dispatchers.IO) {
        var key: AdbKey? = null
        closeAdbTcpPort(
            connect = { port ->
                val adbKey = key ?: runCatching { AdbKey(PreferenceAdbKeyStore(PorterSettings.preferences)) }
                    .getOrElse {
                        if (it is CancellationException) throw it
                        else throw AdbKeyException(it)
                    }
                    .also { key = it }
                val client = AdbClient("127.0.0.1", port, adbKey, false)
                try {
                    client.connect()
                } catch (e: Exception) {
                    client.close()
                    throw e
                }
                client
            },
            command = { client, cmd, listener -> client.command(cmd, listener) },
            usbDebuggingMaybeOff = {
                usbDebuggingMaybeOff(
                    Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 1),
                    SettingsHelper.isAdbEnabledSettingTrusted(),
                )
            },
        )
    }
}

/** Android 17 can report USB debugging off to apps while it is on, so there it might be either. */
internal fun usbDebuggingMaybeOff(adbEnabled: Int, trusted: Boolean): Boolean = !trusted || adbEnabled == 0

private fun adbTcpCloseMessage(context: Context, result: AdbTcpClose): String = when (result) {
    AdbTcpClose.NotOpen -> context.getString(R.string.settings_adb_tcp_mode_close_not_open)
    is AdbTcpClose.Closed ->
        if (result.stopped.isEmpty()) context.getString(R.string.settings_adb_tcp_mode_closed, result.port)
        else context.getString(R.string.settings_adb_tcp_mode_closed_stopped, result.port, result.stopped.joinToString(", "))
    is AdbTcpClose.Skipped -> context.getString(
        when (result.reason) {
            AdbTcpClose.SkipReason.SHIZUKU -> R.string.settings_adb_tcp_mode_close_shizuku_running
            AdbTcpClose.SkipReason.UNKNOWN -> R.string.settings_adb_tcp_mode_close_shizuku_unknown
        },
        result.port,
    )
    is AdbTcpClose.Failed -> if (result.reason == AdbTcpClose.Reason.USB_DEBUGGING_OFF) {
        context.getString(R.string.adb_tcp_close_unreachable_short, result.port)
    } else context.getString(
        R.string.settings_adb_tcp_mode_close_failed,
        result.port,
        context.getString(
            when (result.reason) {
                AdbTcpClose.Reason.KEY -> R.string.settings_adb_tcp_mode_close_failed_key
                AdbTcpClose.Reason.CONNECT, AdbTcpClose.Reason.USB_DEBUGGING_OFF -> R.string.settings_adb_tcp_mode_close_failed_connect
                AdbTcpClose.Reason.PORTER_STILL_RUNNING -> R.string.settings_adb_tcp_mode_close_failed_porter
                AdbTcpClose.Reason.STILL_ON_TCP -> R.string.settings_adb_tcp_mode_close_failed_still_tcp
                AdbTcpClose.Reason.ERROR -> R.string.settings_adb_tcp_mode_close_failed_error
            }
        ),
    )
}

internal const val ADB_TCP_MODE_STOPPED_NOTIFICATION_ID = 1449

/** Names what a switch to TCP stopped during a background start; without the notification permission it is not shown. */
internal fun showAdbTcpModeStoppedNotification(context: Context, names: List<String>) {
    try {
        NotificationChannels.create(context, NotificationChannels.ADB_START,
            context.getString(R.string.notification_channel_service_status), NotificationManager.IMPORTANCE_LOW)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val msg = context.getString(R.string.adb_tcp_mode_stopped_text, names.joinToString(", "))
        val pendingIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(
                context, ADB_TCP_MODE_STOPPED_NOTIFICATION_ID, it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val notification = NotificationCompat.Builder(context, NotificationChannels.ADB_START)
            .setSmallIcon(R.drawable.ic_system_icon)
            .setContentTitle(context.getString(R.string.adb_tcp_mode_stopped_title))
            .setContentText(msg)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setSilent(true)
            .setStyle(NotificationCompat.BigTextStyle().bigText(msg))
            .build()

        nm.notify(ADB_TCP_MODE_STOPPED_NOTIFICATION_ID, notification)
    } catch (e: Exception) {
        LOGGER.w(e, "Could not post the ADB TCP switch notification")
    }
}

internal const val ADB_TCP_MODE_SHIZUKU_NOTIFICATION_ID = 1451

/**
 * Tells once per boot, and only when it can be shown, that a background start kept wireless
 * debugging for an original Shizuku server.
 */
internal fun showAdbTcpModeShizukuSkipNotification(context: Context) {
    try {
        val bootCount = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
        if (bootCount < 0) return
        if (!NotificationAlerts.canAlert(context, NotificationChannels.ADB_START)) return
        if (!PorterSettings.claimShizukuNoticeBoot(bootCount)) return

        NotificationChannels.create(context, NotificationChannels.ADB_START,
            context.getString(R.string.notification_channel_service_status), NotificationManager.IMPORTANCE_LOW)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val msg = context.getString(R.string.adb_tcp_mode_shizuku_skip_text)
        val pendingIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(
                context, ADB_TCP_MODE_SHIZUKU_NOTIFICATION_ID, it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        val notification = NotificationCompat.Builder(context, NotificationChannels.ADB_START)
            .setSmallIcon(R.drawable.ic_system_icon)
            .setContentTitle(context.getString(R.string.adb_tcp_mode_shizuku_skip_title))
            .setContentText(msg)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setSilent(true)
            .setStyle(NotificationCompat.BigTextStyle().bigText(msg))
            .build()

        nm.notify(ADB_TCP_MODE_SHIZUKU_NOTIFICATION_ID, notification)
    } catch (e: Exception) {
        LOGGER.w(e, "Could not post the ADB TCP Shizuku notification")
    }
}

internal fun cancelAdbTcpModeShizukuSkipNotification(context: Context) {
    try {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(ADB_TCP_MODE_SHIZUKU_NOTIFICATION_ID)
    } catch (e: Exception) {
        LOGGER.w(e, "Could not cancel the ADB TCP Shizuku notification")
    }
}

internal const val PORTER_STOP_WAIT_MS = 10_000L

/**
 * Switches adbd from TCP back to USB with `usb:`, each command on its own plain connection from
 * [connect]. adbd restarts on it and init kills adbd's process group, so the port stays open
 * unless the group could be read and holds no original Shizuku server, and Porter's own server
 * is stopped first, deliberately, so its death is not taken for a crash.
 */
internal suspend fun <C : Closeable> closeAdbTcpPort(
    connect: suspend (port: Int) -> C,
    command: (C, String, (ByteArray) -> Unit) -> Unit,
    readTcpPort: () -> Int = EnvironmentUtils::getAdbTcpPort,
    isServerRunning: () -> Boolean = { PorterReceiverStarter.isServerRunning() },
    stopServer: () -> Unit = { ServiceStatusRepository.stop() },
    usbDebuggingMaybeOff: () -> Boolean = { false },
    pause: suspend (Long) -> Unit = { delay(it) },
): AdbTcpClose {
    val port = readTcpPort()
    if (port <= 0) return AdbTcpClose.NotOpen

    fun connectFailure(e: Exception): AdbTcpClose.Failed {
        LOGGER.w(e, "Connect to close ADB TCP port $port failed")
        val reason = when {
            e is AdbKeyException -> AdbTcpClose.Reason.KEY
            // The port stays set with adbd stopped; only turning USB debugging on reopens it to close.
            usbDebuggingMaybeOff() -> AdbTcpClose.Reason.USB_DEBUGGING_OFF
            else -> AdbTcpClose.Reason.CONNECT
        }
        return AdbTcpClose.Failed(port, reason)
    }

    suspend fun waitUntil(limitMs: Long, condition: () -> Boolean): Boolean {
        var waited = 0L
        while (!condition()) {
            if (waited >= limitMs) return false
            pause(TCP_SWITCH_POLL_MS)
            waited += TCP_SWITCH_POLL_MS
        }
        return true
    }

    return try {
        val checkClient = try {
            connect(port)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return connectFailure(e)
        }
        val group = readAdbGroup(checkClient, command)
        if (group !is AdbGroup.Known || group.shizuku) {
            val reason = if (group is AdbGroup.Known) AdbTcpClose.SkipReason.SHIZUKU else AdbTcpClose.SkipReason.UNKNOWN
            LOGGER.i("Not closing ADB TCP port $port: $reason")
            return AdbTcpClose.Skipped(port, reason)
        }
        val stopped = group.others.map { it.name }.distinct()

        if (isServerRunning()) {
            LOGGER.i("Stopping Porter to close ADB TCP port $port")
            stopServer()
            if (!waitUntil(PORTER_STOP_WAIT_MS) { !isServerRunning() }) {
                return AdbTcpClose.Failed(port, AdbTcpClose.Reason.PORTER_STILL_RUNNING)
            }
        }

        val client = try {
            connect(port)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return connectFailure(e)
        }
        client.use {
            currentCoroutineContext().ensureActive()
            try {
                command(it, "usb:") {}
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                LOGGER.i("USB switch reply ended: $e")
            }
        }

        if (waitUntil(TCP_SWITCH_WAIT_MS) { readTcpPort() <= 0 }) AdbTcpClose.Closed(port, stopped)
        else AdbTcpClose.Failed(port, AdbTcpClose.Reason.STILL_ON_TCP)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        LOGGER.w(e, "Closing ADB TCP port $port failed")
        AdbTcpClose.Failed(port, AdbTcpClose.Reason.ERROR)
    }
}

package eu.darken.porter.manager.adb

import android.content.Context
import android.widget.Toast
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.R
import eu.darken.porter.manager.receiver.PorterReceiverStarter
import eu.darken.porter.manager.service.ServiceStatusRepository
import eu.darken.porter.manager.utils.EnvironmentUtils
import eu.darken.porter.manager.utils.LOGGER

internal sealed interface AdbTcpClose {
    /** ADB was not on TCP. */
    data object NotOpen : AdbTcpClose

    data class Closed(val port: Int) : AdbTcpClose

    /** Left open because the original Shizuku server runs, or might; a reboot closes it. */
    data class Skipped(val port: Int, val shizuku: ShizukuServer) : AdbTcpClose

    data class Failed(val port: Int, val reason: Reason) : AdbTcpClose

    enum class Reason { KEY, CONNECT, PORTER_STILL_RUNNING, STILL_ON_TCP, ERROR }
}

internal object AdbTcpMode {

    /** Not tied to a screen: leaving one between stopping Porter and closing the port would leave both undone. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val closing = AtomicBoolean(false)

    /** Closes the port and reports the result in a toast. Ignored while a close is still running. */
    fun closeInBackground(context: Context) {
        if (!closing.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        scope.launch {
            try {
                val result = close()
                withContext(Dispatchers.Main) {
                    Toast.makeText(appContext, adbTcpCloseMessage(appContext, result), Toast.LENGTH_LONG).show()
                }
            } finally {
                closing.set(false)
            }
        }
    }

    suspend fun close(): AdbTcpClose = withContext(Dispatchers.IO) {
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
        )
    }
}

private fun adbTcpCloseMessage(context: Context, result: AdbTcpClose): String = when (result) {
    AdbTcpClose.NotOpen -> context.getString(R.string.settings_adb_tcp_mode_close_not_open)
    is AdbTcpClose.Closed -> context.getString(R.string.settings_adb_tcp_mode_closed, result.port)
    is AdbTcpClose.Skipped -> context.getString(
        if (result.shizuku == ShizukuServer.RUNNING) R.string.settings_adb_tcp_mode_close_shizuku_running
        else R.string.settings_adb_tcp_mode_close_shizuku_unknown,
        result.port,
    )
    is AdbTcpClose.Failed -> context.getString(
        R.string.settings_adb_tcp_mode_close_failed,
        result.port,
        context.getString(
            when (result.reason) {
                AdbTcpClose.Reason.KEY -> R.string.settings_adb_tcp_mode_close_failed_key
                AdbTcpClose.Reason.CONNECT -> R.string.settings_adb_tcp_mode_close_failed_connect
                AdbTcpClose.Reason.PORTER_STILL_RUNNING -> R.string.settings_adb_tcp_mode_close_failed_porter
                AdbTcpClose.Reason.STILL_ON_TCP -> R.string.settings_adb_tcp_mode_close_failed_still_tcp
                AdbTcpClose.Reason.ERROR -> R.string.settings_adb_tcp_mode_close_failed_error
            }
        ),
    )
}

internal const val PORTER_STOP_WAIT_MS = 10_000L

/**
 * Switches adbd from TCP back to USB with `usb:`, each command on its own plain connection from
 * [connect]. adbd restarts on it and init kills everything started over it, so the port stays
 * open unless the original Shizuku server is known not to run, and Porter's own server is
 * stopped first, deliberately, so its death is not taken for a crash.
 */
internal suspend fun <C : Closeable> closeAdbTcpPort(
    connect: suspend (port: Int) -> C,
    command: (C, String, (ByteArray) -> Unit) -> Unit,
    readTcpPort: () -> Int = EnvironmentUtils::getAdbTcpPort,
    isServerRunning: () -> Boolean = { PorterReceiverStarter.isServerRunning() },
    stopServer: () -> Unit = { ServiceStatusRepository.stop() },
    pause: suspend (Long) -> Unit = { delay(it) },
): AdbTcpClose {
    val port = readTcpPort()
    if (port <= 0) return AdbTcpClose.NotOpen

    fun connectFailure(e: Exception): AdbTcpClose.Failed {
        LOGGER.w(e, "Connect to close ADB TCP port $port failed")
        val reason = if (e is AdbKeyException) AdbTcpClose.Reason.KEY else AdbTcpClose.Reason.CONNECT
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
        val shizuku = readShizukuServer(checkClient, command)
        if (shizuku != ShizukuServer.ABSENT) {
            LOGGER.i("Not closing ADB TCP port $port: Shizuku server $shizuku")
            return AdbTcpClose.Skipped(port, shizuku)
        }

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

        if (waitUntil(TCP_SWITCH_WAIT_MS) { readTcpPort() <= 0 }) AdbTcpClose.Closed(port)
        else AdbTcpClose.Failed(port, AdbTcpClose.Reason.STILL_ON_TCP)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        LOGGER.w(e, "Closing ADB TCP port $port failed")
        AdbTcpClose.Failed(port, AdbTcpClose.Reason.ERROR)
    }
}

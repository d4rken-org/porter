package eu.darken.porter.manager.adb

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.net.SocketTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.starter.Starter
import eu.darken.porter.manager.utils.EnvironmentUtils
import eu.darken.porter.manager.utils.LOGGER
import eu.darken.porter.manager.utils.PorterStateMachine

private const val TAG = "AdbStarter"

object AdbStarter {
    /** [requireTls] is for a [port] found through wireless debugging's TLS service rather than `adb tcpip`. */
    suspend fun startAdb(context: Context, port: Int, requireTls: Boolean, log: ((String) -> Unit)? = null) {
        PorterStateMachine.instance.set(PorterStateMachine.State.STARTING)
        log?.invoke("Starting with wireless adb...\n")

        withContext(Dispatchers.IO) {
            val key = runCatching { AdbKey(PreferenceAdbKeyStore(PorterSettings.preferences)) }
                .getOrElse {
                    if (it is CancellationException) throw it
                    else throw AdbKeyException(it)
                }

            runStarterOverAdb(
                context, port, requireTls, "shell:${Starter.internalCommand}", log,
                connect = { p, tls -> connectWithRetry(p, key, tls) },
                command = { client, cmd, listener -> client.command(cmd, listener) },
            )
        }
    }

    private suspend fun connectWithRetry(port: Int, key: AdbKey, requireTls: Boolean): AdbClient {
        var delayTime = 0L
        val maxAttempts = 5
        for (attempt in 1..maxAttempts) {
            delay(delayTime)
            val client = AdbClient("127.0.0.1", port, key, requireTls)
            try {
                client.connect()
                return client
            } catch (e: Exception) {
                client.close()
                Log.w(TAG, "Connection attempt $attempt of $maxAttempts failed", e)
                if (attempt == maxAttempts || e is SocketTimeoutException || e is AdbPairingRequiredException) throw e
                delayTime += 1000
            }
        }
        error("unreachable")
    }
}

/** Starts the service over ADB on [port] and waits for it, then applies the post-start turn-off. */
internal suspend fun startOverAdb(
    context: Context,
    port: Int,
    requireTls: Boolean,
    log: ((String) -> Unit)? = null,
    start: suspend (Context, Int, Boolean, ((String) -> Unit)?) -> Unit = AdbStarter::startAdb,
    awaitService: suspend (((String) -> Unit)?) -> Unit = Starter::waitForBinder,
    turnOff: suspend (Context, Boolean) -> Unit = ::turnOffWirelessDebuggingAfterStart,
) {
    start(context, port, requireTls, log)
    awaitService(log)
    turnOff(context, requireTls)
}

internal const val TCP_SWITCH_WAIT_MS = 10_000L
internal const val TCP_SWITCH_POLL_MS = 250L
private const val TLS_REDISCOVERY_TIMEOUT_MS = 15_000L

/**
 * Runs [starterCommand] over ADB on [port], each command on its own connection from [connect].
 *
 * With [PorterSettings.adbTcpMode] on, a start over wireless debugging first switches adbd to TCP
 * on [PorterSettings.ADB_TCP_MODE_PORT] and starts over that. The switch restarts adbd, and init
 * kills everything started over it, so it has to come before the start, and it is skipped unless
 * the original Shizuku server is known not to run. A switch that does not take falls back to
 * wireless debugging.
 */
internal suspend fun <C : Closeable> runStarterOverAdb(
    context: Context,
    port: Int,
    requireTls: Boolean,
    starterCommand: String,
    log: ((String) -> Unit)?,
    connect: suspend (port: Int, requireTls: Boolean) -> C,
    command: (C, String, (ByteArray) -> Unit) -> Unit,
    readTcpPort: () -> Int = EnvironmentUtils::getAdbTcpPort,
    discoverTlsPort: suspend (exclude: Int) -> Int? = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) discoverTlsConnectPort(context, it) else null
    },
    pause: suspend (Long) -> Unit = { delay(it) },
) {
    suspend fun connectLogged(p: Int, tls: Boolean): C {
        log?.invoke("Connecting on port $p...")
        return connect(p, tls).also { log?.invoke("Successfully connected on port $p...\n") }
    }

    fun runStarter(client: C) = client.use { command(it, starterCommand) { bytes -> log?.invoke(String(bytes)) } }

    fun note(message: String) {
        log?.invoke(message)
        LOGGER.i(message)
    }

    if (!requireTls || !PorterSettings.adbTcpMode) {
        runStarter(connectLogged(port, requireTls))
        return
    }

    val shizuku = checkShizukuServer(port, connect, command)
    if (shizuku != ShizukuServer.ABSENT) {
        val reason = when (shizuku) {
            ShizukuServer.RUNNING -> "the Shizuku service is running"
            else -> "could not check for the Shizuku service"
        }
        note("Not switching ADB to TCP: $reason")
        runStarter(connectLogged(port, true))
        return
    }

    val tcpPort = PorterSettings.ADB_TCP_MODE_PORT
    note("Switching ADB to TCP port $tcpPort...")
    if (!sendTcpip(port, tcpPort, connect, command)) {
        note("Could not switch ADB to TCP, starting over wireless debugging")
        runStarter(connectLogged(port, true))
        return
    }

    var waited = 0L
    while (readTcpPort() != tcpPort) {
        if (waited >= TCP_SWITCH_WAIT_MS) {
            // adbd did not restart, so the wireless debugging port is still the one it listens on.
            note("ADB did not switch to TCP, starting over wireless debugging")
            runStarter(connectLogged(port, true))
            return
        }
        pause(TCP_SWITCH_POLL_MS)
        waited += TCP_SWITCH_POLL_MS
    }

    val tcpClient = try {
        connectLogged(tcpPort, false)
    } catch (e: CancellationException) {
        throw e
    } catch (tcpError: Exception) {
        LOGGER.w(tcpError, "TCP connect after the switch failed")
        // adbd restarted, so wireless debugging listens on a new port.
        note("Could not connect over TCP, looking for wireless debugging again")
        val found = try {
            discoverTlsPort(port)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LOGGER.w(e, "Wireless debugging rediscovery failed")
            null
        }
        if (found == null) throw tcpError
        val client = try {
            connectLogged(found, true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            tcpError.addSuppressed(e)
            throw tcpError
        }
        runStarter(client)
        return
    }
    runStarter(tcpClient)
}

/** Returns whether `tcpip:` went out; adbd restarts on it, so its reply may break off. */
private suspend fun <C : Closeable> sendTcpip(
    port: Int,
    tcpPort: Int,
    connect: suspend (Int, Boolean) -> C,
    command: (C, String, (ByteArray) -> Unit) -> Unit,
): Boolean {
    val client = try {
        connect(port, true)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        LOGGER.w(e, "Connect for the TCP switch failed")
        return false
    }
    client.use {
        currentCoroutineContext().ensureActive()
        try {
            command(it, "tcpip:$tcpPort") {}
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LOGGER.i("TCP switch reply ended: $e")
        }
    }
    return true
}

internal enum class ShizukuServer { RUNNING, ABSENT, UNKNOWN }

internal const val SHIZUKU_CHECK_MARKER = "porter-shizuku-check"
internal const val SHIZUKU_CHECK_COMMAND = "shell:pidof shizuku_server; echo $SHIZUKU_CHECK_MARKER:\$?"

private suspend fun <C : Closeable> checkShizukuServer(
    port: Int,
    connect: suspend (Int, Boolean) -> C,
    command: (C, String, (ByteArray) -> Unit) -> Unit,
): ShizukuServer {
    val client = try {
        connect(port, true)
    } catch (e: CancellationException) {
        throw e
    } catch (e: AdbPairingRequiredException) {
        throw e
    } catch (e: Exception) {
        LOGGER.w(e, "Shizuku server check failed")
        return ShizukuServer.UNKNOWN
    }
    return readShizukuServer(client, command)
}

/** Runs [SHIZUKU_CHECK_COMMAND] on [client] and closes it; a failed command is [ShizukuServer.UNKNOWN]. */
internal fun <C : Closeable> readShizukuServer(client: C, command: (C, String, (ByteArray) -> Unit) -> Unit): ShizukuServer {
    val output = ByteArrayOutputStream()
    try {
        client.use { command(it, SHIZUKU_CHECK_COMMAND) { bytes -> output.write(bytes) } }
    } catch (e: CancellationException) {
        throw e
    } catch (e: AdbPairingRequiredException) {
        throw e
    } catch (e: Exception) {
        LOGGER.w(e, "Shizuku server check failed")
        return ShizukuServer.UNKNOWN
    }
    val text = String(output.toByteArray(), Charsets.UTF_8)
    return parseShizukuCheck(text).also { LOGGER.i("Shizuku server check: $it") }
}

private val PID_LINE = Regex("""\d+(\s+\d+)*""")

/**
 * Reads the output of [SHIZUKU_CHECK_COMMAND]; any other shape is [ShizukuServer.UNKNOWN]:
 * ```
 * "1234 5678\nporter-shizuku-check:0\n"  RUNNING
 * "porter-shizuku-check:1\n"             ABSENT
 * ```
 */
internal fun parseShizukuCheck(output: String): ShizukuServer {
    val lines = output.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val prefix = "$SHIZUKU_CHECK_MARKER:"
    if (lines.count { it.contains(SHIZUKU_CHECK_MARKER) } != 1) return ShizukuServer.UNKNOWN
    val marker = lines.last().takeIf { it.startsWith(prefix) } ?: return ShizukuServer.UNKNOWN
    val status = marker.removePrefix(prefix).toIntOrNull() ?: return ShizukuServer.UNKNOWN
    val pids = lines.dropLast(1)
    return when {
        status == 0 && pids.isNotEmpty() && pids.all { PID_LINE.matches(it) } -> ShizukuServer.RUNNING
        status == 1 && pids.isEmpty() -> ShizukuServer.ABSENT
        else -> ShizukuServer.UNKNOWN
    }
}

@RequiresApi(Build.VERSION_CODES.R)
private suspend fun discoverTlsConnectPort(context: Context, exclude: Int): Int? =
    withTimeoutOrNull(TLS_REDISCOVERY_TIMEOUT_MS) {
        callbackFlow {
            val mdns = AdbMdns(context, AdbMdns.TLS_CONNECT) { found ->
                if (found.second > 0 && found.second != exclude) trySend(found.second)
            }
            mdns.start()
            awaitClose { mdns.stop() }
        }.first()
    }

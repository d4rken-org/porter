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
    /**
     * [requireTls] is for a [port] found through wireless debugging's TLS service rather than `adb tcpip`.
     * [onLaunch] runs right before the starter command is sent, with whether it goes over ADB on TCP.
     */
    suspend fun startAdb(context: Context, port: Int, requireTls: Boolean, log: ((String) -> Unit)? = null, onLaunch: (overTcp: Boolean) -> Unit = {}) {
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
                onLaunch = onLaunch,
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
private const val SWITCH_PORT_TRIES = 3
private const val TLS_REDISCOVERY_TIMEOUT_MS = 15_000L

/**
 * Runs [starterCommand] over ADB on [port], each command on its own connection from [connect].
 *
 * With [PorterSettings.adbTcpMode] on, a start over wireless debugging first switches adbd to TCP
 * on a port from [switchPort] and starts over that. The switch restarts adbd, and init kills
 * adbd's process group, so it has to come before the start. It is skipped unless the group could
 * be read and holds no original Shizuku server, and unless [portFree] finds a port nothing else
 * listens on: adbd would never bind a taken one while Android keeps reporting it, and later starts
 * go straight to the reported port. 5555 is not checked, see below; something other than adbd
 * holding it still leaves that dead port. What else the switch stops is noted, for a
 * background start ([log] null) through [notifyStopped]. A background start skipped for such a
 * Shizuku server says so through [notifyShizukuSkip], and a switch that took withdraws that
 * through [clearShizukuSkip]. A switch that does not take falls back to wireless debugging.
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
    switchPort: () -> Int = { adbTcpSwitchPort(PorterSettings.adbTcpPortChoice, PorterSettings.adbTcpCustomPort) },
    portFree: (Int) -> Boolean = ::isAdbTcpPortFree,
    discoverTlsPort: suspend (exclude: Int) -> Int? = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) discoverTlsConnectPort(context, it) else null
    },
    pause: suspend (Long) -> Unit = { delay(it) },
    notifyStopped: (names: List<String>) -> Unit = { showAdbTcpModeStoppedNotification(context, it) },
    notifyShizukuSkip: () -> Unit = { showAdbTcpModeShizukuSkipNotification(context) },
    clearShizukuSkip: () -> Unit = { cancelAdbTcpModeShizukuSkipNotification(context) },
    onLaunch: (overTcp: Boolean) -> Unit = {},
) {
    suspend fun connectLogged(p: Int, tls: Boolean): C {
        log?.invoke("Connecting on port $p...")
        return connect(p, tls).also { log?.invoke("Successfully connected on port $p...\n") }
    }

    fun runStarter(client: C, overTcp: Boolean = false) = client.use {
        onLaunch(overTcp)
        command(it, starterCommand) { bytes -> log?.invoke(String(bytes)) }
    }

    fun note(message: String) {
        log?.invoke(message)
        LOGGER.i(message)
    }

    if (!requireTls || !PorterSettings.adbTcpMode) {
        runStarter(connectLogged(port, requireTls), overTcp = !requireTls)
        return
    }

    val group = checkAdbGroup(port, connect, command)
    if (group !is AdbGroup.Known || group.shizuku) {
        val reason = if (group is AdbGroup.Known) "the Shizuku service started over ADB is running"
        else "could not check what runs over ADB"
        note("Not switching ADB to TCP: $reason")
        if (log == null && group is AdbGroup.Known && group.shizuku) notifyShizukuSkip()
        runStarter(connectLogged(port, true))
        return
    }

    // Random draws again for a taken port; a fixed choice returns the same port, which is tried once.
    // 5555 is not checked: adbd itself listens there without reporting a port where there is no USB,
    // as on the API 36 emulator, and the switch only moves it.
    val tried = linkedSetOf<Int>()
    val tcpPort = generateSequence { switchPort() }.take(SWITCH_PORT_TRIES).filter { tried.add(it) }
        .firstOrNull { it == PorterSettings.ADB_TCP_MODE_DEFAULT_PORT || portFree(it) }
    if (tcpPort == null) {
        note("Not switching ADB to TCP: port ${tried.joinToString(", ")} unavailable")
        runStarter(connectLogged(port, true))
        return
    }
    val others = group.others
    if (others.isEmpty()) note("Switching ADB to TCP port $tcpPort...")
    else note("Switching ADB to TCP port $tcpPort stops: ${others.joinToString(", ") { "${it.name} (pid ${it.pid})" }}")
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
    clearShizukuSkip()
    if (log == null && others.isNotEmpty()) notifyStopped(others.map { it.name }.distinct())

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
    runStarter(tcpClient, overTcp = true)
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

internal data class AdbProcess(val pid: Int, val name: String)

internal sealed interface AdbGroup {
    data object Unknown : AdbGroup

    /** [shizuku]: an original Shizuku server started over ADB is in the group. [others]: everything else the switch would stop. */
    data class Known(val shizuku: Boolean, val others: List<AdbProcess>) : AdbGroup
}

private const val GROUP_HEADER = "porter-group:"
private const val GROUP_PROC = "porter-group-proc:"
private const val GROUP_END = "porter-group-end"

/**
 * Lists adbd's process group: every process with a cgroup line ending in `/pid_<adbd pid>`, as
 * pid, parent pid and the first word of its command line.
 */
internal const val ADB_GROUP_CHECK_COMMAND =
    """shell:a=$(pidof adbd); echo "porter-group:$$:${'$'}a"; for f in $(grep -l "/pid_${'$'}a\$" /proc/[0-9]*/cgroup 2>/dev/null); do p=${'$'}{f#/proc/}; p=${'$'}{p%/cgroup}; pp=; while read -r k v; do [ "${'$'}k" = PPid: ] && pp=${'$'}v; done 2>/dev/null </proc/${'$'}p/status; n=$(tr '\0' '\n' 2>/dev/null </proc/${'$'}p/cmdline | head -n 1); echo "porter-group-proc:${'$'}p:${'$'}pp:${'$'}n"; done; echo porter-group-end"""

private suspend fun <C : Closeable> checkAdbGroup(
    port: Int,
    connect: suspend (Int, Boolean) -> C,
    command: (C, String, (ByteArray) -> Unit) -> Unit,
): AdbGroup {
    val client = try {
        connect(port, true)
    } catch (e: CancellationException) {
        throw e
    } catch (e: AdbPairingRequiredException) {
        throw e
    } catch (e: Exception) {
        LOGGER.w(e, "ADB process group check failed")
        return AdbGroup.Unknown
    }
    return readAdbGroup(client, command)
}

/** Runs [ADB_GROUP_CHECK_COMMAND] on [client] and closes it; a failed command is [AdbGroup.Unknown]. */
internal fun <C : Closeable> readAdbGroup(client: C, command: (C, String, (ByteArray) -> Unit) -> Unit): AdbGroup {
    val output = ByteArrayOutputStream()
    try {
        client.use { command(it, ADB_GROUP_CHECK_COMMAND) { bytes -> output.write(bytes) } }
    } catch (e: CancellationException) {
        throw e
    } catch (e: AdbPairingRequiredException) {
        throw e
    } catch (e: Exception) {
        LOGGER.w(e, "ADB process group check failed")
        return AdbGroup.Unknown
    }
    val text = String(output.toByteArray(), Charsets.UTF_8)
    return parseAdbGroup(text).also { LOGGER.i("ADB process group check: $it") }
}

/** adbd's helper restarts with adbd; Porter's own server is replaced by the start or stopped on purpose by the close. */
private val IGNORED_GROUP_NAMES = setOf("abb", "porter_server")

/**
 * Reads the output of [ADB_GROUP_CHECK_COMMAND] (header `porter-group:<shell pid>:<adbd pid>`);
 * any other shape, or one without adbd itself, is [AdbGroup.Unknown]:
 * ```
 * porter-group:4198:555
 * porter-group-proc:3414:1:sleep                              others
 * porter-group-proc:2001:1:shizuku_server                     shizuku
 * porter-group-proc:4198:555:/system/bin/sh                   dropped: the check's shell
 * porter-group-proc:4201::                                    dropped: gone before it was read
 * porter-group-proc:555:1:/apex/com.android.adbd/bin/adbd     dropped: adbd
 * porter-group-end
 * ```
 */
internal fun parseAdbGroup(output: String): AdbGroup {
    val lines = output.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.size < 2 || lines.last() != GROUP_END) return AdbGroup.Unknown
    val header = lines.first().takeIf { it.startsWith(GROUP_HEADER) }?.removePrefix(GROUP_HEADER)?.split(":")
        ?: return AdbGroup.Unknown
    if (header.size != 2) return AdbGroup.Unknown
    val self = header[0].toIntOrNull() ?: return AdbGroup.Unknown
    val adbd = header[1].toIntOrNull() ?: return AdbGroup.Unknown

    var adbdListed = false
    var shizuku = false
    val others = mutableListOf<AdbProcess>()
    for (line in lines.subList(1, lines.size - 1)) {
        if (!line.startsWith(GROUP_PROC)) return AdbGroup.Unknown
        val fields = line.removePrefix(GROUP_PROC).split(":", limit = 3)
        if (fields.size != 3) return AdbGroup.Unknown
        val pid = fields[0].toIntOrNull() ?: return AdbGroup.Unknown
        val ppid = if (fields[1].isEmpty()) null else fields[1].toIntOrNull() ?: return AdbGroup.Unknown
        val name = fields[2].substringAfterLast('/')
        when {
            pid == adbd -> adbdListed = true
            pid == self || ppid == self || name.isEmpty() || name in IGNORED_GROUP_NAMES -> Unit
            name == "shizuku_server" -> shizuku = true
            else -> others += AdbProcess(pid, name)
        }
    }
    return if (adbdListed) AdbGroup.Known(shizuku, others) else AdbGroup.Unknown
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

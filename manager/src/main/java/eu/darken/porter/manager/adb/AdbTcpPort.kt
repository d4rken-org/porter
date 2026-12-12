package eu.darken.porter.manager.adb

import eu.darken.porter.manager.PorterSettings
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket
import kotlin.random.Random

/** Which port the switch to ADB over TCP asks adbd for; [key] is what the settings store. */
enum class AdbTcpPortChoice(val key: String) {
    DEFAULT("default"),
    RANDOM("random"),
    CUSTOM("custom");

    companion object {
        fun fromKey(key: String?): AdbTcpPortChoice = entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

/** adbd runs as shell, which cannot listen below 1024. */
internal val ADB_TCP_PORT_RANGE = 1024..65535

/** Above the ports scanners try first, below the kernel's ephemeral range (32768-60999 on Android 16) that wireless debugging and outgoing connections take ports from. */
internal val ADB_TCP_RANDOM_PORT_RANGE = 10000..32767

internal fun isValidAdbTcpPort(port: Int) = port in ADB_TCP_PORT_RANGE

/** The text of the custom port field as a port, or null when it is not one adbd can use. */
internal fun parseAdbTcpPort(text: String): Int? = text.trim().toIntOrNull()?.takeIf { isValidAdbTcpPort(it) }

/** The port for the next switch: a fresh one for each switch with [AdbTcpPortChoice.RANDOM], the default while no custom port was entered. */
internal fun adbTcpSwitchPort(choice: AdbTcpPortChoice, customPort: Int?, random: Random = Random.Default): Int = when (choice) {
    AdbTcpPortChoice.DEFAULT -> PorterSettings.ADB_TCP_MODE_DEFAULT_PORT
    AdbTcpPortChoice.RANDOM -> random.nextInt(ADB_TCP_RANDOM_PORT_RANGE.first, ADB_TCP_RANDOM_PORT_RANGE.last + 1)
    AdbTcpPortChoice.CUSTOM -> customPort ?: PorterSettings.ADB_TCP_MODE_DEFAULT_PORT
}

/** Whether nothing listens on [port], judged by binding it once; adbd may still lose it to a later listener. */
internal fun isAdbTcpPortFree(port: Int): Boolean = try {
    ServerSocket().use {
        it.reuseAddress = true
        it.bind(InetSocketAddress(port))
    }
    true
} catch (e: IOException) {
    false
} catch (e: SecurityException) {
    false
}

/**
 * Whether the open [port] is not where the next switch goes. The open port says nothing about
 * whether Random picked it, so for Random only a port outside its range or [randomChosenWhileOpen] counts.
 */
internal fun adbTcpPortChangePending(port: Int, choice: AdbTcpPortChoice, customPort: Int?, randomChosenWhileOpen: Boolean): Boolean =
    port > 0 && when (choice) {
        AdbTcpPortChoice.RANDOM -> randomChosenWhileOpen || port !in ADB_TCP_RANDOM_PORT_RANGE
        else -> port != adbTcpSwitchPort(choice, customPort)
    }

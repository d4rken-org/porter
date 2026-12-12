package eu.darken.porter.manager.adb

import eu.darken.porter.manager.PorterSettings
import java.net.InetSocketAddress
import java.net.ServerSocket
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdbTcpPortTest {
    @Test fun anUnknownOrMissingChoiceIsTheDefault() {
        assertEquals(AdbTcpPortChoice.DEFAULT, AdbTcpPortChoice.fromKey(null))
        assertEquals(AdbTcpPortChoice.DEFAULT, AdbTcpPortChoice.fromKey("sequential"))
        AdbTcpPortChoice.entries.forEach { assertEquals(it, AdbTcpPortChoice.fromKey(it.key)) }
    }

    @Test fun portsAdbdCannotListenOnAreRejected() {
        mapOf(
            "1024" to 1024, "65535" to 65535, " 40123 " to 40123, "5555" to 5555,
            "1023" to null, "80" to null, "0" to null, "-1" to null, "65536" to null, "" to null, "55a" to null,
        ).forEach { (text, port) -> assertEquals(text, port, parseAdbTcpPort(text)) }
    }

    @Test fun theDefaultChoiceKeepsTheUsualPort() {
        assertEquals(PorterSettings.ADB_TCP_MODE_DEFAULT_PORT, adbTcpSwitchPort(AdbTcpPortChoice.DEFAULT, 40123))
    }

    @Test fun aCustomChoiceUsesItsPortAndTheDefaultUntilThereIsOne() {
        assertEquals(40123, adbTcpSwitchPort(AdbTcpPortChoice.CUSTOM, 40123))
        assertEquals(PorterSettings.ADB_TCP_MODE_DEFAULT_PORT, adbTcpSwitchPort(AdbTcpPortChoice.CUSTOM, null))
    }

    @Test fun aRandomChoicePicksAnewFromTheRandomRange() {
        val random = Random(196)
        val ports = List(200) { adbTcpSwitchPort(AdbTcpPortChoice.RANDOM, 40123, random) }
        assertTrue(ports.toString(), ports.all { it in ADB_TCP_RANDOM_PORT_RANGE })
        assertTrue(ports.toString(), ports.toSet().size > 100)
    }

    @Test fun theRandomRangeIsUsableAndAvoidsTheDefault() {
        assertTrue(ADB_TCP_RANDOM_PORT_RANGE.first in ADB_TCP_PORT_RANGE && ADB_TCP_RANDOM_PORT_RANGE.last in ADB_TCP_PORT_RANGE)
        assertTrue(PorterSettings.ADB_TCP_MODE_DEFAULT_PORT !in ADB_TCP_RANDOM_PORT_RANGE)
        assertNull(parseAdbTcpPort("${ADB_TCP_PORT_RANGE.first - 1}"))
    }

    @Test fun aPortSomethingListensOnIsNotFree() {
        ServerSocket().use { listener ->
            listener.bind(InetSocketAddress(0))
            assertFalse(isAdbTcpPortFree(listener.localPort))
        }
    }

    @Test fun aClosedPortIsFreeAgain() {
        val port = ServerSocket().use { it.bind(InetSocketAddress(0)); it.localPort }
        assertTrue(isAdbTcpPortFree(port))
    }

    @Test fun aFixedChoiceIsPendingWhileAnotherPortIsOpen() {
        assertTrue(adbTcpPortChangePending(20000, AdbTcpPortChoice.DEFAULT, null, false))
        assertFalse(adbTcpPortChangePending(5555, AdbTcpPortChoice.DEFAULT, 40123, false))
        assertTrue(adbTcpPortChangePending(5555, AdbTcpPortChoice.CUSTOM, 40123, false))
        assertFalse(adbTcpPortChangePending(40123, AdbTcpPortChoice.CUSTOM, 40123, false))
        // Custom without a saved port still goes to 5555.
        assertFalse(adbTcpPortChangePending(5555, AdbTcpPortChoice.CUSTOM, null, false))
    }

    @Test fun randomIsPendingOutsideItsRangeOrWhenChosenWhileOpen() {
        assertTrue(adbTcpPortChangePending(5555, AdbTcpPortChoice.RANDOM, null, false))
        assertFalse(adbTcpPortChangePending(20000, AdbTcpPortChoice.RANDOM, null, false))
        assertTrue(adbTcpPortChangePending(20000, AdbTcpPortChoice.RANDOM, null, true))
    }

    @Test fun nothingIsPendingWithoutAnOpenPort() {
        AdbTcpPortChoice.entries.forEach { assertFalse(adbTcpPortChangePending(-1, it, 40123, true)) }
    }
}

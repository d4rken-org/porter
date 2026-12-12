package eu.darken.porter.manager.adb

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.TestApplication
import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import javax.net.ssl.SSLProtocolException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = TestApplication::class, sdk = [34])
class RunStarterOverAdbTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()

    private class FakeClient(val port: Int) : Closeable {
        var used = false
        var closed = false
        override fun close() { closed = true }
    }

    private val events = mutableListOf<String>()
    private val logs = mutableListOf<String>()
    private val clients = mutableListOf<FakeClient>()
    private val pauses = mutableListOf<Long>()
    private val notified = mutableListOf<List<String>>()
    private var shizukuNotices = 0

    /** The index in [events] the next event takes, at each launch. */
    private val launches = mutableListOf<Int>()

    /** Whether each launch went over ADB on TCP. */
    private val overTcp = mutableListOf<Boolean>()

    private var checkOutput = groupOutput()
    private var checkFailure: Exception? = null
    private var tcpipFailure: Exception? = null
    private var switches = true
    private var switchPending = false
    private var requestedPort = -1
    /** Ports the free-port check reports as taken; a real bind would depend on the test host. */
    private val takenPorts = mutableSetOf<Int>()
    private val portChecks = mutableListOf<Int>()
    private var tcpPort = -1
    private var discovered: Int? = DISCOVERED_PORT
    private var discoveryFailure: Exception? = null

    /** Keyed by the 1-based number of the connect call. */
    private val connectFailures = mutableMapOf<Int, Exception>()
    private var cancelOnConnect: Int? = null
    private var connects = 0

    private val connect: suspend (Int, Boolean) -> FakeClient = { port, tls ->
        connects++
        events += "connect $port ${if (tls) "tls" else "plain"}"
        if (connects == cancelOnConnect) currentCoroutineContext().cancel()
        connectFailures[connects]?.let { throw it }
        FakeClient(port).also { clients += it }
    }

    private val command: (FakeClient, String, (ByteArray) -> Unit) -> Unit = { client, cmd, out ->
        assertFalse("command on a closed connection", client.closed)
        assertFalse("second command on one connection", client.used)
        client.used = true
        when {
            cmd == ADB_GROUP_CHECK_COMMAND -> {
                events += "check ${client.port}"
                checkFailure?.let { throw it }
                if (checkOutput.isNotEmpty()) out(checkOutput.toByteArray())
            }
            cmd.startsWith("tcpip:") -> {
                events += "$cmd ${client.port}"
                requestedPort = cmd.removePrefix("tcpip:").toInt()
                if (switches) switchPending = true
                tcpipFailure?.let { throw it }
            }
            cmd == STARTER -> {
                events += "starter ${client.port}"
                out("started".toByteArray())
            }
            else -> fail("unexpected command $cmd")
        }
    }

    private suspend fun start(
        requireTls: Boolean = true,
        port: Int = TLS_PORT,
        log: ((String) -> Unit)? = { logs += it },
        switchPort: (() -> Int)? = null,
    ) = runStarterOverAdb(
        application, port, requireTls, STARTER, log,
        connect = connect,
        command = command,
        readTcpPort = { tcpPort },
        switchPort = switchPort ?: { adbTcpSwitchPort(PorterSettings.adbTcpPortChoice, PorterSettings.adbTcpCustomPort) },
        portFree = { portChecks += it; it !in takenPorts },
        discoverTlsPort = { exclude ->
            events += "discover excluding $exclude"
            discoveryFailure?.let { throw it }
            discovered
        },
        pause = { ms ->
            events += "pause $ms"
            pauses += ms
            if (switchPending) tcpPort = requestedPort
        },
        notifyStopped = { names ->
            events += "notify $names"
            notified += names
        },
        notifyShizukuSkip = {
            events += "shizuku notice"
            shizukuNotices++
        },
        clearShizukuSkip = { events += CLEAR_NOTICE },
        onLaunch = {
            launches += events.size
            overTcp += it
        },
    )

    @Before fun setUp() {
        application.createDeviceProtectedStorageContext()
            .getSharedPreferences(PorterSettings.NAME, Context.MODE_PRIVATE).edit().clear().commit()
        PorterSettings.resetForTest()
        PorterSettings.initialize(application)
    }

    @After fun everyConnectionIsClosed() {
        assertTrue("a connection was left open", clients.all { it.closed })
    }

    private fun tcpMode() = PorterSettings.setAdbTcpMode(true)

    private val startOverTls = listOf("connect $TLS_PORT tls", "starter $TLS_PORT")
    private val checkOverTls = listOf("connect $TLS_PORT tls", "check $TLS_PORT")
    private val switchOverTls = listOf("connect $TLS_PORT tls", "tcpip:5555 $TLS_PORT")

    @Test fun withThePreferenceOffTheStartIsUnchanged() = runTest {
        start()
        assertEquals(startOverTls, events)
        assertEquals(listOf("Connecting on port $TLS_PORT...", "Successfully connected on port $TLS_PORT...\n", "started"), logs)
    }

    @Test fun theLaunchIsMarkedRightBeforeTheStarterCommand() = runTest {
        start()
        assertEquals(listOf(events.indexOf("starter $TLS_PORT")), launches)
    }

    /** Not before the switch: a server from elsewhere can arrive while adbd restarts. */
    @Test fun aSwitchedStartMarksTheLaunchOnlyForTheStarterCommand() = runTest {
        tcpMode()
        start()
        assertEquals(listOf(events.indexOf("starter 5555")), launches)
    }

    @Test fun aPlainStartIgnoresThePreference() = runTest {
        tcpMode()
        start(requireTls = false, port = 5555)
        assertEquals(listOf("connect 5555 plain", "starter 5555"), events)
        assertEquals(listOf("Connecting on port 5555...", "Successfully connected on port 5555...\n", "started"), logs)
    }

    @Test fun anAdbStartedShizukuServerSkipsTheSwitch() = runTest {
        tcpMode()
        checkOutput = groupOutput("porter-group-proc:2001:1:shizuku_server", "porter-group-proc:3414:1:sleep")
        start()
        assertEquals(checkOverTls + startOverTls, events)
        assertTrue(logs.toString(), "Not switching ADB to TCP: the Shizuku service started over ADB is running" in logs)
        assertEquals(0, shizukuNotices)
    }

    @Test fun aShizukuSkipInTheBackgroundNotifiesOnce() = runTest {
        tcpMode()
        checkOutput = groupOutput("porter-group-proc:2001:1:shizuku_server", "porter-group-proc:3414:1:sleep")
        start(log = null)
        assertEquals(checkOverTls + listOf("shizuku notice") + startOverTls, events)
        assertFalse(events.toString(), events.any { it.startsWith("tcpip:") })
        assertEquals(1, shizukuNotices)
        assertEquals(emptyList<List<String>>(), notified)
        assertFalse(events.toString(), CLEAR_NOTICE in events)
    }

    @Test fun anUnknownGroupInTheBackgroundNotifiesNothing() = runTest {
        tcpMode()
        checkOutput = ""
        start(log = null)
        assertEquals(checkOverTls + startOverTls, events)
        assertEquals(0, shizukuNotices)
        assertEquals(emptyList<List<String>>(), notified)
        assertFalse(events.toString(), CLEAR_NOTICE in events)
    }

    @Test fun aBackgroundStartWithoutShizukuGivesNoShizukuNotice() = runTest {
        tcpMode()
        checkOutput = groupOutput(*SLEEPERS)
        start(log = null)
        assertEquals(
            checkOverTls + switchOverTls + listOf(
                "pause $TCP_SWITCH_POLL_MS", CLEAR_NOTICE, "notify [sleep, sh]", "connect 5555 plain", "starter 5555",
            ),
            events,
        )
        assertEquals(0, shizukuNotices)
    }

    private suspend fun assertUnknownSkipsTheSwitch(expected: List<String> = checkOverTls + startOverTls) {
        start()
        assertEquals(expected, events)
        assertTrue(logs.toString(), "Not switching ADB to TCP: could not check what runs over ADB" in logs)
    }

    @Test fun aMissingEndSkipsTheSwitch() = runTest {
        tcpMode()
        checkOutput = "porter-group:4198:555\nporter-group-proc:555:1:adbd\n"
        assertUnknownSkipsTheSwitch()
    }

    @Test fun anUnparseableCheckSkipsTheSwitch() = runTest {
        tcpMode()
        checkOutput = "/system/bin/sh: syntax error: unexpected 'do'\n"
        assertUnknownSkipsTheSwitch()
    }

    @Test fun anEmptyCheckSkipsTheSwitch() = runTest {
        tcpMode()
        checkOutput = ""
        assertUnknownSkipsTheSwitch()
    }

    @Test fun aFailedCheckSkipsTheSwitch() = runTest {
        tcpMode()
        checkFailure = IOException("broken")
        assertUnknownSkipsTheSwitch()
    }

    @Test fun aFailedCheckConnectSkipsTheSwitch() = runTest {
        tcpMode()
        connectFailures[1] = ConnectException("refused")
        assertUnknownSkipsTheSwitch(listOf("connect $TLS_PORT tls") + startOverTls)
    }

    @Test fun pairingRequiredOnTheCheckPropagates() = runTest {
        tcpMode()
        val failure = AdbPairingRequiredException(SSLProtocolException("certificate unknown"))
        connectFailures[1] = failure
        try {
            start()
            fail("the pairing failure was swallowed")
        } catch (e: AdbPairingRequiredException) {
            assertSame(failure, e)
        }
        assertEquals(listOf("connect $TLS_PORT tls"), events)
    }

    @Test fun anEmptyGroupSwitchesThenStartsOverTcp() = runTest {
        tcpMode()
        start()
        assertEquals(
            checkOverTls + switchOverTls + listOf("pause $TCP_SWITCH_POLL_MS", CLEAR_NOTICE, "connect 5555 plain", "starter 5555"),
            events,
        )
        assertTrue(logs.toString(), "Switching ADB to TCP port 5555..." in logs)
        assertEquals(emptyList<List<String>>(), notified)
    }

    @Test fun aCustomPortIsWhatTheSwitchAsksFor() = runTest {
        tcpMode()
        PorterSettings.setAdbTcpPortChoice(AdbTcpPortChoice.CUSTOM)
        PorterSettings.setAdbTcpCustomPort(40123)
        start()
        assertEquals(
            checkOverTls + listOf("connect $TLS_PORT tls", "tcpip:40123 $TLS_PORT", "pause $TCP_SWITCH_POLL_MS", CLEAR_NOTICE,
                "connect 40123 plain", "starter 40123"),
            events,
        )
        assertTrue(logs.toString(), "Switching ADB to TCP port 40123..." in logs)
    }

    @Test fun aRandomPortComesFromTheRandomRange() = runTest {
        tcpMode()
        PorterSettings.setAdbTcpPortChoice(AdbTcpPortChoice.RANDOM)
        start()
        assertTrue("$requestedPort", requestedPort in ADB_TCP_RANDOM_PORT_RANGE)
        assertEquals(listOf("connect $requestedPort plain", "starter $requestedPort"), events.takeLast(2))
        assertTrue(logs.toString(), "Switching ADB to TCP port $requestedPort..." in logs)
    }

    @Test fun aTakenPortIsNotSwitchedTo() = runTest {
        tcpMode()
        PorterSettings.setAdbTcpPortChoice(AdbTcpPortChoice.CUSTOM)
        PorterSettings.setAdbTcpCustomPort(40123)
        takenPorts += 40123
        start()
        assertEquals(checkOverTls + startOverTls, events)
        assertEquals("a fixed port is checked once", listOf(40123), portChecks.toList())
        assertTrue(logs.toString(), "Not switching ADB to TCP: port 40123 unavailable" in logs)
    }

    @Test fun theDefaultPortIsSwitchedToEvenWhenSomethingListensThere() = runTest {
        tcpMode()
        takenPorts += 5555
        start()
        assertEquals(5555, requestedPort)
        assertEquals(emptyList<Int>(), portChecks.toList())
    }

    @Test fun aTakenRandomPortIsDrawnAgain() = runTest {
        tcpMode()
        val draws = ArrayDeque(listOf(20001, 20002))
        takenPorts += 20001
        start(switchPort = { draws.removeFirst() })
        assertEquals(listOf(20001, 20002), portChecks.toList())
        assertEquals(20002, requestedPort)
        assertEquals(listOf("connect 20002 plain", "starter 20002"), events.takeLast(2))
    }

    @Test fun aFreeFirstPortIsTheOnlyOneDrawn() = runTest {
        tcpMode()
        var draws = 0
        start(switchPort = { draws++; 20001 })
        assertEquals(1, draws)
        assertEquals(20001, requestedPort)
    }

    @Test fun whenEveryDrawIsTakenTheStartStaysOnWirelessDebugging() = runTest {
        tcpMode()
        val draws = ArrayDeque(listOf(20001, 20002, 20003))
        takenPorts += listOf(20001, 20002, 20003)
        start(switchPort = { draws.removeFirst() })
        assertEquals(checkOverTls + startOverTls, events)
        assertTrue(logs.toString(), "Not switching ADB to TCP: port 20001, 20002, 20003 unavailable" in logs)
    }

    @Test fun aCustomChoiceWithoutAPortSwitchesToTheDefault() = runTest {
        tcpMode()
        PorterSettings.setAdbTcpPortChoice(AdbTcpPortChoice.CUSTOM)
        start()
        assertEquals(5555, requestedPort)
    }

    @Test fun aShizukuStartedWithRootDoesNotBlockTheSwitch() = runTest {
        tcpMode()
        // A root-started server sits outside adbd's group, so the check never lists it.
        checkOutput = groupOutput("porter-group-proc:3414:1:sleep")
        start()
        assertEquals(
            checkOverTls + switchOverTls + listOf("pause $TCP_SWITCH_POLL_MS", CLEAR_NOTICE, "connect 5555 plain", "starter 5555"),
            events,
        )
    }

    @Test fun aManualStartNamesWhatTheSwitchStops() = runTest {
        tcpMode()
        checkOutput = groupOutput(*SLEEPERS)
        start()
        assertEquals(
            checkOverTls + switchOverTls + listOf("pause $TCP_SWITCH_POLL_MS", CLEAR_NOTICE, "connect 5555 plain", "starter 5555"),
            events,
        )
        assertTrue(
            logs.toString(),
            "Switching ADB to TCP port 5555 stops: sleep (pid 3414), sh (pid 3417), sleep (pid 3419)" in logs,
        )
        assertEquals(emptyList<List<String>>(), notified)
    }

    @Test fun aBackgroundStartNotifiesWhatTheSwitchStopped() = runTest {
        tcpMode()
        checkOutput = groupOutput(*SLEEPERS)
        start(log = null)
        assertEquals(
            checkOverTls + switchOverTls + listOf(
                "pause $TCP_SWITCH_POLL_MS", CLEAR_NOTICE, "notify [sleep, sh]", "connect 5555 plain", "starter 5555",
            ),
            events,
        )
        assertEquals(listOf(listOf("sleep", "sh")), notified)
    }

    @Test fun aBackgroundStartWithAnEmptyGroupNotifiesNothing() = runTest {
        tcpMode()
        start(log = null)
        assertEquals(
            checkOverTls + switchOverTls + listOf("pause $TCP_SWITCH_POLL_MS", CLEAR_NOTICE, "connect 5555 plain", "starter 5555"),
            events,
        )
        assertEquals(emptyList<List<String>>(), notified)
    }

    @Test fun aBackgroundSwitchThatCouldNotConnectNotifiesNothing() = runTest {
        tcpMode()
        checkOutput = groupOutput(*SLEEPERS)
        connectFailures[2] = ConnectException("refused")
        start(log = null)
        assertEquals(checkOverTls + listOf("connect $TLS_PORT tls") + startOverTls, events)
        assertEquals(emptyList<List<String>>(), notified)
    }

    @Test fun aBrokenReplyToTheSwitchIsExpected() = runTest {
        tcpMode()
        tcpipFailure = EOFException()
        start()
        assertEquals(
            checkOverTls + switchOverTls + listOf("pause $TCP_SWITCH_POLL_MS", CLEAR_NOTICE, "connect 5555 plain", "starter 5555"),
            events,
        )
    }

    @Test fun aSwitchThatNeverTakesStartsOverTheOriginalTlsPort() = runTest {
        tcpMode()
        switches = false
        start()
        assertEquals(checkOverTls + switchOverTls + startOverTls, events.filterNot { it.startsWith("pause") })
        assertEquals(TCP_SWITCH_WAIT_MS, pauses.sum())
        assertFalse(events.toString(), CLEAR_NOTICE in events)
    }

    @Test fun aBackgroundSwitchThatDidNotTakeNotifiesNothing() = runTest {
        tcpMode()
        checkOutput = groupOutput(*SLEEPERS)
        switches = false
        tcpipFailure = IOException("broken")
        start(log = null)
        assertEquals(
            checkOverTls + switchOverTls + startOverTls,
            events.filterNot { it.startsWith("pause") || it.startsWith("notify") },
        )
        assertEquals(TCP_SWITCH_WAIT_MS, pauses.sum())
        assertEquals("notification posted although ADB did not switch to TCP", emptyList<List<String>>(), notified)
        assertFalse(events.toString(), CLEAR_NOTICE in events)
    }

    /** The skip notice says starting still needs Wi-Fi, which a switch that took makes wrong. */
    @Test fun aSwitchThatTookClearsTheShizukuNoticeOnce() = runTest {
        tcpMode()
        checkOutput = groupOutput(*SLEEPERS)
        start(log = null)
        assertEquals(1, events.count { it == CLEAR_NOTICE })
        val cleared = events.indexOf(CLEAR_NOTICE)
        assertEquals(events.toString(), "pause $TCP_SWITCH_POLL_MS", events[cleared - 1])
        assertEquals(events.toString(), "notify [sleep, sh]", events[cleared + 1])
    }

    @Test fun aFailedSwitchConnectStartsOverTlsWithoutWaiting() = runTest {
        tcpMode()
        connectFailures[2] = ConnectException("refused")
        start()
        assertEquals(checkOverTls + listOf("connect $TLS_PORT tls") + startOverTls, events)
    }

    @Test fun aFailedTcpConnectRediscoversWirelessDebugging() = runTest {
        tcpMode()
        connectFailures[3] = ConnectException("refused")
        start()
        assertEquals(
            checkOverTls + switchOverTls + listOf(
                "pause $TCP_SWITCH_POLL_MS", CLEAR_NOTICE, "connect 5555 plain",
                "discover excluding $TLS_PORT", "connect $DISCOVERED_PORT tls", "starter $DISCOVERED_PORT",
            ),
            events,
        )
    }

    @Test fun aBackgroundSwitchThatTookNotifiesEvenIfTcpNeedsRediscovery() = runTest {
        tcpMode()
        checkOutput = groupOutput(*SLEEPERS)
        connectFailures[3] = ConnectException("refused")
        start(log = null)
        assertEquals(
            checkOverTls + switchOverTls + listOf(
                "pause $TCP_SWITCH_POLL_MS", CLEAR_NOTICE, "notify [sleep, sh]", "connect 5555 plain",
                "discover excluding $TLS_PORT", "connect $DISCOVERED_PORT tls", "starter $DISCOVERED_PORT",
            ),
            events,
        )
        assertEquals(listOf(listOf("sleep", "sh")), notified)
    }

    private suspend fun assertTcpErrorPropagates(tcpError: Exception) {
        try {
            start()
            fail("the TCP failure was swallowed")
        } catch (e: ConnectException) {
            assertSame(tcpError, e)
        }
        assertFalse(events.toString(), events.any { it.startsWith("starter") })
    }

    @Test fun noRediscoveredPortPropagatesTheTcpError() = runTest {
        tcpMode()
        val tcpError = ConnectException("refused").also { connectFailures[3] = it }
        discovered = null
        assertTcpErrorPropagates(tcpError)
    }

    @Test fun aFailedRediscoveryPropagatesTheTcpError() = runTest {
        tcpMode()
        val tcpError = ConnectException("refused").also { connectFailures[3] = it }
        discoveryFailure = IllegalStateException("no discovery")
        assertTcpErrorPropagates(tcpError)
    }

    @Test fun aFailedConnectToTheRediscoveredPortPropagatesTheTcpError() = runTest {
        tcpMode()
        val tcpError = ConnectException("refused").also { connectFailures[3] = it }
        connectFailures[4] = ConnectException("also refused")
        assertTcpErrorPropagates(tcpError)
        assertTrue("connect $DISCOVERED_PORT tls" in events)
    }

    @Test fun aCancelledStartNeverSendsTheSwitch() = runTest {
        tcpMode()
        cancelOnConnect = 2
        var thrown: Throwable? = null
        val job = launch {
            try {
                start()
            } catch (e: Throwable) {
                thrown = e
                throw e
            }
        }
        job.join()
        assertTrue(thrown.toString(), thrown is CancellationException)
        assertTrue(job.isCancelled)
        assertEquals(checkOverTls + listOf("connect $TLS_PORT tls"), events)
    }

    private companion object {
        const val TLS_PORT = 37123
        const val DISCOVERED_PORT = 41000
        const val STARTER = "shell:starter"
        const val CLEAR_NOTICE = "clear shizuku notice"

        val SLEEPERS = arrayOf(
            "porter-group-proc:3414:1:sleep",
            "porter-group-proc:3417:1:sh",
            "porter-group-proc:3419:3417:sleep",
        )

        /** [ADB_GROUP_CHECK_COMMAND] output listing [procs] besides the check's own shell and adbd. */
        fun groupOutput(vararg procs: String) = (
            listOf("porter-group:4198:555") + procs +
                listOf(
                    "porter-group-proc:4198:555:/system/bin/sh",
                    "porter-group-proc:555:1:/apex/com.android.adbd/bin/adbd",
                    "porter-group-end",
                )
            ).joinToString("\n", postfix = "\n")
    }

    @Test fun aLaunchOverWirelessDebuggingIsNotOverTcp() = runTest {
        start()
        assertEquals(listOf(false), overTcp)
    }

    @Test fun aLaunchAfterTheSwitchIsOverTcp() = runTest {
        tcpMode()
        start()
        assertEquals(listOf(true), overTcp)
    }

    /** As adbd already on TCP when the start began. */
    @Test fun aPlainLaunchIsOverTcp() = runTest {
        start(requireTls = false, port = 5555)
        assertEquals(listOf(true), overTcp)
    }

    @Test fun aLaunchWithTheSwitchSkippedIsNotOverTcp() = runTest {
        tcpMode()
        checkOutput = groupOutput("porter-group-proc:2001:1:shizuku_server")
        start()
        assertEquals(listOf(false), overTcp)
    }

    @Test fun aLaunchAfterASwitchThatNeverTookIsNotOverTcp() = runTest {
        tcpMode()
        switches = false
        start()
        assertEquals(listOf(false), overTcp)
    }

    @Test fun aLaunchOverRediscoveredWirelessDebuggingIsNotOverTcp() = runTest {
        tcpMode()
        connectFailures[3] = ConnectException("refused")
        start()
        assertEquals(listOf(false), overTcp)
    }
}

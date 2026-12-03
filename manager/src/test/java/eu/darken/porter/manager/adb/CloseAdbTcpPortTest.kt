package eu.darken.porter.manager.adb

import eu.darken.porter.manager.TestApplication
import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = TestApplication::class, sdk = [34])
class CloseAdbTcpPortTest {
    private class FakeClient(val port: Int) : Closeable {
        var used = false
        var closed = false
        override fun close() { closed = true }
    }

    private val events = mutableListOf<String>()
    private val clients = mutableListOf<FakeClient>()
    private val pauses = mutableListOf<Long>()

    private var tcpPort = PORT
    private var checkOutput = "$SHIZUKU_CHECK_MARKER:1\n"
    private var checkFailure: Exception? = null

    /** adbd restarts on `usb:`, so by default its reply breaks off. */
    private var usbFailure: Exception? = EOFException("adbd restarted")
    private var serverRunning = true
    private var serverStops = true
    private var portClears = true
    private var stopRequested = false
    private var usbSent = false

    /** Keyed by the 1-based number of the connect call. */
    private val connectFailures = mutableMapOf<Int, Exception>()
    private var cancelOnConnect: Int? = null
    private var connects = 0

    private val connect: suspend (Int) -> FakeClient = { port ->
        connects++
        events += "connect $port"
        if (connects == cancelOnConnect) currentCoroutineContext().cancel()
        connectFailures[connects]?.let { throw it }
        FakeClient(port).also { clients += it }
    }

    private val command: (FakeClient, String, (ByteArray) -> Unit) -> Unit = { client, cmd, out ->
        assertFalse("command on a closed connection", client.closed)
        assertFalse("second command on one connection", client.used)
        client.used = true
        when (cmd) {
            SHIZUKU_CHECK_COMMAND -> {
                events += "check ${client.port}"
                checkFailure?.let { throw it }
                if (checkOutput.isNotEmpty()) out(checkOutput.toByteArray())
            }
            "usb:" -> {
                events += "usb: ${client.port}"
                usbSent = true
                usbFailure?.let { throw it }
            }
            else -> fail("unexpected command $cmd")
        }
    }

    private suspend fun close() = closeAdbTcpPort(
        connect = connect,
        command = command,
        readTcpPort = { tcpPort },
        isServerRunning = { serverRunning },
        stopServer = {
            events += "stop"
            stopRequested = true
        },
        pause = { ms ->
            pauses += ms
            if (stopRequested && serverStops && serverRunning) {
                serverRunning = false
                events += "server gone"
            }
            if (usbSent && portClears && tcpPort > 0) {
                tcpPort = 0
                events += "port cleared"
            }
        },
    )

    @After fun everyConnectionIsClosed() {
        assertTrue("a connection was left open", clients.all { it.closed })
    }

    private val check = listOf("connect $PORT", "check $PORT")
    private val usb = listOf("connect $PORT", "usb: $PORT")

    @Test fun stopsPorterBeforeSwitchingBackToUsb() = runTest {
        assertEquals(AdbTcpClose.Closed(PORT), close())
        assertEquals(check + listOf("stop", "server gone") + usb + listOf("port cleared"), events)
    }

    @Test fun aStoppedServerIsNotStoppedAgain() = runTest {
        serverRunning = false
        assertEquals(AdbTcpClose.Closed(PORT), close())
        assertEquals(check + usb + listOf("port cleared"), events)
    }

    @Test fun aCleanUsbReplyAlsoCloses() = runTest {
        usbFailure = null
        assertEquals(AdbTcpClose.Closed(PORT), close())
        assertEquals(check + listOf("stop", "server gone") + usb + listOf("port cleared"), events)
    }

    @Test fun aRunningShizukuServerKeepsThePortOpen() = runTest {
        checkOutput = "1234\n$SHIZUKU_CHECK_MARKER:0\n"
        assertEquals(AdbTcpClose.Skipped(PORT, ShizukuServer.RUNNING), close())
        assertEquals(check, events)
    }

    @Test fun anUnreadableCheckKeepsThePortOpen() = runTest {
        checkOutput = ""
        assertEquals(AdbTcpClose.Skipped(PORT, ShizukuServer.UNKNOWN), close())
        assertEquals(check, events)
    }

    @Test fun aFailedCheckCommandKeepsThePortOpen() = runTest {
        checkFailure = IOException("stream closed")
        assertEquals(AdbTcpClose.Skipped(PORT, ShizukuServer.UNKNOWN), close())
        assertEquals(check, events)
    }

    @Test fun aCheckConnectFailureFailsWithoutSendingAnything() = runTest {
        connectFailures[1] = ConnectException("refused")
        assertEquals(AdbTcpClose.Failed(PORT, AdbTcpClose.Reason.CONNECT), close())
        assertEquals(listOf("connect $PORT"), events)
    }

    @Test fun aMissingKeyFailsWithoutSendingAnything() = runTest {
        connectFailures[1] = AdbKeyException(IllegalStateException("keystore"))
        assertEquals(AdbTcpClose.Failed(PORT, AdbTcpClose.Reason.KEY), close())
        assertEquals(listOf("connect $PORT"), events)
    }

    @Test fun aServerThatDoesNotStopKeepsThePortOpen() = runTest {
        serverStops = false
        assertEquals(AdbTcpClose.Failed(PORT, AdbTcpClose.Reason.PORTER_STILL_RUNNING), close())
        assertEquals(check + listOf("stop"), events)
        assertEquals(PORTER_STOP_WAIT_MS, pauses.sum())
        assertTrue(pauses.all { it == TCP_SWITCH_POLL_MS })
    }

    @Test fun aUsbConnectFailureFails() = runTest {
        connectFailures[2] = ConnectException("refused")
        assertEquals(AdbTcpClose.Failed(PORT, AdbTcpClose.Reason.CONNECT), close())
        assertEquals(check + listOf("stop", "server gone", "connect $PORT"), events)
    }

    @Test fun aPortThatNeverClearsFails() = runTest {
        serverRunning = false
        portClears = false
        assertEquals(AdbTcpClose.Failed(PORT, AdbTcpClose.Reason.STILL_ON_TCP), close())
        assertEquals(check + usb, events)
        assertEquals(TCP_SWITCH_WAIT_MS, pauses.sum())
    }

    @Test fun aCancelledCloseNeverSendsUsb() = runTest {
        cancelOnConnect = 2
        var thrown: Throwable? = null
        val job = launch {
            try {
                close()
            } catch (e: Throwable) {
                thrown = e
                throw e
            }
        }
        job.join()
        assertTrue(thrown.toString(), thrown is CancellationException)
        assertTrue(job.isCancelled)
        assertEquals(check + listOf("stop", "server gone", "connect $PORT"), events)
    }

    @Test fun aCancelledUsbReplyIsRethrown() = runTest {
        usbFailure = CancellationException("cancelled")
        try {
            close()
            fail("expected a cancellation")
        } catch (e: CancellationException) {
            assertEquals("cancelled", e.message)
        }
        assertEquals(check + listOf("stop", "server gone") + usb, events)
    }

    @Test fun nothingToCloseWithoutATcpPort() = runTest {
        tcpPort = 0
        assertEquals(AdbTcpClose.NotOpen, close())
        tcpPort = -1
        assertEquals(AdbTcpClose.NotOpen, close())
        assertEquals(emptyList<String>(), events)
    }

    private companion object {
        const val PORT = 5555
    }
}

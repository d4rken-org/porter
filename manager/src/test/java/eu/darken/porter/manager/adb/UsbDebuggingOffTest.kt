package eu.darken.porter.manager.adb

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.app.Application
import android.content.ContentResolver
import android.content.Context
import android.os.Binder
import android.os.IBinder
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.R
import eu.darken.porter.manager.TestApplication
import eu.darken.porter.manager.utils.PorterStateMachine.State
import eu.darken.porter.manager.utils.SettingsHelper
import java.util.UUID
import eu.darken.porter.manager.worker.AdbStartWorker
import androidx.work.WorkInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = TestApplication::class, sdk = [34])
class UsbDebuggingOffTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()

    /** What happened, in order: the checks, the stop and the write. */
    private val events = mutableListOf<String>()

    private val target: IBinder = Binder()
    private val other: IBinder = Binder()

    private var enabled = true
    private var uid: Int? = 2000
    private var group: AdbGroup = AdbGroup.Known(shizuku = false, others = emptyList())
    private var permitted = true
    private var writeAllowed = true
    private var startPending: Boolean? = false

    /** The stopped server stays alive for this many polls after the stop; null forever. */
    private var aliveForPolls: Int? = 2
    /** The state stays STOPPING for this many polls after the stop, independently of [aliveForPolls]. */
    private var stoppingForPolls = 2
    private var stateAfterStop = State.STOPPED
    /** The binder held once the stopped one is gone. */
    private var heldAfterStop: IBinder? = null
    private var stopped = false
    private var polls = 0

    private val recordingWrite: (ContentResolver, String, Int) -> Boolean = { cr, name, value ->
        events += "write $name=$value"
        writeAllowed && SettingsHelper.tryPutGlobalInt(cr, name, value)
    }

    private suspend fun run() = stopAndTurnOffUsbDebugging(
        application,
        target,
        enabled = { enabled },
        serverUid = { assertSame(target, it); events += "uid"; uid },
        readGroup = { assertSame(target, it); events += "group"; group },
        markStopping = { events += "stopping" },
        stop = { assertSame(target, it); events += "stop"; stopped = true },
        alive = { binder ->
            assertSame(target, binder)
            !stopped || aliveForPolls?.let { polls < it } ?: true
        },
        held = { if (!stopped || aliveForPolls?.let { polls < it } != false) target else heldAfterStop },
        state = { if (!stopped) State.STOPPING else if (polls < stoppingForPolls) State.STOPPING else stateAfterStop },
        startPending = { startPending },
        canWrite = { permitted },
        write = recordingWrite,
        pause = { polls++ },
    )

    private fun noWrite() = assertFalse(events.toString(), events.any { it.startsWith("write") })

    @Before fun setUp() {
        application.createDeviceProtectedStorageContext()
            .getSharedPreferences(PorterSettings.NAME, Context.MODE_PRIVATE).edit().clear().commit()
        PorterSettings.resetForTest()
        PorterSettings.initialize(application)
        Settings.Global.putInt(application.contentResolver, Settings.Global.ADB_ENABLED, 1)
        shadowOf(application).grantPermissions(WRITE_SECURE_SETTINGS)
    }

    private fun adbEnabled() = Settings.Global.getInt(application.contentResolver, Settings.Global.ADB_ENABLED, -1)

    @Test fun theSettingIsOffByDefault() {
        assertFalse(PorterSettings.usbDebuggingOffAtStop)
    }

    @Test fun theSwitchWriteIsStored() {
        PorterSettings.setUsbDebuggingOffAtStop(true)
        assertTrue(PorterSettings.usbDebuggingOffAtStop)
        assertTrue(PorterSettings.preferences.getBoolean(PorterSettings.Keys.KEY_USB_DEBUGGING_OFF_AT_STOP, false))
        PorterSettings.setUsbDebuggingOffAtStop(false)
        assertFalse(PorterSettings.usbDebuggingOffAtStop)
    }

    @Test fun withTheSettingOffItOnlyStops() = runTest {
        enabled = false
        assertEquals(UsbDebuggingOffOutcome.NOT_SET, run())
        assertEquals(listOf("stop"), events)
        assertEquals(1, adbEnabled())
    }

    @Test fun anAdbStartIsMarkedStoppingCheckedStoppedAndWrittenOnceTheServerIsGone() = runTest {
        assertEquals(UsbDebuggingOffOutcome.WRITTEN, run())
        assertEquals(listOf("stopping", "uid", "group", "stop", "write adb_enabled=0"), events)
        assertEquals(2, polls)
        assertEquals(0, adbEnabled())
    }

    @Test fun otherAdbProcessesDoNotBlockTheWrite() = runTest {
        group = AdbGroup.Known(shizuku = false, others = listOf(AdbProcess(3414, "sleep")))
        assertEquals(UsbDebuggingOffOutcome.WRITTEN, run())
        assertEquals(0, adbEnabled())
    }

    @Test fun aRootStartOnlyStops() = runTest {
        uid = 0
        assertEquals(UsbDebuggingOffOutcome.ROOT, run())
        assertEquals(listOf("stopping", "uid", "stop"), events)
        assertEquals(1, adbEnabled())
    }

    @Test fun anUnreadableUidOnlyStops() = runTest {
        uid = null
        assertEquals(UsbDebuggingOffOutcome.UNKNOWN, run())
        assertEquals(listOf("stopping", "uid", "stop"), events)
    }

    @Test fun anOriginalShizukuOverAdbOnlyStops() = runTest {
        group = AdbGroup.Known(shizuku = true, others = emptyList())
        assertEquals(UsbDebuggingOffOutcome.SHIZUKU, run())
        assertEquals(listOf("stopping", "uid", "group", "stop"), events)
        assertEquals(1, adbEnabled())
    }

    @Test fun anUnreadableGroupOnlyStops() = runTest {
        group = AdbGroup.Unknown
        assertEquals(UsbDebuggingOffOutcome.UNKNOWN, run())
        assertEquals(1, adbEnabled())
    }

    @Test fun aFailingCheckStillStops() = runTest {
        val outcome = stopAndTurnOffUsbDebugging(
            application, target, enabled = { true }, serverUid = { error("binder died") },
            markStopping = {}, stop = { events += "stop" }, write = recordingWrite, pause = {},
        )
        assertEquals(UsbDebuggingOffOutcome.UNKNOWN, outcome)
        assertEquals(listOf("stop"), events)
    }

    @Test fun aCancelledCheckStillStopsAndRethrows() = runTest {
        try {
            stopAndTurnOffUsbDebugging(
                application, target, enabled = { true }, serverUid = { 2000 },
                readGroup = { throw CancellationException("cancelled") },
                markStopping = {}, stop = { events += "stop" }, write = recordingWrite, pause = {},
            )
            fail("cancellation swallowed")
        } catch (e: CancellationException) {
            assertEquals("cancelled", e.message)
        }
        assertEquals(listOf("stop"), events)
    }

    @Test fun aServerThatDoesNotStopKeepsUsbDebugging() = runTest {
        aliveForPolls = null
        assertEquals(UsbDebuggingOffOutcome.FAILED, run())
        assertEquals((PORTER_STOP_WAIT_MS / 100).toInt(), polls)
        noWrite()
        assertEquals(1, adbEnabled())
    }

    @Test fun aDeadServerStillStoppingIsWaitedFor() = runTest {
        aliveForPolls = 0
        stoppingForPolls = 3
        assertEquals(UsbDebuggingOffOutcome.WRITTEN, run())
        assertEquals(3, polls)
    }

    @Test fun aLiveServerAlreadyReportedStoppedIsWaitedFor() = runTest {
        aliveForPolls = 4
        stoppingForPolls = 0
        assertEquals(UsbDebuggingOffOutcome.WRITTEN, run())
        assertEquals(4, polls)
    }

    @Test fun aServerGoneAtTheStopIsWrittenAtOnce() = runTest {
        aliveForPolls = 0
        stoppingForPolls = 0
        assertEquals(UsbDebuggingOffOutcome.WRITTEN, run())
        assertEquals(0, polls)
    }

    @Test fun anotherServerRunningOnceTheStoppedOneIsGoneKeepsUsbDebugging() = runTest {
        heldAfterStop = other
        stateAfterStop = State.RUNNING
        assertEquals(UsbDebuggingOffOutcome.RESTARTED, run())
        assertEquals(2, polls)
        noWrite()
        assertEquals(1, adbEnabled())
    }

    /** The state follows a delivered binder later, so a new server can be held while it still reads STOPPED. */
    @Test fun anotherServerHeldWhileTheStateStillReadsStoppedKeepsUsbDebugging() = runTest {
        heldAfterStop = other
        stateAfterStop = State.STOPPED
        assertEquals(UsbDebuggingOffOutcome.RESTARTED, run())
        noWrite()
    }

    @Test fun aStartThatBeganMeanwhileKeepsUsbDebugging() = runTest {
        listOf(State.STARTING, State.RUNNING, State.CRASHED).forEach { state ->
            events.clear(); stopped = false; polls = 0
            stateAfterStop = state
            assertEquals(state.name, UsbDebuggingOffOutcome.RESTARTED, run())
            noWrite()
        }
        assertEquals(1, adbEnabled())
    }

    /** An ADB start turns USB debugging on and searches for wireless debugging before it reads as STARTING. */
    @Test fun aPendingAdbStartKeepsUsbDebugging() = runTest {
        startPending = true
        assertEquals(UsbDebuggingOffOutcome.RESTARTED, run())
        noWrite()
        assertEquals(1, adbEnabled())
    }

    @Test fun aServerDeliveredWhileThePendingStartIsLookedUpKeepsUsbDebugging() = runTest {
        val outcome = stopAndTurnOffUsbDebugging(
            application, target, enabled = { true }, serverUid = { 2000 },
            readGroup = { group }, markStopping = {}, stop = {}, alive = { false },
            held = { heldAfterStop }, state = { State.STOPPED },
            startPending = { heldAfterStop = other; false },
            write = recordingWrite, pause = {},
        )
        assertEquals(UsbDebuggingOffOutcome.RESTARTED, outcome)
        noWrite()
    }

    @Test fun onlyTvsWithoutWirelessDebuggingAreLeftOut() {
        assertTrue(usbDebuggingOffSupported(television = false, tls = false))
        assertTrue(usbDebuggingOffSupported(television = false, tls = true))
        assertTrue(usbDebuggingOffSupported(television = true, tls = true))
        assertFalse(usbDebuggingOffSupported(television = true, tls = false))
    }

    @Test fun theSettingTurnedOffMeanwhileKeepsUsbDebugging() = runTest {
        val outcome = stopAndTurnOffUsbDebugging(
            application, target,
            enabled = { "stop" !in events },
            serverUid = { 2000 }, readGroup = { group },
            markStopping = {}, stop = { events += "stop" }, alive = { false }, held = { null },
            state = { State.STOPPED }, startPending = { false },
            write = recordingWrite, pause = {},
        )
        assertEquals(UsbDebuggingOffOutcome.NOT_SET, outcome)
        assertEquals(1, adbEnabled())
    }

    @Test fun withoutThePermissionNothingIsWritten() = runTest {
        permitted = false
        assertEquals(UsbDebuggingOffOutcome.FAILED, run())
        noWrite()
    }

    @Test fun aDeniedWriteFails() = runTest {
        writeAllowed = false
        assertEquals(UsbDebuggingOffOutcome.FAILED, run())
        assertEquals(1, adbEnabled())
    }

    @Test fun aThrowingWriteFails() = runTest {
        val outcome = stopAndTurnOffUsbDebugging(
            application, target, enabled = { true }, serverUid = { 2000 },
            readGroup = { group }, markStopping = {}, stop = {}, alive = { false }, held = { null },
            state = { State.STOPPED }, startPending = { false }, canWrite = { true },
            write = { _, _, _ -> throw IllegalStateException("provider gone") }, pause = {},
        )
        assertEquals(UsbDebuggingOffOutcome.FAILED, outcome)
    }

    @Test fun theGroupIsReadThroughTheStoppedServerWithAShortDeadline() = runTest {
        var seen: Triple<List<String>, Long, IBinder>? = null
        val result = readAdbGroupThroughPorter(target) { arguments, timeout, server ->
            seen = Triple(arguments.toList(), timeout, server)
            "porter-group:4198:555\nporter-group-proc:555:1:/apex/com.android.adbd/bin/adbd\nporter-group-end"
        }
        assertEquals(AdbGroup.Known(shizuku = false, others = emptyList()), result)
        val (arguments, timeout, server) = seen!!
        assertEquals(listOf("sh", "-c", "{ ${ADB_GROUP_CHECK_COMMAND.removePrefix("shell:")}; } 2>/dev/null"), arguments)
        assertEquals(GROUP_CHECK_TIMEOUT_S, timeout)
        assertSame(target, server)
    }

    @Test fun aFailedOrTimedOutGroupReadIsUnknown() = runTest {
        assertEquals(AdbGroup.Unknown, readAdbGroupThroughPorter(target) { _, _, _ -> error("Package operation timed out") })
    }

    @Test fun aCancelledGroupReadRethrows() = runTest {
        try {
            readAdbGroupThroughPorter(target) { _, _, _ -> throw CancellationException("cancelled") }
            fail("cancellation swallowed")
        } catch (e: CancellationException) {
            assertEquals("cancelled", e.message)
        }
    }

    @Test fun theButtonShowsEveryResultAndAnAutomationStopOnlyWhatLeftUsbDebuggingOn() {
        assertEquals(R.string.usb_debugging_off_done, UsbDebuggingOffOutcome.WRITTEN.message)
        assertNull(automationNotice(UsbDebuggingOffOutcome.WRITTEN))
        listOf(UsbDebuggingOffOutcome.SHIZUKU, UsbDebuggingOffOutcome.UNKNOWN, UsbDebuggingOffOutcome.FAILED)
            .forEach { assertEquals(it.name, it.message, automationNotice(it)) }
        listOf(UsbDebuggingOffOutcome.NOT_SET, UsbDebuggingOffOutcome.ROOT, UsbDebuggingOffOutcome.RESTARTED)
            .forEach { assertNull(it.name, automationNotice(it)) }
    }

    @Test fun theBootPathWaitsForTheStateToFollowTheBinder() = runTest {
        var reads = 0
        var pauses = 0
        assertTrue(awaitStopSettled(state = { if (reads++ < 3) State.STOPPING else State.STOPPED }, pause = { pauses++ }))
        assertEquals(3, pauses)

        pauses = 0
        assertFalse(awaitStopSettled(state = { State.STOPPING }, pause = { pauses++ }))
        assertEquals((PORTER_STOP_WAIT_MS / 100).toInt(), pauses)
    }

    /** The run that brought the server still reads as running while it finishes; a stop of that server must not wait for it. */
    @Test fun theRunThatBroughtTheStoppedServerIsNoStartToWaitFor() = runTest {
        val run = UUID.randomUUID()
        val originalWork = AdbStartWorker.work
        suspend fun stopWithDefaultLookup() = stopAndTurnOffUsbDebugging(
            application, target, enabled = { true }, serverUid = { 2000 }, readGroup = { group },
            markStopping = {}, stop = {}, alive = { false }, held = { null }, state = { State.STOPPED },
            write = recordingWrite, pause = {},
        )
        try {
            AdbStartWorker.work = { listOf(run to WorkInfo.State.RUNNING) }
            assertEquals(UsbDebuggingOffOutcome.RESTARTED, stopWithDefaultLookup())
            AdbStartWorker.deliveredForTest(run, target)
            assertEquals(UsbDebuggingOffOutcome.WRITTEN, stopWithDefaultLookup())

            // That request run again while the lookup ran: its new run may bring another server.
            Settings.Global.putInt(application.contentResolver, Settings.Global.ADB_ENABLED, 1)
            AdbStartWorker.work = { AdbStartWorker.resetDeliveredForTest(); listOf(run to WorkInfo.State.RUNNING) }
            AdbStartWorker.deliveredForTest(run, target)
            assertEquals(UsbDebuggingOffOutcome.RESTARTED, stopWithDefaultLookup())
        } finally {
            AdbStartWorker.work = originalWork
            AdbStartWorker.resetDeliveredForTest()
        }
    }

    @Test fun pendingStartsThatCouldNotBeLookedUpKeepUsbDebuggingAndSaySo() = runTest {
        startPending = null
        assertEquals(UsbDebuggingOffOutcome.FAILED, run())
        noWrite()
    }

    @Test fun onlyAWriteClearsAnEarlierNotice() {
        UsbDebuggingOffOutcome.entries.forEach {
            assertEquals(it.name, it == UsbDebuggingOffOutcome.WRITTEN, clearsNotice(it))
        }
    }

    /** Both entry points fall back to the plain stop unless this is true. */
    @Test fun theStopEntryPointsActOnlyWithTheSettingOn() {
        assertFalse(usbDebuggingOffActive(supported = true))
        PorterSettings.setUsbDebuggingOffAtStop(true)
        assertTrue(usbDebuggingOffActive(supported = true))
        assertFalse("a value restored onto a TV without wireless debugging", usbDebuggingOffActive(supported = false))
    }

    @Test fun aSecondStopWaitsForTheFirstAndThenFindsNothingToStop() = runTest {
        var running = true
        val release = CompletableDeferred<Unit>()
        val acted = mutableListOf<IBinder>()
        val first = async {
            UsbDebuggingOff.serialized(running = { running }, held = { target }) {
                acted += it; release.await(); running = false; UsbDebuggingOffOutcome.WRITTEN
            }
        }
        yield()
        val second = async {
            UsbDebuggingOff.serialized(running = { running }, held = { target }) {
                acted += it; UsbDebuggingOffOutcome.WRITTEN
            }
        }
        yield()
        assertEquals(listOf(target), acted)
        release.complete(Unit)
        assertEquals(UsbDebuggingOffOutcome.WRITTEN, first.await())
        assertNull(second.await())
        assertEquals(listOf(target), acted)
    }

    @Test fun aSecondStopActsOnAServerThatStartedMeanwhile() = runTest {
        var held = target
        val release = CompletableDeferred<Unit>()
        val acted = mutableListOf<IBinder>()
        val first = async {
            UsbDebuggingOff.serialized(running = { true }, held = { held }) {
                acted += it; release.await(); held = other; UsbDebuggingOffOutcome.RESTARTED
            }
        }
        yield()
        val second = async {
            UsbDebuggingOff.serialized(running = { true }, held = { held }) {
                acted += it; UsbDebuggingOffOutcome.WRITTEN
            }
        }
        yield()
        release.complete(Unit)
        first.await()
        assertEquals(UsbDebuggingOffOutcome.WRITTEN, second.await())
        assertEquals(listOf(target, other), acted)
    }
}

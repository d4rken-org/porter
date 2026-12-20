package eu.darken.porter.manager.receiver

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.TestApplication
import eu.darken.porter.manager.adb.UsbDebuggingOffOutcome
import java.util.UUID
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = TestApplication::class, sdk = [34])
class StopAfterBootStartTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val events = mutableListOf<String>()
    private val server = "boot server"

    @Before fun reset() {
        application.createDeviceProtectedStorageContext()
            .getSharedPreferences(PorterSettings.BOOT_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
        PorterSettings.resetForTest()
        PorterSettings.initialize(application)
    }

    private suspend fun stopIfDue(
        overTcp: Boolean = true,
        enabled: Boolean = true,
        ownServer: String? = server,
        requested: Boolean = false,
        held: String = server,
        stopTakes: Int = 1,
        duringStop: () -> Unit = {},
        usbOff: UsbOffSteps<String>? = null,
    ): Boolean {
        var polls = 0
        return StopAfterBootStart.stopIfDue(
            overTcp = overTcp,
            enabled = { enabled },
            server = { ownServer },
            requested = { requested },
            held = { it == held },
            claim = { events += "claim" },
            stop = {
                events += "stop $it"
                duringStop()
            },
            // Polled after the stop: runs on for [stopTakes] polls.
            alive = { polls++ < stopTakes },
            stopped = { events += "recorded" },
            start = { events += "start" },
            usbOff = usbOff,
            pause = { events += "pause $it" },
        )
    }

    private fun usbOff(
        before: UsbDebuggingOffOutcome? = null,
        duringTurnOff: () -> Unit = {},
    ) = UsbOffSteps<String>(
        checkBeforeStop = { events += "check $it"; before },
        turnOffAfterStop = { duringTurnOff(); events += "turn off $it"; UsbDebuggingOffOutcome.WRITTEN },
        report = { events += "report $it" },
    )

    @Test fun aBootStartOverTcpStopsItsOwnServerAndIsRecorded() = runTest {
        assertTrue(stopIfDue())
        assertEquals(listOf("claim", "stop boot server", "pause 250", "recorded"), events)
    }

    /** As a switch skipped for a running Shizuku, or one that failed. */
    @Test fun aStartOverWirelessDebuggingKeepsRunning() = runTest {
        assertFalse(stopIfDue(overTcp = false))
        assertTrue(events.isEmpty())
    }

    @Test fun withTheSettingOffItKeepsRunning() = runTest {
        assertFalse(stopIfDue(enabled = false))
        assertTrue(events.isEmpty())
    }

    /** As a server started another way, or an automation start later in the boot. */
    @Test fun aStartThatDidNotEndTheBootStartKeepsRunning() = runTest {
        assertFalse(stopIfDue(ownServer = null))
        assertTrue(events.isEmpty())
    }

    @Test fun aServerAnAutomationStartAskedForKeepsRunning() = runTest {
        assertFalse(stopIfDue(requested = true))
        assertTrue(events.isEmpty())
    }

    @Test fun aServerThatReplacedTheBootStartsOwnKeepsRunning() = runTest {
        assertFalse(stopIfDue(held = "another server"))
        assertTrue(events.isEmpty())
    }

    @Test fun aServerThatOutlivesTheWaitIsNotRecordedAsStopped() = runTest {
        assertFalse(stopIfDue(stopTakes = Int.MAX_VALUE))
        assertEquals(listOf("claim", "stop boot server"), events.take(2))
        assertEquals(40, events.count { it.startsWith("pause") })
        assertFalse(events.contains("recorded"))
    }

    /** It would otherwise find the dying server running and leave it to the stop. */
    @Test fun anAutomationStartDuringTheStopStartsPorterOnceItIsGone() = runTest {
        var waited: Boolean? = null
        assertTrue(stopIfDue(duringStop = { waited = StopAfterBootStart.automationStart(application) }))

        assertEquals(true, waited)
        assertEquals(listOf("recorded", "start"), events.takeLast(2))
        assertEquals(1, events.count { it == "start" })
    }

    @Test fun anAutomationStopAfterAStartDuringTheStopWins() = runTest {
        assertTrue(stopIfDue(duringStop = {
            StopAfterBootStart.automationStart(application)
            StopAfterBootStart.automationStop()
        }))

        assertFalse(events.contains("start"))
    }

    @Test fun anAutomationStartOutsideAStopStartsOnItsOwn() = runTest {
        stopIfDue()

        assertFalse(StopAfterBootStart.automationStart(application))
        assertFalse(events.contains("start"))
    }

    @Test fun theWorkThatStoppedPorterIsKnown() {
        val work = UUID.randomUUID()
        PorterSettings.bootPreferences.edit().putString(PorterSettings.Keys.KEY_STOP_AFTER_BOOT_WORK, work.toString()).commit()

        assertTrue(StopAfterBootStart.stoppedBy(work))
        assertFalse(StopAfterBootStart.stoppedBy(UUID.randomUUID()))
    }

    @Test fun withUsbDebuggingOffItChecksWhileRunningAndTurnsItOffOnceGone() = runTest {
        assertTrue(stopIfDue(usbOff = usbOff()))
        assertEquals(listOf("check boot server", "claim", "stop boot server", "pause 250", "recorded",
            "turn off boot server", "report WRITTEN"), events)
    }

    @Test fun aSkipFoundWhileRunningIsReportedAndNothingIsTurnedOff() = runTest {
        assertTrue(stopIfDue(usbOff = usbOff(before = UsbDebuggingOffOutcome.SHIZUKU)))
        assertEquals("report SHIZUKU", events.last())
        assertFalse(events.any { it.startsWith("turn off") })
    }

    @Test fun anAutomationStartDuringTheStopKeepsUsbDebuggingOnAndStartsAgain() = runTest {
        assertTrue(stopIfDue(usbOff = usbOff(), duringStop = { StopAfterBootStart.automationStart(application) }))
        assertFalse(events.any { it.startsWith("turn off") })
        assertEquals("start", events.last())
    }

    /** The stop is still under way while USB debugging goes off, so the start waits and turns it on again. */
    @Test fun anAutomationStartWhileUsbDebuggingGoesOffRunsAfterIt() = runTest {
        var waited: Boolean? = null
        assertTrue(stopIfDue(usbOff = usbOff(duringTurnOff = { waited = StopAfterBootStart.automationStart(application) })))
        assertEquals(true, waited)
        assertEquals(listOf("turn off boot server", "report WRITTEN", "start"), events.takeLast(3))
    }

    @Test fun anAutomationStopAfterThatStartCancelsIt() = runTest {
        assertTrue(stopIfDue(usbOff = usbOff(duringTurnOff = {
            StopAfterBootStart.automationStart(application)
            StopAfterBootStart.automationStop()
        })))
        assertFalse(events.contains("start"))
    }

    /** A user stop that came first turned USB debugging off itself, or decided not to. */
    @Test fun aServerAUserStopEndedFirstIsLeftToThatStop() = runTest {
        assertFalse(stopIfDue(held = "nothing", stopTakes = 0, usbOff = usbOff()))
        assertTrue(events.isEmpty())
    }

    @Test fun aLiveReplacementKeepsRunningWithUsbDebuggingOn() = runTest {
        assertFalse(stopIfDue(held = "another server", stopTakes = 1, usbOff = usbOff()))
        assertTrue(events.isEmpty())
    }

    @Test fun aServerThatOutlivesTheStopKeepsUsbDebuggingOnAndSaysSo() = runTest {
        assertFalse(stopIfDue(stopTakes = Int.MAX_VALUE, usbOff = usbOff()))
        assertFalse(events.any { it.startsWith("turn off") })
        assertEquals("report FAILED", events.last())
    }
}

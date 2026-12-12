package eu.darken.porter.manager.receiver

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.TestApplication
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
            pause = { events += "pause $it" },
        )
    }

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
}

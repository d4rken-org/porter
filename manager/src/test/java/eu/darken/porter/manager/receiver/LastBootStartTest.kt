package eu.darken.porter.manager.receiver

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.TestApplication
import eu.darken.porter.manager.receiver.LastBootStart.Outcome
import eu.darken.porter.manager.receiver.LastBootStart.Record
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = TestApplication::class, sdk = [34])
class LastBootStartTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()

    @Before fun reset() {
        application.createDeviceProtectedStorageContext()
            .getSharedPreferences(PorterSettings.BOOT_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
        PorterSettings.resetForTest()
        PorterSettings.initialize(application)
        LastBootStart.resetLaunchForTest()
    }

    @Test fun nothingIsShownBeforeTheFirstBootStart() {
        assertNull(LastBootStart.shown(boot = 7, elapsed = 60_000))
    }

    @Test fun aBootStartShowsAsTryingUntilItsOutcome() {
        LastBootStart.begin(boot = 7, elapsed = 20_000, now = 1_000)
        assertEquals(Record(Outcome.TRYING, 1_000, 20_000, 7), LastBootStart.shown(boot = 7, elapsed = 25_000))
    }

    @Test fun theServerArrivingEndsIt() {
        LastBootStart.begin(boot = 7, elapsed = 20_000, now = 1_000)
        val ended = LastBootStart.resolve(Outcome.STARTED, boot = 7, elapsed = 34_000, now = 15_000)

        assertEquals(Record(Outcome.STARTED, 15_000, 34_000, 7), ended)
        assertEquals(ended, LastBootStart.shown(boot = 7, elapsed = 90_000))
    }

    /** As a watchdog start later in the same boot, which reports through the same paths. */
    @Test fun theFirstOutcomeStays() {
        LastBootStart.begin(boot = 7, elapsed = 20_000, now = 1_000)
        LastBootStart.resolve(Outcome.STARTED, boot = 7, elapsed = 34_000, now = 15_000)

        assertNull(LastBootStart.resolve(Outcome.PAIRING_REQUIRED, boot = 7, elapsed = 900_000, now = 880_000))
        assertEquals(Outcome.STARTED, LastBootStart.shown(boot = 7, elapsed = 900_000)?.outcome)
    }

    @Test fun anOutcomeWithoutABootStartRecordsNothing() {
        assertNull(LastBootStart.resolve(Outcome.CANCELLED, boot = 7, elapsed = 60_000, now = 1_000))
        assertNull(LastBootStart.shown(boot = 7, elapsed = 60_000))
    }

    @Test fun anOutcomeInALaterBootLeavesTheEarlierStartAlone() {
        LastBootStart.begin(boot = 7, elapsed = 20_000, now = 1_000)
        assertNull(LastBootStart.resolve(Outcome.STARTED, boot = 8, elapsed = 30_000, now = 99_000))
    }

    /** As after a restart with start on boot turned off meanwhile. */
    @Test fun aStartStillTryingWhenTheDeviceRestartedShowsAsInterrupted() {
        LastBootStart.begin(boot = 7, elapsed = 20_000, now = 1_000)
        assertEquals(Record(Outcome.INTERRUPTED, 1_000, 20_000, 7), LastBootStart.shown(boot = 8, elapsed = 600_000))
    }

    @Test fun withoutABootCountAnUptimeThatWentBackIsAnotherBoot() {
        LastBootStart.begin(boot = null, elapsed = 20_000, now = 1_000)

        assertEquals(Outcome.TRYING, LastBootStart.shown(boot = null, elapsed = 25_000)?.outcome)
        assertEquals(Outcome.INTERRUPTED, LastBootStart.shown(boot = null, elapsed = 10_000)?.outcome)
        assertNull(LastBootStart.resolve(Outcome.STARTED, boot = null, elapsed = 10_000, now = 99_000))
        assertEquals(Outcome.STARTED, LastBootStart.resolve(Outcome.STARTED, boot = null, elapsed = 30_000, now = 11_000)?.outcome)
    }

    @Test fun theNextBootStartReplacesTheLastOutcome() {
        LastBootStart.begin(boot = 7, elapsed = 20_000, now = 1_000)
        LastBootStart.resolve(Outcome.ROOT_UNAVAILABLE, boot = 7, elapsed = 21_000, now = 2_000)
        LastBootStart.begin(boot = 8, elapsed = 19_000, now = 50_000)

        assertEquals(Record(Outcome.TRYING, 50_000, 19_000, 8), LastBootStart.shown(boot = 8, elapsed = 20_000))
    }

    /** A boot start's outcome usually lands in a process that a later visit to the page does not share. */
    @Test fun theRecordSurvivesANewProcess() {
        LastBootStart.begin(boot = 7, elapsed = 20_000, now = 1_000)
        LastBootStart.resolve(Outcome.STARTED, boot = 7, elapsed = 34_000, now = 15_000)
        PorterSettings.resetForTest()
        PorterSettings.initialize(application)

        assertEquals(Record(Outcome.STARTED, 15_000, 34_000, 7), LastBootStart.shown(boot = 7, elapsed = 90_000))
    }

    /** A launch the process remembers from before the boot start, as from a watchdog start, is not its own. */
    @Test fun aBootStartBeginsWithoutALaunch() {
        LastBootStart.launched()
        LastBootStart.begin(boot = 7, elapsed = 20_000, now = 1_000)
        assertFalse(LastBootStart.launching)
    }

    /** As a replaced worker failing after its successor sent the command. */
    @Test fun anEarlierLaunchFailingLeavesTheLaterOneMarked() {
        val earlier = LastBootStart.launched()
        val later = LastBootStart.launched()

        LastBootStart.launchFailed(earlier)
        assertTrue(LastBootStart.launching)

        LastBootStart.launchFailed(later)
        assertFalse(LastBootStart.launching)
    }

    @Test fun aFinishedStartFromAnEarlierBootStaysAsItEnded() {
        LastBootStart.begin(boot = 7, elapsed = 20_000, now = 1_000)
        LastBootStart.resolve(Outcome.ROOT_UNAVAILABLE, boot = 7, elapsed = 21_000, now = 2_000)

        assertEquals(Outcome.ROOT_UNAVAILABLE, LastBootStart.shown(boot = 8, elapsed = 5_000)?.outcome)
    }

    @Test fun storedCodesAreDistinct() {
        assertEquals(Outcome.entries.size, Outcome.entries.map { it.code }.toSet().size)
    }

    @Test fun onlyAServerFromElsewhereFollowsAStop() {
        LastBootStart.begin(boot = 7, elapsed = 20_000, now = 1_000)
        LastBootStart.resolve(Outcome.STOPPED, boot = 7, elapsed = 30_000, now = 11_000)

        assertNull(LastBootStart.resolve(Outcome.CANCELLED, boot = 7, elapsed = 31_000, now = 12_000))
        assertEquals(Outcome.STARTED_ELSEWHERE, LastBootStart.resolve(Outcome.STARTED_ELSEWHERE, boot = 7, elapsed = 40_000, now = 21_000)?.outcome)
    }

    /** A server hours later is not the start from the app that stopped this one. */
    @Test fun aServerLongAfterAStopLeavesIt() {
        LastBootStart.begin(boot = 7, elapsed = 20_000, now = 1_000)
        LastBootStart.resolve(Outcome.STOPPED, boot = 7, elapsed = 30_000, now = 11_000)

        assertNull(LastBootStart.resolve(Outcome.STARTED_ELSEWHERE, boot = 7, elapsed = 30_000 + 3_600_000, now = 3_611_000))
        assertEquals(Outcome.STOPPED, LastBootStart.shown(boot = 7, elapsed = 30_000 + 3_600_000)?.outcome)
    }
}

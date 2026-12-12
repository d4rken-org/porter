package eu.darken.porter.manager.receiver

import android.app.Application
import android.content.Context
import android.os.Binder
import android.os.IBinder
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.PorterSettings.LaunchMethod
import eu.darken.porter.manager.ServerBinder
import eu.darken.porter.manager.TestApplication
import eu.darken.porter.manager.receiver.LastBootStart.Outcome
import eu.darken.porter.manager.utils.PorterStateMachine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.After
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
class BootCompleteReceiverTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val originalHasRoot = PorterReceiverStarter.hasRoot
    private val originalRunRootStarter = PorterReceiverStarter.runRootStarter
    private val noServer = MutableStateFlow<IBinder?>(null)

    @Before fun reset() {
        ServerBinder.binder.value?.let { ServerBinder.drop(it) }
        application.createDeviceProtectedStorageContext()
            .getSharedPreferences(PorterSettings.BOOT_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
        PorterSettings.resetForTest()
        PorterSettings.initialize(application)
        PorterStateMachine.instance.set(PorterStateMachine.State.STOPPED)
        LastBootStart.resetLaunchForTest()
        Settings.Global.putInt(application.contentResolver, Settings.Global.BOOT_COUNT, 7)
    }

    @After fun restore() {
        PorterReceiverStarter.hasRoot = originalHasRoot
        PorterReceiverStarter.runRootStarter = originalRunRootStarter
    }

    private fun root(available: Boolean = true, starts: Boolean = true) {
        PorterSettings.lastLaunchMode = LaunchMethod.ROOT
        PorterReceiverStarter.hasRoot = { available }
        PorterReceiverStarter.runRootStarter = { starts }
    }

    private fun shown() = LastBootStart.shown(application)?.outcome

    @Test fun aStartThatEndsAtOnceRecordsItsOutcome() = runTest {
        PorterSettings.lastLaunchMode = LaunchMethod.UNKNOWN

        BootCompleteReceiver.startAfterBoot(application, 0, noServer, now = { 1_000 })

        assertEquals(Outcome.UNSUPPORTED, shown())
    }

    @Test fun withoutRootTheStartFailsAndMarksNoLaunch() = runTest {
        root(available = false)

        BootCompleteReceiver.startAfterBoot(application, 0, noServer, now = { 1_000 })

        assertEquals(Outcome.ROOT_UNAVAILABLE, shown())
        assertFalse(LastBootStart.launching)
    }

    @Test fun aFailedRootCommandFailsTheStart() = runTest {
        root(starts = false)

        BootCompleteReceiver.startAfterBoot(application, 0, noServer, now = { 1_000 })

        assertEquals(Outcome.ROOT_FAILED, shown())
        assertFalse(LastBootStart.launching)
        assertEquals(PorterStateMachine.State.STOPPED, PorterStateMachine.instance.get())
    }

    /** As a server started from a computer while su is asked for root. */
    @Test fun noLaunchIsMarkedBeforeTheRootCommand() = runTest {
        root()
        var markedAtCheck = true
        PorterReceiverStarter.hasRoot = { markedAtCheck = LastBootStart.launching; true }

        BootCompleteReceiver.startAfterBoot(application, 0, noServer, now = { 1_000 })

        assertFalse(markedAtCheck)
    }

    @Test fun aRootStarterThatThrowsFailsTheStart() = runTest {
        root()
        PorterReceiverStarter.runRootStarter = { throw IllegalStateException("shell died") }

        BootCompleteReceiver.startAfterBoot(application, 0, noServer, now = { 1_000 })

        assertEquals(Outcome.ROOT_FAILED, shown())
    }

    @Test fun aRootShellThatThrowsCountsAsNoRoot() = runTest {
        root()
        PorterReceiverStarter.hasRoot = { throw IllegalStateException("no shell") }

        BootCompleteReceiver.startAfterBoot(application, 0, noServer, now = { 1_000 })

        assertEquals(Outcome.ROOT_UNAVAILABLE, shown())
    }

    @Test fun aRootStartWhoseServerArrivesEndsAsStarted() = runTest {
        root()

        BootCompleteReceiver.startAfterBoot(application, 0, MutableStateFlow(Binder()), now = { 1_000 })

        assertEquals(Outcome.STARTED, shown())
    }

    @Test fun aRootStartWhoseServerNeverArrivesFails() = runTest {
        root()

        BootCompleteReceiver.startAfterBoot(application, 0, noServer, now = { 1_000 })

        assertEquals(Outcome.ROOT_FAILED, shown())
        assertFalse(LastBootStart.launching)
        assertEquals(PorterStateMachine.State.STOPPED, PorterStateMachine.instance.get())
    }

    /** As after a long wait for su: the server can still report itself. */
    @Test fun pastTheDeadlineTheStartIsLeftToTheServer() = runTest {
        root()

        BootCompleteReceiver.startAfterBoot(application, 0, noServer, now = { 45_000 })

        assertEquals(Outcome.TRYING, shown())
        assertTrue(LastBootStart.launching)
    }

    /** A few seconds would fail a server that is merely slow. */
    @Test fun tooLittleTimeLeftIsNoFailure() = runTest {
        root()

        BootCompleteReceiver.startAfterBoot(application, 0, noServer, now = { 35_000 })

        assertEquals(Outcome.TRYING, shown())
    }
}

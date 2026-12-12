package eu.darken.porter.manager.receiver

import android.app.Application
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.TestApplication
import eu.darken.porter.manager.receiver.LastBootStart.Outcome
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
class NotifCancelReceiverTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()

    @Before fun reset() {
        application.createDeviceProtectedStorageContext()
            .getSharedPreferences(PorterSettings.BOOT_NAME, Context.MODE_PRIVATE)
            .edit().clear().commit()
        PorterSettings.resetForTest()
        PorterSettings.initialize(application)
        LastBootStart.resetLaunchForTest()
        Settings.Global.putInt(application.contentResolver, Settings.Global.BOOT_COUNT, 7)
        LastBootStart.begin(application)
    }

    /** The app sends the same broadcast before its own start; that server ends the boot start. */
    @Test fun onlyTheNotificationsActionIsACancel() {
        val notification = PorterReceiverStarter.buildNotification(application).actions
            .single { it.title == application.getString(android.R.string.cancel) }.actionIntent
        assertTrue(org.robolectric.Shadows.shadowOf(notification).savedIntent.let(NotifCancelReceiver::fromNotification))
        assertFalse(NotifCancelReceiver.fromNotification(Intent(application, NotifCancelReceiver::class.java)))
    }

    @Test fun aCancelEndsTheBootStart() {
        NotifCancelReceiver.recordCancel(application)
        assertEquals(Outcome.CANCELLED, LastBootStart.shown(application)?.outcome)
    }

    @Test fun aCancelAfterTheLaunchLeavesItToTheServer() {
        LastBootStart.launched()
        NotifCancelReceiver.recordCancel(application)
        assertEquals(Outcome.TRYING, LastBootStart.shown(application)?.outcome)
    }

    @Test fun aStopFromTheAppEndsTheBootStart() {
        NotifCancelReceiver.recordStop(application)
        assertEquals(Outcome.STOPPED, LastBootStart.shown(application)?.outcome)
    }

    /** As a start from the app, which ends the boot start first. */
    @Test fun aServerAfterAStopFromTheAppWasStartedElsewhere() {
        LastBootStart.launched()
        NotifCancelReceiver.recordStop(application)

        LastBootStart.serverArrived(application)

        assertEquals(Outcome.STARTED_ELSEWHERE, LastBootStart.shown(application)?.outcome)
    }
}

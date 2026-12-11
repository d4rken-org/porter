package eu.darken.porter.manager.settings

import android.app.Application
import android.content.Context
import android.os.PowerManager
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.TestApplication
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The battery step of the start-on-boot toggle. Notifications are allowed throughout so the later step never answers for this one. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = TestApplication::class, sdk = [34])
class SettingsBatteryGuardTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        application.createDeviceProtectedStorageContext()
            .getSharedPreferences(PorterSettings.NAME, Context.MODE_PRIVATE).edit().clear().commit()
        PorterSettings.resetForTest()
        PorterSettings.initialize(application)
        battery(ignoring = false)
    }

    @After fun tearDown() = Dispatchers.resetMain()

    private fun battery(ignoring: Boolean) {
        val power = application.getSystemService(Context.POWER_SERVICE) as PowerManager
        shadowOf(power).setIgnoringBatteryOptimizations(application.packageName, ignoring)
    }

    private fun settle() = dispatcher.scheduler.advanceUntilIdle()

    private fun model() = SettingsViewModel(
        application,
        SavedStateHandle(),
        alertProbe = { _, _ -> true },
        isTelevision = { false },
        io = dispatcher,
        rootProbe = { false },
    )

    private fun startOnBoot() = PorterSettings.isStartOnBoot(application)

    @Test fun batteryOptimizationStopsTheToggleAndAsks() {
        val model = model()
        model.toggle(PorterSettings.Keys.KEY_START_ON_BOOT, true)
        settle()
        assertEquals("battery", model.dialog.value)
        assertEquals(PorterSettings.Keys.KEY_START_ON_BOOT, model.pendingSetting.value)
        assertFalse(startOnBoot())
    }

    @Test fun cancellingTheBatteryQuestionDropsTheToggle() {
        val model = model()
        model.toggle(PorterSettings.Keys.KEY_START_ON_BOOT, true)
        model.cancelToggle()
        settle()
        assertNull(model.dialog.value)
        assertNull(model.pendingSetting.value)
        assertFalse(startOnBoot())
    }

    @Test fun returningWithTheExemptionTakesTheSetting() {
        val model = model()
        model.toggle(PorterSettings.Keys.KEY_START_ON_BOOT, true)
        battery(ignoring = true)
        model.batteryResult()
        settle()
        assertTrue(startOnBoot())
        assertNull(model.pendingSetting.value)
    }

    @Test fun returningWithoutTheExemptionDropsTheToggle() {
        val model = model()
        model.toggle(PorterSettings.Keys.KEY_START_ON_BOOT, true)
        model.batteryResult()
        settle()
        assertFalse(startOnBoot())
        assertNull(model.pendingSetting.value)
    }

    @Test fun aBatteryResultWithNoToggleWaitingChangesNothing() {
        val model = model()
        battery(ignoring = true)
        model.batteryResult()
        settle()
        assertFalse(startOnBoot())
        assertNull(model.pendingSetting.value)
        assertNull(model.dialog.value)
    }
}

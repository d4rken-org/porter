package eu.darken.porter.manager

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import eu.darken.porter.manager.adb.AdbTcpPortChoice
import eu.darken.porter.manager.updater.UpdateChannel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(application = TestApplication::class, sdk = [34])
class PorterSettingsTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()

    private fun store(name: String): SharedPreferences = application.createDeviceProtectedStorageContext()
        .getSharedPreferences(name, Context.MODE_PRIVATE)

    @Before fun resetSettings() {
        store(PorterSettings.NAME).edit().clear().commit()
        store(PorterSettings.SECRETS_NAME).edit().clear().commit()
        store(PorterSettings.UPDATER_NAME).edit().clear().commit()
        PorterSettings.resetForTest()
    }

    private fun preferencesDir(): File = File(application.createDeviceProtectedStorageContext().dataDir, "shared_prefs")

    @After fun restoreWritablePreferences() {
        preferencesDir().setWritable(true)
    }

    @Test fun initializingStampsTheSchemaVersion() {
        PorterSettings.initialize(application)
        assertEquals(PorterSettings.SCHEMA_VERSION, store(PorterSettings.NAME).getInt(PorterSettings.Keys.KEY_SCHEMA_VERSION, 0))
    }

    /** The backup rules include settings.xml and exclude secrets.xml, so the token must stay in the latter. */
    @Test fun theAuthTokenLivesOutsideTheBackedUpSettings() {
        PorterSettings.initialize(application)
        val token = PorterSettings.authToken
        assertTrue(token.isNotEmpty())
        assertEquals(token, store(PorterSettings.SECRETS_NAME).getString(PorterSettings.Keys.KEY_AUTH_TOKEN, null))
        assertFalse(store(PorterSettings.NAME).contains(PorterSettings.Keys.KEY_AUTH_TOKEN))
        assertEquals(token, PorterSettings.authToken)
    }

    @Test fun onboardingStartsIncomplete() {
        PorterSettings.initialize(application)
        assertFalse(PorterSettings.onboardingCompleted)
    }

    @Test fun completingOnboardingIsStored() {
        PorterSettings.initialize(application)
        assertTrue(PorterSettings.markOnboardingCompleted())
        assertTrue(PorterSettings.onboardingCompleted)
        assertTrue(store(PorterSettings.NAME).getBoolean(PorterSettings.Keys.KEY_ONBOARDING_COMPLETED, false))
    }

    /** A write that never reaches disk must not leave onboarding completed for the rest of the process. */
    @Test fun aFailedCommitLeavesOnboardingIncomplete() {
        PorterSettings.initialize(application)
        // Waits for the schema stamp initialize applied, so only the completion write can fail.
        assertTrue(PorterSettings.preferences.edit().putInt(PorterSettings.Keys.KEY_SCHEMA_VERSION, PorterSettings.SCHEMA_VERSION).commit())
        val dir = preferencesDir()
        assertTrue(File(dir, "${PorterSettings.NAME}.xml").isFile)
        assertTrue(dir.setWritable(false))

        assertFalse("the completion write reached disk", PorterSettings.markOnboardingCompleted())
        assertFalse("completion is set in memory after a failed write", PorterSettings.onboardingCompleted)
    }

    /** Unset is kept apart from either choice, because the defaults are worked out at runtime. */
    @Test fun updateChoicesStayUnsetUntilMade() {
        PorterSettings.initialize(application)
        assertNull(PorterSettings.updateCheck)
        assertNull(PorterSettings.updateChannel)

        PorterSettings.updateCheck = false
        PorterSettings.updateChannel = UpdateChannel.BETA
        assertEquals(false, PorterSettings.updateCheck)
        assertEquals(UpdateChannel.BETA, PorterSettings.updateChannel)
        assertEquals(false, store(PorterSettings.NAME).getBoolean(PorterSettings.Keys.KEY_UPDATE_CHECK, true))
        assertEquals("beta", store(PorterSettings.NAME).getString(PorterSettings.Keys.KEY_UPDATE_CHANNEL, null))

        PorterSettings.updateChannel = UpdateChannel.PRODUCTION
        assertEquals("production", store(PorterSettings.NAME).getString(PorterSettings.Keys.KEY_UPDATE_CHANNEL, null))

        PorterSettings.updateCheck = null
        PorterSettings.updateChannel = null
        assertFalse(store(PorterSettings.NAME).contains(PorterSettings.Keys.KEY_UPDATE_CHECK))
        assertFalse(store(PorterSettings.NAME).contains(PorterSettings.Keys.KEY_UPDATE_CHANNEL))
    }

    @Test fun adbTcpModeIsOffUntilEnabled() {
        PorterSettings.initialize(application)
        assertFalse(PorterSettings.adbTcpMode)

        PorterSettings.setAdbTcpMode(true)
        assertTrue(PorterSettings.adbTcpMode)
        assertTrue(store(PorterSettings.NAME).getBoolean(PorterSettings.Keys.KEY_ADB_TCP_MODE, false))

        PorterSettings.setAdbTcpMode(false)
        assertFalse(PorterSettings.adbTcpMode)
        assertFalse(store(PorterSettings.NAME).getBoolean(PorterSettings.Keys.KEY_ADB_TCP_MODE, true))
    }

    @Test fun adbTcpPortChoiceIsTheDefaultUntilChosen() {
        PorterSettings.initialize(application)
        assertEquals(AdbTcpPortChoice.DEFAULT, PorterSettings.adbTcpPortChoice)
        assertNull(PorterSettings.adbTcpCustomPort)

        PorterSettings.setAdbTcpPortChoice(AdbTcpPortChoice.RANDOM)
        assertEquals("random", store(PorterSettings.NAME).getString(PorterSettings.Keys.KEY_ADB_TCP_PORT_CHOICE, null))
        assertEquals(AdbTcpPortChoice.RANDOM, PorterSettings.adbTcpPortChoice)

        PorterSettings.setAdbTcpCustomPort(40123)
        assertEquals(40123, PorterSettings.adbTcpCustomPort)
    }

    @Test fun aStoredCustomPortAdbdCannotUseIsIgnored() {
        PorterSettings.initialize(application)
        store(PorterSettings.NAME).edit().putInt(PorterSettings.Keys.KEY_ADB_TCP_CUSTOM_PORT, 80).commit()
        assertNull(PorterSettings.adbTcpCustomPort)
    }

    @Test fun updaterStateLivesOutsideTheBackedUpSettings() {
        PorterSettings.initialize(application)
        PorterSettings.updaterPreferences.edit().putLong("last_check", 1L).commit()
        assertTrue(store(PorterSettings.UPDATER_NAME).contains("last_check"))
        assertFalse(store(PorterSettings.NAME).contains("last_check"))
    }
}

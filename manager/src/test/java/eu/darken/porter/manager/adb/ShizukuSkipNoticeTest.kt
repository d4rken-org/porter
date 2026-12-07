package eu.darken.porter.manager.adb

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.TestApplication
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
class ShizukuSkipNoticeTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()

    private fun store(name: String): SharedPreferences = application.createDeviceProtectedStorageContext()
        .getSharedPreferences(name, Context.MODE_PRIVATE)

    @Before fun reset() {
        store(PorterSettings.NAME).edit().clear().commit()
        store(PorterSettings.BOOT_NAME).edit().clear().commit()
        PorterSettings.resetForTest()
        PorterSettings.initialize(application)
    }

    @Test fun theFirstClaimOfABootSucceeds() {
        assertTrue(PorterSettings.claimShizukuNoticeBoot(7))
    }

    @Test fun aBootIsClaimedOnlyOnce() {
        PorterSettings.claimShizukuNoticeBoot(7)
        assertFalse(PorterSettings.claimShizukuNoticeBoot(7))
    }

    @Test fun theNextBootIsClaimedAgain() {
        PorterSettings.claimShizukuNoticeBoot(7)
        assertTrue(PorterSettings.claimShizukuNoticeBoot(8))
    }

    /** A restored boot count could match a boot on the new device and hide its first notice. */
    @Test fun theClaimLivesInTheBootFileNotTheSettings() {
        PorterSettings.claimShizukuNoticeBoot(7)
        assertEquals(7, store(PorterSettings.BOOT_NAME).getInt(PorterSettings.Keys.KEY_SHIZUKU_NOTICE_BOOT, -1))
        assertFalse(store(PorterSettings.NAME).contains(PorterSettings.Keys.KEY_SHIZUKU_NOTICE_BOOT))
    }
}

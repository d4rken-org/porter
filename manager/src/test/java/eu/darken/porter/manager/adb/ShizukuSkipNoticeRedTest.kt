package eu.darken.porter.manager.adb

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.TestApplication
import java.io.Closeable
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
class ShizukuSkipNoticeRedTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val nm = application.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @Before fun setUp() {
        val storage = application.createDeviceProtectedStorageContext()
        storage.getSharedPreferences(PorterSettings.NAME, Context.MODE_PRIVATE).edit().clear().commit()
        storage.getSharedPreferences("boot", Context.MODE_PRIVATE).edit().clear().commit()
        PorterSettings.resetForTest()
        PorterSettings.initialize(application)
        shadowOf(nm).setNotificationsEnabled(true)
    }

    private fun bootCount(count: Int) {
        Settings.Global.putInt(application.contentResolver, Settings.Global.BOOT_COUNT, count)
    }

    private fun Notification.isSkipNotice() =
        extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() == SKIP_TITLE

    /** Every notification the shadow recorded, including ones posted while notifications were disabled. */
    private fun recordedSkipNotices() = shadowOf(nm).allNotifications.filter { it.isSkipNotice() }

    private fun activeSkipNotices() = nm.activeNotifications.filter { it.notification.isSkipNotice() }

    @Test fun aBlockedNoticeDoesNotUseUpTheBoot() {
        bootCount(5)
        shadowOf(nm).setNotificationsEnabled(false)
        showAdbTcpModeShizukuSkipNotification(application)

        shadowOf(nm).setNotificationsEnabled(true)
        // The shadow records a notify() even while disabled; the user never saw it.
        nm.cancelAll()
        showAdbTcpModeShizukuSkipNotification(application)

        assertTrue(
            "the notice was used up while notifications were blocked",
            recordedSkipNotices().isNotEmpty(),
        )
    }

    @Test fun anUnknownBootCountDoesNotNotify() {
        assertNull(
            "BOOT_COUNT is set in this environment",
            Settings.Global.getString(application.contentResolver, Settings.Global.BOOT_COUNT),
        )
        showAdbTcpModeShizukuSkipNotification(application)
        val afterFirst = recordedSkipNotices().size
        showAdbTcpModeShizukuSkipNotification(application)
        val afterSecond = recordedSkipNotices().size

        assertTrue("an unknown boot count notified", afterFirst == 0 && afterSecond == 0)
    }

    @Test fun theNoticeMarkerIsNotInTheBackedUpSettings() {
        bootCount(5)
        showAdbTcpModeShizukuSkipNotification(application)

        val noticeKeys = PorterSettings.preferences.all.keys.filter { "notice" in it }
        assertTrue(
            "the notice marker is stored in the backed-up settings file: $noticeKeys",
            noticeKeys.isEmpty(),
        )
    }

    @Test fun theBootIsClaimedBeforeTheNoticeIsPosted() {
        bootCount(5)
        val storage = application.createDeviceProtectedStorageContext()
        val files = listOf(
            PorterSettings.preferences,
            storage.getSharedPreferences("boot", Context.MODE_PRIVATE),
        )
        val postedAtClaim = mutableListOf<Boolean>()
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key != null && "notice" in key) postedAtClaim += recordedSkipNotices().isNotEmpty()
        }
        files.forEach { it.registerOnSharedPreferenceChangeListener(listener) }
        try {
            showAdbTcpModeShizukuSkipNotification(application)
        } finally {
            files.forEach { it.unregisterOnSharedPreferenceChangeListener(listener) }
        }

        assertTrue("the boot was never claimed", postedAtClaim.isNotEmpty())
        assertFalse("the boot was claimed only after the notice was posted", postedAtClaim.first())
    }

    private class FakeClient : Closeable {
        var closed = false
        override fun close() { closed = true }
    }

    @Test fun aConfirmedSwitchClearsTheSkipNotice() = runTest {
        bootCount(5)
        showAdbTcpModeShizukuSkipNotification(application)
        assertTrue("precondition: the skip notice was not posted", activeSkipNotices().isNotEmpty())

        PorterSettings.setAdbTcpMode(true)
        val clients = mutableListOf<FakeClient>()
        var switchPending = false
        var tcpPort = -1
        var started = false
        runStarterOverAdb(
            application, TLS_PORT, true, STARTER, null,
            connect = { _, _ -> FakeClient().also { clients += it } },
            command = { _, cmd, out ->
                when (cmd) {
                    ADB_GROUP_CHECK_COMMAND -> out(GROUP_WITHOUT_SHIZUKU.toByteArray())
                    "tcpip:5555" -> switchPending = true
                    STARTER -> started = true
                    else -> fail("unexpected command $cmd")
                }
            },
            readTcpPort = { tcpPort },
            portFree = { true },
            pause = { if (switchPending) tcpPort = PorterSettings.ADB_TCP_MODE_DEFAULT_PORT },
            notifyStopped = {},
            notifyShizukuSkip = {},
        )
        assertTrue("precondition: the starter did not run", started)
        assertFalse("a connection was left open", clients.any { !it.closed })

        assertTrue("the skip notice stayed after the switch took", activeSkipNotices().isEmpty())
    }

    private companion object {
        const val SKIP_TITLE = "Can't switch to TCP"
        const val TLS_PORT = 37123
        const val STARTER = "shell:starter"

        /** A readable group with only the check's own shell and adbd. */
        val GROUP_WITHOUT_SHIZUKU = listOf(
            "porter-group:4198:555",
            "porter-group-proc:4198:555:/system/bin/sh",
            "porter-group-proc:555:1:/apex/com.android.adbd/bin/adbd",
            "porter-group-end",
        ).joinToString("\n", postfix = "\n")
    }
}

package eu.darken.porter.manager.settings

import android.content.Context
import androidx.compose.ui.test.*
import androidx.test.core.app.ApplicationProvider
import eu.darken.porter.manager.ComposeTest
import eu.darken.porter.manager.R
import eu.darken.porter.manager.ui.PorterTheme
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config

@Config(qualifiers = "w411dp-h2400dp")
class AdbTcpModeContentTest : ComposeTest() {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun string(id: Int, vararg args: Any) = context.getString(id, *args)

    private val clicks = mutableListOf<String>()
    private val actions = AdbTcpModeActions(
        onBack = { clicks += "back" },
        onAdbTcpModeChange = { clicks += "adbTcpMode=$it" },
        onClose = { clicks += "close" },
        onStopAfterBootStartChange = { clicks += "stopAfterBootStart=$it" },
    )

    private fun render(adbTcpMode: Boolean = false, port: Int = -1, closing: Boolean = false,
                       startOnBoot: Boolean = false, stopAfterBootStart: Boolean = false) {
        composeTestRule.setContent {
            PorterTheme(dark = false) {
                AdbTcpModeContent(AdbTcpModeUiState(adbTcpMode, port, closing, startOnBoot, stopAfterBootStart), actions)
            }
        }
    }

    private fun stopAfterBootStart() = composeTestRule.onNode(hasText(string(R.string.adb_tcp_stop_after_boot), substring = true) and isToggleable())

    private fun closeNow() = composeTestRule.onAllNodesWithText(string(R.string.settings_adb_tcp_mode_close_confirm))

    @Test fun offAndClosed() {
        render()
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_status_off)).assertIsDisplayed()
        composeTestRule.onAllNodesWithText(string(R.string.settings_adb_tcp_mode_caveat)).assertCountEquals(0)
        closeNow().assertCountEquals(0)
    }

    @Test fun onButNotSwitchedYet() {
        render(adbTcpMode = true)
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_status_pending)).assertIsDisplayed()
        composeTestRule.onNodeWithText(string(R.string.settings_adb_tcp_mode_caveat)).assertIsDisplayed()
        closeNow().assertCountEquals(0)
    }

    @Test fun onAndOpenShowsTheReportedPort() {
        render(adbTcpMode = true, port = 41873)
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_status_open, 41873)).assertIsDisplayed()
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_status_reopens)).assertIsDisplayed()
        closeNow().onFirst().performClick()
        assertEquals(listOf("close"), clicks.toList())
    }

    @Test fun offButStillOpenSaysSo() {
        render(port = 5555)
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_status_open_setting_off, 5555)).assertIsDisplayed()
        composeTestRule.onAllNodesWithText(string(R.string.adb_tcp_status_reopens)).assertCountEquals(0)
        closeNow().assertCountEquals(1)
    }

    @Test fun closingDisablesCloseNow() {
        render(adbTcpMode = true, port = 5555, closing = true)
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_status_closing, 5555)).assertIsDisplayed()
        closeNow().onFirst().assertIsNotEnabled()
    }

    /** The port can be gone before the close reports back. */
    @Test fun closingWithThePortGoneShowsTheSettingState() {
        render(adbTcpMode = true, port = -1, closing = true)
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_status_pending)).assertIsDisplayed()
        closeNow().assertCountEquals(0)
    }

    @Test fun closingWithThePortGoneAndTheSettingOffShowsOff() {
        render(port = -1, closing = true)
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_status_off)).assertIsDisplayed()
    }

    @Test fun theMainSwitchToggles() {
        render(adbTcpMode = true)
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_use)).assertIsOn().performClick()
        assertEquals(listOf("adbTcpMode=false"), clicks.toList())
    }

    @Test fun stopAfterBootStartToggles() {
        render(adbTcpMode = true, startOnBoot = true)
        composeTestRule.onNodeWithText(string(R.string.settings_start_on_boot)).assertExists()
        stopAfterBootStart().assertIsEnabled().assertIsOff().performClick()
        assertEquals(listOf("stopAfterBootStart=true"), clicks.toList())
        stopAfterBootStart()
            .assert(hasContentDescription(string(R.string.adb_tcp_stop_after_boot_needs_boot), substring = true).not())
            .assert(hasContentDescription(string(R.string.adb_tcp_stop_after_boot_needs_tcp), substring = true).not())
    }

    @Test fun stopAfterBootStartNeedsStartOnBoot() {
        render(adbTcpMode = true, stopAfterBootStart = true)
        stopAfterBootStart().assertIsNotEnabled().assertIsOn()
            .assert(hasContentDescription(string(R.string.adb_tcp_stop_after_boot_needs_boot), substring = true))
            .assert(hasContentDescription(string(R.string.adb_tcp_stop_after_boot_needs_tcp), substring = true).not())
    }

    @Test fun stopAfterBootStartNeedsAdbOverTcp() {
        render(startOnBoot = true)
        stopAfterBootStart().assertIsNotEnabled()
            .assert(hasContentDescription(string(R.string.adb_tcp_stop_after_boot_needs_tcp), substring = true))
            .assert(hasContentDescription(string(R.string.adb_tcp_stop_after_boot_needs_boot), substring = true).not())
    }

    @Test fun stopAfterBootStartNamesEveryMissingSetting() {
        render()
        stopAfterBootStart().assertIsNotEnabled()
            .assert(hasContentDescription(string(R.string.adb_tcp_stop_after_boot_needs_boot), substring = true))
            .assert(hasContentDescription(string(R.string.adb_tcp_stop_after_boot_needs_tcp), substring = true))
    }
}

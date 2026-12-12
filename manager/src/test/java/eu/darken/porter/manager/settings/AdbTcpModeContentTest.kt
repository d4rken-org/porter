package eu.darken.porter.manager.settings

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.test.core.app.ApplicationProvider
import eu.darken.porter.manager.ComposeTest
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.R
import eu.darken.porter.manager.adb.AdbTcpPortChoice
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
        onPortChoiceChange = { clicks += "choice=$it" },
        onCustomPortChange = { clicks += "custom=$it" },
    )

    private fun render(
        adbTcpMode: Boolean = false,
        port: Int = -1,
        closing: Boolean = false,
        startOnBoot: Boolean = false,
        stopAfterBootStart: Boolean = false,
        portChoice: AdbTcpPortChoice = AdbTcpPortChoice.DEFAULT,
        customPort: Int? = null,
    ) {
        composeTestRule.setContent {
            var choice by remember { mutableStateOf(portChoice) }
            var custom by remember { mutableStateOf(customPort) }
            PorterTheme(dark = false) {
                AdbTcpModeContent(
                    AdbTcpModeUiState(adbTcpMode, port, closing, startOnBoot, stopAfterBootStart, choice, custom),
                    actions.copy(
                        onPortChoiceChange = { actions.onPortChoiceChange(it); choice = it },
                        onCustomPortChange = { actions.onCustomPortChange(it); custom = it },
                    ),
                )
            }
        }
    }

    private fun stopAfterBootStart() = composeTestRule.onNode(hasText(string(R.string.adb_tcp_stop_after_boot), substring = true) and isToggleable())
    private fun appliesNext() = composeTestRule.onAllNodesWithText(string(R.string.adb_tcp_port_applies_next))
    private fun customField() = composeTestRule.onAllNodes(hasSetTextAction())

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

    @Test fun theDefaultPortIsPreselectedAndNamed() {
        render()
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_port_default)).assertIsSelected()
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_port_random)).assertIsNotSelected()
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_how_switch, PorterSettings.ADB_TCP_MODE_DEFAULT_PORT)).assertIsDisplayed()
        customField().assertCountEquals(0)
    }

    @Test fun aRandomPortIsNotNamedInAdvance() {
        render(portChoice = AdbTcpPortChoice.RANDOM)
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_how_switch_random)).assertIsDisplayed()
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_port_random_summary, PorterSettings.ADB_TCP_MODE_DEFAULT_PORT)).assertIsDisplayed()
    }

    @Test fun choosingAnOptionReportsIt() {
        render()
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_port_random)).performClick()
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_port_random)).assertIsSelected()
        assertEquals(listOf("choice=RANDOM"), clicks.toList())
    }

    @Test fun customShowsItsPortAndTheHowItWorksTextNamesIt() {
        render(portChoice = AdbTcpPortChoice.CUSTOM, customPort = 40123)
        customField().assertCountEquals(1)
        composeTestRule.onNode(hasSetTextAction()).assert(hasText("40123"))
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_how_switch, 40123)).assertIsDisplayed()
    }

    @Test fun choosingCustomShowsTheField() {
        render()
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_port_custom)).performClick()
        customField().assertCountEquals(1)
    }

    @Test fun onlyAFinishedValidCustomPortIsReported() {
        render(portChoice = AdbTcpPortChoice.CUSTOM)
        val field = composeTestRule.onNode(hasSetTextAction())
        field.performTextReplacement("80")
        field.assert(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Error))
        field.performImeAction()
        field.performTextReplacement("40123")
        field.assert(SemanticsMatcher.keyNotDefined(androidx.compose.ui.semantics.SemanticsProperties.Error))
        assertEquals("nothing is saved while typing", emptyList<String>(), clicks.toList())
        field.performImeAction()
        composeTestRule.waitForIdle()
        assertEquals(listOf("custom=40123"), clicks.toList())
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_how_switch, 40123)).assertIsDisplayed()
    }

    @Test fun aTypedPortIsSavedBeforeTheMainSwitchActs() {
        render(portChoice = AdbTcpPortChoice.CUSTOM)
        composeTestRule.onNode(hasSetTextAction()).performTextReplacement("20000")
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_use)).performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("custom=20000", "adbTcpMode=true"), clicks.distinct())
    }

    @Test fun aTypedPortIsSavedBeforeThePageCloses() {
        render(portChoice = AdbTcpPortChoice.CUSTOM)
        composeTestRule.onNode(hasSetTextAction()).performTextReplacement("20000")
        composeTestRule.onNodeWithContentDescription(string(R.string.porter_navigate_back)).performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("custom=20000", "back"), clicks.distinct())
    }

    /** "6553" is a valid port on the way to "65536", which is not. */
    @Test fun aValidPrefixOfAnInvalidEntryIsNeverSaved() {
        render(portChoice = AdbTcpPortChoice.CUSTOM, customPort = 40123)
        val field = composeTestRule.onNode(hasSetTextAction())
        field.performTextClearance()
        "65536".forEach { field.performTextInput(it.toString()) }
        field.performImeAction()
        assertEquals(emptyList<String>(), clicks.toList())
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_how_switch, 40123)).assertIsDisplayed()
    }

    @Test fun leavingCustomSavesWhatTheFieldHolds() {
        render(portChoice = AdbTcpPortChoice.CUSTOM)
        composeTestRule.onNode(hasSetTextAction()).performTextReplacement("20000")
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_port_default)).performClick()
        composeTestRule.waitForIdle()
        // Losing focus and leaving composition can both save it; saving twice is harmless.
        assertEquals(listOf("choice=DEFAULT", "custom=20000"), clicks.distinct())
    }

    @Test fun aChangeWhileThePortIsOpenSaysWhenItApplies() {
        render(adbTcpMode = true, port = 5555)
        appliesNext().assertCountEquals(0)
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_port_random)).performClick()
        appliesNext().assertCountEquals(1)
    }

    /** 20000 is in Random's range, so only having chosen Random here tells the open port is the old one. */
    @Test fun choosingRandomWhileARandomRangePortIsOpenSaysWhenItApplies() {
        render(adbTcpMode = true, port = 20000, portChoice = AdbTcpPortChoice.CUSTOM, customPort = 20000)
        appliesNext().assertCountEquals(0)
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_port_random)).performClick()
        appliesNext().assertCountEquals(1)
    }

    @Test fun aChoiceThatKeepsTheOpenPortNeedsNoNote() {
        render(adbTcpMode = true, port = 5555)
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_port_custom)).performClick()
        appliesNext().assertCountEquals(0)
    }

    @Test fun anEarlierChangeIsStillNoted() {
        render(adbTcpMode = true, port = 5555, portChoice = AdbTcpPortChoice.RANDOM)
        appliesNext().assertCountEquals(1)
    }

    @Test fun aChangeWhileThePortIsClosedNeedsNoNote() {
        render(adbTcpMode = true)
        composeTestRule.onNodeWithText(string(R.string.adb_tcp_port_random)).performClick()
        appliesNext().assertCountEquals(0)
    }
}

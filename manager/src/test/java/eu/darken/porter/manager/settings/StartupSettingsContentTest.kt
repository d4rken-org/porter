package eu.darken.porter.manager.settings

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.RestartAlt
import androidx.compose.material.icons.twotone.Wifi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.test.core.app.ApplicationProvider
import eu.darken.porter.manager.ComposeTest
import eu.darken.porter.manager.R
import eu.darken.porter.manager.ui.DETAILS_SHEET_TOGGLE_TAG
import eu.darken.porter.manager.ui.PorterTheme
import eu.darken.porter.manager.ui.settingsItemArrow
import eu.darken.porter.manager.ui.settingsItemValue
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config

/** Tall viewport so every row is clickable without scrolling the Column first. */
@Config(qualifiers = "w411dp-h2400dp")
class StartupSettingsContentTest : ComposeTest() {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun string(id: Int) = context.getString(id)

    private val clicks = mutableListOf<String>()
    private val actions = StartupSettingsActions(
        onBack = { clicks += "back" },
        onStartOnBootChange = { clicks += "startOnBoot=$it" },
        onStartOnBootDetails = { clicks += "startOnBootDetails" },
        onWatchdogChange = { clicks += "watchdog=$it" },
        onAutoUpdateServiceChange = { clicks += "autoUpdate=$it" },
        onWirelessDebuggingOffChange = { clicks += "wirelessDebuggingOff=$it" },
        onUsbDebuggingOffChange = { clicks += "usbDebuggingOff=$it" },
        onAdbTcpModeChange = { clicks += "adbTcpMode=$it" },
        onAdbTcpModeDetails = { clicks += "adbTcpModeDetails" },
        onPairingMethod = { clicks += "pairing" },
        onTcpPort = { clicks += "tcpPort" },
        onBatteryOptimization = { clicks += "battery" },
        onNotificationSettings = { clicks += "alerts" },
    )

    private fun state() = StartupSettingsUiState(
        startOnBoot = false,
        startOnBootEnabled = true,
        watchdog = false,
        autoUpdateService = false,
        autoUpdateServiceEnabled = true,
        showWirelessDebuggingOff = true,
        wirelessDebuggingOff = false,
        showUsbDebuggingOff = true,
        usbDebuggingOff = false,
        showAdbTcpMode = true,
        adbTcpMode = false,
        showPairingMethod = true,
        pairingMethodLabel = "Pairing code",
        showTcpPort = true,
        tcpPortLabel = "Default (5555)",
        tcpPortNeedsRestart = false,
    )

    private fun render(state: StartupSettingsUiState = state()) {
        composeTestRule.setContent { PorterTheme(dark = false) { StartupSettingsContent(state, actions) } }
    }

    /** Content whose switches write back into its own state, as the activity's preferences do. */
    private fun renderLive(initial: StartupSettingsUiState = state()) {
        var state by mutableStateOf(initial)
        val live = actions.copy(
            onAutoUpdateServiceChange = { state = state.copy(autoUpdateService = it) },
            onWirelessDebuggingOffChange = { state = state.copy(wirelessDebuggingOff = it) },
            onUsbDebuggingOffChange = { state = state.copy(usbDebuggingOff = it) },
        )
        composeTestRule.setContent { PorterTheme(dark = false) { StartupSettingsContent(state, live) } }
    }

    private fun sheetToggle() = composeTestRule.onNodeWithTag(DETAILS_SHEET_TOGGLE_TAG)

    @Test fun theStartupRowsRender() {
        render()
        listOf(
            R.string.porter_startup, R.string.settings_start_on_boot, R.string.settings_watchdog,
            R.string.porter_service_auto_update, R.string.settings_advanced, R.string.settings_wireless_debugging_off,
            R.string.settings_usb_debugging_off,
            R.string.settings_adb_tcp_mode, R.string.porter_pairing_method, R.string.settings_tcp_port,
        ).forEach { composeTestRule.onNodeWithText(string(it)).assertIsDisplayed() }
    }

    @Test fun thePairingRowExplainsItselfAndShowsItsChoice() {
        render()
        val pairing = string(R.string.porter_pairing_method)
        composeTestRule.onNodeWithText(pairing).assert(hasText(string(R.string.settings_pairing_method_summary)))
        composeTestRule.onNode(settingsItemValue(pairing), useUnmergedTree = true).assert(hasText("Pairing code"))
        composeTestRule.onAllNodes(settingsItemArrow(pairing), useUnmergedTree = true).assertCountEquals(1)
    }

    /** The port is typed into a field, not picked from a list. */
    @Test fun theTcpPortShowsItsValueWithoutAPickerArrow() {
        render()
        val port = string(R.string.settings_tcp_port)
        composeTestRule.onNodeWithText(port).assert(hasText(string(R.string.settings_tcp_port_summary)))
        composeTestRule.onNode(settingsItemValue(port), useUnmergedTree = true).assert(hasText("Default (5555)"))
        composeTestRule.onAllNodes(settingsItemArrow(port), useUnmergedTree = true).assertCountEquals(0)
    }

    @Test fun theAdvancedHeadingNeedsAnAdvancedRow() {
        render(state().copy(showWirelessDebuggingOff = false, showUsbDebuggingOff = false, showAdbTcpMode = false,
            showPairingMethod = false, showTcpPort = false))
        composeTestRule.onAllNodesWithText(string(R.string.settings_advanced)).assertCountEquals(0)
    }

    @Test fun serviceAutoUpdateIsRestrictedToPrimaryUserButKeepsItsDetails() {
        render(state().copy(autoUpdateServiceEnabled = false))
        composeTestRule.onNodeWithText(string(R.string.porter_service_auto_update)).assertIsOff().assertIsNotEnabled()
        composeTestRule.onNodeWithText(string(R.string.porter_service_update_primary), substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText(string(R.string.porter_service_auto_update_summary), substring = true).assertIsEnabled().performClick()
        sheetToggle().assertIsOff().assertIsNotEnabled()
    }

    @Test fun anUnsupportedStartOnBootSaysWhy() {
        render(state().copy(startOnBootEnabled = false, startOnBootSupported = false))
        composeTestRule.onNodeWithText(string(R.string.settings_start_on_boot)).assertIsNotEnabled()
        composeTestRule.onNodeWithText(string(R.string.settings_start_on_boot_summary), substring = true).assertIsDisplayed()
    }

    /**
     * The icon a row draws is not part of the semantics tree and `captureToImage()` does not work
     * under Robolectric, so the branch is pinned where it is decided.
     */
    @Test fun aTcpPortChangeThatNeedsAServiceRestartSwitchesTheRowIcon() {
        assertEquals(Icons.TwoTone.Wifi, tcpPortIcon(false))
        assertEquals(Icons.TwoTone.RestartAlt, tcpPortIcon(true))
        render(state().copy(tcpPortNeedsRestart = true))
        composeTestRule.onNodeWithText(string(R.string.settings_tcp_port)).assertIsDisplayed()
    }

    @Test fun theWirelessDebuggingRowIsAbsentWithoutWirelessDebugging() {
        render(state().copy(showWirelessDebuggingOff = false))
        composeTestRule.onAllNodesWithText(string(R.string.settings_wireless_debugging_off)).assertCountEquals(0)
    }

    @Test fun anEnabledWirelessDebuggingRowReportsTheSwitchOff() {
        render(state().copy(wirelessDebuggingOff = true))
        composeTestRule.onNodeWithText(string(R.string.settings_wireless_debugging_off)).assertIsOn().performClick()
        assertEquals(listOf("wirelessDebuggingOff=false"), clicks.toList())
    }

    @Test fun theUsbDebuggingRowIsAbsentUnlessShown() {
        render(state().copy(showUsbDebuggingOff = false))
        composeTestRule.onAllNodesWithText(string(R.string.settings_usb_debugging_off)).assertCountEquals(0)
    }

    @Test fun anEnabledUsbDebuggingRowReportsTheSwitchOff() {
        render(state().copy(usbDebuggingOff = true))
        composeTestRule.onNodeWithText(string(R.string.settings_usb_debugging_off)).assertIsOn().performClick()
        assertEquals(listOf("usbDebuggingOff=false"), clicks.toList())
    }

    @Test fun theUsbDebuggingSheetExplainsTheSkipsAndSwitchesTheRow() {
        renderLive()
        composeTestRule.onNodeWithText(string(R.string.settings_usb_debugging_off_summary), substring = true).performClick()
        composeTestRule.onNodeWithText(string(R.string.settings_usb_debugging_off_details), substring = true).assertIsDisplayed()
        sheetToggle().assertIsOff().performClick()
        sheetToggle().assertIsOn()
    }

    @Test fun theTcpCaveatShowsOnlyWhileTheSettingIsOn() {
        render()
        composeTestRule.onAllNodesWithText(string(R.string.settings_adb_tcp_mode_caveat), substring = true).assertCountEquals(0)
    }

    @Test fun anEnabledTcpRowShowsItsCaveat() {
        render(state().copy(adbTcpMode = true))
        composeTestRule.onNodeWithText(string(R.string.settings_adb_tcp_mode_caveat), substring = true).assertIsDisplayed()
    }

    @Test fun theAdbTcpModeRowIsAbsentWithoutWirelessDebugging() {
        render(state().copy(showAdbTcpMode = false))
        composeTestRule.onAllNodesWithText(string(R.string.settings_adb_tcp_mode)).assertCountEquals(0)
    }

    @Test fun anEnabledAdbTcpModeRowReportsTheSwitchOff() {
        render(state().copy(adbTcpMode = true))
        composeTestRule.onNodeWithText(string(R.string.settings_adb_tcp_mode)).assertIsOn().performClick()
        assertEquals(listOf("adbTcpMode=false"), clicks.toList())
    }

    @Test fun bootAttentionIsCountedOnTheRow() {
        render(state().copy(startOnBoot = true, bootAttention = 2))
        val text = context.resources.getQuantityString(R.plurals.settings_needs_attention, 2, 2)
        composeTestRule.onNodeWithText(text, substring = true).assertIsDisplayed()
    }

    @Test fun noAttentionLineWithoutMissingRequirements() {
        render(state().copy(startOnBoot = true))
        val text = context.resources.getQuantityString(R.plurals.settings_needs_attention, 1, 1)
        composeTestRule.onAllNodesWithText(text, substring = true).assertCountEquals(0)
    }

    @Test fun theBatteryAndAlertsRowsStayHiddenUnlessFlagged() {
        render()
        composeTestRule.onAllNodesWithText(string(R.string.porter_background_operation)).assertCountEquals(0)
        composeTestRule.onAllNodesWithText(string(R.string.settings_alerts_blocked_title)).assertCountEquals(0)
    }

    @Test fun aFlaggedBatteryRowShowsAlone() {
        render(state().copy(showBatteryAction = true))
        composeTestRule.onNodeWithText(string(R.string.porter_background_operation)).assertIsDisplayed()
        composeTestRule.onAllNodesWithText(string(R.string.settings_alerts_blocked_title)).assertCountEquals(0)
    }

    @Test fun aFlaggedAlertsRowShowsAlone() {
        render(state().copy(showAlertsAction = true))
        composeTestRule.onNodeWithText(string(R.string.settings_alerts_blocked_title)).assertIsDisplayed()
        composeTestRule.onAllNodesWithText(string(R.string.porter_background_operation)).assertCountEquals(0)
    }

    @Test fun everyRowInvokesItsOwnAction() {
        render(state().copy(showBatteryAction = true, showAlertsAction = true))
        listOf(
            R.string.settings_start_on_boot to "startOnBoot=true",
            R.string.settings_start_on_boot_plain to "startOnBootDetails",
            R.string.settings_watchdog to "watchdog=true",
            R.string.porter_service_auto_update to "autoUpdate=true",
            R.string.settings_wireless_debugging_off to "wirelessDebuggingOff=true",
            R.string.settings_usb_debugging_off to "usbDebuggingOff=true",
            R.string.settings_adb_tcp_mode to "adbTcpMode=true",
            R.string.settings_adb_tcp_mode_plain to "adbTcpModeDetails",
            R.string.porter_background_operation to "battery",
            R.string.settings_alerts_blocked_title to "alerts",
            R.string.porter_pairing_method to "pairing",
            R.string.settings_tcp_port to "tcpPort",
        ).forEach { (id, expected) ->
            composeTestRule.onNodeWithText(string(id), substring = true).performClick()
            assertEquals(listOfNotNull(expected), clicks.toList())
            clicks.clear()
        }
        composeTestRule.onNodeWithContentDescription(string(R.string.porter_navigate_back)).performClick()
        assertEquals(listOf("back"), clicks.toList())
    }

    @Test fun aSecondaryUserIsToldWhy() {
        render(state().copy(startOnBootEnabled = false, primaryUser = false))
        composeTestRule.onNodeWithText(string(R.string.start_on_boot_req_user_missing), substring = true).assertIsDisplayed()
    }

    /** Without a panel the summary is part of the switch row, so tapping it toggles too. */
    @Test fun aSwitchWithoutPanelTogglesFromItsSummary() {
        render()
        composeTestRule.onNode(isToggleable() and hasText(string(R.string.settings_watchdog)))
            .assert(hasText(string(R.string.settings_watchdog_summary)))
        composeTestRule.onNodeWithText(string(R.string.settings_watchdog_summary), useUnmergedTree = true).performClick()
        assertEquals(listOf("watchdog=true"), clicks.toList())
    }

    @Test fun aDisabledSwitchAnnouncesWhy() {
        render(state().copy(startOnBootEnabled = false, startOnBootSupported = false))
        composeTestRule.onNodeWithText(string(R.string.settings_start_on_boot))
            .assertIsNotEnabled()
            .assert(hasContentDescription(string(R.string.settings_start_on_boot_summary), substring = true))
    }

    @Test fun theTcpSwitchAnnouncesItsCaveat() {
        render(state().copy(adbTcpMode = true))
        composeTestRule.onNodeWithText(string(R.string.settings_adb_tcp_mode))
            .assert(hasContentDescription(string(R.string.settings_adb_tcp_mode_caveat), substring = true))
    }

    @Test fun aSwitchWithNothingToAddKeepsItsTitleOnly() {
        render()
        composeTestRule.onNodeWithText(string(R.string.settings_adb_tcp_mode))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
    }

    @Test fun aDetailsPanelNamesItsSettingForAccessibility() {
        render()
        val label = composeTestRule.onNodeWithText(string(R.string.settings_adb_tcp_mode_plain), substring = true)
            .fetchSemanticsNode().config.getOrNull(SemanticsActions.OnClick)?.label
        assertEquals(context.getString(R.string.settings_details_for, string(R.string.settings_adb_tcp_mode)), label)
    }

    @Test fun aDetailsPanelOpensItsSheetWithoutToggling() {
        render()
        composeTestRule.onNodeWithText(string(R.string.settings_wireless_debugging_off_summary), substring = true).performClick()
        composeTestRule.onNodeWithText(string(R.string.settings_wireless_debugging_off_details)).assertIsDisplayed()
        assertEquals(emptyList<String>(), clicks.toList())
    }

    @Test fun theSheetSwitchChangesTheRow() {
        renderLive()
        composeTestRule.onNodeWithText(string(R.string.porter_service_auto_update_summary), substring = true).performClick()
        sheetToggle().assertIsOff().performClick()
        sheetToggle().assertIsOn()
        composeTestRule.onAllNodes(hasText(string(R.string.porter_service_auto_update)) and isToggleable())
            .filterToOne(!hasTestTag(DETAILS_SHEET_TOGGLE_TAG)).assertIsOn()
    }

    @Test fun theRowSwitchShowsInAReopenedSheet() {
        renderLive()
        composeTestRule.onNodeWithText(string(R.string.settings_wireless_debugging_off)).performClick()
        composeTestRule.onNodeWithText(string(R.string.settings_wireless_debugging_off_summary), substring = true).performClick()
        sheetToggle().assertIsOn()
    }

    @Test fun anOpenSheetSurvivesRecreationWithCurrentState() {
        val restoration = StateRestorationTester(composeTestRule)
        var state by mutableStateOf(state())
        restoration.setContent { PorterTheme(dark = false) { StartupSettingsContent(state, actions) } }
        composeTestRule.onNodeWithText(string(R.string.porter_service_auto_update_summary), substring = true).performClick()
        sheetToggle().assertIsOff()
        state = state.copy(autoUpdateService = true)
        restoration.emulateSavedInstanceStateRestore()
        composeTestRule.onNodeWithText(string(R.string.porter_service_auto_update_details)).assertIsDisplayed()
        sheetToggle().assertIsOn()
    }
}

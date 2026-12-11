package eu.darken.porter.manager.settings

import android.content.Context
import androidx.compose.ui.test.*
import androidx.test.core.app.ApplicationProvider
import eu.darken.porter.manager.ComposeTest
import eu.darken.porter.manager.PorterSettings.LaunchMethod
import eu.darken.porter.manager.R
import eu.darken.porter.manager.ui.PorterTheme
import org.junit.Assert.assertEquals
import org.junit.Test
import org.robolectric.annotation.Config

@Config(qualifiers = "w411dp-h2400dp")
class StartOnBootContentTest : ComposeTest() {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun string(id: Int) = context.getString(id)

    private val clicks = mutableListOf<String>()
    private val actions = StartOnBootActions(
        onBack = { clicks += "back" },
        onStartOnBootChange = { clicks += "startOnBoot=$it" },
        onFixBattery = { clicks += "battery" },
        onAllowNotifications = { clicks += "notifications" },
    )

    private fun requirements(
        canBoot: Boolean? = true,
        userId: Int = 0,
        lastLaunchMode: LaunchMethod = LaunchMethod.ADB,
        isTelevision: Boolean = false,
        battery: Boolean = true,
        notifications: Boolean = true,
        canWriteSecureSettings: Boolean = true,
        sdkInt: Int = 34,
    ) = BootRequirements.from(
        canBoot = canBoot, userId = userId, lastLaunchMode = lastLaunchMode,
        canWriteSecureSettings = canWriteSecureSettings, isTelevision = isTelevision,
        ignoringBatteryOptimizations = battery, canAlert = notifications,
        sdkInt = sdkInt, tlsSupported = !isTelevision || sdkInt >= 33, adbTcpPort = -1,
    )

    private fun render(requirements: BootRequirements = requirements(), startOnBoot: Boolean = false,
                       switchEnabled: Boolean = true, showNetworkNote: Boolean = false) {
        composeTestRule.setContent {
            PorterTheme(dark = false) {
                StartOnBootContent(StartOnBootUiState(startOnBoot, switchEnabled, requirements, showNetworkNote), actions)
            }
        }
    }

    @Test fun theMainSwitchToggles() {
        render()
        composeTestRule.onNodeWithText(string(R.string.start_on_boot_use)).assertIsOff().performClick()
        assertEquals(listOf("startOnBoot=true"), clicks.toList())
    }

    @Test fun aMetSetupShowsEveryCheckMet() {
        render()
        listOf(R.string.start_on_boot_req_platform_met, R.string.start_on_boot_req_started_met,
            R.string.start_on_boot_req_battery_met, R.string.start_on_boot_req_notifications_met,
            R.string.start_on_boot_wifi_summary).forEach {
            composeTestRule.onNodeWithText(string(it)).assertIsDisplayed()
        }
        composeTestRule.onAllNodesWithText(string(R.string.snackbar_action_fix)).assertCountEquals(0)
        composeTestRule.onAllNodesWithText(string(R.string.start_on_boot_allow)).assertCountEquals(0)
        composeTestRule.onAllNodesWithText(string(R.string.start_on_boot_req_user)).assertCountEquals(0)
    }

    @Test fun porterThatNeverStartedSaysHowToFixIt() {
        render(requirements(lastLaunchMode = LaunchMethod.UNKNOWN))
        composeTestRule.onNodeWithText(string(R.string.start_on_boot_req_started_never)).assertIsDisplayed()
    }

    @Test fun missingChecksOfferTheirFix() {
        render(requirements(battery = false, notifications = false))
        composeTestRule.onNodeWithText(string(R.string.snackbar_action_fix)).performClick()
        composeTestRule.onNodeWithText(string(R.string.start_on_boot_allow)).performClick()
        assertEquals(listOf("battery", "notifications"), clicks.toList())
    }

    @Test fun aTelevisionHidesTheBatteryCheck() {
        render(requirements(isTelevision = true, battery = false))
        composeTestRule.onAllNodesWithText(string(R.string.start_on_boot_req_battery)).assertCountEquals(0)
    }

    @Test fun aSecondaryUserIsTold() {
        render(requirements(userId = 10))
        composeTestRule.onNodeWithText(string(R.string.start_on_boot_req_user_missing)).assertIsDisplayed()
    }

    @Test fun aRunningRootProbeShowsChecking() {
        render(requirements(canBoot = null), switchEnabled = false)
        composeTestRule.onNodeWithText(string(R.string.start_on_boot_req_platform_checking)).assertIsDisplayed()
        composeTestRule.onNodeWithText(string(R.string.start_on_boot_use)).assertIsNotEnabled()
    }

    @Test fun aRootStartHasNoWifiNote() {
        render(requirements(lastLaunchMode = LaunchMethod.ROOT))
        composeTestRule.onAllNodesWithText(string(R.string.start_on_boot_wifi)).assertCountEquals(0)
    }

    @Test fun theNetworkNoteShowsOnlyWhereNeeded() {
        render(showNetworkNote = true)
        composeTestRule.onNodeWithText(string(R.string.settings_start_on_boot_bug)).assertExists()
    }

    @Test fun noNetworkNoteWhenNotNeeded() {
        render(showNetworkNote = false)
        composeTestRule.onAllNodesWithText(string(R.string.settings_start_on_boot_bug)).assertCountEquals(0)
    }

    @Test fun aMissingPermissionSaysToStartAgain() {
        render(requirements(canWriteSecureSettings = false))
        composeTestRule.onNodeWithText(string(R.string.start_on_boot_req_started_permission)).assertIsDisplayed()
    }

    @Test fun anAdbStartBootCannotRepeatSaysToUseRoot() {
        render(requirements(sdkInt = 28))
        composeTestRule.onNodeWithText(string(R.string.start_on_boot_req_started_adb)).assertIsDisplayed()
    }

    @Test fun anUnsupportedDeviceSaysWhy() {
        render(requirements(canBoot = false), switchEnabled = false)
        composeTestRule.onNodeWithText(string(R.string.settings_start_on_boot_summary)).assertIsDisplayed()
    }

    @Test fun aRootStartHasNoNotificationRow() {
        render(requirements(lastLaunchMode = LaunchMethod.ROOT, notifications = false))
        composeTestRule.onAllNodesWithText(string(R.string.start_on_boot_req_notifications)).assertCountEquals(0)
        composeTestRule.onAllNodesWithText(string(R.string.start_on_boot_recommended)).assertCountEquals(0)
    }
}

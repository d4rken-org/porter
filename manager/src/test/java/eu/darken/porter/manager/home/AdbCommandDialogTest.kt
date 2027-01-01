package eu.darken.porter.manager.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import eu.darken.porter.manager.ComposeTest
import eu.darken.porter.manager.ui.PorterTheme
import org.junit.Assert.assertEquals
import org.junit.Test

class AdbCommandDialogTest : ComposeTest() {
    private val command = "adb shell /data/app/example/lib/arm64/libporter.so"

    @Test fun showsTheCommandWithTheSetupHints() {
        composeTestRule.setContent { PorterTheme(dark = false) { AdbCommandDialog(command, "https://example.invalid/setup", false, {}, {}, {}, {}) } }
        composeTestRule.onNodeWithText(command, substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("add -s SERIAL after adb", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Setup help", substring = true).assertIsDisplayed()
    }

    @Test fun copyLeavesTheDialogToTheCaller() {
        var copies = 0
        var dismissals = 0
        composeTestRule.setContent { PorterTheme(dark = false) { AdbCommandDialog(command, "https://example.invalid/setup", false, { copies++ }, {}, { dismissals++ }, {}) } }
        composeTestRule.onNodeWithText(androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().getString(android.R.string.copy)).performClick()
        assertEquals(1, copies)
        assertEquals(0, dismissals)
    }

    @Test fun reportsTheStartOnceTheServiceRuns() {
        var running by mutableStateOf(false)
        var starts = 0
        composeTestRule.setContent { PorterTheme(dark = false) { AdbCommandDialog(command, "https://example.invalid/setup", running, {}, {}, {}, { starts++ }) } }
        composeTestRule.waitForIdle()
        assertEquals(0, starts)
        running = true
        composeTestRule.waitForIdle()
        assertEquals(1, starts)
    }

    @Test fun reportsAServiceThatAlreadyRunsWhenShown() {
        var starts = 0
        composeTestRule.setContent { PorterTheme(dark = false) { AdbCommandDialog(command, "https://example.invalid/setup", true, {}, {}, {}, { starts++ }) } }
        composeTestRule.waitForIdle()
        assertEquals(1, starts)
    }
}

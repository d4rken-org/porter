package eu.darken.porter.manager.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.Autorenew
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import eu.darken.porter.manager.ComposeTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

class SettingsDetailSwitchTest : ComposeTest() {
    private val changes = mutableListOf<Boolean>()
    private var opened = 0
    private var muted = Color.Unspecified

    private fun render(enabled: Boolean = true, withDetails: Boolean = false, title: String = "Watchdog", note: String? = null) {
        composeTestRule.setContent {
            PorterTheme(dark = false) {
                muted = MaterialTheme.colorScheme.onSurfaceVariant
                SettingsDetailSwitch(title, Icons.TwoTone.Autorenew, checked = false, summary = "Restarts Porter",
                    onCheckedChange = { changes += it }, enabled = enabled, note = note,
                    onDetails = if (withDetails) ({ opened++ }) else null)
            }
        }
    }

    private fun assertIconAndSwitchOnFirstLine(title: String) {
        val tolerance = composeTestRule.density.density
        assertEquals(0f, composeTestRule.firstLineOffset(SETTINGS_TITLE_ICON_TAG, title), tolerance)
        assertEquals(0f, composeTestRule.firstLineOffset(SETTINGS_TITLE_TRAILING_TAG, title), tolerance)
    }

    private fun assertColor(expected: Color, text: String) {
        val actual = composeTestRule.textLayout(text).layoutInput.style.color
        assertEquals(expected.copy(alpha = 1f), actual.copy(alpha = 1f))
        assertEquals(expected.alpha, actual.alpha, 0.01f)
    }

    @Test fun theWholeRowIsOneSwitch() {
        render()
        composeTestRule.onAllNodes(isToggleable(), useUnmergedTree = true).assertCountEquals(1)
        composeTestRule.onNode(isToggleable())
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assert(hasText("Watchdog") and hasText("Restarts Porter"))
        composeTestRule.onNodeWithText("Restarts Porter", useUnmergedTree = true).performClick()
        assertEquals(listOf(true), changes.toList())
    }

    @Test fun aDisabledRowIgnoresTaps() {
        render(enabled = false)
        composeTestRule.onNode(isToggleable()).assertIsNotEnabled().performClick()
        assertEquals(emptyList<Boolean>(), changes.toList())
    }

    @Test fun aDisabledRowDimsItsSummaryButNotTheReason() {
        render(enabled = false, note = "Needs Start on boot.")
        assertColor(muted.copy(alpha = .38f), "Restarts Porter")
        assertColor(muted, "Needs Start on boot.")
    }

    @Test fun aDetailsPanelIsItsOwnTarget() {
        render(withDetails = true)
        composeTestRule.onNode(isToggleable()).assert(hasText("Restarts Porter").not())
        composeTestRule.onNodeWithText("Restarts Porter").performClick()
        assertEquals(1, opened)
        assertEquals(emptyList<Boolean>(), changes.toList())
    }

    @Config(fontScale = 2.0f)
    @Test fun aLongTitleWrapsAtLargeTextWithIconAndSwitchOnItsFirstLine() {
        val title = "Dienstaktualisierungsbenachrichtigungen automatisch verwalten"
        render(title = title)
        assertEquals(2f, composeTestRule.density.fontScale, 0.01f)
        val layout = composeTestRule.textLayout(title)
        assertFalse(layout.hasVisualOverflow)
        assertTrue(layout.lineCount > 1)
        assertIconAndSwitchOnFirstLine(title)
    }

    /** A first line shorter than the icon and switch still shares its center with them. */
    @Config(fontScale = 0.85f)
    @Test fun atSmallTextIconAndSwitchStayOnTheFirstLine() {
        render()
        assertEquals(0.85f, composeTestRule.density.fontScale, 0.01f)
        assertIconAndSwitchOnFirstLine("Watchdog")
    }
}

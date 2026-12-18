package eu.darken.porter.manager.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.Autorenew
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.text.TextLayoutResult
import eu.darken.porter.manager.ComposeTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

class SettingsDetailSwitchTest : ComposeTest() {
    private val changes = mutableListOf<Boolean>()
    private var opened = 0

    private fun render(enabled: Boolean = true, withDetails: Boolean = false, title: String = "Watchdog") {
        composeTestRule.setContent {
            PorterTheme(dark = false) {
                SettingsDetailSwitch(title, Icons.TwoTone.Autorenew, checked = false, summary = "Restarts Porter",
                    onCheckedChange = { changes += it }, enabled = enabled,
                    onDetails = if (withDetails) ({ opened++ }) else null)
            }
        }
    }

    private fun titleLayout(title: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        composeTestRule.onNode(hasText(title), useUnmergedTree = true).fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
        return layouts.single()
    }

    /** The switch's vertical center minus the center of the title's first line, in px. */
    private fun switchOffsetFromFirstLine(title: String): Float {
        val layout = titleLayout(title)
        val titleTop = composeTestRule.onNode(hasText(title), useUnmergedTree = true).fetchSemanticsNode().positionInRoot.y
        val lineCenter = titleTop + (layout.getLineTop(0) + layout.getLineBottom(0)) / 2
        val trailing = composeTestRule.onNodeWithTag(SETTINGS_TITLE_TRAILING_TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        return trailing.center.y - lineCenter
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

    @Test fun aDetailsPanelIsItsOwnTarget() {
        render(withDetails = true)
        composeTestRule.onNode(isToggleable()).assert(hasText("Restarts Porter").not())
        composeTestRule.onNodeWithText("Restarts Porter").performClick()
        assertEquals(1, opened)
        assertEquals(emptyList<Boolean>(), changes.toList())
    }

    @Config(fontScale = 2.0f)
    @Test fun aLongTitleWrapsAtLargeTextWithTheSwitchOnItsFirstLine() {
        val title = "Dienstaktualisierungsbenachrichtigungen automatisch verwalten"
        render(title = title)
        assertEquals(2f, composeTestRule.density.fontScale, 0.01f)
        val layout = titleLayout(title)
        assertFalse(layout.hasVisualOverflow)
        assertTrue(layout.lineCount > 1)
        assertEquals(0f, switchOffsetFromFirstLine(title), composeTestRule.density.density)
    }

    /** A first line shorter than the switch still shares its center with it. */
    @Config(fontScale = 0.85f)
    @Test fun atSmallTextTheSwitchStaysOnTheFirstLine() {
        render()
        assertEquals(0.85f, composeTestRule.density.fontScale, 0.01f)
        assertEquals(0f, switchOffsetFromFirstLine("Watchdog"), composeTestRule.density.density)
    }
}

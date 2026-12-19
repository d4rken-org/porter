package eu.darken.porter.manager.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import eu.darken.porter.manager.ComposeTest
import org.junit.Assert.assertEquals
import org.junit.Test

class CompactSwitchTest : ComposeTest() {
    private val changes = mutableListOf<Boolean>()

    @Test fun aStandaloneSwitchIsOneSwitchTargetThatReportsTheInvertedStateOnce() {
        composeTestRule.setContent { PorterTheme(dark = false) { CompactSwitch(checked = false, onCheckedChange = { changes += it }) } }
        composeTestRule.onAllNodes(isToggleable(), useUnmergedTree = true).assertCountEquals(1)
        composeTestRule.onNode(isToggleable() and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assertIsOff()
            .performClick()
        assertEquals(listOf(true), changes.toList())
    }

    @Test fun aStandaloneSwitchKeepsThe48dpTouchTargetAlthoughItIsDrawnSmall() {
        composeTestRule.setContent { PorterTheme(dark = false) { CompactSwitch(checked = true, onCheckedChange = {}) } }
        composeTestRule.onNode(isToggleable()).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }

    @Test fun aPassiveSwitchMeasuresAtThreeQuarters() {
        composeTestRule.setContent { PorterTheme(dark = false) { CompactSwitch(true, null, Modifier.testTag("switch")) } }
        composeTestRule.onNodeWithTag("switch").assertWidthIsEqualTo(39.dp).assertHeightIsEqualTo(24.dp)
    }

    @Test fun aPassiveSwitchTakesNoInput() {
        composeTestRule.setContent { PorterTheme(dark = false) { CompactSwitch(checked = true, onCheckedChange = null) } }
        composeTestRule.onAllNodes(isToggleable(), useUnmergedTree = true).assertCountEquals(0)
        composeTestRule.onAllNodes(hasClickAction(), useUnmergedTree = true).assertCountEquals(0)
    }
}

package eu.darken.porter.manager.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.Palette
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.width
import eu.darken.porter.manager.ComposeTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsItemTest : ComposeTest() {
    private var clicks = 0

    private fun render(enabled: Boolean = true, showValueArrow: Boolean = true, direction: LayoutDirection = LayoutDirection.Ltr) {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                PorterTheme(dark = false) {
                    SettingsItem("Theme mode", Icons.TwoTone.Palette, "How Porter looks", enabled = enabled,
                        value = "Follow system", showValueArrow = showValueArrow, onClick = { clicks++ })
                }
            }
        }
    }

    private fun bounds(text: String) = composeTestRule.onNode(hasText(text), useUnmergedTree = true).getBoundsInRoot()
    private val rowWidth get() = composeTestRule.onNode(hasClickAction()).getBoundsInRoot().width

    @Test fun theValueSitsBelowTheDescriptionAtTheEndEdge() {
        render()
        val summary = bounds("How Porter looks")
        val value = bounds("Follow system")
        assertTrue(value.top >= summary.bottom)
        assertTrue(value.left > rowWidth / 2)
    }

    @Test fun rightToLeftPutsTheValueAtTheStartEdge() {
        render(direction = LayoutDirection.Rtl)
        val summary = bounds("How Porter looks")
        val value = bounds("Follow system")
        assertTrue(value.top >= summary.bottom)
        assertTrue(value.right < rowWidth / 2)
    }

    @Test fun titleSummaryAndValueAreOneClickTarget() {
        render()
        composeTestRule.onAllNodes(hasClickAction()).assertCountEquals(1)
        composeTestRule.onNode(hasClickAction())
            .assert(hasText("Theme mode") and hasText("How Porter looks") and hasText("Follow system"))
        composeTestRule.onNodeWithText("Follow system").performClick()
        assertEquals(1, clicks)
    }

    @Test fun theValueSitsInTheValueSlotWithAnArrow() {
        render()
        composeTestRule.onNode(settingsItemValue("Theme mode"), useUnmergedTree = true).assert(hasText("Follow system"))
        composeTestRule.onAllNodes(hasTestTag(SETTINGS_ITEM_VALUE_TAG) and hasText("How Porter looks"), useUnmergedTree = true)
            .assertCountEquals(0)
        composeTestRule.onAllNodes(settingsItemArrow("Theme mode"), useUnmergedTree = true).assertCountEquals(1)
    }

    @Test fun aDisabledRowKeepsItsValueWithoutTheArrow() {
        render(enabled = false)
        composeTestRule.onNodeWithText("Theme mode").assertIsNotEnabled().performClick()
        composeTestRule.onNode(settingsItemValue("Theme mode"), useUnmergedTree = true).assert(hasText("Follow system"))
        composeTestRule.onAllNodes(settingsItemArrow("Theme mode"), useUnmergedTree = true).assertCountEquals(0)
        assertEquals(0, clicks)
    }

    @Test fun aValueEditedInPlaceHasNoArrow() {
        render(showValueArrow = false)
        composeTestRule.onNode(settingsItemValue("Theme mode"), useUnmergedTree = true).assert(hasText("Follow system"))
        composeTestRule.onAllNodes(settingsItemArrow("Theme mode"), useUnmergedTree = true).assertCountEquals(0)
    }
}

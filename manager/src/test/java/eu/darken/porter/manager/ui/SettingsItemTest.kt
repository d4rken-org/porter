package eu.darken.porter.manager.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.Palette
import androidx.compose.ui.test.*
import eu.darken.porter.manager.ComposeTest
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsItemTest : ComposeTest() {
    private var clicks = 0

    private fun render(enabled: Boolean = true, showValueArrow: Boolean = true) {
        composeTestRule.setContent {
            PorterTheme(dark = false) {
                SettingsItem("Theme mode", Icons.TwoTone.Palette, "How Porter looks", enabled = enabled,
                    value = "Follow system", showValueArrow = showValueArrow, onClick = { clicks++ })
            }
        }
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

package eu.darken.porter.manager.ui

import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.twotone.Palette
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import eu.darken.porter.manager.ComposeTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

class SettingsItemTest : ComposeTest() {
    private var clicks = 0
    private var muted = Color.Unspecified

    private fun render(enabled: Boolean = true, showValueArrow: Boolean = true, direction: LayoutDirection = LayoutDirection.Ltr,
                       title: String = "Theme mode", disabledReason: String? = null) {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                PorterTheme(dark = false) {
                    muted = MaterialTheme.colorScheme.onSurfaceVariant
                    Box(Modifier.width(300.dp).testTag("host")) {
                        SettingsItem(title, Icons.TwoTone.Palette, "How Porter looks", enabled = enabled,
                            value = "Follow system", showValueArrow = showValueArrow, disabledReason = disabledReason,
                            onClick = { clicks++ })
                    }
                }
            }
        }
    }

    private fun assertIconOnFirstLine(title: String) =
        assertEquals(0f, composeTestRule.firstLineOffset(SETTINGS_TITLE_ICON_TAG, title), composeTestRule.density.density)

    private fun bounds(matcher: SemanticsMatcher) = composeTestRule.onNode(matcher, useUnmergedTree = true).getBoundsInRoot()
    private val row get() = composeTestRule.onNode(hasClickAction()).getBoundsInRoot()
    private val summary get() = bounds(hasText("How Porter looks"))
    private val value get() = bounds(hasTestTag(SETTINGS_ITEM_VALUE_TAG))
    private val arrow get() = bounds(hasTestTag(SETTINGS_ITEM_ARROW_TAG))
    private val inset = 16f
    private val tolerance = 0.5f

    @Test fun theValueSitsBelowTheDescriptionAtTheEndEdge() {
        render()
        assertEquals(6f, (minOf(value.top, arrow.top) - summary.bottom).value, tolerance)
        assertEquals(row.right.value - inset, arrow.right.value, tolerance)
        assertEquals(arrow.left.value, value.right.value, tolerance)
    }

    @Test fun rightToLeftMirrorsTheValueToTheLeftEdge() {
        render(direction = LayoutDirection.Rtl)
        assertEquals(row.left.value + inset, arrow.left.value, tolerance)
        assertEquals(arrow.right.value, value.left.value, tolerance)
    }

    @Test fun theRowSpansTheFullWidth() {
        render()
        val host = bounds(hasTestTag("host"))
        assertEquals(300f, (host.right - host.left).value, tolerance)
        assertEquals(host.left.value, row.left.value, tolerance)
        assertEquals(host.right.value, row.right.value, tolerance)
    }

    @Test fun aDisabledRowKeepsItsReasonAtFullContrast() {
        render(enabled = false, disabledReason = "Uses the system colors")
        composeTestRule.assertTextColor(muted.copy(alpha = .38f), "How Porter looks")
        composeTestRule.assertTextColor(muted, "Uses the system colors")
        assertEquals(6f, (bounds(hasText("Uses the system colors")).top - summary.bottom).value, tolerance)
    }

    @Test fun withoutTheArrowTheValueItselfEndsAtTheEdge() {
        render(showValueArrow = false)
        assertEquals(row.right.value - inset, value.right.value, tolerance)
    }

    @Test fun withoutTheArrowRightToLeftTheValueStartsAtTheLeftEdge() {
        render(showValueArrow = false, direction = LayoutDirection.Rtl)
        assertEquals(row.left.value + inset, value.left.value, tolerance)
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

    @Config(fontScale = 2.0f)
    @Test fun aLongTitleWrapsAtLargeTextInsteadOfTruncating() {
        val title = "Dienstaktualisierungsbenachrichtigungen automatisch verwalten"
        render(title = title)
        assertEquals(2f, composeTestRule.density.fontScale, 0.01f)
        val layout = composeTestRule.textLayout(title)
        assertFalse(layout.hasVisualOverflow)
        assertTrue(layout.lineCount > 1)
        assertIconOnFirstLine(title)
    }

    @Config(fontScale = 0.85f)
    @Test fun atSmallTextTheIconStaysOnTheFirstLine() {
        render()
        assertEquals(0.85f, composeTestRule.density.fontScale, 0.01f)
        assertIconOnFirstLine("Theme mode")
    }
}

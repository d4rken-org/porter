package eu.darken.porter.manager.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.Autorenew
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import eu.darken.porter.manager.ComposeTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsDetailSwitchTest : ComposeTest() {
    private val changes = mutableListOf<Boolean>()
    private var opened = 0

    private fun render(enabled: Boolean = true, withDetails: Boolean = false, title: String = "Watchdog", fontScale: Float = 1f) {
        composeTestRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                PorterTheme(dark = false) {
                    SettingsDetailSwitch(title, Icons.TwoTone.Autorenew, checked = false, summary = "Restarts Porter",
                        onCheckedChange = { changes += it }, enabled = enabled,
                        onDetails = if (withDetails) ({ opened++ }) else null)
                }
            }
        }
    }

    @Test fun theWholeRowIsOneSwitch() {
        render()
        composeTestRule.onAllNodes(isToggleable()).assertCountEquals(1)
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

    @Test fun aLongTitleWrapsAtLargeTextInsteadOfTruncating() {
        val title = "Dienstaktualisierungsbenachrichtigungen automatisch verwalten"
        render(title = title, fontScale = 2f)
        val layouts = mutableListOf<TextLayoutResult>()
        composeTestRule.onNode(hasText(title), useUnmergedTree = true).fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
        assertFalse(layouts.single().hasVisualOverflow)
        assertTrue(layouts.single().lineCount > 1)
    }
}

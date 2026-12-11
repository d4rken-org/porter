package eu.darken.porter.manager.compatibility

import android.content.Context
import androidx.compose.ui.test.*
import androidx.test.core.app.ApplicationProvider
import eu.darken.porter.manager.ComposeTest
import eu.darken.porter.manager.R
import eu.darken.porter.manager.ui.DETAILS_SHEET_TOGGLE_TAG
import eu.darken.porter.manager.ui.PorterTheme
import org.junit.Test
import org.robolectric.annotation.Config

/** Tall enough that the whole sheet is on screen. */
@Config(qualifiers = "w411dp-h2400dp")
class CompatibilityExplanationCardTest : ComposeTest() {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun string(id: Int) = context.getString(id)

    @Test fun theCardKeepsTheTechnicalTextForItsSheet() {
        composeTestRule.setContent { PorterTheme(dark = false) { CompatibilityExplanationCard() } }
        composeTestRule.onNodeWithText(string(R.string.compat_about_direct)).assertIsDisplayed()
        composeTestRule.onAllNodesWithText(string(R.string.compat_about_details_identity)).assertCountEquals(0)

        composeTestRule.onNodeWithText(string(R.string.settings_details)).performClick()
        composeTestRule.onNodeWithText(string(R.string.compat_setup_description)).assertExists()
        composeTestRule.onNodeWithText(string(R.string.compat_about_details_identity)).assertExists()
        composeTestRule.onNodeWithText(string(R.string.compat_about_details_access)).assertExists()
        composeTestRule.onAllNodesWithTag(DETAILS_SHEET_TOGGLE_TAG).assertCountEquals(0)
    }
}

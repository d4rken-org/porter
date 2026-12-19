package eu.darken.porter.manager.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals

/** Matches inside the settings row (a [SettingsItem] or a switch row) titled [title]. Query with `useUnmergedTree = true`. */
private fun inSettingsItem(title: String) = hasAnyAncestor(hasClickAction() and hasAnyDescendant(hasText(title)))

internal fun settingsItemValue(title: String) = hasTestTag(SETTINGS_ITEM_VALUE_TAG) and inSettingsItem(title)

internal fun settingsItemArrow(title: String) = hasTestTag(SETTINGS_ITEM_ARROW_TAG) and inSettingsItem(title)

internal fun ComposeContentTestRule.textLayout(text: String): TextLayoutResult {
    val layouts = mutableListOf<TextLayoutResult>()
    onNode(hasText(text), useUnmergedTree = true).fetchSemanticsNode()
        .config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts)
    return layouts.single()
}

/** The vertical center of the node tagged [tag] minus the center of [title]'s first line, in px. */
internal fun ComposeContentTestRule.firstLineOffset(tag: String, title: String): Float {
    val layout = textLayout(title)
    val titleTop = onNode(hasText(title), useUnmergedTree = true).fetchSemanticsNode().positionInRoot.y
    val lineCenter = titleTop + (layout.getLineTop(0) + layout.getLineBottom(0)) / 2
    return onNode(hasTestTag(tag) and inSettingsItem(title), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.center.y - lineCenter
}

/** [text]'s color matches [expected], with the alpha compared within rounding. */
internal fun ComposeContentTestRule.assertTextColor(expected: Color, text: String) {
    val actual = textLayout(text).layoutInput.style.color
    assertEquals(expected.copy(alpha = 1f), actual.copy(alpha = 1f))
    assertEquals(expected.alpha, actual.alpha, 0.01f)
}

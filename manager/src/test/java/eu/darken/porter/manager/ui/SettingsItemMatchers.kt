package eu.darken.porter.manager.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.text.TextLayoutResult

/** Matches inside the [SettingsItem] titled [title]. Query with `useUnmergedTree = true`. */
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
    return onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.center.y - lineCenter
}

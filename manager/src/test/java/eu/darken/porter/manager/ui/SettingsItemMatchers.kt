package eu.darken.porter.manager.ui

import androidx.compose.ui.test.*

/** Matches inside the [SettingsItem] titled [title]. Query with `useUnmergedTree = true`. */
private fun inSettingsItem(title: String) = hasAnyAncestor(hasClickAction() and hasAnyDescendant(hasText(title)))

internal fun settingsItemValue(title: String) = hasTestTag(SETTINGS_ITEM_VALUE_TAG) and inSettingsItem(title)

internal fun settingsItemArrow(title: String) = hasTestTag(SETTINGS_ITEM_ARROW_TAG) and inSettingsItem(title)

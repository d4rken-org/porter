package eu.darken.porter.manager.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.twotone.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.darken.porter.manager.R
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PorterScaffold(title: String, onBack: (() -> Unit)? = null, subtitle: String? = null,
                   @DrawableRes titleIcon: Int? = null,
                   titleBadge: String? = null,
                   snackbarHost: @Composable () -> Unit = {},
                   actions: @Composable RowScope.() -> Unit = {}, content: @Composable (PaddingValues) -> Unit) {
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = snackbarHost,
        topBar = {
            TopAppBar(title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    titleIcon?.let { Image(painterResource(it), contentDescription = null, modifier = Modifier.size(44.dp)) }
                    Column(Modifier.weight(1f)) {
                        if (titleBadge == null) Text(title) else {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(title, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer) {
                                    Text(titleBadge, Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                }
                            }
                        }
                        subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }, navigationIcon = {
                onBack?.let { back ->
                    IconButton(onClick = back) { Icon(Icons.AutoMirrored.TwoTone.ArrowBack, stringResource(R.string.porter_navigate_back)) }
                }
            }, actions = actions, windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
        }, content = content
    )
}

@Composable
fun SettingsCategory(title: String) {
    Text(title, Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
}

// Whether a disabled row also dims the line that says why it is disabled.
internal const val DIM_DISABLED_REASON = false

internal const val SETTINGS_ITEM_VALUE_TAG = "settings_item_value"
internal const val SETTINGS_ITEM_ARROW_TAG = "settings_item_arrow"

/**
 * A row that opens something. [value] is the current choice of a picker; [showValueArrow] is off for
 * a value edited in place rather than picked from a list. [disabledReason] says why the row is
 * disabled. Counterpart: [SettingsDetailSwitch].
 */
@Composable
fun SettingsItem(title: String, icon: ImageVector, summary: String? = null, enabled: Boolean = true,
                 value: String? = null, showValueArrow: Boolean = true, disabledReason: String? = null, onClick: () -> Unit) {
    val alpha = if (enabled) 1f else .38f
    Column(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(16.dp)) {
        SettingsTitleLine(title, icon, enabled)
        summary?.takeIf { it.isNotEmpty() }?.let {
            Text(it, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha))
        }
        disabledReason?.let {
            Text(it, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (DIM_DISABLED_REASON) alpha else 1f))
        }
        value?.let {
            val color = MaterialTheme.colorScheme.primary.copy(alpha = alpha)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically) {
                Text(it, Modifier.weight(1f, fill = false).testTag(SETTINGS_ITEM_VALUE_TAG), style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium, color = color, textAlign = TextAlign.End)
                if (enabled && showValueArrow) {
                    Icon(Icons.Filled.ArrowDropDown, null, Modifier.size(20.dp).testTag(SETTINGS_ITEM_ARROW_TAG), tint = color)
                }
            }
        }
    }
}

internal const val SETTINGS_TITLE_ICON_TAG = "settings_title_icon"
internal const val SETTINGS_TITLE_TRAILING_TAG = "settings_title_trailing"

/** Icon, title and [trailing], with the icon and [trailing] centered on the title's first line. */
@Composable
internal fun SettingsTitleLine(title: String, icon: ImageVector, enabled: Boolean, trailing: @Composable () -> Unit = {}) {
    val alpha = if (enabled) 1f else .38f
    // onTextLayout updates the first-line center before Row resolves alignment,
    // so no snapshot state is needed. Checked by SettingsItemTest and SettingsDetailSwitchTest.
    val firstLineCenter = remember { IntArray(1) }
    Row {
        Box(Modifier.alignBy { it.measuredHeight / 2 }.testTag(SETTINGS_TITLE_ICON_TAG)) {
            Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha))
        }
        Text(title, Modifier.padding(start = 16.dp).weight(1f).alignBy { firstLineCenter[0] },
            style = MaterialTheme.typography.bodyLarge.copy(hyphens = Hyphens.Auto),
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
            onTextLayout = { firstLineCenter[0] = ((it.getLineTop(0) + it.getLineBottom(0)) / 2).roundToInt() })
        Box(Modifier.alignBy { it.measuredHeight / 2 }.testTag(SETTINGS_TITLE_TRAILING_TAG)) { trailing() }
    }
}

@Composable
fun ChoiceDialog(title: String, choices: List<String>, selected: Int, onDismiss: () -> Unit, onSelect: (Int) -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            choices.forEachIndexed { index, label ->
                Row(Modifier.fillMaxWidth().selectable(index == selected, onClick = { onSelect(index) }, role = Role.RadioButton)
                    .padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(index == selected, onClick = null)
                    Text(label, Modifier.padding(start = 16.dp))
                }
            }
        }
    }, confirmButton = {}, dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } })
}

@Composable
fun MessageDialog(title: String, message: String, onDismiss: () -> Unit,
                  confirm: String = stringResource(android.R.string.ok), confirmColor: Color = MaterialTheme.colorScheme.primary,
                  onConfirm: () -> Unit = onDismiss) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) },
        text = { Text(message, Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = onConfirm, colors = ButtonDefaults.textButtonColors(contentColor = confirmColor)) { Text(confirm) } },
        dismissButton = if (onConfirm !== onDismiss) {{ TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } }} else null)
}

package eu.darken.porter.manager.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.twotone.KeyboardArrowRight
import androidx.compose.material.icons.twotone.Error
import androidx.compose.material.icons.twotone.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import eu.darken.porter.manager.R

private val DetailsPanelShape = RoundedCornerShape(14.dp)

// Whether a disabled switch row also dims the note that says why it is disabled.
private const val DIM_DISABLED_REASON = false

/**
 * A setting whose explanation needs the full width: icon, title and switch on one line, the
 * explanation below it. Without [onDetails] the whole row, explanation included, toggles. With
 * [onDetails] only the title line toggles and the explanation sits in a tinted panel that opens
 * more, and stays usable while the switch is disabled.
 */
@Composable
fun SettingsDetailSwitch(
    title: String,
    icon: ImageVector,
    checked: Boolean,
    summary: String,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    note: String? = null,
    caveat: String? = null,
    attention: String? = null,
    detailsLabel: String? = null,
    onDetails: (() -> Unit)? = null,
) {
    val toggle = Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
    if (onDetails == null) {
        val dimmed = if (enabled) 1f else .38f
        Column(toggle.fillMaxWidth().padding(16.dp)) {
            SettingsTitleLine(title, icon, enabled) { CompactSwitch(checked, null, Modifier.padding(start = 16.dp), enabled) }
            DetailsBody(summary, note, caveat, attention, Modifier.padding(top = 6.dp), dimmed,
                reasonAlpha = if (DIM_DISABLED_REASON) dimmed else 1f)
        }
        return
    }
    // The panel is its own focus stop, so the title line announces only what may need acting on.
    val spoken = listOfNotNull(note, caveat, attention)
    Column(Modifier.fillMaxWidth()) {
        Box(
            toggle.then(if (spoken.isEmpty()) Modifier else Modifier.semantics { contentDescription = (listOf(title) + spoken).joinToString("\n") })
                .fillMaxWidth().padding(16.dp),
        ) {
            SettingsTitleLine(title, icon, enabled) { CompactSwitch(checked, null, Modifier.padding(start = 16.dp), enabled) }
        }
        Column(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp).fillMaxWidth().clip(DetailsPanelShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(onClickLabel = stringResource(R.string.settings_details_for, title), role = Role.Button, onClick = onDetails)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            DetailsBody(summary, note, caveat, attention, Modifier, alpha = 1f, reasonAlpha = 1f)
            DetailsLink(detailsLabel ?: stringResource(R.string.settings_details), Modifier.align(Alignment.End))
        }
    }
}

/** [reasonAlpha] applies to [note], which says why a disabled setting is disabled. */
@Composable
private fun DetailsBody(summary: String, note: String?, caveat: String?, attention: String?, modifier: Modifier, alpha: Float,
                        reasonAlpha: Float) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val error = MaterialTheme.colorScheme.error.copy(alpha = alpha)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(summary, style = MaterialTheme.typography.bodyMedium, color = muted.copy(alpha = alpha))
        note?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = muted.copy(alpha = reasonAlpha)) }
        caveat?.let { IconLine(Icons.TwoTone.Warning, it, error) }
        attention?.let { IconLine(Icons.TwoTone.Error, it, error) }
    }
}

@Composable
private fun IconLine(icon: ImageVector, text: String, color: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, Modifier.padding(top = 1.dp).size(18.dp), tint = color)
        Text(text, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}

/** The end-aligned label of a panel or card that opens more; the panel or card takes the click. */
@Composable
fun DetailsLink(label: String, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    Row(modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = color)
        Icon(Icons.AutoMirrored.TwoTone.KeyboardArrowRight, null, Modifier.size(18.dp), tint = color)
    }
}

/** The switch at the top of a setting's own page. */
@Composable
fun SettingsMainSwitch(title: String, checked: Boolean, enabled: Boolean = true, onCheckedChange: (Boolean) -> Unit) {
    val onContainer = MaterialTheme.colorScheme.onPrimaryContainer
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .heightIn(min = 56.dp).padding(start = 24.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
            color = onContainer.copy(alpha = if (enabled) 1f else .38f))
        CompactSwitch(checked, null, enabled = enabled)
    }
}

internal const val DETAILS_SHEET_TOGGLE_TAG = "details_sheet_toggle"

/** The switch a details sheet repeats, so it can be changed after reading. */
data class DetailsSheetToggle(val checked: Boolean, val enabled: Boolean, val onCheckedChange: (Boolean) -> Unit)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailsSheet(
    title: String,
    icon: ImageVector,
    summary: String,
    details: List<String>,
    onDismiss: () -> Unit,
    toggle: DetailsSheetToggle? = null,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(title, style = MaterialTheme.typography.titleLarge)
            }
            Text(summary, style = MaterialTheme.typography.bodyLarge)
            details.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            toggle?.let {
                Row(
                    Modifier.testTag(DETAILS_SHEET_TOGGLE_TAG).padding(top = 4.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .toggleable(value = it.checked, enabled = it.enabled, role = Role.Switch, onValueChange = it.onCheckedChange)
                        .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (it.enabled) 1f else .38f))
                    CompactSwitch(it.checked, null, enabled = it.enabled)
                }
            }
        }
    }
}

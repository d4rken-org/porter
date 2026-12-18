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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import eu.darken.porter.manager.R

internal val SettingsRowShape = RoundedCornerShape(14.dp)

/**
 * A switch drawn at about 40×24 dp. It takes no input: the row around it toggles, which keeps
 * the touch target at the row's size.
 */
@Composable
fun CompactSwitch(checked: Boolean, enabled: Boolean = true) {
    Box(Modifier.size(width = 40.dp, height = 24.dp), contentAlignment = Alignment.Center) {
        Switch(checked, onCheckedChange = null, enabled = enabled, modifier = Modifier.requiredSize(52.dp, 32.dp).scale(0.77f))
    }
}

/**
 * A setting whose explanation needs the full width: icon, title and switch on one line that
 * toggles, the explanation below it. With [onDetails], the explanation sits in a tinted panel
 * that opens more, and stays usable while the switch is disabled.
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
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // Without a panel the summary has no focus stop of its own, so the switch announces it.
    val spoken = listOfNotNull(summary.takeIf { onDetails == null }, note, caveat, attention)
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp).fillMaxWidth().clip(SettingsRowShape)
                .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
                .then(if (spoken.isEmpty()) Modifier else Modifier.semantics { contentDescription = (listOf(title) + spoken).joinToString("\n") })
                .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(icon, null, Modifier.size(24.dp), tint = muted.copy(alpha = if (enabled) 1f else .38f))
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else .38f))
            CompactSwitch(checked, enabled)
        }
        val body: @Composable ColumnScope.() -> Unit = {
            Text(summary, style = MaterialTheme.typography.bodyMedium, color = muted)
            note?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = muted) }
            caveat?.let { IconLine(Icons.TwoTone.Warning, it, MaterialTheme.colorScheme.error) }
            attention?.let { IconLine(Icons.TwoTone.Error, it, MaterialTheme.colorScheme.error) }
        }
        if (onDetails == null) {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 2.dp, bottom = 12.dp).clearAndSetSemantics {},
                verticalArrangement = Arrangement.spacedBy(4.dp), content = body)
        } else {
            Column(
                Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp).fillMaxWidth().clip(SettingsRowShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable(onClickLabel = stringResource(R.string.settings_details_for, title), role = Role.Button, onClick = onDetails)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                body()
                DetailsLink(detailsLabel ?: stringResource(R.string.settings_details), Modifier.align(Alignment.End))
            }
        }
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
        CompactSwitch(checked, enabled)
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
                    CompactSwitch(it.checked, it.enabled)
                }
            }
        }
    }
}

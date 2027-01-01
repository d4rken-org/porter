package eu.darken.porter.manager.home

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import eu.darken.porter.manager.R
import eu.darken.porter.manager.ui.HtmlText

/** [onStarted] fires once the service runs, typically because the user ran [command] on a computer. */
@Composable
internal fun AdbCommandDialog(command: String, helpUrl: String, running: Boolean,
                              onCopy: () -> Unit, onSend: () -> Unit, onDismiss: () -> Unit, onStarted: () -> Unit) {
    val started by rememberUpdatedState(onStarted)
    LaunchedEffect(running) { if (running) started() }
    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.home_adb_button_view_command)) },
        text = { HtmlText(stringResource(R.string.home_adb_dialog_command_hint, command, helpUrl), Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = onCopy) { Text(stringResource(android.R.string.copy)) } },
        dismissButton = { TextButton(onClick = onSend) { Text(stringResource(R.string.home_adb_dialog_view_command_button_send)) } })
}

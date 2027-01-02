package eu.darken.porter.manager.ui.mascot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp

private class OccasionProvider : PreviewParameterProvider<Occasion> {
    override val values = Occasion.entries.asSequence()
}

/** Every mood at 44, 128 and 160 dp, once per occasion. */
@Preview(showBackground = true, widthDp = 1200)
@Composable
private fun PorterMascotPreview(@PreviewParameter(OccasionProvider::class) occasion: Occasion) {
    CompositionLocalProvider(LocalMascotOccasion provides occasion) {
        Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            for (mood in Mood.entries) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PorterMascot(mood, Modifier.size(44.dp))
                    PorterMascot(mood, Modifier.size(128.dp))
                    PorterMascot(mood, Modifier.size(160.dp))
                }
            }
        }
    }
}

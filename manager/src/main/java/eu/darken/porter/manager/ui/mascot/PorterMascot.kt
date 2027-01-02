package eu.darken.porter.manager.ui.mascot

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import eu.darken.porter.manager.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

enum class Mood { NEUTRAL, HAPPY, UNHAPPY }

/** Overrides the date for everything below it; null follows the debug override file, then the calendar. */
val LocalMascotOccasion = compositionLocalOf<Occasion?> { null }

internal data class MascotArt(@param:DrawableRes val hat: Int, @param:DrawableRes val prop: Int)

internal fun mascotArt(occasion: Occasion): MascotArt = when (occasion) {
    Occasion.NONE -> MascotArt(R.drawable.porter_mascot_hat_cap, R.drawable.porter_mascot_prop_key)
    Occasion.HALLOWEEN -> MascotArt(R.drawable.porter_mascot_hat_halloween, R.drawable.porter_mascot_prop_halloween)
    Occasion.ST_PATRICKS -> MascotArt(R.drawable.porter_mascot_hat_stpatricks, R.drawable.porter_mascot_prop_stpatricks)
    Occasion.APRIL_FOOLS -> MascotArt(R.drawable.porter_mascot_hat_aprilfools, R.drawable.porter_mascot_prop_aprilfools)
    Occasion.OKTOBERFEST -> MascotArt(R.drawable.porter_mascot_hat_oktoberfest, R.drawable.porter_mascot_prop_oktoberfest)
    Occasion.XMAS -> MascotArt(R.drawable.porter_mascot_hat_xmas, R.drawable.porter_mascot_prop_xmas)
    Occasion.NEW_YEAR -> MascotArt(R.drawable.porter_mascot_hat_newyear, R.drawable.porter_mascot_prop_newyear)
}

@DrawableRes internal fun mascotFace(mood: Mood): Int = when (mood) {
    Mood.NEUTRAL -> R.drawable.porter_mascot_face_neutral
    Mood.HAPPY -> R.drawable.porter_mascot_face_happy
    Mood.UNHAPPY -> R.drawable.porter_mascot_face_unhappy
}

internal val MascotMoodKey = SemanticsPropertyKey<Mood>("MascotMood")
internal val MascotOccasionKey = SemanticsPropertyKey<Occasion>("MascotOccasion")
private var SemanticsPropertyReceiver.mascotMood by MascotMoodKey
private var SemanticsPropertyReceiver.mascotOccasion by MascotOccasionKey

/** Decorative; fills the size the caller gives it. The layers share one square viewport, back to front. */
@Composable
fun PorterMascot(mood: Mood, modifier: Modifier = Modifier) {
    val occasion = rememberMascotOccasion()
    val art = mascotArt(occasion)
    Box(modifier.fillMaxSize().semantics { mascotMood = mood; mascotOccasion = occasion }) {
        for (layer in listOf(R.drawable.porter_mascot_body, art.prop, R.drawable.porter_mascot_hand, mascotFace(mood), art.hat)) {
            Image(painterResource(layer), contentDescription = null, modifier = Modifier.fillMaxSize())
        }
    }
}

/**
 * [LocalMascotOccasion] when set, without touching the override file or the calendar. Otherwise the
 * debug override file, else today's date, re-read when the composition starts and on every resume.
 */
@Composable
internal fun rememberMascotOccasion(
    readOverride: (Context) -> String? = OccasionDebugOverride::read,
    today: () -> Occasion = ::occasionToday,
): Occasion {
    LocalMascotOccasion.current?.let { return it }
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val reader by rememberUpdatedState(readOverride)
    val calendar by rememberUpdatedState(today)
    var occasion by remember { mutableStateOf(calendar()) }
    LaunchedEffect(lifecycle) {
        var read = false
        // collectLatest cancels a read that a newer lifecycle state supersedes, so only the newest publishes.
        lifecycle.currentStateFlow.collectLatest { state ->
            if (read && state != Lifecycle.State.RESUMED) return@collectLatest
            val forced = withContext(Dispatchers.IO) { parseOccasionOverride(reader(context)) }
            occasion = forced ?: calendar()
            read = true
        }
    }
    return occasion
}

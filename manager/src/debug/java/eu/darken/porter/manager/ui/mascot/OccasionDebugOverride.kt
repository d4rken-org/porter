package eu.darken.porter.manager.ui.mascot

import android.content.Context
import java.io.IOException

/** A debug build forces the mascot's occasion from `occasion-override` in its external files directory. */
object OccasionDebugOverride {
    fun read(context: Context): String? = try {
        context.getExternalFilesDir(null)?.resolve("occasion-override")?.readText()
    } catch (_: IOException) {
        null
    } catch (_: SecurityException) {
        null
    }
}

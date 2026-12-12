package eu.darken.porter.manager.settings

import android.content.Context
import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.text.format.DateUtils
import eu.darken.porter.manager.receiver.LastBootStart
import eu.darken.porter.manager.receiver.LastBootStart.Outcome
import java.util.Locale

/** [LastBootStart.Record] as the Start on boot page words it: [time] as "Today, 08:12". */
internal data class LastBootStartLine(val outcome: Outcome, val time: String, val afterBoot: String) {
    companion object {
        fun of(context: Context, record: LastBootStart.Record, now: Long = System.currentTimeMillis()) = LastBootStartLine(
            outcome = record.outcome,
            // A clock set back since would make it "Tomorrow" or "In 2 hours".
            time = if (record.at <= now) {
                DateUtils.getRelativeDateTimeString(context, record.at, DateUtils.DAY_IN_MILLIS, DateUtils.WEEK_IN_MILLIS, 0).toString()
            } else {
                DateUtils.formatDateTime(context, record.at, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME)
            },
            afterBoot = afterBoot(context.resources.configuration.locales[0], record.elapsed),
        )
    }
}

/**
 * 14 s reads "14 seconds", 5 min 40 s "5 minutes", 2 h 5 min "2 hours, 5 minutes": the unit that
 * fits, rounded down, with minutes after hours.
 */
internal fun afterBootMeasures(millis: Long): List<Measure> {
    val seconds = (millis / 1000).coerceAtLeast(0)
    return when {
        seconds < 60 -> listOf(Measure(seconds, MeasureUnit.SECOND))
        seconds < 3600 -> listOf(Measure(seconds / 60, MeasureUnit.MINUTE))
        seconds % 3600 < 60 -> listOf(Measure(seconds / 3600, MeasureUnit.HOUR))
        else -> listOf(Measure(seconds / 3600, MeasureUnit.HOUR), Measure(seconds % 3600 / 60, MeasureUnit.MINUTE))
    }
}

internal fun afterBoot(locale: Locale, millis: Long): String =
    MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.WIDE).formatMeasures(*afterBootMeasures(millis).toTypedArray())

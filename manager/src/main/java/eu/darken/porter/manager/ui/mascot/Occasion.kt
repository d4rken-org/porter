package eu.darken.porter.manager.ui.mascot

import java.util.Calendar
import java.util.GregorianCalendar

/** The names are the vocabulary of the debug `occasion-override` file. */
enum class Occasion { HALLOWEEN, ST_PATRICKS, APRIL_FOOLS, OKTOBERFEST, XMAS, NEW_YEAR, NONE }

/** [month] runs from 1 (January) to 12. */
internal fun occasionOn(year: Int, month: Int, day: Int): Occasion = when {
    month == 10 && day in 24..31 -> Occasion.HALLOWEEN
    month == 3 && day == 17 -> Occasion.ST_PATRICKS
    month == 4 && day == 1 -> Occasion.APRIL_FOOLS
    month == 9 && day - oktoberfestStart(year) in 0..2 -> Occasion.OKTOBERFEST
    month == 12 && day in 21..27 -> Occasion.XMAS
    month == 12 && day >= 28 || month == 1 && day == 1 -> Occasion.NEW_YEAR
    else -> Occasion.NONE
}

/** The September day two weeks after the first Saturday of September (or Sep 1 when that is one). */
private fun oktoberfestStart(year: Int): Int = 1 + (SATURDAY - dayOfWeek(year, 9, 1) + 7) % 7 + 14

private const val SATURDAY = 6

/** 0 is Sunday; Sakamoto's method for the Gregorian calendar. */
private fun dayOfWeek(year: Int, month: Int, day: Int): Int {
    val y = if (month < 3) year - 1 else year
    return (y + y / 4 - y / 100 + y / 400 + MONTH_OFFSETS[month - 1] + day) % 7
}

private val MONTH_OFFSETS = intArrayOf(0, 3, 2, 5, 0, 3, 5, 1, 4, 6, 2, 4)

/** Always Gregorian: `Calendar.getInstance()` returns a Buddhist or Japanese calendar in some locales. */
internal fun occasionOf(calendar: GregorianCalendar): Occasion =
    occasionOn(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH) + 1, calendar.get(Calendar.DAY_OF_MONTH))

internal fun occasionToday(): Occasion = occasionOf(GregorianCalendar())

/** One occasion name, any case, surrounding whitespace ignored; anything else means "follow the calendar". */
internal fun parseOccasionOverride(text: String?): Occasion? {
    val name = text?.trim() ?: return null
    return Occasion.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
}

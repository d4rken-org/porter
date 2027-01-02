package eu.darken.porter.manager.ui.mascot

import eu.darken.porter.manager.R
import eu.darken.porter.manager.ui.mascot.Occasion.APRIL_FOOLS
import eu.darken.porter.manager.ui.mascot.Occasion.HALLOWEEN
import eu.darken.porter.manager.ui.mascot.Occasion.NEW_YEAR
import eu.darken.porter.manager.ui.mascot.Occasion.NONE
import eu.darken.porter.manager.ui.mascot.Occasion.OKTOBERFEST
import eu.darken.porter.manager.ui.mascot.Occasion.ST_PATRICKS
import eu.darken.porter.manager.ui.mascot.Occasion.XMAS
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

/** Boundary dates for every occasion window, plus Porter's own cases. */
class OccasionTest {
    private fun assertDays(year: Int, month: Int, vararg expected: Pair<Int, Occasion>) {
        for ((day, occasion) in expected) assertEquals("$year-$month-$day", occasion, occasionOn(year, month, day))
    }

    @Test fun halloween() = assertDays(2025, 10, 23 to NONE, 24 to HALLOWEEN, 31 to HALLOWEEN)
        .also { assertDays(2025, 11, 1 to NONE) }

    @Test fun stPatricks() = assertDays(2025, 3, 16 to NONE, 17 to ST_PATRICKS, 18 to NONE)

    @Test fun aprilFools() = assertDays(2025, 3, 31 to NONE).also { assertDays(2025, 4, 1 to APRIL_FOOLS, 2 to NONE) }

    @Test fun oktoberfestWhenSeptemberStartsOnASunday() =
        assertDays(2024, 9, 20 to NONE, 21 to OKTOBERFEST, 23 to OKTOBERFEST, 24 to NONE)

    @Test fun oktoberfestWhenSeptemberStartsOnAMonday() =
        assertDays(2025, 9, 19 to NONE, 20 to OKTOBERFEST, 22 to OKTOBERFEST, 23 to NONE)

    @Test fun oktoberfestWhenSeptemberStartsOnAFridayInALeapYear() =
        assertDays(2028, 9, 15 to NONE, 16 to OKTOBERFEST, 18 to OKTOBERFEST, 19 to NONE)

    @Test fun oktoberfestWhenSeptemberStartsOnASaturday() =
        assertDays(2029, 9, 15 to NONE, 21 to NONE, 22 to OKTOBERFEST, 24 to OKTOBERFEST, 25 to NONE)

    @Test fun oktoberfestIncludesItsMiddleSunday() = assertDays(2024, 9, 22 to OKTOBERFEST)

    @Test fun christmas() = assertDays(2025, 12, 20 to NONE, 21 to XMAS, 27 to XMAS)

    @Test fun newYearWrapsIntoJanuary() {
        assertDays(2025, 12, 28 to NEW_YEAR, 31 to NEW_YEAR)
        assertDays(2026, 1, 1 to NEW_YEAR, 2 to NONE)
    }

    @Test fun leapDayIsNoOccasion() = assertDays(2028, 2, 29 to NONE)

    @Test fun theCalendarAdapterUsesOneBasedMonths() {
        val zone = TimeZone.getTimeZone("Europe/Berlin")
        fun at(year: Int, month: Int, day: Int) = GregorianCalendar(zone).apply { clear(); set(year, month, day) }
        assertEquals(HALLOWEEN, occasionOf(at(2025, Calendar.OCTOBER, 31)))
        assertEquals(NEW_YEAR, occasionOf(at(2026, Calendar.JANUARY, 1)))
        assertEquals(NONE, occasionOf(at(2026, Calendar.JANUARY, 2)))
    }

    @Test fun theNamesAreTheSharedOverrideVocabulary() {
        assertEquals(listOf("HALLOWEEN", "ST_PATRICKS", "APRIL_FOOLS", "OKTOBERFEST", "XMAS", "NEW_YEAR", "NONE"),
            Occasion.entries.map { it.name })
    }

    @Test fun parsingAcceptsOneNameInAnyCaseWithSurroundingWhitespace() {
        for (occasion in Occasion.entries) {
            assertEquals(occasion, parseOccasionOverride(occasion.name))
            assertEquals(occasion, parseOccasionOverride(occasion.name.lowercase()))
        }
        assertEquals(HALLOWEEN, parseOccasionOverride("HALLOWEEN\n"))
        assertEquals(XMAS, parseOccasionOverride("  Xmas \t\r\n"))
    }

    @Test fun parsingFollowsTheCalendarForAnythingElse() {
        for (text in listOf(null, "", " \n", "EASTER", "HALLOWEEN\nXMAS", "HALLO WEEN")) {
            assertEquals(text, null, parseOccasionOverride(text))
        }
    }

    @Test fun ordinaryDaysWearTheCapAndHoldTheKey() {
        assertEquals(MascotArt(R.drawable.porter_mascot_hat_cap, R.drawable.porter_mascot_prop_key), mascotArt(NONE))
    }

    @Test fun everyOccasionHasItsOwnHatAndProp() {
        val art = Occasion.entries.map(::mascotArt)
        assertEquals(Occasion.entries.size, art.map { it.hat }.toSet().size)
        assertEquals(Occasion.entries.size, art.map { it.prop }.toSet().size)
    }
}

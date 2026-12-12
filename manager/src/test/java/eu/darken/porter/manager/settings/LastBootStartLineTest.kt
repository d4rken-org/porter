package eu.darken.porter.manager.settings

import eu.darken.porter.manager.TestApplication
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = TestApplication::class, sdk = [34])
class LastBootStartLineTest {
    private fun afterBoot(seconds: Long) = afterBoot(Locale.US, seconds * 1000)

    @Test fun secondsUnderAMinute() {
        assertEquals("14 seconds", afterBoot(14))
        assertEquals("59 seconds", afterBoot(59))
    }

    @Test fun minutesRoundedDownUnderAnHour() {
        assertEquals("1 minute", afterBoot(60))
        assertEquals("5 minutes", afterBoot(5 * 60 + 40))
    }

    @Test fun hoursWithTheirMinutes() {
        assertEquals("2 hours", afterBoot(2 * 3600 + 30))
        assertEquals("2 hours, 5 minutes", afterBoot(2 * 3600 + 5 * 60))
    }
}

package eu.darken.porter.manager.home

import eu.darken.porter.manager.ui.mascot.Mood
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeMascotMoodTest {
    @Test fun stoppedServiceShowsTheNeutralMascot() {
        assertEquals(Mood.NEUTRAL, homeMascotMood(running = false, restricted = false))
    }

    @Test fun runningServiceShowsTheHappyMascot() {
        assertEquals(Mood.HAPPY, homeMascotMood(running = true, restricted = false))
    }

    @Test fun restrictedRunningServiceShowsTheUnhappyMascot() {
        assertEquals(Mood.UNHAPPY, homeMascotMood(running = true, restricted = true))
    }

    @Test fun aStoppedServiceWinsOverRestrictedPermissions() {
        assertEquals(Mood.NEUTRAL, homeMascotMood(running = false, restricted = true))
    }
}

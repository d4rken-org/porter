package eu.darken.porter.manager.ui.mascot

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import eu.darken.porter.manager.ComposeTest
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Test

class PorterMascotTest : ComposeTest() {
    private fun showOccasion(today: () -> Occasion, reader: (Context) -> String?) =
        composeTestRule.setContent { Text("occasion=" + rememberMascotOccasion(reader, today).name) }

    // The override file is read off the main thread, so the forced value lands after the first frame.
    private fun awaitOccasion(occasion: Occasion) = composeTestRule.waitUntil(5_000) {
        composeTestRule.onAllNodesWithText("occasion=${occasion.name}").fetchSemanticsNodes().isNotEmpty()
    }

    /** NONE for the first frame, then [later]: the expected value only appears once the read has run. */
    private fun calendarTurningInto(later: Occasion): () -> Occasion {
        val calls = AtomicInteger()
        return { if (calls.getAndIncrement() == 0) Occasion.NONE else later }
    }

    @Test fun anExplicitOccasionNeverReadsTheOverrideFile() {
        val reads = AtomicInteger()
        composeTestRule.setContent {
            CompositionLocalProvider(LocalMascotOccasion provides Occasion.NONE) {
                Text("occasion=" + rememberMascotOccasion({ reads.incrementAndGet(); "HALLOWEEN" }, { Occasion.XMAS }).name)
            }
        }
        composeTestRule.onNodeWithText("occasion=NONE").assertExists()
        // The reader would run on an IO thread the idling check does not track; give it time to show up.
        try {
            composeTestRule.waitUntil(500) { reads.get() > 0 }
        } catch (_: ComposeTimeoutException) {
        }
        assertEquals(0, reads.get())
    }

    @Test fun theOverrideFileForcesAnOccasion() {
        showOccasion(today = { Occasion.NONE }) { "xmas\n" }
        awaitOccasion(Occasion.XMAS)
    }

    @Test fun anOverrideOfNoneBeatsACalendarOccasion() {
        showOccasion(today = { Occasion.HALLOWEEN }) { "NONE" }
        awaitOccasion(Occasion.NONE)
    }

    @Test fun withoutAnOverrideTheCalendarDecides() {
        showOccasion(calendarTurningInto(Occasion.HALLOWEEN)) { null }
        awaitOccasion(Occasion.HALLOWEEN)
    }

    @Test fun anUnknownOverrideFollowsTheCalendar() {
        showOccasion(calendarTurningInto(Occasion.HALLOWEEN)) { "EASTER" }
        awaitOccasion(Occasion.HALLOWEEN)
    }

    private fun resumedOwner() = object : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
    }.also { owner -> composeTestRule.runOnUiThread { owner.lifecycle.currentState = Lifecycle.State.RESUMED } }

    private fun LifecycleOwner.cycle(event: Lifecycle.Event) =
        composeTestRule.runOnUiThread { (lifecycle as LifecycleRegistry).handleLifecycleEvent(event) }

    @Test fun aResumeReadsTheOverrideFileAgain() {
        val owner = resumedOwner()
        val file = AtomicReference<String?>("XMAS")
        val reads = AtomicInteger()
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                Text("occasion=" + rememberMascotOccasion({ reads.incrementAndGet(); file.get() }, { Occasion.NONE }).name)
            }
        }
        awaitOccasion(Occasion.XMAS)
        file.set("HALLOWEEN")
        owner.cycle(Lifecycle.Event.ON_PAUSE)
        composeTestRule.waitForIdle()
        assertEquals("a pause alone does not read", 1, reads.get())
        composeTestRule.onNodeWithText("occasion=XMAS").assertExists()
        owner.cycle(Lifecycle.Event.ON_RESUME)
        awaitOccasion(Occasion.HALLOWEEN)
    }

    @Test fun aSupersededReadNeverPublishes() {
        val owner = resumedOwner()
        val firstRead = CountDownLatch(1)
        val calls = AtomicInteger()
        val shown = CopyOnWriteArrayList<Occasion>()
        composeTestRule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                val occasion = rememberMascotOccasion({
                    if (calls.incrementAndGet() == 1) "XMAS".also { firstRead.await(5, TimeUnit.SECONDS) } else "HALLOWEEN"
                }, { Occasion.NONE })
                SideEffect { shown += occasion }
                Text("occasion=" + occasion.name)
            }
        }
        composeTestRule.waitUntil(5_000) { calls.get() == 1 }
        owner.cycle(Lifecycle.Event.ON_PAUSE)
        composeTestRule.waitForIdle()
        owner.cycle(Lifecycle.Event.ON_RESUME)
        firstRead.countDown()
        awaitOccasion(Occasion.HALLOWEEN)
        composeTestRule.waitForIdle()
        assertEquals(listOf(Occasion.NONE, Occasion.HALLOWEEN), shown.distinct())
    }

    @Test fun theMascotDrawsTheProvidedOccasionAndMood() {
        composeTestRule.setContent {
            CompositionLocalProvider(LocalMascotOccasion provides Occasion.HALLOWEEN) {
                PorterMascot(Mood.UNHAPPY, Modifier.size(44.dp))
            }
        }
        composeTestRule.onNode(SemanticsMatcher.expectValue(MascotOccasionKey, Occasion.HALLOWEEN)
            and SemanticsMatcher.expectValue(MascotMoodKey, Mood.UNHAPPY)).assertExists()
    }

    // Each occasion's art is otherwise only drawn on its own dates.
    @Test fun everyOccasionAndMoodDraws() {
        composeTestRule.setContent {
            Column {
                for (occasion in Occasion.entries) CompositionLocalProvider(LocalMascotOccasion provides occasion) {
                    Row { for (mood in Mood.entries) PorterMascot(mood, Modifier.size(44.dp)) }
                }
            }
        }
        for (occasion in Occasion.entries) for (mood in Mood.entries) {
            composeTestRule.onNode(SemanticsMatcher.expectValue(MascotOccasionKey, occasion)
                and SemanticsMatcher.expectValue(MascotMoodKey, mood)).assertIsDisplayed()
        }
    }
}

package eu.darken.porter.manager.support

import android.app.Application
import android.os.Binder
import android.os.IBinder
import androidx.test.core.app.ApplicationProvider
import eu.darken.porter.manager.utils.PorterStateMachine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** How a recording starts and ends the service follower it runs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DebugRecorderFollowTest {
    @get:Rule val temporary = TemporaryFolder()
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store by lazy { DebugLogStore(temporary.newFolder()) }
    private val operations = FakeOperations()
    private val binders = MutableStateFlow<IBinder?>(null)
    private val states = MutableStateFlow(PorterStateMachine.State.STOPPED)
    private val clocks = FixedClocks()
    private val anchors = ClockAnchors(clocks)

    @After fun cancelEverything() {
        scope.cancel()
    }

    private fun recorder(
        serviceStates: () -> Flow<PorterStateMachine.State> = { states },
        wallClock: () -> Long = System::currentTimeMillis,
        managerLog: (Int, Long) -> Process = { _, _ -> FakeProcess() },
        logRestarts: DebugRecorder.LogRestarts = DebugRecorder.LogRestarts(),
    ) = DebugRecorder(
        application,
        storeOverride = store,
        scope = scope,
        managerLog = managerLog,
        logRestarts = logRestarts,
        binders = binders,
        anchors = anchors,
        serviceOperations = operations,
        serviceStates = serviceStates,
        describeDevice = { "device" },
        wallClock = wallClock,
    )

    private fun service(pid: Int) = Binder().also { synchronized(operations.pids) { operations.pids[it] = pid } }

    private fun session() = store.sessions().single()
    // The recorder may delete the marker between activeId()'s check and its read.
    private fun noActiveSession() = runCatching { store.activeId() == null }.getOrDefault(false)
    private fun events() = File(store.directory(session().id), "events.txt").readText()
    private fun lineAfter(prefix: String) = events().lines().let { lines -> lines[lines.indexOfFirst { it.startsWith(prefix) } + 1] }

    @Test fun stopReleasesTheServiceAndStopsFollowing() = runBlocking {
        val recorder = recorder()
        recorder.start()
        val service = service(4321)
        binders.value = service
        eventually(message = { events() }) { events().contains("Server stream attached pid=4321") }

        recorder.stop()

        assertNull(store.activeId())
        assertSame(service, operations.releases.single().binder)
        assertSame(operations.leases.single().token, operations.releases.single().token)
        assertTrue(operations.streams.single().isClosed)

        val later = service(99)
        binders.value = later
        Thread.sleep(200)
        assertTrue(operations.callsFor(later).isEmpty())
    }

    @Test fun aManagerLogThatEndsIsRestartedAndTheRecordingContinues() = runBlocking {
        val wall = java.util.concurrent.atomic.AtomicLong(1_000_000L)
        val spawned = CopyOnWriteArrayList<Pair<FakeProcess, Long>>()
        val recorder = recorder(
            wallClock = wall::get,
            managerLog = { _, since -> FakeProcess().also { spawned += it to since } },
            logRestarts = DebugRecorder.LogRestarts(baseDelayMs = 300),
        )
        recorder.start()
        wall.set(2_000_000L)

        // What a shutdown does when it reaches logcat before this process.
        spawned.single().first.input.close()
        eventually(message = { events() }) { events().contains("Manager log ended at 2000000") }
        wall.set(3_000_000L)
        eventually(message = { events() }) { events().contains("Manager log restarted at ") }

        assertEquals(2, spawned.size)
        // The replacement replays from where the first one ended, not from its own start.
        assertEquals(2_000_000L, spawned[1].second)
        assertNotNull(store.activeId())
        assertTrue(recorder.state.value.active)

        recorder.stop()

        assertNull(store.activeId())
        assertTrue(spawned[1].first.input.isClosed)
    }

    @Test fun aFailedRestartReplaysFromWhereTheLastStreamEnded() = runBlocking {
        val wall = java.util.concurrent.atomic.AtomicLong(1_000_000L)
        val since = CopyOnWriteArrayList<Long>()
        val spawned = CopyOnWriteArrayList<FakeProcess>()
        val recorder = recorder(
            wallClock = wall::get,
            managerLog = { _, from ->
                since += from
                if (since.size == 2) {
                    wall.set(3_000_000L)
                    throw java.io.IOException("no logcat")
                }
                FakeProcess().also { spawned += it }
            },
            logRestarts = DebugRecorder.LogRestarts(baseDelayMs = 10),
        )
        recorder.start()
        wall.set(2_000_000L)

        spawned.single().input.close()
        eventually(message = { events() }) { events().contains("Manager log restarted at ") }

        assertEquals(listOf(1_000_000L, 2_000_000L, 2_000_000L), since.toList())
        assertEquals(2, spawned.size)
        assertTrue(recorder.state.value.active)
        recorder.stop()
    }

    @Test fun aStableRunResetsTheCountOfQuickEnds() = runBlocking {
        val spawned = CopyOnWriteArrayList<FakeProcess>()
        val recorder = recorder(
            managerLog = { _, _ -> FakeProcess().also { spawned += it } },
            logRestarts = DebugRecorder.LogRestarts(baseDelayMs = 10, stableMs = 1_000, maxQuickEnds = 2),
        )
        recorder.start()

        // Quick, stable, quick: without the reset the second quick end would be the second in a row.
        spawned[0].input.close()
        eventually(message = { events() }) { spawned.size == 2 }
        Thread.sleep(2_000)
        spawned[1].input.close()
        eventually(message = { events() }) { spawned.size == 3 }
        spawned[2].input.close()
        eventually(message = { events() }) { spawned.size == 4 }

        assertNotNull(store.activeId())
        assertTrue(recorder.state.value.active)
        assertFalse(events().contains("recording stopped"))
        recorder.stop()
    }

    @Test fun aManagerLogThatKeepsEndingStopsTheRecording() = runBlocking {
        val spawned = CopyOnWriteArrayList<FakeProcess>()
        val recorder = recorder(
            managerLog = { _, _ -> FakeProcess().also { it.input.close(); spawned += it } },
            logRestarts = DebugRecorder.LogRestarts(baseDelayMs = 10, maxQuickEnds = 3),
        )
        recorder.start()

        eventually(message = { events() }) { !recorder.state.value.active && noActiveSession() }

        assertEquals(3, spawned.size)
        assertFalse(recorder.state.value.active)
        assertTrue(events().contains("Manager log ended 3 times in a row, recording stopped at "))
        assertTrue(events().lines().any { it.startsWith("Clock stop ") })
    }

    @Test fun aManagerLogThatCannotRestartStopsTheRecording() = runBlocking {
        val first = FakeProcess()
        val recorder = recorder(
            managerLog = { _, _ -> if (first.input.isClosed) throw java.io.IOException("no logcat") else first },
            logRestarts = DebugRecorder.LogRestarts(baseDelayMs = 10, maxQuickEnds = 3),
        )
        recorder.start()

        first.input.close()
        eventually(message = { events() }) { noActiveSession() }

        assertEquals(1, events().lines().count { it.startsWith("Manager log restart failed at ") })
        assertTrue(events().contains("Manager log ended 3 times in a row, recording stopped at "))
    }

    @Test fun stopDuringARestartDelayRestartsNothing() = runBlocking {
        val spawned = CopyOnWriteArrayList<FakeProcess>()
        val recorder = recorder(
            managerLog = { _, _ -> FakeProcess().also { spawned += it } },
            logRestarts = DebugRecorder.LogRestarts(baseDelayMs = 60_000),
        )
        recorder.start()
        spawned.single().input.close()
        eventually(message = { events() }) { events().contains("Manager log ended at ") }

        val began = System.nanoTime()
        recorder.stop()

        assertTrue(TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - began) < 5)
        assertNull(store.activeId())
        Thread.sleep(200)
        assertEquals(1, spawned.size)
    }

    @Test fun stopDuringARestartDestroysTheLateLogcat() = runBlocking {
        val first = FakeProcess()
        val late = FakeProcess()
        val entered = CountDownLatch(1)
        val proceed = CountDownLatch(1)
        val calls = java.util.concurrent.atomic.AtomicInteger()
        val recorder = recorder(
            managerLog = { _, _ ->
                if (calls.incrementAndGet() == 1) first else {
                    entered.countDown()
                    proceed.await(5, TimeUnit.SECONDS)
                    late
                }
            },
            logRestarts = DebugRecorder.LogRestarts(baseDelayMs = 10),
        )
        recorder.start()
        try {
            first.input.close()
            assertTrue(entered.await(5, TimeUnit.SECONDS))

            val stopping = launch(Dispatchers.IO) { recorder.stop() }
            // The capture loop destroyed the first logcat once when it ended; a second destroy is
            // stop() marking the capture stopped, so the spawn below returns into a stopped capture.
            eventually { first.destroys.get() == 2 }
            proceed.countDown()
            stopping.join()
        } finally {
            proceed.countDown()
        }

        assertTrue(late.input.isClosed)
        assertEquals(2, calls.get())
        assertNull(store.activeId())
        assertFalse(events().contains("Manager log restarted"))
    }

    @Test fun aFreshRecordingRunsUntilStopped() = runBlocking {
        val recorder = recorder()
        recorder.start()

        assertTrue(store.runsUntilStopped(session().id))
        recorder.stop()
    }

    @Test fun aSessionOlderThanThirtyMinutesIsResumed() = runBlocking {
        val id = store.create(System.currentTimeMillis() - 2 * 60 * 60 * 1000L)
        val recorder = recorder()

        recorder.attach()
        eventually { recorder.state.value.active }

        assertEquals(id, store.activeId())
        recorder.stop()
    }

    @Test fun aSessionFromAnEarlierVersionIsFinishedNotResumed() = runBlocking {
        val id = store.create()
        assertTrue(File(store.directory(id), DebugLogStore.UNTIL_STOPPED).delete())
        val spawns = java.util.concurrent.atomic.AtomicInteger()
        val recorder = recorder(managerLog = { _, _ -> spawns.incrementAndGet(); FakeProcess() })

        recorder.attach()
        eventually(message = { events() }) { noActiveSession() }

        assertEquals(0, spawns.get())
        assertFalse(recorder.state.value.active)
        assertEquals(id, store.sessions().single { !it.active }.id)
        assertTrue(events().contains("Recording from an earlier version finished at "))
    }

    @Test fun aStartFailingAfterTheFollowerStartedCleansUp() = runBlocking {
        val service = service(4321)
        binders.value = service
        val recorder = recorder(serviceStates = {
            eventually { operations.streams.isNotEmpty() }
            throw IllegalStateException("state machine unavailable")
        })

        try {
            recorder.start()
            fail("start should have failed")
        } catch (e: IllegalStateException) {
            assertEquals("state machine unavailable", e.message)
        }

        assertNull(store.activeId())
        assertFalse(recorder.state.value.active)
        assertSame(service, operations.releases.single().binder)
        assertTrue(operations.streams.single().isClosed)

        val later = service(99)
        binders.value = later
        Thread.sleep(200)
        assertTrue(operations.callsFor(later).isEmpty())
    }

    @Test fun stopWaitsForAStateAppendInProgress() = runBlocking {
        val holding = AtomicBoolean(false)
        val appending = CountDownLatch(1)
        val proceed = CountDownLatch(1)
        val recorder = recorder(wallClock = {
            if (holding.getAndSet(false)) {
                appending.countDown()
                proceed.await()
            }
            System.currentTimeMillis()
        })
        recorder.start()
        eventually(message = { events() }) { events().contains("Service STOPPED at ") }
        holding.set(true)
        states.value = PorterStateMachine.State.RUNNING
        assertTrue(appending.await(5, TimeUnit.SECONDS))

        val stopping = launch(Dispatchers.IO) { recorder.stop() }
        Thread.sleep(300)
        assertFalse(stopping.isCompleted)
        assertNotNull(store.activeId())

        proceed.countDown()
        stopping.join()

        assertNull(store.activeId())
        assertTrue(events().contains("Service RUNNING at "))
    }

    @Test fun aNewSessionIsAnchoredAsAStart() = runBlocking {
        val recorder = recorder()
        recorder.start()

        assertEquals(anchors.line("start"), lineAfter("Recording manager pid="))
        recorder.stop()
    }

    @Test fun aSessionContinuedByANewProcessIsAnchoredAsAResume() = runBlocking {
        store.create()
        val recorder = recorder()

        recorder.attach()
        eventually { recorder.state.value.active }

        assertEquals(anchors.line("resume"), lineAfter("Recording manager pid="))
        assertTrue(events().lines().none { it.startsWith("Clock start ") })
        recorder.stop()
    }

    @Test fun stopIsAnchoredAfterTheFollowerEndsAndBeforeTheSessionFinishes() = runBlocking {
        val recorder = recorder()
        recorder.start()
        binders.value = service(4321)
        eventually(message = { events() }) { events().contains("Server stream attached pid=4321") }
        val id = session().id
        val activeAtRead = CopyOnWriteArrayList<String?>()
        clocks.onRead = { activeAtRead += store.activeId() }

        recorder.stop()

        assertEquals(id, activeAtRead.first())
        val lines = File(store.directory(id), "events.txt").readText().trimEnd().lines()
        assertEquals(anchors.line("stop"), lines.last())
        assertTrue(lines.joinToString("\n"), lines.indexOfFirst { it.startsWith("Server stream ended pid=4321 ") } in 0 until lines.lastIndex)
        assertEquals("Elapsed: 1000", File(store.directory(id), "server-stop.txt").readLines()[1])
    }
}

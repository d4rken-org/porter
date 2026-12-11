package eu.darken.porter.manager.support

import android.os.Binder
import android.os.IBinder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ServiceFollowerTest {
    @get:Rule val temporary = TemporaryFolder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val operations = FakeOperations()
    private val directory by lazy { temporary.newFolder() }
    private val binders = MutableStateFlow<IBinder?>(null)
    private val clocks = FixedClocks(elapsedMs = 1_000L)
    private val anchors = ClockAnchors(clocks)
    private val recordingStart = 1_790_607_900_000L

    @After fun cancelEverything() {
        scope.cancel()
    }

    private fun service(pid: Int?) = Binder().also { binder -> pid?.let { synchronized(operations.pids) { operations.pids[binder] = it } } }

    private fun follower(flow: Flow<IBinder?> = binders) =
        ServiceFollower(flow, operations, directory, recordingStart, anchors.read(), anchors, scope, renewalCheckMs = 10).also { it.start() }

    private fun requests(binder: IBinder) = operations.callsFor(binder).count { it.operation == "requestLease" }

    /** Grants [grants] in order, one per request, then nothing; a Throwable entry is thrown. */
    private fun grantInSequence(vararg grants: Any?) {
        val next = java.util.concurrent.atomic.AtomicInteger()
        operations.grant = { _, _ ->
            when (val grant = grants.getOrNull(next.getAndIncrement())) {
                is Throwable -> throw grant
                else -> grant as Long?
            }
        }
    }

    private fun events() = File(directory, "events.txt").takeIf { it.isFile }?.readText().orEmpty()
    private fun awaitEvent(line: String) = eventually(message = { "missing \"$line\" in:\n${events()}" }) { events().contains(line) }
    private fun count(line: String) = events().lines().count { it.startsWith(line) }
    private fun lineAfter(prefix: String) = events().lines().let { lines -> lines[lines.indexOfFirst { it.startsWith(prefix) } + 1] }

    @Test fun aServiceDeliveredAfterTheStartIsAttached() {
        follower()
        awaitEvent("Waiting for Porter service at ")
        val service = service(4321)

        binders.value = service
        awaitEvent("Server stream attached pid=4321 boot=7 attach=1 replay=1790607900.000 at ")

        assertTrue(events().contains("Service binder arrived attach=1 pid=4321 at "))
        assertEquals(listOf(File(directory, "server-attach-1-pid4321.txt")), operations.metadata)
        val lease = operations.leases.single()
        assertSame(service, lease.binder)
        assertEquals(3_600_000L, lease.durationMs)
        assertTrue(events().contains("Debug logging granted for 3600000ms at "))
        val stream = operations.streams.single()
        assertSame(service, stream.binder)
        assertEquals("1790607900.000", stream.since)
        assertEquals(1, count("Waiting for Porter service"))
    }

    @Test fun aReturningInstanceReplaysFromWhereItsLogStopped() {
        follower()
        binders.value = service(1)
        awaitEvent("Server stream attached pid=1 boot=7 attach=1")
        val log = File(directory, "server.log")
        eventually { log.isFile }
        binders.value = null
        awaitEvent("Server stream ended pid=1")
        assertTrue(log.setLastModified(1_790_607_950_000L))

        binders.value = service(1)
        awaitEvent("Server stream attached pid=1 boot=7 attach=2 replay=1790607950.000 at ")
        assertEquals("1790607950.000", operations.streams[1].since)
    }

    @Test fun aReplacementMovesTheLeaseAndTheStream() {
        follower()
        val old = service(1)
        val new = service(2)
        binders.value = old
        awaitEvent("Server stream attached pid=1 boot=7 attach=1")
        val oldLease = operations.leases.single()

        binders.value = new
        awaitEvent("Server stream attached pid=2 boot=7 attach=2")

        assertEquals(listOf(FakeOperations.Lease(old, oldLease.token, 0)), operations.releases.toList())
        assertTrue(operations.streams[0].isClosed)
        val log = events()
        assertTrue(log, log.indexOf("Server stream ended pid=1") in 0 until log.indexOf("Service replaced at "))
        assertTrue(log.contains("Service binder arrived attach=2 pid=2"))
        assertSame(new, operations.leases[1].binder)
        assertSame(new, operations.streams[1].binder)
        assertTrue(File(directory, "server-attach-2-pid2.txt").isFile)
        assertFalse(operations.streams[1].isClosed)
    }

    @Test fun aLostServiceIsDetached() {
        follower()
        val service = service(4321)
        binders.value = service
        awaitEvent("Server stream attached pid=4321")

        binders.value = null
        awaitEvent("Service binder lost at ")

        assertSame(service, operations.releases.single().binder)
        assertSame(operations.leases.single().token, operations.releases.single().token)
        assertTrue(operations.streams.single().isClosed)
    }

    @Test fun aServiceReturningAfterALossIsNotAReplacement() {
        follower()
        binders.value = service(1)
        awaitEvent("Server stream attached pid=1")
        binders.value = null
        awaitEvent("Service binder lost")

        binders.value = service(2)
        awaitEvent("Server stream attached pid=2 boot=7 attach=2")

        assertEquals(0, count("Service replaced"))
    }

    @Test fun theSameServiceDeliveredAgainAttachesOnce() {
        val flow = MutableSharedFlow<IBinder?>(replay = 1, extraBufferCapacity = 8)
        follower(flow)
        val service = service(1)
        flow.tryEmit(service)
        awaitEvent("Server stream attached pid=1")

        flow.tryEmit(service)
        val next = service(2)
        flow.tryEmit(next)
        awaitEvent("Server stream attached pid=2")

        assertEquals(listOf("readInfo", "captureMetadata", "requestLease", "openStream", "releaseLease"),
            operations.callsFor(service).map { it.operation })
        assertEquals(2, count("Service binder arrived"))
    }

    @Test fun aFailedLeaseAndStreamLeaveTheFollowerFollowing() {
        follower()
        val broken = service(1)
        operations.grant = { binder, requested -> if (binder === broken) throw IllegalStateException("transaction failed") else requested }
        operations.open = { it !== broken }
        binders.value = broken
        awaitEvent("Server stream unavailable at ")

        assertTrue(events().contains("Debug logging failed at "))

        binders.value = service(2)
        awaitEvent("Server stream attached pid=2 boot=7 attach=2")
        assertTrue(events().contains("Debug logging granted for "))
    }

    @Test fun aRefusedLeaseIsNotedAsRefused() {
        follower()
        operations.grant = { _, _ -> throw SecurityException("setDebugLogging requires the manager") }
        binders.value = service(1)
        awaitEvent("Server stream attached pid=1")

        assertTrue(events().contains("Debug logging refused at "))
        assertTrue(operations.releases.isEmpty())
    }

    @Test fun aLeaseIsRenewedAtHalfItsGrantWithItsOwnToken() {
        follower()
        operations.grant = { _, _ -> 2_000L }
        val service = service(1)
        binders.value = service
        awaitEvent("Server stream attached pid=1")

        clocks.elapsedMs += 999
        Thread.sleep(200)
        assertEquals(1, requests(service))

        clocks.elapsedMs += 1
        eventually(timeoutMs = 1_000) { requests(service) == 2 }
        awaitEvent("Debug logging renewed for 2000ms at ")
        operations.leases.forEach {
            assertSame(service, it.binder)
            assertSame(operations.leases.first().token, it.token)
        }
    }

    @Test fun aSleepPastExpiryIsRenewedOnTheNextCheck() {
        follower()
        operations.grant = { _, _ -> 600_000L }
        val service = service(1)
        binders.value = service
        awaitEvent("Server stream attached pid=1")

        // Deep sleep: elapsed realtime jumps past the grant while the coroutine's own clock
        // barely moves, so only a check against elapsed realtime renews within the wait below.
        clocks.elapsedMs += 700_000
        eventually(timeoutMs = 1_000) { requests(service) == 2 }
    }

    @Test fun aLostServiceIsNoLongerRenewed() {
        follower()
        operations.grant = { _, _ -> 2_000L }
        val service = service(1)
        binders.value = service
        awaitEvent("Server stream attached pid=1")

        binders.value = null
        eventually { operations.releases.isNotEmpty() }
        clocks.elapsedMs += 60_000
        Thread.sleep(200)

        assertEquals(1, requests(service))
        assertEquals("releaseLease", operations.calls.last().operation)
    }

    @Test fun aRenewalThatIsNotGrantedEndsTheRenewals() {
        follower()
        grantInSequence(2_000L, 0L)
        val service = service(1)
        binders.value = service
        awaitEvent("Server stream attached pid=1")

        clocks.elapsedMs += 1_000
        awaitEvent("Debug logging renewal granted nothing at ")
        clocks.elapsedMs += 60_000
        Thread.sleep(200)

        assertEquals(2, requests(service))
    }

    @Test fun aRenewalWithoutAnAnswerEndsTheRenewals() {
        follower()
        grantInSequence(2_000L, null)
        val service = service(1)
        binders.value = service
        awaitEvent("Server stream attached pid=1")

        clocks.elapsedMs += 1_000
        awaitEvent("Debug logging renewal granted nothing at ")
        clocks.elapsedMs += 60_000
        Thread.sleep(200)

        assertEquals(2, requests(service))
    }

    @Test fun aRenewalThatFailsOnceIsRetried() {
        follower()
        grantInSequence(2_000L, IllegalStateException("transaction failed"), 2_000L)
        val service = service(1)
        binders.value = service
        awaitEvent("Server stream attached pid=1")

        clocks.elapsedMs += 1_000
        awaitEvent("Debug logging renewed for 2000ms at ")

        assertEquals(3, requests(service))
        assertFalse(events().contains("Debug logging renewal failed"))
        assertEquals(2, operations.leases.size)
        assertSame(operations.leases[0].token, operations.leases[1].token)
    }

    @Test fun aRenewalThatKeepsFailingGivesUp() {
        follower()
        val failure = IllegalStateException("transaction failed")
        grantInSequence(2_000L, failure, failure, failure, failure, failure, 2_000L)
        val service = service(1)
        binders.value = service
        awaitEvent("Server stream attached pid=1")

        clocks.elapsedMs += 1_000
        awaitEvent("Debug logging renewal failed at ")
        clocks.elapsedMs += 60_000
        Thread.sleep(200)

        assertEquals(6, requests(service))
    }

    @Test fun aReleaseWaitsForARenewalInFlight() = runBlocking {
        follower()
        val entered = CountDownLatch(1)
        val proceed = CountDownLatch(1)
        val next = java.util.concurrent.atomic.AtomicInteger()
        operations.grant = { _, _ ->
            if (next.getAndIncrement() == 1) {
                entered.countDown()
                proceed.await(5, TimeUnit.SECONDS)
            }
            2_000L
        }
        val service = service(1)
        binders.value = service
        awaitEvent("Server stream attached pid=1")
        try {
            clocks.elapsedMs += 1_000
            assertTrue(entered.await(5, TimeUnit.SECONDS))

            binders.value = null
            Thread.sleep(300)
            assertTrue(operations.releases.isEmpty())

            // Overdue again by the time the blocked request returns: it must not make another.
            clocks.elapsedMs += 60_000
            proceed.countDown()
            eventually { operations.releases.isNotEmpty() }
        } finally {
            proceed.countDown()
        }
        clocks.elapsedMs += 60_000
        Thread.sleep(200)

        assertEquals(2, requests(service))
        assertEquals(1, operations.releases.size)
        assertEquals("releaseLease", operations.calls.last().operation)
    }

    @Test fun aServiceWithoutDiagnosticsAttachesWithoutAStream() {
        follower()
        val service = service(null)
        binders.value = service

        awaitEvent("Server stream unavailable at ")
        assertTrue(events().contains("Service binder arrived attach=1 pid=unknown at "))
        assertEquals(listOf(File(directory, "server-attach-1-unknown.txt")), operations.metadata)
        assertTrue(operations.streams.isEmpty())
    }

    @Test fun everyOperationOfAnAttachUsesTheBinderItWasHanded() {
        follower()
        val first = service(1)
        val second = service(2)
        operations.onReadInfo = { if (it === first) binders.value = second }

        binders.value = first
        awaitEvent("Server stream attached pid=2 boot=7 attach=2")

        val attach = operations.calls.takeWhile { it.operation != "releaseLease" }
        assertEquals(listOf("readInfo", "captureMetadata", "requestLease", "openStream"), attach.map { it.operation })
        attach.forEach { assertSame(it.operation, first, it.binder) }
        assertSame(first, operations.releases.single().binder)
        assertSame(first, operations.streams[0].binder)
        assertTrue(File(directory, "server-attach-1-pid1.txt").isFile)
    }

    @Test fun aCancelDuringAnAttachReleasesWhatItAcquired() = runBlocking {
        val follower = follower()
        val opening = CountDownLatch(1)
        val proceed = CountDownLatch(1)
        operations.beforeOpenReturns = {
            opening.countDown()
            proceed.await()
        }
        val service = service(1)
        binders.value = service
        assertTrue(opening.await(5, TimeUnit.SECONDS))

        val cancelling = launch(Dispatchers.IO, start = CoroutineStart.UNDISPATCHED) { follower.cancelAndJoin() }
        proceed.countDown()
        cancelling.join()

        assertSame(operations.leases.single().token, operations.releases.single().token)
        assertTrue(operations.streams.single().isClosed)
        assertFalse(events().contains("Server stream attached"))

        binders.value = service(2)
        Thread.sleep(200)
        assertEquals(1, count("Service binder arrived"))
    }

    @Test fun aServiceThatDoesNotAnswerDetachesAndAttachesNothing() {
        follower()
        val service = service(1)
        binders.value = service
        awaitEvent("Server stream attached pid=1")
        val dead = object : Binder() {
            override fun pingBinder() = false
        }

        binders.value = dead
        awaitEvent("Service binder not answering at ")

        assertSame(service, operations.releases.single().binder)
        assertTrue(operations.streams.single().isClosed)
        assertTrue(operations.callsFor(dead).isEmpty())
        assertEquals(1, count("Service binder arrived"))
    }

    @Test fun aResumedRecordingContinuesTheAttachNumbering() {
        File(directory, "server-attach-3-pid9.txt").writeText("earlier process\n")
        follower()

        binders.value = service(10)
        awaitEvent("Server stream attached pid=10 boot=7 attach=4")
        assertTrue(File(directory, "server-attach-4-pid10.txt").isFile)
    }

    @Test fun anAttachIsAnchoredRightAfterItsArrival() {
        follower()
        binders.value = service(4321)
        awaitEvent("Server stream attached pid=4321 boot=7 attach=1")

        assertEquals(anchors.line("attach 1"), lineAfter("Service binder arrived attach=1 pid=4321 at "))
    }

    @Test fun aLossIsAnchoredRightAfterItIsNoted() {
        follower()
        binders.value = service(1)
        awaitEvent("Server stream attached pid=1")

        binders.value = null
        awaitEvent("Clock lost ")

        assertEquals(anchors.line("lost"), lineAfter("Service binder lost at "))
    }

    @Test fun aReplacementIsAnchoredRightAfterItIsNoted() {
        follower()
        binders.value = service(1)
        awaitEvent("Server stream attached pid=1")

        binders.value = service(2)
        awaitEvent("Server stream attached pid=2 boot=7 attach=2")

        assertEquals(anchors.line("replaced"), lineAfter("Service replaced at "))
        assertEquals(anchors.line("attach 2"), lineAfter("Service binder arrived attach=2 pid=2 at "))
    }
}

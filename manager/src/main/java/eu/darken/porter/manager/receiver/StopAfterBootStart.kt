package eu.darken.porter.manager.receiver

import android.content.Context
import android.os.IBinder
import androidx.annotation.VisibleForTesting
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.PorterSettings.Keys
import eu.darken.porter.manager.ServerBinder
import eu.darken.porter.manager.adb.PORTER_STOP_WAIT_MS
import eu.darken.porter.manager.adb.TCP_SWITCH_POLL_MS
import eu.darken.porter.manager.adb.UsbDebuggingOff
import eu.darken.porter.manager.adb.UsbDebuggingOffOutcome
import eu.darken.porter.manager.adb.awaitStopSettled
import eu.darken.porter.manager.adb.checkBeforeStop
import eu.darken.porter.manager.adb.turnOffAfterStop
import eu.darken.porter.manager.adb.usbDebuggingOffActive
import eu.darken.porter.manager.utils.PorterStateMachine
import eu.darken.porter.manager.worker.AdbStartWorker
import eu.darken.porter.manager.service.ServiceStatusRepository
import eu.darken.porter.manager.utils.LOGGER

/**
 * With [PorterSettings.stopAfterBootStart], stops Porter once the start after boot brought it up
 * over ADB on TCP, so a later start, as from automation, needs no Wi-Fi until the next restart.
 * A start over wireless debugging, as when the switch to TCP was skipped or failed, leaves it
 * running: stopped, nothing could start it again without Wi-Fi.
 */
internal object StopAfterBootStart {

    private val lock = Any()

    /** While a stop runs; an automation start then waits for it instead of finding the dying server. */
    private var stopping = false
    private var deferred = false

    /**
     * For an automation start: records it, and returns true when it waits for a stop under way,
     * which starts Porter again once the server is gone.
     */
    fun automationStart(context: Context): Boolean = synchronized(lock) {
        LastBootStart.startRequested(context)
        if (stopping) deferred = true
        stopping
    }

    /** For an automation stop: a start waiting for a stop under way is no longer wanted. */
    fun automationStop() = synchronized(lock) { deferred = false }

    /** Whether the work request [workId] stopped Porter: a run of it again must not start it. */
    fun stoppedBy(workId: UUID): Boolean =
        PorterSettings.bootPreferences.getString(Keys.KEY_STOP_AFTER_BOOT_WORK, null) == workId.toString()

    /**
     * For the ADB start [workId] whose launch [mark] brought a running server. Runs to the end even
     * when the work is stopped, and throws only that work's cancellation: the start it follows
     * succeeded either way.
     */
    suspend fun stopIfDue(context: Context, workId: UUID, mark: Any?, overTcp: Boolean) {
        try {
            withContext(NonCancellable) {
                val enabled = { PorterSettings.stopAfterBootStart && PorterSettings.adbTcpMode && PorterSettings.isStartOnBoot(context) }
                val server = { if (LastBootStart.startedBy(context, mark)) LastBootStart.startedServer else null }
                // Only a stop that is due waits for a user stop under way, or holds the next one up.
                val usbOff = if (overTcp && enabled() && server() != null && usbDebuggingOffActive()) UsbOffSteps<IBinder>(
                    checkBeforeStop = {
                        // As a user stop does, so Stop and Update cannot race the check.
                        PorterStateMachine.instance.set(PorterStateMachine.State.STOPPING)
                        checkBeforeStop(it)
                    },
                    turnOffAfterStop = {
                        if (!awaitStopSettled()) UsbDebuggingOffOutcome.FAILED
                        // This start is the one being stopped, not one coming.
                        else turnOffAfterStop(context, it, startPending = { AdbStartWorker.otherAttemptPending(context, except = workId, exceptForGood = true) })
                    },
                    report = { UsbDebuggingOff.reportUnattended(context, it) },
                ) else null
                val run: suspend () -> Boolean = { stopIfDue(
                    overTcp = overTcp,
                    enabled = enabled,
                    server = server,
                    requested = { LastBootStart.requested(context) },
                    held = { ServerBinder.binder.value === it },
                    claim = { PorterSettings.bootPreferences.edit().putString(Keys.KEY_STOP_AFTER_BOOT_WORK, workId.toString()).commit() },
                    stop = { ServiceStatusRepository.stop(it) },
                    alive = IBinder::isBinderAlive,
                    stopped = { LastBootStart.stoppedAfterStart(context) },
                    start = { PorterReceiverStarter.start(context) },
                    usbOff = usbOff,
                ) }
                if (usbOff != null) UsbDebuggingOff.exclusive(run) else run()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LOGGER.w(e, "Stop after the boot start")
        }
    }

    /** Returns whether [server] stopped. */
    @VisibleForTesting
    internal suspend fun <S : Any> stopIfDue(
        overTcp: Boolean,
        enabled: () -> Boolean,
        server: () -> S?,
        requested: () -> Boolean,
        held: (S) -> Boolean,
        claim: () -> Unit,
        stop: (S) -> Unit,
        alive: (S) -> Boolean,
        stopped: () -> Unit,
        start: () -> Unit,
        usbOff: UsbOffSteps<S>? = null,
        pause: suspend (Long) -> Unit = { delay(it) },
    ): Boolean {
        if (!overTcp || !enabled()) return false
        val target = server() ?: return false
        synchronized(lock) {
            if (requested()) {
                LOGGER.i("Not stopping Porter after the boot start: an automation start asked for it")
                return false
            }
            if (!held(target)) {
                LOGGER.i("Not stopping Porter after the boot start: another server replaced its own")
                return false
            }
            stopping = true
            deferred = false
        }
        var gone = false
        try {
            val skip = usbOff?.checkBeforeStop?.invoke(target)
            LOGGER.i("Stopping Porter after the boot start, as set")
            claim()
            stop(target)
            var waited = 0L
            while (alive(target) && waited < PORTER_STOP_WAIT_MS) {
                pause(TCP_SWITCH_POLL_MS)
                waited += TCP_SWITCH_POLL_MS
            }
            gone = !alive(target)
            if (gone) stopped() else LOGGER.w("Porter still runs after the stop that follows the boot start")
            when {
                usbOff == null -> Unit
                !gone -> usbOff.report(UsbDebuggingOffOutcome.FAILED)
                skip != null -> {
                    LOGGER.i("USB debugging off: skipped, %s", skip)
                    usbOff.report(skip)
                }
                else -> turnOffUnlessStartDeferred(usbOff, target)
            }
        } finally {
            val startAgain = synchronized(lock) {
                stopping = false
                deferred.also { deferred = false }
            }
            if (startAgain) {
                LOGGER.i("Starting Porter again for the automation start that came during the stop")
                start()
            }
        }
        return gone
    }

    /** Still inside the stop: an automation start from here on waits for it, then turns USB debugging on again. */
    private suspend fun <S : Any> turnOffUnlessStartDeferred(usbOff: UsbOffSteps<S>, target: S) {
        if (synchronized(lock) { deferred }) {
            LOGGER.i("USB debugging off: skipped, an automation start came during the stop")
            return
        }
        usbOff.report(usbOff.turnOffAfterStop(target))
    }
}

/** What turning USB debugging off adds to the stop after a boot start. */
internal class UsbOffSteps<S : Any>(
    val checkBeforeStop: suspend (S) -> UsbDebuggingOffOutcome?,
    val turnOffAfterStop: suspend (S) -> UsbDebuggingOffOutcome,
    val report: (UsbDebuggingOffOutcome) -> Unit,
)

package eu.darken.porter.manager.receiver

import android.content.Context
import android.os.IBinder
import android.os.SystemClock
import androidx.annotation.VisibleForTesting
import java.util.concurrent.atomic.AtomicReference
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.ServerBinder
import eu.darken.porter.manager.PorterSettings.Keys

/**
 * The most recent start after boot and how it ended. A boot start begins as [Outcome.TRYING], and
 * the first outcome reported during the same boot ends it; later ones change nothing.
 */
object LastBootStart {

    /** Stored by [code]; never rename one. */
    enum class Outcome(val code: String) {
        TRYING("trying"),

        /** The server arrived while a launch was marked: see [launched]. */
        STARTED("started"),

        /** [STARTED], then stopped by [StopAfterBootStart]. */
        STARTED_THEN_STOPPED("started_then_stopped"),
        STARTED_ELSEWHERE("started_elsewhere"),
        ROOT_UNAVAILABLE("root_unavailable"),

        /** The root command failed, or the server it launched never arrived. */
        ROOT_FAILED("root_failed"),

        /** No earlier start the boot start can repeat: none, or one over ADB it cannot repeat. */
        UNSUPPORTED("unsupported"),
        PERMISSION_MISSING("permission_missing"),
        PAIRING_REQUIRED("pairing_required"),
        CANCELLED("cancelled"),

        /** Ended from the app; a server that arrives within [TAKEOVER_WINDOW] still makes it [STARTED_ELSEWHERE]. */
        STOPPED("stopped"),
        SECONDARY_USER("secondary_user"),

        /** Read only: a [TRYING] left from an earlier boot. */
        INTERRUPTED("interrupted"),
        ;

        companion object {
            fun fromCode(code: String?): Outcome? = entries.firstOrNull { it.code == code }
        }
    }

    /**
     * [at] is the wall clock when [outcome] was reported, or when the boot start began while it
     * is [Outcome.TRYING]. [elapsed] is [SystemClock.elapsedRealtime] at the same moment: for
     * [Outcome.STARTED], how long after boot the server arrived. [boot] is the boot count, where
     * the device has one.
     */
    data class Record(val outcome: Outcome, val at: Long, val elapsed: Long, val boot: Int?)

    private val launch = AtomicReference<Any?>(null)

    /** The mark of the launch whose server ended this boot's start as [Outcome.STARTED], and that server. */
    private var endedBy: Any? = null
    private var endedByServer: IBinder? = null

    /** How long a start from the app that ended this one has to bring its server. */
    private const val TAKEOVER_WINDOW = 5 * 60_000L

    /**
     * Marks that a start is sending the command that launches the server, so the server that
     * arrives next counts as [Outcome.STARTED] rather than [Outcome.STARTED_ELSEWHERE]. Returns
     * the mark [launchFailed] takes back; a later launch's mark survives an earlier one's failure.
     */
    fun launched(): Any = Any().also { launch.set(it) }

    fun launchFailed(mark: Any?) {
        if (mark != null) launch.compareAndSet(mark, null)
    }

    val launching: Boolean get() = launch.get() != null

    /** For a start the app ended, whether or not it had sent its command. */
    fun abandonLaunch() = launch.set(null)

    /** Ends this boot's start for [server], which just arrived. */
    @Synchronized
    fun serverArrived(context: Context, server: IBinder? = ServerBinder.binder.value): Record? {
        val mark = launch.get()
        return resolve(context, if (mark != null) Outcome.STARTED else Outcome.STARTED_ELSEWHERE)
            ?.also {
                if (it.outcome == Outcome.STARTED) {
                    endedBy = mark
                    endedByServer = server
                }
            }
    }

    /**
     * Whether the server of the launch [mark] stands for ended this boot's start as
     * [Outcome.STARTED]. For a launch whose server runs: it reports the arrival itself, in case it
     * comes before the server's delivery does.
     */
    @Synchronized
    fun startedBy(context: Context, mark: Any?): Boolean {
        serverArrived(context)
        return mark != null && endedBy === mark
    }

    /** The server delivered when this boot's start ended as [Outcome.STARTED] in this process. */
    val startedServer: IBinder? @Synchronized get() = endedByServer

    /**
     * Notes that an automation start asked for the server during this boot, before or after this
     * boot's start began. counterpart: StopAfterBootStart
     */
    fun startRequested(context: Context) = startRequested(BootStart.bootCount(context), SystemClock.elapsedRealtime())

    @VisibleForTesting
    @Synchronized
    internal fun startRequested(boot: Int?, elapsed: Long) {
        val editor = PorterSettings.bootPreferences.edit().putLong(Keys.KEY_START_REQUESTED_ELAPSED, elapsed)
        if (boot != null) editor.putInt(Keys.KEY_START_REQUESTED_BOOT, boot) else editor.remove(Keys.KEY_START_REQUESTED_BOOT)
        editor.commit()
    }

    /** Whether [startRequested] was called during this boot. */
    fun requested(context: Context): Boolean = requested(BootStart.bootCount(context), SystemClock.elapsedRealtime())

    @VisibleForTesting
    @Synchronized
    internal fun requested(boot: Int?, elapsed: Long): Boolean {
        val prefs = PorterSettings.bootPreferences
        if (!prefs.contains(Keys.KEY_START_REQUESTED_ELAPSED)) return false
        val requestBoot = if (prefs.contains(Keys.KEY_START_REQUESTED_BOOT)) prefs.getInt(Keys.KEY_START_REQUESTED_BOOT, 0) else null
        return sameBoot(requestBoot, prefs.getLong(Keys.KEY_START_REQUESTED_ELAPSED, 0), boot, elapsed)
    }

    /** Turns this boot's [Outcome.STARTED] into [Outcome.STARTED_THEN_STOPPED], keeping when it started. */
    fun stoppedAfterStart(context: Context) = stoppedAfterStart(BootStart.bootCount(context), SystemClock.elapsedRealtime())

    @VisibleForTesting
    @Synchronized
    internal fun stoppedAfterStart(boot: Int?, elapsed: Long) {
        val current = read() ?: return
        if (current.outcome != Outcome.STARTED || !sameBoot(current, boot, elapsed)) return
        write(current.copy(outcome = Outcome.STARTED_THEN_STOPPED))
    }

    @VisibleForTesting
    @Synchronized
    internal fun resetLaunchForTest() {
        launch.set(null)
        endedBy = null
        endedByServer = null
    }

    /** Records that a start after boot begins now, replacing whatever an earlier boot left. */
    fun begin(context: Context) = begin(BootStart.bootCount(context), SystemClock.elapsedRealtime(), System.currentTimeMillis())

    @VisibleForTesting
    @Synchronized
    internal fun begin(boot: Int?, elapsed: Long, now: Long) {
        launch.set(null)
        endedBy = null
        endedByServer = null
        write(Record(Outcome.TRYING, now, elapsed, boot))
    }

    /**
     * Ends this boot's start with [outcome] if it is still [Outcome.TRYING], and returns the
     * record that ended it; null when there is no such start or something else ended it first.
     * Only [Outcome.STARTED_ELSEWHERE] follows an [Outcome.STOPPED], and only within [TAKEOVER_WINDOW].
     */
    fun resolve(context: Context, outcome: Outcome): Record? =
        resolve(outcome, BootStart.bootCount(context), SystemClock.elapsedRealtime(), System.currentTimeMillis())

    @VisibleForTesting
    @Synchronized
    internal fun resolve(outcome: Outcome, boot: Int?, elapsed: Long, now: Long): Record? {
        val current = read() ?: return null
        val open = current.outcome == Outcome.TRYING ||
            (current.outcome == Outcome.STOPPED && outcome == Outcome.STARTED_ELSEWHERE && elapsed - current.elapsed <= TAKEOVER_WINDOW)
        if (!open || !sameBoot(current, boot, elapsed)) return null
        return Record(outcome, now, elapsed, boot).also { write(it) }
    }

    /** The last boot start, with one still trying from an earlier boot shown as [Outcome.INTERRUPTED]. */
    fun shown(context: Context): Record? = shown(BootStart.bootCount(context), SystemClock.elapsedRealtime())

    @VisibleForTesting
    @Synchronized
    internal fun shown(boot: Int?, elapsed: Long): Record? {
        val record = read() ?: return null
        return if (record.outcome == Outcome.TRYING && !sameBoot(record, boot, elapsed)) record.copy(outcome = Outcome.INTERRUPTED)
        else record
    }

    /**
     * Without a boot count on both sides, a clock that has not gone back since the record is
     * taken to be the same boot; a reboot that reaches the same uptime again goes unnoticed.
     */
    private fun sameBoot(record: Record, boot: Int?, elapsed: Long) = sameBoot(record.boot, record.elapsed, boot, elapsed)

    private fun sameBoot(thenBoot: Int?, thenElapsed: Long, boot: Int?, elapsed: Long) =
        if (thenBoot != null && boot != null) thenBoot == boot else elapsed >= thenElapsed

    private fun read(): Record? {
        val prefs = PorterSettings.bootPreferences
        val outcome = Outcome.fromCode(prefs.getString(Keys.KEY_LAST_BOOT_START, null)) ?: return null
        return Record(
            outcome = outcome,
            at = prefs.getLong(Keys.KEY_LAST_BOOT_START_AT, 0),
            elapsed = prefs.getLong(Keys.KEY_LAST_BOOT_START_ELAPSED, 0),
            boot = if (prefs.contains(Keys.KEY_LAST_BOOT_START_BOOT)) prefs.getInt(Keys.KEY_LAST_BOOT_START_BOOT, 0) else null,
        )
    }

    /** Committed: a process ended right after a boot start's outcome must not lose it. */
    private fun write(record: Record) {
        val editor = PorterSettings.bootPreferences.edit()
            .putString(Keys.KEY_LAST_BOOT_START, record.outcome.code)
            .putLong(Keys.KEY_LAST_BOOT_START_AT, record.at)
            .putLong(Keys.KEY_LAST_BOOT_START_ELAPSED, record.elapsed)
        if (record.boot != null) editor.putInt(Keys.KEY_LAST_BOOT_START_BOOT, record.boot)
        else editor.remove(Keys.KEY_LAST_BOOT_START_BOOT)
        editor.commit()
    }
}

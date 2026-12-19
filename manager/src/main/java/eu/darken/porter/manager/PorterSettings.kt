package eu.darken.porter.manager

import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Resources
import android.os.Build
import androidx.annotation.VisibleForTesting
import androidx.appcompat.app.AppCompatDelegate
import eu.darken.porter.manager.adb.AdbTcpPortChoice
import eu.darken.porter.manager.adb.isValidAdbTcpPort
import eu.darken.porter.manager.receiver.BootCompleteReceiver
import eu.darken.porter.manager.service.WatchdogService
import eu.darken.porter.manager.updater.UpdateChannel
import eu.darken.porter.manager.utils.EmptySharedPreferencesImpl
import eu.darken.porter.manager.utils.Token
import java.util.Locale

object PorterSettings {

    const val NAME = "settings"

    /**
     * Backup inclusion is per file, not per key, so anything a restore could use has to live
     * outside the [NAME] file that the rules carry. Pinned by `BackupRulesTest`.
     */
    const val SECRETS_NAME = "secrets"

    /** Refusals from the permission prompt, by uid; device-specific, so outside [NAME] too. */
    const val REFUSALS_NAME = "refusals"

    /** The boot that needs no start-on-boot any more, and how the last one went; device-specific, so outside [NAME] too. */
    const val BOOT_NAME = "boot"

    /** Update check timestamps and the cached release; device-specific, so outside [NAME] too. */
    const val UPDATER_NAME = "updater"

    const val SCHEMA_VERSION = 1

    /** The port [adbTcpMode] switches adbd to unless the user picks another; unrelated to [tcpPort]. */
    const val ADB_TCP_MODE_DEFAULT_PORT = 5555

    object Keys {
        const val KEY_SCHEMA_VERSION = "schema_version"
        const val KEY_START_ON_BOOT = "start_on_boot"
        const val KEY_WATCHDOG = "watchdog"
        const val KEY_AUTO_UPDATE_SERVICE = "auto_update_service"
        const val KEY_WIRELESS_DEBUGGING_OFF = "wireless_debugging_off"
        const val KEY_USB_DEBUGGING_OFF_AT_STOP = "usb_debugging_off_at_stop"
        const val KEY_ADB_TCP_MODE = "adb_tcp_mode"
        const val KEY_ADB_TCP_PORT_CHOICE = "adb_tcp_port_choice"
        const val KEY_ADB_TCP_CUSTOM_PORT = "adb_tcp_custom_port"
        const val KEY_TCP_PORT = "tcp_port"
        const val KEY_THEME_STYLE = "theme_style"
        const val KEY_THEME_COLOR = "theme_color"
        const val KEY_NIGHT_MODE = "night_mode"
        const val KEY_LEGACY_PAIRING = "legacy_pairing"
        const val KEY_LAUNCH_MODE = "mode"
        const val KEY_AUTH_TOKEN = "auth_token"
        const val KEY_STARTED_BOOT = "started_boot"
        const val KEY_LAST_BOOT_START = "last_boot_start"
        const val KEY_LAST_BOOT_START_AT = "last_boot_start_at"
        const val KEY_LAST_BOOT_START_ELAPSED = "last_boot_start_elapsed"
        const val KEY_LAST_BOOT_START_BOOT = "last_boot_start_boot"
        const val KEY_START_REQUESTED_BOOT = "start_requested_boot"
        const val KEY_START_REQUESTED_ELAPSED = "start_requested_elapsed"
        const val KEY_STOP_AFTER_BOOT_WORK = "stop_after_boot_work"
        const val KEY_STOP_AFTER_BOOT_START = "stop_after_boot_start"
        const val KEY_SHIZUKU_NOTICE_BOOT = "shizuku_notice_boot"
        const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        const val KEY_UPDATE_CHECK = "update_check"
        const val KEY_UPDATE_CHANNEL = "update_channel"
    }

    private var storage: SharedPreferences? = null
    private var secretStorage: SharedPreferences? = null
    private var refusalStorage: SharedPreferences? = null
    private var bootStorage: SharedPreferences? = null
    private var updaterStorage: SharedPreferences? = null

    val preferences: SharedPreferences
        get() = checkNotNull(storage) { "PorterSettings.initialize was not called" }

    val updaterPreferences: SharedPreferences
        get() = checkNotNull(updaterStorage) { "PorterSettings.initialize was not called" }

    /** The [BOOT_NAME] file. */
    val bootPreferences: SharedPreferences
        get() = checkNotNull(bootStorage) { "PorterSettings.initialize was not called" }

    private val secrets: SharedPreferences
        get() = checkNotNull(secretStorage) { "PorterSettings.initialize was not called" }

    private fun getSettingsStorageContext(context: Context): Context {
        val storageContext = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            context.createDeviceProtectedStorageContext()
        } else {
            context
        }

        return object : ContextWrapper(storageContext) {
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = try {
                super.getSharedPreferences(name, mode)
            } catch (e: IllegalStateException) {
                // SharedPreferences in credential encrypted storage are not available until after user is unlocked
                EmptySharedPreferencesImpl()
            }
        }
    }

    fun initialize(context: Context) {
        if (storage != null) return
        val storageContext = getSettingsStorageContext(context)
        val preferences = storageContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        storage = preferences
        secretStorage = storageContext.getSharedPreferences(SECRETS_NAME, Context.MODE_PRIVATE)
        refusalStorage = storageContext.getSharedPreferences(REFUSALS_NAME, Context.MODE_PRIVATE)
        bootStorage = storageContext.getSharedPreferences(BOOT_NAME, Context.MODE_PRIVATE)
        updaterStorage = storageContext.getSharedPreferences(UPDATER_NAME, Context.MODE_PRIVATE)
        migrate(preferences)
    }

    private fun migrate(preferences: SharedPreferences) {
        val stored = preferences.getInt(Keys.KEY_SCHEMA_VERSION, 0)
        if (stored >= SCHEMA_VERSION) return
        for (from in stored until SCHEMA_VERSION) {
            when (from) {
                0 -> Unit
            }
        }
        preferences.edit().putInt(Keys.KEY_SCHEMA_VERSION, SCHEMA_VERSION).apply()
    }

    /** Forgets the storage, so a test can initialize against a cleared one. */
    @VisibleForTesting
    internal fun resetForTest() {
        storage = null
        secretStorage = null
        refusalStorage = null
        bootStorage = null
        updaterStorage = null
    }

    /**
     * Records the user's answer to a prompt for [uid], and reports whether a refusal repeats one
     * given since the uid was last allowed. The repeat is the one that is remembered, as Android does
     * for its own runtime permissions, and it starts the count over.
     */
    fun noteAnswer(uid: Int, allowed: Boolean): Boolean {
        val refusals = checkNotNull(refusalStorage) { "PorterSettings.initialize was not called" }
        val key = uid.toString()
        if (allowed) {
            refusals.edit().remove(key).apply()
            return false
        }
        val repeated = refusals.getBoolean(key, false)
        refusals.edit().putBoolean(key, !repeated).apply()
        return repeated
    }

    /**
     * Marks [bootCount] as needing no start-on-boot, and reports whether it did until now.
     * Committed rather than applied: a process killed before the write lands would start that
     * boot a second time.
     */
    @Synchronized
    fun claimBoot(bootCount: Int): Boolean {
        val boots = checkNotNull(bootStorage) { "PorterSettings.initialize was not called" }
        if (boots.contains(Keys.KEY_STARTED_BOOT) && boots.getInt(Keys.KEY_STARTED_BOOT, 0) == bootCount) return false
        boots.edit().putInt(Keys.KEY_STARTED_BOOT, bootCount).commit()
        return true
    }

    /** Marks [bootCount] as told of a skipped switch to TCP, and reports whether it was not yet; committed as in [claimBoot]. */
    @Synchronized
    fun claimShizukuNoticeBoot(bootCount: Int): Boolean {
        val boots = checkNotNull(bootStorage) { "PorterSettings.initialize was not called" }
        if (boots.contains(Keys.KEY_SHIZUKU_NOTICE_BOOT) && boots.getInt(Keys.KEY_SHIZUKU_NOTICE_BOOT, 0) == bootCount) return false
        boots.edit().putInt(Keys.KEY_SHIZUKU_NOTICE_BOOT, bootCount).commit()
        return true
    }

    /** How the service was last started, stored as the code the Java constants used. */
    enum class LaunchMethod(val code: Int) {
        UNKNOWN(-1),
        ROOT(0),
        ADB(1),
        ;

        companion object {
            fun fromCode(code: Int): LaunchMethod = entries.firstOrNull { it.code == code } ?: UNKNOWN
        }
    }

    var lastLaunchMode: LaunchMethod
        get() = LaunchMethod.fromCode(preferences.getInt(Keys.KEY_LAUNCH_MODE, LaunchMethod.UNKNOWN.code))
        set(method) = preferences.edit().putInt(Keys.KEY_LAUNCH_MODE, method.code).apply()

    /** The stored token, generated and stored on first use. */
    val authToken: String
        get() = secrets.getString(Keys.KEY_AUTH_TOKEN, null)?.takeIf { it.isNotEmpty() } ?: generateAuthToken()

    fun generateAuthToken(): String {
        val token = Token.generateToken()
        secrets.edit().putString(Keys.KEY_AUTH_TOKEN, token).apply()
        return token
    }

    fun isStartOnBoot(context: Context): Boolean {
        val bootCompleteReceiver = ComponentName(context.packageName, BootCompleteReceiver::class.java.name)
        val state = context.packageManager.getComponentEnabledSetting(bootCompleteReceiver)
        return state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    }

    /**
     * Blocking: SYNCHRONOUS makes the platform write package-restrictions.xml before returning,
     * which is the point of passing it. Call it off the main thread.
     *
     * Without that flag the write is scheduled, and a reboot soon after the user made the choice
     * comes back with the receiver at its manifest default of disabled. The flag arrived in API
     * 30, so below that the window is still open and nothing here can close it.
     */
    fun setStartOnBoot(context: Context, enable: Boolean) {
        val bootCompleteReceiver = ComponentName(context.packageName, BootCompleteReceiver::class.java.name)
        var flags = PackageManager.DONT_KILL_APP
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) flags = flags or PackageManager.SYNCHRONOUS
        context.packageManager.setComponentEnabledSetting(
            bootCompleteReceiver,
            if (enable) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            flags,
        )
        preferences.edit().putBoolean(Keys.KEY_START_ON_BOOT, enable).apply()
    }

    val watchdog: Boolean
        get() = preferences.getBoolean(Keys.KEY_WATCHDOG, false)

    val autoUpdateService: Boolean
        get() = preferences.getBoolean(Keys.KEY_AUTO_UPDATE_SERVICE, false)

    val wirelessDebuggingOff: Boolean
        get() = preferences.getBoolean(Keys.KEY_WIRELESS_DEBUGGING_OFF, false)

    fun setWirelessDebuggingOff(enable: Boolean) {
        preferences.edit().putBoolean(Keys.KEY_WIRELESS_DEBUGGING_OFF, enable).apply()
    }

    val usbDebuggingOffAtStop: Boolean
        get() = preferences.getBoolean(Keys.KEY_USB_DEBUGGING_OFF_AT_STOP, false)

    fun setUsbDebuggingOffAtStop(enable: Boolean) {
        preferences.edit().putBoolean(Keys.KEY_USB_DEBUGGING_OFF_AT_STOP, enable).apply()
    }

    val adbTcpMode: Boolean
        get() = preferences.getBoolean(Keys.KEY_ADB_TCP_MODE, false)

    fun setAdbTcpMode(enable: Boolean) {
        preferences.edit().putBoolean(Keys.KEY_ADB_TCP_MODE, enable).apply()
    }

    val stopAfterBootStart: Boolean
        get() = preferences.getBoolean(Keys.KEY_STOP_AFTER_BOOT_START, false)

    fun setStopAfterBootStart(enable: Boolean) {
        preferences.edit().putBoolean(Keys.KEY_STOP_AFTER_BOOT_START, enable).apply()
    }

    val adbTcpPortChoice: AdbTcpPortChoice
        get() = AdbTcpPortChoice.fromKey(preferences.getString(Keys.KEY_ADB_TCP_PORT_CHOICE, null))

    fun setAdbTcpPortChoice(choice: AdbTcpPortChoice) {
        preferences.edit().putString(Keys.KEY_ADB_TCP_PORT_CHOICE, choice.key).apply()
    }

    /** The last valid port entered for [AdbTcpPortChoice.CUSTOM], null before there is one. */
    val adbTcpCustomPort: Int?
        get() = preferences.getInt(Keys.KEY_ADB_TCP_CUSTOM_PORT, 0).takeIf { isValidAdbTcpPort(it) }

    fun setAdbTcpCustomPort(port: Int) {
        require(isValidAdbTcpPort(port)) { "Invalid ADB TCP port $port" }
        preferences.edit().putInt(Keys.KEY_ADB_TCP_CUSTOM_PORT, port).apply()
    }

    val isWatchdogRunning: Boolean
        get() = WatchdogService.isRunning()

    fun setWatchdog(context: Context, enable: Boolean) {
        if (enable) {
            WatchdogService.start(context)
        } else {
            WatchdogService.stop(context)
        }
        setWatchdogPreference(enable)
    }

    fun setWatchdogPreference(enable: Boolean) {
        preferences.edit().putBoolean(Keys.KEY_WATCHDOG, enable).apply()
    }

    val tcpPort: Int
        get() = preferences.getString(Keys.KEY_TCP_PORT, "5555")?.toIntOrNull() ?: 5555

    fun setTcpPort(port: Int?) {
        if (port != null) {
            preferences.edit().putString(Keys.KEY_TCP_PORT, port.toString()).apply()
        } else {
            preferences.edit().remove(Keys.KEY_TCP_PORT).apply()
        }
    }

    /** Null until the user chooses; the default depends on the build and how it was installed. */
    var updateCheck: Boolean?
        get() = if (preferences.contains(Keys.KEY_UPDATE_CHECK)) preferences.getBoolean(Keys.KEY_UPDATE_CHECK, false) else null
        set(value) {
            val editor = preferences.edit()
            if (value == null) editor.remove(Keys.KEY_UPDATE_CHECK) else editor.putBoolean(Keys.KEY_UPDATE_CHECK, value)
            editor.apply()
        }

    /** Null until the user chooses; the default follows the installed version. */
    var updateChannel: UpdateChannel?
        get() = UpdateChannel.fromKey(preferences.getString(Keys.KEY_UPDATE_CHANNEL, null))
        set(value) = preferences.edit().putString(Keys.KEY_UPDATE_CHANNEL, value?.key).apply()

    val legacyPairing: Boolean
        get() = preferences.getBoolean(Keys.KEY_LEGACY_PAIRING, false)

    val onboardingCompleted: Boolean
        get() = preferences.getBoolean(Keys.KEY_ONBOARDING_COMPLETED, false)

    fun markOnboardingCompleted(): Boolean {
        val saved = preferences.edit().putBoolean(Keys.KEY_ONBOARDING_COMPLETED, true).commit()
        if (!saved) preferences.edit().remove(Keys.KEY_ONBOARDING_COMPLETED).apply()
        return saved
    }

    @get:AppCompatDelegate.NightMode
    val nightMode: Int
        get() = preferences.getInt(Keys.KEY_NIGHT_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)

    val locale: Locale
        get() = Resources.getSystem().configuration.locales.get(0)
}

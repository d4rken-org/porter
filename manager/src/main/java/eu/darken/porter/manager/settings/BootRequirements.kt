package eu.darken.porter.manager.settings

import android.Manifest.permission.WRITE_SECURE_SETTINGS
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import eu.darken.porter.manager.NotificationChannels
import eu.darken.porter.manager.PorterSettings
import eu.darken.porter.manager.PorterSettings.LaunchMethod
import eu.darken.porter.manager.utils.EnvironmentUtils
import eu.darken.porter.manager.utils.NotificationAlerts
import eu.darken.porter.manager.utils.SettingsHelper
import eu.darken.porter.manager.utils.UserHandleCompat

/** What a start after boot needs, for start on boot alone. counterpart: PorterReceiverStarter.start */
internal data class BootRequirements(
    /** `null` while the root probe runs. */
    val platform: Boolean?,
    val primaryUser: Boolean,
    val startedOnce: StartedOnce,
    /** `null` where it is not checked: on a TV. */
    val batteryOk: Boolean?,
    val notificationsOk: Boolean,
    /** Root starts report nothing through notifications. */
    val notificationsApply: Boolean,
    /** The last start went over wireless debugging, which needs Wi-Fi after a reboot. */
    val waitsForWifi: Boolean,
) {
    enum class StartedOnce { MET, NEVER, PERMISSION_MISSING, ADB_UNSUPPORTED }

    /** Where the settings_start_on_boot_bug note applies. */
    fun networkNoteShown(isTelevision: Boolean, sdkInt: Int) = waitsForWifi && !isTelevision && sdkInt in 30..32

    /** Unmet requirements, plus blocked notifications for starts that report through them. */
    val attention: Int
        get() = listOf(
            platform == false, !primaryUser, startedOnce != StartedOnce.MET, batteryOk == false,
            notificationsApply && !notificationsOk,
        ).count { it }

    companion object {
        fun from(
            canBoot: Boolean?,
            userId: Int,
            lastLaunchMode: LaunchMethod,
            canWriteSecureSettings: Boolean,
            isTelevision: Boolean,
            ignoringBatteryOptimizations: Boolean,
            canAlert: Boolean,
            sdkInt: Int,
            tlsSupported: Boolean,
            adbTcpPort: Int,
        ) = BootRequirements(
            platform = canBoot,
            primaryUser = userId == 0,
            startedOnce = when {
                lastLaunchMode == LaunchMethod.UNKNOWN -> StartedOnce.NEVER
                lastLaunchMode == LaunchMethod.ADB && !(sdkInt >= 30 || isTelevision || adbTcpPort > 0) -> StartedOnce.ADB_UNSUPPORTED
                lastLaunchMode == LaunchMethod.ADB && !canWriteSecureSettings -> StartedOnce.PERMISSION_MISSING
                else -> StartedOnce.MET
            },
            batteryOk = if (isTelevision) null else ignoringBatteryOptimizations,
            notificationsOk = canAlert,
            notificationsApply = lastLaunchMode != LaunchMethod.ROOT,
            waitsForWifi = lastLaunchMode == LaunchMethod.ADB && tlsSupported,
        )

        fun of(context: Context, canBoot: Boolean?) = from(
            canBoot = canBoot,
            userId = UserHandleCompat.myUserId(),
            lastLaunchMode = PorterSettings.lastLaunchMode,
            canWriteSecureSettings = context.checkSelfPermission(WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED,
            isTelevision = EnvironmentUtils.isTelevision(),
            ignoringBatteryOptimizations = SettingsHelper.isIgnoringBatteryOptimizations(context),
            canAlert = NotificationAlerts.canAlert(context, NotificationChannels.ADB_START),
            sdkInt = Build.VERSION.SDK_INT,
            tlsSupported = EnvironmentUtils.isTlsSupported(),
            adbTcpPort = EnvironmentUtils.getAdbTcpPort(),
        )
    }
}

/** Turning start on boot off is never blocked; turning it on needs a capable device and the primary user. */
internal fun startOnBootSwitchEnabled(checked: Boolean, canBoot: Boolean?, primaryUser: Boolean, busy: Boolean) =
    !busy && (checked || (canBoot == true && primaryUser))

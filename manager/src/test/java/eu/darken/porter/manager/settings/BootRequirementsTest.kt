package eu.darken.porter.manager.settings

import eu.darken.porter.manager.PorterSettings.LaunchMethod
import eu.darken.porter.manager.settings.BootRequirements.StartedOnce
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BootRequirementsTest {

    private fun requirements(
        canBoot: Boolean? = true,
        userId: Int = 0,
        lastLaunchMode: LaunchMethod = LaunchMethod.ADB,
        canWriteSecureSettings: Boolean = true,
        isTelevision: Boolean = false,
        ignoringBatteryOptimizations: Boolean = true,
        canAlert: Boolean = true,
        sdkInt: Int = 34,
        tlsSupported: Boolean = true,
        adbTcpPort: Int = -1,
    ) = BootRequirements.from(
        canBoot = canBoot, userId = userId, lastLaunchMode = lastLaunchMode,
        canWriteSecureSettings = canWriteSecureSettings, isTelevision = isTelevision,
        ignoringBatteryOptimizations = ignoringBatteryOptimizations, canAlert = canAlert,
        sdkInt = sdkInt, tlsSupported = tlsSupported, adbTcpPort = adbTcpPort,
    )

    @Test fun aWorkingSetupNeedsNoAttention() {
        assertEquals(0, requirements().attention)
    }

    @Test fun porterThatNeverStartedCannotStartAfterBoot() {
        val r = requirements(lastLaunchMode = LaunchMethod.UNKNOWN)
        assertEquals(StartedOnce.NEVER, r.startedOnce)
        assertEquals(1, r.attention)
        assertFalse("nothing is known about Wi-Fi yet", r.waitsForWifi)
    }

    @Test fun anAdbStartWithoutTheSecureSettingsPermissionIsNotReady() {
        assertEquals(StartedOnce.PERMISSION_MISSING, requirements(canWriteSecureSettings = false).startedOnce)
    }

    /** A rooted Android 9 phone last started from a computer: boot start cannot repeat that. */
    @Test fun anAdbStartBelowAndroid11WithoutATcpPortCannotBeRepeated() {
        val r = requirements(sdkInt = 28, tlsSupported = false)
        assertEquals(StartedOnce.ADB_UNSUPPORTED, r.startedOnce)
        assertEquals(true, r.platform)
        assertEquals(1, r.attention)
    }

    @Test fun anAdbStartBelowAndroid11OverATcpPortCanBeRepeatedWithoutRoot() {
        val r = requirements(canBoot = false, sdkInt = 28, tlsSupported = false, adbTcpPort = 5555)
        assertEquals(StartedOnce.MET, r.startedOnce)
        assertEquals(false, r.platform)
    }

    @Test fun anAdbStartOnAnOldTelevisionCanBeRepeated() {
        val r = requirements(sdkInt = 28, isTelevision = true, tlsSupported = false)
        assertEquals(StartedOnce.MET, r.startedOnce)
        assertFalse("a fixed TCP port needs no Wi-Fi wait", r.waitsForWifi)
    }

    @Test fun aRootStartNeedsNoSecureSettingsPermissionNoWifiAndNoNotifications() {
        val r = requirements(lastLaunchMode = LaunchMethod.ROOT, canWriteSecureSettings = false, canAlert = false)
        assertEquals(StartedOnce.MET, r.startedOnce)
        assertFalse(r.waitsForWifi)
        assertFalse(r.notificationsApply)
        assertEquals(0, r.attention)
    }

    @Test fun anAdbStartWaitsForWifi() {
        assertTrue(requirements().waitsForWifi)
    }

    @Test fun aTelevisionDoesNotCheckBatteryOptimization() {
        val r = requirements(isTelevision = true, ignoringBatteryOptimizations = false)
        assertNull(r.batteryOk)
        assertEquals(0, r.attention)
    }

    @Test fun batteryOptimizationNeedsAttention() {
        assertEquals(1, requirements(ignoringBatteryOptimizations = false).attention)
    }

    @Test fun blockedNotificationsNeedAttentionForAdbStarts() {
        assertEquals(1, requirements(canAlert = false).attention)
    }

    @Test fun aSecondaryUserNeedsAttention() {
        val r = requirements(userId = 10)
        assertFalse(r.primaryUser)
        assertEquals(1, r.attention)
    }

    @Test fun aPendingRootProbeIsNeitherMetNorMissing() {
        val r = requirements(canBoot = null)
        assertNull(r.platform)
        assertEquals(0, r.attention)
    }

    @Test fun everyMissingRequirementCounts() {
        val r = requirements(canBoot = false, userId = 10, lastLaunchMode = LaunchMethod.UNKNOWN,
            ignoringBatteryOptimizations = false, canAlert = false)
        assertEquals(5, r.attention)
    }

    @Test fun theNetworkNoteIsForWirelessStartsOnAndroid11And12Phones() {
        assertTrue(requirements(sdkInt = 31).networkNoteShown(isTelevision = false, sdkInt = 31))
        assertFalse(requirements(sdkInt = 33).networkNoteShown(isTelevision = false, sdkInt = 33))
        assertFalse(requirements(sdkInt = 31).networkNoteShown(isTelevision = true, sdkInt = 31))
        assertFalse(requirements(lastLaunchMode = LaunchMethod.ROOT, sdkInt = 31).networkNoteShown(isTelevision = false, sdkInt = 31))
    }

    @Test fun turningStartOnBootOffIsNeverBlocked() {
        assertTrue(startOnBootSwitchEnabled(checked = true, canBoot = false, primaryUser = false, busy = false))
        assertFalse(startOnBootSwitchEnabled(checked = true, canBoot = true, primaryUser = true, busy = true))
    }

    @Test fun turningStartOnBootOnNeedsACapableDeviceAndThePrimaryUser() {
        assertTrue(startOnBootSwitchEnabled(checked = false, canBoot = true, primaryUser = true, busy = false))
        assertFalse(startOnBootSwitchEnabled(checked = false, canBoot = null, primaryUser = true, busy = false))
        assertFalse(startOnBootSwitchEnabled(checked = false, canBoot = false, primaryUser = true, busy = false))
        assertFalse(startOnBootSwitchEnabled(checked = false, canBoot = true, primaryUser = false, busy = false))
    }
}

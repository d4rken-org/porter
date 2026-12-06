package eu.darken.porter.manager.adb

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShizukuSkipNoticeTest {
    @Test fun aBootNotYetNotifiedNotifies() {
        assertTrue(shouldNotifyShizukuSkip(bootCount = 5, lastNotifiedBoot = -1))
        assertTrue(shouldNotifyShizukuSkip(bootCount = 6, lastNotifiedBoot = 5))
    }

    @Test fun theNotifiedBootDoesNotNotifyAgain() {
        assertFalse(shouldNotifyShizukuSkip(bootCount = 5, lastNotifiedBoot = 5))
    }

    @Test fun anUnknownBootCountAlwaysNotifies() {
        assertTrue(shouldNotifyShizukuSkip(bootCount = -1, lastNotifiedBoot = -1))
        assertTrue(shouldNotifyShizukuSkip(bootCount = -1, lastNotifiedBoot = 5))
    }
}

package com.ng.keepawake

import com.ng.keepawake.service.ForegroundAppTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ForegroundAppTrackerTest {
    @Test fun backgroundingSelectedPackageClearsForeground() {
        val tracker = ForegroundAppTracker()
        tracker.onForeground("com.example.reader")
        assertEquals("com.example.reader", tracker.foregroundPackage)

        tracker.onBackground("com.example.reader")
        assertNull(tracker.foregroundPackage)
    }

    @Test fun switchingPackagesKeepsNewForegroundPackage() {
        val tracker = ForegroundAppTracker()
        tracker.onForeground("com.example.reader")
        tracker.onBackground("com.example.reader")
        tracker.onForeground("com.example.browser")
        tracker.onBackground("com.example.reader")

        assertEquals("com.example.browser", tracker.foregroundPackage)
    }

    @Test fun unrelatedBackgroundEventDoesNotClearCurrentPackage() {
        val tracker = ForegroundAppTracker()
        tracker.onForeground("com.example.reader")
        tracker.onBackground("com.example.music")

        assertEquals("com.example.reader", tracker.foregroundPackage)
    }
}

package com.ng.keepawake

import org.junit.Assert.assertEquals
import org.junit.Test

class ScaffoldTest {
    @Test fun applicationIdIsStable() {
        assertEquals("com.ng.keepawake", BuildConfig.APPLICATION_ID)
    }
}

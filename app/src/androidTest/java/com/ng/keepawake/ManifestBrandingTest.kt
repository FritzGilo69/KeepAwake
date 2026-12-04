package com.ng.keepawake

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ManifestBrandingTest {
    @Test fun applicationLabelAndLauncherIconsAreDeclared() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val info = context.packageManager.getApplicationInfo(context.packageName, 0)
        assertEquals("NG_KeepAwake", context.packageManager.getApplicationLabel(info).toString())
        assertNotEquals(0, info.icon)
        val roundIconRes = context.resources.getIdentifier("ic_launcher_round", "mipmap", context.packageName)
        assertNotEquals(0, roundIconRes)
        assertNotNull(context.getDrawable(info.icon))
        assertNotNull(context.getDrawable(roundIconRes))
    }
}

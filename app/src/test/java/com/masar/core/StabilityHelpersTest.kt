package com.masar.core

import android.app.ApplicationExitInfo
import com.masar.core.crash.CrashLog
import com.masar.core.power.BackgroundRestrictions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StabilityHelpersTest {

    @Test
    fun `abnormal exits are logged, normal ones are not`() {
        assertEquals("appli figée (ANR)", CrashLog.exitLabel(ApplicationExitInfo.REASON_ANR))
        assertEquals("tuée par le système", CrashLog.exitLabel(ApplicationExitInfo.REASON_SIGNALED))
        assertEquals("mémoire saturée", CrashLog.exitLabel(ApplicationExitInfo.REASON_LOW_MEMORY))
        assertNull(CrashLog.exitLabel(ApplicationExitInfo.REASON_EXIT_SELF))
        assertNull(CrashLog.exitLabel(ApplicationExitInfo.REASON_USER_REQUESTED))
        assertNull(CrashLog.exitLabel(ApplicationExitInfo.REASON_PACKAGE_UPDATED))
    }

    @Test
    fun `aggressive manufacturers are recognised`() {
        assertTrue(BackgroundRestrictions.isAggressive("samsung"))
        assertTrue(BackgroundRestrictions.isAggressive(" Xiaomi "))
        assertFalse(BackgroundRestrictions.isAggressive("Google"))
        assertFalse(BackgroundRestrictions.isAggressive(null))
    }
}

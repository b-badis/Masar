package com.masar.crash

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.masar.core.crash.CrashLog
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = android.app.Application::class)
class CrashReportTest {

    @Test
    fun `a crash is offered once at the next launch`() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        try {
            Thread.setDefaultUncaughtExceptionHandler { _, _ -> }
            CrashLog.install(context)
            Thread.getDefaultUncaughtExceptionHandler()!!.uncaughtException(
                Thread.currentThread(),
                IllegalStateException("panne de test"),
            )
            val report = CrashLog.pending(context)
            assertTrue(report!!.contains("panne de test"))
            CrashLog.dismissPending(context)
            assertNull(CrashLog.pending(context))
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previous)
        }
    }
}

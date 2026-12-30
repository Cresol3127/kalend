package de.cresol.calendula

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.awt.HeadlessException

class CrashReporterTest {
    @Test
    fun `isReportableCrash ignores direct and wrapped HeadlessException`() {
        assertFalse(CrashReporter.isReportableCrash(HeadlessException("No X11 DISPLAY")))
        assertFalse(
            CrashReporter.isReportableCrash(
                RuntimeException("wrapped", HeadlessException("No X11 DISPLAY")),
            ),
        )
        assertTrue(CrashReporter.isReportableCrash(IllegalStateException("real bug")))
    }
}

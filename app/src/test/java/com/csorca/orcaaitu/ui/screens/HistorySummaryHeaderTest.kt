package com.csorca.orcaaitu.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class HistorySummaryHeaderTest {

    @Test
    fun `formatSummaryCardHeader strips shift prefix and session bracket suffix cleanly`() {
        assertEquals("06:00 – 02/12", formatSummaryCardHeader("Ca: 06:00 - 02/12 [Phiên chính]"))
        assertEquals("18:30 – 03/12", formatSummaryCardHeader("ca: 18:30 - 03/12 [Sếp Tuấn]"))
        assertEquals("12:00 – 03/12", formatSummaryCardHeader("12:00 - 03/12"))
        assertEquals("Tức thì – 03/12", formatSummaryCardHeader("Tức thì - 03/12 [Dự án]"))
    }

    @Test
    fun `formatSummaryCardHeader handles whitespace or single tokens without throwing`() {
        assertEquals("", formatSummaryCardHeader("   "))
        assertEquals("09:15", formatSummaryCardHeader("Ca: 09:15"))
    }

    @Test
    fun `resolveSummaryHour parses shift hours cleanly and classifies daytime vs night icons`() {
        val vnZone = ZoneId.of("Asia/Ho_Chi_Minh")

        val h06 = resolveSummaryHour("Ca: 06:00 - 02/12 [Phiên chính]", 0L, vnZone)
        assertEquals(6, h06)
        assertTrue(isDaytimeSummaryHour(h06))

        val h17 = resolveSummaryHour("17:59 – 02/12", 0L, vnZone)
        assertEquals(17, h17)
        assertTrue(isDaytimeSummaryHour(h17))

        val h18 = resolveSummaryHour("18:00 – 02/12", 0L, vnZone)
        assertEquals(18, h18)
        assertFalse(isDaytimeSummaryHour(h18))

        val h05 = resolveSummaryHour("05:59 – 02/12", 0L, vnZone)
        assertEquals(5, h05)
        assertFalse(isDaytimeSummaryHour(h05))
    }

    @Test
    fun `resolveSummaryHour falls back to timestamp in target timezone when no clock time in slot`() {
        val vnZone = ZoneId.of("Asia/Ho_Chi_Minh")
        val afternoonMs = ZonedDateTime.of(2026, 12, 3, 14, 25, 0, 0, vnZone).toInstant().toEpochMilli()
        val lateNightMs = ZonedDateTime.of(2026, 12, 3, 22, 10, 0, 0, vnZone).toInstant().toEpochMilli()

        val afternoonHour = resolveSummaryHour("Tức thì - 03/12 [Dự án]", afternoonMs, vnZone)
        assertEquals(14, afternoonHour)
        assertTrue(isDaytimeSummaryHour(afternoonHour))

        val nightHour = resolveSummaryHour("Tức thì - 03/12 [Dự án]", lateNightMs, vnZone)
        assertEquals(22, nightHour)
        assertFalse(isDaytimeSummaryHour(nightHour))
    }
}

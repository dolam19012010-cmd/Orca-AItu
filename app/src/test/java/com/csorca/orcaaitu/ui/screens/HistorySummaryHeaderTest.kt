package com.csorca.orcaaitu.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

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
}

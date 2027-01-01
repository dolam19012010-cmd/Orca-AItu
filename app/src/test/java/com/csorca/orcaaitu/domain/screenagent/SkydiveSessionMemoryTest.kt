package com.csorca.orcaaitu.domain.screenagent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkydiveSessionMemoryTest {

    @Test
    fun sessionMemoryKeepsBoundedRecentTurnsAndClearsCleanly() {
        var fakeNow = 1_000L
        val mem = SkydiveSessionMemory(maxTurns = 3, ttlMs = 60_000L, clockMs = { fakeNow })

        mem.recordTurn("Mở Zalo", listOf("open_app(Zalo):ok"), "Đã mở Zalo.")
        fakeNow += 1_000L
        mem.recordTurn("Tìm Mẹ", listOf("click_node(#2):ok"), "Đang mở chat Mẹ.")
        fakeNow += 1_000L
        mem.recordTurn("Nhắn con về muộn", listOf("type_text(#12 \"con về muộn\"):ok"), "Đã gõ xong.")
        fakeNow += 1_000L
        mem.recordTurn("Không, đổi sang Bố", listOf("press_back:ok"), "Đã quay lại.")

        assertEquals(3, mem.size())
        val prompt = mem.formatForPrompt("Lâm là sinh viên, lịch học chiều thứ 4.")
        assertTrue(prompt.contains("Lâm là sinh viên"))
        assertFalse("Oldest turn beyond cap=3 must be evicted", prompt.contains("Mở Zalo"))
        assertTrue(prompt.contains("Tìm Mẹ"))
        assertTrue(prompt.contains("Không, đổi sang Bố"))

        // Advance past TTL -> auto-prunes
        fakeNow += 120_000L
        assertEquals(0, mem.size())
        assertEquals("", mem.formatForPrompt())

        // Clear wipes immediately
        mem.recordTurn("Thử lại", emptyList(), "Ok")
        assertEquals(1, mem.size())
        mem.clear()
        assertEquals(0, mem.size())
    }
}

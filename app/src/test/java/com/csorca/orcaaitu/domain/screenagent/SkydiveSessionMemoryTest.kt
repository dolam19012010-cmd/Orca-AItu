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

    @Test
    fun supportsEndAppTwelveTurnsTenMinuteTtlAndExpandedAppContext() {
        var fakeNow = 10_000L
        val mem = SkydiveSessionMemory(clockMs = { fakeNow })
        assertEquals(12, SkydiveSessionMemory.DEFAULT_MAX_TURNS)
        assertEquals(10L * 60_000L, SkydiveSessionMemory.DEFAULT_TTL_MS)

        for (i in 1..13) {
            mem.recordTurn("Lệnh $i", listOf("click_node(#$i \"Nút $i\"):ok"), "Xong $i", endApp = "com.app.$i")
            fakeNow += 1_000L
        }
        assertEquals(12, mem.size())
        val longCtx = "A".repeat(1200)
        val prompt = mem.formatForPrompt(longCtx)
        assertFalse("Turn 1 beyond 12-turn cap must be evicted", prompt.contains("Lệnh 1\n"))
        assertTrue(prompt.contains("Lệnh 13"))
        assertTrue(prompt.contains("App cuối lượt: com.app.13"))
        assertTrue("App context up to 1500 chars must not be truncated", prompt.contains(longCtx))

        // Still alive at 9 minutes after last turn
        fakeNow += 9L * 60_000L
        assertTrue(mem.size() > 0)

        // Expired after 11 minutes from all turns
        fakeNow += 2L * 60_000L
        assertEquals(0, mem.size())
    }
}

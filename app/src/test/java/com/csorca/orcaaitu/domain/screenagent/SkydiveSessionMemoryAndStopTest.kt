package com.csorca.orcaaitu.domain.screenagent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkydiveSessionMemoryAndStopTest {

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
    fun stopDetectorRecognizesVietnameseAndCustomWakeWordStopPhrases() {
        val stops = listOf(
            "tắt",
            "Tắt đi",
            "tắt đi nhé",
            "tắt Orca",
            "tắt o ca",
            "dừng lại",
            "dừng orca lại",
            "dừng lại nha",
            "dừng trợ lý",
            "dừng",
            "ngừng nghe",
            "thôi đủ rồi",
            "thôi nhé ạ",
            "xong rồi cảm ơn",
            "cảm ơn nhé",
            "tạm biệt",
            "bye bye",
            "stop",
            "đóng lại",
            "nghỉ đi"
        )
        for (phrase in stops) {
            assertTrue("Expected STOP for '$phrase'", SkydiveStopDetector.isStopCommand(phrase))
        }
        assertTrue(SkydiveStopDetector.isStopCommand("tắt Jarvis", customWakeWord = "Jarvis"))
    }

    @Test
    fun stopDetectorRejectsDeviceControlCommands() {
        val nonStops = listOf(
            "",
            "tắt wifi",
            "tắt bluetooth đi",
            "tắt thông báo zalo",
            "dừng video youtube",
            "tắt nhạc nhé",
            "đóng app facebook",
            "tắt đèn flash",
            "tắt báo thức 7 giờ",
            "mở Zalo nhắn Mẹ hôm nay con về muộn rồi nhé"
        )
        for (phrase in nonStops) {
            assertFalse("Must NOT stop session on '$phrase'", SkydiveStopDetector.isStopCommand(phrase))
        }
    }
}

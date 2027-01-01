package com.csorca.orcaaitu.domain.screenagent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordMatcherTest {

    @Test
    fun matchesExactAndVietnameseSttAliases() {
        val cases = listOf(
            "Orca",
            "orca",
            "o ca",
            "ó ca",
            "óc ca",
            "ô ca",
            "ơ ca",
            "o ka",
            "ốc ca",
            "au ca",
            "Hey Orca",
            "Này o ca",
            "ơi orca",
            "a lô Orca",
            "Alô Orca"
        )
        for (input in cases) {
            val res = WakeWordMatcher.match(input)
            assertTrue("Expected match for '$input'", res.matched)
            assertEquals("Expected empty inlineCommand for '$input'", "", res.inlineCommand)
        }
    }

    @Test
    fun extractsInlineCommandAfterWakeWordAndVocatives() {
        val r1 = WakeWordMatcher.match("Orca ơi mở Zalo nhắn cho Mẹ")
        assertTrue(r1.matched)
        assertEquals("mở zalo nhắn cho mẹ", r1.inlineCommand)

        val r2 = WakeWordMatcher.match("O ca, bật chế độ không làm phiền nhé")
        assertTrue(r2.matched)
        assertEquals("bật chế độ không làm phiền nhé", r2.inlineCommand)

        val r3 = WakeWordMatcher.match("Này ô ca tìm quán phở gần đây")
        assertTrue(r3.matched)
        assertEquals("tìm quán phở gần đây", r3.inlineCommand)

        val r4 = WakeWordMatcher.match("Orca đi chợ mua rau")
        assertTrue(r4.matched)
        assertEquals("đi chợ mua rau", r4.inlineCommand)

        val r5 = WakeWordMatcher.match("Orca nha trang có gì vui")
        assertTrue(r5.matched)
        assertEquals("nha trang có gì vui", r5.inlineCommand)
    }

    @Test
    fun rejectsUnrelatedEverydayVietnameseSpeech() {
        val negatives = listOf(
            "",
            "   ",
            "hôm nay đi ăn cá nhé",
            "ca tối nay học toán",
            "chào bạn khỏe không",
            "mở youtube xem phim",
            "ở cả nhà cho mát",
            "ở ca sáng nay mệt quá",
            "ồ ca sĩ đó hát hay"
        )
        for (input in negatives) {
            val res = WakeWordMatcher.match(input)
            assertFalse("Expected NO match for '$input' (matchedAlias=${res.matchedAlias})", res.matched)
        }
    }

    @Test
    fun supportsCustomWakeWord() {
        val hit = WakeWordMatcher.match("Jarvis ơi mở Chrome", customWakeWord = "Jarvis")
        assertTrue(hit.matched)
        assertEquals("mở chrome", hit.inlineCommand)

        val miss = WakeWordMatcher.match("Orca mở Chrome", customWakeWord = "Jarvis")
        assertFalse(miss.matched)
    }

    @Test
    fun matchesExpandedVietnameseSttSpellingsAndPrefixes() {
        val bareHits = listOf("oka", "oca", "oóc ca", "oscar", "osca", "ố ca", "oắc ca", "ót ca", "o cờ")
        for (input in bareHits) {
            val res = WakeWordMatcher.match(input)
            assertTrue("Expected match for '$input'", res.matched)
            assertEquals("Expected empty command for '$input'", "", res.inlineCommand)
        }

        val c1 = WakeWordMatcher.match("gọi Orca mở Zalo")
        assertTrue(c1.matched)
        assertEquals("mở zalo", c1.inlineCommand)

        val c2 = WakeWordMatcher.match("trợ lý Orca đặt báo thức 7 giờ")
        assertTrue(c2.matched)
        assertEquals("đặt báo thức 7 giờ", c2.inlineCommand)
    }

    @Test
    fun matchCandidatesPicksSecondHypothesisAndPrefersInlineCommand() {
        val hitSecond = WakeWordMatcher.matchCandidates(listOf("ok", "Orca mở Zalo"))
        assertTrue(hitSecond.matched)
        assertEquals("mở zalo", hitSecond.inlineCommand)

        val preferCmd = WakeWordMatcher.matchCandidates(listOf("Orca", "Orca bật Wi-Fi"))
        assertTrue(preferCmd.matched)
        assertEquals("bật wi fi", preferCmd.inlineCommand)

        val miss = WakeWordMatcher.matchCandidates(listOf(" ", "ở ca sáng nay mệt quá", "ồ ca sĩ đó hát hay"))
        assertFalse(miss.matched)
    }
}

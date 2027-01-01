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

    @Test
    fun matchesTonalVariantsLeadingFillersAndSlidingWindow() {
        val tonalHits = listOf("o cá", "ô cà", "ốc cá", "óc cà", "or ka", "orcas", "auca", "o c a")
        for (input in tonalHits) {
            val res = WakeWordMatcher.match(input)
            assertTrue("Expected tonal/variant match for '$input'", res.matched)
            assertEquals("Expected empty command for '$input'", "", res.inlineCommand)
        }

        val f1 = WakeWordMatcher.match("ờ orca mở facebook")
        assertTrue(f1.matched)
        assertEquals("mở facebook", f1.inlineCommand)

        val f2 = WakeWordMatcher.match("nè o cá mở youtube")
        assertTrue(f2.matched)
        assertEquals("mở youtube", f2.inlineCommand)

        val f3 = WakeWordMatcher.match("xin chào ô cà đặt báo thức 7 giờ")
        assertTrue(f3.matched)
        assertEquals("đặt báo thức 7 giờ", f3.inlineCommand)

        val f4 = WakeWordMatcher.match("tiếng ồn orca quay lại")
        assertTrue(f4.matched)
        assertEquals("quay lại", f4.inlineCommand)
    }

    @Test
    fun extractsCommandFallbackAfterTriggerRescore() {
        assertEquals(
            "mở facebook",
            WakeWordMatcher.extractCommandFallbackAfterTrigger(listOf("ok mở facebook"))
        )
        assertEquals(
            "mở zalo",
            WakeWordMatcher.extractCommandFallbackAfterTrigger(listOf("ở ca mở zalo"))
        )
        assertEquals(
            "tìm quán phở",
            WakeWordMatcher.extractCommandFallbackAfterTrigger(listOf("ô kê tìm quán phở"))
        )
        assertEquals(
            "",
            WakeWordMatcher.extractCommandFallbackAfterTrigger(listOf("ok"))
        )
    }

    @Test
    fun rejectsAmbiguousTwoWordVietnamesePhrasesAfterArbitraryWords() {
        val falsePositives = listOf(
            "chơi ô cờ đi",
            "bàn ô cờ",
            "một ô cờ",
            "ăn ốc cả con",
            "nấu óc cá",
            "mua ốc cá",
            "anh ơi ăn ốc cả buổi",
            "hey bạn ơi chơi ô cờ đi"
        )
        for (phrase in falsePositives) {
            val res = WakeWordMatcher.match(phrase)
            assertFalse("Expected NO false positive for '$phrase' (matchedAlias=${res.matchedAlias})", res.matched)
        }
    }
}

package com.csorca.orcaaitu.domain.screenagent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrcaVoiceTraceBufferTest {

    @Test
    fun formatsElapsedOffsetsAndRmsAggregation() {
        val buf = OrcaVoiceTraceBuffer(mode = "WAKE", gen = 7L, startedElapsedMs = 1000L, headerMeta = "stt=test")
        buf.recordEvent(1000L, "START", "state=STATE_1_ACTIVE")
        buf.recordEvent(1320L, "STT_READY")
        buf.recordRms(-2.0f)
        buf.recordRms(6.5f)
        buf.recordRms(Float.NaN)
        buf.recordRms(1.25f)

        val body = buf.buildSummaryBody(elapsedNowMs = 2500L, outcome = "UNMATCHED", fgsPromoted = true)
        assertTrue(body.contains("+0ms START state=STATE_1_ACTIVE"))
        assertTrue(body.contains("+320ms STT_READY"))
        assertTrue(body.contains("+1500ms END outcome=UNMATCHED rmsCount=3 minRms=-2.0 maxRms=6.5 fgsPromoted=true"))
    }

    @Test
    fun handlesZeroRmsSamplesCleanly() {
        val buf = OrcaVoiceTraceBuffer(mode = "CMD", gen = 1L, startedElapsedMs = 500L, headerMeta = "stt=none")
        val body = buf.buildSummaryBody(elapsedNowMs = 900L, outcome = "ERROR_NO_MATCH", fgsPromoted = false)
        assertTrue(body.contains("+400ms END outcome=ERROR_NO_MATCH rmsCount=0 minRms=none maxRms=none fgsPromoted=false"))
    }

    @Test
    fun deduplicatesConsecutivePartialsAndCapsAtTen() {
        val buf = OrcaVoiceTraceBuffer(mode = "WAKE", gen = 2L, startedElapsedMs = 0L, headerMeta = "")
        buf.recordPartial(100L, listOf("o ca"), emptyList(), "true")
        buf.recordPartial(120L, listOf("o ca"), emptyList(), "true")
        buf.recordPartial(140L, listOf("o ca"), emptyList(), "true")

        for (i in 1..15) {
            buf.recordPartial(200L + i, listOf("word $i"), emptyList(), "false")
        }

        val partialLines = buf.buildSummaryBody(1000L, "DONE", true)
            .lines()
            .filter { it.contains(" PARTIAL ") }
        assertEquals(OrcaVoiceTraceBuffer.MAX_PARTIAL_EVENTS, partialLines.size)
    }

    @Test
    fun capsTotalEventsAndRespectsFlushedFlag() {
        val buf = OrcaVoiceTraceBuffer(mode = "WAKE", gen = 3L, startedElapsedMs = 0L, headerMeta = "")
        for (i in 1..60) {
            buf.recordEvent(i.toLong(), "EV$i")
        }
        val beforeFlush = buf.buildSummaryBody(100L, "OK", true).lines()
        assertEquals(OrcaVoiceTraceBuffer.MAX_EVENTS + 1, beforeFlush.size)

        buf.flushed = true
        assertTrue(buf.flushed)
        val buf2 = OrcaVoiceTraceBuffer(mode = "WAKE", gen = 4L, startedElapsedMs = 0L, headerMeta = "")
        assertFalse(buf2.flushed)
        buf2.flushed = true
        buf2.recordEvent(10L, "SHOULD_IGNORE")
        assertFalse(buf2.buildSummaryBody(20L, "AFTER", false).contains("SHOULD_IGNORE"))
    }
}

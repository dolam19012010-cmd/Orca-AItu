package com.csorca.orcaaitu.domain.screenagent

import java.util.Locale

/**
 * Bounded, lightweight diagnostic trace buffer for a single Orca wake-word or Skydive
 * command listening window. Observation-only: performs zero allocations on `recordRms`.
 */
class OrcaVoiceTraceBuffer(
    val mode: String,
    val gen: Long,
    val startedElapsedMs: Long,
    val headerMeta: String
) {
    private val events = ArrayList<String>(MAX_EVENTS)
    private var rmsCount: Int = 0
    private var minRms: Float = Float.POSITIVE_INFINITY
    private var maxRms: Float = Float.NEGATIVE_INFINITY
    private var partialLoggedCount: Int = 0
    private var lastPartialSignature: String = ""
    @Volatile
    var flushed: Boolean = false

    fun recordEvent(elapsedNowMs: Long, tag: String, detail: String = "") {
        if (flushed || events.size >= MAX_EVENTS) return
        val delta = (elapsedNowMs - startedElapsedMs).coerceAtLeast(0L)
        val line = if (detail.isBlank()) {
            "+${delta}ms $tag"
        } else {
            "+${delta}ms $tag ${detail.take(MAX_DETAIL_CHARS)}"
        }
        events.add(line)
    }

    /** Zero-allocation RMS aggregation safe for high-frequency `onRmsChanged` callbacks. */
    fun recordRms(rmsdB: Float) {
        if (flushed || rmsdB.isNaN()) return
        rmsCount++
        if (rmsdB < minRms) minRms = rmsdB
        if (rmsdB > maxRms) maxRms = rmsdB
    }

    fun recordPartial(
        elapsedNowMs: Long,
        stable: List<String>,
        unstable: List<String>,
        matchSummary: String
    ) {
        if (flushed || partialLoggedCount >= MAX_PARTIAL_EVENTS || events.size >= MAX_EVENTS) return
        val sig = "$stable|$unstable|$matchSummary"
        if (sig == lastPartialSignature) return
        lastPartialSignature = sig
        partialLoggedCount++
        val detail = "stable=$stable unstable=$unstable match=$matchSummary"
        recordEvent(elapsedNowMs, "PARTIAL", detail)
    }

    fun buildSummaryBody(elapsedNowMs: Long, outcome: String, fgsPromoted: Boolean): String {
        val delta = (elapsedNowMs - startedElapsedMs).coerceAtLeast(0L)
        val minStr = if (rmsCount > 0) String.format(Locale.US, "%.1f", minRms) else "none"
        val maxStr = if (rmsCount > 0) String.format(Locale.US, "%.1f", maxRms) else "none"
        val endLine = "+${delta}ms END outcome=$outcome rmsCount=$rmsCount minRms=$minStr maxRms=$maxStr fgsPromoted=$fgsPromoted"
        val sb = StringBuilder()
        for (i in events.indices) {
            sb.append(events[i]).append('\n')
        }
        sb.append(endLine)
        return sb.toString()
    }

    companion object {
        const val MAX_EVENTS = 40
        const val MAX_PARTIAL_EVENTS = 10
        private const val MAX_DETAIL_CHARS = 240
    }
}

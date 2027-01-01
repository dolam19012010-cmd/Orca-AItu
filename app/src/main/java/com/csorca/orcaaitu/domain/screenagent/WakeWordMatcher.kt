package com.csorca.orcaaitu.domain.screenagent

import java.text.Normalizer
import java.util.Locale

data class WakeWordMatchResult(
    val matched: Boolean,
    val inlineCommand: String = "",
    val matchedAlias: String = ""
)

/**
 * Fuzzy Vietnamese STT wake-word matcher for the one-shake screen assistant ("Orca").
 *
 * Designed to tolerate common Google Speech-to-Text vi-VN phonetic transcriptions
 * (e.g. "o ca", "ó ca", "óc ca", "ô ca", "o ka") while avoiding false positives on everyday
 * Vietnamese phrases like "đi ăn cá", "ở ca sáng", or "ồ ca sĩ đó".
 */
object WakeWordMatcher {

    const val DEFAULT_WAKE_WORD = "Orca"

    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val PUNCT_REGEX = Regex("[^\\p{L}\\p{N}\\s]")
    private val MULTI_SPACE_REGEX = Regex("\\s+")

    // Exact lowercased Vietnamese forms for default "Orca" (safe against "ở ca" / "ồ ca" / "o c" collisions)
    private val ORCA_ACCENTED_PHRASES = listOf(
        "orca", "orka", "ork", "oka", "oca", "ocar", "orcar", "oscar", "osca",
        "o ca", "ó ca", "ò ca", "ỏ ca", "ọ ca",
        "ô ca", "ổ ca", "ộ ca", "ố ca",
        "ơ ca", "ớ ca",
        "o ka", "ó ka", "ò ka", "ỏ ka", "ọ ka", "ô ka", "ố ka", "ơ ka",
        "óc ca", "ốc ca", "ọc ca",
        "oóc ca", "ooc ca", "oắc ca", "oac ca", "ót ca", "ọt ca",
        "au ca", "âu ca", "or ca", "ô rca", "o r ca",
        "o cờ", "óc cờ"
    )

    // Safe normalized fallback phrases (ASCII-ish STT outputs without Vietnamese diacritic collisions)
    private val ORCA_NORM_FALLBACK = listOf(
        "orca", "orka", "oka", "oca", "oscar", "osca", "o ka", "or ca", "ooc ca", "oac ca"
    )

    // Single-word and 2-word optional greetings allowed before the wake word
    private val LEADING_GREETINGS_1 = setOf(
        "hey", "hi", "alo", "alô", "nay", "này", "oi", "ơi", "ê", "e", "cho",
        "gọi", "goi", "mở", "mo", "bật", "bat", "em", "nào", "nao", "cô", "anh", "bạn", "ban"
    )
    private val LEADING_GREETINGS_2 = setOf(
        listOf("a", "lo"),
        listOf("a", "lô"),
        listOf("trợ", "lý"),
        listOf("tro", "ly"),
        listOf("em", "ơi"),
        listOf("em", "oi")
    )

    // Safe trailing vocatives right after wake word (intentionally excludes verbs/place words like "đi", "nha")
    private val TRAILING_VOCATIVES = setOf("oi", "ơi", "nay", "này", "a", "ạ", "nhe", "nhé")

    fun matchCandidates(
        candidates: List<String>,
        customWakeWord: String = DEFAULT_WAKE_WORD
    ): WakeWordMatchResult {
        var firstMatch: WakeWordMatchResult? = null
        for (raw in candidates) {
            if (raw.isBlank()) continue
            val res = match(raw, customWakeWord)
            if (res.matched) {
                if (res.inlineCommand.isNotBlank()) return res
                if (firstMatch == null) firstMatch = res
            }
        }
        return firstMatch ?: WakeWordMatchResult(matched = false)
    }

    fun match(transcript: String, customWakeWord: String = DEFAULT_WAKE_WORD): WakeWordMatchResult {
        val rawClean = transcript
            .trim()
            .lowercase(Locale.ROOT)
            .replace(PUNCT_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
        if (rawClean.isEmpty()) return WakeWordMatchResult(matched = false)

        val targetRaw = customWakeWord.trim().ifBlank { DEFAULT_WAKE_WORD }
        val targetNorm = stripDiacritics(targetRaw)
        val isDefaultOrca = targetNorm == "orca"
        val normalizedInput = stripDiacritics(rawClean)

        val accentedCandidates = if (isDefaultOrca) {
            ORCA_ACCENTED_PHRASES.sortedByDescending { it.length }
        } else {
            listOf(targetRaw.lowercase(Locale.ROOT)).distinct().sortedByDescending { it.length }
        }

        findAliasMatch(rawClean, accentedCandidates)?.let { return it }

        val normCandidates = if (isDefaultOrca) {
            ORCA_NORM_FALLBACK.sortedByDescending { it.length }
        } else {
            listOf(targetNorm)
        }
        findAliasMatch(normalizedInput, normCandidates, originalWords = rawClean.split(' ').filter { it.isNotEmpty() })
            ?.let { return it }

        return WakeWordMatchResult(matched = false)
    }

    private fun findAliasMatch(
        haystack: String,
        aliases: List<String>,
        originalWords: List<String>? = null
    ): WakeWordMatchResult? {
        val words = haystack.split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return null

        // Skip up to 2 optional greeting tokens ("hey", "này", "ơi", "a lô")
        var startOffset = 0
        var guard = 0
        while (startOffset < words.size && guard < 2) {
            if (startOffset + 1 < words.size && words.subList(startOffset, startOffset + 2) in LEADING_GREETINGS_2) {
                startOffset += 2
                guard++
                continue
            }
            if (words[startOffset] in LEADING_GREETINGS_1) {
                startOffset++
                guard++
                continue
            }
            break
        }

        val searchOffsets = if (startOffset > 0) listOf(0, startOffset) else listOf(0)
        for (offset in searchOffsets) {
            for (alias in aliases) {
                val aliasWords = alias.split(' ').filter { it.isNotEmpty() }
                if (aliasWords.isEmpty() || offset + aliasWords.size > words.size) continue

                val slice = words.subList(offset, offset + aliasWords.size)
                if (slice == aliasWords) {
                    val cmdSource = originalWords ?: words
                    var cmdStart = (offset + aliasWords.size).coerceAtMost(cmdSource.size)

                    while (cmdStart < cmdSource.size) {
                        val w = cmdSource[cmdStart].lowercase(Locale.ROOT)
                        if (w in TRAILING_VOCATIVES) {
                            cmdStart++
                        } else {
                            break
                        }
                    }

                    val remaining = if (cmdStart < cmdSource.size) {
                        cmdSource.subList(cmdStart, cmdSource.size).joinToString(" ").trim()
                    } else {
                        ""
                    }
                    return WakeWordMatchResult(
                        matched = true,
                        inlineCommand = remaining,
                        matchedAlias = alias
                    )
                }
            }
        }
        return null
    }

    internal fun stripDiacritics(input: String): String {
        val lower = input.lowercase(Locale.ROOT)
            .replace('đ', 'd')
            .replace('Đ', 'd')
        val nfd = Normalizer.normalize(lower, Normalizer.Form.NFD)
        return DIACRITICS_REGEX.replace(nfd, "")
            .replace(PUNCT_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }
}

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

    // Exact lowercased Vietnamese forms for default "Orca" (safe against "ở ca" / "ồ ca" / "ở cả" / "ăn cá")
    private val ORCA_ACCENTED_PHRASES = listOf(
        "orca", "orka", "ork", "oka", "oca", "ocar", "orcar", "oscar", "osca",
        "orcas", "orcan", "auca", "aoca", "olca", "alca", "occa", "okka", "aka",
        "o ca", "ó ca", "ò ca", "ỏ ca", "ọ ca",
        "o cá", "ó cá", "ò cá", "ô cá", "ố cá", "óc cá", "ốc cá", "oóc cá", "ơ cá",
        "o cà", "ó cà", "ò cà", "ô cà", "ố cà", "óc cà", "ốc cà", "oóc cà", "ơ cà",
        "o cả", "ó cả", "ô cả", "óc cả", "ốc cả",
        "ô ca", "ổ ca", "ộ ca", "ố ca",
        "ơ ca", "ớ ca",
        "o ka", "ó ka", "ò ka", "ỏ ka", "ọ ka", "ô ka", "ố ka", "ơ ka",
        "or ka", "óc ka", "ốc ka", "oóc ka", "ok ca",
        "óc ca", "ốc ca", "ọc ca", "ác ca",
        "oóc ca", "ooc ca", "oắc ca", "oac ca", "ót ca", "ọt ca",
        "au ca", "âu ca", "or ca", "ô rca", "o r ca", "o c a",
        "o cờ", "óc cờ", "ô cờ", "ốc cờ"
    )

    // Safe normalized fallback phrases (ASCII-ish STT outputs without Vietnamese diacritic collisions)
    private val ORCA_NORM_FALLBACK = listOf(
        "orca", "orka", "oka", "oca", "oscar", "osca",
        "orcas", "orcan", "auca", "aoca", "olca", "alca", "occa", "okka", "aka",
        "o ka", "or ca", "or ka", "ooc ca", "oac ca"
    )

    private val UNAMBIGUOUS_SINGLE_ALIASES = setOf(
        "orca", "orka", "orcas", "orcan", "oscar", "osca",
        "oka", "oca", "ocar", "orcar", "auca", "aoca",
        "olca", "alca", "occa", "okka", "aka"
    )

    // Single-word and 2-word optional greetings/fillers allowed before the wake word (never include "ô"/"ồ" — first syllable of "ô ca"/"ô cà")
    private val LEADING_GREETINGS_1 = setOf(
        "hey", "hi", "alo", "alô", "nay", "này", "oi", "ơi", "ê", "e", "cho",
        "gọi", "goi", "mở", "mo", "bật", "bat", "em", "nào", "nao", "cô", "anh", "bạn", "ban",
        "ờ", "à", "ừ", "ừm", "um", "nè", "ne", "chào", "chao", "hello",
        "ok", "okay", "oke", "nhé", "nhe", "xin"
    )
    private val LEADING_GREETINGS_2 = setOf(
        listOf("a", "lo"),
        listOf("a", "lô"),
        listOf("trợ", "lý"),
        listOf("tro", "ly"),
        listOf("em", "ơi"),
        listOf("em", "oi"),
        listOf("xin", "chào"),
        listOf("xin", "chao"),
        listOf("ô", "kê"),
        listOf("o", "ke")
    )

    // Fillers allowed before a rescored trigger token (excludes "ok"/"ô kê"/"ô" so they stay matchable as the trigger)
    private val FALLBACK_LEADING_FILLERS_1 = setOf(
        "hey", "hi", "alo", "alô", "nay", "này", "oi", "ơi", "ê", "e", "cho",
        "gọi", "goi", "mở", "mo", "bật", "bat", "em", "nào", "nao", "cô", "anh", "bạn", "ban",
        "ờ", "à", "ừ", "ừm", "um", "nè", "ne", "chào", "chao", "hello", "nhé", "nhe", "xin"
    )
    private val FALLBACK_LEADING_FILLERS_2 = setOf(
        listOf("a", "lo"),
        listOf("a", "lô"),
        listOf("trợ", "lý"),
        listOf("tro", "ly"),
        listOf("em", "ơi"),
        listOf("em", "oi"),
        listOf("xin", "chào"),
        listOf("xin", "chao")
    )

    private val RESCORED_TRIGGER_SINGLE = setOf(
        "ok", "okay", "oke", "o", "ô", "ơ", "ca", "cá", "cà", "ka"
    )
    private val RESCORED_TRIGGER_FIRST = setOf(
        "o", "ó", "ò", "ỏ", "ọ", "ô", "ố", "ồ", "ổ", "ộ", "ơ", "ớ", "ờ", "ở", "ợ", "óc", "ốc", "ọc", "a", "á", "ok"
    )
    private val RESCORED_TRIGGER_SECOND = setOf(
        "ca", "cá", "cà", "cả", "cạ", "ka", "kê", "k", "cờ"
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

    /**
     * Recovers an inline command after wake-word already triggered in an earlier partial result,
     * even when Google vi-VN STT subsequently rescores the wake prefix (e.g. "o ca mở facebook" ->
     * "ok mở facebook" or "ở ca mở zalo").
     */
    fun extractCommandFallbackAfterTrigger(
        candidates: List<String>,
        customWakeWord: String = DEFAULT_WAKE_WORD
    ): String {
        val direct = matchCandidates(candidates, customWakeWord)
        if (direct.matched && direct.inlineCommand.isNotBlank()) {
            return direct.inlineCommand
        }

        for (raw in candidates) {
            val clean = raw
                .trim()
                .lowercase(Locale.ROOT)
                .replace(PUNCT_REGEX, " ")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
            if (clean.isEmpty()) continue
            val words = clean.split(' ').filter { it.isNotEmpty() }
            if (words.isEmpty()) continue

            var idx = 0
            var guard = 0
            while (idx < words.size && guard < 3) {
                if (idx + 1 < words.size && words.subList(idx, idx + 2) in FALLBACK_LEADING_FILLERS_2) {
                    idx += 2
                    guard++
                    continue
                }
                if (words[idx] in FALLBACK_LEADING_FILLERS_1) {
                    idx++
                    guard++
                    continue
                }
                break
            }

            if (idx >= words.size) continue

            val cmdStartRaw = when {
                idx + 1 < words.size &&
                    words[idx] in RESCORED_TRIGGER_FIRST &&
                    words[idx + 1] in RESCORED_TRIGGER_SECOND -> idx + 2
                words[idx] in RESCORED_TRIGGER_SINGLE -> idx + 1
                else -> -1
            }
            if (cmdStartRaw < 0) continue

            var cmdStart = cmdStartRaw
            while (cmdStart < words.size && words[cmdStart] in TRAILING_VOCATIVES) {
                cmdStart++
            }
            if (cmdStart < words.size) {
                val cmd = words.subList(cmdStart, words.size).joinToString(" ").trim()
                if (cmd.isNotEmpty() && cmd != "s") return cmd
            }
        }
        return ""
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

        // Skip up to 3 optional greeting/filler tokens ("hey", "này", "ơi", "a lô", "xin chào")
        var startOffset = 0
        var guard = 0
        while (startOffset < words.size && guard < 3) {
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

        val anchoredOffsets = if (startOffset > 0) listOf(0, startOffset) else listOf(0)
        val slidingCap = minOf(4, words.size - 1)

        // Check anchored offsets strictly (0 or right after valid greetings/fillers) across all aliases
        for (offset in anchoredOffsets) {
            for (alias in aliases) {
                val aliasWords = alias.split(' ').filter { it.isNotEmpty() }
                if (aliasWords.isEmpty() || offset + aliasWords.size > words.size) continue
                if (words.subList(offset, offset + aliasWords.size) == aliasWords) {
                    return buildMatchResult(alias, offset + aliasWords.size, originalWords ?: words)
                }
            }
        }

        // Reserve arbitrary leading-word skipping strictly for unambiguous single-word aliases
        for (offset in 1..slidingCap) {
            if (offset == startOffset) continue
            for (alias in aliases) {
                val aliasWords = alias.split(' ').filter { it.isNotEmpty() }
                if (aliasWords.size != 1 || offset >= words.size) continue
                val single = aliasWords[0]
                val isUnambiguous = single in UNAMBIGUOUS_SINGLE_ALIASES ||
                    (single.length >= 3 && originalWords != null && single != "ork")
                if (isUnambiguous && words[offset] == single) {
                    return buildMatchResult(alias, offset + 1, originalWords ?: words)
                }
            }
        }
        return null
    }

    private fun buildMatchResult(
        alias: String,
        rawCmdStart: Int,
        cmdSource: List<String>
    ): WakeWordMatchResult {
        var cmdStart = rawCmdStart.coerceAtMost(cmdSource.size)
        // Drop stray possessive "s" split from forms like "orca's"
        if (cmdStart < cmdSource.size && cmdSource[cmdStart].equals("s", ignoreCase = true)) {
            cmdStart++
        }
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

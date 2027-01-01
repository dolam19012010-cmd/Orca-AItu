package com.csorca.orcaaitu.domain.screenagent

/**
 * Detects explicit Vietnamese/English voice commands meant to close the hands-free
 * Orca Skydive session without falsely triggering on screen-control phrases like
 * "tắt wifi", "tắt thông báo", "dừng video", or "đóng zalo".
 */
object SkydiveStopDetector {

    private const val MAX_STOP_WORDS = 6

    // Single-word screen/system objects (no collision with stop verbs like "dừng" -> "dung")
    private val SCREEN_OBJECT_WORDS = setOf(
        "wifi", "bluetooth", "mang", "4g", "5g", "data",
        "nhac", "video", "phim", "clip", "den", "flash",
        "chuong", "app", "loa", "zalo", "facebook", "fb",
        "youtube", "chrome", "messenger", "telegram", "tiktok", "tab"
    )

    // Multi-word screen/system phrases checked after diacritic normalization
    private val SCREEN_OBJECT_PHRASES = listOf(
        "wi fi", "thong bao", "bao thuc", "ung dung", "am luong", "man hinh"
    )

    private val BASE_STOP_PHRASES = setOf(
        "tat",
        "tat di",
        "tat tro ly",
        "tat skydive",
        "tat che do skydive",
        "tat nghe",
        "tat mic",
        "dung",
        "dung lai",
        "dung di",
        "dung nghe",
        "dung tro ly",
        "ngung",
        "ngung lai",
        "ngung nghe",
        "ngung tro ly",
        "dong tro ly",
        "thoi",
        "thoi nhe",
        "thoi nha",
        "thoi di",
        "thoi du roi",
        "du roi",
        "xong roi",
        "xong roi cam on",
        "cam on",
        "cam on nhe",
        "cam on nha",
        "cam on ban",
        "tam biet",
        "bye",
        "bye bye",
        "goodbye",
        "stop",
        "close",
        "exit",
        "dong lai",
        "thoat",
        "thoat ra",
        "nghi di",
        "nghi thoi"
    )

    private val POLITE_SUFFIXES = setOf("nhe", "nha", "a", "di", "em", "oi", "ban", "nao", "nho", "lai")

    fun isStopCommand(
        transcript: String,
        customWakeWord: String = WakeWordMatcher.DEFAULT_WAKE_WORD
    ): Boolean {
        val norm = WakeWordMatcher.stripDiacritics(transcript)
        if (norm.isEmpty()) return false

        val words = norm.split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty() || words.size > MAX_STOP_WORDS) return false

        // Reject device/app control phrases like "tắt wifi", "tắt thông báo", "dừng video", "đóng ứng dụng"
        if (words.any { it in SCREEN_OBJECT_WORDS }) return false
        val padded = " $norm "
        if (SCREEN_OBJECT_PHRASES.any { padded.contains(" $it ") }) return false

        val wakeNorm = WakeWordMatcher.stripDiacritics(customWakeWord.ifBlank { WakeWordMatcher.DEFAULT_WAKE_WORD })
        val dynamicStops = buildSet {
            addAll(BASE_STOP_PHRASES)
            add("tat $wakeNorm")
            add("dung $wakeNorm")
            add("ngung $wakeNorm")
            add("dong $wakeNorm")
            add("thoat $wakeNorm")
            add("tam biet $wakeNorm")
            add("bye $wakeNorm")
            if (wakeNorm == "orca") {
                for (alias in listOf("o ca", "o ka", "oc ca")) {
                    add("tat $alias")
                    add("dung $alias")
                    add("ngung $alias")
                    add("dong $alias")
                    add("tam biet $alias")
                }
            }
        }

        if (norm in dynamicStops) return true

        val trimmedWords = words.toMutableList()
        while (trimmedWords.size > 1 && trimmedWords.last() in POLITE_SUFFIXES) {
            trimmedWords.removeAt(trimmedWords.lastIndex)
            if (trimmedWords.joinToString(" ") in dynamicStops) {
                return true
            }
        }

        return false
    }
}

package com.csorca.orcaaitu.domain.screenagent

sealed interface FastPathAction {
    data object PressBack : FastPathAction
    data object PressHome : FastPathAction
    data class StopSkydive(val goodbyeMessage: String) : FastPathAction
    data class OpenSettings(val section: String, val label: String) : FastPathAction
    data class OpenApp(val rawQuery: String, val target: ResolvedAppTarget) : FastPathAction
}

object SkydiveFastPath {
    private const val MAX_WORDS = 9
    private val PUNCT_REGEX = Regex("[.,!?;:\"'`~()\\[\\]{}]+")
    private val SPACE_REGEX = Regex("\\s+")

    private val TRAILING_FILLERS = listOf(
        "giup minh voi", "giup toi voi", "giup tao voi",
        "cho minh voi", "cho toi voi", "cho tao voi",
        "giup minh", "giup toi", "giup tao",
        "cho minh", "cho toi", "cho tao",
        "ho minh", "ho toi", "ho tao",
        "orca oi", "di nhe", "di nha",
        "nhe", "nha", "nhi", "di", "voi", "nao", "oi", "a", "luon", "ngay"
    )

    private val MULTI_STEP_TOKENS = setOf(
        "roi", "xong", "va", "nhan", "gui", "tim", "xem", "doc",
        "bam", "cham", "nhap", "go", "chup", "dat", "luu", "cuon",
        "vuot", "bat", "tat", "kiem", "tra", "xoa", "huy", "chuyen",
        "goi", "mo", "hoi", "viet", "soan", "phan", "tram", "bao",
        "nhieu", "thu", "cung", "nhu", "de", "sau"
    )

    private val BACK_PHRASES = setOf("quay lai", "tro lai", "back", "bam quay lai", "lui lai")
    private val HOME_PHRASES = setOf("ve man hinh chinh", "ra man hinh chinh", "man hinh chinh", "ve home", "ra home", "home")

    private val STOP_PHRASES = setOf(
        "tat orca", "tat tro ly", "tat tro ly orca", "tat che do orca",
        "dung orca", "dong orca", "tat skydive", "dung skydive",
        "tat o ca", "dung o ca", "nghi di", "thoi nghi", "nghi thoi",
        "tam biet", "tam biet orca", "bye orca", "cam on orca",
        "thoi nghi di cam on orca", "thoi xong viec roi nghi",
        "xong viec roi nghi", "xong roi nghi"
    )

    private val STT_APP_ALIASES = mapOf(
        "da lo" to "zalo",
        "gia lo" to "zalo",
        "du tup" to "youtube",
        "yu tup" to "youtube",
        "you tube" to "youtube",
        "fe buc" to "facebook",
        "phay buc" to "facebook",
        "fb" to "facebook",
        "mes" to "messenger",
        "mess" to "messenger",
        "me sen go" to "messenger",
        "te le" to "telegram",
        "te le gram" to "telegram",
        "ti tok" to "tiktok",
        "tic toc" to "tiktok",
        "co rom" to "chrome",
        "gu go map" to "google maps",
        "map" to "maps"
    )

    fun match(
        rawCommand: String,
        resolveApp: (String) -> ResolvedAppTarget?
    ): FastPathAction? {
        val cleaned = normalize(rawCommand)
        if (cleaned.isEmpty()) return null
        val words = cleaned.split(' ')
        if (words.size > MAX_WORDS) return null

        val stripped = stripTrailingFillers(cleaned)
        if (stripped.isEmpty()) return null

        if (stripped in STOP_PHRASES || cleaned in STOP_PHRASES) {
            return FastPathAction.StopSkydive("Tạm biệt bạn nhé, đã tắt chế độ Orca.")
        }
        if (stripped in BACK_PHRASES) {
            return FastPathAction.PressBack
        }
        if (stripped in HOME_PHRASES) {
            return FastPathAction.PressHome
        }

        val settingsPrefixes = listOf("mo trang cai dat ", "mo cai dat ", "vao cai dat ", "vao trang cai dat ")
        for (prefix in settingsPrefixes) {
            if (stripped.startsWith(prefix)) {
                val sectionRaw = stripped.removePrefix(prefix).trim()
                if (sectionRaw.isEmpty()) return null
                // Exact allowlist in ScreenIntentHelper permits valid names containing "bao" (thong bao, bao mat)
                val resolved = ScreenIntentHelper.resolveSettingsAction(sectionRaw) ?: return null
                return FastPathAction.OpenSettings(section = sectionRaw, label = resolved.second)
            }
        }

        val openPrefixes = listOf("mo ung dung ", "mo app ", "mo ", "vao ung dung ", "vao app ", "vao ")
        for (prefix in openPrefixes) {
            if (stripped.startsWith(prefix)) {
                val targetRaw = stripped.removePrefix(prefix).trim()
                if (targetRaw.isEmpty()) return null
                val aliased = STT_APP_ALIASES[targetRaw]
                if (aliased == null && containsMultiStepToken(targetRaw)) return null
                val canonical = aliased ?: targetRaw
                val resolved = resolveApp(canonical) ?: return null
                return FastPathAction.OpenApp(rawQuery = canonical, target = resolved)
            }
        }

        return null
    }

    private fun normalize(raw: String): String {
        return WakeWordMatcher.stripDiacritics(raw)
            .replace(PUNCT_REGEX, " ")
            .replace(SPACE_REGEX, " ")
            .trim()
    }

    private fun stripTrailingFillers(text: String): String {
        var cur = text.trim()
        var changed = true
        while (changed && cur.isNotEmpty()) {
            changed = false
            for (filler in TRAILING_FILLERS) {
                val suffix = " $filler"
                if (cur.endsWith(suffix)) {
                    cur = cur.removeSuffix(suffix).trim()
                    changed = true
                    break
                }
            }
        }
        return cur
    }

    private fun containsMultiStepToken(clause: String): Boolean {
        val tokens = clause.split(' ')
        return tokens.any { it in MULTI_STEP_TOKENS }
    }
}

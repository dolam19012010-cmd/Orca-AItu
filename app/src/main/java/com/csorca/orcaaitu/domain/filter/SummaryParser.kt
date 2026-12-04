package com.csorca.orcaaitu.domain.filter

import androidx.compose.runtime.Immutable

@Immutable
enum class TaskStatus(val displayName: String, val badgeColor: String) {
    TODO("Phải làm", "#EF4444"),
    DONE("Đã làm", "#10B981"),
    PLANNED("Kế hoạch", "#F59E0B");

    fun getDisplayName(language: com.csorca.orcaaitu.ui.locale.AppLanguage): String = when (language) {
        com.csorca.orcaaitu.ui.locale.AppLanguage.VIETNAMESE -> displayName
        com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH -> when (this) {
            TODO -> "To-Do"
            DONE -> "Done"
            PLANNED -> "Planned"
        }
    }
}

@Immutable
data class TaskItem(
    val title: String,
    val source: String = "",
    val deadline: String = "",
    val status: TaskStatus = TaskStatus.TODO,
    val chatRefId: String? = null
)

@Immutable
data class ParsedSummary(
    val rawCleanText: String,
    val reasoningNotes: String? = null,
    // Phần 1: Phản biện & Lời khuyên
    val conciseAdvice: String,
    val criticalQuestions: List<String> = emptyList(),
    // Phần 2: Bảng nhiệm vụ 3 trạng thái
    val tasksToDo: List<TaskItem>,
    val tasksDone: List<TaskItem>,
    val tasksPlanned: List<TaskItem>
) {
    val totalTaskCount: Int
        get() = tasksToDo.size + tasksDone.size + tasksPlanned.size
}

object ScratchpadExtractor {

    private val SCRATCHPAD_REGEX = Regex(
        pattern = """<scratchpad>([\s\S]*?)(?:</scratchpad>|$)""",
        options = setOf(RegexOption.IGNORE_CASE)
    )

    private val NATIVE_THINK_REGEX = Regex(
        pattern = """<(?:think|thought|reasoning)>([\s\S]*?)(?:</(?:think|thought|reasoning)>|$)""",
        options = setOf(RegexOption.IGNORE_CASE)
    )

    private val STRIP_TAGS_REGEX = Regex("(?i)</?(answer|response|summary|output|scratchpad|think|thought|reasoning)>")
    private val CODE_BLOCK_OPEN_REGEX = Regex("(?m)^```[a-zA-Z]*\\s*$")
    private val CODE_BLOCK_CLOSE_REGEX = Regex("(?m)^```\\s*$")
    private val INTRO_BOILERPLATE_REGEX = Regex("(?i)^(dưới đây là|here is the|bản tóm tắt|đây là bản tóm tắt).*?:\\s*\\n+")

    fun extractReasoning(rawText: String): String? {
        val scratchMatch = SCRATCHPAD_REGEX.find(rawText)
        val scratchContent = scratchMatch?.groups?.get(1)?.value?.trim()

        val thinkMatch = NATIVE_THINK_REGEX.find(rawText)
        val thinkContent = thinkMatch?.groups?.get(1)?.value?.trim()

        return when {
            !scratchContent.isNullOrBlank() && !thinkContent.isNullOrBlank() -> "$scratchContent\n$thinkContent"
            !scratchContent.isNullOrBlank() -> scratchContent
            !thinkContent.isNullOrBlank() -> thinkContent
            else -> null
        }
    }

    fun stripReasoning(rawText: String): String {
        return rawText
            .replace(SCRATCHPAD_REGEX, "")
            .replace(NATIVE_THINK_REGEX, "")
            .replace(STRIP_TAGS_REGEX, "")
            .replace(CODE_BLOCK_OPEN_REGEX, "")
            .replace(CODE_BLOCK_CLOSE_REGEX, "")
            .replace(INTRO_BOILERPLATE_REGEX, "")
            .trim()
    }
}

object SummaryParser {

    private val MARKDOWN_TAGS_REGEX = Regex("(?i)</?(answer|response|summary|output|think|thought|scratchpad|reasoning)>")
    private val BOLD_STARS_REGEX = Regex("\\*\\*")
    private val UNDERLINE_REGEX = Regex("__")
    private val BACKTICK_REGEX = Regex("`")
    private val QUESTION_BULLET_START_REGEX = Regex("^\\?\\s*")
    private val QUESTION_BULLET_MID_REGEX = Regex("(?<=\\s)\\?\\s*")
    private val BRACKET_STRIP_REGEX = Regex("\\[(.*?)\\]")
    private val CHAT_REF_ID_REGEX = Regex("""\[#([ztmo][0-9a-z]{4})\]""", RegexOption.IGNORE_CASE)
    private val MULTI_HSPACE_REGEX = Regex("""[ \t]{2,}""")

    private val ADVICE_BULLET_PREFIX_REGEX = Regex("""^([\\-•*]\s*|\d+\.\s*)""")
    private val ADVICE_BOLD_HEADER_REGEX = Regex("""^\*\*([^*]+)\*\*:?\s*""")
    private val ADVICE_BRACKETED_HEADER_REGEX = Regex("""^\[[^\]]*\]:?\s*""")
    private val ADVICE_PARENTHESIZED_HEADER_REGEX = Regex("""^\([^)]*\):?\s*""")
    private val ADVICE_PERSONA_LEFTOVERS_REGEX = Regex("""^(?i)[a-zA-ZÀ-ỹ\s\-&]+[\])]:?\s*""")
    private val ADVICE_LABEL_PREFIXES_REGEX = Regex("""^(?i)(lời nhắn & điểm lưu ý|lời nhắn nhẹ nhàng|lời nhắn|lời khuyên|lưu ý tinh tế|điểm cần chú ý|tóm tắt trọng tâm|ghi chú nhanh|lưu ý nhanh|chú ý|tóm tắt|gentle message|core summary|strategic advice|quick note|subtle notes|points of attention|critical questions|urgent notice|advice|note|notes|summary)[:\-–]+\s*""")
    private val ADVICE_HEADER_SYMBOLS_REGEX = Regex("""^[#:>]+""")

    private val NUMBERED_LIST_ITEM_REGEX = Regex("""^\d+\..*""")

    private val TASK_LINE_PREFIX_REGEX = Regex("^[\\-•*\\d.]+\\s*")
    private val TASK_LEADING_EMOJI_REGEX = Regex("^[📌🔴🟡🟢▸▪→✅⏰⚡]+\\s*")
    private val TASK_LINE_CHECKBOX_REGEX = Regex("^\\[[ xX]?\\]\\s*")
    private val PLACEHOLDER_NORMALIZE_REGEX = Regex("[\\p{P}\\p{S}]")

    private val STANDALONE_ADVICE_HEADERS = setOf(
        "lời khuyên:", "lời nhắn:", "lưu ý:", "chú ý:",
        "lưu ý tinh tế:", "điểm cần chú ý:", "lời nhắn nhẹ nhàng:",
        "góc nhìn phản biện & lời khuyên:", "lời nhắn & điểm lưu ý:",
        "gentle message:", "core summary:", "strategic advice:",
        "quick note:", "subtle notes:", "points of attention:",
        "critical questions:", "urgent notice:", "advice:", "note:", "notes:"
    )

    private fun isBulletLine(trimmed: String): Boolean =
        trimmed.startsWith("-") || trimmed.startsWith("•") || trimmed.startsWith("*") ||
            trimmed.startsWith("?") || trimmed.matches(NUMBERED_LIST_ITEM_REGEX)

    private fun isPart1Header(lower: String, isBullet: Boolean): Boolean = !isBullet && (
        lower.contains("phần 1") ||
            lower.contains("part 1") ||
            lower.contains("section 1") ||
            lower.contains("[phan_1]") ||
            lower.contains("[part_1]") ||
            (lower.contains("góc nhìn") && lower.contains("phản biện")) ||
            (lower.contains("advice") && lower.contains("note")) ||
            lower.startsWith("=== phần 1") ||
            lower.startsWith("### phần 1") ||
            lower.startsWith("=== part 1") ||
            lower.startsWith("### part 1") ||
            ((lower.startsWith("#") || lower.startsWith("=")) && (
                lower.contains("lời khuyên") || lower.contains("lời nhắn") || lower.contains("lưu ý") ||
                    lower.contains("advice") || lower.contains("note") || lower.contains("notes")
                ))
        )

    private fun isToDoHeader(lower: String, isBullet: Boolean): Boolean =
        lower.contains("nhiệm vụ phải làm") || lower.contains("việc cần làm") ||
            (lower.contains("to-do") && !isBullet) || (lower.contains("todo") && !isBullet)

    private fun isDoneHeader(lower: String, isBullet: Boolean): Boolean =
        lower.contains("nhiệm vụ đã làm") || lower.contains("việc đã làm") ||
            (lower.contains("done") && !isBullet) || (lower.contains("completed") && !isBullet)

    private fun isPlannedHeader(lower: String, isBullet: Boolean): Boolean =
        lower.contains("kế hoạch dự kiến") || lower.contains("việc dự kiến") ||
            (lower.contains("planned") && !isBullet) || (lower.contains("upcoming") && !isBullet)

    private fun isPart2BoardHeader(lower: String, isBullet: Boolean): Boolean = !isBullet && (
        lower.contains("phần 2") ||
            lower.contains("part 2") ||
            lower.contains("[phan_2]") ||
            lower.contains("[part_2]") ||
            lower.contains("bảng điều phối") ||
            lower.contains("task dispatch board") ||
            lower.contains("nhiệm vụ điều phối")
        )

    private fun isPart2OrTaskHeader(lower: String, isBullet: Boolean): Boolean =
        isToDoHeader(lower, isBullet) ||
            isDoneHeader(lower, isBullet) ||
            isPlannedHeader(lower, isBullet) ||
            isPart2BoardHeader(lower, isBullet)

    fun cleanMarkdown(text: String): String {
        return text
            .replace(CHAT_REF_ID_REGEX, "")
            .replace(MARKDOWN_TAGS_REGEX, "")
            .replace(BOLD_STARS_REGEX, "")
            .replace(UNDERLINE_REGEX, "")
            .replace(BACKTICK_REGEX, "")
            // Only clean question marks if they were used as bullets or stray formatting with leading space
            .replace(QUESTION_BULLET_START_REGEX, "")
            .replace(QUESTION_BULLET_MID_REGEX, "")
            .replace(BRACKET_STRIP_REGEX, "$1")
            .replace(MULTI_HSPACE_REGEX, " ")
            .trim()
    }

    fun cleanAdviceLine(line: String): String {
        val trimmed = line.trim()
        if (trimmed.isBlank()) return ""

        // Preserve bullet (- , * , • ) or numbered list (1. , 2. ) prefix
        val bulletMatch = ADVICE_BULLET_PREFIX_REGEX.find(trimmed)
        val prefix = bulletMatch?.value ?: ""
        var rest = trimmed.substring(prefix.length).trim()

        // Strip markdown bold wrappers around header label e.g. **Lời khuyên**: or **Lời Nhắn**:
        rest = rest.replace(ADVICE_BOLD_HEADER_REGEX, "$1: ")

        // Strip bracketed headers e.g. [Nhẹ Nhàng], [Lời Nhắn], [Persona]
        rest = rest.replace(ADVICE_BRACKETED_HEADER_REGEX, "")
        rest = rest.replace(ADVICE_PARENTHESIZED_HEADER_REGEX, "")

        // Strip trailing bracket persona leftovers e.g. "Nhẹ Nhàng]:", "Cố Vấn]:"
        rest = rest.replace(ADVICE_PERSONA_LEFTOVERS_REGEX, "")

        // Strip label prefixes e.g. "Lời khuyên:", "Lời nhắn:", "Lưu ý tinh tế:"
        rest = rest.replace(
            ADVICE_LABEL_PREFIXES_REGEX,
            ""
        )

        // Strip markdown header symbols like # or > from the beginning of rest
        rest = rest.replace(ADVICE_HEADER_SYMBOLS_REGEX, "").trim()

        val cleanedRest = cleanMarkdown(rest)
        if (cleanedRest.isBlank()) return ""

        return if (prefix.isNotBlank()) {
            val normPrefix = if (prefix.endsWith(" ")) prefix else "$prefix "
            "$normPrefix$cleanedRest"
        } else {
            cleanedRest
        }
    }

    /**
     * Cleans advice/greeting text by stripping persona tags (e.g. "[Nhẹ Nhàng]:", "Nhẹ Nhàng]:")
     * and boilerplate label prefixes like "Lời nhắn:", "Lời khuyên:".
     * Preserves bullet markers and numbered list prefixes intact across lines.
     */
    fun cleanAdviceText(text: String): String {
        if (text.isBlank()) return ""
        val lines = text.lines()
        val cleanedLines = lines.mapNotNull { line ->
            val cleaned = cleanAdviceLine(line)
            if (cleaned.isNotBlank()) cleaned else null
        }
        return cleanedLines.joinToString("\n").trim()
    }

    fun hasPart2Header(rawText: String): Boolean {
        if (rawText.isBlank()) return false
        return ScratchpadExtractor.stripReasoning(rawText).lines().any { line ->
            val trimmed = line.trim()
            if (trimmed.isBlank()) return@any false
            val lower = trimmed.lowercase()
            val isBullet = isBulletLine(trimmed)
            isPart2OrTaskHeader(lower, isBullet)
        }
    }

    private fun isPlaceholderTaskTitle(title: String): Boolean {
        val norm = title.lowercase()
            .replace(PLACEHOLDER_NORMALIZE_REGEX, " ")
            .replace(MULTI_HSPACE_REGEX, " ")
            .trim()
        if (norm.isEmpty()) return true
        if (norm == "không có" || norm == "không" || norm == "none" || norm == "n a" || norm == "trống") {
            return true
        }
        return norm.startsWith("không có nhiệm vụ") ||
            norm.startsWith("không có việc") ||
            norm.startsWith("chưa có nhiệm vụ") ||
            norm.startsWith("chưa có việc") ||
            norm.startsWith("no tasks") ||
            norm.startsWith("no new tasks") ||
            norm.startsWith("no actionable")
    }

    private fun isStructuredNonBulletTaskLine(trimmed: String): Boolean {
        if (!trimmed.contains('|')) return false
        if (trimmed.startsWith("(") && trimmed.endsWith(")")) return false
        val strippedDivider = trimmed.replace("|", "").replace("-", "").replace(":", "").trim()
        if (strippedDivider.isEmpty()) return false
        val lower = trimmed.lowercase()
        if (lower.startsWith("=== ") || lower.startsWith("### ")) return false
        val firstCell = trimmed.trim().trim('|').substringBefore('|').trim().lowercase()
        if (firstCell in setOf("nhiệm vụ", "tên nhiệm vụ", "công việc", "task", "tasks")) return false
        return lower.contains("nguồn:") || lower.contains("hạn:") || lower.contains("hạn chót:") ||
            lower.contains("mục tiêu:") || lower.contains("thời gian:") ||
            lower.contains("source:") || lower.contains("due:") || lower.contains("deadline:") ||
            lower.contains("target:") || lower.contains("time:")
    }

    fun hasStructuredHeaders(rawText: String): Boolean {
        if (rawText.isBlank()) return false
        return ScratchpadExtractor.stripReasoning(rawText).lines().any { line ->
            val trimmed = line.trim()
            if (trimmed.isBlank()) return@any false
            val lower = trimmed.lowercase()
            val isBullet = isBulletLine(trimmed)
            isPart1Header(lower, isBullet) || isPart2OrTaskHeader(lower, isBullet)
        }
    }

    /**
     * Produces a clean live preview during SSE streaming by stripping scratchpad/reasoning blocks,
     * Part 1 headers, and hiding raw Part 2 markdown task markup once task extraction begins.
     */
    fun extractLiveAdvicePreview(rawText: String, isEnglish: Boolean = false): String {
        val cleaned = ScratchpadExtractor.stripReasoning(rawText)
        if (cleaned.isBlank()) return ""

        val adviceLines = mutableListOf<String>()
        var part2Started = false

        for (line in cleaned.lines()) {
            val trimmed = line.trim()
            if (trimmed.isBlank()) continue
            val lower = trimmed.lowercase()
            val isBullet = isBulletLine(trimmed)

            if (isPart1Header(lower, isBullet) || (!isBullet && lower in STANDALONE_ADVICE_HEADERS)) {
                continue
            }
            if (isPart2OrTaskHeader(lower, isBullet)) {
                part2Started = true
                break
            }

            val cleanedLine = cleanAdviceLine(trimmed)
            if (cleanedLine.isNotBlank()) {
                adviceLines.add(cleanedLine)
            }
        }

        val advice = adviceLines.joinToString("\n").trim()
        if (!part2Started) return advice

        val status = if (isEnglish) "⏳ Extracting tasks..." else "⏳ Đang trích xuất danh sách nhiệm vụ..."
        return if (advice.isNotBlank()) "$advice\n\n$status" else status
    }

    /**
     * Formats a [ParsedSummary] into human-readable plain text for clipboard sharing without raw XML/markdown tags.
     */
    fun formatForClipboard(parsed: ParsedSummary, isEnglish: Boolean = false): String {
        val sb = StringBuilder()
        val advice = cleanAdviceText(parsed.conciseAdvice).ifBlank { parsed.conciseAdvice }.trim()
        if (advice.isNotBlank()) {
            sb.append(advice)
        }

        fun appendTaskGroup(header: String, tasks: List<TaskItem>) {
            if (tasks.isEmpty()) return
            if (sb.isNotEmpty()) sb.append("\n\n")
            sb.append(header)
            for (task in tasks) {
                sb.append("\n- ").append(task.title)
                if (task.deadline.isNotBlank()) {
                    sb.append(" (⏰ ").append(task.deadline).append(")")
                }
                if (task.source.isNotBlank()) {
                    sb.append(" — ").append(task.source)
                }
            }
        }

        appendTaskGroup(if (isEnglish) "📌 To-Do" else "📌 Việc cần làm", parsed.tasksToDo)
        appendTaskGroup(if (isEnglish) "🗓 Planned" else "🗓 Kế hoạch", parsed.tasksPlanned)
        appendTaskGroup(if (isEnglish) "✅ Done" else "✅ Đã xong", parsed.tasksDone)

        return sb.toString().trim().ifBlank { parsed.rawCleanText.trim() }
    }

    /**
     * Parses the AI response into 2 distinct executive sections:
     * Section 1: Critical Thinking, Doubts, Contradictions, and Concise Advice.
     * Section 2: Task Dispatch Board (To-Do, Done, Planned) with clear deadlines.
     */
    fun parse(rawText: String): ParsedSummary {
        val reasoning = ScratchpadExtractor.extractReasoning(rawText)
        val cleaned = ScratchpadExtractor.stripReasoning(rawText)

        val adviceLines = mutableListOf<String>()
        val tasksToDo = mutableListOf<TaskItem>()
        val tasksDone = mutableListOf<TaskItem>()
        val tasksPlanned = mutableListOf<TaskItem>()

        var currentSection = 0 // 1: Advice/Questions, 2: To-Do, 3: Done, 4: Planned

        val lines = cleaned.lines()
        for (line in lines) {
            val trimmed = line.trim()
            val lower = trimmed.lowercase()
            if (trimmed.isBlank()) continue

            val isBullet = isBulletLine(trimmed)

            // Section Heading checks (Must not be a bullet item)
            when {
                isPart1Header(lower, isBullet) -> {
                    currentSection = 1
                    continue
                }
                isToDoHeader(lower, isBullet) -> {
                    currentSection = 2
                    continue
                }
                isDoneHeader(lower, isBullet) -> {
                    currentSection = 3
                    continue
                }
                isPlannedHeader(lower, isBullet) -> {
                    currentSection = 4
                    continue
                }
                isPart2BoardHeader(lower, isBullet) -> {
                    currentSection = 2
                    continue
                }
            }

            // Section 1 parsing: Advice / Gentle message / Bullet points / Numbered lists / Paragraphs
            if (currentSection in 0..1) {
                // Skip standalone label lines that are solely a header without content
                val isStandaloneHeader = !isBullet && lower in STANDALONE_ADVICE_HEADERS
                if (isStandaloneHeader) {
                    currentSection = 1
                    continue
                }

                val cleanedLine = cleanAdviceLine(trimmed)
                if (cleanedLine.isNotBlank()) {
                    adviceLines.add(cleanedLine)
                    currentSection = 1
                }
            }

            // Section 2, 3, 4: Tasks parsing
            if (currentSection in 2..4) {
                if (trimmed.startsWith("-") || trimmed.startsWith("•") || trimmed.startsWith("*") || trimmed.startsWith("[") || trimmed.matches(NUMBERED_LIST_ITEM_REGEX) || isStructuredNonBulletTaskLine(trimmed)) {
                    val taskItem = parseTaskLine(trimmed, when (currentSection) {
                        2 -> TaskStatus.TODO
                        3 -> TaskStatus.DONE
                        else -> TaskStatus.PLANNED
                    })
                    if (taskItem != null) {
                        when (currentSection) {
                            2 -> tasksToDo.add(taskItem)
                            3 -> tasksDone.add(taskItem)
                            4 -> tasksPlanned.add(taskItem)
                        }
                    }
                } else if (trimmed.startsWith("Hạn:") || trimmed.startsWith("Hạn chót:") || trimmed.startsWith("Nguồn:") || trimmed.startsWith("Thời gian:") ||
                    trimmed.startsWith("Due:") || trimmed.startsWith("Deadline:") || trimmed.startsWith("Source:") || trimmed.startsWith("Time:") ||
                    trimmed.startsWith("Target:") || trimmed.startsWith("Goal:")) {
                    // This was a sub-line attached to the previous task
                    val targetList = when (currentSection) {
                        2 -> tasksToDo
                        3 -> tasksDone
                        else -> tasksPlanned
                    }
                    val lastTask = targetList.lastOrNull()
                    if (lastTask != null) {
                        targetList.removeAt(targetList.size - 1)
                        val refMatch = CHAT_REF_ID_REGEX.find(trimmed)
                        val subChatRefId = refMatch?.groupValues?.get(1)?.lowercase()
                        val cleanedTrimmed = trimmed.replace(CHAT_REF_ID_REGEX, "").trim()

                        var s = lastTask.source
                        var d = lastTask.deadline
                        val subParts = cleanedTrimmed.split("•", "|")
                        for (part in subParts) {
                            val lowerPart = part.trim().lowercase()
                            if (lowerPart.startsWith("nguồn:") || lowerPart.startsWith("source:") || lowerPart.startsWith("from:")) s = cleanMarkdown(part.trim().substringAfter(":"))
                            if (lowerPart.startsWith("hạn:") || lowerPart.startsWith("hạn chót:") || lowerPart.startsWith("thời gian:") ||
                                lowerPart.startsWith("due:") || lowerPart.startsWith("deadline:") || lowerPart.startsWith("time:") || lowerPart.startsWith("target:") || lowerPart.startsWith("goal:")) {
                                d = cleanMarkdown(part.trim().substringAfter(":"))
                            }
                        }
                        targetList.add(lastTask.copy(source = s, deadline = d, chatRefId = subChatRefId ?: lastTask.chatRefId))
                    }
                }
            }
        }

        val advice = adviceLines.joinToString("\n").trim()
        val finalAdvice = if (advice.isNotBlank()) {
            advice
        } else {
            cleaned.lines().firstOrNull { it.isNotBlank() }?.let { cleanMarkdown(it) }.orEmpty()
        }

        // Deduplicate tasks to avoid repeated items
        val distinctToDo = tasksToDo.distinctBy { it.title.lowercase().trim() }
        val distinctDone = tasksDone.distinctBy { it.title.lowercase().trim() }
        val distinctPlanned = tasksPlanned.distinctBy { it.title.lowercase().trim() }

        return ParsedSummary(
            rawCleanText = cleaned,
            reasoningNotes = reasoning,
            conciseAdvice = finalAdvice,
            criticalQuestions = emptyList(),
            tasksToDo = distinctToDo,
            tasksDone = distinctDone,
            tasksPlanned = distinctPlanned
        )
    }

    private fun parseTaskLine(line: String, status: TaskStatus): TaskItem? {
        if (line.isBlank()) return null

        val refMatch = CHAT_REF_ID_REGEX.find(line)
        val chatRefId = refMatch?.groupValues?.get(1)?.lowercase()
        val cleanLineWithoutRef = line.replace(CHAT_REF_ID_REGEX, "").trim().trim('|').trim()

        // Format expected: [Title] | Nguồn: [Source] | Hạn chót: [Deadline]
        val parts = cleanLineWithoutRef.split("|").map { it.trim() }
        var rawTitle = parts.getOrNull(0) ?: cleanLineWithoutRef
        // Strip leading emoji markers, bullet / number prefix, and markdown checkboxes
        rawTitle = rawTitle.replace(TASK_LEADING_EMOJI_REGEX, "")
        rawTitle = rawTitle.replace(TASK_LINE_PREFIX_REGEX, "")
        rawTitle = rawTitle.replace(TASK_LINE_CHECKBOX_REGEX, "")
        rawTitle = rawTitle.trim()
        val title = cleanMarkdown(rawTitle)
        if (title.isBlank() || isPlaceholderTaskTitle(title)) return null

        var source = ""
        var deadline = ""

        for (i in 1 until parts.size) {
            val part = parts[i]
            val lower = part.lowercase()
            when {
                lower.startsWith("nguồn:") || lower.startsWith("source:") || lower.startsWith("from:") -> source = cleanMarkdown(part.substringAfter(":"))
                lower.startsWith("hạn chót:") || lower.startsWith("hạn:") || lower.startsWith("thời gian:") || lower.startsWith("mục tiêu:") ||
                lower.startsWith("due:") || lower.startsWith("deadline:") || lower.startsWith("time:") || lower.startsWith("target:") || lower.startsWith("goal:") -> {
                    deadline = cleanMarkdown(part.substringAfter(":"))
                }
                source.isBlank() -> source = cleanMarkdown(part)
                deadline.isBlank() -> deadline = cleanMarkdown(part)
            }
        }

        return TaskItem(
            title = title,
            source = source,
            deadline = deadline,
            status = status,
            chatRefId = chatRefId
        )
    }
}

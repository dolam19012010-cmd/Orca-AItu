package com.csorca.orcaaitu.domain.assistant

import com.csorca.orcaaitu.data.local.NotificationDao
import com.csorca.orcaaitu.data.local.NotificationEntity
import com.csorca.orcaaitu.domain.filter.NotificationFilter
import com.csorca.orcaaitu.domain.notes.NoteCatalogItem
import com.csorca.orcaaitu.domain.notes.SharedNoteRepository
import com.csorca.orcaaitu.ui.locale.AppLanguage
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.TimeZone

/**
 * Stage 1: ContextPacker
 *
 * Packs a lightweight index containing note metadata (ID, title, isPrivate, updatedAt)
 * and a 24-hour notification sender/app overview.
 *
 * CRITICAL SECURITY INVARIANT:
 * Zero bytes of private note content are accessed or emitted.
 */
class ContextPacker(
    private val noteRepository: SharedNoteRepository,
    private val notificationDao: NotificationDao
) {

    fun getRealTimeAnchorLine(timestamp: Long = System.currentTimeMillis()): String =
        Companion.getRealTimeAnchorLine(timestamp)

    suspend fun pack(
        userPrompt: String,
        preloadedNotifications: List<NotificationEntity>? = null,
        timezoneId: String = "Asia/Ho_Chi_Minh",
        language: AppLanguage = AppLanguage.VIETNAMESE
    ): PackagedContext {
        val zoneId = resolveTimeZone(timezoneId).toZoneId()

        val catalogItems = try {
            noteRepository.getCatalogForAi()
        } catch (e: Exception) {
            emptyList()
        }

        val rawNotifications = preloadedNotifications ?: try {
            notificationDao.getNotificationsWithin24Hours(limit = 300)
        } catch (e: Exception) {
            emptyList()
        }
        val notifications = rawNotifications.filterNot {
            NotificationFilter.containsSystemCommandInjection(it.content) ||
                NotificationFilter.containsSystemCommandInjection(it.sender)
        }

        val catalogText = buildCatalogSnippet(catalogItems, zoneId)
        val notificationSummaryText = buildNotificationSummarySnippet(notifications, zoneId)

        // Conditional Adaptive Message Compression (Round 1 only)
        val totalCount = notifications.size
        val processedCount = notifications.count { it.isProcessed }
        val isCompressionActive = shouldCompress(totalCount, processedCount)

        val notificationsForCoalesce = if (isCompressionActive) {
            notifications.map { notif ->
                if (notif.isProcessed) {
                    notif.copy(content = compressMessageContent(notif.content))
                } else {
                    notif // Unprocessed messages: keep 100% verbatim
                }
            }
        } else {
            notifications // Keep 100% verbatim
        }

        val coalesceResult = MessageCoalescer.coalesce(
            notifications = notificationsForCoalesce,
            assignTicketIds = true,
            sanitizePii = false
        )
        val ticketedDetail = MessageCoalescer.formatForPrompt(coalesceResult, withTicketIds = true)

        val fullPrompt = buildString {
            appendLine(getRealTimeAnchorLine(System.currentTimeMillis(), timezoneId, language))
            appendLine()
            appendLine("=== DANH MỤC KHO GHI CHÚ (MỤC LỤC NHẸ - 0 BYTE NỘI DUNG RIÊNG TƯ) ===")
            appendLine(catalogText)
            appendLine()
            appendLine("=== TỔNG QUAN TIN NHẮN 24H GẦN ĐÂY ===")
            appendLine(notificationSummaryText)
            if (notifications.isNotEmpty() && ticketedDetail.isNotBlank() && ticketedDetail != "(Không có tin nhắn liên quan nào)") {
                appendLine()
                appendLine("=== CHI TIẾT TIN NHẮN 24H KÈM VÉ ID (ĐỂ NHẬN DIỆN VÀ XÓA SPAM) ===")
                appendLine(ticketedDetail)
            }
            appendLine()
            appendLine("=== YÊU CẦU CỦA NGƯỜI DÙNG ===")
            appendLine(userPrompt.trim())
        }

        return PackagedContext(
            userPrompt = userPrompt,
            catalogItems = catalogItems,
            catalogPromptSnippet = catalogText,
            notificationSummarySnippet = notificationSummaryText,
            fullOverviewPrompt = fullPrompt,
            ticketMap = coalesceResult.ticketMap
        )
    }

    private fun buildCatalogSnippet(items: List<NoteCatalogItem>, zoneId: ZoneId): String {
        if (items.isEmpty()) {
            return "(Kho ghi chú hiện tại đang trống)"
        }

        return items.joinToString("\n") { item ->
            val privacyTag = if (item.isPrivate) "[🔒 RIÊNG TƯ - CHỈ POINTER CỤC BỘ]" else "[Thường]"
            val createdStr = formatDateTime(item.createdAt, zoneId)
            val updatedStr = formatDateTime(item.updatedAt, zoneId)
            "- [ID: ${item.id}] ${if (item.isPinned) "[📌 ĐÃ GHIM] " else ""}\"${item.title}\" $privacyTag | Tạo: $createdStr | Cập nhật: $updatedStr"
        }
    }

    private fun buildNotificationSummarySnippet(notifications: List<NotificationEntity>, zoneId: ZoneId): String {
        if (notifications.isEmpty()) {
            return "(Không có thông báo/tin nhắn mới trong 24 giờ qua)"
        }

        // Group by appName/package and sender
        val grouped = notifications.groupBy { notification ->
            val app = notification.appName.ifBlank { notification.appPackage }
            val sender = notification.sender.ifBlank { "Không rõ người gửi" }
            "$app: $sender"
        }

        return grouped.entries.joinToString("\n") { (key, list) ->
            val latest = list.maxByOrNull { it.timestamp }
            val latestTime = latest?.let { formatTime(it.timestamp, zoneId) }.orEmpty()
            val timeSuffix = if (latestTime.isNotBlank()) " (Gần nhất lúc $latestTime)" else ""
            "- $key: ${list.size} tin nhắn$timeSuffix"
        }
    }

    companion object {
        val vnLocale = Locale("vi", "VN")
        val vnTimeZone: TimeZone = TimeZone.getTimeZone("Asia/Ho_Chi_Minh")
        private val CATALOG_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
        private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        private val EN_ANCHOR_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("EEEE, MMMM dd, yyyy 'at' HH:mm", Locale.US)
        private val VI_DAY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE", vnLocale)
        private val VI_REST_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("'ngày' dd/MM/yyyy 'lúc' HH:mm", vnLocale)

        private val GREETING_PREFIX_REGEX = Regex(
            """^(?:dạ\s+|vâng\s+|alo\s+|xin\s+chào\s+|chào\s+(?:bạn|anh|chị|em|cả\s+nhà|mọi\s+người|mn)\s*[,.-]?\s*)+""",
            RegexOption.IGNORE_CASE
        )
        private val LEAD_IN_REGEX = Regex(
            """^(?:cho\s+em\s+hỏi\s+(?:là\s+)?|cho\s+mình\s+hỏi\s+(?:là\s+)?|bạn\s+cho\s+mình\s+hỏi\s+|em\s+báo\s+(?:với\s+)?(?:anh|chị)\s+(?:là\s+)?|anh\s+ơi\s+|chị\s+ơi\s+|em\s+ơi\s+)""",
            RegexOption.IGNORE_CASE
        )
        private val CLOSING_PARTICLE_REGEX = Regex(
            """\s+(?:nhé|nha|nhá|nhe|ạ|với\s+ạ|giúp\s+em\s+với\s+ạ|giúp\s+em\s+nhé|đó\s+ạ|nhe\s+bạn)\s*([.!?]*)$""",
            RegexOption.IGNORE_CASE
        )
        private val MULTI_HSPACE_REGEX = Regex("""[ \t]+""")
        private val MULTI_NEWLINE_REGEX = Regex("""\n{2,}""")

        fun formatDateTime(timestamp: Long, zoneId: ZoneId): String {
            return try {
                Instant.ofEpochMilli(timestamp).atZone(zoneId).format(CATALOG_DATE_FORMATTER)
            } catch (_: Exception) {
                "$timestamp"
            }
        }

        fun formatTime(timestamp: Long, zoneId: ZoneId): String {
            return try {
                Instant.ofEpochMilli(timestamp).atZone(zoneId).format(TIME_FORMATTER)
            } catch (_: Exception) {
                ""
            }
        }

        fun resolveTimeZone(timezoneId: String): TimeZone {
            val clean = timezoneId.trim()
            if (clean.isBlank()) return vnTimeZone
            return try {
                val tz = TimeZone.getTimeZone(clean)
                if (tz.id.equals("GMT", ignoreCase = true) && !clean.equals("GMT", ignoreCase = true) && !clean.equals("UTC", ignoreCase = true)) {
                    vnTimeZone
                } else {
                    tz
                }
            } catch (_: Exception) {
                vnTimeZone
            }
        }

        fun getRealTimeAnchorLine(
            timestamp: Long = System.currentTimeMillis(),
            timezoneId: String = "Asia/Ho_Chi_Minh",
            language: AppLanguage = AppLanguage.VIETNAMESE
        ): String {
            val tz = resolveTimeZone(timezoneId)
            val zoned = Instant.ofEpochMilli(timestamp).atZone(tz.toZoneId())
            return if (language == AppLanguage.ENGLISH) {
                "⏰ Current Time: ${zoned.format(EN_ANCHOR_FORMATTER)} (Timezone: ${tz.id})"
            } else {
                val rawDay = zoned.format(VI_DAY_FORMATTER)
                val capitalizedDay = rawDay.split(" ").joinToString(" ") { word ->
                    word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(vnLocale) else it.toString() }
                }
                val rest = zoned.format(VI_REST_FORMATTER)
                "⏰ Thời điểm hiện tại: $capitalizedDay, $rest (Múi giờ: ${tz.id})"
            }
        }

        fun shouldCompress(totalCount: Int, processedCount: Int): Boolean {
            return totalCount >= 20 && processedCount >= 10 && (processedCount.toDouble() / totalCount) >= 0.6
        }

        fun compressMessageContent(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.length <= 25) return trimmed

            var text = GREETING_PREFIX_REGEX.replace(trimmed, "")
            text = LEAD_IN_REGEX.replace(text, "")
            text = CLOSING_PARTICLE_REGEX.replace(text, "$1")
            text = text.replace(MULTI_HSPACE_REGEX, " ")
                .replace(MULTI_NEWLINE_REGEX, "\n")
                .trim()

            return if (text.isNotBlank()) text else trimmed
        }
    }
}

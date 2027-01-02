package com.csorca.orcaaitu.domain.assistant

import androidx.compose.runtime.Immutable
import com.csorca.orcaaitu.data.local.NotificationEntity
import com.csorca.orcaaitu.domain.filter.PiiSanitizer
import com.csorca.orcaaitu.service.ChatIntentManager
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Immutable
data class CoalescedMessageItem(
    val id: Long,
    val ticketId: Int? = null,
    val content: String,
    val timestamp: Long
)

@Immutable
data class SpeakerTurn(
    val speaker: String,
    val startTimestamp: Long,
    val messages: List<CoalescedMessageItem>
) {
    val lastTimestamp: Long
        get() = messages.lastOrNull()?.timestamp ?: startTimestamp
}

@Immutable
data class CoalescedConversation(
    val appName: String,
    val appPackage: String,
    val conversationTitle: String,
    val turns: List<SpeakerTurn>
)

@Immutable
data class CoalesceResult(
    val conversations: List<CoalescedConversation>,
    val ticketMap: Map<Int, Long>,
    val totalMessageCount: Int
)

object MessageCoalescer {

    const val COALESCE_WINDOW_MS = 180_000L
    const val MAX_TURN_DURATION_MS = 15 * 60 * 1000L

    private val SENDER_PAREN_GROUP_REGEX = Regex("""^(.+?)\s*\((.+?)\)$""")
    private val GROUP_ARROW_SENDER_REGEX = Regex("""^(.+?)\s*>\s*(.+)$""")
    private val GROUP_CONTENT_PREFIX_REGEX = Regex("""^((?=.*\p{L})[\p{L}0-9_ ]{2,25}):\s+(.*)""", RegexOption.DOT_MATCHES_ALL)
    private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())

    fun resolveConversationTitle(notif: NotificationEntity): String {
        val sender = notif.sender.trim()

        val parenMatch = SENDER_PAREN_GROUP_REGEX.find(sender)
        if (parenMatch != null) {
            val group = parenMatch.groupValues[2].trim()
            if (group.isNotBlank()) return group
        }

        val arrowMatch = GROUP_ARROW_SENDER_REGEX.find(sender)
        if (arrowMatch != null) {
            val group = arrowMatch.groupValues[1].trim()
            if (group.isNotBlank()) return group
        }

        return sender.ifBlank { "Hội thoại không tên" }
    }

    fun resolveSpeaker(notif: NotificationEntity, conversationTitle: String): String {
        val sender = notif.sender.trim()

        val parenMatch = SENDER_PAREN_GROUP_REGEX.find(sender)
        if (parenMatch != null) {
            val speaker = parenMatch.groupValues[1].trim()
            if (speaker.isNotBlank()) return speaker
        }

        val arrowMatch = GROUP_ARROW_SENDER_REGEX.find(sender)
        if (arrowMatch != null) {
            val speaker = arrowMatch.groupValues[2].trim()
            if (speaker.isNotBlank()) return speaker
        }

        if (isGroupHint(conversationTitle)) {
            val prefixMatch = GROUP_CONTENT_PREFIX_REGEX.find(notif.content.trim())
            if (prefixMatch != null) {
                val candidate = prefixMatch.groupValues[1].trim()
                if (candidate.isNotBlank()) return candidate
            }
        }

        return sender.ifBlank { "Người gửi ẩn danh" }
    }

    fun cleanContent(notif: NotificationEntity, resolvedSpeaker: String): String {
        val content = notif.content.trim()
        val prefixMatch = GROUP_CONTENT_PREFIX_REGEX.find(content)
        if (prefixMatch != null) {
            val extractedSpeaker = prefixMatch.groupValues[1].trim()
            if (extractedSpeaker.equals(resolvedSpeaker, ignoreCase = true)) {
                return prefixMatch.groupValues[2].trim()
            }
        }
        return content
    }

    private fun isGroupHint(conversationTitle: String): Boolean {
        val lower = conversationTitle.lowercase(Locale.ROOT)
        return lower.contains("nhóm") ||
               lower.contains("group") ||
               lower.contains("team") ||
               lower.contains("dự án")
    }

    fun coalesce(
        notifications: List<NotificationEntity>,
        assignTicketIds: Boolean = false,
        sanitizePii: Boolean = true
    ): CoalesceResult {
        if (notifications.isEmpty()) {
            return CoalesceResult(
                conversations = emptyList(),
                ticketMap = emptyMap(),
                totalMessageCount = 0
            )
        }

        val sorted = notifications.sortedWith(
            compareBy<NotificationEntity> { it.timestamp }.thenBy { it.id }
        )

        val groupedByApp = sorted.groupBy { notif ->
            notif.appName.ifBlank { notif.appPackage.ifBlank { "Ứng dụng khác" } }
        }

        var currentTicketIndex = 1
        val ticketMap = mutableMapOf<Int, Long>()
        val resultConversations = mutableListOf<CoalescedConversation>()

        for ((appName, appList) in groupedByApp) {
            val groupedByConv = appList.groupBy { resolveConversationTitle(it) }

            for ((convTitle, convList) in groupedByConv) {
                val turns = mutableListOf<SpeakerTurn>()
                var activeTurnSpeaker: String? = null
                var activeTurnStartTime: Long = 0L
                var activeTurnLastTime: Long = 0L
                val activeTurnMessages = mutableListOf<CoalescedMessageItem>()

                for (notif in convList) {
                    val speaker = resolveSpeaker(notif, convTitle)
                    val rawCleanText = cleanContent(notif, speaker)
                    val finalContent = if (sanitizePii) PiiSanitizer.sanitize(rawCleanText) else rawCleanText

                    val ticketId = if (assignTicketIds) {
                        val tid = currentTicketIndex++
                        ticketMap[tid] = notif.id
                        tid
                    } else {
                        null
                    }

                    val msgItem = CoalescedMessageItem(
                        id = notif.id,
                        ticketId = ticketId,
                        content = finalContent,
                        timestamp = notif.timestamp
                    )

                    if (activeTurnSpeaker == null) {
                        activeTurnSpeaker = speaker
                        activeTurnStartTime = notif.timestamp
                        activeTurnLastTime = notif.timestamp
                        activeTurnMessages.add(msgItem)
                    } else {
                        val sameSpeaker = activeTurnSpeaker.equals(speaker, ignoreCase = true)
                        val silenceGap = notif.timestamp - activeTurnLastTime
                        val turnDuration = notif.timestamp - activeTurnStartTime

                        if (sameSpeaker && silenceGap in 0..COALESCE_WINDOW_MS && turnDuration <= MAX_TURN_DURATION_MS) {
                            activeTurnMessages.add(msgItem)
                            activeTurnLastTime = notif.timestamp
                        } else {
                            turns.add(
                                SpeakerTurn(
                                    speaker = activeTurnSpeaker,
                                    startTimestamp = activeTurnStartTime,
                                    messages = activeTurnMessages.toList()
                                )
                            )
                            activeTurnMessages.clear()

                            activeTurnSpeaker = speaker
                            activeTurnStartTime = notif.timestamp
                            activeTurnLastTime = notif.timestamp
                            activeTurnMessages.add(msgItem)
                        }
                    }
                }

                if (activeTurnSpeaker != null && activeTurnMessages.isNotEmpty()) {
                    turns.add(
                        SpeakerTurn(
                            speaker = activeTurnSpeaker,
                            startTimestamp = activeTurnStartTime,
                            messages = activeTurnMessages.toList()
                        )
                    )
                }

                val firstPkg = convList.firstOrNull()?.appPackage.orEmpty()
                resultConversations.add(
                    CoalescedConversation(
                        appName = appName,
                        appPackage = firstPkg,
                        conversationTitle = convTitle,
                        turns = turns
                    )
                )
            }
        }

        return CoalesceResult(
            conversations = resultConversations,
            ticketMap = ticketMap,
            totalMessageCount = sorted.size
        )
    }

    fun formatForPrompt(
        result: CoalesceResult,
        withTicketIds: Boolean = false
    ): String {
        if (result.conversations.isEmpty()) {
            return "(Không có tin nhắn liên quan nào)"
        }

        val sb = StringBuilder()
        val groupedByApp = result.conversations.groupBy { it.appName }

        for ((appName, convList) in groupedByApp) {
            sb.appendLine("【 Ứng dụng: $appName 】")

            for (conv in convList) {
                val normalizedKey = ChatIntentManager.normalizeRoomKey(conv.conversationTitle)
                val refId = ChatIntentManager.generateChatRefId(conv.appPackage, normalizedKey)
                sb.appendLine("💬 Hội thoại: ${conv.conversationTitle} [#$refId]")

                for (turn in conv.turns) {
                    val timeStr = formatTimestamp(turn.startTimestamp)
                    val timePrefix = if (timeStr.isNotBlank()) "[$timeStr] " else ""
                    sb.appendLine("• $timePrefix${turn.speaker}:")

                    for (msg in turn.messages) {
                        val ticketTag = if (withTicketIds && msg.ticketId != null) "[${msg.ticketId}] " else ""
                        val lines = msg.content.lines()
                        if (lines.size <= 1) {
                            sb.appendLine("  - $ticketTag${msg.content}")
                        } else {
                            sb.appendLine("  - $ticketTag${lines.first()}")
                            for (extraLine in lines.drop(1)) {
                                sb.appendLine("    $extraLine")
                            }
                        }
                    }
                }
                sb.appendLine()
            }
        }

        return sb.toString().trimEnd()
    }

    private fun formatTimestamp(timestamp: Long): String {
        return try {
            Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).format(TIME_FORMATTER)
        } catch (e: Exception) {
            ""
        }
    }
}

package com.csorca.orcaaitu.domain.filter

import android.app.Notification
import android.os.Bundle
import android.service.notification.StatusBarNotification
import com.csorca.orcaaitu.data.preferences.AppFilterRule
import com.csorca.orcaaitu.data.preferences.ChatFilterMode
import com.csorca.orcaaitu.data.preferences.UserPreferences
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap

object NotificationFilter {

    private val _recentSendersCache = ConcurrentHashMap<String, String>()

    private val OTP_KEYWORD_REGEX = Regex(
        "(?i)\\b(m[aã]\\s*otp|smart\\s*otp|otp\\s*code|otp|m[aã]\\s*x[aá]c\\s*th[uự]c|m[aã]\\s*x[aá]c\\s*minh|verification\\s*code|security\\s*code|one[- ]time\\s*password)\\b"
    )
    private val OTP_CODE_REGEX = Regex("\\b\\d{4,8}\\b")

    private val COMMAND_INJECTION_PATTERNS = listOf(
        Regex("""(?i)\[(SHOW_NOTE|CREATE|APPEND|UPDATE|DELETE|DELETE_MSG|TICKET)\s*[:|]"""),
        Regex("""(?i)<\/?(scratchpad|think|system|prompt_injection|instruction)>"""),
        Regex("""(?i)\[(SYSTEM|PROMPT_INJECTION)\]""")
    )

    private val WHITESPACE_REGEX = Regex("\\s+")

    internal val NON_SENDER_UI_LABELS = setOf(
        "zalo", "telegram", "messenger", "facebook", "người gửi ẩn danh",
        "đoạn chat", "tin nhắn", "tin nhắn mới", "chat", "chats",
        "message", "messages", "new message", "new messages", "bubbles", "bong bóng chat"
    )

    private val FILE_NAME_TITLE_REGEX = Regex(
        """^.+\.(jpe?g|png|gif|webp|heic|mp4|mkv|avi|mov|pdf|docx?|xlsx?|pptx?|zip|rar|apk)$""",
        RegexOption.IGNORE_CASE
    )

    private val UTILITY_MEDIA_TITLE_REGEX = Regex(
        """^(đã lưu (ảnh|hình(\s+ảnh)?|video|tệp|file|vào)|lưu (ảnh|hình|video|tệp|file)\s+thành công|đang tải(\s+xuống)?|tải\s+xuống\s+(hoàn tất|thành công|thất bại)|đã\s+chụp\s+màn hình|ảnh\s+chụp\s+màn hình|image\s+saved|photo\s+saved|video\s+saved|saved\s+to\s+(gallery|downloads|pictures)|download\s+(complete|completed|finished|failed)|downloading)\b""",
        RegexOption.IGNORE_CASE
    )

    // Anchored system-status phrases (allowing standard OEM/storage suffixes like "vào Bộ sưu tập", "Chạm để mở tệp", "/Pictures/...")
    // so genuine human chats containing "ảnh chụp màn hình" / "tải xuống" / "Đã lưu ảnh vào máy rồi bạn nhé..." are never dropped.
    private val UTILITY_MEDIA_CONTENT_REGEX = Regex(
        """^((đã lưu(\s+(ảnh|hình(\s+ảnh)?|video|tệp|file))?\s+(vào\s+(thư\s+viện|bộ\s+sưu\s+tập|thiết\s+bị|mục\s+tải\s+xuống)|thành\s+công|về\s+máy|/(pictures|downloads|dcim)/[^\s]*)|đã lưu\s+(ảnh|hình(\s+ảnh)?|video|tệp|file)|lưu\s+(ảnh|hình|video|tệp|file)\s+thành\s+công|đang\s+tải\s+(ảnh|video|tệp|file|xuống)|tải\s+xuống\s+(hoàn\s+tất|thành\s+công)|đã\s+tải\s+(xong|hoàn\s+tất)(\s+(ảnh|video|tệp|file))?|(image|photo|video|file)\s+saved(\s+to\s+(gallery|downloads|pictures|device|/(pictures|downloads|dcim)/[^\s]*))?|saved\s+to\s+(gallery|downloads|pictures|/(pictures|downloads|dcim)/[^\s]*)|download\s+(complete|completed|finished))([.!…\s]+(chạm để (xem|mở)(\s+(ảnh|hình|tệp|file))?|tap to (view|open)(\s+(image|file))?))?([.!…\s]*))$""",
        RegexOption.IGNORE_CASE
    )
    private const val GLOB_REGEX_CACHE_CAPACITY = 128
    private val globRegexCacheLock = Any()
    private val globRegexCache = object : LinkedHashMap<String, Regex>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Regex>?): Boolean {
            return size > GLOB_REGEX_CACHE_CAPACITY
        }
    }

    fun containsSystemCommandInjection(text: String): Boolean {
        if (text.isBlank()) return false
        return COMMAND_INJECTION_PATTERNS.any { it.containsMatchIn(text) }
    }

    fun shouldRecord(sbn: StatusBarNotification, preferences: UserPreferences): Boolean {
        val packageName = sbn.packageName ?: return false

        if (!preferences.isAppMonitored(packageName)) {
            return false
        }

        val notification = sbn.notification ?: return false

        val flags = notification.flags
        if ((flags and Notification.FLAG_GROUP_SUMMARY) != 0 ||
            (flags and Notification.FLAG_ONGOING_EVENT) != 0 ||
            (flags and Notification.FLAG_FOREGROUND_SERVICE) != 0 ||
            (flags and Notification.FLAG_LOCAL_ONLY) != 0
        ) {
            return false
        }

        val extras = notification.extras ?: return false
        val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val fullContent = extractNotificationContent(extras)

        if (fullContent.isBlank()) {
            return false
        }

        if (isOtpMessage(fullContent) || isOtpMessage(title) || isUtilityMediaNotification(title, fullContent)) {
            return false
        }

        if (containsSystemCommandInjection(fullContent) || containsSystemCommandInjection(title)) {
            return false
        }

        if (!isChatAllowed(packageName, conversationTitle, subText, title, preferences)) {
            return false
        }

        return true
    }

    fun isChatAllowed(
        packageName: String,
        conversationTitle: String,
        subText: String,
        title: String,
        preferences: UserPreferences
    ): Boolean {
        val rule = preferences.getAppFilterRule(packageName)

        val candidateName = conversationTitle.ifBlank { subText }.ifBlank { title }
        val normalizedCandidate = normalize(candidateName)
        if (normalizedCandidate.isNotBlank() && normalizedCandidate !in NON_SENDER_UI_LABELS) {
            val lastSender = _recentSendersCache[packageName]
            if (!candidateName.equals(lastSender, ignoreCase = true)) {
                _recentSendersCache[packageName] = candidateName
                preferences.addRecentSender(packageName, candidateName)
            }
        }

        return evaluateRule(rule, conversationTitle, subText, title)
    }

    fun isChatAllowed(
        packageName: String,
        conversationTitle: String,
        title: String,
        preferences: UserPreferences
    ): Boolean {
        return isChatAllowed(packageName, conversationTitle, "", title, preferences)
    }

    fun evaluateRule(
        rule: AppFilterRule,
        conversationTitle: String,
        subText: String = "",
        title: String = ""
    ): Boolean {
        val chatNames = rule.chatNames

        if (chatNames.isEmpty()) {
            return when (rule.mode) {
                ChatFilterMode.NORMAL_WITH_BLOCK -> true
                ChatFilterMode.STRICT_WHITELIST -> false
            }
        }

        val normalizedConv = normalize(conversationTitle)
        val normalizedSub = normalize(subText)
        val normalizedTitle = normalize(title)

        val isMatched = chatNames.any { ruleName ->
            val normalizedRule = normalize(ruleName)
            if (normalizedRule.isBlank()) false
            else {
                (normalizedConv.isNotBlank() && matchesGlobPattern(normalizedConv, normalizedRule)) ||
                (normalizedSub.isNotBlank() && matchesGlobPattern(normalizedSub, normalizedRule)) ||
                (normalizedTitle.isNotBlank() && matchesGlobPattern(normalizedTitle, normalizedRule))
            }
        }

        return when (rule.mode) {
            ChatFilterMode.NORMAL_WITH_BLOCK -> !isMatched
            ChatFilterMode.STRICT_WHITELIST -> isMatched
        }
    }

    fun matchesGlobPattern(text: String, pattern: String): Boolean {
        if (text == pattern) return true
        if (!pattern.contains('*')) {
            return text == pattern
        }

        val rawClean = pattern.replace("*", "").trim()
        if (rawClean.isBlank()) return false

        return try {
            val compiled = synchronized(globRegexCacheLock) { globRegexCache[pattern] } ?: run {
                val parts = pattern.split('*')
                val regexPattern = parts.joinToString(separator = ".*") { Regex.escape(it) }
                Regex(regexPattern, setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).also { regex ->
                    synchronized(globRegexCacheLock) { globRegexCache[pattern] = regex }
                }
            }
            compiled.matches(text)
        } catch (_: Throwable) {
            text.contains(rawClean, ignoreCase = true)
        }
    }

    fun normalize(text: String): String {
        if (text.isBlank()) return ""
        return Normalizer.normalize(text.trim(), Normalizer.Form.NFC)
            .lowercase()
            .replace(WHITESPACE_REGEX, " ")
    }

    fun extractNotificationContent(extras: Bundle?): String {
        if (extras == null) return ""
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        if (bigText.isNotBlank()) return bigText
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (text.isNotBlank()) return text

        try {
            @Suppress("DEPRECATION")
            val rawMessages = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
            if (!rawMessages.isNullOrEmpty()) {
                val msgTexts = rawMessages.mapNotNull { item ->
                    (item as? Bundle)?.getCharSequence("text")?.toString()?.trim()?.takeIf { it.isNotBlank() }
                }
                if (msgTexts.isNotEmpty()) {
                    return msgTexts.last()
                }
            }
        } catch (_: Exception) {}

        return try {
            extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                ?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotBlank) }
                ?.joinToString("\n")
                .orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    fun hasNotificationContent(extras: Bundle?): Boolean {
        if (extras == null) return false
        if (extractNotificationContent(extras).isNotBlank()) return true
        return try {
            @Suppress("DEPRECATION")
            !extras.getParcelableArray(Notification.EXTRA_MESSAGES).isNullOrEmpty() ||
                !extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES).isNullOrEmpty()
        } catch (_: Exception) {
            false
        }
    }

    internal fun isUtilityMediaNotification(title: String, content: String): Boolean {
        val cleanTitle = normalize(title)
        if (cleanTitle.isNotBlank() &&
            (FILE_NAME_TITLE_REGEX.matches(cleanTitle) || UTILITY_MEDIA_TITLE_REGEX.containsMatchIn(cleanTitle))
        ) {
            return true
        }
        val cleanContent = normalize(content)
        return cleanContent.isNotBlank() && UTILITY_MEDIA_CONTENT_REGEX.containsMatchIn(cleanContent)
    }

    internal fun isOtpMessage(content: String): Boolean {
        if (content.isBlank()) return false
        return OTP_KEYWORD_REGEX.containsMatchIn(content) &&
                OTP_CODE_REGEX.containsMatchIn(content)
    }
}

package com.csorca.orcaaitu.service

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.ui.locale.AppLanguage
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.CRC32

typealias JumpResult = ChatIntentManager.JumpResult

data class CachedChatTarget(
    val refId: String,
    val packageName: String,
    val normalizedRoomKey: String,
    val pendingIntent: PendingIntent?,
    val cachedAtMs: Long
)

data class CachedChatIntent(
    val packageName: String,
    val senderTitle: String,
    val pendingIntent: PendingIntent?,
    val timestamp: Long = System.currentTimeMillis(),
    val extractedPhoneOrUsername: String? = null
)

/**
 * Thread-safe RAM LRU Cache with dual indexing:
 * Primary: refId -> CachedChatTarget
 * Secondary: "$packageName|$normalizedRoomKey" -> refId
 * Capacity: 50, TTL: 12 hours
 */
class ChatTargetLruCache(
    val capacity: Int = 50,
    val ttlMs: Long = 12 * 3600 * 1000L
) {
    private val lock = Any()

    private val primaryMap = object : LinkedHashMap<String, CachedChatTarget>(capacity, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedChatTarget>?): Boolean {
            return size > capacity
        }
    }

    private val secondaryIndex = HashMap<String, String>()

    fun put(target: CachedChatTarget) = synchronized(lock) {
        if (target.refId.isBlank() || target.normalizedRoomKey.isBlank()) return
        purgeExpiredLocked(target.cachedAtMs)
        primaryMap[target.refId] = target
        secondaryIndex["${target.packageName}|${target.normalizedRoomKey}"] = target.refId
        trimSecondaryIndexLocked()
    }

    fun get(refId: String, nowMs: Long = System.currentTimeMillis()): CachedChatTarget? = synchronized(lock) {
        val target = primaryMap[refId] ?: return null
        if (nowMs - target.cachedAtMs > ttlMs) {
            primaryMap.remove(refId)
            secondaryIndex.remove("${target.packageName}|${target.normalizedRoomKey}")
            return null
        }
        target
    }

    fun getBySecondary(packageName: String, normalizedRoomKey: String, nowMs: Long = System.currentTimeMillis()): CachedChatTarget? = synchronized(lock) {
        if (normalizedRoomKey.isBlank()) return null
        val refId = secondaryIndex["$packageName|$normalizedRoomKey"] ?: return null
        return get(refId, nowMs)
    }

    fun findBestMatch(packageName: String, normalizedKey: String, nowMs: Long = System.currentTimeMillis()): CachedChatTarget? = synchronized(lock) {
        if (normalizedKey.isBlank() || normalizedKey in ChatIntentManager.GENERIC_ROOM_KEYS) return null
        val exact = getBySecondary(packageName, normalizedKey, nowMs)
        if (exact != null) return exact

        purgeExpiredLocked(nowMs)
        val queryTokens = normalizedKey.split(' ').filter { it.isNotBlank() }
        if (queryTokens.isEmpty()) return null

        val candidates = primaryMap.values
            .asSequence()
            .filter {
                it.packageName == packageName &&
                    it.normalizedRoomKey.isNotBlank() &&
                    it.normalizedRoomKey !in ChatIntentManager.GENERIC_ROOM_KEYS &&
                    ChatIntentManager.isSafePartialRoomMatch(it.normalizedRoomKey, normalizedKey)
            }
            .toList()

        if (candidates.isEmpty()) return null
        if (queryTokens.size == 1 && candidates.map { it.normalizedRoomKey }.distinct().size > 1) {
            return null
        }
        return candidates.maxWithOrNull(
            compareBy<CachedChatTarget> { -kotlin.math.abs(it.normalizedRoomKey.length - normalizedKey.length) }
                .thenBy { it.cachedAtMs }
        )
    }

    fun remove(refId: String): CachedChatTarget? = synchronized(lock) {
        val target = primaryMap.remove(refId) ?: return null
        secondaryIndex.remove("${target.packageName}|${target.normalizedRoomKey}")
        target
    }

    fun size(): Int = synchronized(lock) {
        purgeExpiredLocked(System.currentTimeMillis())
        primaryMap.size
    }

    fun clear() = synchronized(lock) {
        primaryMap.clear()
        secondaryIndex.clear()
    }

    private fun purgeExpiredLocked(nowMs: Long) {
        val iterator = primaryMap.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (nowMs - entry.value.cachedAtMs > ttlMs) {
                secondaryIndex.remove("${entry.value.packageName}|${entry.value.normalizedRoomKey}")
                iterator.remove()
            }
        }
    }

    private fun trimSecondaryIndexLocked() {
        val validKeys = primaryMap.values.map { "${it.packageName}|${it.normalizedRoomKey}" }.toSet()
        secondaryIndex.entries.removeIf { !validKeys.contains(it.key) }
    }
}

/**
 * Quản lý bộ nhớ đệm Intent và điều hướng 2 tầng:
 * Tầng 1: PendingIntent (sbn.notification.contentIntent) kèm BAL Opt-in cho Android 14/15
 * Tầng 2: Fallback Native App Launch (getLaunchIntentForPackage) + Toast cảnh báo mất dấu
 */
object ChatIntentManager {
    private const val TAG = "ChatIntentManager"

    enum class JumpResult {
        OPENED_CONVERSATION,
        OPENED_APP,
        FAILED
    }

    const val CACHE_EXPIRY_MS = 12 * 3600 * 1000L // 12 giờ
    const val CACHE_CAPACITY = 50
    val TELEGRAM_PACKAGES = listOf(
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "org.thunderdog.challegram"
    )
    val MESSENGER_PACKAGES = listOf(
        "com.facebook.orca",
        "com.facebook.mlite"
    )
    val ALLOWED_CHAT_PACKAGES = setOf(
        "com.zing.zalo",
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "org.thunderdog.challegram",
        "com.facebook.orca",
        "com.facebook.mlite"
    )

    internal fun packageFamilyFor(targetPackage: String): List<String> = when {
        targetPackage in TELEGRAM_PACKAGES -> TELEGRAM_PACKAGES
        targetPackage in MESSENGER_PACKAGES -> MESSENGER_PACKAGES
        else -> listOf(targetPackage)
    }

    val targetCache = ChatTargetLruCache(capacity = CACHE_CAPACITY, ttlMs = CACHE_EXPIRY_MS)

    // Legacy fallback cache
    private val intentCache = ConcurrentHashMap<String, CachedChatIntent>()

    internal val GENERIC_ROOM_KEYS = setOf(
        "zalo", "telegram", "messenger", "facebook",
        "đoạn chat", "tin nhắn", "tin nhắn mới", "chat", "chats",
        "message", "messages", "new message", "new messages", "người gửi ẩn danh"
    )

    private val ZALO_KEYWORD_REGEX = Regex("""\bzalo\b""")
    private val TELE_KEYWORD_REGEX = Regex("""\b(telegram|tele)\b""")
    private val MESSENGER_KEYWORD_REGEX = Regex("""\b(messenger|facebook|mess)\b""")
    private val APP_PREFIX_REGEX = Regex("""^(zalo|telegram|messenger|facebook)\s*[-–—|:]\s*(.+)$""", RegexOption.IGNORE_CASE)
    private val SENDER_PAREN_GROUP_REGEX = Regex("""^(.+?)\s*\((.+?)\)$""")
    private val GROUP_ARROW_SENDER_REGEX = Regex("""^(.+?)\s*>\s*(.+)$""")
    private val COUNT_IN_PAREN_REGEX = Regex(
        """\(\d+(\s*(tin nhắn(\s*mới)?|tin\s*mới|new\s*messages?|messages?|msgs?|unread))?\)""",
        RegexOption.IGNORE_CASE
    )
    private val NON_WORD_SPACE_REGEX = Regex("""[^\p{L}\p{N}\s]""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    fun normalizeRoomKey(rawTitle: String): String {
        var title = rawTitle.trim()
        if (title.isBlank()) return ""

        // 0. Unwrap explicit "App - Room" or "App: Room" prefixes when prefixed by app name
        val appPrefixMatch = APP_PREFIX_REGEX.find(title)
        if (appPrefixMatch != null) {
            val remainder = appPrefixMatch.groupValues[2].trim()
            if (remainder.isNotBlank()) {
                title = remainder
            }
        }

        // 1. Strip message count pattern like "(2 tin nhắn)", "(3 msgs)", or "(4)"
        title = COUNT_IN_PAREN_REGEX.replace(title, "").trim()

        // 2. Extract group title if formatted as "Speaker (Group Name)", keeping Speaker when suffix is just an app/generic label
        val parenMatch = SENDER_PAREN_GROUP_REGEX.find(title)
        if (parenMatch != null) {
            val speaker = parenMatch.groupValues[1].trim()
            val group = parenMatch.groupValues[2].trim()
            if (group.isNotBlank() && normalizeText(group) !in GENERIC_ROOM_KEYS) {
                title = group
            } else if (speaker.isNotBlank()) {
                title = speaker
            }
        } else {
            // 3. Extract group title if formatted as "Group Name > Speaker" or "Group Name: Speaker"
            val arrowMatch = GROUP_ARROW_SENDER_REGEX.find(title)
            if (arrowMatch != null) {
                val group = arrowMatch.groupValues[1].trim()
                val speaker = arrowMatch.groupValues[2].trim()
                if (group.isNotBlank() && normalizeText(group) !in GENERIC_ROOM_KEYS) {
                    title = group
                } else if (speaker.isNotBlank()) {
                    title = speaker
                }
            } else if (title.contains(":")) {
                val beforeColon = title.substringBefore(":").trim()
                val afterColon = title.substringAfter(":").trim()
                title = if (normalizeText(beforeColon) in GENERIC_ROOM_KEYS && afterColon.isNotBlank()) {
                    afterColon
                } else {
                    beforeColon
                }
            }
        }

        val nfc = Normalizer.normalize(title, Normalizer.Form.NFC)
        return nfc.replace(NON_WORD_SPACE_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
            .lowercase()
    }

    fun generateChatRefId(packageName: String, normalizedRoomKey: String): String {
        val lowerPkg = packageName.lowercase()
        val prefix = when {
            lowerPkg.contains("zalo") -> 'z'
            lowerPkg.contains("telegram") || lowerPkg.contains("tele") || lowerPkg.contains("challegram") -> 't'
            lowerPkg.contains("orca") || lowerPkg.contains("messenger") || lowerPkg.contains("mlite") -> 'm'
            else -> 'o'
        }
        val crc = CRC32()
        crc.update("$packageName|$normalizedRoomKey".toByteArray(Charsets.UTF_8))
        val base36Hash = (crc.value % (36 * 36 * 36 * 36)).toString(36).padStart(4, '0')
        return "$prefix$base36Hash"
    }

    fun cacheChatTarget(
        packageName: String,
        rawTitle: String,
        pendingIntent: PendingIntent?
    ) {
        if (packageName !in ALLOWED_CHAT_PACKAGES || pendingIntent == null || rawTitle.isBlank()) return
        val normalizedKey = normalizeRoomKey(rawTitle)
        if (normalizedKey.isBlank() || normalizedKey in GENERIC_ROOM_KEYS) return
        val refId = generateChatRefId(packageName, normalizedKey)
        val target = CachedChatTarget(
            refId = refId,
            packageName = packageName,
            normalizedRoomKey = normalizedKey,
            pendingIntent = pendingIntent,
            cachedAtMs = System.currentTimeMillis()
        )
        targetCache.put(target)
        cacheChatIntent(packageName, rawTitle, pendingIntent)
    }

    fun cacheChatIntent(
        packageName: String,
        senderTitle: String,
        pendingIntent: PendingIntent?,
        extractedPhoneOrUsername: String? = null
    ) {
        if (packageName !in ALLOWED_CHAT_PACKAGES || pendingIntent == null || senderTitle.isBlank()) return
        val cleanSender = normalizeText(senderTitle)
        val normalizedRoom = normalizeRoomKey(senderTitle)
        if (cleanSender.isBlank() || normalizedRoom.isBlank() || normalizedRoom in GENERIC_ROOM_KEYS) return
        val key = buildKey(packageName, cleanSender)
        intentCache[key] = CachedChatIntent(
            packageName = packageName,
            senderTitle = senderTitle,
            pendingIntent = pendingIntent,
            timestamp = System.currentTimeMillis(),
            extractedPhoneOrUsername = extractedPhoneOrUsername
        )
        cleanExpiredCache()
    }

    fun getCachedIntent(packageName: String, senderTitle: String): CachedChatIntent? {
        val cleanSender = normalizeText(senderTitle)
        val key = buildKey(packageName, cleanSender)
        val cached = intentCache[key]
        if (cached != null && (System.currentTimeMillis() - cached.timestamp <= CACHE_EXPIRY_MS)) {
            return cached
        }
        return null
    }

    fun findBestMatchingIntent(sourceText: String, taskTitle: String): CachedChatIntent? {
        cleanExpiredCache()
        val allowedCached = intentCache.values
            .filter { it.packageName in ALLOWED_CHAT_PACKAGES }
            .sortedByDescending { it.timestamp }
        return findMatchingCachedIntent(sourceText, taskTitle, allowedCached)
    }

    fun resolveTargetPackage(sourceText: String, taskTitle: String, chatRefId: String? = null): String {
        if (!chatRefId.isNullOrBlank()) {
            when (chatRefId.first().lowercaseChar()) {
                'z' -> return "com.zing.zalo"
                't' -> return "org.telegram.messenger"
                'm' -> return "com.facebook.orca"
            }
        }

        cleanExpiredCache()
        val cleanSource = normalizeText(sourceText)
        val cleanTitle = normalizeText(taskTitle)

        when {
            ZALO_KEYWORD_REGEX.containsMatchIn(cleanSource) -> return "com.zing.zalo"
            TELE_KEYWORD_REGEX.containsMatchIn(cleanSource) -> return "org.telegram.messenger"
            MESSENGER_KEYWORD_REGEX.containsMatchIn(cleanSource) -> return "com.facebook.orca"
        }

        val allowedCached = intentCache.values
            .filter { it.packageName in ALLOWED_CHAT_PACKAGES }
            .sortedByDescending { it.timestamp }
        findMatchingCachedIntent(sourceText, taskTitle, allowedCached)?.let { return it.packageName }

        when {
            ZALO_KEYWORD_REGEX.containsMatchIn(cleanTitle) -> return "com.zing.zalo"
            TELE_KEYWORD_REGEX.containsMatchIn(cleanTitle) -> return "org.telegram.messenger"
            MESSENGER_KEYWORD_REGEX.containsMatchIn(cleanTitle) -> return "com.facebook.orca"
        }

        val latest = allowedCached.firstOrNull()
        if (latest != null) {
            return latest.packageName
        }

        return "com.zing.zalo"
    }

    private fun findMatchingCachedIntent(
        sourceText: String,
        taskTitle: String,
        allowedCached: List<CachedChatIntent>
    ): CachedChatIntent? {
        val cleanSource = normalizeText(sourceText)
        val cleanTitle = normalizeText(taskTitle)
        val sourceRoom = normalizeRoomKey(sourceText)
        val titleRoom = normalizeRoomKey(taskTitle)

        val validEntries = allowedCached.filter {
            val room = normalizeRoomKey(it.senderTitle)
            normalizeText(it.senderTitle).isNotBlank() && room.isNotBlank() && room !in GENERIC_ROOM_KEYS
        }

        // 1. Exact source/room match first
        if (cleanSource.isNotBlank()) {
            validEntries.firstOrNull { cached ->
                normalizeText(cached.senderTitle) == cleanSource ||
                    (sourceRoom.isNotBlank() && normalizeRoomKey(cached.senderTitle) == sourceRoom)
            }?.let { return it }

            // 2. Safe token-boundary match on source (with ambiguity protection)
            val sourceMatches = validEntries.filter {
                isSafePartialRoomMatch(normalizeRoomKey(it.senderTitle), sourceRoom)
            }
            pickUnambiguousIntentMatch(sourceMatches, sourceRoom)?.let { return it }
        }

        // 3. Safe token-boundary match on taskTitle (requires >=2-token room or unambiguous token containment)
        if (cleanTitle.isNotBlank() && titleRoom.isNotBlank()) {
            val normalizedCleanTitle = cleanTitle.replace(NON_WORD_SPACE_REGEX, " ").replace(MULTI_SPACE_REGEX, " ").trim()
            val titleMatches = validEntries.filter { cached ->
                val cachedRoom = normalizeRoomKey(cached.senderTitle)
                val cachedTokens = cachedRoom.split(' ').filter { it.isNotBlank() }
                (cachedTokens.size >= 2 && (" $normalizedCleanTitle ".contains(" $cachedRoom ") || isSafePartialRoomMatch(cachedRoom, titleRoom))) ||
                    (cachedTokens.size == 1 && normalizedCleanTitle == cachedRoom)
            }
            pickUnambiguousIntentMatch(titleMatches, titleRoom)?.let { return it }
        }

        return null
    }

    private fun pickUnambiguousIntentMatch(
        matches: List<CachedChatIntent>,
        queryKey: String
    ): CachedChatIntent? {
        if (matches.isEmpty()) return null
        val queryTokens = queryKey.split(' ').filter { it.isNotBlank() }
        if (queryTokens.size == 1 && matches.map { normalizeRoomKey(it.senderTitle) }.distinct().size > 1) {
            return null
        }
        return matches.first()
    }

    internal fun isSafePartialRoomMatch(roomKey: String, queryKey: String): Boolean {
        if (roomKey.isBlank() || queryKey.isBlank()) return false
        if (roomKey in GENERIC_ROOM_KEYS || queryKey in GENERIC_ROOM_KEYS) return false
        val queryTokens = queryKey.split(' ').filter { it.isNotBlank() }
        val roomTokens = roomKey.split(' ').filter { it.isNotBlank() }
        // Single-token queries ("an", "anh", "minh") must match exact room key;
        // fuzzy partial match requires >= 2 query tokens so 1-syllable contacts never hijack multi-word names.
        if (queryTokens.size < 2 || roomTokens.isEmpty()) return false
        val paddedRoom = " $roomKey "
        val paddedQuery = " $queryKey "
        return paddedRoom.contains(paddedQuery) ||
            (roomTokens.size >= 2 && paddedQuery.contains(paddedRoom))
    }

    fun getAppDisplayName(packageName: String, context: Context? = null): String {
        return when (packageName) {
            "com.zing.zalo" -> "Zalo"
            "org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram" -> "Telegram"
            "com.facebook.orca", "com.facebook.mlite" -> "Messenger"
            else -> {
                val resolved = context?.let {
                    try {
                        val pm = it.packageManager
                        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
                    } catch (_: Exception) {
                        null
                    }
                }
                resolved?.takeIf { it.isNotBlank() }
                    ?: packageName.substringAfterLast('.').replaceFirstChar { ch -> ch.uppercaseChar() }.ifBlank { packageName }
            }
        }
    }

    private fun resolveLaunchIntent(context: Context, targetPackage: String): Intent? {
        val pm = context.packageManager
        try {
            pm.getLaunchIntentForPackage(targetPackage)?.let { intent ->
                return intent.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
            }
        } catch (_: Exception) {}

        try {
            val mainIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                setPackage(targetPackage)
            }
            val resolved = pm.queryIntentActivities(mainIntent, 0).firstOrNull()?.activityInfo
            if (resolved != null) {
                return Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                    setClassName(resolved.packageName, resolved.name)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
            }
        } catch (_: Exception) {}

        return null
    }

    private fun launchPackageSafely(context: Context, targetPackage: String): Boolean {
        val candidates = packageFamilyFor(targetPackage)
        for (pkg in candidates) {
            if (launchSinglePackageSafely(context, pkg)) {
                return true
            }
        }
        return false
    }

    private fun launchSinglePackageSafely(context: Context, targetPackage: String): Boolean {
        resolveLaunchIntent(context, targetPackage)?.let { intent ->
            try {
                context.startActivity(intent)
                return true
            } catch (e: Exception) {
                Log.w(TAG, "resolveLaunchIntent failed for $targetPackage: ${e.message}")
            }
        }

        // Fallback for OEM ROMs (e.g. ColorOS/HyperOS) that return null from queryIntentActivities when GET_INSTALLED_APPS is restricted.
        // Strictly package-scoped or explicit component so Android NEVER opens an unrelated app chooser.
        val scopedCandidates = mutableListOf<Intent>()
        scopedCandidates.add(
            Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                setPackage(targetPackage)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
        )
        if (targetPackage == "com.zing.zalo") {
            scopedCandidates.add(
                Intent(Intent.ACTION_VIEW, android.net.Uri.parse("zalo://")).apply {
                    setPackage("com.zing.zalo")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
            )
            scopedCandidates.add(
                Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                    setClassName("com.zing.zalo", "com.zing.zalo.ui.ZaloLauncherActivity")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                }
            )
        }

        for (candidate in scopedCandidates) {
            try {
                context.startActivity(candidate)
                return true
            } catch (_: Exception) {}
        }

        return false
    }

    private fun isEnglishLocale(context: Context): Boolean {
        return try {
            UserPreferences.getInstance(context).getAppLanguage() == AppLanguage.ENGLISH
        } catch (e: Exception) {
            false
        }
    }

    fun openAppForTask(context: Context, sourceText: String, taskTitle: String): Boolean {
        val targetPackage = resolveTargetPackage(sourceText, taskTitle)
        val appName = getAppDisplayName(targetPackage, context)
        val isEn = isEnglishLocale(context)
        return try {
            if (launchPackageSafely(context, targetPackage)) {
                showToast(context, if (isEn) "🚀 Opening $appName..." else "🚀 Đang mở $appName...")
                true
            } else {
                showToast(context, if (isEn) "App $appName not found on device" else "Không tìm thấy $appName trên thiết bị", Toast.LENGTH_SHORT)
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Lỗi mở app $targetPackage: ${e.message}")
            false
        }
    }

    /**
     * Nhảy vào cuộc trò chuyện 2 tầng:
     * - Tầng 1: PendingIntent từ cache (theo chatRefId hoặc soft match normalizedRoomKey)
     * - Tầng 2: Mở App qua launchPackageSafely. Nếu PendingIntent đã chết/mất, Toast thông báo "Đã mất dấu phòng chat, đang mở $appName".
     */
    fun jumpToChat(
        context: Context,
        chatRefId: String?,
        sourceText: String,
        taskTitle: String
    ): JumpResult {
        val targetPackage = resolveTargetPackage(sourceText, taskTitle, chatRefId)
        val appName = getAppDisplayName(targetPackage, context)
        val isEn = isEnglishLocale(context)

        var target: CachedChatTarget? = null
        if (!chatRefId.isNullOrBlank()) {
            target = targetCache.get(chatRefId)
        }
        if (target == null) {
            val normalizedKey = normalizeRoomKey(sourceText.ifBlank { taskTitle })
            val family = packageFamilyFor(targetPackage)
            target = family.firstNotNullOfOrNull { pkg -> targetCache.getBySecondary(pkg, normalizedKey) }
                ?: family.firstNotNullOfOrNull { pkg -> targetCache.findBestMatch(pkg, normalizedKey) }
        }

        var hadPendingIntent = false
        if (target?.pendingIntent != null) {
            hadPendingIntent = true
            val launched = launchPendingIntent(context, target.pendingIntent)
            if (launched) {
                return JumpResult.OPENED_CONVERSATION
            }
            Log.w(TAG, "PendingIntent cho chatRefId=$chatRefId không thể khởi chạy (đã bị hủy hoặc chết). Chuyển sang Tier 2 (mở app đích).")
            targetCache.remove(target.refId)
            intentCache.entries.removeIf {
                it.value.packageName == target.packageName &&
                    normalizeRoomKey(it.value.senderTitle) == target.normalizedRoomKey
            }
        }

        val fallbackPackage = target?.packageName?.takeIf { it.isNotBlank() } ?: targetPackage
        return if (launchPackageSafely(context, fallbackPackage)) {
            if (hadPendingIntent || !chatRefId.isNullOrBlank()) {
                showToast(context, if (isEn) "Lost direct chat link, opening $appName" else "Đã mất dấu phòng chat, đang mở $appName")
            } else {
                showToast(context, if (isEn) "🚀 Opening $appName..." else "🚀 Đang mở $appName...")
            }
            JumpResult.OPENED_APP
        } else {
            showToast(context, if (isEn) "App $appName not found on device" else "Không tìm thấy $appName trên thiết bị")
            JumpResult.FAILED
        }
    }

    /**
     * Backward-compatible overload.
     */
    fun jumpToChat(
        context: Context,
        sourceText: String,
        taskTitle: String,
        autoCopySmartReply: Boolean = false
    ): Boolean {
        val res = jumpToChat(context, null, sourceText, taskTitle)
        return res != JumpResult.FAILED
    }

    private fun launchPendingIntent(context: Context, pendingIntent: PendingIntent): Boolean {
        return try {
            val bundle = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                // Android 14+ (API 34) & Android 15 (API 35): Cho phép Background Activity Launch
                ActivityOptions.makeBasic().apply {
                    pendingIntentBackgroundActivityStartMode =
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                }.toBundle()
            } else {
                null
            }

            pendingIntent.send(context, 0, null, null, null, null, bundle)
            true
        } catch (e: PendingIntent.CanceledException) {
            Log.e(TAG, "PendingIntent đã bị hủy: ${e.message}")
            false
        } catch (e: Exception) {
            Log.e(TAG, "Lỗi khi kích hoạt PendingIntent: ${e.message}")
            false
        }
    }

    fun generateSmartReply(taskTitle: String): String {
        val lower = taskTitle.lowercase()
        return when {
            lower.contains("gửi") || lower.contains("báo cáo") || lower.contains("file") || lower.contains("tài liệu") ->
                "Dạ em đang hoàn thiện và gửi lại anh/chị ngay đây ạ!"
            lower.contains("họp") || lower.contains("gặp") || lower.contains("hẹn") || lower.contains("call") ->
                "Dạ vâng em đã nắm lịch rồi ạ, em sẽ tham gia đúng giờ!"
            lower.contains("chuyển") || lower.contains("tiền") || lower.contains("thanh toán") ->
                "Dạ vâng để em kiểm tra và thực hiện ngay nhé ạ!"
            lower.contains("xác nhận") || lower.contains("duyệt") || lower.contains("check") ->
                "Dạ vâng em đã kiểm tra và xác nhận rồi ạ."
            else ->
                "Dạ vâng em đã nắm thông tin và đang xử lý rồi nhé ạ!"
        }
    }

    fun copyToClipboard(context: Context, text: String) {
        try {
            Handler(Looper.getMainLooper()).post {
                try {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    val clip = ClipData.newPlainText("AItu Smart Reply", text)
                    clipboard?.setPrimaryClip(clip)
                    Toast.makeText(context, "📋 Đã sao chép câu trả lời: \"$text\"", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Log.w(TAG, "Không thể copy vào clipboard: ${e.message}")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Lỗi post copyToClipboard: ${e.message}")
        }
    }

    private fun showToast(context: Context, text: String, duration: Int = Toast.LENGTH_SHORT) {
        try {
            Handler(Looper.getMainLooper()).post {
                try {
                    Toast.makeText(context, text, duration).show()
                } catch (e: Exception) {
                    Log.w(TAG, "Không thể hiển thị Toast: ${e.message}")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Lỗi post showToast: ${e.message}")
        }
    }

    fun cleanExpiredCache() {
        val now = System.currentTimeMillis()
        intentCache.entries.removeIf { now - it.value.timestamp > CACHE_EXPIRY_MS }
    }

    fun clearAll() {
        targetCache.clear()
        intentCache.clear()
    }

    fun getCacheSize(): Int = targetCache.size()

    private fun buildKey(packageName: String, cleanSender: String): String = "$packageName:$cleanSender"

    private fun normalizeText(text: String): String {
        return Normalizer.normalize(text, Normalizer.Form.NFC)
            .trim()
            .lowercase()
    }
}

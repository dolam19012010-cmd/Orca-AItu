package com.csorca.orcaaitu.service

import android.app.KeyguardManager
import android.app.Notification
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.content.ContextCompat
import com.csorca.orcaaitu.data.local.AppDatabase
import com.csorca.orcaaitu.data.local.NotificationEntity
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.domain.filter.NotificationFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import android.util.LruCache
import java.util.concurrent.atomic.AtomicLong

class NotificationMonitorService : NotificationListenerService() {

    private var serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var preferences: UserPreferences
    private lateinit var database: AppDatabase
    @Volatile
    private var screenUnlockReceiver: BroadcastReceiver? = null

    override fun onCreate() {
        super.onCreate()
        if (!serviceScope.isActive) {
            serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        }
        preferences = UserPreferences.getInstance(applicationContext)
        database = AppDatabase.getDatabase(applicationContext)
        registerScreenUnlockReceiver()
        Log.i(TAG, "NotificationMonitorService created and ready.")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        sbn ?: return

        // Check if the notification passes filter criteria
        if (!NotificationFilter.shouldRecord(sbn, preferences)) {
            return
        }

        val packageName = sbn.packageName ?: return
        val extras = sbn.notification?.extras ?: return

        val title = resolveNotificationSender(extras)
        val content = NotificationFilter.extractNotificationContent(extras)

        if (content.isBlank()) return

        val appName = preferences.getTargetAppName(packageName)

        // Phòng thủ an toàn: Loại bỏ ngay lập tức nếu tin nhắn chứa cú pháp lệnh hệ thống hoặc injection
        if (NotificationFilter.containsSystemCommandInjection(content) || NotificationFilter.containsSystemCommandInjection(title)) {
            Log.w(TAG, "⛔ [PHÒNG THỦ LỆNH] Phát hiện và loại bỏ ngay tin nhắn chứa cú pháp lệnh hệ thống hoặc injection: [$appName] $title: ${content.take(40)}")
            return
        }

        val timestamp = sbn.postTime.takeIf { it > 0 } ?: System.currentTimeMillis()

        // 1. In-memory rapid deduplication (sliding window)
        // Drops Zalo/Messenger/Telegram reposts synchronously without launching coroutines or hitting disk
        if (isDuplicateNotification(packageName, title, content, timestamp)) {
            Log.d(TAG, "Khử trùng lặp (in-memory LRU): Bỏ qua thông báo lặp từ [$appName] $title: ${content.take(40)}")
            return
        }

        // 1.1. Cache PendingIntent for direct jump to chat (strictly monitored chat apps & non-utility notifications)
        val contentIntent = sbn.notification.contentIntent
        if (contentIntent != null && isCacheableChatNotification(
                packageName = packageName,
                category = sbn.notification.category,
                flags = sbn.notification.flags,
                title = title,
                content = content
            )
        ) {
            ChatIntentManager.cacheChatTarget(
                packageName = packageName,
                rawTitle = title,
                pendingIntent = contentIntent
            )
        }

        serviceScope.launch {
            try {
                // 2. Database level fallback deduplication (prevents duplicates across service restarts)
                val eightSecondsAgo = timestamp - DEDUP_WINDOW_MS
                val duplicates = database.notificationDao().countRecentDuplicates(
                    appPackage = packageName,
                    sender = title,
                    content = content,
                    afterTimestamp = eightSecondsAgo
                )
                if (duplicates > 0) {
                    Log.d(TAG, "Khử trùng lặp (DB level): Bỏ qua thông báo trùng lặp trong 8s: [$appName] $title")
                    return@launch
                }

                val entity = NotificationEntity(
                    appPackage = packageName,
                    appName = appName,
                    sender = title,
                    content = content,
                    timestamp = timestamp,
                    isProcessed = false
                )
                val id = database.notificationDao().insert(entity)
                Log.d(TAG, "Lưu thông báo thành công: [$appName] $title (id=$id)")

                val now = System.currentTimeMillis()

                // Periodic maintenance (throttled to once every 15 mins to save battery and flash I/O)
                if (now - lastMaintenanceTime >= MAINTENANCE_INTERVAL_MS) {
                    lastMaintenanceTime = now
                    // 1. Maintain 24-hour rolling retention window: purge older notifications & injection attempts
                    val cutoff24h = now - (24 * 60 * 60 * 1000L)
                    database.notificationDao().deleteOldNotifications(cutoff24h)
                    database.notificationDao().purgeCommandInjectionNotifications()

                    // 2. Enforce FIFO Sliding Window (Cap 150 messages, protecting unprocessed items)
                    database.notificationDao().enforceMaxCapacity(maxCapacity = 150)
                }

                // 3. Auto-Spillover Trigger: skip SQLite COUNT(*) during 15-minute cooldown; CAS prevents burst duplicate triggers
                val prevBurst = lastBurstTriggerTime.get()
                if ((now - prevBurst) >= BURST_COOLDOWN_MS) {
                    val unprocessed = database.notificationDao().getUnprocessedCount()
                    if (unprocessed >= BURST_UNPROCESSED_THRESHOLD && lastBurstTriggerTime.compareAndSet(prevBurst, now)) {
                        Log.i(TAG, "Phát hiện dồn ứ $unprocessed tin nhắn giữa 2 ca! Tự động xả đệm & tóm tắt khẩn cấp...")
                        com.csorca.orcaaitu.worker.WorkScheduler.triggerImmediateSummary(applicationContext)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Lỗi khi lưu thông báo vào Room DB: ${e.message}", e)
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        isListenerBound = true
        Log.i(TAG, "NotificationListenerService connected.")
        repopulateActiveChatIntents()
    }

    private fun repopulateActiveChatIntents() {
        try {
            // Sort chronologically oldest -> newest so LRU keeps freshest rooms and newest PendingIntent wins
            val activeList = activeNotifications?.sortedBy { it.postTime } ?: return
            for (sbn in activeList) {
                val pkg = sbn.packageName ?: continue
                if (pkg !in ChatIntentManager.ALLOWED_CHAT_PACKAGES || !preferences.isAppMonitored(pkg)) {
                    continue
                }
                val notif = sbn.notification ?: continue
                val contentIntent = notif.contentIntent ?: continue
                val extras = notif.extras
                val conversationTitle = extras?.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim().orEmpty()
                val subText = extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
                val plainTitle = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
                val rawTitle = resolveNotificationSender(extras)
                val content = NotificationFilter.extractNotificationContent(extras)
                val hasContent = NotificationFilter.hasNotificationContent(extras)
                if (hasContent &&
                    isCacheableChatNotification(
                        packageName = pkg,
                        category = notif.category,
                        flags = notif.flags,
                        title = rawTitle,
                        content = content
                    ) &&
                    NotificationFilter.evaluateRule(preferences.getAppFilterRule(pkg), conversationTitle, subText, plainTitle)
                ) {
                    ChatIntentManager.cacheChatTarget(
                        packageName = pkg,
                        rawTitle = rawTitle,
                        pendingIntent = contentIntent
                    )
                }
            }
            Log.i(TAG, "Đã khôi phục cache chat target từ active notifications: ${ChatIntentManager.getCacheSize()} items")
        } catch (e: Exception) {
            Log.w(TAG, "Lỗi khi khôi phục active notifications cache: ${e.message}")
        }
    }

    private fun resolveNotificationSender(extras: Bundle?): String {
        if (extras == null) return "Người gửi ẩn danh"
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
            .ifBlank { extras.getString("android.title")?.trim().orEmpty() }
        val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim().orEmpty()
        val isExplicitOneOnOne = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            extras.containsKey(Notification.EXTRA_IS_GROUP_CONVERSATION) &&
            !extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        return resolveSenderTitle(
            rawTitle = rawTitle,
            conversationTitle = conversationTitle,
            subText = subText,
            isExplicitOneOnOne = isExplicitOneOnOne
        )
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        isListenerBound = false
        Log.w(TAG, "NotificationListenerService disconnected! Triggering auto-rebind...")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                requestRebind(ComponentName(this, NotificationMonitorService::class.java))
            } catch (e: Throwable) {
                Log.w(TAG, "Không thể requestRebind: ${e.message}")
            }
        }
    }

    private fun registerScreenUnlockReceiver() {
        if (screenUnlockReceiver != null) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val action = intent?.action ?: return
                val appCtx = applicationContext ?: return
                val keyguardManager = appCtx.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                val isLocked = if (action == Intent.ACTION_USER_PRESENT) false else (keyguardManager?.isKeyguardLocked ?: false)
                val shouldWake = FloatingBubbleService.shouldWakeBubbleOnUnlockEvent(
                    action = action,
                    hasUnreadSummary = preferences.hasUnreadSummary(),
                    isKeyguardLocked = isLocked,
                    isOverlayGranted = FloatingBubbleService.isOverlayPermissionGranted(appCtx)
                )
                if (!FloatingBubbleService.isOverlayAttached) {
                    if (shouldWake) {
                        FloatingBubbleService.wakeToState1(appCtx)
                    } else if (!isLocked && preferences.isFloatingBubbleEnabled() &&
                        FloatingBubbleService.isOverlayPermissionGranted(appCtx)
                    ) {
                        FloatingBubbleService.restoreIfEnabled(appCtx)
                    }
                }
            }
        }
        screenUnlockReceiver = receiver
        try {
            ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        } catch (e: Exception) {
            screenUnlockReceiver = null
            Log.w(TAG, "Không thể đăng ký screenUnlockReceiver: ${e.message}")
        }
    }

    private fun unregisterScreenUnlockReceiver() {
        val receiver = screenUnlockReceiver ?: return
        screenUnlockReceiver = null
        try {
            unregisterReceiver(receiver)
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        super.onDestroy()
        isListenerBound = false
        unregisterScreenUnlockReceiver()
        serviceScope.cancel()
        Log.i(TAG, "NotificationMonitorService destroyed.")
    }

    companion object {
        private const val TAG = "NotificationMonitor"
        @Volatile
        var isListenerBound: Boolean = false
            private set

        fun requestRebindSafely(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
            if (!OemSurvivalHelper.isNotificationAccessGranted(context)) return
            try {
                requestRebind(ComponentName(context.applicationContext, NotificationMonitorService::class.java))
                Log.i(TAG, "Đã gửi yêu cầu requestRebind cho NotificationMonitorService.")
            } catch (e: Throwable) {
                Log.w(TAG, "Lỗi khi requestRebindSafely: ${e.message}")
            }
        }
        const val DEDUP_WINDOW_MS = 6_000L
        private const val BURST_UNPROCESSED_THRESHOLD = 80 // When unread messages hit 80 between shifts (max 100)
        private const val BURST_COOLDOWN_MS = 15 * 60 * 1000L // 15-minute cooldown between auto-burst summaries
        private const val MAINTENANCE_INTERVAL_MS = 15 * 60 * 1000L // Run DB purge at most once every 15 mins to save battery
        private val lastBurstTriggerTime = AtomicLong(0L)
        @Volatile
        private var lastMaintenanceTime = 0L

        // In-memory O(1) LRU cache for rapid deduplication (sub-millisecond O(1) checks)
        // Key: packageName|sender|hash(content) -> timestamp
        private val recentNotificationsLruCache = LruCache<String, Long>(128)

        /**
         * Checks whether an incoming notification is a duplicate within the deduplication window.
         * Returns true if duplicate (should be dropped), false otherwise.
         */
        fun isDuplicateNotification(
            packageName: String,
            sender: String,
            content: String,
            timestamp: Long
        ): Boolean {
            val now = if (timestamp > 0) timestamp else System.currentTimeMillis()
            val key = "$packageName\u0000$sender\u0000${content.hashCode()}"

            synchronized(recentNotificationsLruCache) {
                val lastSeen = recentNotificationsLruCache.get(key)
                if (lastSeen != null && (now - lastSeen) < DEDUP_WINDOW_MS) {
                    return true
                }
                recentNotificationsLruCache.put(key, now)
                return false
            }
        }

        private val NON_CHAT_CATEGORIES = setOf(
            Notification.CATEGORY_PROGRESS,
            Notification.CATEGORY_STATUS,
            Notification.CATEGORY_SERVICE,
            Notification.CATEGORY_CALL,
            Notification.CATEGORY_SYSTEM,
            Notification.CATEGORY_ERROR
        )

        private val GENERIC_APP_TITLES = setOf(
            "zalo", "telegram", "messenger", "facebook", "người gửi ẩn danh"
        )

        private val NON_GROUP_SUBTEXT_LABELS = setOf(
            "đoạn chat", "tin nhắn", "tin nhắn mới", "tin chưa đọc", "tin nhắn chưa đọc",
            "cá nhân", "personal", "công việc", "work", "bạn bè", "friends", "unread",
            "zalo oa", "official account",
            "chat", "chats", "message", "messages", "new message", "new messages",
            "zalo", "telegram", "messenger", "facebook", "bubbles", "bong bóng chat"
        )

        internal fun resolveSenderTitle(
            rawTitle: String,
            conversationTitle: String = "",
            subText: String = "",
            isExplicitOneOnOne: Boolean = false
        ): String {
            val cleanRawTitle = rawTitle.trim()
            val cleanConvTitle = conversationTitle.trim()
            val cleanSubText = subText.trim()
            val sanitizedSubText = if (isExplicitOneOnOne) {
                ""
            } else {
                cleanSubText.takeIf {
                    it.isNotBlank() &&
                        !it.contains("@") &&
                        !it.first().isDigit() &&
                        NotificationFilter.normalize(it) !in NON_GROUP_SUBTEXT_LABELS
                }.orEmpty()
            }
            val groupTitle = cleanConvTitle.ifBlank { sanitizedSubText }
            return if (cleanRawTitle.isNotBlank() && groupTitle.isNotBlank() && !cleanRawTitle.contains(groupTitle, ignoreCase = true)) {
                "$cleanRawTitle ($groupTitle)"
            } else {
                cleanRawTitle.ifBlank { groupTitle }.ifBlank { "Người gửi ẩn danh" }
            }
        }

        internal fun isCacheableChatNotification(
            packageName: String?,
            category: String?,
            flags: Int,
            title: String,
            content: String = ""
        ): Boolean {
            if (packageName !in ChatIntentManager.ALLOWED_CHAT_PACKAGES) return false
            if ((flags and Notification.FLAG_GROUP_SUMMARY) != 0 ||
                (flags and Notification.FLAG_ONGOING_EVENT) != 0 ||
                (flags and Notification.FLAG_FOREGROUND_SERVICE) != 0 ||
                (flags and Notification.FLAG_LOCAL_ONLY) != 0
            ) {
                return false
            }
            if (category in NON_CHAT_CATEGORIES) {
                return false
            }
            val cleanTitle = NotificationFilter.normalize(title)
            if (cleanTitle.isBlank() || cleanTitle in GENERIC_APP_TITLES) {
                return false
            }
            return !NotificationFilter.isUtilityMediaNotification(title, content)
        }

        fun clearDeduplicationCacheForTesting() {
            synchronized(recentNotificationsLruCache) { recentNotificationsLruCache.evictAll() }
        }
    }
}

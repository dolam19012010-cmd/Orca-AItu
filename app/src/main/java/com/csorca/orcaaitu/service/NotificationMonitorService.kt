package com.csorca.orcaaitu.service

import android.app.Notification
import android.content.ComponentName
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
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

    override fun onCreate() {
        super.onCreate()
        if (!serviceScope.isActive) {
            serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        }
        preferences = UserPreferences.getInstance(applicationContext)
        database = AppDatabase.getDatabase(applicationContext)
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
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val content = if (bigText.isNotBlank()) bigText else text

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

        // 1.1. Cache PendingIntent for direct jump to chat (only monitored chat apps, never downloads/screenshots)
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
        Log.i(TAG, "NotificationListenerService connected.")
        repopulateActiveChatIntents()
    }

    private fun repopulateActiveChatIntents() {
        try {
            val activeList = activeNotifications ?: return
            for (sbn in activeList) {
                val pkg = sbn.packageName ?: continue
                if (pkg !in ChatIntentManager.ALLOWED_CHAT_PACKAGES || !preferences.isAppMonitored(pkg)) {
                    continue
                }
                val notif = sbn.notification ?: continue
                val contentIntent = notif.contentIntent ?: continue
                val extras = notif.extras
                val rawTitle = resolveNotificationSender(extras)
                val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
                val bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
                val content = if (bigText.isNotBlank()) bigText else text
                if (isCacheableChatNotification(
                        packageName = pkg,
                        category = notif.category,
                        flags = notif.flags,
                        title = rawTitle,
                        content = content
                    )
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
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
        val sanitizedSubText = subText.takeIf { it.isNotBlank() && !it.contains("@") && !it.first().isDigit() }.orEmpty()
        val groupTitle = conversationTitle.ifBlank { sanitizedSubText }
        return if (rawTitle.isNotBlank() && groupTitle.isNotBlank() && !rawTitle.contains(groupTitle, ignoreCase = true)) {
            "$rawTitle ($groupTitle)"
        } else {
            rawTitle.ifBlank { groupTitle }.ifBlank { "Người gửi ẩn danh" }
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Log.w(TAG, "NotificationListenerService disconnected! Triggering auto-rebind...")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            requestRebind(ComponentName(this, NotificationMonitorService::class.java))
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
        Log.i(TAG, "NotificationMonitorService destroyed.")
    }

    companion object {
        private const val TAG = "NotificationMonitor"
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

        private val NON_CHAT_MEDIA_KEYWORDS = listOf(
            "đã lưu ảnh",
            "đang tải",
            "tải xuống",
            "screenshot",
            "ảnh chụp màn hình",
            "downloading",
            "saved image"
        )

        internal fun isCacheableChatNotification(
            packageName: String?,
            category: String?,
            flags: Int,
            title: String,
            content: String
        ): Boolean {
            if (packageName !in ChatIntentManager.ALLOWED_CHAT_PACKAGES) return false
            if ((flags and Notification.FLAG_GROUP_SUMMARY) != 0 ||
                (flags and Notification.FLAG_ONGOING_EVENT) != 0 ||
                (flags and Notification.FLAG_FOREGROUND_SERVICE) != 0
            ) {
                return false
            }
            if (category == Notification.CATEGORY_PROGRESS || category == Notification.CATEGORY_STATUS) {
                return false
            }
            val cleanTitle = title.trim()
            if (cleanTitle.isBlank() || cleanTitle == "Người gửi ẩn danh") return false
            val combined = "$cleanTitle\n$content".lowercase()
            return NON_CHAT_MEDIA_KEYWORDS.none { combined.contains(it) }
        }

        fun clearDeduplicationCacheForTesting() {
            synchronized(recentNotificationsLruCache) { recentNotificationsLruCache.evictAll() }
        }
    }
}

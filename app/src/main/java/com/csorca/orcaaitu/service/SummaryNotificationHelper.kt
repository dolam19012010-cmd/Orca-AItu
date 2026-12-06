package com.csorca.orcaaitu.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.csorca.orcaaitu.R
import com.csorca.orcaaitu.domain.filter.ParsedSummary
import com.csorca.orcaaitu.domain.filter.SummaryParser
import com.csorca.orcaaitu.ui.MainActivity

object SummaryNotificationHelper {

    private const val CHANNEL_ID = "aitu_report_channel"
    private const val CHANNEL_SYNC_ID = "aitu_sync_channel"
    private const val CHANNEL_BUBBLE_FGS_ID = "aitu_bubble_fgs_channel"
    private const val NOTIFICATION_ID = 2002
    const val SHIFT_FOREGROUND_NOTIFICATION_ID = 2005
    const val BUBBLE_FOREGROUND_NOTIFICATION_ID = 2006

    /**
     * Sends a reliable, clean notification report.
     * Uses setOnlyAlertOnce(true) to completely prevent sound/vibration spamming.
     */
    fun showSummaryReportNotification(
        context: Context,
        timeSlot: String,
        messageCount: Int,
        parsed: ParsedSummary,
        rawSummary: String = "",
        modelInfo: String = "",
        sessionId: String = ""
    ) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createReportChannel(notificationManager)

        val isEn = com.csorca.orcaaitu.data.preferences.UserPreferences.getInstance(context).getAppLanguage() == com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH
        val urgentCount = parsed.tasksToDo.size
        val title = if (isEn) "🎯 AI Report [$timeSlot]: $urgentCount Tasks To-Do!" else "🎯 Báo Cáo AI [$timeSlot]: $urgentCount Việc Cần Làm!"

        // 1. PendingIntent for opening History in MainActivity
        val contentIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("navigate_to", "history")
            if (sessionId.isNotBlank()) {
                putExtra("target_session_id", sessionId)
            }
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            contentIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        // 2. PendingIntent via BubbleWakeActivity trampoline so Android 8+ never blocks background service launch
        val bubbleIntent = Intent(context, BubbleWakeActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(FloatingBubbleService.EXTRA_SUMMARY_CONTENT, rawSummary.ifBlank { parsed.rawCleanText })
            putExtra(FloatingBubbleService.EXTRA_MODEL_INFO, modelInfo)
            if (sessionId.isNotBlank()) {
                putExtra(FloatingBubbleService.EXTRA_SESSION_ID, sessionId)
            }
        }
        val bubblePendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID + 1,
            bubbleIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        // 3. Format clean preview body
        val cleanAdvice = SummaryParser.cleanAdviceText(parsed.conciseAdvice)
        val bigBodyText = buildString {
            if (cleanAdvice.isNotBlank()) {
                append("💡 $cleanAdvice\n\n")
            }
            if (parsed.tasksToDo.isNotEmpty()) {
                append(if (isEn) "🔴 To-Do Tasks (${parsed.tasksToDo.size}):\n" else "🔴 Việc Cần Làm (${parsed.tasksToDo.size}):\n")
                parsed.tasksToDo.take(3).forEach { task ->
                    append("• ${task.title}")
                    if (task.deadline.isNotBlank()) append(" (${task.deadline})")
                    append("\n")
                }
            }
            if (parsed.tasksPlanned.isNotEmpty()) {
                append(if (isEn) "\n🟡 Planned (${parsed.tasksPlanned.size}):\n" else "\n🟡 Kế Hoạch (${parsed.tasksPlanned.size}):\n")
                parsed.tasksPlanned.take(2).forEach { task ->
                    append("• ${task.title}\n")
                }
            }
        }.ifBlank { if (isEn) "Summarized $messageCount messages in shift." else "Đã tóm tắt $messageCount tin nhắn trong ca." }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(cleanAdvice.ifBlank { if (isEn) "Summarized $messageCount messages in shift." else "Đã tóm tắt $messageCount tin nhắn trong ca." })
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigBodyText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setOnlyAlertOnce(true) // CRITICAL: Never spam chime/vibrate on re-post
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .addAction(
                R.drawable.ic_notification,
                if (isEn) "Open App" else "Xem Ứng Dụng",
                contentPendingIntent
            )
            .addAction(
                R.drawable.ic_notification,
                if (isEn) "Floating Bubble" else "Bong Bóng Nổi",
                bubblePendingIntent
            )
            .build()

        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    fun showShiftProxyAlertNotification(
        context: Context,
        timeSlot: String,
        errorCode: com.csorca.orcaaitu.data.remote.ProxyErrorCode
    ) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createReportChannel(notificationManager)

        val isEn = com.csorca.orcaaitu.data.preferences.UserPreferences.getInstance(context).getAppLanguage() ==
            com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH

        val (title, body) = when (errorCode) {
            com.csorca.orcaaitu.data.remote.ProxyErrorCode.DAILY_QUOTA_EXCEEDED -> {
                if (isEn) {
                    "⏳ Shift [$timeSlot] skipped: Cloud quota reached" to "Daily Cloud limit is full. Queued notes remain saved for the next shift."
                } else {
                    "⏳ Ca [$timeSlot] tạm dừng: Đã hết lượt Cloud hôm nay" to "Đã chạm giới hạn lượt trong ngày. Lời dặn gửi đợi (nếu có) vẫn được giữ sang ca sau."
                }
            }
            com.csorca.orcaaitu.data.remote.ProxyErrorCode.ACCESS_CODE_REQUIRED -> {
                if (isEn) {
                    "🔑 Shift [$timeSlot] paused: Invalid Access Code" to "Please check your Cloud access code in Settings."
                } else {
                    "🔑 Ca [$timeSlot] tạm dừng: Mã truy cập Cloud chưa hợp lệ" to "Vui lòng vào Cài đặt -> Cấu hình API Key để kiểm tra lại mã."
                }
            }
            else -> {
                if (isEn) {
                    "🛠 Shift [$timeSlot] paused: Cloud service maintenance" to "Cloud proxy is temporarily locked. Queued notes stay preserved."
                } else {
                    "🛠 Ca [$timeSlot] tạm dừng: Cloud đang tạm khóa bảo trì" to "Lời dặn gửi đợi (nếu có) vẫn được giữ lại cho ca kế tiếp."
                }
            }
        }

        val contentIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("navigate_to", "settings")
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID + 2,
            contentIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        notificationManager.notify(NOTIFICATION_ID + 2, notification)
    }

    fun buildShiftForegroundNotification(context: Context): android.app.Notification {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_SYNC_ID,
                "Xử lý ca tóm tắt ngầm",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Hiển thị ngắn khi hệ thống tổng hợp báo cáo AI theo lịch"
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val isEn = com.csorca.orcaaitu.data.preferences.UserPreferences.getInstance(context).getAppLanguage() ==
            com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH

        return NotificationCompat.Builder(context, CHANNEL_SYNC_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (isEn) "AItu Scheduled Shift" else "AItu Đang Tổng Hợp Ca")
            .setContentText(if (isEn) "Generating AI summary..." else "Đang tóm tắt tin nhắn theo lịch...")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .build()
    }

    fun buildBubbleForegroundNotification(context: Context): android.app.Notification {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_BUBBLE_FGS_ID,
                "Bong bóng nổi AItu",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "Giữ bong bóng chat nổi và cảm biến lắc tay hoạt động ổn định"
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val isEn = com.csorca.orcaaitu.data.preferences.UserPreferences.getInstance(context).getAppLanguage() ==
            com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("navigate_to", "history")
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            BUBBLE_FOREGROUND_NOTIFICATION_ID,
            openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(context, CHANNEL_BUBBLE_FGS_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (isEn) "AItu Chat Bubble Active" else "Bong bóng AItu đang chạy")
            .setContentText(if (isEn) "Tap to open AItu or shake wrist to wake" else "Lắc cổ tay để gọi bóng hoặc chạm để mở app")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun createReportChannel(manager: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Báo Cáo Tóm Tắt AI",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Thông báo tóm tắt công việc và lời khuyên điều phối từ Trợ lý AI"
                enableVibration(true)
                setShowBadge(true)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
    }
}

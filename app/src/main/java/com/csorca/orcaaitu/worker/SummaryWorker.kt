package com.csorca.orcaaitu.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.csorca.orcaaitu.data.local.AppDatabase
import com.csorca.orcaaitu.data.local.SummaryHistoryEntity
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.data.remote.UniversalAiClient
import com.csorca.orcaaitu.domain.prompt.GeminiPromptBuilder
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

class SummaryWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val targetHour = inputData.getInt(WorkScheduler.KEY_TARGET_HOUR, -1)
        val targetMinute = inputData.getInt(WorkScheduler.KEY_TARGET_MINUTE, -1)
        val isScheduledShift = targetHour in 0..23 && targetMinute in 0..59
        val nominalShiftTag = if (isScheduledShift) {
            inputData.getString(WorkScheduler.KEY_NOMINAL_SHIFT_TAG) ?: WorkScheduler.formatShiftTag(targetHour, targetMinute)
        } else null

        suspend fun rescheduleNextOccurrenceIfNeeded() {
            if (isScheduledShift) {
                withContext(NonCancellable) {
                    try {
                        WorkScheduler.scheduleNextOccurrence(applicationContext, targetHour, targetMinute)
                    } catch (e: Exception) {
                        Log.w(TAG, "Không thể tái lập lịch cho ca $nominalShiftTag: ${e.message}")
                    }
                }
            }
        }

        if (runAttemptCount >= 2) {
            Log.w(TAG, "SummaryWorker đã vượt quá số lần thử lại tối đa ($runAttemptCount). Dừng tác vụ để tiết kiệm pin.")
            rescheduleNextOccurrenceIfNeeded()
            return Result.failure()
        }

        val database = AppDatabase.getDatabase(applicationContext)
        val preferences = UserPreferences.getInstance(applicationContext)
        val isManagedCodeMode = preferences.isManagedCodeMode()
        val keyPool = if (!isManagedCodeMode) preferences.getKeyPool().filter { it.isEnabled && it.rawKey.isNotBlank() } else emptyList()

        Log.i(TAG, "SummaryWorker bắt đầu thực thi tác vụ tóm tắt [${nominalShiftTag ?: "Thủ công"}] (CloudCode=$isManagedCodeMode)...")

        if (isManagedCodeMode) {
            if (preferences.getProxyExecutionConfig() == null) {
                Log.i(TAG, "Đang bật Key sẵn (Cloud) nhưng chưa nhập Mã truy cập hợp lệ. Hoàn tất chu kỳ.")
                rescheduleNextOccurrenceIfNeeded()
                return Result.success()
            }
        } else if (keyPool.isEmpty()) {
            Log.i(TAG, "Chưa thiết lập bất kỳ API Key nào trong Key Pool. Hoàn tất chu kỳ để tiết kiệm pin.")
            rescheduleNextOccurrenceIfNeeded()
            return Result.success()
        }

        return try {
            // 1. Purge notifications older than 24h and fetch messages within 24h (cap at 300 so quiet VIP sessions aren't starved)
            val cutoff24h = System.currentTimeMillis() - (24 * 60 * 60 * 1000L)
            database.notificationDao().deleteOldNotifications(cutoff24h)
            val notificationsIn24h = database.notificationDao().getNotificationsWithin24Hours(limit = 300)

            Log.i(TAG, "Tìm thấy ${notificationsIn24h.size} tin nhắn trong 24h qua. Tiến hành tóm tắt tuần tự tất cả phiên định kỳ (bất kể có tin mới hay không)...")

            // 2. Load all sessions and order strictly for batch execution (Main session first, then by creation date)
            val allSessions = preferences.loadSessions()
            val orderedSessions = com.csorca.orcaaitu.domain.ai.SequentialAiQueue.orderSessionsForBatch(allSessions)
            val activeSessionId = preferences.getSelectedSessionId()

            var anySessionSuccess = false
            var fatalProxyStop = false
            var displaySummaryContent: String? = null
            var displayModelInfo: String? = null
            var displayMessageCount = 0
            var displaySessionId: String = activeSessionId

            for (session in orderedSessions) {
                // If custom session has auto-summary disabled, skip scheduled run
                if (!session.isMain && !session.isScheduled) {
                    Log.i(TAG, "Phiên '${session.name}' đã tắt tự động tóm tắt theo ca. Bỏ qua.")
                    continue
                }

                val sessionMsgs = com.csorca.orcaaitu.domain.filter.SessionMessageFilter.filter(notificationsIn24h, session)
                val queuedSnapshot = preferences.getQueuedPrompts(session.id)
                val queuedInstruction = WorkScheduler.formatQueuedPromptsForInstruction(queuedSnapshot)

                Log.i(TAG, "Bắt đầu tóm tắt tuần tự cho phiên '${session.name}' (${sessionMsgs.size} tin nhắn, ${queuedSnapshot.size} lời dặn chờ)...")
                val result = com.csorca.orcaaitu.domain.LiveAiChatHelper.summarizeSession(
                    context = applicationContext,
                    session = session,
                    userQueryOrInstruction = queuedInstruction,
                    nominalShiftTag = nominalShiftTag
                )

                if (result.isSuccess) {
                    anySessionSuccess = true
                    if (queuedSnapshot.isNotEmpty()) {
                        preferences.consumeQueuedPrompts(session.id, queuedSnapshot)
                    }
                    val (cleanSummary, usedKeyConfig) = result.getOrThrow()
                    val modelInfo = "${usedKeyConfig.provider.displayName} • ${usedKeyConfig.modelName}"

                    // Prioritize display for the currently active session, or fallback to main session
                    if (session.id == activeSessionId || (displaySummaryContent == null && session.isMain)) {
                        displaySummaryContent = cleanSummary
                        displayModelInfo = modelInfo
                        displayMessageCount = sessionMsgs.size
                        displaySessionId = session.id
                    }
                    Log.i(TAG, "Tóm tắt phiên '${session.name}' thành công bằng [${usedKeyConfig.provider.displayName}]!")
                } else {
                    val failure = result.exceptionOrNull()
                    Log.w(TAG, "Tóm tắt phiên '${session.name}' thất bại: ${failure?.message}")
                    if (failure is com.csorca.orcaaitu.data.remote.ProxyServiceException &&
                        failure.errorCode in setOf(
                            com.csorca.orcaaitu.data.remote.ProxyErrorCode.DAILY_QUOTA_EXCEEDED,
                            com.csorca.orcaaitu.data.remote.ProxyErrorCode.SERVICE_LOCKED,
                            com.csorca.orcaaitu.data.remote.ProxyErrorCode.ACCESS_CODE_REQUIRED
                        )
                    ) {
                        Log.w(TAG, "Dừng sớm batch SummaryWorker do lỗi Proxy [${failure.errorCode}].")
                        fatalProxyStop = true
                        break
                    }
                }
            }

            if (anySessionSuccess && displaySummaryContent != null && displayModelInfo != null) {
                // 3. Pop up Floating Chat Bubble first (in-process if alive; otherwise try startService)
                val isOverlayActive = com.csorca.orcaaitu.service.FloatingBubbleService.isOverlayPermissionGranted(applicationContext)
                var bubbleShown = false
                try {
                    preferences.setHasUnreadSummary(true)
                    if (isOverlayActive) {
                        bubbleShown = com.csorca.orcaaitu.service.FloatingBubbleService.show(
                            context = applicationContext,
                            summaryContent = displaySummaryContent,
                            modelInfo = displayModelInfo,
                            sessionId = displaySessionId,
                            wakeToState1 = true
                        )
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Không thể hiển thị Bong bóng nổi: ${e.message}")
                }

                // 4. Trigger Status Bar Notification if enabled, overlay missing, or Android blocked cold background service start
                val shouldShowStatusBarNotif = preferences.isSummaryStatusBarNotificationEnabled() || !isOverlayActive || !bubbleShown

                if (shouldShowStatusBarNotif) {
                    try {
                        val parsed = com.csorca.orcaaitu.domain.filter.SummaryParser.parse(displaySummaryContent)
                        val timeShort = ZonedDateTime.now().format(TIME_SHORT_FORMATTER)
                        com.csorca.orcaaitu.service.SummaryNotificationHelper.showSummaryReportNotification(
                            context = applicationContext,
                            timeSlot = nominalShiftTag ?: timeShort,
                            messageCount = displayMessageCount,
                            parsed = parsed,
                            rawSummary = displaySummaryContent,
                            modelInfo = displayModelInfo,
                            sessionId = displaySessionId
                        )
                    } catch (e: Exception) {
                        Log.w(TAG, "Không thể gửi Heads-up Notification: ${e.message}")
                    }
                }

                rescheduleNextOccurrenceIfNeeded()
                Result.success()
            } else if (anySessionSuccess || fatalProxyStop) {
                rescheduleNextOccurrenceIfNeeded()
                Result.success()
            } else {
                Log.w(TAG, "Toàn bộ các phiên đều thất bại. Số lần đã thử: $runAttemptCount.")
                if (runAttemptCount >= 2) {
                    rescheduleNextOccurrenceIfNeeded()
                    Result.failure()
                } else {
                    Result.retry()
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Lỗi ngoại lệ trong SummaryWorker: ${e.message}. Số lần đã thử: $runAttemptCount.", e)
            if (runAttemptCount >= 2) {
                rescheduleNextOccurrenceIfNeeded()
                Result.failure()
            } else {
                Result.retry()
            }
        }
    }

    companion object {
        private const val TAG = "SummaryWorker"
        private val TIME_SHORT_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    }
}

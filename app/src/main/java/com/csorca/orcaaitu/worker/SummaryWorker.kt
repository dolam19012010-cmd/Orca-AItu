package com.csorca.orcaaitu.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.csorca.orcaaitu.data.local.AppDatabase
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.data.remote.ProxyErrorCode
import com.csorca.orcaaitu.data.remote.ProxyServiceException
import com.csorca.orcaaitu.service.SummaryNotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class SummaryWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val targetHour = inputData.getInt(WorkScheduler.KEY_TARGET_HOUR, -1)
        val targetMinute = inputData.getInt(WorkScheduler.KEY_TARGET_MINUTE, -1)
        val isScheduledShift = targetHour in 0..23 && targetMinute in 0..59
        val nominalTime = if (isScheduledShift) {
            inputData.getString(WorkScheduler.KEY_NOMINAL_TIME) ?: WorkScheduler.formatShiftTime(targetHour, targetMinute)
        } else null
        val nominalShiftTag = if (isScheduledShift) {
            inputData.getString(WorkScheduler.KEY_NOMINAL_SHIFT_TAG) ?: WorkScheduler.formatShiftTag(targetHour, targetMinute)
        } else null
        val targetDateKey = inputData.getString(WorkScheduler.KEY_TARGET_DATE)?.takeIf { it.isNotBlank() }
            ?: WorkScheduler.formatDateKey(Calendar.getInstance())
        val isBackupTrigger = inputData.getBoolean(WorkScheduler.KEY_IS_BACKUP_TRIGGER, false)
        val slotClaimKey = if (isScheduledShift && nominalTime != null) "${targetDateKey}_${nominalTime}" else null

        val database = AppDatabase.getDatabase(applicationContext)
        val preferences = UserPreferences.getInstance(applicationContext)

        if (isScheduledShift && nominalTime != null) {
            if (!WorkScheduler.isHourConfigured(applicationContext, targetHour, targetMinute)) {
                Log.i(TAG, "Ca [$nominalTime] đã bị tắt hoặc xóa khỏi cấu hình. Bỏ qua.")
                return Result.success()
            }
            if (preferences.isShiftHandledForDate(targetDateKey, nominalTime)) {
                Log.i(TAG, "Ca [$nominalShiftTag - $targetDateKey] đã xử lý xong trước đó. Bỏ qua chạy trùng.")
                if (!isBackupTrigger) {
                    withContext(NonCancellable) {
                        WorkScheduler.scheduleNextOccurrence(
                            context = applicationContext,
                            hour = targetHour,
                            minute = targetMinute,
                            executedDateKey = targetDateKey
                        )
                    }
                }
                return Result.success()
            }
            if (isBackupTrigger) {
                val primaryWorkName = WorkScheduler.getWorkNameForDate(targetHour, targetMinute, targetDateKey)
                val primaryActive = try {
                    WorkManager.getInstance(applicationContext)
                        .getWorkInfosForUniqueWork(primaryWorkName)
                        .get()
                        .any { info ->
                            info.state == WorkInfo.State.RUNNING ||
                                info.state == WorkInfo.State.ENQUEUED ||
                                info.state == WorkInfo.State.BLOCKED
                        }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    false
                }
                if (primaryActive) {
                    Log.i(TAG, "Ca chính [$nominalShiftTag - $targetDateKey] đang hoạt động/chờ chạy. Backup bỏ qua.")
                    return Result.success()
                }
            }
            if (slotClaimKey != null && !activeShiftClaims.add(slotClaimKey)) {
                Log.i(TAG, "Ca [$slotClaimKey] đang được chạy ở tiến trình khác. Bỏ qua chạy trùng.")
                return Result.success()
            }
        }

        suspend fun rescheduleNextOccurrenceIfNeeded() {
            if (isScheduledShift) {
                withContext(NonCancellable) {
                    try {
                        WorkScheduler.scheduleNextOccurrence(
                            context = applicationContext,
                            hour = targetHour,
                            minute = targetMinute,
                            executedDateKey = targetDateKey
                        )
                    } catch (e: Exception) {
                        Log.w(TAG, "Không thể tái lập lịch cho ca $nominalShiftTag: ${e.message}")
                    }
                }
            }
        }

        fun markShiftHandledAndCleanupBackup() {
            if (isScheduledShift && nominalTime != null) {
                preferences.markShiftHandledForDate(targetDateKey, nominalTime)
                if (!isBackupTrigger) {
                    try {
                        WorkManager.getInstance(applicationContext).cancelUniqueWork(
                            WorkScheduler.getBackupWorkNameForDate(targetHour, targetMinute, targetDateKey)
                        )
                    } catch (_: Exception) {}
                }
            }
        }

        try {
            if (runAttemptCount >= 2) {
                Log.w(TAG, "SummaryWorker đã vượt quá số lần thử lại tối đa ($runAttemptCount). Dừng tác vụ để tiết kiệm pin.")
                markShiftHandledAndCleanupBackup()
                rescheduleNextOccurrenceIfNeeded()
                return Result.failure()
            }

            val isManagedCodeMode = preferences.isManagedCodeMode()
            val keyPool = if (!isManagedCodeMode) preferences.getKeyPool().filter { it.isEnabled && it.rawKey.isNotBlank() } else emptyList()

            Log.i(TAG, "SummaryWorker bắt đầu thực thi tác vụ tóm tắt [${nominalShiftTag ?: "Thủ công"}] (CloudCode=$isManagedCodeMode, backup=$isBackupTrigger)...")

            if (isManagedCodeMode) {
                if (preferences.getProxyExecutionConfig() == null) {
                    Log.i(TAG, "Đang bật Key sẵn (Cloud) nhưng chưa nhập Mã truy cập hợp lệ. Hoàn tất chu kỳ.")
                    markShiftHandledAndCleanupBackup()
                    rescheduleNextOccurrenceIfNeeded()
                    return Result.success()
                }
            } else if (keyPool.isEmpty()) {
                Log.i(TAG, "Chưa thiết lập bất kỳ API Key nào trong Key Pool. Hoàn tất chu kỳ để tiết kiệm pin.")
                markShiftHandledAndCleanupBackup()
                rescheduleNextOccurrenceIfNeeded()
                return Result.success()
            }

            // 1. Purge notifications older than 24h and fetch messages within 24h (cap at 300 so quiet VIP sessions aren't starved)
            val cutoff24h = System.currentTimeMillis() - (24 * 60 * 60 * 1000L)
            database.notificationDao().deleteOldNotifications(cutoff24h)
            val notificationsIn24h = database.notificationDao().getNotificationsWithin24Hours(limit = 300)

            Log.i(TAG, "Tìm thấy ${notificationsIn24h.size} tin nhắn trong 24h qua. Tiến hành tóm tắt tuần tự tất cả phiên định kỳ (bất kể có tin mới hay không)...")

            // 2. Load all sessions and order strictly for batch execution (Main session first, then by creation date)
            val allSessions = preferences.loadSessions()
            val orderedSessions = com.csorca.orcaaitu.domain.ai.SequentialAiQueue.orderSessionsForBatch(allSessions)
            val mainScheduledHours = preferences.getScheduledHours()
            val eligibleSessions = orderedSessions.filter { session ->
                WorkScheduler.shouldSessionRunForShift(session, nominalTime, mainScheduledHours)
            }
            if (eligibleSessions.isEmpty()) {
                Log.i(TAG, "Không có phiên nào cấu hình chạy ở khung giờ [${nominalTime ?: "Thủ công"}]. Hoàn tất ca.")
                markShiftHandledAndCleanupBackup()
                rescheduleNextOccurrenceIfNeeded()
                return Result.success()
            }
            val activeSessionId = preferences.getSelectedSessionId()

            var anySessionSuccess = false
            var fatalProxyErrorCode: ProxyErrorCode? = null
            var displaySummaryContent: String? = null
            var displayModelInfo: String? = null
            var displayMessageCount = 0
            var displaySessionId: String = activeSessionId

            for (session in eligibleSessions) {
                val sessionMsgs = com.csorca.orcaaitu.domain.filter.SessionMessageFilter.filter(notificationsIn24h, session)
                val queuedSnapshot = preferences.getQueuedPrompts(session.id)
                val queuedInstruction = WorkScheduler.formatQueuedPromptsForInstruction(queuedSnapshot)

                Log.i(TAG, "Bắt đầu tóm tắt tuần tự cho phiên '${session.name}' (${sessionMsgs.size} tin nhắn, ${queuedSnapshot.size} lời dặn chờ)...")
                val result = com.csorca.orcaaitu.domain.LiveAiChatHelper.summarizeSession(
                    context = applicationContext,
                    session = session,
                    userQueryOrInstruction = queuedInstruction,
                    nominalShiftTag = nominalShiftTag,
                    thinkingLevelOverride = com.csorca.orcaaitu.data.preferences.AssistantThinkingLevel.DEEP,
                    forceStream = true
                )

                if (result.isSuccess) {
                    anySessionSuccess = true
                    if (queuedSnapshot.isNotEmpty()) {
                        preferences.consumeQueuedPrompts(session.id, queuedSnapshot)
                    }
                    val (cleanSummary, usedKeyConfig) = result.getOrThrow()
                    val modelInfo = "${usedKeyConfig.provider.displayName} • ${usedKeyConfig.modelName}"

                    if (session.id == activeSessionId || displaySummaryContent == null) {
                        displaySummaryContent = cleanSummary
                        displayModelInfo = modelInfo
                        displayMessageCount = sessionMsgs.size
                        displaySessionId = session.id
                    }
                    Log.i(TAG, "Tóm tắt phiên '${session.name}' thành công bằng [${usedKeyConfig.provider.displayName}]!")
                } else {
                    val failure = result.exceptionOrNull()
                    Log.w(TAG, "Tóm tắt phiên '${session.name}' thất bại: ${failure?.message}")
                    if (failure is ProxyServiceException &&
                        failure.errorCode in setOf(
                            ProxyErrorCode.DAILY_QUOTA_EXCEEDED,
                            ProxyErrorCode.SERVICE_LOCKED,
                            ProxyErrorCode.ACCESS_CODE_REQUIRED
                        )
                    ) {
                        Log.w(TAG, "Dừng sớm batch SummaryWorker do lỗi Proxy [${failure.errorCode}].")
                        fatalProxyErrorCode = failure.errorCode
                        break
                    }
                }
            }

            if (anySessionSuccess && displaySummaryContent != null && displayModelInfo != null) {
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
                        if (bubbleShown && !com.csorca.orcaaitu.service.FloatingBubbleService.isOverlayAttached) {
                            delay(450L)
                            bubbleShown = com.csorca.orcaaitu.service.FloatingBubbleService.isOverlayAttached
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Không thể hiển thị Bong bóng nổi: ${e.message}")
                }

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

                markShiftHandledAndCleanupBackup()
                rescheduleNextOccurrenceIfNeeded()
                return Result.success()
            } else if (anySessionSuccess || fatalProxyErrorCode != null) {
                if (!anySessionSuccess && fatalProxyErrorCode != null) {
                    try {
                        val timeShort = ZonedDateTime.now().format(TIME_SHORT_FORMATTER)
                        com.csorca.orcaaitu.service.SummaryNotificationHelper.showShiftProxyAlertNotification(
                            context = applicationContext,
                            timeSlot = nominalTime ?: timeShort,
                            errorCode = fatalProxyErrorCode
                        )
                    } catch (e: Exception) {
                        Log.w(TAG, "Không thể gửi cảnh báo Proxy quota/lock: ${e.message}")
                    }
                }
                markShiftHandledAndCleanupBackup()
                rescheduleNextOccurrenceIfNeeded()
                return Result.success()
            } else {
                Log.w(TAG, "Toàn bộ các phiên đều thất bại. Số lần đã thử: $runAttemptCount.")
                return if (runAttemptCount >= 1) {
                    markShiftHandledAndCleanupBackup()
                    rescheduleNextOccurrenceIfNeeded()
                    Result.failure()
                } else {
                    Result.retry()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Lỗi ngoại lệ trong SummaryWorker: ${e.message}. Số lần đã thử: $runAttemptCount.", e)
            return if (runAttemptCount >= 1) {
                markShiftHandledAndCleanupBackup()
                rescheduleNextOccurrenceIfNeeded()
                Result.failure()
            } else {
                Result.retry()
            }
        } finally {
            if (slotClaimKey != null) {
                activeShiftClaims.remove(slotClaimKey)
            }
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        return ForegroundInfo(
            SummaryNotificationHelper.SHIFT_FOREGROUND_NOTIFICATION_ID,
            SummaryNotificationHelper.buildShiftForegroundNotification(applicationContext)
        )
    }

    companion object {
        private const val TAG = "SummaryWorker"
        private val TIME_SHORT_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
        private val activeShiftClaims = ConcurrentHashMap.newKeySet<String>()
    }
}

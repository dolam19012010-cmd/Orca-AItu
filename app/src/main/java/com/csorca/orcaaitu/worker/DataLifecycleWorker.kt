package com.csorca.orcaaitu.worker

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.csorca.orcaaitu.data.local.AppDatabase
import com.csorca.orcaaitu.data.local.DailyMemoryEntity
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.data.remote.ProxyErrorCode
import com.csorca.orcaaitu.data.remote.ProxyServiceException
import com.csorca.orcaaitu.data.remote.UniversalAiClient
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class DataLifecycleWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val database = AppDatabase.getDatabase(applicationContext)
        val preferences = UserPreferences.getInstance(applicationContext)
        val keyPool = preferences.getKeyPool().filter { it.isEnabled && it.rawKey.isNotBlank() }

        Log.i(TAG, "DataLifecycleWorker bắt đầu chu kỳ dọn dẹp và nén bộ nhớ ngày...")

        val tz = com.csorca.orcaaitu.domain.assistant.ContextPacker.resolveTimeZone(preferences.getUserTimezone())
        val now = Calendar.getInstance(tz)
        val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).apply { timeZone = tz }
        val todayStr = dateFormat.format(now.time)

        // 1. Calculate Start and End timestamps of Today in user's configured timezone
        val startOfDay = Calendar.getInstance(tz).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val endOfDay = System.currentTimeMillis()

        // 2. Rollup: Evolve & refine 1 unified Living Contextual Memory from previous memory, today's shifts & long-term tasks
        var shouldRetryRollup = false
        if (preferences.isContextualMemoryRollupEnabled()) {
            val isManagedCodeMode = preferences.isManagedCodeMode()
            val hasAiBackend = if (isManagedCodeMode) {
                preferences.getProxyExecutionConfig() != null
            } else {
                keyPool.isNotEmpty()
            }
            try {
                val todaySummaries = database.summaryDao().getSummariesInRange(startOfDay, endOfDay)
                val existingMemory = database.dailyMemoryDao().getMemoryByDate(todayStr)
                val previousMemory = database.dailyMemoryDao().getRecentDailyMemories(limit = 1).firstOrNull()?.condensedMemory.orEmpty()
                val activeAlarms = database.smartAlarmDao().getActiveAlarms()
                val fixedContext = preferences.getCustomFixedContext().trim()

                if ((todaySummaries.isNotEmpty() || activeAlarms.isNotEmpty()) && existingMemory == null && hasAiBackend) {
                    val totalMessages = todaySummaries.sumOf { it.messageCount }
                    val combinedText = if (todaySummaries.isNotEmpty()) {
                        todaySummaries.joinToString("\n\n---\n\n") {
                            "【Ca: ${it.targetTimeSlot}】\n${it.summaryContent}"
                        }
                    } else {
                        "(Không có tóm tắt ca mới trong ngày)"
                    }
                    val activeTasksText = if (activeAlarms.isNotEmpty()) {
                        activeAlarms.take(25).joinToString("\n") { task ->
                            val label = task.targetDateLabel.ifBlank { "Chưa rõ hạn" }
                            "- ${task.taskTitle} [$label]"
                        }
                    } else {
                        "(Không có nhiệm vụ dài hạn đang mở)"
                    }

                    val isEn = preferences.getEffectiveAiLanguage() == com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH
                    val rollupPrompt = if (isEn) {
                        """
                        You maintain ONE living "UNIFIED CONTEXTUAL MEMORY" for the user (date $todayStr).
                        Merge and refine the existing memory with today's new shifts and long-term open tasks. Prune completed or expired items.

                        [EXISTING MEMORY]:
                        ${previousMemory.ifBlank { "(Empty - first build)" }}

                        [USER FIXED CONTEXT]:
                        ${fixedContext.ifBlank { "(None)" }}

                        [TODAY'S SHIFT SUMMARIES ($todayStr)]:
                        $combinedText

                        [OPEN LONG-TERM TASKS & UPCOMING DEADLINES]:
                        $activeTasksText

                        REQUIREMENT:
                        Output ONE clean, updated memory document (max 8-10 concise bullets in English) covering:
                        1. User profile, habits, preferences & communication style
                        2. Active long-term goals, upcoming deadlines & unfinished commitments
                        3. Key ongoing context, people/projects & important notes to remember
                        Be dense, factual, and eliminate duplicates or stale completed items.
                        """.trimIndent()
                    } else {
                        """
                        Bạn duy trì DUY NHẤT 1 bản "TRÍ NHỚ NGỮ CẢNH HỢP NHẤT" sống cho người dùng (ngày $todayStr).
                        Hãy cập nhật, hợp nhất và tinh gọn bản trí nhớ cũ với diễn biến hôm nay cùng các nhiệm vụ dài hạn còn mở; tự động loại bỏ việc cũ đã xong hoặc hết hạn.

                        [TRÍ NHỚ NGỮ CẢNH HIỆN CÓ]:
                        ${previousMemory.ifBlank { "(Trống - khởi tạo lần đầu)" }}

                        [BỐI CẢNH CỐ ĐỊNH NGƯỜI DÙNG]:
                        ${fixedContext.ifBlank { "(Không có)" }}

                        [CÁC CA TÓM TẮT HÔM NAY ($todayStr)]:
                        $combinedText

                        [NHIỆM VỤ DÀI HẠN & DEADLINE TƯƠNG LAI ĐANG MỞ]:
                        $activeTasksText

                        YÊU CẦU:
                        Trả về DUY NHẤT 1 bản trí nhớ cập nhật súc tích (tối đa 8-10 gạch đầu dòng tiếng Việt) gồm:
                        1. Hồ sơ, thói quen, sở thích & văn phong giao tiếp của người dùng
                        2. Việc xa cần làm, mục tiêu dài hạn & deadline tương lai còn dang dở
                        3. Lưu ý ngữ cảnh, con người/dự án quan trọng cần nhớ lâu
                        Không trùng lặp, không rườm rà.
                        """.trimIndent()
                    }

                    val result = com.csorca.orcaaitu.domain.ai.SequentialAiQueue.execute(
                        context = applicationContext,
                        session = com.csorca.orcaaitu.data.preferences.SummarySessionConfig.createMainSession(),
                        prompt = rollupPrompt,
                        proxyRoundContext = if (isManagedCodeMode) {
                            com.csorca.orcaaitu.data.remote.ProxyRoundContext(roundOverride = "daily_memory")
                        } else {
                            null
                        }
                    )

                    if (result.isSuccess) {
                        val (condensed, _) = result.getOrThrow()
                        val dailyEntity = DailyMemoryEntity(
                            dateString = todayStr,
                            timestamp = System.currentTimeMillis(),
                            totalMessagesProcessed = totalMessages,
                            shiftCount = todaySummaries.size,
                            condensedMemory = condensed
                        )
                        val insertedId = database.withTransaction {
                            val id = database.dailyMemoryDao().insert(dailyEntity)
                            database.dailyMemoryDao().deleteAllExcept(id)
                            id
                        }
                        Log.i(TAG, "Đã cập nhật Trí nhớ ngữ cảnh hợp nhất cho $todayStr (id=$insertedId)")
                    } else {
                        val failure = result.exceptionOrNull()
                        val isFatalProxy = failure is ProxyServiceException && failure.errorCode in setOf(
                            ProxyErrorCode.ACCESS_CODE_REQUIRED,
                            ProxyErrorCode.SERVICE_LOCKED,
                            ProxyErrorCode.DAILY_QUOTA_EXCEEDED
                        )
                        if (!isFatalProxy && runAttemptCount < 2) {
                            shouldRetryRollup = true
                        }
                        Log.w(TAG, "Cập nhật Trí nhớ ngữ cảnh thất bại (retry=$shouldRetryRollup): ${failure?.message}")
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Lỗi khi cập nhật Trí nhớ ngữ cảnh: ${e.message}", e)
                val isFatalProxy = e is ProxyServiceException && e.errorCode in setOf(
                    ProxyErrorCode.ACCESS_CODE_REQUIRED,
                    ProxyErrorCode.SERVICE_LOCKED,
                    ProxyErrorCode.DAILY_QUOTA_EXCEEDED
                )
                if (hasAiBackend && !isFatalProxy && runAttemptCount < 2) {
                    shouldRetryRollup = true
                }
            }
        }

        // 3. Clear Raw Notifications older than 24 hours that are already processed (TTL = 24h)
        try {
            val oneDayAgo = System.currentTimeMillis() - (24 * 60 * 60 * 1000L)
            database.notificationDao().deleteOldProcessed(oneDayAgo)
            Log.i(TAG, "Đã dọn dẹp sạch sẽ các tin nhắn thô đã xử lý cũ hơn 24 giờ.")
        } catch (e: Exception) {
            Log.e(TAG, "Lỗi khi xóa tin nhắn cũ: ${e.message}", e)
        }

        // 4. Clear Shift Summaries older than 30 days (TTL = 30 days)
        try {
            val thirtyDaysAgo = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000L)
            database.summaryDao().deleteOldSummaries(thirtyDaysAgo)
            Log.i(TAG, "Đã dọn dẹp các bản tóm tắt ca cũ hơn 30 ngày.")
        } catch (e: Exception) {
            Log.e(TAG, "Lỗi khi dọn dẹp tóm tắt 30 ngày: ${e.message}", e)
        }

        return if (shouldRetryRollup) Result.retry() else Result.success()
    }

    companion object {
        private const val TAG = "DataLifecycleWorker"
    }
}

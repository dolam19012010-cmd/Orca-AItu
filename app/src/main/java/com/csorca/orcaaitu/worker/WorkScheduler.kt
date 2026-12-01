package com.csorca.orcaaitu.worker

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

object WorkScheduler {

    private const val TAG = "WorkScheduler"
    private const val WORK_LIFECYCLE_NAME = "Aitu_Data_Lifecycle"
    const val MANUAL_WORK_NAME = "Aitu_Manual_Summary"

    const val KEY_TARGET_HOUR = "target_hour"
    const val KEY_TARGET_MINUTE = "target_minute"
    const val KEY_NOMINAL_SHIFT_TAG = "nominal_shift_tag"
    const val KEY_NOMINAL_TIME = "nominal_time"

    fun formatShiftTag(hour: Int, minute: Int): String = "Ca: %02d:%02d".format(Locale.US, hour, minute)
    fun formatShiftTime(hour: Int, minute: Int): String = "%02d:%02d".format(Locale.US, hour, minute)
    fun getWorkName(hour: Int, minute: Int): String = "Aitu_Summary_${hour}h${minute}"
    fun getTag(hour: Int, minute: Int): String = "Aitu_Summary_Tag_${hour}h${minute}"

    fun formatQueuedPromptsForInstruction(prompts: List<String>): String? {
        val clean = prompts.map { it.trim() }.filter { it.isNotBlank() }
        if (clean.isEmpty()) return null
        if (clean.size == 1) return clean.first()
        return clean.mapIndexed { idx, item -> "${idx + 1}. $item" }.joinToString("\n")
    }

    fun findNextScheduledTimeLabel(hours: List<String>, nowMillis: Long = System.currentTimeMillis()): String? {
        var bestDelay = Long.MAX_VALUE
        var bestLabel: String? = null
        for (raw in hours) {
            val parts = raw.trim().split(":")
            if (parts.size != 2) continue
            val hour = parts[0].toIntOrNull() ?: continue
            val minute = parts[1].toIntOrNull() ?: continue
            if (hour !in 0..23 || minute !in 0..59) continue
            val delay = calculateInitialDelay(hour, minute, nowMillis)
            if (delay < bestDelay) {
                bestDelay = delay
                bestLabel = formatShiftTime(hour, minute)
            }
        }
        return bestLabel
    }

    fun consumeLeadingSnapshot(current: List<String>, consumedSnapshot: List<String>): List<String> {
        if (current.isEmpty() || consumedSnapshot.isEmpty()) return current
        for (startOffset in consumedSnapshot.indices) {
            val suffixSize = consumedSnapshot.size - startOffset
            if (suffixSize <= current.size) {
                var allMatch = true
                for (i in 0 until suffixSize) {
                    if (current[i] != consumedSnapshot[startOffset + i]) {
                        allMatch = false
                        break
                    }
                }
                if (allMatch) {
                    return current.drop(suffixSize)
                }
            }
        }
        return current
    }

    /**
     * Calculates delay in milliseconds from [nowMillis] to the next occurrence of [targetHour]:[targetMinute]:00.000.
     * Guaranteed to anchor to exact wall-clock seconds, eliminating cumulative drift.
     */
    fun calculateInitialDelay(targetHour: Int, targetMinute: Int, nowMillis: Long = System.currentTimeMillis()): Long {
        val now = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val target = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, targetHour)
            set(Calendar.MINUTE, targetMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        if (target.timeInMillis <= now.timeInMillis) {
            target.add(Calendar.DAY_OF_YEAR, 1)
        }

        return target.timeInMillis - now.timeInMillis
    }

    /**
     * Calculates delay in milliseconds for the subsequent occurrence of [targetHour]:[targetMinute]:00.000.
     */
    fun calculateNextOccurrenceDelay(targetHour: Int, targetMinute: Int, nowMillis: Long = System.currentTimeMillis()): Long {
        return calculateInitialDelay(targetHour, targetMinute, nowMillis)
    }

    /**
     * Schedules daily summary tasks dynamically based on user-configured hours (UserPreferences),
     * using wall-clock anchored OneTimeWorkRequests to eliminate cumulative drift.
     * Also schedules daily data lifecycle worker (cleanup + daily memory rollup) at 23:50.
     */
    fun scheduleDailySummaries(context: Context) {
        val workManager = WorkManager.getInstance(context)
        val preferences = com.csorca.orcaaitu.data.preferences.UserPreferences.getInstance(context)
        val hoursList = (preferences.getScheduledHours() + preferences.loadSessions().filter { it.isScheduled }.flatMap { it.scheduledHours }).distinct().sorted()

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        // 1. Dynamically schedule for each user-defined hour using wall-clock anchored OneTimeWorkRequest
        for (timeStr in hoursList) {
            val parts = timeStr.split(":")
            if (parts.size == 2) {
                val hour = parts[0].toIntOrNull() ?: continue
                val minute = parts[1].toIntOrNull() ?: continue
                val workName = getWorkName(hour, minute)

                // Cancel legacy periodic work with this name to ensure clean migration
                try {
                    workManager.cancelUniqueWork(workName)
                } catch (_: Exception) {}

                val initialDelay = calculateInitialDelay(hour, minute)
                val inputData = Data.Builder()
                    .putInt(KEY_TARGET_HOUR, hour)
                    .putInt(KEY_TARGET_MINUTE, minute)
                    .putString(KEY_NOMINAL_SHIFT_TAG, formatShiftTag(hour, minute))
                    .putString(KEY_NOMINAL_TIME, formatShiftTime(hour, minute))
                    .build()

                val request = OneTimeWorkRequestBuilder<SummaryWorker>()
                    .setInputData(inputData)
                    .setInitialDelay(initialDelay, TimeUnit.MILLISECONDS)
                    .setConstraints(constraints)
                    .setBackoffCriteria(
                        BackoffPolicy.EXPONENTIAL,
                        15,
                        TimeUnit.MINUTES
                    )
                    .addTag(getTag(hour, minute))
                    .build()

                workManager.enqueueUniqueWork(
                    workName,
                    ExistingWorkPolicy.REPLACE,
                    request
                )
                Log.i(TAG, "Đã lập lịch OneTimeWork cho ca ${formatShiftTag(hour, minute)} với delay ${initialDelay}ms")
            }
        }

        // 2. Schedule 23:50 Data Lifecycle & Rollup job
        val initialDelay2350 = calculateInitialDelay(23, 50)
        val lifecycleRequest = PeriodicWorkRequestBuilder<DataLifecycleWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelay2350, TimeUnit.MILLISECONDS)
            .build()

        workManager.enqueueUniquePeriodicWork(
            WORK_LIFECYCLE_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            lifecycleRequest
        )
    }

    /**
     * Reschedules the next occurrence of a shift after completion of the current worker run.
     * Verifies that the shift is still configured before enqueuing.
     */
    fun scheduleNextOccurrence(context: Context, hour: Int, minute: Int) {
        val preferences = com.csorca.orcaaitu.data.preferences.UserPreferences.getInstance(context)
        val hoursList = (preferences.getScheduledHours() + preferences.loadSessions().filter { it.isScheduled }.flatMap { it.scheduledHours }).distinct()
        val timeFormatted = formatShiftTime(hour, minute)
        val exists = hoursList.any { it.trim() == timeFormatted || it.trim() == "$hour:$minute" }

        val workName = getWorkName(hour, minute)
        val workManager = WorkManager.getInstance(context)

        if (!exists) {
            Log.i(TAG, "Ca $timeFormatted không còn tồn tại trong cấu hình. Huỷ bỏ tái lập lịch.")
            workManager.cancelUniqueWork(workName)
            return
        }

        val nextDelay = calculateNextOccurrenceDelay(hour, minute)
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val inputData = Data.Builder()
            .putInt(KEY_TARGET_HOUR, hour)
            .putInt(KEY_TARGET_MINUTE, minute)
            .putString(KEY_NOMINAL_SHIFT_TAG, formatShiftTag(hour, minute))
            .putString(KEY_NOMINAL_TIME, formatShiftTime(hour, minute))
            .build()

        val request = OneTimeWorkRequestBuilder<SummaryWorker>()
            .setInputData(inputData)
            .setInitialDelay(nextDelay, TimeUnit.MILLISECONDS)
            .setConstraints(constraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                15,
                TimeUnit.MINUTES
            )
            .addTag(getTag(hour, minute))
            .build()

        workManager.enqueueUniqueWork(
            workName,
            ExistingWorkPolicy.REPLACE,
            request
        )
        Log.i(TAG, "Đã tự động tái lập lịch ca tiếp theo [${formatShiftTag(hour, minute)}] sau ${nextDelay}ms")
    }

    /**
     * Cancels a specific scheduled summary worker ONLY if no active session (Main or Scheduled custom)
     * still has [hourStr] configured.
     */
    fun cancelScheduledHour(context: Context, hourStr: String) {
        val preferences = com.csorca.orcaaitu.data.preferences.UserPreferences.getInstance(context)
        val activeHours = (preferences.getScheduledHours() + preferences.loadSessions().filter { it.isScheduled }.flatMap { it.scheduledHours })
            .map { it.trim() }
            .toSet()
        val trimmed = hourStr.trim()
        if (trimmed in activeHours) return

        val parts = trimmed.split(":")
        if (parts.size == 2) {
            val hour = parts[0].toIntOrNull() ?: return
            val minute = parts[1].toIntOrNull() ?: return
            WorkManager.getInstance(context).cancelUniqueWork(getWorkName(hour, minute))
        }
    }

    /**
     * Triggers an immediate one-time summary work request
     * for manual testing and instant report generation.
     */
    fun triggerImmediateSummary(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<SummaryWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                15,
                TimeUnit.MINUTES
            )
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            MANUAL_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}

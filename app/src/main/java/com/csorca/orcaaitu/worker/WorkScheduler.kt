package com.csorca.orcaaitu.worker

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.csorca.orcaaitu.data.preferences.SummarySessionConfig
import com.csorca.orcaaitu.receiver.ShiftAlarmReceiver
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

object WorkScheduler {

    private const val TAG = "WorkScheduler"
    private const val WORK_LIFECYCLE_NAME = "Aitu_Data_Lifecycle"
    const val MANUAL_WORK_NAME = "Aitu_Manual_Summary"
    private const val BACKUP_DELAY_OFFSET_MS = 120_000L
    const val MAX_SHIFT_JITTER_MS = 180_000L

    fun computeDeviceJitterMs(deviceSeed: String, maxJitterMs: Long = MAX_SHIFT_JITTER_MS): Long {
        val cleanSeed = deviceSeed.trim()
        if (cleanSeed.isEmpty() || maxJitterMs <= 0L) return 0L
        val crc = java.util.zip.CRC32()
        crc.update(cleanSeed.toByteArray(Charsets.UTF_8))
        return crc.value % maxJitterMs
    }

    const val KEY_TARGET_HOUR = "target_hour"
    const val KEY_TARGET_MINUTE = "target_minute"
    const val KEY_NOMINAL_SHIFT_TAG = "nominal_shift_tag"
    const val KEY_NOMINAL_TIME = "nominal_time"
    const val KEY_TARGET_DATE = "target_date"
    const val KEY_IS_BACKUP_TRIGGER = "is_backup_trigger"

    fun formatShiftTag(hour: Int, minute: Int): String = "Ca: %02d:%02d".format(Locale.US, hour, minute)
    fun formatShiftTime(hour: Int, minute: Int): String = "%02d:%02d".format(Locale.US, hour, minute)

    fun normalizeShiftHour(raw: String): String? {
        val parts = raw.trim().split(":")
        if (parts.size != 2) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val minute = parts[1].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return formatShiftTime(hour, minute)
    }

    fun shouldSessionRunForShift(
        session: SummarySessionConfig,
        nominalTime: String?,
        mainScheduledHours: List<String>
    ): Boolean {
        if (!session.isMain && !session.isScheduled) return false
        if (nominalTime.isNullOrBlank()) return true
        val target = normalizeShiftHour(nominalTime) ?: return false
        val effectiveHours = if (session.isMain) {
            session.scheduledHours.ifEmpty { mainScheduledHours }
        } else {
            session.scheduledHours
        }
        return effectiveHours.mapNotNull(::normalizeShiftHour).any { it == target }
    }
    fun formatDateKey(cal: Calendar): String =
        "%04d-%02d-%02d".format(
            Locale.US,
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )

    fun getWorkName(hour: Int, minute: Int): String = "Aitu_Summary_${hour}h${minute}"
    fun getWorkNameForDate(hour: Int, minute: Int, dateKey: String): String =
        "Aitu_Summary_${dateKey}_${hour}h${minute}"

    fun getBackupWorkNameForDate(hour: Int, minute: Int, dateKey: String): String =
        "Aitu_Summary_Backup_${dateKey}_${hour}h${minute}"

    fun getTag(hour: Int, minute: Int): String = "Aitu_Summary_Tag_${hour}h${minute}"
    fun getShiftAlarmRequestCode(hour: Int, minute: Int): Int = 41_000 + (hour * 60) + minute

    private fun parseCompletedSlotsMap(rawRecord: String?): MutableMap<String, MutableSet<String>> {
        val map = mutableMapOf<String, MutableSet<String>>()
        val raw = rawRecord?.trim().orEmpty()
        if (raw.isEmpty()) return map
        for (entry in raw.split(';')) {
            val trimmedEntry = entry.trim()
            val sep = trimmedEntry.indexOf('|')
            if (sep <= 0) continue
            val date = trimmedEntry.substring(0, sep).trim()
            if (date.isEmpty()) continue
            val slots = trimmedEntry.substring(sep + 1)
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (slots.isNotEmpty()) {
                map.getOrPut(date) { mutableSetOf() }.addAll(slots)
            }
        }
        return map
    }

    private fun formatCompletedSlotsMap(map: Map<String, Set<String>>): String {
        return map.entries
            .filter { it.key.isNotBlank() && it.value.isNotEmpty() }
            .sortedByDescending { it.key }
            .take(3)
            .joinToString(";") { (date, slots) ->
                "$date|${slots.sorted().joinToString(",")}"
            }
    }

    fun isSlotCompletedInRecord(rawRecord: String?, dateKey: String, slotTime: String): Boolean {
        val cleanDate = dateKey.trim()
        val cleanSlot = slotTime.trim()
        if (cleanDate.isEmpty() || cleanSlot.isEmpty()) return false
        val map = parseCompletedSlotsMap(rawRecord)
        return cleanSlot in map[cleanDate].orEmpty()
    }

    fun addCompletedSlotToRecord(rawRecord: String?, dateKey: String, slotTime: String): String {
        val cleanDate = dateKey.trim()
        val cleanSlot = slotTime.trim()
        if (cleanDate.isEmpty() || cleanSlot.isEmpty()) return rawRecord.orEmpty()
        val map = parseCompletedSlotsMap(rawRecord)
        map.getOrPut(cleanDate) { mutableSetOf() }.add(cleanSlot)
        return formatCompletedSlotsMap(map)
    }

    fun removeCompletedSlotFromRecord(rawRecord: String?, dateKey: String, slotTime: String): String {
        val cleanDate = dateKey.trim()
        val cleanSlot = slotTime.trim()
        if (cleanDate.isEmpty() || cleanSlot.isEmpty()) return rawRecord.orEmpty()
        val map = parseCompletedSlotsMap(rawRecord)
        val slots = map[cleanDate] ?: return formatCompletedSlotsMap(map)
        slots.remove(cleanSlot)
        if (slots.isEmpty()) {
            map.remove(cleanDate)
        }
        return formatCompletedSlotsMap(map)
    }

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

    fun calculateTargetCalendar(
        targetHour: Int,
        targetMinute: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Calendar {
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
        return target
    }

    fun calculateNextOccurrenceCalendar(
        targetHour: Int,
        targetMinute: Int,
        nowMillis: Long = System.currentTimeMillis(),
        executedDateKey: String? = null
    ): Calendar {
        val target = calculateTargetCalendar(targetHour, targetMinute, nowMillis + 60_000L)
        if (!executedDateKey.isNullOrBlank()) {
            while (formatDateKey(target) <= executedDateKey) {
                target.add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return target
    }

    /**
     * Calculates delay in milliseconds from [nowMillis] to the next occurrence of [targetHour]:[targetMinute]:00.000.
     * Guaranteed to anchor to exact wall-clock seconds, eliminating cumulative drift.
     */
    fun calculateInitialDelay(targetHour: Int, targetMinute: Int, nowMillis: Long = System.currentTimeMillis()): Long {
        val target = calculateTargetCalendar(targetHour, targetMinute, nowMillis)
        return target.timeInMillis - nowMillis
    }

    /**
     * Calculates delay in milliseconds for the subsequent occurrence of [targetHour]:[targetMinute]:00.000.
     */
    fun calculateNextOccurrenceDelay(targetHour: Int, targetMinute: Int, nowMillis: Long = System.currentTimeMillis()): Long {
        return calculateInitialDelay(targetHour, targetMinute, nowMillis)
    }

    private fun buildShiftAlarmPendingIntent(
        context: Context,
        hour: Int,
        minute: Int,
        targetDate: String,
        createFlags: Int = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    ): PendingIntent? {
        val intent = Intent(context.applicationContext, ShiftAlarmReceiver::class.java).apply {
            action = ShiftAlarmReceiver.ACTION_RUN_SHIFT
            putExtra(KEY_TARGET_HOUR, hour)
            putExtra(KEY_TARGET_MINUTE, minute)
            putExtra(KEY_TARGET_DATE, targetDate)
        }
        return PendingIntent.getBroadcast(
            context.applicationContext,
            getShiftAlarmRequestCode(hour, minute),
            intent,
            createFlags
        )
    }

    fun scheduleShiftAlarm(context: Context, hour: Int, minute: Int, triggerAtMillis: Long, targetDate: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildShiftAlarmPendingIntent(context, hour, minute, targetDate) ?: return
        try {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
            if (canExact) {
                try {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                } catch (e: SecurityException) {
                    Log.w(TAG, "Không đủ quyền exact alarm cho ca ${formatShiftTime(hour, minute)}, fallback sang setAndAllowWhileIdle: ${e.message}")
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                }
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Lỗi khi đặt AlarmManager cho ca ${formatShiftTime(hour, minute)}: ${e.message}")
        }
    }

    fun cancelShiftAlarm(context: Context, hour: Int, minute: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = buildShiftAlarmPendingIntent(
            context = context,
            hour = hour,
            minute = minute,
            targetDate = "",
            createFlags = PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            try {
                alarmManager.cancel(pi)
                pi.cancel()
            } catch (e: Exception) {
                Log.w(TAG, "Lỗi hủy AlarmManager cho ca ${formatShiftTime(hour, minute)}: ${e.message}")
            }
        }
    }

    fun isHourConfigured(context: Context, hour: Int, minute: Int): Boolean {
        val preferences = com.csorca.orcaaitu.data.preferences.UserPreferences.getInstance(context)
        val hoursList = (preferences.getScheduledHours() + preferences.loadSessions().filter { it.isScheduled }.flatMap { it.scheduledHours }).distinct()
        val timeFormatted = formatShiftTime(hour, minute)
        return hoursList.any { it.trim() == timeFormatted || it.trim() == "$hour:$minute" }
    }

    private fun enqueueShiftWork(
        workManager: WorkManager,
        hour: Int,
        minute: Int,
        dateKey: String,
        initialDelayMs: Long,
        isBackup: Boolean,
        policy: ExistingWorkPolicy,
        expedited: Boolean = false
    ) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val inputData = Data.Builder()
            .putInt(KEY_TARGET_HOUR, hour)
            .putInt(KEY_TARGET_MINUTE, minute)
            .putString(KEY_NOMINAL_SHIFT_TAG, formatShiftTag(hour, minute))
            .putString(KEY_NOMINAL_TIME, formatShiftTime(hour, minute))
            .putString(KEY_TARGET_DATE, dateKey)
            .putBoolean(KEY_IS_BACKUP_TRIGGER, isBackup)
            .build()

        val builder = OneTimeWorkRequestBuilder<SummaryWorker>()
            .setInputData(inputData)
            .setInitialDelay(initialDelayMs.coerceAtLeast(0L), TimeUnit.MILLISECONDS)
            .setConstraints(constraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                15,
                TimeUnit.MINUTES
            )
            .addTag(getTag(hour, minute))

        if (expedited && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        }

        val workName = if (isBackup) {
            getBackupWorkNameForDate(hour, minute, dateKey)
        } else {
            getWorkNameForDate(hour, minute, dateKey)
        }
        workManager.enqueueUniqueWork(workName, policy, builder.build())
    }

    fun enqueueImmediateShiftFromAlarm(
        context: Context,
        hour: Int,
        minute: Int,
        targetDate: String
    ) {
        val workManager = WorkManager.getInstance(context)
        enqueueShiftWork(
            workManager = workManager,
            hour = hour,
            minute = minute,
            dateKey = targetDate,
            initialDelayMs = 0L,
            isBackup = false,
            policy = ExistingWorkPolicy.KEEP,
            expedited = true
        )
        Log.i(TAG, "ShiftAlarmReceiver đã kích hoạt ngay [${formatShiftTag(hour, minute)}] ngày $targetDate")
    }

    /**
     * Schedules daily summary tasks dynamically based on user-configured hours (UserPreferences),
     * pairing Doze-resilient AlarmManager wakeups with date-keyed WorkManager backups.
     * Uses ExistingWorkPolicy.KEEP by default so cold process starts never kill active or retrying shifts.
     */
    fun scheduleDailySummaries(context: Context, forceReplace: Boolean = false) {
        val workManager = WorkManager.getInstance(context)
        val preferences = com.csorca.orcaaitu.data.preferences.UserPreferences.getInstance(context)
        val hoursList = (preferences.getScheduledHours() + preferences.loadSessions().filter { it.isScheduled }.flatMap { it.scheduledHours }).distinct().sorted()
        val needsLegacyCleanup = !preferences.hasMigratedSchedulerV3()
        val nowMillis = System.currentTimeMillis()
        val jitterMs = computeDeviceJitterMs(preferences.getOrCreateProxyClientId())
        val policy = if (forceReplace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP

        for (timeStr in hoursList) {
            val parts = timeStr.trim().split(":")
            if (parts.size == 2) {
                val hour = parts[0].toIntOrNull() ?: continue
                val minute = parts[1].toIntOrNull() ?: continue
                if (hour !in 0..23 || minute !in 0..59) continue

                if (needsLegacyCleanup) {
                    try {
                        workManager.cancelUniqueWork(getWorkName(hour, minute))
                    } catch (_: Exception) {}
                }

                val targetCal = calculateTargetCalendar(hour, minute, nowMillis)
                val dateKey = formatDateKey(targetCal)
                val triggerAtMillis = targetCal.timeInMillis + jitterMs
                val initialDelay = (triggerAtMillis - nowMillis).coerceAtLeast(0L)

                scheduleShiftAlarm(context, hour, minute, triggerAtMillis, dateKey)
                enqueueShiftWork(
                    workManager = workManager,
                    hour = hour,
                    minute = minute,
                    dateKey = dateKey,
                    initialDelayMs = initialDelay + BACKUP_DELAY_OFFSET_MS,
                    isBackup = true,
                    policy = policy
                )
                Log.i(TAG, "Đã đồng bộ lịch ca ${formatShiftTag(hour, minute)} ngày $dateKey (alarm=${initialDelay}ms, jitter=${jitterMs}ms, policy=$policy)")
            }
        }

        if (needsLegacyCleanup) {
            preferences.markSchedulerV3Migrated()
        }

        // Schedule 23:50 Data Lifecycle & Rollup job (+ deterministic per-device jitter)
        val initialDelay2350 = calculateInitialDelay(23, 50, nowMillis) + jitterMs
        val lifecycleConstraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val lifecycleRequest = PeriodicWorkRequestBuilder<DataLifecycleWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelay2350, TimeUnit.MILLISECONDS)
            .setConstraints(lifecycleConstraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                15,
                TimeUnit.MINUTES
            )
            .build()

        workManager.enqueueUniquePeriodicWork(
            WORK_LIFECYCLE_NAME,
            if (forceReplace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
            lifecycleRequest
        )
    }

    /**
     * Reschedules the next occurrence of a shift after completion of the current worker run.
     * Date-keyed unique names guarantee tomorrow's work never cancels today's running/retrying work.
     */
    fun scheduleNextOccurrence(
        context: Context,
        hour: Int,
        minute: Int,
        executedDateKey: String? = null
    ) {
        val timeFormatted = formatShiftTime(hour, minute)
        val workManager = WorkManager.getInstance(context)

        if (!isHourConfigured(context, hour, minute)) {
            Log.i(TAG, "Ca $timeFormatted không còn tồn tại trong cấu hình. Huỷ bỏ tái lập lịch.")
            workManager.cancelAllWorkByTag(getTag(hour, minute))
            cancelShiftAlarm(context, hour, minute)
            return
        }

        val nowMillis = System.currentTimeMillis()
        val preferences = com.csorca.orcaaitu.data.preferences.UserPreferences.getInstance(context)
        val jitterMs = computeDeviceJitterMs(preferences.getOrCreateProxyClientId())
        val targetCal = calculateNextOccurrenceCalendar(hour, minute, nowMillis, executedDateKey)
        val dateKey = formatDateKey(targetCal)
        val triggerAtMillis = targetCal.timeInMillis + jitterMs
        val nextDelay = (triggerAtMillis - nowMillis).coerceAtLeast(0L)

        scheduleShiftAlarm(context, hour, minute, triggerAtMillis, dateKey)
        enqueueShiftWork(
            workManager = workManager,
            hour = hour,
            minute = minute,
            dateKey = dateKey,
            initialDelayMs = nextDelay + BACKUP_DELAY_OFFSET_MS,
            isBackup = true,
            policy = ExistingWorkPolicy.KEEP
        )
        Log.i(TAG, "Đã lập lịch ca kế tiếp [${formatShiftTag(hour, minute)}] ngày $dateKey sau ${nextDelay}ms (jitter=${jitterMs}ms)")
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
            WorkManager.getInstance(context).cancelAllWorkByTag(getTag(hour, minute))
            cancelShiftAlarm(context, hour, minute)
            val todayKey = formatDateKey(Calendar.getInstance())
            preferences.clearHandledShiftSlotForDate(todayKey, formatShiftTime(hour, minute))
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

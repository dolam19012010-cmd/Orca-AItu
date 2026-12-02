package com.csorca.orcaaitu.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.worker.WorkScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Doze-resilient BroadcastReceiver triggered by AlarmManager for scheduled summary shifts.
 * Re-arms the next occurrence immediately and dispatches an expedited WorkManager run for today's shift.
 */
class ShiftAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        val appContext = context?.applicationContext ?: return
        if (intent?.action != ACTION_RUN_SHIFT) return

        val hour = intent.getIntExtra(WorkScheduler.KEY_TARGET_HOUR, -1)
        val minute = intent.getIntExtra(WorkScheduler.KEY_TARGET_MINUTE, -1)
        if (hour !in 0..23 || minute !in 0..59) return

        val nominalTime = WorkScheduler.formatShiftTime(hour, minute)
        val intentDate = intent.getStringExtra(WorkScheduler.KEY_TARGET_DATE)?.takeIf { it.isNotBlank() }
        val targetDate = intentDate ?: WorkScheduler.formatDateKey(Calendar.getInstance())

        val pendingResult = try {
            goAsync()
        } catch (_: Exception) {
            null
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (!WorkScheduler.isHourConfigured(appContext, hour, minute)) {
                    Log.i(TAG, "Ca $nominalTime không còn cấu hình, bỏ qua wakeup.")
                    return@launch
                }

                // Always re-arm tomorrow's alarm cleanly (+60s offset prevents re-firing today if woken ms early)
                val nextCal = WorkScheduler.calculateTargetCalendar(
                    targetHour = hour,
                    targetMinute = minute,
                    nowMillis = System.currentTimeMillis() + 60_000L
                )
                val nextDateKey = WorkScheduler.formatDateKey(nextCal)
                WorkScheduler.scheduleShiftAlarm(appContext, hour, minute, nextCal.timeInMillis, nextDateKey)

                val prefs = UserPreferences.getInstance(appContext)
                if (prefs.isShiftHandledForDate(targetDate, nominalTime)) {
                    Log.i(TAG, "Ca [$nominalTime - $targetDate] đã hoàn tất trước đó. Chỉ gia hạn báo thức ngày mai.")
                    return@launch
                }

                WorkScheduler.enqueueImmediateShiftFromAlarm(appContext, hour, minute, targetDate)
            } catch (e: Exception) {
                Log.e(TAG, "Lỗi trong ShiftAlarmReceiver: ${e.message}", e)
            } finally {
                try {
                    pendingResult?.finish()
                } catch (_: Exception) {}
            }
        }
    }

    companion object {
        private const val TAG = "ShiftAlarmReceiver"
        const val ACTION_RUN_SHIFT = "com.csorca.orcaaitu.ACTION_RUN_SHIFT"
    }
}

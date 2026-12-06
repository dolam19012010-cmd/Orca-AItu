package com.csorca.orcaaitu.service

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.csorca.orcaaitu.worker.WorkScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        context ?: return
        val action = intent?.action ?: return
        Log.i(TAG, "BootReceiver nhận tín hiệu: $action")

        val isForceReplaceAction = action in setOf(
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        )
        val isBootAction = action == Intent.ACTION_BOOT_COMPLETED || action == "android.intent.action.QUICKBOOT_POWERON"

        if (isBootAction || isForceReplaceAction) {
            val pendingResult = try {
                goAsync()
            } catch (e: Exception) {
                Log.w(TAG, "Không thể khởi tạo goAsync(): ${e.message}")
                null
            }

            try {
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        // Reschedule WorkManager tasks & exact shift alarms
                        WorkScheduler.scheduleDailySummaries(context, forceReplace = isForceReplaceAction)
                        Log.i(TAG, "Đã lập lịch WorkManager thành công sau tín hiệu $action (forceReplace=$isForceReplaceAction).")

                        NotificationMonitorService.requestRebindSafely(context)
                        FloatingBubbleService.restoreIfEnabled(context)

                        // Reschedule only ACTIVE alarms whose target time is in the future
                        val dao = com.csorca.orcaaitu.data.local.AppDatabase.getDatabase(context).smartAlarmDao()
                        val now = System.currentTimeMillis()
                        val activeAlarms = dao.getActiveAlarms().filter { it.targetTimeMillis > now }
                        for (alarm in activeAlarms) {
                            val cal = java.util.Calendar.getInstance().apply { timeInMillis = alarm.targetTimeMillis }
                            val mode = com.csorca.orcaaitu.domain.alarm.AlarmCascadeMode.fromCode(alarm.cascadeMode)
                            com.csorca.orcaaitu.domain.alarm.SystemAlarmHelper.scheduleSmartAlarms(context, alarm.taskTitle, cal, mode, alarm.intervalMinutes)
                        }
                        Log.i(TAG, "Đã khôi phục ${activeAlarms.size} báo thức ACTIVE sau tín hiệu $action.")
                    } catch (e: Exception) {
                        Log.e(TAG, "Lỗi khi phục hồi tiến trình sau tín hiệu $action: ${e.message}", e)
                    } finally {
                        try {
                            pendingResult?.finish()
                        } catch (e: Exception) {
                            Log.w(TAG, "Lỗi khi kết thúc pendingResult: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Lỗi khi dispatch coroutine trong BootReceiver: ${e.message}", e)
                try {
                    pendingResult?.finish()
                } catch (_: Exception) {}
            }
        }
    }

    companion object {
        private const val TAG = "BootReceiver"
    }
}

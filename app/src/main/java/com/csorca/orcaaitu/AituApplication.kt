package com.csorca.orcaaitu

import android.app.Application
import android.util.Log
import com.csorca.orcaaitu.data.local.AppDatabase
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.data.remote.ApiDebugLogManager
import com.csorca.orcaaitu.service.NotificationMonitorService
import com.csorca.orcaaitu.service.OemSurvivalHelper
import com.csorca.orcaaitu.worker.WorkScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

class AituApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "AituApplication initializing...")

        try {
            ApiDebugLogManager.init(this)
        } catch (_: Throwable) {}

        // Global crash guard to prevent silent termination
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            Log.e(TAG, "FATAL CRASH trên luồng ${thread.name}: ${throwable.message}", throwable)
            try {
                val crashText = "${ApiDebugLogManager.buildDeviceMetadataHeader()}\n\n" +
                    "${throwable.javaClass.name}: ${throwable.message}\n\n${throwable.stackTraceToString()}"
                File(filesDir, "last_crash.txt").writeText(crashText.take(16_384), Charsets.UTF_8)
            } catch (_: Throwable) {}
            try {
                val intent = android.content.Intent(this, com.csorca.orcaaitu.ui.CrashActivity::class.java).apply {
                    putExtra(com.csorca.orcaaitu.ui.CrashActivity.EXTRA_ERROR_TYPE, throwable.javaClass.name)
                    putExtra(com.csorca.orcaaitu.ui.CrashActivity.EXTRA_ERROR_MSG, throwable.message ?: "Không có chi tiết")
                    putExtra(com.csorca.orcaaitu.ui.CrashActivity.EXTRA_ERROR_STACK, throwable.stackTraceToString())
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
                startActivity(intent)
                android.os.Process.killProcess(android.os.Process.myPid())
                System.exit(10)
            } catch (e: Throwable) {
                defaultHandler?.uncaughtException(thread, throwable)
            }
        }

        // 1. Initialize Database & Secure Preferences singletons safely
        try {
            AppDatabase.getDatabase(this)
            UserPreferences.getInstance(this)
            com.csorca.orcaaitu.data.backup.BackupManager.checkAndRecoverFromSnapshot(this)
        } catch (e: Throwable) {
            Log.e(TAG, "Lỗi khi khởi tạo Database/Preferences: ${e.message}", e)
        }

        // 2. Schedule summaries lazily via Coroutine so onCreate never blocks or allocates unmanaged OS threads
        CoroutineScope(Dispatchers.Default).launch {
            try {
                delay(1500)
                WorkScheduler.scheduleDailySummaries(this@AituApplication)
                if (OemSurvivalHelper.isNotificationAccessGranted(this@AituApplication) &&
                    !NotificationMonitorService.isListenerBound
                ) {
                    NotificationMonitorService.requestRebindSafely(this@AituApplication)
                }
            } catch (e: Throwable) {
                Log.w(TAG, "Lỗi khi lập lịch WorkScheduler: ${e.message}")
            }
        }
    }

    companion object {
        private const val TAG = "AituApplication"
    }
}

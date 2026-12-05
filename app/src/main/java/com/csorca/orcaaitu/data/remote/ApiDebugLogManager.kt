package com.csorca.orcaaitu.data.remote

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Immutable
import com.csorca.orcaaitu.BuildConfig
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

@Immutable
data class ApiDebugLogEntry(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val provider: String,
    val model: String,
    val endpoint: String,
    val httpCode: Int? = null,
    val isSuccess: Boolean,
    val durationMs: Long = 0L,
    val promptPreview: String = "",
    val rawResponseSnippet: String = "",
    val errorMessage: String? = null
) {
    val formattedTime: String
        get() = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).format(LOG_ITEM_TIME_FORMATTER)

    companion object {
        private val LOG_ITEM_TIME_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("HH:mm:ss dd/MM", Locale.getDefault())
    }
}

object ApiDebugLogManager {
    const val MAX_LOG_TEXT_CHARS = 32_000
    private const val MAX_LOGS = 60
    private const val LOG_FILENAME = "api_debug_logs.json"
    private val EXPORT_TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
    private val GOOGLE_KEY_REGEX = Regex("""AIza[A-Za-z0-9_-]{20,}""")
    private val SK_KEY_REGEX = Regex("""sk-[A-Za-z0-9_-]{16,}""")
    private val GSK_KEY_REGEX = Regex("""gsk_[A-Za-z0-9_-]{16,}""")
    private val BEARER_TOKEN_REGEX = Regex("""(?i)\bBearer\s+[A-Za-z0-9._-]{16,}""")

    private val gson = Gson()
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    @Volatile
    private var logFile: File? = null
    private val logList = mutableListOf<ApiDebugLogEntry>()

    private val _logsFlow = MutableStateFlow<List<ApiDebugLogEntry>>(emptyList())
    val logsFlow: StateFlow<List<ApiDebugLogEntry>> = _logsFlow.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (logFile != null) return
        try {
            val file = File(context.applicationContext.filesDir, LOG_FILENAME)
            logFile = file
            if (file.exists() && file.length() > 0L) {
                val json = file.readText(Charsets.UTF_8)
                val type = object : TypeToken<List<ApiDebugLogEntry>>() {}.type
                val restored: List<ApiDebugLogEntry>? = gson.fromJson(json, type)
                if (!restored.isNullOrEmpty() && logList.isEmpty()) {
                    logList.addAll(restored.take(MAX_LOGS))
                    _logsFlow.value = logList.toList()
                }
            }
        } catch (_: Throwable) {}
    }

    private fun schedulePersistLocked() {
        val target = logFile ?: return
        val snapshot = logList.toList()
        persistScope.launch {
            try {
                val tmp = File(target.parentFile, "$LOG_FILENAME.tmp")
                tmp.writeText(gson.toJson(snapshot), Charsets.UTF_8)
                if (!tmp.renameTo(target)) {
                    target.writeText(tmp.readText(Charsets.UTF_8), Charsets.UTF_8)
                    tmp.delete()
                }
            } catch (_: Throwable) {}
        }
    }

    @Synchronized
    fun log(entry: ApiDebugLogEntry) {
        if (logList.size >= MAX_LOGS) {
            logList.removeAt(logList.size - 1)
        }
        logList.add(0, entry)
        _logsFlow.value = logList.toList()
        schedulePersistLocked()
    }

    @Synchronized
    fun clear() {
        logList.clear()
        _logsFlow.value = emptyList()
        schedulePersistLocked()
    }

    @Synchronized
    fun getLogs(): List<ApiDebugLogEntry> = logList.toList()

    fun redactSecrets(text: String): String {
        if (text.isEmpty()) return text
        return text
            .replace(GOOGLE_KEY_REGEX, "[REDACTED_KEY]")
            .replace(SK_KEY_REGEX, "[REDACTED_KEY]")
            .replace(GSK_KEY_REGEX, "[REDACTED_KEY]")
            .replace(BEARER_TOKEN_REGEX, "Bearer [REDACTED_KEY]")
    }

    fun buildDeviceMetadataHeader(): String {
        @Suppress("USELESS_ELVIS")
        val versionName = BuildConfig.VERSION_NAME ?: "unknown"
        val versionCode = BuildConfig.VERSION_CODE
        @Suppress("USELESS_ELVIS")
        val buildType = BuildConfig.BUILD_TYPE ?: "unknown"
        val manufacturer = try { Build.MANUFACTURER?.takeIf { it.isNotBlank() } ?: "unknown" } catch (_: Throwable) { "unknown" }
        val model = try { Build.MODEL?.takeIf { it.isNotBlank() } ?: "unknown" } catch (_: Throwable) { "unknown" }
        val osRelease = try { Build.VERSION.RELEASE?.takeIf { it.isNotBlank() } ?: "unknown" } catch (_: Throwable) { "unknown" }
        val sdkInt = try { Build.VERSION.SDK_INT } catch (_: Throwable) { 0 }
        return "App: AItu v$versionName (#$versionCode, $buildType) | Device: $manufacturer $model | Android: $osRelease (API $sdkInt)"
    }

    @Synchronized
    fun exportFormattedText(): String {
        val sb = StringBuilder()
        sb.append("=== AITU - NHẬT KÝ DEBUG API (DÀNH CHO NHÀ PHÁT TRIỂN) ===\n")
        sb.append("${buildDeviceMetadataHeader()}\n")
        sb.append("⚠️ Lưu ý: Nhật ký có thể chứa trích đoạn tin nhắn — vui lòng kiểm tra trước khi chia sẻ.\n")
        if (logList.isEmpty()) {
            sb.append("\nChưa có nhật ký gọi API nào được ghi nhận.")
            return sb.toString()
        }
        sb.append("Thời gian xuất: ${ZonedDateTime.now().format(EXPORT_TIME_FORMATTER)}\n")
        sb.append("Tổng số bản ghi: ${logList.size}\n\n")

        logList.forEachIndexed { index, log ->
            sb.append("--------------------------------------------------\n")
            sb.append("#${index + 1} [${log.formattedTime}] - ${if (log.isSuccess) "✓ THÀNH CÔNG" else "✗ THẤT BẠI"}\n")
            sb.append("Nhà cung cấp: ${log.provider} | Model: ${log.model}\n")
            sb.append("Mã phản hồi: ${log.httpCode?.let { "HTTP $it" } ?: "Lỗi kết nối / Không có HTTP Code"}\n")
            sb.append("Thời gian phản hồi: ${log.durationMs}ms\n")
            sb.append("Endpoint: ${redactSecrets(log.endpoint)}\n")
            if (log.promptPreview.isNotBlank()) {
                sb.append("Prompt:\n${redactSecrets(log.promptPreview.take(MAX_LOG_TEXT_CHARS))}\n")
            }
            if (!log.errorMessage.isNullOrBlank()) {
                sb.append("Chi tiết lỗi máy chủ:\n${redactSecrets(log.errorMessage)}\n")
            }
            if (log.rawResponseSnippet.isNotBlank()) {
                sb.append("Phản hồi thô:\n${redactSecrets(log.rawResponseSnippet.take(MAX_LOG_TEXT_CHARS))}\n")
            }
            sb.append("\n")
        }
        return sb.toString()
    }
}

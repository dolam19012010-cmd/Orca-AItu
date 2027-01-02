package com.csorca.orcaaitu.domain.screenagent

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import java.net.URI
import java.util.Locale

sealed interface UrlValidationResult {
    data class Valid(
        val normalizedUrl: String,
        val scheme: String,
        val useDialAction: Boolean
    ) : UrlValidationResult

    data class Invalid(val reason: String) : UrlValidationResult
}

object ScreenIntentHelper {
    private const val MAX_URL_LENGTH = 2048
    private const val ACTION_ALL_APPS_NOTIFICATION_SETTINGS = "android.settings.ALL_APPS_NOTIFICATION_SETTINGS"
    private const val ACTION_SETTINGS = "android.settings.SETTINGS"
    private val TEL_ALLOWED_REGEX = Regex("^[0-9+\\-()\\s]+$")
    private val SCHEME_REGEX = Regex("^([a-zA-Z][a-zA-Z0-9+\\-.]*):(.*)")
    private val ALLOWED_NON_HTTP_SCHEMES = setOf("geo", "mailto", "sms", "smsto")

    fun validateUrl(rawUrl: String): UrlValidationResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return UrlValidationResult.Invalid("Liên kết trống.")
        }
        if (trimmed.length > MAX_URL_LENGTH) {
            return UrlValidationResult.Invalid("Liên kết quá dài (tối đa $MAX_URL_LENGTH ký tự).")
        }
        if (trimmed.contains('\r') || trimmed.contains('\n')) {
            return UrlValidationResult.Invalid("Liên kết chứa ký tự xuống dòng không hợp lệ.")
        }

        val match = SCHEME_REGEX.matchEntire(trimmed)
            ?: return UrlValidationResult.Invalid("Liên kết thiếu scheme hợp lệ (ví dụ: https://, tel:, geo:).")

        val scheme = match.groupValues[1].lowercase(Locale.ROOT)
        val remainder = match.groupValues[2]

        return when {
            scheme == "http" || scheme == "https" -> {
                if (!remainder.startsWith("//")) {
                    return UrlValidationResult.Invalid("Liên kết $scheme phải bắt đầu bằng $scheme://.")
                }
                val parsed = try {
                    URI(trimmed)
                } catch (_: Exception) {
                    null
                }
                val host = parsed?.host?.trim().orEmpty()
                if (host.isEmpty()) {
                    UrlValidationResult.Invalid("Liên kết $scheme thiếu tên miền (host).")
                } else {
                    UrlValidationResult.Valid(trimmed, scheme, useDialAction = false)
                }
            }
            scheme == "tel" -> {
                val number = remainder.trim()
                if (number.isEmpty()) {
                    return UrlValidationResult.Invalid("Số điện thoại trống.")
                }
                // Block * and # to prevent silent USSD/MMI execution
                if (number.contains('*') || number.contains('#') || !TEL_ALLOWED_REGEX.matches(number)) {
                    return UrlValidationResult.Invalid("Số điện thoại chứa ký tự không được phép (chặn mã USSD/MMI).")
                }
                UrlValidationResult.Valid("tel:${number.replace(" ", "")}", scheme, useDialAction = true)
            }
            scheme in ALLOWED_NON_HTTP_SCHEMES -> {
                if (remainder.trim().isEmpty()) {
                    UrlValidationResult.Invalid("Liên kết $scheme thiếu nội dung sau dấu hai chấm.")
                } else {
                    UrlValidationResult.Valid(trimmed, scheme, useDialAction = false)
                }
            }
            else -> UrlValidationResult.Invalid("Scheme '$scheme' không được phép vì lý do bảo mật.")
        }
    }

    fun isSensitiveUrl(rawUrl: String): Boolean {
        val valid = validateUrl(rawUrl) as? UrlValidationResult.Valid ?: return false
        if (valid.scheme != "http" && valid.scheme != "https") return false
        val parsed = try {
            URI(valid.normalizedUrl)
        } catch (_: Exception) {
            return false
        }
        val host = parsed.host?.lowercase(Locale.ROOT)?.trim().orEmpty()
        if (host.isEmpty()) return false
        if (ScreenSafetyGate.isSensitivePackage(host)) return true
        val firstSegment = parsed.path
            ?.split('/')
            ?.firstOrNull { it.isNotBlank() }
            ?.lowercase(Locale.ROOT)
            .orEmpty()
        val probe = if (firstSegment.isNotEmpty()) "$host $firstSegment" else host
        return ScreenSafetyGate.isSensitiveAppNameOrPackage(probe)
    }

    fun resolveSettingsAction(rawSection: String): Pair<String, String>? {
        val norm = WakeWordMatcher.stripDiacritics(rawSection.trim())
            .replace(Regex("\\s+"), " ")
        return when (norm) {
            "wifi", "wi-fi", "wi fi" -> "android.settings.WIFI_SETTINGS" to "Wi-Fi"
            "bluetooth", "bt" -> "android.settings.BLUETOOTH_SETTINGS" to "Bluetooth"
            "sound", "volume", "am thanh", "loa" -> "android.settings.SOUND_SETTINGS" to "Âm thanh"
            "display", "brightness", "man hinh", "do sang" -> "android.settings.DISPLAY_SETTINGS" to "Màn hình"
            "battery", "pin" -> "android.settings.BATTERY_SAVER_SETTINGS" to "Pin"
            "network", "mobile_data", "mobile data", "data", "mang", "du lieu di dong" ->
                "android.settings.WIRELESS_SETTINGS" to "Mạng di động"
            "airplane", "airplane_mode", "may bay", "che do may bay" ->
                "android.settings.AIRPLANE_MODE_SETTINGS" to "Chế độ máy bay"
            "location", "gps", "vi tri" -> "android.settings.LOCATION_SOURCE_SETTINGS" to "Vị trí"
            "notifications", "notification", "thong bao" ->
                ACTION_ALL_APPS_NOTIFICATION_SETTINGS to "Thông báo"
            "apps", "applications", "ung dung" -> "android.settings.APPLICATION_SETTINGS" to "Ứng dụng"
            "storage", "bo nho", "luu tru", "dung luong" ->
                "android.settings.INTERNAL_STORAGE_SETTINGS" to "Bộ nhớ"
            "accessibility", "tro nang" -> "android.settings.ACCESSIBILITY_SETTINGS" to "Trợ năng"
            "date", "time", "date_time", "ngay gio", "thoi gian" ->
                "android.settings.DATE_SETTINGS" to "Ngày & giờ"
            "language", "locale", "ngon ngu" -> "android.settings.LOCALE_SETTINGS" to "Ngôn ngữ"
            "security", "bao mat" -> "android.settings.SECURITY_SETTINGS" to "Bảo mật"
            "main", "settings", "cai dat" -> ACTION_SETTINGS to "Cài đặt"
            else -> null
        }
    }

    fun launchValidatedUrl(context: Context, rawUrl: String): ActionOutcome {
        val valid = validateUrl(rawUrl)
        if (valid is UrlValidationResult.Invalid) {
            return ActionOutcome(false, valid.reason)
        }
        valid as UrlValidationResult.Valid
        val action = if (valid.useDialAction) Intent.ACTION_DIAL else Intent.ACTION_VIEW
        val intent = Intent(action, Uri.parse(valid.normalizedUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        // Call startActivity directly instead of resolveActivity so Android 11+ <queries> doesn't hide browsers/apps
        return try {
            context.startActivity(intent)
            ActionOutcome(true, "Đã mở liên kết (${valid.scheme}).")
        } catch (_: ActivityNotFoundException) {
            ActionOutcome(false, "Không có ứng dụng hỗ trợ mở liên kết ${valid.scheme}.")
        } catch (e: Exception) {
            ActionOutcome(false, "Không mở được liên kết: ${e.message}")
        }
    }

    fun launchSettingsSection(context: Context, rawSection: String): ActionOutcome {
        val resolved = resolveSettingsAction(rawSection)
            ?: return ActionOutcome(false, "Trang Cài đặt \"$rawSection\" không được hỗ trợ.")
        val (primaryAction, label) = resolved
        val effectiveAction = if (
            primaryAction == ACTION_ALL_APPS_NOTIFICATION_SETTINGS &&
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
        ) {
            ACTION_SETTINGS
        } else {
            primaryAction
        }

        val intent = Intent(effectiveAction).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(intent)
            ActionOutcome(true, "Đã mở Cài đặt $label.")
        } catch (_: ActivityNotFoundException) {
            if (effectiveAction != ACTION_SETTINGS) {
                try {
                    context.startActivity(Intent(ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    ActionOutcome(true, "Không mở trực tiếp được mục $label, đã mở trang Cài đặt chính.")
                } catch (e: Exception) {
                    ActionOutcome(false, "Không mở được Cài đặt: ${e.message}")
                }
            } else {
                ActionOutcome(false, "Không mở được trang Cài đặt.")
            }
        } catch (e: Exception) {
            ActionOutcome(false, "Không mở được Cài đặt $label: ${e.message}")
        }
    }
}

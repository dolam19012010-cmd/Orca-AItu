package com.csorca.orcaaitu.domain.screenagent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenIntentHelperTest {

    @Test
    fun validatesAllowedSchemesAndUsesDialForTel() {
        val https = ScreenIntentHelper.validateUrl("https://youtube.com/watch?v=abc")
        assertTrue(https is UrlValidationResult.Valid)
        assertFalse((https as UrlValidationResult.Valid).useDialAction)

        val http = ScreenIntentHelper.validateUrl("http://example.com")
        assertTrue(http is UrlValidationResult.Valid)

        val geo = ScreenIntentHelper.validateUrl("geo:0,0?q=coffee")
        assertTrue(geo is UrlValidationResult.Valid)

        val mailto = ScreenIntentHelper.validateUrl("mailto:test@example.com")
        assertTrue(mailto is UrlValidationResult.Valid)

        val sms = ScreenIntentHelper.validateUrl("sms:0901234567")
        assertTrue(sms is UrlValidationResult.Valid)

        val tel = ScreenIntentHelper.validateUrl("tel:+84 901 234 567")
        assertTrue(tel is UrlValidationResult.Valid)
        tel as UrlValidationResult.Valid
        assertTrue(tel.useDialAction)
        assertEquals("tel:+84901234567", tel.normalizedUrl)
    }

    @Test
    fun blocksDangerousSchemesUssdAndControlChars() {
        val blocked = listOf(
            "",
            "file:///etc/passwd",
            "content://com.android.contacts/contacts",
            "javascript:alert(1)",
            "data:text/html,<script>",
            "intent://scan/#Intent;scheme=zxing;end",
            "android-app://com.android.settings",
            "momo://transfer?amount=1000000",
            "zalopay://app",
            "tel:*101#",
            "tel:#31#0901234567",
            "https://example.com\r\nInjected: 1",
            "https://"
        )
        for (url in blocked) {
            assertTrue("Expected Invalid for '$url'", ScreenIntentHelper.validateUrl(url) is UrlValidationResult.Invalid)
        }
    }

    @Test
    fun detectsSensitiveBankingUrlsWithoutFalsePositives() {
        assertTrue(ScreenIntentHelper.isSensitiveUrl("https://www.vietcombank.com.vn/ibanking"))
        assertTrue(ScreenIntentHelper.isSensitiveUrl("https://momo.vn/chuyen-tien"))
        assertTrue(ScreenIntentHelper.isSensitiveUrl("https://online.techcombank.com.vn"))
        assertTrue(ScreenIntentHelper.isSensitiveUrl("https://zalopay.vn/pay"))
        assertFalse(ScreenIntentHelper.isSensitiveUrl("https://www.youtube.com/results?search_query=music"))
        assertFalse(ScreenIntentHelper.isSensitiveUrl("https://www.google.com"))
        assertFalse(ScreenIntentHelper.isSensitiveUrl("https://vnexpress.net/tin-tuc"))
        assertFalse(ScreenIntentHelper.isSensitiveUrl("tel:0901234567"))
    }

    @Test
    fun resolvesAllowlistedSettingsSectionsAndRejectsUnknown() {
        assertEquals("android.settings.WIFI_SETTINGS", ScreenIntentHelper.resolveSettingsAction("wifi")?.first)
        assertEquals("android.settings.WIFI_SETTINGS", ScreenIntentHelper.resolveSettingsAction("Wi-Fi")?.first)
        assertEquals("android.settings.BLUETOOTH_SETTINGS", ScreenIntentHelper.resolveSettingsAction("bluetooth")?.first)
        assertEquals("android.settings.SOUND_SETTINGS", ScreenIntentHelper.resolveSettingsAction("âm thanh")?.first)
        assertEquals("android.settings.DISPLAY_SETTINGS", ScreenIntentHelper.resolveSettingsAction("màn hình")?.first)
        assertEquals("android.settings.BATTERY_SAVER_SETTINGS", ScreenIntentHelper.resolveSettingsAction("pin")?.first)
        assertEquals("android.settings.ALL_APPS_NOTIFICATION_SETTINGS", ScreenIntentHelper.resolveSettingsAction("thông báo")?.first)
        assertEquals("android.settings.ACCESSIBILITY_SETTINGS", ScreenIntentHelper.resolveSettingsAction("trợ năng")?.first)
        assertEquals("android.settings.SETTINGS", ScreenIntentHelper.resolveSettingsAction("cài đặt")?.first)
        assertNotNull(ScreenIntentHelper.resolveSettingsAction("apps"))
        assertNull(ScreenIntentHelper.resolveSettingsAction("factory_reset"))
        assertNull(ScreenIntentHelper.resolveSettingsAction("com.android.settings.SECRET"))
    }
}

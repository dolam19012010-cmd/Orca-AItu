package com.csorca.orcaaitu.data.remote

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiDebugLogManagerTest {

    @Test
    fun redactSecrets_stripsCommonApiKeyFormats() {
        val sample = "gKey=AIzaSyAbCdEfGhIjKlMnOpQrStUvWxYz1234 oKey=sk-or-v1-1234567890abcdef1234 groq=gsk_1234567890abcdef1234 auth=Bearer eyJhbGciOiJIUzI1NiJ9abc"
        val redacted = ApiDebugLogManager.redactSecrets(sample)

        assertFalse(redacted.contains("AIzaSyAbCdEfGhIjKlMnOpQrStUvWxYz1234"))
        assertFalse(redacted.contains("sk-or-v1-1234567890abcdef1234"))
        assertFalse(redacted.contains("gsk_1234567890abcdef1234"))
        assertFalse(redacted.contains("eyJhbGciOiJIUzI1NiJ9abc"))
        assertTrue(redacted.contains("[REDACTED_KEY]"))
    }

    @Test
    fun exportFormattedText_includesDeviceHeaderPrivacyWarningAndRedactedLogs() {
        ApiDebugLogManager.clear()
        ApiDebugLogManager.log(
            ApiDebugLogEntry(
                provider = "Google Gemini",
                model = "gemini-3.8-flash",
                endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini:generateContent",
                httpCode = 403,
                isSuccess = false,
                durationMs = 123L,
                promptPreview = "Check key sk-secretkey12345678901234",
                errorMessage = "Invalid AIzaSyTestKey12345678901234567890"
            )
        )

        val exported = ApiDebugLogManager.exportFormattedText()
        assertTrue(exported.contains("App: AItu"))
        assertTrue(exported.contains("Lưu ý"))
        assertFalse(exported.contains("sk-secretkey12345678901234"))
        assertFalse(exported.contains("AIzaSyTestKey12345678901234567890"))
        assertTrue(exported.contains("[REDACTED_KEY]"))

        ApiDebugLogManager.clear()
    }
}

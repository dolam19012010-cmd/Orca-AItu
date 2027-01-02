package com.csorca.orcaaitu.domain.screenagent

import com.csorca.orcaaitu.data.remote.AiKeySourceMode
import com.csorca.orcaaitu.data.remote.ApiKeyConfig
import com.google.gson.JsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgenticToolClientParsingTest {

    @Test
    fun parsesFunctionCallThoughtSignatureAndFinishReason() {
        val lines = listOf(
            "data: {\"candidates\":[{\"content\":{\"parts\":[{\"thought\":true,\"text\":\"Checking UI\"}]}}]}",
            "data: {\"candidates\":[{\"content\":{\"parts\":[{\"functionCall\":{\"id\":\"call_1\",\"name\":\"click_node\",\"args\":{\"id\":12}},\"thoughtSignature\":\"TS_ABC\"}]}}]}",
            "data: {\"candidates\":[{\"finishReason\":\"STOP\"}]}",
            "data: [DONE]"
        )
        val parsed = OkHttpAgenticToolClient.parseSseLines(lines, "gemini-3.5-flash-lite")

        assertEquals("Checking UI", parsed.thought)
        assertEquals("STOP", parsed.finishReason)
        assertEquals(1, parsed.toolCalls.size)
        assertEquals("click_node", parsed.toolCalls[0].name)
        assertEquals(12L, parsed.toolCalls[0].args["id"])
        assertEquals("call_1", parsed.toolCalls[0].id)
        assertEquals(1, parsed.rawModelParts.size())
        assertEquals("TS_ABC", parsed.rawModelParts[0].asJsonObject.get("thoughtSignature").asString)
    }

    @Test
    fun byokRequestUsesHeaderAuthAndThinkingLevelLow() {
        val keyCfg = ApiKeyConfig.fromRawKey("AQ.Ab8SampleTestKey1234567890", "gemini-3.8-flash")
        val client = OkHttpAgenticToolClient(
            AgenticEndpointConfig(
                sourceMode = AiKeySourceMode.CUSTOM_KEYS,
                geminiKeyConfig = keyCfg
            )
        )
        val (req, model) = client.buildRequest(JsonArray(), "sys", AituToolRegistry.buildToolsJsonArray())

        assertEquals("gemini-3.5-flash-lite", model)
        assertFalse("API key must NOT be placed in URL query", req.url.toString().contains("key="))
        assertEquals("AQ.Ab8SampleTestKey1234567890", req.header("x-goog-api-key"))
        assertTrue(req.url.toString().contains("gemini-3.5-flash-lite:streamGenerateContent?alt=sse"))
        val payload = OkHttpAgenticToolClient.buildGeminiPayload(JsonArray(), "sys", JsonArray(), includeThinkingLevelLow = true)
        assertEquals("LOW", payload.getAsJsonObject("generationConfig").getAsJsonObject("thinkingConfig").get("thinkingLevel").asString)
    }

    @Test
    fun cloudProxyRequestUsesGemini35LowWithFallbackHeaders() {
        val client = OkHttpAgenticToolClient(
            AgenticEndpointConfig(
                sourceMode = AiKeySourceMode.MANAGED_CODE,
                proxyBaseUrl = "https://orca-api-proxy.do-lam-19-01-2010.workers.dev",
                proxyAccessCode = "ORCA2026",
                proxyClientId = "client-uuid-123456"
            )
        )
        val (req, model) = client.buildRequest(JsonArray(), "sys", AituToolRegistry.buildToolsJsonArray())

        assertEquals("gemini-3.5-flash-lite", model)
        assertEquals("ORCA2026", req.header("X-Access-Code"))
        assertEquals("gemini", req.header("X-Preferred-Provider"))
        assertEquals("false", req.header("X-Strict-Provider"))
        assertEquals("gemini-3.5-flash-lite", req.header("X-Model-Override"))
        assertEquals("direct", req.header("X-Round"))
        assertEquals("active", req.header("X-Session-Kind"))
        assertNull(req.header("x-goog-api-key"))
        val payload = OkHttpAgenticToolClient.buildGeminiPayload(JsonArray(), "sys", JsonArray(), includeThinkingLevelLow = true)
        assertEquals("LOW", payload.getAsJsonObject("generationConfig").getAsJsonObject("thinkingConfig").get("thinkingLevel").asString)
    }

    @Test
    fun survivesJsonNullFieldsAndMultiLineSse() {
        val lines = listOf(
            "data: {\"candidates\":[{\"content\":{\"parts\":[",
            "data: {\"functionCall\":{\"name\":\"press_back\",\"args\":null}}",
            "data: ]}}]}",
            "",
            "data: {\"candidates\":[{\"content\":null,\"finishReason\":\"STOP\"}]}",
            ""
        )
        val parsed = OkHttpAgenticToolClient.parseSseLines(lines, "gemini-3.5-flash-lite")
        assertEquals(1, parsed.toolCalls.size)
        assertEquals("press_back", parsed.toolCalls[0].name)
        assertEquals("STOP", parsed.finishReason)
    }

    @Test(expected = java.io.IOException::class)
    fun throwsOnHttp200SseErrorPayload() {
        val lines = listOf(
            "data: {\"error\":{\"code\":503,\"message\":\"Model overloaded\"}}",
            ""
        )
        OkHttpAgenticToolClient.parseSseLines(lines, "gemini-3.5-flash-lite")
    }

    @Test
    fun toolRegistryDeclaresStopSkydiveAndNewTools() {
        val toolsJson = AituToolRegistry.buildToolsJsonArray().toString()
        assertTrue(toolsJson.contains("\"name\":\"stop_skydive\""))
        assertTrue(toolsJson.contains("\"name\":\"done\""))
        assertTrue(toolsJson.contains("\"name\":\"tap_point\""))
        assertTrue(toolsJson.contains("\"name\":\"drag\""))
        assertTrue(toolsJson.contains("\"name\":\"long_press\""))
        assertTrue(toolsJson.contains("0..1000"))
        assertTrue(toolsJson.contains("\"name\":\"get_installed_apps\""))
        assertTrue(toolsJson.contains("UP, DOWN, LEFT, or RIGHT"))
    }
}

package com.csorca.orcaaitu.domain.screenagent

import com.csorca.orcaaitu.data.remote.AiKeySourceMode
import com.csorca.orcaaitu.data.remote.AiProviderType
import com.csorca.orcaaitu.data.remote.ApiKeyConfig
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class AgenticEndpointConfig(
    val sourceMode: AiKeySourceMode,
    val geminiKeyConfig: ApiKeyConfig? = null,
    val proxyBaseUrl: String = "",
    val proxyAccessCode: String = "",
    val proxyClientId: String = ""
)

/**
 * Unified native tool-calling client supporting both:
 *  - BYOK Google Gemini (`gemini-3.5-flash-lite`, `thinkingLevel: "LOW"`, `x-goog-api-key` header)
 *  - Cloud Proxy (`deepseek-v4.1-flash-1214` via `orca-api-proxy` with bidirectional tool translation)
 *
 * Preserves `rawModelParts` verbatim (including `thoughtSignature`) for Gemini multi-turn safety.
 */
class OkHttpAgenticToolClient(
    private val config: AgenticEndpointConfig,
    private val httpClient: OkHttpClient = defaultHttpClient
) : AgenticLlmGateway {

    override suspend fun generateTurn(
        contents: JsonArray,
        systemInstruction: String,
        tools: JsonArray
    ): AgentTurnResult = withContext(Dispatchers.IO) {
        val (request, modelLabel) = buildRequest(contents, systemInstruction, tools)
        val call = httpClient.newCall(request)

        try {
            executeSseCall(call, modelLabel)
        } catch (e: CancellationException) {
            call.cancel()
            throw e
        }
    }

    internal fun buildRequest(
        contents: JsonArray,
        systemInstruction: String,
        tools: JsonArray
    ): Pair<Request, String> {
        return when (config.sourceMode) {
            AiKeySourceMode.CUSTOM_KEYS -> {
                val keyCfg = config.geminiKeyConfig
                    ?: throw IllegalStateException("Chưa có API Key Gemini nào được bật trong Cài đặt.")
                if (keyCfg.provider != AiProviderType.GEMINI) {
                    throw IllegalStateException("Chế độ BYOK cho trợ lý màn hình hiện chỉ hỗ trợ API Key Gemini.")
                }
                val model = resolveScreenAgentGeminiModel(keyCfg.modelName)
                val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:streamGenerateContent?alt=sse"
                val payload = buildGeminiPayload(
                    contents = contents,
                    systemInstruction = systemInstruction,
                    tools = tools,
                    includeThinkingLevelLow = true
                )
                val req = Request.Builder()
                    .url(url)
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .addHeader("Content-Type", "application/json; charset=utf-8")
                    .addHeader("Accept", "text/event-stream")
                    .addHeader("Cache-Control", "no-cache")
                    .addHeader("x-goog-api-key", keyCfg.rawKey.trim())
                    .build()
                req to model
            }

            AiKeySourceMode.MANAGED_CODE -> {
                val code = config.proxyAccessCode.trim()
                val clientId = config.proxyClientId.trim()
                val base = config.proxyBaseUrl.trimEnd('/')
                if (base.isBlank() || code.isBlank() || clientId.isBlank()) {
                    throw IllegalStateException("Chưa cấu hình mã truy cập Cloud Key trong Cài đặt.")
                }
                val payload = buildGeminiPayload(
                    contents = contents,
                    systemInstruction = systemInstruction,
                    tools = tools,
                    includeThinkingLevelLow = false
                )
                val req = Request.Builder()
                    .url("$base/v1/chat?stream=true")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .addHeader("Content-Type", "application/json; charset=utf-8")
                    .addHeader("Accept", "text/event-stream")
                    .addHeader("Cache-Control", "no-cache")
                    .addHeader("X-Accel-Buffering", "no")
                    .addHeader("X-Access-Code", code)
                    .addHeader("X-Client-Id", clientId)
                    .addHeader("X-Turn-Id", UUID.randomUUID().toString())
                    .addHeader("X-Round", "direct")
                    .addHeader("X-Session-Kind", "active")
                    .addHeader("X-Preferred-Provider", "intern")
                    .addHeader("X-Strict-Provider", "true")
                    .addHeader("X-Model-Override", CLOUD_AGENT_MODEL)
                    .build()
                req to CLOUD_AGENT_MODEL
            }
        }
    }

    private suspend fun executeSseCall(call: Call, modelLabel: String): AgentTurnResult =
        suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation {
                try {
                    call.cancel()
                } catch (_: Throwable) {}
            }
            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        val errBody = try {
                            response.body?.string().orEmpty().take(400)
                        } catch (_: Exception) {
                            ""
                        }
                        if (cont.isActive) {
                            cont.resumeWithException(IOException(formatFriendlyHttpError(response.code, errBody)))
                        }
                        return@suspendCancellableCoroutine
                    }

                    val body = response.body
                    if (body == null) {
                        if (cont.isActive) {
                            cont.resumeWithException(IOException("Phản hồi rỗng từ $modelLabel"))
                        }
                        return@suspendCancellableCoroutine
                    }

                    val lines = ArrayList<String>()
                    val source = body.source()
                    while (cont.isActive && !call.isCanceled()) {
                        val line = source.readUtf8Line() ?: break
                        lines.add(line)
                    }

                    if (!cont.isActive) return@suspendCancellableCoroutine

                    val effectiveModel = response.header("X-Proxy-Model")?.takeIf { it.isNotBlank() } ?: modelLabel
                    val parsed = parseSseLines(lines, effectiveModel)
                    cont.resume(parsed)
                }
            } catch (e: CancellationException) {
                if (cont.isActive) cont.cancel(e)
            } catch (t: Throwable) {
                if (cont.isActive) {
                    cont.resumeWithException(t)
                }
            }
        }

    companion object {
        const val BYOK_DEFAULT_AGENT_MODEL = "gemini-3.5-flash-lite"
        const val CLOUD_AGENT_MODEL = "deepseek-v4.1-flash-1214"
        private const val MAX_OUTPUT_TOKENS = 4096
        private const val TEMPERATURE = 0.1
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        val defaultHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
                .callTimeout(30, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build()
        }

        internal fun formatFriendlyHttpError(code: Int, rawBody: String): String {
            return when (code) {
                401, 403 -> "Mã truy cập hoặc API Key không hợp lệ (HTTP $code). Kiểm tra lại trong Cài đặt."
                429 -> "Tạm thời chạm giới hạn lượt gọi AI (HTTP 429). Vui lòng thử lại sau ít giây."
                500, 502, 503, 504 -> "Máy chủ AI đang quá tải (HTTP $code). Vui lòng thử lại."
                else -> {
                    val snippet = rawBody.replace(Regex("\\s+"), " ").take(140)
                    if (snippet.isBlank()) "Lỗi kết nối AI (HTTP $code)." else "Lỗi AI (HTTP $code): $snippet"
                }
            }
        }

        internal fun resolveScreenAgentGeminiModel(configuredModel: String?): String {
            val clean = configuredModel?.trim().orEmpty()
            return when {
                clean.isBlank() -> BYOK_DEFAULT_AGENT_MODEL
                clean.contains("3.5-flash-lite", ignoreCase = true) -> "gemini-3.5-flash-lite"
                clean.contains("3.1-flash-lite", ignoreCase = true) -> "gemini-3.1-flash-lite"
                clean.contains("3-flash-preview", ignoreCase = true) -> "gemini-3-flash-preview"
                else -> BYOK_DEFAULT_AGENT_MODEL
            }
        }

        internal fun buildGeminiPayload(
            contents: JsonArray,
            systemInstruction: String,
            tools: JsonArray,
            includeThinkingLevelLow: Boolean
        ): JsonObject = JsonObject().apply {
            if (systemInstruction.isNotBlank()) {
                add("systemInstruction", JsonObject().apply {
                    add("parts", JsonArray().apply {
                        add(JsonObject().apply { addProperty("text", systemInstruction) })
                    })
                })
            }
            add("contents", contents)
            if (tools.size() > 0) {
                add("tools", tools)
                add("toolConfig", JsonObject().apply {
                    add("functionCallingConfig", JsonObject().apply {
                        addProperty("mode", "AUTO")
                    })
                })
            }
            add("generationConfig", JsonObject().apply {
                addProperty("temperature", TEMPERATURE)
                addProperty("maxOutputTokens", MAX_OUTPUT_TOKENS)
                if (includeThinkingLevelLow) {
                    add("thinkingConfig", JsonObject().apply {
                        addProperty("thinkingLevel", "LOW")
                    })
                }
            })
        }

        /**
         * Parses SSE lines (including multi-line `data:` events) OR single JSON body fallback
         * into an [AgentTurnResult], guarding against `JsonNull` and preserving `rawModelParts`
         * verbatim (including `thoughtSignature`).
         */
        internal fun parseSseLines(lines: List<String>, modelLabel: String): AgentTurnResult {
            val textBuf = StringBuilder()
            val thoughtBuf = StringBuilder()
            val toolCalls = ArrayList<AgentToolCall>()
            val rawModelParts = JsonArray()
            var finishReason: String? = null

            val eventDataChunks = mutableListOf<String>()
            val currentEvent = StringBuilder()

            fun flushEvent() {
                if (currentEvent.isNotEmpty()) {
                    val data = currentEvent.toString().trim()
                    currentEvent.setLength(0)
                    if (data.isNotEmpty() && data != "[DONE]") {
                        eventDataChunks.add(data)
                    }
                }
            }

            var sawSseDataPrefix = false
            for (rawLine in lines) {
                val trimmed = rawLine.trim()
                if (trimmed.isEmpty()) {
                    flushEvent()
                    continue
                }
                if (trimmed.startsWith("data:")) {
                    sawSseDataPrefix = true
                    val piece = trimmed.substring(5).trim()
                    if (piece == "[DONE]") {
                        flushEvent()
                    } else if (piece.isNotEmpty()) {
                        if (currentEvent.isNotEmpty()) currentEvent.append('\n')
                        currentEvent.append(piece)
                        // Flush immediately if this chunk is already a complete JSON object (handles streams without blank line separators)
                        val candidate = currentEvent.toString().trim()
                        if (candidate.startsWith("{") && candidate.endsWith("}")) {
                            val isValidCompleteJson = try {
                                JsonParser.parseString(candidate).isJsonObject
                            } catch (_: Exception) {
                                false
                            }
                            if (isValidCompleteJson) {
                                flushEvent()
                            }
                        }
                    }
                }
            }
            flushEvent()

            // Fallback: single non-SSE JSON body returned with HTTP 200
            if (!sawSseDataPrefix) {
                val whole = lines.joinToString("\n").trim()
                if (whole.startsWith("{")) {
                    eventDataChunks.add(whole)
                }
            }

            for (dataStr in eventDataChunks) {
                val root = try {
                    val el = JsonParser.parseString(dataStr)
                    if (el.isJsonObject) el.asJsonObject else null
                } catch (_: Exception) {
                    null
                } ?: continue

                // Surface upstream errors hidden inside HTTP 200 SSE streams
                val errElem = root.get("error")?.takeIf { !it.isJsonNull }
                if (errElem != null) {
                    val errMsg = if (errElem.isJsonObject) {
                        errElem.asJsonObject.get("message")?.takeIf { !it.isJsonNull }?.asString
                            ?: errElem.toString()
                    } else {
                        errElem.toString()
                    }
                    throw IOException("Lỗi từ máy chủ AI: ${errMsg.take(200)}")
                }

                val candidates = root.get("candidates")?.takeIf { it.isJsonArray }?.asJsonArray ?: continue
                if (candidates.size() == 0) continue
                val firstCand = candidates[0].takeIf { it.isJsonObject }?.asJsonObject ?: continue

                firstCand.get("finishReason")?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.let {
                    finishReason = it.asString.trim().uppercase()
                }

                val parts = firstCand.get("content")?.takeIf { it.isJsonObject }?.asJsonObject
                    ?.get("parts")?.takeIf { it.isJsonArray }?.asJsonArray ?: continue

                for (partElem in parts) {
                    if (!partElem.isJsonObject) continue
                    val partObj = partElem.asJsonObject
                    val fcObj = partObj.get("functionCall")?.takeIf { it.isJsonObject }?.asJsonObject
                    if (fcObj != null) {
                        val name = fcObj.get("name")?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asString?.trim().orEmpty()
                        val id = fcObj.get("id")?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asString
                        val argsObj = fcObj.get("args")?.takeIf { it.isJsonObject }?.asJsonObject
                        val argsMap = jsonObjectToMap(argsObj)
                        if (name.isNotEmpty()) {
                            toolCalls.add(AgentToolCall(name = name, args = argsMap, id = id))
                            rawModelParts.add(partObj.deepCopy())
                        }
                    } else if (partObj.get("thought")?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asBoolean == true) {
                        partObj.get("text")?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asString?.let {
                            thoughtBuf.append(it)
                        }
                        if (partObj.has("thoughtSignature") && !partObj.get("thoughtSignature").isJsonNull) {
                            rawModelParts.add(partObj.deepCopy())
                        }
                    } else {
                        val txt = partObj.get("text")?.takeIf { !it.isJsonNull && it.isJsonPrimitive }?.asString
                        if (!txt.isNullOrEmpty()) {
                            textBuf.append(txt)
                            rawModelParts.add(partObj.deepCopy())
                        }
                    }
                }
            }

            return AgentTurnResult(
                text = textBuf.toString().trim(),
                thought = thoughtBuf.toString(),
                toolCalls = toolCalls,
                rawModelParts = rawModelParts,
                finishReason = finishReason,
                modelLabel = modelLabel
            )
        }

        private fun jsonObjectToMap(obj: JsonObject?): Map<String, Any?> {
            if (obj == null) return emptyMap()
            val out = LinkedHashMap<String, Any?>()
            for ((k, v) in obj.entrySet()) {
                out[k] = jsonElementToAny(v)
            }
            return out
        }

        private fun jsonElementToAny(el: JsonElement?): Any? {
            if (el == null || el.isJsonNull) return null
            if (el.isJsonPrimitive) {
                val p = el.asJsonPrimitive
                return when {
                    p.isBoolean -> p.asBoolean
                    p.isNumber -> {
                        val d = p.asDouble
                        if (d == d.toLong().toDouble()) d.toLong() else d
                    }
                    else -> p.asString
                }
            }
            if (el.isJsonArray) {
                return el.asJsonArray.map { jsonElementToAny(it) }
            }
            if (el.isJsonObject) {
                return jsonObjectToMap(el.asJsonObject)
            }
            return null
        }
    }
}

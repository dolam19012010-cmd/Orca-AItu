package com.csorca.orcaaitu.data.remote

import androidx.compose.runtime.Immutable
import com.csorca.orcaaitu.BuildConfig
import com.csorca.orcaaitu.data.preferences.AssistantThinkingLevel
import com.csorca.orcaaitu.domain.filter.SummaryParser
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class AiKeySourceMode(val code: String) {
    CUSTOM_KEYS("custom"),
    MANAGED_CODE("managed_code");

    companion object {
        fun fromCode(raw: String?): AiKeySourceMode {
            return entries.firstOrNull { it.code == raw } ?: CUSTOM_KEYS
        }
    }
}

enum class ProxyErrorCode {
    ACCESS_CODE_REQUIRED,
    SERVICE_LOCKED,
    DAILY_QUOTA_EXCEEDED,
    INVALID_CLIENT,
    UPSTREAM_ERROR,
    UNKNOWN
}

@Immutable
data class ProxyQuotaSnapshot(
    val used: Int,
    val reserved: Int,
    val limit: Int,
    val remaining: Int,
    val resetAt: String,
    val allowed: Boolean,
    val serviceOpen: Boolean,
    val accessCodeRequired: Boolean,
    val accessCodeValid: Boolean,
    val lockMessage: String,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class ProxyExecutionConfig(
    val baseUrl: String = ManagedProxyClient.DEFAULT_PROXY_BASE_URL,
    val accessCode: String,
    val clientId: String,
    val onQuotaUpdated: ((ProxyQuotaSnapshot) -> Unit)? = null,
    val onGateRejected: ((serviceOpen: Boolean, accessCodeValid: Boolean, lockMessage: String) -> Unit)? = null
)

class ProxyRoundContext(
    val turnId: String = UUID.randomUUID().toString(),
    val roundOverride: String? = null,
    /** True for scheduled (fixed-hour) shift summaries; false for user-triggered active calls. */
    val isFixedSession: Boolean = false
) {
    @Volatile
    var round1CommittedOnProxy: Boolean = false

    fun round1RequestArgs(): Pair<String, String> = turnId to "1"

    fun resolveRound2Args(): Pair<String, String> {
        if (!roundOverride.isNullOrBlank()) {
            return turnId to roundOverride
        }
        return if (round1CommittedOnProxy) {
            turnId to "2"
        } else {
            // Avoid 409 duplicate_turn if Round 1 skipped or failed/refunded on proxy
            UUID.randomUUID().toString() to "direct"
        }
    }
}

@Immutable
data class AppVersionInfo(
    val latestVersionCode: Int,
    val latestVersionName: String,
    val minSupportedVersionCode: Int,
    val downloadUrl: String,
    val releaseNotes: String
)

class ProxyServiceException(
    val errorCode: ProxyErrorCode,
    val httpStatus: Int,
    val serverMessage: String,
    val quotaSnapshot: ProxyQuotaSnapshot? = null,
    val retryAfterSec: Int? = null
) : IOException(buildUserFriendlyMessage(errorCode, httpStatus, serverMessage, quotaSnapshot, retryAfterSec)) {

    companion object {
        fun buildUserFriendlyMessage(
            errorCode: ProxyErrorCode,
            httpStatus: Int,
            serverMessage: String,
            quotaSnapshot: ProxyQuotaSnapshot?,
            retryAfterSec: Int? = null
        ): String {
            return when (errorCode) {
                ProxyErrorCode.ACCESS_CODE_REQUIRED ->
                    serverMessage.ifBlank { "Mã truy cập Key sẵn không đúng hoặc đợt dùng thử đã đóng. Vui lòng kiểm tra lại trong Cài đặt." }
                ProxyErrorCode.SERVICE_LOCKED ->
                    serverMessage.ifBlank { "Hệ thống Key sẵn đang tạm đóng, vui lòng quay lại sau." }
                ProxyErrorCode.DAILY_QUOTA_EXCEEDED -> {
                    val resetLabel = quotaSnapshot?.resetAt?.ifBlank { null } ?: "00:00 (UTC+7)"
                    val limitLabel = quotaSnapshot?.limit ?: 7
                    "Đã dùng hết $limitLabel/$limitLabel lượt Key sẵn hôm nay (làm mới lúc $resetLabel). Bạn có thể tự nhập API Key riêng trong Cài đặt."
                }
                ProxyErrorCode.INVALID_CLIENT ->
                    serverMessage.ifBlank { "Mã định danh thiết bị không hợp lệ (HTTP $httpStatus)." }
                ProxyErrorCode.UPSTREAM_ERROR -> {
                    if (retryAfterSec != null && retryAfterSec > 0 && httpStatus == 429) {
                        "Mạng hiện tại gửi quá nhiều yêu cầu (HTTP $httpStatus). Vui lòng thử lại sau ${retryAfterSec}s."
                    } else {
                        "Máy chủ AI tạm thời quá tải hoặc gián đoạn (HTTP $httpStatus). Đã tự động hoàn lượt, vui lòng thử lại."
                    }
                }
                ProxyErrorCode.UNKNOWN ->
                    serverMessage.ifBlank { "Lỗi kết nối máy chủ Key sẵn (HTTP $httpStatus)." }
            }
        }
    }
}

class ManagedProxyClient(
    private val httpClient: OkHttpClient = defaultProxyHttpClient
) {

    private suspend fun <T> awaitCancellableCall(
        call: Call,
        onResponse: (Response) -> T
    ): T = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation {
                try {
                    call.cancel()
                } catch (_: Throwable) {}
            }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (cont.isActive && !call.isCanceled()) {
                        cont.resumeWithException(e)
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        response.use { res ->
                            val result = onResponse(res)
                            if (cont.isActive) {
                                cont.resume(result)
                            }
                        }
                    } catch (e: CancellationException) {
                        if (cont.isActive) {
                            cont.cancel(e)
                        }
                    } catch (t: Throwable) {
                        if (cont.isActive) {
                            cont.resumeWithException(t)
                        }
                    }
                }
            })
        }
    }

    suspend fun fetchQuota(config: ProxyExecutionConfig): Result<ProxyQuotaSnapshot> = withContext(Dispatchers.IO) {
        val base = config.baseUrl.trimEnd('/')
        val request = Request.Builder()
            .url("$base/v1/quota")
            .get()
            .addHeader("X-Access-Code", config.accessCode.trim())
            .addHeader("X-Client-Id", config.clientId.trim())
            .build()

        try {
            awaitCancellableCall(httpClient.newCall(request)) { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val retryAfter = response.header("Retry-After")?.toIntOrNull()
                    val err = parseErrorResponse(response.code, rawBody, extractQuotaFromHeaders(response.headers), retryAfter)
                    notifyGateRejectionIfApplicable(config, err)
                    return@awaitCancellableCall Result.failure(err)
                }
                val snapshot = parseQuotaJson(rawBody)
                    ?: return@awaitCancellableCall Result.failure(IOException("Phản hồi trạng thái mã không hợp lệ."))
                config.onQuotaUpdated?.invoke(snapshot)
                Result.success(snapshot)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun fetchLatestVersion(baseUrl: String = DEFAULT_PROXY_BASE_URL): Result<AppVersionInfo> = withContext(Dispatchers.IO) {
        val base = baseUrl.trimEnd('/')
        val request = Request.Builder()
            .url("$base/v1/version")
            .get()
            .build()
        val versionClient = httpClient.newBuilder()
            .callTimeout(10, TimeUnit.SECONDS)
            .build()
        try {
            awaitCancellableCall(versionClient.newCall(request)) { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@awaitCancellableCall Result.failure(IOException("HTTP ${response.code}"))
                }
                val parsed = parseVersionJson(rawBody)
                    ?: return@awaitCancellableCall Result.failure(IOException("Phản hồi phiên bản không hợp lệ."))
                Result.success(parsed)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun executeNonStream(
        config: ProxyExecutionConfig,
        prompt: String,
        systemInstruction: String = "",
        thinkingLevel: AssistantThinkingLevel? = null,
        turnId: String,
        round: String,
        fixedSession: Boolean = false
    ): Result<Pair<String, ApiKeyConfig>> = withContext(Dispatchers.IO) {
        val base = config.baseUrl.trimEnd('/')
        val jsonBody = buildGeminiPayload(prompt, systemInstruction, thinkingLevel)
        val request = Request.Builder()
            .url("$base/v1/chat?stream=false")
            .post(jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .addHeader("Content-Type", "application/json")
            .addHeader("X-Access-Code", config.accessCode.trim())
            .addHeader("X-Client-Id", config.clientId.trim())
            .addHeader("X-Turn-Id", turnId)
            .addHeader("X-Round", round)
            .addHeader("X-Session-Kind", sessionKindHeader(fixedSession))
            .build()

        val startMs = System.currentTimeMillis()
        val maskedEndpoint = "$base/v1/chat?round=$round"
        try {
            awaitCancellableCall(httpClient.newCall(request)) { response ->
                val rawBody = response.body?.string().orEmpty()
                val headerSnapshot = extractQuotaFromHeaders(response.headers)
                if (headerSnapshot != null) {
                    config.onQuotaUpdated?.invoke(headerSnapshot)
                }

                val dur = System.currentTimeMillis() - startMs
                if (!response.isSuccessful) {
                    val retryAfter = response.header("Retry-After")?.toIntOrNull()
                    val proxyErr = parseErrorResponse(response.code, rawBody, headerSnapshot, retryAfter)
                    notifyGateRejectionIfApplicable(config, proxyErr)
                    ApiDebugLogManager.log(
                        ApiDebugLogEntry(
                            provider = "Cloud Key (Code)",
                            model = response.header("X-Proxy-Model") ?: "proxy-auto",
                            endpoint = maskedEndpoint,
                            httpCode = response.code,
                            isSuccess = false,
                            durationMs = dur,
                            promptPreview = prompt.take(ApiDebugLogManager.MAX_LOG_TEXT_CHARS),
                            rawResponseSnippet = rawBody.take(ApiDebugLogManager.MAX_LOG_TEXT_CHARS),
                            errorMessage = proxyErr.message ?: "HTTP ${response.code}"
                        )
                    )
                    return@awaitCancellableCall Result.failure(proxyErr)
                }

                val extracted = extractTextFromGeminiJson(rawBody)
                if (extracted.isNullOrBlank()) {
                    return@awaitCancellableCall Result.failure(IOException("Máy chủ Key sẵn trả về phản hồi rỗng."))
                }

                val displayConfig = buildDisplayKeyConfig(
                    providerHeader = response.header("X-Proxy-Provider"),
                    modelHeader = response.header("X-Proxy-Model"),
                    jsonBody = rawBody
                )
                ApiDebugLogManager.log(
                    ApiDebugLogEntry(
                        provider = displayConfig.provider.displayName,
                        model = displayConfig.modelName,
                        endpoint = maskedEndpoint,
                        httpCode = response.code,
                        isSuccess = true,
                        durationMs = dur,
                        promptPreview = prompt.take(ApiDebugLogManager.MAX_LOG_TEXT_CHARS),
                        rawResponseSnippet = extracted.take(ApiDebugLogManager.MAX_LOG_TEXT_CHARS)
                    )
                )
                Result.success(Pair(SummaryParser.parse(extracted).rawCleanText, displayConfig))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    fun streamChat(
        config: ProxyExecutionConfig,
        prompt: String,
        systemInstruction: String = "",
        thinkingLevel: AssistantThinkingLevel = AssistantThinkingLevel.BALANCED,
        turnId: String,
        round: String,
        hardTimeoutMs: Long = 300_000L,
        fixedSession: Boolean = false
    ): Flow<StreamUiEvent> = channelFlow {
        val base = config.baseUrl.trimEnd('/')
        val jsonBody = buildGeminiPayload(prompt, systemInstruction, thinkingLevel)
        val request = Request.Builder()
            .url("$base/v1/chat?stream=true")
            .post(jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .addHeader("Content-Type", "application/json")
            .addHeader("Accept", "text/event-stream")
            .addHeader("Cache-Control", "no-cache")
            .addHeader("X-Accel-Buffering", "no")
            .addHeader("X-Access-Code", config.accessCode.trim())
            .addHeader("X-Client-Id", config.clientId.trim())
            .addHeader("X-Turn-Id", turnId)
            .addHeader("X-Round", round)
            .addHeader("X-Session-Kind", sessionKindHeader(fixedSession))
            .build()

        val startMs = System.currentTimeMillis()
        val maskedEndpoint = "$base/v1/chat?stream=true&round=$round"
        val call = httpClient.newCall(request)
        val cancelled = AtomicBoolean(false)
        val parentCancelled = AtomicBoolean(false)
        val timedOut = AtomicBoolean(false)
        val completionHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause != null) {
                parentCancelled.set(true)
                cancelled.set(true)
                try {
                    call.cancel()
                } catch (_: Throwable) {}
            }
        }

        try {
            withTimeout(hardTimeoutMs) {
                val timeoutHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
                    if (cause != null) {
                        if (cause is TimeoutCancellationException) {
                            timedOut.set(true)
                        }
                        cancelled.set(true)
                        try {
                            call.cancel()
                        } catch (_: Throwable) {}
                    }
                }
                try {
                    call.execute().use { response ->
                        val headerSnapshot = extractQuotaFromHeaders(response.headers)
                        if (headerSnapshot != null) {
                            config.onQuotaUpdated?.invoke(headerSnapshot)
                        }

                        if (!response.isSuccessful) {
                            val errBody = try { response.body?.string().orEmpty() } catch (_: Exception) { "" }
                            val retryAfter = response.header("Retry-After")?.toIntOrNull()
                            val proxyErr = parseErrorResponse(response.code, errBody, headerSnapshot, retryAfter)
                            notifyGateRejectionIfApplicable(config, proxyErr)
                            ApiDebugLogManager.log(
                                ApiDebugLogEntry(
                                    provider = "Cloud Key (Code)",
                                    model = response.header("X-Proxy-Model") ?: "proxy-auto",
                                    endpoint = maskedEndpoint,
                                    httpCode = response.code,
                                    isSuccess = false,
                                    durationMs = System.currentTimeMillis() - startMs,
                                    promptPreview = prompt.take(ApiDebugLogManager.MAX_LOG_TEXT_CHARS),
                                    rawResponseSnippet = errBody.take(ApiDebugLogManager.MAX_LOG_TEXT_CHARS),
                                    errorMessage = proxyErr.message ?: "HTTP ${response.code}"
                                )
                            )
                            send(StreamUiEvent.Error(proxyErr))
                            return@withTimeout
                        }

                        val displayConfig = buildDisplayKeyConfig(
                            providerHeader = response.header("X-Proxy-Provider"),
                            modelHeader = response.header("X-Proxy-Model"),
                            jsonBody = null
                        )
                        val body = response.body
                        if (body == null) {
                            send(StreamUiEvent.Error(IOException("Máy chủ Key sẵn trả về luồng rỗng.")))
                            return@withTimeout
                        }

                        val source = body.source()
                        val fullContentAcc = StringBuilder()
                        val fullThoughtAcc = StringBuilder()
                        var startedEmitted = false
                        var sawDone = false
                        var lastFinishReason: String? = null

                        while (!cancelled.get()) {
                            val line = source.readUtf8Line() ?: break
                            if (StreamingSseParser.isDone(line)) {
                                sawDone = true
                                break
                            }
                            StreamingSseParser.parseGeminiFinishReason(line)?.let { lastFinishReason = it }

                            val parsedPairs = StreamingSseParser.parseGeminiLine(line)
                            if (parsedPairs.isEmpty()) continue

                            if (!startedEmitted) {
                                send(StreamUiEvent.Started(displayConfig.provider, displayConfig.modelName))
                                startedEmitted = true
                            }

                            for ((text, isThought) in parsedPairs) {
                                if (isThought) {
                                    fullThoughtAcc.append(text)
                                    send(StreamUiEvent.ThoughtDelta(text))
                                } else {
                                    fullContentAcc.append(text)
                                    send(StreamUiEvent.ContentDelta(text))
                                }
                            }
                        }

                        if (timedOut.get()) {
                            send(StreamUiEvent.Error(TimeoutException("Cloud streaming timed out after ${hardTimeoutMs}ms")))
                            return@withTimeout
                        }
                        if (parentCancelled.get() || cancelled.get()) {
                            throw CancellationException("Cloud streaming cancelled")
                        }

                        val totalDuration = System.currentTimeMillis() - startMs
                        val finalContent = fullContentAcc.toString()
                        val finalThought = fullThoughtAcc.toString()
                        val streamMeta = "[finish=${lastFinishReason ?: "NONE"}, done=$sawDone, thoughtChars=${finalThought.length}]\n"
                        if (finalContent.isEmpty()) {
                            ApiDebugLogManager.log(
                                ApiDebugLogEntry(
                                    provider = displayConfig.provider.displayName,
                                    model = displayConfig.modelName,
                                    endpoint = maskedEndpoint,
                                    httpCode = 200,
                                    isSuccess = false,
                                    durationMs = totalDuration,
                                    promptPreview = prompt.take(ApiDebugLogManager.MAX_LOG_TEXT_CHARS),
                                    rawResponseSnippet = "$streamMeta(empty content)",
                                    errorMessage = "Luồng phản hồi từ Key sẵn bị ngắt trước khi nhận đủ nội dung."
                                )
                            )
                            send(StreamUiEvent.Error(IOException("Luồng phản hồi từ Key sẵn bị ngắt trước khi nhận đủ nội dung.")))
                            return@withTimeout
                        }

                        val isLengthCut = lastFinishReason.equals("MAX_TOKENS", ignoreCase = true) ||
                            lastFinishReason.equals("LENGTH", ignoreCase = true)
                        val isAbruptPartialCut = !sawDone && lastFinishReason == null && !SummaryParser.hasPart2Header(finalContent)
                        if (isLengthCut || isAbruptPartialCut) {
                            val errMsg = if (isLengthCut) {
                                "Phản hồi AI bị cắt ngang do chạm giới hạn độ dài ($lastFinishReason). Vui lòng thử lại."
                            } else {
                                "Luồng phản hồi bị ngắt giữa chừng trước khi hoàn tất bảng nhiệm vụ. Vui lòng thử lại."
                            }
                            ApiDebugLogManager.log(
                                ApiDebugLogEntry(
                                    provider = displayConfig.provider.displayName,
                                    model = displayConfig.modelName,
                                    endpoint = maskedEndpoint,
                                    httpCode = 200,
                                    isSuccess = false,
                                    durationMs = totalDuration,
                                    promptPreview = prompt.take(ApiDebugLogManager.MAX_LOG_TEXT_CHARS),
                                    rawResponseSnippet = (streamMeta + finalContent).take(ApiDebugLogManager.MAX_LOG_TEXT_CHARS),
                                    errorMessage = errMsg
                                )
                            )
                            send(StreamUiEvent.Error(IOException(errMsg)))
                            return@withTimeout
                        }

                        ApiDebugLogManager.log(
                            ApiDebugLogEntry(
                                provider = displayConfig.provider.displayName,
                                model = displayConfig.modelName,
                                endpoint = maskedEndpoint,
                                httpCode = 200,
                                isSuccess = true,
                                durationMs = totalDuration,
                                promptPreview = prompt.take(ApiDebugLogManager.MAX_LOG_TEXT_CHARS),
                                rawResponseSnippet = (streamMeta + finalContent).take(ApiDebugLogManager.MAX_LOG_TEXT_CHARS)
                            )
                        )

                        send(
                            StreamUiEvent.Complete(
                                fullContent = finalContent,
                                fullThought = finalThought,
                                usedKey = displayConfig,
                                durationMs = totalDuration
                            )
                        )
                    }
                } finally {
                    timeoutHandle?.dispose()
                }
            }
        } catch (e: TimeoutCancellationException) {
            cancelled.set(true)
            call.cancel()
            send(StreamUiEvent.Error(TimeoutException("Cloud streaming timed out after ${hardTimeoutMs}ms")))
        } catch (e: CancellationException) {
            cancelled.set(true)
            call.cancel()
            throw e
        } catch (t: Throwable) {
            when {
                timedOut.get() -> send(StreamUiEvent.Error(TimeoutException("Cloud streaming timed out after ${hardTimeoutMs}ms")))
                parentCancelled.get() -> throw CancellationException("Cloud streaming cancelled", t)
                !call.isCanceled() -> send(StreamUiEvent.Error(t))
            }
        } finally {
            completionHandle?.dispose()
        }
    }.flowOn(Dispatchers.IO)

    internal fun buildGeminiPayload(
        prompt: String,
        systemInstruction: String,
        thinkingLevel: AssistantThinkingLevel?
    ): String {
        val root = JsonObject()
        val contentsArray = JsonArray().apply {
            add(
                JsonObject().apply {
                    addProperty("role", "user")
                    add(
                        "parts",
                        JsonArray().apply {
                            add(JsonObject().apply { addProperty("text", prompt) })
                        }
                    )
                }
            )
        }
        root.add("contents", contentsArray)

        if (systemInstruction.isNotBlank()) {
            root.add(
                "systemInstruction",
                JsonObject().apply {
                    add(
                        "parts",
                        JsonArray().apply {
                            add(JsonObject().apply { addProperty("text", systemInstruction) })
                        }
                    )
                }
            )
        }

        if (thinkingLevel != null) {
            root.add(
                "generationConfig",
                JsonObject().apply {
                    add(
                        "thinkingConfig",
                        JsonObject().apply {
                            addProperty("thinkingBudget", thinkingLevel.geminiBudget)
                            addProperty("includeThoughts", thinkingLevel.geminiBudget > 0)
                        }
                    )
                }
            )
        }
        return root.toString()
    }

    internal fun extractTextFromGeminiJson(rawJson: String): String? {
        return try {
            val root = JsonParser.parseString(rawJson).asJsonObject
            val candidates = root.getAsJsonArray("candidates") ?: return null
            if (candidates.size() == 0) return null
            val contentObj = candidates.get(0).asJsonObject.getAsJsonObject("content") ?: return null
            val parts = contentObj.getAsJsonArray("parts") ?: return null
            val visible = StringBuilder()
            for (el in parts) {
                if (!el.isJsonObject) continue
                val obj = el.asJsonObject
                val isThought = obj.get("thought")?.let { !it.isJsonNull && it.asBoolean } == true
                if (!isThought) {
                    val txt = obj.get("text")?.let { if (!it.isJsonNull) it.asString else "" }.orEmpty()
                    visible.append(txt)
                }
            }
            visible.toString().ifBlank { null }
        } catch (_: Throwable) {
            null
        }
    }

    internal fun parseVersionJson(rawJson: String): AppVersionInfo? {
        return try {
            val obj = JsonParser.parseString(rawJson).asJsonObject
            fun optInt(key: String, def: Int): Int =
                obj.get(key)?.let { if (!it.isJsonNull) it.asInt else null } ?: def
            fun optStr(key: String, def: String): String =
                obj.get(key)?.let { if (!it.isJsonNull) it.asString else null } ?: def

            val latestCode = optInt("latestVersionCode", 0)
            val latestName = optStr("latestVersionName", "").trim()
            if (latestCode <= 0 && latestName.isBlank()) return null

            AppVersionInfo(
                latestVersionCode = latestCode,
                latestVersionName = latestName.ifBlank { latestCode.toString() },
                minSupportedVersionCode = optInt("minSupportedVersionCode", 1),
                downloadUrl = optStr("downloadUrl", "").trim(),
                releaseNotes = optStr("releaseNotes", "").trim()
            )
        } catch (_: Throwable) {
            null
        }
    }

    internal fun parseQuotaJson(rawJson: String): ProxyQuotaSnapshot? {
        return try {
            val obj = JsonParser.parseString(rawJson).asJsonObject
            fun optInt(key: String, def: Int): Int =
                obj.get(key)?.let { if (!it.isJsonNull) it.asInt else null } ?: def
            fun optBool(key: String, def: Boolean): Boolean =
                obj.get(key)?.let { if (!it.isJsonNull) it.asBoolean else null } ?: def
            fun optStr(key: String, def: String): String =
                obj.get(key)?.let { if (!it.isJsonNull) it.asString else null } ?: def

            ProxyQuotaSnapshot(
                used = optInt("used", 0),
                reserved = optInt("reserved", 0),
                limit = optInt("limit", 7),
                remaining = optInt("remaining", 0),
                resetAt = optStr("reset_at", "00:00 (UTC+7)"),
                allowed = optBool("allowed", false),
                serviceOpen = optBool("service_open", true),
                accessCodeRequired = optBool("access_code_required", true),
                accessCodeValid = optBool("access_code_valid", false),
                lockMessage = optStr("lock_message", "")
            )
        } catch (_: Throwable) {
            null
        }
    }

    internal fun extractQuotaFromHeaders(headers: okhttp3.Headers): ProxyQuotaSnapshot? {
        val limit = headers["X-Quota-Limit"]?.toIntOrNull() ?: return null
        val used = headers["X-Quota-Used"]?.toIntOrNull() ?: 0
        val remaining = headers["X-Quota-Remaining"]?.toIntOrNull() ?: (limit - used).coerceAtLeast(0)
        val resetAt = headers["X-Quota-Reset"] ?: "00:00 (UTC+7)"
        return ProxyQuotaSnapshot(
            used = used,
            reserved = 0,
            limit = limit,
            remaining = remaining,
            resetAt = resetAt,
            allowed = remaining > 0,
            serviceOpen = true,
            accessCodeRequired = true,
            accessCodeValid = true,
            lockMessage = ""
        )
    }

    internal fun parseErrorResponse(
        httpStatus: Int,
        rawBody: String,
        headerSnapshot: ProxyQuotaSnapshot?,
        retryAfterSec: Int? = null
    ): ProxyServiceException {
        var codeStr = ""
        var msg = ""
        try {
            val obj = JsonParser.parseString(rawBody).asJsonObject
            codeStr = obj.get("error")?.let { if (!it.isJsonNull) it.asString else "" }.orEmpty()
            msg = obj.get("message")?.let { if (!it.isJsonNull) it.asString else "" }.orEmpty()
        } catch (_: Throwable) {}

        val mapped = when {
            codeStr.equals("ACCESS_CODE_REQUIRED", ignoreCase = true) -> ProxyErrorCode.ACCESS_CODE_REQUIRED
            codeStr.equals("SERVICE_LOCKED", ignoreCase = true) -> ProxyErrorCode.SERVICE_LOCKED
            codeStr.equals("upstream_error", ignoreCase = true) ||
                codeStr.equals("rate_limited", ignoreCase = true) -> ProxyErrorCode.UPSTREAM_ERROR
            codeStr.equals("daily_quota_exceeded", ignoreCase = true) || httpStatus == 429 -> ProxyErrorCode.DAILY_QUOTA_EXCEEDED
            codeStr.equals("bad_request", ignoreCase = true) && msg.contains("X-Client-Id", ignoreCase = true) -> ProxyErrorCode.INVALID_CLIENT
            httpStatus >= 500 -> ProxyErrorCode.UPSTREAM_ERROR
            httpStatus == 403 -> ProxyErrorCode.ACCESS_CODE_REQUIRED
            else -> ProxyErrorCode.UNKNOWN
        }
        return ProxyServiceException(
            errorCode = mapped,
            httpStatus = httpStatus,
            serverMessage = msg,
            quotaSnapshot = headerSnapshot,
            retryAfterSec = retryAfterSec
        )
    }

    private fun notifyGateRejectionIfApplicable(
        config: ProxyExecutionConfig,
        err: ProxyServiceException
    ) {
        when (err.errorCode) {
            ProxyErrorCode.ACCESS_CODE_REQUIRED ->
                config.onGateRejected?.invoke(true, false, err.serverMessage)
            ProxyErrorCode.SERVICE_LOCKED ->
                config.onGateRejected?.invoke(false, false, err.serverMessage)
            else -> {}
        }
    }

    private fun buildDisplayKeyConfig(
        providerHeader: String?,
        modelHeader: String?,
        jsonBody: String?
    ): ApiKeyConfig {
        val provider = when (providerHeader?.trim()?.lowercase()) {
            "openrouter" -> AiProviderType.OPENROUTER
            "groq" -> AiProviderType.GROQ
            "gemini" -> AiProviderType.GEMINI
            "intern" -> AiProviderType.DEEPSEEK
            else -> AiProviderType.OPENROUTER
        }
        val modelFromBody = if (!jsonBody.isNullOrBlank()) {
            try {
                JsonParser.parseString(jsonBody).asJsonObject.get("modelVersion")?.asString
            } catch (_: Throwable) {
                null
            }
        } else null

        val modelName = modelHeader?.trim()?.takeIf { it.isNotEmpty() }
            ?: modelFromBody?.trim()?.takeIf { it.isNotEmpty() }
            ?: "cloud-proxy"

        return ApiKeyConfig(
            id = "cloud-proxy",
            rawKey = "managed-code-proxy",
            provider = provider,
            modelName = modelName,
            endpointUrl = DEFAULT_PROXY_BASE_URL,
            isEnabled = true
        )
    }

    companion object {
        internal fun sessionKindHeader(fixedSession: Boolean): String =
            if (fixedSession) "fixed" else "active"

        val DEFAULT_PROXY_BASE_URL: String
            get() = BuildConfig.PROXY_BASE_URL

        val defaultProxyHttpClient: OkHttpClient by lazy {
            UniversalAiClient.sharedHttpClient.newBuilder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(180, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build()
        }
    }
}

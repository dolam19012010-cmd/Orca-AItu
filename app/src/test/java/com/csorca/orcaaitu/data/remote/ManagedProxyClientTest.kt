package com.csorca.orcaaitu.data.remote

import com.csorca.orcaaitu.domain.assistant.PackagedContext
import com.csorca.orcaaitu.domain.assistant.Round1Router
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicReference

class ManagedProxyClientTest {

    @Test
    fun proxyRoundContext_reusesTurnWhenRound1Committed_elseUsesFreshDirectTurn() {
        val ctx1 = ProxyRoundContext(turnId = "turn-abc")
        assertEquals("turn-abc" to "1", ctx1.round1RequestArgs())
        ctx1.round1CommittedOnProxy = true
        assertEquals("turn-abc" to "2", ctx1.resolveRound2Args())

        val ctx2 = ProxyRoundContext(turnId = "turn-failed")
        ctx2.round1CommittedOnProxy = false
        val (round2TurnId, round2Header) = ctx2.resolveRound2Args()
        assertNotEquals("turn-failed", round2TurnId)
        assertEquals("direct", round2Header)
    }

    @Test
    fun executeNonStream_sendsCodeHeaders_skipsThoughtParts_andUpdatesQuota() = runBlocking {
        val capturedRequest = AtomicReference<Request?>(null)
        val latestQuota = AtomicReference<ProxyQuotaSnapshot?>(null)

        val responseJson = """
            {
              "candidates": [{
                "content": {
                  "role": "model",
                  "parts": [
                    {"text": "Internal thinking...", "thought": true},
                    {"text": "Final Visible Answer"}
                  ]
                }
              }],
              "modelVersion": "nvidia/nemotron-3.5-lightning:free"
            }
        """.trimIndent()

        val client = ManagedProxyClient(
            OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain ->
                    capturedRequest.set(chain.request())
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .addHeader("X-Proxy-Provider", "openrouter")
                        .addHeader("X-Proxy-Model", "nvidia/nemotron-3.5-lightning:free")
                        .addHeader("X-Quota-Used", "1")
                        .addHeader("X-Quota-Limit", "7")
                        .addHeader("X-Quota-Remaining", "6")
                        .addHeader("X-Quota-Reset", "00:00 (UTC+7)")
                        .body(responseJson.toResponseBody("application/json".toMediaType()))
                        .build()
                })
                .build()
        )

        val cfg = ProxyExecutionConfig(
            baseUrl = "https://example.workers.dev",
            accessCode = "ORCA2026",
            clientId = "client-uuid-123456",
            onQuotaUpdated = { latestQuota.set(it) }
        )

        val res = client.executeNonStream(
            config = cfg,
            prompt = "Hello",
            turnId = "t-1",
            round = "1"
        )

        assertTrue(res.isSuccess)
        val (text, usedKey) = res.getOrThrow()
        assertEquals("Final Visible Answer", text)
        assertEquals(AiProviderType.OPENROUTER, usedKey.provider)
        assertEquals("nvidia/nemotron-3.5-lightning:free", usedKey.modelName)

        val req = capturedRequest.get()
        assertNotNull(req)
        assertEquals("ORCA2026", req?.header("X-Access-Code"))
        assertEquals("client-uuid-123456", req?.header("X-Client-Id"))
        assertEquals("t-1", req?.header("X-Turn-Id"))
        assertEquals("1", req?.header("X-Round"))
        assertEquals("active", req?.header("X-Session-Kind"))

        val snap = latestQuota.get()
        assertNotNull(snap)
        assertEquals(6, snap?.remaining)
        assertEquals(7, snap?.limit)
    }

    @Test
    fun proxyRoundContext_isFixedSessionDefaultsToActive() {
        assertFalse(ProxyRoundContext().isFixedSession)
        assertTrue(ProxyRoundContext(isFixedSession = true).isFixedSession)
        assertEquals("fixed", ManagedProxyClient.sessionKindHeader(true))
        assertEquals("active", ManagedProxyClient.sessionKindHeader(false))
    }

    @Test
    fun executeNonStream_fixedSession_sendsFixedSessionKindHeader() = runBlocking {
        val capturedRequest = AtomicReference<Request?>(null)
        val responseJson = """{"candidates":[{"content":{"role":"model","parts":[{"text":"OK"}]}}]}"""
        val client = ManagedProxyClient(
            OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain ->
                    capturedRequest.set(chain.request())
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(responseJson.toResponseBody("application/json".toMediaType()))
                        .build()
                })
                .build()
        )
        val cfg = ProxyExecutionConfig(
            baseUrl = "https://example.workers.dev",
            accessCode = "ORCA2026",
            clientId = "client-uuid-123456"
        )

        val res = client.executeNonStream(
            config = cfg,
            prompt = "Hello",
            turnId = "t-fixed",
            round = "1",
            fixedSession = true
        )

        assertTrue(res.isSuccess)
        assertEquals("fixed", capturedRequest.get()?.header("X-Session-Kind"))
    }

    @Test
    fun streamChat_mapsAccessCodeRequired_andNotifiesGateRejection() = runBlocking {
        val gateRejected = AtomicReference<Triple<Boolean, Boolean, String>?>(null)

        val errBody = """{"error":"ACCESS_CODE_REQUIRED","message":"Mã sai rồi"}"""
        val client = ManagedProxyClient(
            OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(403)
                        .message("Forbidden")
                        .body(errBody.toResponseBody("application/json".toMediaType()))
                        .build()
                })
                .build()
        )

        val cfg = ProxyExecutionConfig(
            baseUrl = "https://example.workers.dev",
            accessCode = "BAD",
            clientId = "client-uuid-123456",
            onGateRejected = { open, valid, msg -> gateRejected.set(Triple(open, valid, msg)) }
        )

        val events = client.streamChat(
            config = cfg,
            prompt = "Hi",
            turnId = "t-2",
            round = "direct"
        ).toList()

        assertEquals(1, events.size)
        val errEvent = events[0] as StreamUiEvent.Error
        val ex = errEvent.throwable as ProxyServiceException
        assertEquals(ProxyErrorCode.ACCESS_CODE_REQUIRED, ex.errorCode)
        assertEquals(Triple(true, false, "Mã sai rồi"), gateRejected.get())
    }

    @Test
    fun streamChat_emitsThoughtAndContentDeltasFromSse() = runBlocking {
        val sse = """
            data: {"candidates":[{"content":{"parts":[{"text":"Suy nghĩ","thought":true}]}}],"modelVersion":"nvidia/nemotron-3-ultra-550b-a55b:free"}

            data: {"candidates":[{"content":{"parts":[{"text":"Chào bạn"}]}}],"modelVersion":"nvidia/nemotron-3-ultra-550b-a55b:free"}

            data: [DONE]
        """.trimIndent()

        val client = ManagedProxyClient(
            OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .addHeader("X-Proxy-Provider", "openrouter")
                        .addHeader("X-Proxy-Model", "nvidia/nemotron-3-ultra-550b-a55b:free")
                        .body(sse.toResponseBody("text/event-stream".toMediaType()))
                        .build()
                })
                .build()
        )

        val cfg = ProxyExecutionConfig(
            baseUrl = "https://example.workers.dev",
            accessCode = "ORCA2026",
            clientId = "client-uuid-123456"
        )

        val events = client.streamChat(
            config = cfg,
            prompt = "Test",
            turnId = "t-3",
            round = "2"
        ).toList()

        assertTrue(events.any { it is StreamUiEvent.Started })
        assertEquals("Suy nghĩ", events.filterIsInstance<StreamUiEvent.ThoughtDelta>().joinToString("") { it.text })
        assertEquals("Chào bạn", events.filterIsInstance<StreamUiEvent.ContentDelta>().joinToString("") { it.text })
        val complete = events.filterIsInstance<StreamUiEvent.Complete>().single()
        assertEquals("Chào bạn", complete.fullContent)
        assertEquals("Suy nghĩ", complete.fullThought)
    }

    @Test
    fun round1Router_routeWithProxy_marksCommittedOnSuccess_andThrowsTerminalGateErrors() = runBlocking {
        val okProxyClient = ManagedProxyClient(
            OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain ->
                    val okJson = """{"candidates":[{"content":{"parts":[{"text":"{\"neededNoteIds\":[],\"senderFilter\":[],\"deleteSpamTicketIds\":[],\"reasoning\":\"ok\"}"}]}}]}"""
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(okJson.toResponseBody("application/json".toMediaType()))
                        .build()
                })
                .build()
        )

        val packaged = PackagedContext(
            userPrompt = "Tóm tắt",
            catalogItems = emptyList(),
            catalogPromptSnippet = "",
            notificationSummarySnippet = "Có 1 tin nhắn gần đây từ A",
            fullOverviewPrompt = "Tổng quan: tin nhắn từ A",
            ticketMap = emptyMap()
        )
        val okCtx = ProxyRoundContext(turnId = "r1-ok")
        val okRouter = Round1Router(proxyClient = okProxyClient)
        okRouter.routeWithProxy(
            userPrompt = "Tóm tắt",
            packagedContext = packaged,
            keyPool = emptyList(),
            proxyConfig = ProxyExecutionConfig(baseUrl = "https://example.workers.dev", accessCode = "ORCA2026", clientId = "client-1234567890"),
            proxyRoundContext = okCtx
        )
        assertTrue(okCtx.round1CommittedOnProxy)

        // Terminal 503 SERVICE_LOCKED propagates rather than falling back silently
        val lockedClient = ManagedProxyClient(
            OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(503)
                        .message("Service Unavailable")
                        .body("""{"error":"SERVICE_LOCKED","message":"Đang bảo trì"}""".toResponseBody("application/json".toMediaType()))
                        .build()
                })
                .build()
        )
        val lockCtx = ProxyRoundContext(turnId = "r1-lock")
        val lockRouter = Round1Router(proxyClient = lockedClient)
        var thrown: ProxyServiceException? = null
        try {
            lockRouter.routeWithProxy(
                userPrompt = "Tóm tắt",
                packagedContext = packaged,
                keyPool = emptyList(),
                proxyConfig = ProxyExecutionConfig(baseUrl = "https://example.workers.dev", accessCode = "ORCA2026", clientId = "client-1234567890"),
                proxyRoundContext = lockCtx
            )
        } catch (e: ProxyServiceException) {
            thrown = e
        }
        assertNotNull(thrown)
        assertEquals(ProxyErrorCode.SERVICE_LOCKED, thrown?.errorCode)
        assertFalse(lockCtx.round1CommittedOnProxy)
    }

    @Test
    fun parseErrorResponse_distinguishesUpstream429FromDailyQuotaExceeded() {
        val client = ManagedProxyClient()
        val upstream429 = client.parseErrorResponse(
            httpStatus = 429,
            rawBody = """{"error":"upstream_error","status":429,"message":"Rate limited"}""",
            headerSnapshot = null
        )
        assertEquals(ProxyErrorCode.UPSTREAM_ERROR, upstream429.errorCode)

        val quota429 = client.parseErrorResponse(
            httpStatus = 429,
            rawBody = """{"error":"daily_quota_exceeded","message":"Daily quota reached."}""",
            headerSnapshot = null
        )
        assertEquals(ProxyErrorCode.DAILY_QUOTA_EXCEEDED, quota429.errorCode)
    }

    @Test
    fun aiKeySourceMode_fromCode_defaultsSafelyToCustomKeys() {
        assertEquals(AiKeySourceMode.CUSTOM_KEYS, AiKeySourceMode.fromCode(null))
        assertEquals(AiKeySourceMode.CUSTOM_KEYS, AiKeySourceMode.fromCode("unknown"))
        assertEquals(AiKeySourceMode.MANAGED_CODE, AiKeySourceMode.fromCode("managed_code"))
    }

    @Test
    fun proxyRoundContext_roundOverrideDailyMemory_preservesTurnIdWithoutTouchingDefaultFlow() {
        val dailyCtx = ProxyRoundContext(turnId = "mem-turn-1", roundOverride = "daily_memory")
        assertEquals("mem-turn-1" to "daily_memory", dailyCtx.resolveRound2Args())

        val normalCtx = ProxyRoundContext(turnId = "norm-turn-1")
        val normalDirect = normalCtx.resolveRound2Args()
        assertEquals("direct", normalDirect.second)
        assertFalse("Direct fallback must allocate a fresh turnId", normalDirect.first == "norm-turn-1")

        normalCtx.round1CommittedOnProxy = true
        assertEquals("norm-turn-1" to "2", normalCtx.resolveRound2Args())
    }

    @Test
    fun fetchLatestVersion_parsesServerMetadata() = runBlocking {
        val versionJson = """
            {
              "latestVersionCode": 3,
              "latestVersionName": "2.5.1-beta.2",
              "minSupportedVersionCode": 2,
              "downloadUrl": "https://example.com/aitu.apk",
              "releaseNotes": "Sửa lỗi ổn định"
            }
        """.trimIndent()
        val client = ManagedProxyClient(
            OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain ->
                    assertTrue(chain.request().url.encodedPath.endsWith("/v1/version"))
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(versionJson.toResponseBody("application/json".toMediaType()))
                        .build()
                })
                .build()
        )
        val res = client.fetchLatestVersion("https://example.workers.dev")
        assertTrue(res.isSuccess)
        val info = res.getOrThrow()
        assertEquals(3, info.latestVersionCode)
        assertEquals("2.5.1-beta.2", info.latestVersionName)
        assertEquals(2, info.minSupportedVersionCode)
        assertEquals("https://example.com/aitu.apk", info.downloadUrl)
        assertEquals("Sửa lỗi ổn định", info.releaseNotes)
    }

    @Test
    fun parseErrorResponse_rateLimitedIncludesRetryAfter_andInternMapsToDeepSeek() = runBlocking {
        val client = ManagedProxyClient()
        val rateLimited = client.parseErrorResponse(
            httpStatus = 429,
            rawBody = """{"error":"rate_limited","message":"Too many requests"}""",
            headerSnapshot = null,
            retryAfterSec = 42
        )
        assertEquals(ProxyErrorCode.UPSTREAM_ERROR, rateLimited.errorCode)
        assertEquals(42, rateLimited.retryAfterSec)
        assertTrue(rateLimited.message.orEmpty().contains("42s"))

        val responseJson = """
            {
              "candidates": [{
                "content": { "role": "model", "parts": [{ "text": "Xong rồi" }] }
              }]
            }
        """.trimIndent()
        val internClient = ManagedProxyClient(
            OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .addHeader("X-Proxy-Provider", "intern")
                        .addHeader("X-Proxy-Model", "deepseek-v4.1-flash-1017")
                        .body(responseJson.toResponseBody("application/json".toMediaType()))
                        .build()
                })
                .build()
        )
        val res = internClient.executeNonStream(
            config = ProxyExecutionConfig("https://example.workers.dev", "ORCA2026", "client-1234567890"),
            prompt = "Test",
            turnId = "t-intern",
            round = "2"
        )
        assertTrue(res.isSuccess)
        assertEquals(AiProviderType.DEEPSEEK, res.getOrThrow().second.provider)
    }

    @Test
    fun streamChat_rethrowsCollectorErrorWithoutFlowTransparencyViolation() = runBlocking {
        val truncatedSse = """
            data: {"candidates":[{"content":{"parts":[{"text":"Suy nghĩ","thought":true}]}}]}

            data: [DONE]
        """.trimIndent()

        val client = ManagedProxyClient(
            OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .addHeader("X-Proxy-Provider", "openrouter")
                        .addHeader("X-Proxy-Model", "test-model")
                        .body(truncatedSse.toResponseBody("text/event-stream".toMediaType()))
                        .build()
                })
                .build()
        )

        var caught: Throwable? = null
        try {
            client.streamChat(
                config = ProxyExecutionConfig("https://example.workers.dev", "ORCA2026", "client-uuid-123456"),
                prompt = "Test",
                turnId = "t-empty-content",
                round = "2"
            ).collect { event ->
                if (event is StreamUiEvent.Error) {
                    throw event.throwable
                }
            }
        } catch (t: Throwable) {
            caught = t
        }

        assertTrue(caught is java.io.IOException)
        assertFalse(caught?.message.orEmpty().contains("Flow exception transparency"))
        assertTrue(caught?.message.orEmpty().contains("bị ngắt trước khi nhận đủ nội dung"))
    }

    @Test
    fun streamChat_rejectsMaxTokensAndAbruptPartialCutWithoutPart2_butAcceptsCleanStop() = runBlocking {
        fun clientWithSse(sseBody: String) = ManagedProxyClient(
            OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .addHeader("X-Proxy-Provider", "intern")
                        .addHeader("X-Proxy-Model", "deepseek-v4.1-flash-1017")
                        .body(sseBody.toResponseBody("text/event-stream".toMediaType()))
                        .build()
                })
                .build()
        )
        val cfg = ProxyExecutionConfig("https://example.workers.dev", "ORCA2026", "client-uuid-123456")

        // 1. MAX_TOKENS must fail so truncated reports aren't persisted
        val maxTokensSse = """
            data: {"candidates":[{"content":{"parts":[{"text":"=== PHẦN 1 ===\nChào bạn"}]},"finishReason":"MAX_TOKENS"}]}
            data: [DONE]
        """.trimIndent()
        val maxEvents = clientWithSse(maxTokensSse).streamChat(cfg, "Test", turnId = "t-max", round = "2").toList()
        val maxErr = maxEvents.filterIsInstance<StreamUiEvent.Error>().singleOrNull()
        assertNotNull(maxErr)
        assertTrue(maxErr!!.throwable.message.orEmpty().contains("MAX_TOKENS"))
        assertTrue(maxEvents.none { it is StreamUiEvent.Complete })

        // 2. Abrupt EOF without finishReason, without [DONE], and missing Part 2 must fail
        val partialCutSse = """
            data: {"candidates":[{"content":{"parts":[{"text":"=== PHẦN 1 ===\n1. Đã rõ."}]}}]}
        """.trimIndent()
        val partialEvents = clientWithSse(partialCutSse).streamChat(cfg, "Test", turnId = "t-cut", round = "2").toList()
        assertTrue(partialEvents.any { it is StreamUiEvent.Error })
        assertTrue(partialEvents.none { it is StreamUiEvent.Complete })

        // 3. Clean finishReason=STOP completes even if [DONE] marker is omitted
        val cleanStopSse = """
            data: {"candidates":[{"content":{"parts":[{"text":"=== PHẦN 1 ===\nỔn."}]},"finishReason":"STOP"}]}
        """.trimIndent()
        val cleanEvents = clientWithSse(cleanStopSse).streamChat(cfg, "Test", turnId = "t-stop", round = "2").toList()
        assertEquals("=== PHẦN 1 ===\nỔn.", cleanEvents.filterIsInstance<StreamUiEvent.Complete>().single().fullContent)
    }
}

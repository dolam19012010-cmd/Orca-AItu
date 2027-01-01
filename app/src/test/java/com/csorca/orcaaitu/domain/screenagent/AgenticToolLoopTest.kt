package com.csorca.orcaaitu.domain.screenagent

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgenticToolLoopTest {

    private class FakeScreenController(
        var snapshot: ScreenSnapshot?,
        var resolver: (String) -> ResolvedAppTarget? = { null }
    ) : ScreenController {
        val actions = mutableListOf<String>()
        override fun isConnected(): Boolean = snapshot != null
        override fun captureSnapshot(): ScreenSnapshot? = snapshot
        override suspend fun clickNode(id: Int, allowSensitive: Boolean): ActionOutcome {
            actions.add("click:$id:allow=$allowSensitive")
            return ActionOutcome(true, "Clicked $id")
        }
        override suspend fun typeText(id: Int, text: String, submit: Boolean, allowSensitive: Boolean): ActionOutcome {
            actions.add("type:$id:$text:$submit:allow=$allowSensitive")
            return ActionOutcome(true, "Typed")
        }
        override suspend fun scroll(direction: String, allowSensitive: Boolean): ActionOutcome {
            actions.add("scroll:$direction:allow=$allowSensitive")
            return ActionOutcome(true, "Scrolled")
        }
        override fun pressBack(): ActionOutcome {
            actions.add("back")
            return ActionOutcome(true, "Back")
        }
        override fun pressHome(): ActionOutcome {
            actions.add("home")
            return ActionOutcome(true, "Home")
        }
        override fun resolveAppTarget(appName: String): ResolvedAppTarget? = resolver(appName)
        override fun openApp(appName: String): ActionOutcome {
            actions.add("open:$appName")
            return ActionOutcome(true, "Opened $appName")
        }
    }

    @Test
    fun multiStepLoopPreservesThoughtSignatureVerbatim() = runBlocking {
        val capturedContents = mutableListOf<String>()
        var turnIdx = 0
        val fakeRawParts = JsonArray().apply {
            add(JsonObject().apply {
                add("functionCall", JsonObject().apply {
                    addProperty("name", "click_node")
                    addProperty("id", "c1")
                    add("args", JsonObject().apply { addProperty("id", 4) })
                })
                addProperty("thoughtSignature", "SIG_EXACT_12345")
            })
        }

        val gateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                capturedContents.add(contents.toString())
                turnIdx++
                return if (turnIdx == 1) {
                    AgentTurnResult(
                        text = "",
                        toolCalls = listOf(AgentToolCall("click_node", mapOf("id" to 4), "c1")),
                        rawModelParts = fakeRawParts,
                        modelLabel = "gemini-3.5-flash-lite"
                    )
                } else {
                    AgentTurnResult(
                        text = "",
                        toolCalls = listOf(AgentToolCall("done", mapOf("message" to "Xong rồi nha"))),
                        modelLabel = "gemini-3.5-flash-lite"
                    )
                }
            }
        }

        val controller = FakeScreenController(
            ScreenSnapshot(
                packageName = "com.android.settings",
                nodes = listOf(ScreenUiNode(4, "ViewGroup", text = "Ứng dụng", bounds = ScreenBounds(0, 0, 100, 50), isClickable = true))
            )
        )
        val loop = AgenticToolLoop(gateway, controller, uiSettleDelayMs = 0L)
        val result = loop.run("Mở mục Ứng dụng") {}

        assertTrue(result is AgentStepUpdate.Completed)
        assertEquals("Xong rồi nha", (result as AgentStepUpdate.Completed).message)
        assertEquals(listOf("click:4:allow=false"), controller.actions)
        assertTrue("Second turn MUST echo thoughtSignature verbatim", capturedContents[1].contains("SIG_EXACT_12345"))
    }

    @Test
    fun safetyGateDeniesAndStopsWithoutExecutingTool() = runBlocking {
        val gateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                return AgentTurnResult(
                    text = "",
                    toolCalls = listOf(AgentToolCall("open_app", mapOf("app_name" to "MoMo"))),
                    modelLabel = "deepseek-v4.1-flash-1214"
                )
            }
        }
        val controller = FakeScreenController(ScreenSnapshot("com.android.launcher3", nodes = emptyList()))
        val loop = AgenticToolLoop(gateway, controller, uiSettleDelayMs = 0L)

        var confirmSeen = false
        val result = loop.run("Mở MoMo chuyển tiền") { upd ->
            if (upd is AgentStepUpdate.AwaitingSafetyConfirm) {
                confirmSeen = true
                upd.onDecision(false)
            }
        }

        assertTrue(confirmSeen)
        assertTrue(controller.actions.isEmpty())
        assertTrue(result is AgentStepUpdate.Completed)
    }

    @Test
    fun safetyGateAllowsWhenUserConfirms() = runBlocking {
        var step = 0
        val gateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                step++
                return if (step == 1) {
                    AgentTurnResult("", toolCalls = listOf(AgentToolCall("open_app", mapOf("app_name" to "MoMo"))))
                } else {
                    AgentTurnResult("", toolCalls = listOf(AgentToolCall("done", mapOf("message" to "Đã mở MoMo"))))
                }
            }
        }
        val controller = FakeScreenController(ScreenSnapshot("com.android.launcher3", nodes = emptyList()))
        val loop = AgenticToolLoop(gateway, controller, uiSettleDelayMs = 0L)

        val result = loop.run("Mở MoMo") { upd ->
            if (upd is AgentStepUpdate.AwaitingSafetyConfirm) {
                upd.onDecision(true)
            }
        }

        assertEquals(listOf("open:MoMo"), controller.actions)
        assertTrue(result is AgentStepUpdate.Completed)
    }

    @Test
    fun retriesOnceOnEmptyLlmTurn() = runBlocking {
        var calls = 0
        val gateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                calls++
                return if (calls == 1) {
                    AgentTurnResult(text = "", toolCalls = emptyList())
                } else {
                    AgentTurnResult(text = "Đã xong!", toolCalls = emptyList())
                }
            }
        }
        val controller = FakeScreenController(ScreenSnapshot("com.zing.zalo", nodes = emptyList()))
        val loop = AgenticToolLoop(gateway, controller, uiSettleDelayMs = 0L)
        val result = loop.run("Kiểm tra") {}

        assertEquals(2, calls)
        assertTrue(result is AgentStepUpdate.Completed)
        assertEquals("Đã xong!", (result as AgentStepUpdate.Completed).message)
    }

    @Test
    fun respectsMaxStepsCap() = runBlocking {
        val gateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                return AgentTurnResult("", toolCalls = listOf(AgentToolCall("scroll", mapOf("direction" to "DOWN"))))
            }
        }
        val controller = FakeScreenController(ScreenSnapshot("com.zing.zalo", nodes = emptyList()))
        val loop = AgenticToolLoop(gateway, controller, maxSteps = 3, uiSettleDelayMs = 0L)
        val result = loop.run("Cuộn mãi") {}

        assertEquals(3, controller.actions.size)
        assertTrue(result is AgentStepUpdate.Completed)
        assertTrue((result as AgentStepUpdate.Completed).message.contains("3 bước"))
    }

    @Test(expected = CancellationException::class)
    fun propagatesCancellationException() = runBlocking {
        val gateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                throw CancellationException("user stopped")
            }
        }
        val controller = FakeScreenController(ScreenSnapshot("com.zing.zalo", nodes = emptyList()))
        val loop = AgenticToolLoop(gateway, controller, uiSettleDelayMs = 0L)
        loop.run("Dừng ngay") {}
        Unit
    }

    @Test
    fun toctouRefreshBlocksClickWhenBankAppSwapsToForegroundDuringLlmTurn() = runBlocking {
        val controller = FakeScreenController(
            ScreenSnapshot("com.zing.zalo", nodes = listOf(ScreenUiNode(5, "Button", text = "Gửi", bounds = ScreenBounds(0, 0, 100, 50), isClickable = true)))
        )
        val gateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                // Simulate banking app popping to foreground while LLM was thinking!
                controller.snapshot = ScreenSnapshot("com.mservice.momotransfer", nodes = listOf(ScreenUiNode(5, "Button", text = "Chuyển tiền", bounds = ScreenBounds(0, 0, 100, 50), isClickable = true)))
                return AgentTurnResult("", toolCalls = listOf(AgentToolCall("click_node", mapOf("id" to 5))))
            }
        }
        var confirmTriggered = false
        val loop = AgenticToolLoop(gateway, controller, uiSettleDelayMs = 0L)
        loop.run("Bấm gửi") { upd ->
            if (upd is AgentStepUpdate.AwaitingSafetyConfirm) {
                confirmTriggered = true
                upd.onDecision(false)
            }
        }
        assertTrue("TOCTOU refresh MUST catch foreground swap to MoMo", confirmTriggered)
        assertTrue(controller.actions.isEmpty())
    }

    @Test
    fun openAppResolvesTargetPackageBeforeSafetyGate() = runBlocking {
        val controller = FakeScreenController(
            ScreenSnapshot("com.android.launcher3", nodes = emptyList()),
            resolver = { query ->
                if (query.equals("techcom", ignoreCase = true)) {
                    ResolvedAppTarget("com.techcombank.mobile", "Techcombank Mobile")
                } else null
            }
        )
        val gateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                return AgentTurnResult("", toolCalls = listOf(AgentToolCall("open_app", mapOf("app_name" to "techcom"))))
            }
        }
        var confirmTriggered = false
        val loop = AgenticToolLoop(gateway, controller, uiSettleDelayMs = 0L)
        loop.run("Mở techcom") { upd ->
            if (upd is AgentStepUpdate.AwaitingSafetyConfirm) {
                confirmTriggered = true
                upd.onDecision(false)
            }
        }
        assertTrue("Resolved package check MUST block fuzzy alias 'techcom'", confirmTriggered)
        assertTrue(controller.actions.isEmpty())
    }

    @Test
    fun emptyBothAttemptsReturnsErrorNotCompleted() = runBlocking {
        val gateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                return AgentTurnResult(text = "", toolCalls = emptyList(), finishReason = "SAFETY")
            }
        }
        val controller = FakeScreenController(ScreenSnapshot("com.zing.zalo", nodes = emptyList()))
        val loop = AgenticToolLoop(gateway, controller, uiSettleDelayMs = 0L)
        val res = loop.run("Thử") {}
        assertTrue("Empty SAFETY response must return Error", res is AgentStepUpdate.Error)
    }

    @Test
    fun confirmedSensitiveActionPassesAllowSensitiveTrue() = runBlocking {
        var step = 0
        val controller = FakeScreenController(
            ScreenSnapshot("com.mservice.momotransfer", nodes = listOf(ScreenUiNode(5, "Button", text = "Tiếp tục", bounds = ScreenBounds(0, 0, 100, 50), isClickable = true)))
        )
        val gateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                step++
                return if (step == 1) {
                    AgentTurnResult("", toolCalls = listOf(AgentToolCall("click_node", mapOf("id" to 5))))
                } else {
                    AgentTurnResult("", toolCalls = listOf(AgentToolCall("done", mapOf("message" to "Đã bấm"))))
                }
            }
        }
        val loop = AgenticToolLoop(gateway, controller, uiSettleDelayMs = 0L)
        loop.run("Bấm tiếp tục trong MoMo") { upd ->
            if (upd is AgentStepUpdate.AwaitingSafetyConfirm) upd.onDecision(true)
        }
        assertEquals(listOf("click:5:allow=true"), controller.actions)
    }

    @Test
    fun forwardsSessionMemoryContextAndReturnsExecutedActions() = runBlocking {
        var seenPrompt = ""
        var step = 0
        val controller = FakeScreenController(
            ScreenSnapshot("com.zing.zalo", nodes = listOf(ScreenUiNode(4, "Button", text = "Mẹ", bounds = ScreenBounds(0, 0, 100, 50), isClickable = true)))
        )
        val gateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                if (step == 0) seenPrompt = contents.toString()
                step++
                return if (step == 1) {
                    AgentTurnResult("", toolCalls = listOf(AgentToolCall("click_node", mapOf("id" to 4))))
                } else {
                    AgentTurnResult("", toolCalls = listOf(AgentToolCall("done", mapOf("message" to "Đã mở chat Mẹ"))))
                }
            }
        }
        val mem = SkydiveSessionMemory().apply {
            recordTurn("Mở Zalo", listOf("open_app(Zalo):ok"), "Đã mở Zalo.")
        }
        val loop = AgenticToolLoop(gateway, controller, uiSettleDelayMs = 0L)
        val res = loop.run("Nhắn Mẹ", sessionMemoryContext = mem.formatForPrompt()) {}

        assertTrue("Prompt must contain prior Skydive turn memory", seenPrompt.contains("Mở Zalo"))
        assertTrue(res is AgentStepUpdate.Completed)
        val done = res as AgentStepUpdate.Completed
        assertEquals(listOf("click_node(#4):ok"), done.executedActions)
    }

    @Test
    fun redactsPasswordTextInExecutedActionsMemory() = runBlocking {
        var step = 0
        val controller = FakeScreenController(
            ScreenSnapshot(
                "com.example.login",
                nodes = listOf(ScreenUiNode(3, "EditText", text = "", bounds = ScreenBounds(0, 0, 100, 50), isEditable = true, isPassword = true))
            )
        )
        val gateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                step++
                return if (step == 1) {
                    AgentTurnResult("", toolCalls = listOf(AgentToolCall("type_text", mapOf("id" to 3, "text" to "MySecretPass99"))))
                } else {
                    AgentTurnResult("", toolCalls = listOf(AgentToolCall("done", mapOf("message" to "Đã nhập"))))
                }
            }
        }
        val loop = AgenticToolLoop(gateway, controller, uiSettleDelayMs = 0L)
        val res = loop.run("Nhập mật khẩu") { upd ->
            if (upd is AgentStepUpdate.AwaitingSafetyConfirm) upd.onDecision(true)
        }
        val done = res as AgentStepUpdate.Completed
        assertTrue("Password must be redacted in executedActions", done.executedActions.none { it.contains("MySecretPass99") })
        assertTrue(done.executedActions.any { it.contains("[ĐÃ ẨN]") })
    }

    @Test
    fun stopSkydiveToolEndsSessionWithGoodbye() = runBlocking {
        val controller = FakeScreenController(ScreenSnapshot("com.zing.zalo", nodes = emptyList()))
        val gateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                return AgentTurnResult("", toolCalls = listOf(AgentToolCall("stop_skydive", mapOf("message" to "Tạm biệt bạn nhé"))))
            }
        }
        val loop = AgenticToolLoop(gateway, controller, uiSettleDelayMs = 0L)
        val res = loop.run("Xong hết việc rồi nghỉ đi nhé") {}
        assertTrue(res is AgentStepUpdate.Completed)
        val done = res as AgentStepUpdate.Completed
        assertTrue(done.shouldEndSession)
        assertEquals("Tạm biệt bạn nhé", done.message)
    }

    @Test
    fun executesPriorToolBeforeStopSkydiveInSameTurn() = runBlocking {
        val controller = FakeScreenController(
            ScreenSnapshot("com.zing.zalo", nodes = listOf(ScreenUiNode(7, "Button", text = "Lưu", bounds = ScreenBounds(0, 0, 100, 50), isClickable = true)))
        )
        val gateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                return AgentTurnResult(
                    "",
                    toolCalls = listOf(
                        AgentToolCall("click_node", mapOf("id" to 7)),
                        AgentToolCall("stop_skydive", mapOf("message" to "Đã lưu xong, mình tắt đây"))
                    )
                )
            }
        }
        val loop = AgenticToolLoop(gateway, controller, uiSettleDelayMs = 0L)
        val res = loop.run("Bấm lưu xong nghỉ luôn nhé") {}
        val done = res as AgentStepUpdate.Completed
        assertEquals(listOf("click_node(#7):ok"), done.executedActions)
        assertTrue(done.shouldEndSession)
    }

    @Test
    fun normalDoneKeepsSessionOpen() = runBlocking {
        val controller = FakeScreenController(ScreenSnapshot("com.zing.zalo", nodes = emptyList()))
        val gateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                return AgentTurnResult("", toolCalls = listOf(AgentToolCall("done", mapOf("message" to "Xong rồi"))))
            }
        }
        val loop = AgenticToolLoop(gateway, controller, uiSettleDelayMs = 0L)
        val res = loop.run("Kiểm tra màn hình") {}
        val done = res as AgentStepUpdate.Completed
        assertTrue(!done.shouldEndSession)
    }
}

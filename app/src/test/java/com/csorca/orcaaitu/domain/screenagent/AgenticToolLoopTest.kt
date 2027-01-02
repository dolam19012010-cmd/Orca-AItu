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
        assertEquals(listOf("click_node(#4 \"Mẹ\"):ok"), done.executedActions)
        assertEquals("com.zing.zalo", done.endPackageName)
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
        assertEquals(listOf("click_node(#7 \"Lưu\"):ok"), done.executedActions)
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

    @Test
    fun defaultUnlimitedStepsRunsMoreThanTenStepsWhenUiChanges() = runBlocking {
        var step = 0
        val controller = FakeScreenController(
            ScreenSnapshot("com.zing.zalo", nodes = listOf(ScreenUiNode(1, "TextView", text = "Item 0", bounds = ScreenBounds(0, 0, 100, 50))))
        )
        val gateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                step++
                if (step <= 11) {
                    controller.snapshot = ScreenSnapshot(
                        "com.zing.zalo",
                        nodes = listOf(ScreenUiNode(1, "TextView", text = "Item $step", bounds = ScreenBounds(0, 0, 100, 50)))
                    )
                    return AgentTurnResult("", toolCalls = listOf(AgentToolCall("scroll", mapOf("direction" to "DOWN"))))
                }
                return AgentTurnResult("", toolCalls = listOf(AgentToolCall("done", mapOf("message" to "Đã cuộn xong 11 bước"))))
            }
        }
        val loop = AgenticToolLoop(gateway, controller, uiSettleDelayMs = 0L)
        val res = loop.run("Cuộn tìm bài cũ") {}
        assertTrue(res is AgentStepUpdate.Completed)
        val done = res as AgentStepUpdate.Completed
        assertEquals(11, controller.actions.size)
        assertEquals("Đã cuộn xong 11 bước", done.message)
    }

    @Test
    fun stuckLoopBreakerStopsOnUnchangedUiButAllowsChangingScrolls() = runBlocking {
        val staticController = FakeScreenController(
            ScreenSnapshot("com.zing.zalo", nodes = listOf(ScreenUiNode(1, "Button", text = "Thử lại", bounds = ScreenBounds(0, 0, 100, 50), isClickable = true)))
        )
        val staticGateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                return AgentTurnResult("", toolCalls = listOf(AgentToolCall("click_node", mapOf("id" to 1))))
            }
        }
        val staticRes = AgenticToolLoop(staticGateway, staticController, uiSettleDelayMs = 0L).run("Bấm nút kẹt") {}
        assertTrue(staticRes is AgentStepUpdate.Completed)
        assertEquals(AgenticToolLoop.MAX_CONSECUTIVE_STUCK, staticController.actions.size)
        assertTrue((staticRes as AgentStepUpdate.Completed).message.contains("tạm dừng"))

        var scrollCount = 0
        val movingController = FakeScreenController(
            ScreenSnapshot("com.zing.zalo", nodes = listOf(ScreenUiNode(1, "TextView", text = "Post 0", bounds = ScreenBounds(0, 0, 100, 50))))
        )
        val movingGateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                scrollCount++
                if (scrollCount <= 5) {
                    movingController.snapshot = ScreenSnapshot(
                        "com.zing.zalo",
                        nodes = listOf(ScreenUiNode(1, "TextView", text = "Post $scrollCount", bounds = ScreenBounds(0, 0, 100, 50)))
                    )
                    return AgentTurnResult("", toolCalls = listOf(AgentToolCall("scroll", mapOf("direction" to "DOWN"))))
                }
                return AgentTurnResult("", toolCalls = listOf(AgentToolCall("done", mapOf("message" to "Thấy bài rồi"))))
            }
        }
        val movingRes = AgenticToolLoop(movingGateway, movingController, uiSettleDelayMs = 0L).run("Tìm bài") {}
        assertEquals(5, movingController.actions.size)
        assertEquals("Thấy bài rồi", (movingRes as AgentStepUpdate.Completed).message)

        var altStep = 0
        val altController = FakeScreenController(
            ScreenSnapshot(
                "com.zing.zalo",
                nodes = listOf(
                    ScreenUiNode(1, "Button", text = "A", bounds = ScreenBounds(0, 0, 100, 50), isClickable = true),
                    ScreenUiNode(2, "Button", text = "B", bounds = ScreenBounds(0, 60, 100, 110), isClickable = true)
                )
            )
        )
        val altGateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                altStep++
                val id = if (altStep % 2 == 1) 1 else 2
                return AgentTurnResult("", toolCalls = listOf(AgentToolCall("click_node", mapOf("id" to id))))
            }
        }
        val altRes = AgenticToolLoop(altGateway, altController, uiSettleDelayMs = 0L).run("Bấm luân phiên") {}
        assertTrue(altRes is AgentStepUpdate.Completed)
        assertTrue((altRes as AgentStepUpdate.Completed).message.contains("tạm dừng"))
        assertEquals(AgenticToolLoop.MAX_CONSECUTIVE_STUCK * 2 - 1, altController.actions.size)
    }

    @Test
    fun prunesStepZeroInitialUiTreeOnSubsequentTurns() = runBlocking {
        val captured = mutableListOf<String>()
        var turn = 0
        val controller = FakeScreenController(
            ScreenSnapshot(
                "com.zing.zalo",
                nodes = listOf(ScreenUiNode(1, "TextView", text = "UNIQUE_STEP0_MARKER", bounds = ScreenBounds(0, 0, 100, 50), isClickable = true))
            )
        )
        val gateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                captured.add(contents.toString())
                turn++
                return if (turn == 1) {
                    controller.snapshot = ScreenSnapshot("com.zing.zalo", nodes = listOf(ScreenUiNode(2, "TextView", text = "STEP1_SCREEN", bounds = ScreenBounds(0, 0, 100, 50))))
                    AgentTurnResult("", toolCalls = listOf(AgentToolCall("click_node", mapOf("id" to 1))))
                } else {
                    AgentTurnResult("", toolCalls = listOf(AgentToolCall("done", mapOf("message" to "OK"))))
                }
            }
        }
        AgenticToolLoop(gateway, controller, uiSettleDelayMs = 0L).run("Chạm") {}
        assertTrue("Turn 1 must see initial UI marker", captured[0].contains("UNIQUE_STEP0_MARKER"))
        assertTrue("Turn 2 must prune step-0 UI tree marker", !captured[1].contains("UNIQUE_STEP0_MARKER"))
        assertTrue("Turn 2 must show pruned placeholder", captured[1].contains("Đã ẩn cây UI bước đầu"))
    }

    @Test
    fun tapPointRespectsSafetyGateAndListInstalledAppsWorks() = runBlocking {
        var confirmSeen = false
        var tapped = false
        val controller = object : ScreenController {
            override fun isConnected(): Boolean = true
            override fun captureSnapshot(): ScreenSnapshot = ScreenSnapshot(
                packageName = "com.example.login",
                nodes = listOf(ScreenUiNode(1, "EditText", bounds = ScreenBounds(100, 200, 500, 300), isEditable = true, isPassword = true))
            )
            override suspend fun clickNode(id: Int, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override suspend fun tapPoint(x: Int, y: Int, allowSensitive: Boolean): ActionOutcome {
                tapped = true
                return ActionOutcome(true, "tapped $x,$y")
            }
            override suspend fun typeText(id: Int, text: String, submit: Boolean, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override suspend fun scroll(direction: String, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override fun pressBack(): ActionOutcome = ActionOutcome(true, "ok")
            override fun pressHome(): ActionOutcome = ActionOutcome(true, "ok")
            override fun listInstalledApps(query: String): List<ResolvedAppTarget> = listOf(
                ResolvedAppTarget("com.zing.zalo", "Zalo")
            )
            override fun openApp(appName: String): ActionOutcome = ActionOutcome(true, "ok")
        }

        val tapGateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                return AgentTurnResult("", toolCalls = listOf(AgentToolCall("tap_point", mapOf("x" to 250, "y" to 250))))
            }
        }
        AgenticToolLoop(tapGateway, controller, uiSettleDelayMs = 0L).run("Chạm ô mật khẩu") { upd ->
            if (upd is AgentStepUpdate.AwaitingSafetyConfirm) {
                confirmSeen = true
                upd.onDecision(false)
            }
        }
        assertTrue(confirmSeen)
        assertTrue(!tapped)

        var step = 0
        var seenToolResponse = ""
        val appsGateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                step++
                return if (step == 1) {
                    AgentTurnResult("", toolCalls = listOf(AgentToolCall("get_installed_apps", mapOf("query" to "zalo"))))
                } else {
                    seenToolResponse = contents.toString()
                    AgentTurnResult("", toolCalls = listOf(AgentToolCall("done", mapOf("message" to "Có Zalo"))))
                }
            }
        }
        val res = AgenticToolLoop(appsGateway, controller, uiSettleDelayMs = 0L).run("Tìm app zalo") {}
        assertTrue(res is AgentStepUpdate.Completed)
        assertTrue(seenToolResponse.contains("com.zing.zalo"))
        assertTrue(!seenToolResponse.contains("\"ui_tree\""))
    }

    @Test
    fun lookAtScreenAttachesImageThenPrunesOnNextTurn() = runBlocking {
        val seenContents = mutableListOf<String>()
        var turn = 0
        val controller = object : ScreenController {
            override fun isConnected(): Boolean = true
            override fun captureSnapshot(): ScreenSnapshot = ScreenSnapshot("com.android.chrome", nodes = emptyList(), screenWidth = 1080, screenHeight = 2400)
            override suspend fun captureScreenshot(allowSensitive: Boolean): ScreenCaptureResult =
                ScreenCaptureResult(
                    ok = true,
                    message = "Đã chụp (1080x2400 → 288x640, 18KB).",
                    base64Image = "BASE64_TEST_IMG_PAYLOAD",
                    mimeType = "image/jpeg",
                    originalWidth = 1080,
                    originalHeight = 2400,
                    encodedWidth = 288,
                    encodedHeight = 640,
                    byteSize = 18432
                )
            override suspend fun clickNode(id: Int, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override suspend fun typeText(id: Int, text: String, submit: Boolean, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override suspend fun scroll(direction: String, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override fun pressBack(): ActionOutcome = ActionOutcome(true, "ok")
            override fun pressHome(): ActionOutcome = ActionOutcome(true, "ok")
            override fun openApp(appName: String): ActionOutcome = ActionOutcome(true, "ok")
        }

        val gateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                seenContents.add(contents.toString())
                turn++
                return when (turn) {
                    1 -> AgentTurnResult("", toolCalls = listOf(AgentToolCall("look_at_screen", mapOf("reason" to "WebView thiếu nhãn"), "c_look")))
                    2 -> AgentTurnResult("", toolCalls = listOf(AgentToolCall("scroll", mapOf("direction" to "DOWN"), "c_scroll")))
                    else -> AgentTurnResult("", toolCalls = listOf(AgentToolCall("done", mapOf("message" to "Xong"))))
                }
            }
        }

        val res = AgenticToolLoop(gateway, controller, uiSettleDelayMs = 0L).run("Xem trang này") {}
        assertTrue(res is AgentStepUpdate.Completed)
        assertTrue("Turn 2 must carry inlineData", seenContents[1].contains("BASE64_TEST_IMG_PAYLOAD"))
        assertTrue("Turn 2 must include original coordinates caption", seenContents[1].contains("1080x2400"))
        assertTrue("Turn 2 must specify 0..1000 scale", seenContents[1].contains("0..1000"))
        assertTrue("Turn 3 must prune old inlineData", !seenContents[2].contains("BASE64_TEST_IMG_PAYLOAD"))
        assertTrue("Turn 3 must leave pruned placeholder", seenContents[2].contains("Đã ẩn ảnh màn hình bước cũ"))
    }

    @Test
    fun lookAtScreenHardBlocksBankingAppAndCapsConsecutiveCalls() = runBlocking {
        var captureCount = 0
        val bankController = object : ScreenController {
            override fun isConnected(): Boolean = true
            override fun captureSnapshot(): ScreenSnapshot = ScreenSnapshot("com.mservice.momotransfer", nodes = emptyList())
            override suspend fun captureScreenshot(allowSensitive: Boolean): ScreenCaptureResult {
                captureCount++
                return ScreenCaptureResult(true, "ok", base64Image = "SHOULD_NOT_HAPPEN")
            }
            override suspend fun clickNode(id: Int, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override suspend fun typeText(id: Int, text: String, submit: Boolean, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override suspend fun scroll(direction: String, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override fun pressBack(): ActionOutcome = ActionOutcome(true, "ok")
            override fun pressHome(): ActionOutcome = ActionOutcome(true, "ok")
            override fun openApp(appName: String): ActionOutcome = ActionOutcome(true, "ok")
        }

        var confirmSeen = false
        var bankTurn = 0
        val bankGateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                bankTurn++
                return if (bankTurn == 1) {
                    AgentTurnResult("", toolCalls = listOf(AgentToolCall("look_at_screen", mapOf("reason" to "Xem màn hình"))))
                } else {
                    assertTrue(contents.toString().contains("chặn cứng"))
                    AgentTurnResult("", toolCalls = listOf(AgentToolCall("done", mapOf("message" to "Không chụp ngân hàng"))))
                }
            }
        }
        AgenticToolLoop(bankGateway, bankController, uiSettleDelayMs = 0L).run("Xem màn hình MoMo") { upd ->
            if (upd is AgentStepUpdate.AwaitingSafetyConfirm) confirmSeen = true
        }
        assertTrue("Banking screenshot must be hard-blocked without prompting", !confirmSeen)
        assertEquals(0, captureCount)

        var normalCaptureCount = 0
        val normalController = object : ScreenController {
            override fun isConnected(): Boolean = true
            override fun captureSnapshot(): ScreenSnapshot = ScreenSnapshot("com.android.chrome", nodes = emptyList())
            override suspend fun captureScreenshot(allowSensitive: Boolean): ScreenCaptureResult {
                normalCaptureCount++
                return ScreenCaptureResult(true, "ok", base64Image = "IMG_$normalCaptureCount", originalWidth = 1080, originalHeight = 2400, encodedWidth = 288, encodedHeight = 640)
            }
            override suspend fun clickNode(id: Int, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override suspend fun typeText(id: Int, text: String, submit: Boolean, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override suspend fun scroll(direction: String, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override fun pressBack(): ActionOutcome = ActionOutcome(true, "ok")
            override fun pressHome(): ActionOutcome = ActionOutcome(true, "ok")
            override fun openApp(appName: String): ActionOutcome = ActionOutcome(true, "ok")
        }
        var lookTurn = 0
        val capGateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                lookTurn++
                return if (lookTurn <= 3) {
                    AgentTurnResult("", toolCalls = listOf(AgentToolCall("look_at_screen", mapOf("reason" to "Xem lần $lookTurn"))))
                } else {
                    assertTrue(contents.toString().contains("liên tiếp"))
                    AgentTurnResult("", toolCalls = listOf(AgentToolCall("done", mapOf("message" to "Dừng chụp"))))
                }
            }
        }
        AgenticToolLoop(capGateway, normalController, uiSettleDelayMs = 0L).run("Xem hoài") {}
        assertEquals(AgenticToolLoop.MAX_CONSECUTIVE_LOOK_CALLS, normalCaptureCount)

        normalCaptureCount = 0
        var altLookTurn = 0
        val waitBypassGateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                altLookTurn++
                return when (altLookTurn) {
                    1 -> AgentTurnResult("", toolCalls = listOf(AgentToolCall("look_at_screen", mapOf("reason" to "1"))))
                    2 -> AgentTurnResult("", toolCalls = listOf(AgentToolCall("wait_ms", mapOf("ms" to 300))))
                    3 -> AgentTurnResult("", toolCalls = listOf(AgentToolCall("look_at_screen", mapOf("reason" to "2"))))
                    4 -> AgentTurnResult("", toolCalls = listOf(AgentToolCall("wait_ms", mapOf("ms" to 300))))
                    5 -> AgentTurnResult("", toolCalls = listOf(AgentToolCall("look_at_screen", mapOf("reason" to "3"))))
                    else -> {
                        assertTrue(contents.toString().contains("liên tiếp"))
                        AgentTurnResult("", toolCalls = listOf(AgentToolCall("done", mapOf("message" to "Chặn lặp"))))
                    }
                }
            }
        }
        AgenticToolLoop(waitBypassGateway, normalController, uiSettleDelayMs = 0L).run("Xem rồi đợi") {}
        assertEquals(AgenticToolLoop.MAX_CONSECUTIVE_LOOK_CALLS, normalCaptureCount)
    }

    @Test
    fun executesOpenUrlAndOpenSettingsWithBankingGuardOnUrl() = runBlocking {
        val actions = mutableListOf<String>()
        val controller = object : ScreenController {
            override fun isConnected(): Boolean = true
            override fun captureSnapshot(): ScreenSnapshot = ScreenSnapshot("com.android.launcher3", nodes = emptyList())
            override suspend fun clickNode(id: Int, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override suspend fun typeText(id: Int, text: String, submit: Boolean, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override suspend fun scroll(direction: String, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override fun pressBack(): ActionOutcome = ActionOutcome(true, "ok")
            override fun pressHome(): ActionOutcome = ActionOutcome(true, "ok")
            override fun openApp(appName: String): ActionOutcome = ActionOutcome(true, "ok")
            override fun openUrl(url: String): ActionOutcome {
                actions.add("url:$url")
                return ActionOutcome(true, "Opened URL")
            }
            override fun openSettings(section: String): ActionOutcome {
                actions.add("settings:$section")
                return ActionOutcome(true, "Opened settings")
            }
        }

        var step = 0
        val okGateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                step++
                return when (step) {
                    1 -> AgentTurnResult("", toolCalls = listOf(
                        AgentToolCall("open_settings", mapOf("section" to "wifi")),
                        AgentToolCall("open_url", mapOf("url" to "https://youtube.com"))
                    ))
                    else -> AgentTurnResult("", toolCalls = listOf(AgentToolCall("done", mapOf("message" to "OK"))))
                }
            }
        }
        AgenticToolLoop(okGateway, controller, uiSettleDelayMs = 0L).run("Mở wifi và youtube") {}
        assertEquals(listOf("settings:wifi", "url:https://youtube.com"), actions)

        actions.clear()
        var bankConfirm = false
        val bankUrlGateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                return AgentTurnResult("", toolCalls = listOf(AgentToolCall("open_url", mapOf("url" to "https://vietcombank.com.vn/ibanking"))))
            }
        }
        AgenticToolLoop(bankUrlGateway, controller, uiSettleDelayMs = 0L).run("Mở web VCB") { upd ->
            if (upd is AgentStepUpdate.AwaitingSafetyConfirm) {
                bankConfirm = true
                upd.onDecision(false)
            }
        }
        assertTrue(bankConfirm)
        assertTrue(actions.isEmpty())
    }

    @Test
    fun fastPathHandlesSimpleCommandsWithZeroLlmCallsAndRespectsSafetyGate() = runBlocking {
        var llmCalls = 0
        val gateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                llmCalls++
                return AgentTurnResult("", toolCalls = listOf(AgentToolCall("done", mapOf("message" to "LLM"))))
            }
        }
        val actions = mutableListOf<String>()
        val controller = object : ScreenController {
            override fun isConnected(): Boolean = true
            override fun captureSnapshot(): ScreenSnapshot = ScreenSnapshot("com.android.launcher3", nodes = emptyList())
            override suspend fun clickNode(id: Int, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override suspend fun typeText(id: Int, text: String, submit: Boolean, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override suspend fun scroll(direction: String, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override fun pressBack(): ActionOutcome = ActionOutcome(true, "Back")
            override fun pressHome(): ActionOutcome = ActionOutcome(true, "Home")
            override fun resolveAppTarget(appName: String): ResolvedAppTarget? = when (appName) {
                "momo" -> ResolvedAppTarget("com.mservice.momotransfer", "MoMo")
                "zalo" -> ResolvedAppTarget("com.zing.zalo", "Zalo")
                else -> null
            }
            override fun openApp(appName: String): ActionOutcome {
                actions.add("open_app:$appName")
                return ActionOutcome(true, "Opened $appName")
            }
            override fun openSettings(section: String): ActionOutcome {
                actions.add("open_settings:$section")
                return ActionOutcome(true, "Opened $section")
            }
        }

        val wifiRes = AgenticToolLoop(gateway, controller, uiSettleDelayMs = 0L).run("Mở cài đặt wifi") {}
        assertEquals(0, llmCalls)
        assertEquals("fast-path", (wifiRes as AgentStepUpdate.Completed).modelUsed)
        assertEquals(listOf("open_settings:wifi"), actions)

        val stopRes = AgenticToolLoop(gateway, controller, uiSettleDelayMs = 0L).run("Tắt Orca đi") {}
        assertEquals(0, llmCalls)
        assertTrue((stopRes as AgentStepUpdate.Completed).shouldEndSession)

        actions.clear()
        var momoConfirm = false
        AgenticToolLoop(gateway, controller, uiSettleDelayMs = 0L).run("Mở MoMo") { upd ->
            if (upd is AgentStepUpdate.AwaitingSafetyConfirm) {
                momoConfirm = true
                upd.onDecision(false)
            }
        }
        assertTrue("Fast-path MUST still enforce SafetyGate on banking apps", momoConfirm)
        assertEquals(0, llmCalls)
        assertTrue(actions.isEmpty())

        AgenticToolLoop(gateway, controller, uiSettleDelayMs = 0L).run("Mở Zalo nhắn cho Mẹ") {}
        assertEquals("Multi-step command must route to LLM", 1, llmCalls)
    }

    @Test
    fun openSettingsExitsSettleEarlyWhenFingerprintChangesInSamePackage() = runBlocking {
        var polls = 0
        val controller = object : ScreenController {
            override fun isConnected(): Boolean = true
            override fun captureForegroundPackage(): String = "com.android.settings"
            override fun captureSnapshot(): ScreenSnapshot {
                polls++
                return if (polls <= 1) {
                    ScreenSnapshot(
                        "com.android.settings",
                        nodes = listOf(
                            ScreenUiNode(1, "TextView", text = "Cài đặt", bounds = ScreenBounds(0, 0, 200, 60)),
                            ScreenUiNode(2, "ViewGroup", text = "Wi-Fi", bounds = ScreenBounds(0, 80, 200, 140)),
                            ScreenUiNode(3, "ViewGroup", text = "Bluetooth", bounds = ScreenBounds(0, 160, 200, 220))
                        )
                    )
                } else {
                    ScreenSnapshot(
                        "com.android.settings",
                        nodes = listOf(
                            ScreenUiNode(1, "TextView", text = "Wi-Fi", bounds = ScreenBounds(0, 0, 200, 60)),
                            ScreenUiNode(2, "Switch", text = "Sử dụng Wi-Fi", bounds = ScreenBounds(0, 80, 200, 140)),
                            ScreenUiNode(3, "TextView", text = "Home_5G", bounds = ScreenBounds(0, 160, 200, 220))
                        )
                    )
                }
            }
            override suspend fun clickNode(id: Int, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override suspend fun typeText(id: Int, text: String, submit: Boolean, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override suspend fun scroll(direction: String, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override fun pressBack(): ActionOutcome = ActionOutcome(true, "ok")
            override fun pressHome(): ActionOutcome = ActionOutcome(true, "ok")
            override fun openApp(appName: String): ActionOutcome = ActionOutcome(true, "ok")
            override fun openSettings(section: String): ActionOutcome = ActionOutcome(true, "Opened wifi")
        }
        val gateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                return AgentTurnResult("", toolCalls = listOf(AgentToolCall("done", mapOf("message" to "ok"))))
            }
        }
        val start = System.currentTimeMillis()
        AgenticToolLoop(gateway, controller, uiSettleDelayMs = 220L).run("Mở cài đặt wifi") {}
        val elapsed = System.currentTimeMillis() - start
        assertTrue("Expected early exit on fingerprint change, got ${elapsed}ms", elapsed < 1200L)
    }

    @Test
    fun executesDragAndLongPressWithNormalizedSafetyGate() = runBlocking {
        val actions = mutableListOf<String>()
        val controller = object : ScreenController {
            override fun isConnected(): Boolean = true
            override fun captureSnapshot(): ScreenSnapshot = ScreenSnapshot(
                packageName = "com.example.ui",
                screenWidth = 1080,
                screenHeight = 2400,
                nodes = listOf(
                    ScreenUiNode(1, "EditText", bounds = ScreenBounds(100, 1000, 980, 1400), isEditable = true, isPassword = true)
                )
            )
            override suspend fun clickNode(id: Int, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override suspend fun longPress(x: Int, y: Int, durationMs: Long, allowSensitive: Boolean): ActionOutcome {
                actions.add("lp:$x,$y:$durationMs")
                return ActionOutcome(true, "ok")
            }
            override suspend fun drag(
                x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Long, holdBeforeDrag: Boolean, allowSensitive: Boolean
            ): ActionOutcome {
                actions.add("drag:$x1,$y1->$x2,$y2:hold=$holdBeforeDrag")
                return ActionOutcome(true, "ok")
            }
            override suspend fun typeText(id: Int, text: String, submit: Boolean, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override suspend fun scroll(direction: String, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override fun pressBack(): ActionOutcome = ActionOutcome(true, "ok")
            override fun pressHome(): ActionOutcome = ActionOutcome(true, "ok")
            override fun openApp(appName: String): ActionOutcome = ActionOutcome(true, "ok")
        }

        var step = 0
        val okGateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                step++
                return if (step == 1) {
                    AgentTurnResult("", toolCalls = listOf(
                        AgentToolCall("drag", mapOf("x1" to 200, "y1" to 100, "x2" to 800, "y2" to 100, "hold_before_drag" to true)),
                        AgentToolCall("long_press", mapOf("x" to 500, "y" to 200, "duration_ms" to 800))
                    ))
                } else {
                    AgentTurnResult("", toolCalls = listOf(AgentToolCall("done", mapOf("message" to "OK"))))
                }
            }
        }
        AgenticToolLoop(okGateway, controller, uiSettleDelayMs = 0L).run("Kéo thanh và nhấn giữ") {}
        assertEquals(listOf("drag:200,100->800,100:hold=true", "lp:500,200:800"), actions)

        actions.clear()
        var pwdConfirm = false
        val pwdGateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                return AgentTurnResult("", toolCalls = listOf(AgentToolCall("drag", mapOf("x1" to 500, "y1" to 100, "x2" to 500, "y2" to 900))))
            }
        }
        AgenticToolLoop(pwdGateway, controller, uiSettleDelayMs = 0L).run("Kéo qua ô mật khẩu") { upd ->
            if (upd is AgentStepUpdate.AwaitingSafetyConfirm) {
                pwdConfirm = true
                upd.onDecision(false)
            }
        }
        assertTrue(pwdConfirm)
        assertTrue(actions.isEmpty())
    }

    @Test
    fun visualChangeOnLookAtScreenClearsStuckCounterWhileFrozenScreenStillStops() = runBlocking {
        val actions = mutableListOf<String>()
        var nextImage = "IMG_0"
        val gameController = object : ScreenController {
            override fun isConnected(): Boolean = true
            override fun captureSnapshot(): ScreenSnapshot =
                ScreenSnapshot("com.block.juggle", nodes = emptyList(), screenWidth = 1080, screenHeight = 2400)
            override suspend fun captureScreenshot(allowSensitive: Boolean): ScreenCaptureResult =
                ScreenCaptureResult(
                    ok = true,
                    message = "ok",
                    base64Image = nextImage,
                    originalWidth = 1080,
                    originalHeight = 2400,
                    encodedWidth = 230,
                    encodedHeight = 512
                )
            override suspend fun clickNode(id: Int, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override suspend fun drag(
                x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Long, holdBeforeDrag: Boolean, allowSensitive: Boolean
            ): ActionOutcome {
                actions.add("drag:$x1,$y1->$x2,$y2")
                return ActionOutcome(true, "ok")
            }
            override suspend fun typeText(id: Int, text: String, submit: Boolean, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override suspend fun scroll(direction: String, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override fun pressBack(): ActionOutcome = ActionOutcome(true, "ok")
            override fun pressHome(): ActionOutcome = ActionOutcome(true, "ok")
            override fun openApp(appName: String): ActionOutcome = ActionOutcome(true, "ok")
        }

        var moveTurn = 0
        val progressGateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                moveTurn++
                return if (moveTurn <= 5) {
                    nextImage = "IMG_$moveTurn"
                    AgentTurnResult(
                        "",
                        toolCalls = listOf(
                            AgentToolCall("drag", mapOf("x1" to 500, "y1" to 600, "x2" to 500, "y2" to 300)),
                            AgentToolCall("look_at_screen", mapOf("reason" to "Xem nước tiếp theo"))
                        )
                    )
                } else {
                    AgentTurnResult("", toolCalls = listOf(AgentToolCall("done", mapOf("message" to "Đã chơi xong 5 nước"))))
                }
            }
        }
        val progressRes = AgenticToolLoop(progressGateway, gameController, uiSettleDelayMs = 0L).run("tự chơi đi") {}
        assertTrue(progressRes is AgentStepUpdate.Completed)
        assertEquals("Đã chơi xong 5 nước", (progressRes as AgentStepUpdate.Completed).message)
        assertEquals(5, actions.size)

        actions.clear()
        nextImage = "FROZEN_IMG"
        val frozenGateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                return AgentTurnResult(
                    "",
                    toolCalls = listOf(
                        AgentToolCall("drag", mapOf("x1" to 500, "y1" to 600, "x2" to 500, "y2" to 300)),
                        AgentToolCall("look_at_screen", mapOf("reason" to "Xem màn hình"))
                    )
                )
            }
        }
        val frozenRes = AgenticToolLoop(frozenGateway, gameController, uiSettleDelayMs = 0L).run("tự chơi đi") {}
        assertTrue(frozenRes is AgentStepUpdate.Completed)
        assertTrue((frozenRes as AgentStepUpdate.Completed).message.contains("tạm dừng"))
        assertEquals(AgenticToolLoop.MAX_CONSECUTIVE_STUCK, actions.size)

        actions.clear()
        var tick = 0
        val animatedStuckGateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                tick++
                nextImage = "ANIMATED_CLOCK_TICK_$tick"
                return AgentTurnResult(
                    "",
                    toolCalls = listOf(
                        AgentToolCall("drag", mapOf("x1" to 500, "y1" to 600, "x2" to 500, "y2" to 300)),
                        AgentToolCall("look_at_screen", mapOf("reason" to "Xem màn hình"))
                    )
                )
            }
        }
        val animRes = AgenticToolLoop(animatedStuckGateway, gameController, uiSettleDelayMs = 0L).run("tự chơi đi") {}
        assertTrue(animRes is AgentStepUpdate.Completed)
        assertTrue((animRes as AgentStepUpdate.Completed).message.contains("tạm dừng"))
        assertEquals(
            1 + AgenticToolLoop.MAX_VISUAL_STUCK_RESETS + AgenticToolLoop.MAX_CONSECUTIVE_STUCK,
            actions.size
        )
    }

    @Test
    fun batchedDragAndLookAtScreenWorksInSingleTurnAndUserCommandPrecedesMemory() = runBlocking {
        val seenContents = mutableListOf<String>()
        var captures = 0
        val controller = object : ScreenController {
            override fun isConnected(): Boolean = true
            override fun captureSnapshot(): ScreenSnapshot =
                ScreenSnapshot("com.block.juggle", nodes = emptyList(), screenWidth = 1080, screenHeight = 2400)
            override suspend fun captureScreenshot(allowSensitive: Boolean): ScreenCaptureResult {
                captures++
                return ScreenCaptureResult(
                    ok = true,
                    message = "ok",
                    base64Image = "BATCH_IMG_$captures",
                    originalWidth = 1080,
                    originalHeight = 2400,
                    encodedWidth = 230,
                    encodedHeight = 512
                )
            }
            override suspend fun clickNode(id: Int, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override suspend fun drag(
                x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Long, holdBeforeDrag: Boolean, allowSensitive: Boolean
            ): ActionOutcome = ActionOutcome(true, "ok")
            override suspend fun typeText(id: Int, text: String, submit: Boolean, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override suspend fun scroll(direction: String, allowSensitive: Boolean): ActionOutcome = ActionOutcome(true, "ok")
            override fun pressBack(): ActionOutcome = ActionOutcome(true, "ok")
            override fun pressHome(): ActionOutcome = ActionOutcome(true, "ok")
            override fun openApp(appName: String): ActionOutcome = ActionOutcome(true, "ok")
        }

        var turn = 0
        val gateway = object : AgenticLlmGateway {
            override suspend fun generateTurn(contents: JsonArray, systemInstruction: String, tools: JsonArray): AgentTurnResult {
                seenContents.add(contents.toString())
                turn++
                return when (turn) {
                    1 -> AgentTurnResult("", toolCalls = listOf(AgentToolCall("look_at_screen", mapOf("reason" to "Xem bàn chơi"))))
                    2 -> AgentTurnResult("", toolCalls = listOf(AgentToolCall("look_at_screen", mapOf("reason" to "Xem lại"))))
                    3 -> AgentTurnResult(
                        "",
                        toolCalls = listOf(
                            AgentToolCall("drag", mapOf("x1" to 500, "y1" to 600, "x2" to 500, "y2" to 300)),
                            AgentToolCall("look_at_screen", mapOf("reason" to "Xem sau khi kéo"))
                        )
                    )
                    else -> AgentTurnResult("", toolCalls = listOf(AgentToolCall("done", mapOf("message" to "OK"))))
                }
            }
        }

        val memContext = "=== NGỮ CẢNH NGƯỜI DÙNG ===\nXưng hô là ngài như Jarvis."
        val res = AgenticToolLoop(gateway, controller, uiSettleDelayMs = 0L).run(
            userCommand = "tự chơi đi",
            sessionMemoryContext = memContext
        ) {}

        assertTrue(res is AgentStepUpdate.Completed)
        val cmdIdx = seenContents[0].indexOf("Lệnh người dùng: tự chơi đi")
        val memIdx = seenContents[0].indexOf("=== NGỮ CẢNH NGƯỜI DÙNG ===")
        assertTrue("User command must appear before memory context", cmdIdx in 0 until memIdx)
        assertEquals(3, captures)
        assertTrue("Turn 4 must receive screenshot from batched drag+look_at_screen", seenContents[3].contains("BATCH_IMG_3"))
    }
}

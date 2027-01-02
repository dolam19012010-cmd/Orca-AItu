package com.csorca.orcaaitu.domain.screenagent

import com.google.gson.JsonArray

data class AgentToolCall(
    val name: String,
    val args: Map<String, Any?>,
    val id: String? = null
)

data class AgentTurnResult(
    val text: String,
    val thought: String = "",
    val toolCalls: List<AgentToolCall> = emptyList(),
    val rawModelParts: JsonArray = JsonArray(),
    val finishReason: String? = null,
    val modelLabel: String = ""
)

data class ActionOutcome(
    val ok: Boolean,
    val message: String
)

data class ResolvedAppTarget(
    val packageName: String,
    val label: String
)

data class ScreenCaptureResult(
    val ok: Boolean,
    val message: String,
    val base64Image: String? = null,
    val mimeType: String = "image/jpeg",
    val originalWidth: Int = 0,
    val originalHeight: Int = 0,
    val encodedWidth: Int = 0,
    val encodedHeight: Int = 0,
    val byteSize: Int = 0,
    val redactedPasswordBoxes: Int = 0
)

interface ScreenController {
    fun isConnected(): Boolean
    fun captureSnapshot(): ScreenSnapshot?
    fun captureForegroundPackage(): String? = captureSnapshot()?.packageName
    suspend fun captureScreenshot(allowSensitive: Boolean = false): ScreenCaptureResult =
        ScreenCaptureResult(false, "Thiết bị chưa hỗ trợ chụp màn hình.")
    suspend fun clickNode(id: Int, allowSensitive: Boolean = false): ActionOutcome
    suspend fun tapPoint(x: Int, y: Int, allowSensitive: Boolean = false): ActionOutcome =
        ActionOutcome(false, "Không hỗ trợ chạm tọa độ.")
    suspend fun longPress(x: Int, y: Int, durationMs: Long = 650L, allowSensitive: Boolean = false): ActionOutcome =
        ActionOutcome(false, "Không hỗ trợ nhấn giữ.")
    suspend fun drag(
        x1: Int,
        y1: Int,
        x2: Int,
        y2: Int,
        durationMs: Long = 450L,
        holdBeforeDrag: Boolean = false,
        allowSensitive: Boolean = false
    ): ActionOutcome = ActionOutcome(false, "Không hỗ trợ kéo thả.")
    suspend fun typeText(id: Int, text: String, submit: Boolean = false, allowSensitive: Boolean = false): ActionOutcome
    suspend fun scroll(direction: String, allowSensitive: Boolean = false): ActionOutcome
    fun pressBack(): ActionOutcome
    fun pressHome(): ActionOutcome
    fun resolveAppTarget(appName: String): ResolvedAppTarget? = null
    fun listInstalledApps(query: String = ""): List<ResolvedAppTarget> = emptyList()
    fun openApp(appName: String): ActionOutcome
    fun openUrl(url: String): ActionOutcome = ActionOutcome(false, "Không hỗ trợ mở liên kết.")
    fun openSettings(section: String): ActionOutcome = ActionOutcome(false, "Không hỗ trợ mở trang Cài đặt.")
}

interface AituActionBridge {
    suspend fun createNote(title: String, content: String): ActionOutcome
    suspend fun setAlarm(label: String, timeHhmm: String, dateDdMmYyyy: String): ActionOutcome
}

interface AgenticLlmGateway {
    suspend fun generateTurn(
        contents: JsonArray,
        systemInstruction: String,
        tools: JsonArray
    ): AgentTurnResult
}

sealed interface AgentStepUpdate {
    data class Thinking(val step: Int, val maxSteps: Int) : AgentStepUpdate
    data class ExecutingTool(val step: Int, val maxSteps: Int, val label: String) : AgentStepUpdate
    data class AwaitingSafetyConfirm(
        val reason: String,
        val onDecision: (Boolean) -> Unit
    ) : AgentStepUpdate
    data class Completed(
        val message: String,
        val modelUsed: String,
        val executedActions: List<String> = emptyList(),
        val shouldEndSession: Boolean = false,
        val endPackageName: String = ""
    ) : AgentStepUpdate
    data class Error(val message: String) : AgentStepUpdate
    data object Cancelled : AgentStepUpdate
}

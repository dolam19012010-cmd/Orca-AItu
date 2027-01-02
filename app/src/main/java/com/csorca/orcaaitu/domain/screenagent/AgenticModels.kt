package com.csorca.orcaaitu.domain.screenagent

import com.google.gson.JsonArray

/**
 * Single tool invocation parsed from an LLM turn.
 */
data class AgentToolCall(
    val name: String,
    val args: Map<String, Any?>,
    val id: String? = null
)

/**
 * Parsed single turn response from Gemini or Cloud Proxy.
 * [rawModelParts] MUST be preserved verbatim (including `thoughtSignature`!) when
 * echoing model history back in subsequent turns of Gemini 3+/4 models.
 */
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

/**
 * Abstraction over Android AccessibilityService for deterministic JVM unit testing.
 */
interface ScreenController {
    fun isConnected(): Boolean
    fun captureSnapshot(): ScreenSnapshot?
    fun captureForegroundPackage(): String? = captureSnapshot()?.packageName
    suspend fun clickNode(id: Int, allowSensitive: Boolean = false): ActionOutcome
    suspend fun tapPoint(x: Int, y: Int, allowSensitive: Boolean = false): ActionOutcome =
        ActionOutcome(false, "Không hỗ trợ chạm tọa độ.")
    suspend fun typeText(id: Int, text: String, submit: Boolean = false, allowSensitive: Boolean = false): ActionOutcome
    suspend fun scroll(direction: String, allowSensitive: Boolean = false): ActionOutcome
    fun pressBack(): ActionOutcome
    fun pressHome(): ActionOutcome
    fun resolveAppTarget(appName: String): ResolvedAppTarget? = null
    fun listInstalledApps(query: String = ""): List<ResolvedAppTarget> = emptyList()
    fun openApp(appName: String): ActionOutcome
}

/**
 * Optional bridge allowing the screen agent to invoke OrcaAuto's local notes & alarms.
 */
interface AituActionBridge {
    suspend fun createNote(title: String, content: String): ActionOutcome
    suspend fun setAlarm(label: String, timeHhmm: String, dateDdMmYyyy: String): ActionOutcome
}

/**
 * LLM gateway interface for unit testing [AgenticToolLoop].
 */
interface AgenticLlmGateway {
    suspend fun generateTurn(
        contents: JsonArray,
        systemInstruction: String,
        tools: JsonArray
    ): AgentTurnResult
}

/**
 * Live UI events emitted by [AgenticToolLoop] to the Skydive overlay.
 */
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

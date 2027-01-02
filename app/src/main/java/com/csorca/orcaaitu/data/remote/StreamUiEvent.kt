package com.csorca.orcaaitu.data.remote

import androidx.compose.runtime.Immutable

@Immutable
sealed interface StreamUiEvent {
    data class Started(val provider: AiProviderType, val modelName: String) : StreamUiEvent

    data class ThoughtDelta(val text: String) : StreamUiEvent

    data class ContentDelta(val text: String) : StreamUiEvent

    data class SpikeDetected(
        val delayMs: Long,
        val backupProvider: String,
        val backupModel: String,
        val isInFlightReset: Boolean = false,
        val failedKeyIndex: Int = 1,
        val backupKeyIndex: Int = 2,
        val failureReason: String = "Lỗi"
    ) : StreamUiEvent

    data class Complete(
        val fullContent: String,
        val fullThought: String,
        val usedKey: ApiKeyConfig,
        val durationMs: Long
    ) : StreamUiEvent

    data class Error(val throwable: Throwable) : StreamUiEvent
}

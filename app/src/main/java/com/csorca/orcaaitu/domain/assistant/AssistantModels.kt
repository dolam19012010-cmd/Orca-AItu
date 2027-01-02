package com.csorca.orcaaitu.domain.assistant

import androidx.compose.runtime.Immutable
import com.csorca.orcaaitu.data.local.SharedNoteEntity
import com.csorca.orcaaitu.data.remote.ApiKeyConfig
import com.csorca.orcaaitu.domain.notes.NoteCatalogItem
import com.csorca.orcaaitu.domain.notes.NoteCommand
import com.csorca.orcaaitu.domain.notes.RetrievedNote

@Immutable
enum class AssistantStep {
    IDLE,
    STAGE_1_PACKING_INDEX,
    STAGE_2_ROUND_1_ROUTING,
    STAGE_3_LOCAL_RETRIEVAL,
    STAGE_4_STREAMING_ANSWER,
    STAGE_5_EXECUTING_ACTIONS,
    COMPLETED,
    ERROR
}

@Immutable
data class NoteCommandResult(
    val command: NoteCommand,
    val isSuccess: Boolean,
    val message: String,
    val targetNoteId: Long? = null,
    val payload: SharedNoteEntity? = null
)

@Immutable
data class AssistantUiState(
    val step: AssistantStep = AssistantStep.IDLE,
    val stepDescription: String = "",
    val streamedThought: String = "",
    val streamedContentClean: String = "",
    val activeUsedKey: ApiKeyConfig? = null,
    val shownNoteCards: List<SharedNoteEntity> = emptyList(),
    val executedActions: List<NoteCommandResult> = emptyList(),
    val errorMessage: String? = null
)

@Immutable
data class PackagedContext(
    val userPrompt: String,
    val catalogItems: List<NoteCatalogItem>,
    val catalogPromptSnippet: String,
    val notificationSummarySnippet: String,
    val fullOverviewPrompt: String,
    val ticketMap: Map<Int, Long> = emptyMap()
)

@Immutable
data class Round1Decision(
    val neededNoteIds: List<Long> = emptyList(),
    val senderFilter: List<String> = emptyList(),
    val reasoning: String = "",
    val rawAiResponse: String = "",
    val deleteSpamTicketIds: List<Int> = emptyList()
)

@Immutable
data class RetrievedContext(
    val retrievedNotes: List<RetrievedNote> = emptyList(),
    val relevantNotificationsSnippet: String = "",
    val assembledRound2Prompt: String = "",
    val systemInstruction: String = ""
)

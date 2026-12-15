package com.csorca.orcaaitu.domain.assistant

import android.content.Context
import android.util.Log
import com.csorca.orcaaitu.data.local.AppDatabase
import com.csorca.orcaaitu.data.local.NotificationDao
import com.csorca.orcaaitu.data.local.SharedNoteEntity
import com.csorca.orcaaitu.data.local.SmartAlarmDao
import com.csorca.orcaaitu.data.local.SmartAlarmStatus
import com.csorca.orcaaitu.data.local.SummaryDao
import com.csorca.orcaaitu.data.local.SummaryHistoryEntity
import com.csorca.orcaaitu.data.preferences.AssistantThinkingLevel
import com.csorca.orcaaitu.data.preferences.SummarySessionConfig
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.domain.LiveAiChatHelper
import com.csorca.orcaaitu.domain.ai.SequentialAiQueue
import com.csorca.orcaaitu.domain.alarm.SystemAlarmHelper
import com.csorca.orcaaitu.domain.prompt.PromptPersona
import com.csorca.orcaaitu.data.remote.ApiKeyConfig
import com.csorca.orcaaitu.data.remote.ManagedProxyClient
import com.csorca.orcaaitu.data.remote.ProxyErrorCode
import com.csorca.orcaaitu.data.remote.ProxyExecutionConfig
import com.csorca.orcaaitu.data.remote.ProxyRoundContext
import com.csorca.orcaaitu.data.remote.ProxyServiceException
import com.csorca.orcaaitu.data.remote.StreamUiEvent
import com.csorca.orcaaitu.data.remote.StreamingAiClient
import com.csorca.orcaaitu.data.remote.UniversalAiClient
import com.csorca.orcaaitu.domain.notes.CommandResult
import com.csorca.orcaaitu.domain.notes.NoteCommand
import com.csorca.orcaaitu.domain.notes.SharedNoteRepository
import com.csorca.orcaaitu.domain.notes.SharedNoteRepositoryImpl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 5-Stage Orchestrator for Assistant Interactions ("Trợ lý của trợ lý").
 *
 * Runs completely independent of SequentialAiQueue.executionMutex to guarantee
 * that user-facing chat interactions are never blocked by background notification summaries.
 *
 * STAGES:
 * 1. ContextPacker: Lightweight index packing (id, title, isPrivate, updatedAt + 24h message overview).
 *    Zero bytes of private note content are accessed or emitted.
 * 2. Round1Router: Sub-ground lightweight model call completely hidden from the UI.
 *    Parses needed noteIds and sender filters with intelligent keyword fallback.
 * 3. LocalRetriever: Retrieves local Room DB data, strictly enforcing Sealed Pointer
 *    (0 byte egress for private notes).
 * 4. StreamingAiClient: Round 2 model streams answer directly to UI with real-time command tag stripping.
 * 5. Post-Processing: Background execution of note commands (SHOW_NOTE, CREATE, APPEND, UPDATE, DELETE).
 *    Strictly rejects UPDATE/DELETE on private notes via repository security checks.
 */
class AssistantPipeline(
    private val context: Context? = null,
    private val noteRepository: SharedNoteRepository,
    private val streamingAiClient: StreamingAiClient = StreamingAiClient(),
    private val universalAiClient: UniversalAiClient = UniversalAiClient(),
    private val contextPacker: ContextPacker,
    private val round1Router: Round1Router = Round1Router(universalAiClient),
    private val localRetriever: LocalRetriever,
    private val notificationDao: NotificationDao? = null,
    private val summaryDao: SummaryDao? = null,
    private val smartAlarmDao: SmartAlarmDao? = null,
    private val keyPoolProvider: () -> List<ApiKeyConfig>,
    private val thinkingLevelProvider: (() -> AssistantThinkingLevel)? = null,
    private val personaProvider: (() -> PromptPersona)? = null,
    private val sessionProvider: (() -> String)? = null,
    private val proxyModeProvider: (() -> Boolean)? = null,
    private val proxyConfigProvider: (() -> ProxyExecutionConfig?)? = null,
    private val managedProxyClient: ManagedProxyClient = ManagedProxyClient()
) {

    private val activeNotificationDao: NotificationDao?
        get() = notificationDao ?: localRetriever.notificationDao

    private val activeSmartAlarmDao: SmartAlarmDao?
        get() = smartAlarmDao ?: localRetriever.smartAlarmDao ?: (context?.let {
            try {
                AppDatabase.getDatabase(it).smartAlarmDao()
            } catch (e: Throwable) {
                null
            }
        })

    private val activeSummaryDao: SummaryDao?
        get() = summaryDao ?: (context?.let {
            try {
                AppDatabase.getDatabase(it).summaryDao()
            } catch (e: Throwable) {
                null
            }
        })

    companion object {
        private const val TAG = "AssistantPipeline"

        /**
         * Convenience factory using Android Context and Room DB singleton.
         */
        fun create(context: Context): AssistantPipeline {
            val db = AppDatabase.getDatabase(context)
            val noteRepo = SharedNoteRepositoryImpl(db.sharedNoteDao())
            val notifDao = db.notificationDao()
            val summaryDao = db.summaryDao()
            val smartAlarmDao = db.smartAlarmDao()
            val userPrefs = UserPreferences.getInstance(context)

            val universalClient = UniversalAiClient()
            val streamingClient = StreamingAiClient()

            val packer = ContextPacker(noteRepo, notifDao)
            val router = Round1Router(universalClient)
            val retriever = LocalRetriever(noteRepo, notifDao, smartAlarmDao)

            return AssistantPipeline(
                context = context,
                noteRepository = noteRepo,
                streamingAiClient = streamingClient,
                universalAiClient = universalClient,
                contextPacker = packer,
                round1Router = router,
                localRetriever = retriever,
                notificationDao = notifDao,
                summaryDao = summaryDao,
                smartAlarmDao = smartAlarmDao,
                keyPoolProvider = { userPrefs.getKeyPool() },
                thinkingLevelProvider = { userPrefs.getAssistantThinkingLevel() },
                personaProvider = { userPrefs.getPromptPersona() },
                sessionProvider = { userPrefs.getSelectedSessionId() },
                proxyModeProvider = { userPrefs.isManagedCodeMode() },
                proxyConfigProvider = { userPrefs.getProxyExecutionConfig() }
            )
        }

        /**
         * Static helper matching PROJECT.md interface contract:
         * AssistantPipeline.askStreaming(userPrompt: String, context: Context, sessionId: String? = null): Flow<AssistantUiState>
         */
        fun askStreaming(userPrompt: String, context: Context, sessionId: String? = null): Flow<AssistantUiState> {
            return create(context).askStreaming(userPrompt, sessionId)
        }

        fun askStreaming(userPrompt: String, context: Context, sessionId: Long?): Flow<AssistantUiState> {
            return create(context).askStreaming(userPrompt, sessionId?.toString())
        }
    }

    /**
     * Long-based overload for backward/numeric compatibility.
     */
    fun askStreaming(userPrompt: String, sessionId: Long?): Flow<AssistantUiState> =
        askStreaming(userPrompt, sessionId?.toString())

    /**
     * Executes the 5-stage pipeline as an asynchronous Flow.
     * Guarantees clean cancellation when the user dismisses the chat sheet.
     */
    fun askStreaming(userPrompt: String, sessionId: String? = null): Flow<AssistantUiState> = flow {
        if (userPrompt.isBlank()) {
            emit(
                AssistantUiState(
                    step = AssistantStep.ERROR,
                    errorMessage = "Yêu cầu của bạn không được để trống."
                )
            )
            return@flow
        }

        val isManagedCodeMode = proxyModeProvider?.invoke() == true
        val proxyConfig = if (isManagedCodeMode) proxyConfigProvider?.invoke() else null
        if (isManagedCodeMode && proxyConfig == null) {
            emit(
                AssistantUiState(
                    step = AssistantStep.ERROR,
                    errorMessage = ProxyServiceException(
                        errorCode = ProxyErrorCode.ACCESS_CODE_REQUIRED,
                        httpStatus = 403,
                        serverMessage = "Chưa nhập Mã truy cập Key sẵn! Vui lòng vào Cài đặt để nhập Code."
                    ).message
                )
            )
            return@flow
        }

        val keyPool = if (!isManagedCodeMode) {
            keyPoolProvider().filter { it.isEnabled && it.rawKey.isNotBlank() }
        } else {
            emptyList()
        }
        if (!isManagedCodeMode && keyPool.isEmpty()) {
            emit(
                AssistantUiState(
                    step = AssistantStep.ERROR,
                    errorMessage = "Chưa cấu hình API Key nào! Vui lòng vào Cài đặt để thêm API Key."
                )
            )
            return@flow
        }
        val proxyRoundContext = if (proxyConfig != null) ProxyRoundContext() else null

        try {
            val userPrefs = context?.let {
                try {
                    UserPreferences.getInstance(it)
                } catch (e: Throwable) {
                    null
                }
            }
            val targetSessionId = sessionId
                ?: sessionProvider?.invoke()
                ?: userPrefs?.getSelectedSessionId()
                ?: SummarySessionConfig.MAIN_SESSION_ID

            val sessions = userPrefs?.loadSessions() ?: userPrefs?.sessionsFlow?.value ?: emptyList()
            val currentSession = sessions.find { it.id == targetSessionId }
            val timezoneId = userPrefs?.getUserTimezone() ?: "Asia/Ho_Chi_Minh"
            val effectiveLanguage = when (currentSession?.safeAiLanguage) {
                "vi" -> com.csorca.orcaaitu.ui.locale.AppLanguage.VIETNAMESE
                "en" -> com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH
                else -> userPrefs?.getEffectiveAiLanguage() ?: com.csorca.orcaaitu.ui.locale.AppLanguage.VIETNAMESE
            }
            val customFixedContext = currentSession?.customFixedContext?.takeIf { it.isNotBlank() }
                ?: userPrefs?.getCustomFixedContext().orEmpty()
            val recentContextualMemory = if (userPrefs == null || userPrefs.isContextualMemoryRollupEnabled()) {
                try {
                    val recent = context?.let { AppDatabase.getDatabase(it).dailyMemoryDao().getRecentDailyMemories(limit = 1).firstOrNull() }
                    if (recent != null && recent.condensedMemory.isNotBlank()) "[${recent.dateString}]\n${recent.condensedMemory}" else ""
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Throwable) {
                    ""
                }
            } else ""

            val activeKeyPool = if (currentSession != null) {
                SequentialAiQueue.resolveKeysForSession(currentSession, keyPool).ifEmpty { keyPool }
            } else {
                keyPool
            }

            // =========================================================================
            // GIAI ĐOẠN 1: Đóng gói mục lục nhẹ (ContextPacker)
            // =========================================================================
            emit(
                AssistantUiState(
                    step = AssistantStep.STAGE_1_PACKING_INDEX,
                    stepDescription = "Đang tìm thông tin liên quan..."
                )
            )
            val packagedContext = contextPacker.pack(
                userPrompt = userPrompt,
                timezoneId = timezoneId,
                language = effectiveLanguage
            )

            // =========================================================================
            // GIAI ĐOẠN 2: Điều hướng ngầm Vòng 1 (Round1Router)
            // =========================================================================
            emit(
                AssistantUiState(
                    step = AssistantStep.STAGE_2_ROUND_1_ROUTING,
                    stepDescription = "Đang lọc ghi chú và tin nhắn..."
                )
            )
            val routerDecision = round1Router.routeWithProxy(
                userPrompt = userPrompt,
                packagedContext = packagedContext,
                keyPool = activeKeyPool,
                proxyConfig = proxyConfig,
                proxyRoundContext = proxyRoundContext
            )

            // =========================================================================
            // Xử lý xóa tin nhắn rác (Spam Deletion) phát hiện từ Vòng 1
            // =========================================================================
            val deleteSpamTickets = routerDecision.deleteSpamTicketIds
            val realIdsToDelete = if (deleteSpamTickets.isNotEmpty()) {
                deleteSpamTickets.mapNotNull { packagedContext.ticketMap[it] }.distinct()
            } else {
                emptyList()
            }

            if (realIdsToDelete.isNotEmpty()) {
                try {
                    activeNotificationDao?.deleteByIds(realIdsToDelete)
                    Log.i(TAG, "Đã xóa ${realIdsToDelete.size} tin nhắn rác khỏi Room DB: $realIdsToDelete")
                } catch (e: Exception) {
                    Log.w(TAG, "Lỗi khi xóa tin nhắn rác $realIdsToDelete: ${e.message}")
                }
            }

            // =========================================================================
            // GIAI ĐOẠN 3: Truy xuất Room DB & Thực thi Sealed Pointer (LocalRetriever)
            // =========================================================================
            emit(
                AssistantUiState(
                    step = AssistantStep.STAGE_3_LOCAL_RETRIEVAL,
                    stepDescription = "Đang mở dữ liệu trên máy..."
                )
            )

            val sessionName = currentSession?.name
                ?: if (targetSessionId == SummarySessionConfig.MAIN_SESSION_ID) "Phiên chính" else targetSessionId
            val sessionInfoStr = currentSession?.let {
                "Tên phiên: ${it.name} (${it.iconEmoji})" + if (it.customInstruction.isNotBlank()) " | Chỉ thị riêng: ${it.customInstruction}" else ""
            } ?: "Tên phiên: $sessionName"

            val currentPersona = personaProvider?.invoke()
                ?: currentSession?.promptPersonaId?.takeIf { it.isNotBlank() }?.let { PromptPersona.fromId(it) }
                ?: userPrefs?.getPromptPersona()
                ?: PromptPersona.GENTLE_ASSISTANT

            val activeAlarms = try {
                activeSmartAlarmDao?.getActiveAlarms() ?: emptyList()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Không thể lấy danh sách active alarms: ${e.message}")
                emptyList()
            }
            val cancelledTasks = try {
                activeSmartAlarmDao?.let {
                    SystemAlarmHelper.filterRecentByStatus(
                        it.getCancelledAlarms(),
                        SmartAlarmStatus.CANCELLED,
                        SystemAlarmHelper.AI_RESOLVED_RETENTION_MS
                    )
                } ?: emptyList()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            val completedTasks = try {
                activeSmartAlarmDao?.let {
                    SystemAlarmHelper.filterRecentByStatus(
                        it.getCompletedAlarms(),
                        SmartAlarmStatus.COMPLETED,
                        SystemAlarmHelper.AI_RESOLVED_RETENTION_MS
                    )
                } ?: emptyList()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }

            val rawPreviousSummary = try {
                activeSummaryDao?.getLatestSummaryForSession(targetSessionId)?.summaryContent
                    ?: if (targetSessionId == SummarySessionConfig.MAIN_SESSION_ID) activeSummaryDao?.getLatestSummary()?.summaryContent else null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Không thể lấy tóm tắt phiên trước: ${e.message}")
                null
            }
            val previousSummary = if (!rawPreviousSummary.isNullOrBlank() && (cancelledTasks.isNotEmpty() || completedTasks.isNotEmpty())) {
                LiveAiChatHelper.tagResolvedTasksInSummary(rawPreviousSummary, cancelledTasks, completedTasks)
            } else {
                rawPreviousSummary
            }

            val retrievedContext = localRetriever.retrieve(
                userPrompt = userPrompt,
                decision = routerDecision,
                excludedNotificationIds = realIdsToDelete.toSet(),
                persona = currentPersona,
                activeAlarms = activeAlarms,
                previousSummary = previousSummary,
                sessionInfo = sessionInfoStr,
                session = currentSession,
                timezoneId = timezoneId,
                language = effectiveLanguage,
                customFixedContext = customFixedContext,
                recentContextualMemory = recentContextualMemory,
                cancelledTasks = cancelledTasks,
                completedTasks = completedTasks
            )

            // =========================================================================
            // GIAI ĐOẠN 4: Vòng 2 Stream qua SSE ra UI (StreamingAiClient)
            // =========================================================================
            emit(
                AssistantUiState(
                    step = AssistantStep.STAGE_4_STREAMING_ANSWER,
                    stepDescription = "Đang tạo câu trả lời..."
                )
            )

            val rawContentAcc = StringBuilder()
            val rawThoughtAcc = StringBuilder()
            var activeUsedKey: ApiKeyConfig? = null

            val thinkingLevel = thinkingLevelProvider?.invoke()
                ?: context?.let {
                    try {
                        UserPreferences.getInstance(it).getAssistantThinkingLevel()
                    } catch (e: Throwable) {
                        AssistantThinkingLevel.BALANCED
                    }
                }
                ?: AssistantThinkingLevel.BALANCED

            val streamFlow = if (proxyConfig != null) {
                val (turnId, round) = proxyRoundContext?.resolveRound2Args()
                    ?: (java.util.UUID.randomUUID().toString() to "direct")
                managedProxyClient.streamChat(
                    config = proxyConfig,
                    prompt = retrievedContext.assembledRound2Prompt,
                    systemInstruction = retrievedContext.systemInstruction,
                    thinkingLevel = thinkingLevel,
                    turnId = turnId,
                    round = round
                )
            } else {
                streamingAiClient.streamWithSpikeRacing(
                    keyPool = activeKeyPool,
                    prompt = retrievedContext.assembledRound2Prompt,
                    systemInstruction = retrievedContext.systemInstruction,
                    thinkingLevel = thinkingLevel
                )
            }

            streamFlow.collect { event ->
                when (event) {
                    is StreamUiEvent.Started -> {
                        emit(
                            AssistantUiState(
                                step = AssistantStep.STAGE_4_STREAMING_ANSWER,
                                stepDescription = "Đang kết nối trợ lý...",
                                streamedThought = rawThoughtAcc.toString(),
                                streamedContentClean = CommandStripper.cleanLive(rawContentAcc.toString()),
                                activeUsedKey = activeUsedKey
                            )
                        )
                    }

                    is StreamUiEvent.ThoughtDelta -> {
                        rawThoughtAcc.append(event.text)
                        emit(
                            AssistantUiState(
                                step = AssistantStep.STAGE_4_STREAMING_ANSWER,
                                stepDescription = "Đang suy nghĩ...",
                                streamedThought = rawThoughtAcc.toString(),
                                streamedContentClean = CommandStripper.cleanLive(rawContentAcc.toString()),
                                activeUsedKey = activeUsedKey
                            )
                        )
                    }

                    is StreamUiEvent.ContentDelta -> {
                        rawContentAcc.append(event.text)
                        val cleanDisplay = CommandStripper.cleanLive(rawContentAcc.toString())
                        emit(
                            AssistantUiState(
                                step = AssistantStep.STAGE_4_STREAMING_ANSWER,
                                stepDescription = "Đang trả lời...",
                                streamedThought = rawThoughtAcc.toString(),
                                streamedContentClean = cleanDisplay,
                                activeUsedKey = activeUsedKey
                            )
                        )
                    }

                    is StreamUiEvent.SpikeDetected -> {
                        if (event.isInFlightReset) {
                            rawContentAcc.setLength(0)
                            rawThoughtAcc.setLength(0)
                        }
                        emit(
                            AssistantUiState(
                                step = AssistantStep.STAGE_4_STREAMING_ANSWER,
                                stepDescription = if (event.isInFlightReset) {
                                    "Kênh chính bị gián đoạn, đang chuyển sang kênh dự phòng..."
                                } else {
                                    "Mạng hơi chậm, đang chuyển sang kênh dự phòng..."
                                },
                                streamedThought = rawThoughtAcc.toString(),
                                streamedContentClean = CommandStripper.cleanLive(rawContentAcc.toString()),
                                activeUsedKey = activeUsedKey
                            )
                        )
                    }

                    is StreamUiEvent.Complete -> {
                        activeUsedKey = event.usedKey
                    }

                    is StreamUiEvent.Error -> {
                        throw event.throwable
                    }
                }
            }

            // Final clean text without any trailing partial command syntax
            val finalCleanContent = CommandStripper.cleanFinal(rawContentAcc.toString())

            // =========================================================================
            // GIAI ĐOẠN 5: Hậu kỳ thực thi lệnh ghi chú (Post-processing)
            // =========================================================================
            emit(
                AssistantUiState(
                    step = AssistantStep.STAGE_5_EXECUTING_ACTIONS,
                    stepDescription = "Đang hoàn tất cập nhật ghi chú...",
                    streamedThought = rawThoughtAcc.toString(),
                    streamedContentClean = finalCleanContent,
                    activeUsedKey = activeUsedKey
                )
            )

            val commands = CommandStripper.extractCommands(rawContentAcc.toString())
            val executedResults = mutableListOf<NoteCommandResult>()
            val shownCards = mutableListOf<SharedNoteEntity>()

            // Execute each command exactly once in background
            for (cmd in commands) {
                try {
                    val result = noteRepository.executeAiCommand(cmd)
                    when (result) {
                        is CommandResult.Success -> {
                            executedResults.add(
                                NoteCommandResult(
                                    command = cmd,
                                    isSuccess = true,
                                    message = result.message,
                                    targetNoteId = result.affectedNoteId,
                                    payload = result.payload
                                )
                            )
                            if (result.payload != null) {
                                // Add to cards if SHOW_NOTE or CREATE
                                val existingIndex = shownCards.indexOfFirst { it.id == result.payload.id }
                                if (existingIndex >= 0) {
                                    shownCards[existingIndex] = result.payload
                                } else {
                                    shownCards.add(result.payload)
                                }
                            }
                        }

                        is CommandResult.Failure -> {
                            executedResults.add(
                                NoteCommandResult(
                                    command = cmd,
                                    isSuccess = false,
                                    message = result.errorMessage,
                                    targetNoteId = when (cmd) {
                                        is NoteCommand.Show -> cmd.noteId
                                        is NoteCommand.Append -> cmd.noteId
                                        is NoteCommand.Update -> cmd.noteId
                                        is NoteCommand.Delete -> cmd.noteId
                                        is NoteCommand.Create -> null
                                    }
                                )
                            )
                        }

                        is CommandResult.SecurityViolation -> {
                            Log.w(TAG, "Security violation during command execution: ${result.violationReason}")
                            executedResults.add(
                                NoteCommandResult(
                                    command = cmd,
                                    isSuccess = false,
                                    message = result.violationReason,
                                    targetNoteId = when (cmd) {
                                        is NoteCommand.Show -> cmd.noteId
                                        is NoteCommand.Append -> cmd.noteId
                                        is NoteCommand.Update -> cmd.noteId
                                        is NoteCommand.Delete -> cmd.noteId
                                        is NoteCommand.Create -> null
                                    }
                                )
                            )
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    Log.e(TAG, "Error executing command $cmd: ${t.message}", t)
                    executedResults.add(
                        NoteCommandResult(
                            command = cmd,
                            isSuccess = false,
                            message = t.message ?: "Lỗi thực thi lệnh"
                        )
                    )
                }
            }

            // =========================================================================
            // HOÀN TẤT
            // =========================================================================
            emit(
                AssistantUiState(
                    step = AssistantStep.COMPLETED,
                    stepDescription = "Hoàn tất",
                    streamedThought = rawThoughtAcc.toString(),
                    streamedContentClean = finalCleanContent,
                    activeUsedKey = activeUsedKey,
                    shownNoteCards = shownCards.distinctBy { it.id },
                    executedActions = executedResults,
                    errorMessage = null
                )
            )

            // Tự động lưu lịch sử phiên tương tác vào Tóm Tắt Ca để người dùng xem lại được trong Trí Nhớ AI
            // Do NOT insert ad-hoc conversational chat responses into summary_history as fake ca summaries.
            // Summary history is strictly reserved for authoritative session summaries produced by LiveAiChatHelper.
            Log.d(TAG, "AssistantPipeline streaming completed successfully without polluting summary_history.")

        } catch (e: CancellationException) {
            Log.i(TAG, "AssistantPipeline coroutine cancelled cleanly.")
            throw e
        } catch (t: Throwable) {
            Log.e(TAG, "AssistantPipeline execution failed: ${t.message}", t)
            emit(
                AssistantUiState(
                    step = AssistantStep.ERROR,
                    stepDescription = "Đã xảy ra lỗi",
                    errorMessage = t.message ?: "Đã xảy ra sự cố trong quá trình xử lý câu hỏi."
                )
            )
        }
    }
}

/**
 * CommandStripper:
 * Responsible for live real-time command stripping, final text cleaning,
 * and robust extraction of note command tags.
 */
object CommandStripper {

    // Regex for fully closed commands: [SHOW_NOTE:1], [CREATE:t:c], [APPEND:1:t], [UPDATE:1:t], [DELETE:1], [DELETE_MSG:1]
    private val completedCommandRegex = Regex(
        """\[(SHOW_NOTE|CREATE|APPEND|UPDATE|DELETE|DELETE_MSG)\s*[:|](.*?)\]""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )

    // Regex for pending/partial command tag or dangling '[' at the tail of a streaming string
    private val pendingTailCommandRegex = Regex(
        """\[\s*(?:$|(?:SHOW_NOTE|CREATE|APPEND|UPDATE|DELETE|DELETE_MSG|SHOW|CREA|APP|UPD|DEL|[SCAUD])[^\]]*$)""",
        RegexOption.IGNORE_CASE
    )

    // Regex for completed ChatRefId tag: [#z4k9m]
    private val completedChatRefRegex = Regex("""\[#[ztmo][0-9a-z]{4}\]""", RegexOption.IGNORE_CASE)

    // Regex for pending/partial ChatRefId at the tail of a streaming string: [# or [#z or [#z4k9m
    private val pendingTailChatRefRegex = Regex("""\[#(?:[ztmo][0-9a-z]{0,4})?$""", RegexOption.IGNORE_CASE)
    private val MULTI_NEWLINE_REGEX = Regex("""\n{3,}""")
    private val DIGITS_REGEX = Regex("""\d+""")

    /**
     * Strips fully completed command tags AND temporarily suppresses unclosed trailing command tags
     * so that raw syntax does not flicker on the UI while being streamed.
     */
    fun cleanLive(raw: String): String {
        if (raw.isBlank()) return ""
        // 1. Strip completed command tags and completed chat ref IDs
        var stripped = completedCommandRegex.replace(raw, "")
        stripped = completedChatRefRegex.replace(stripped, "")
        // 2. Suppress unclosed trailing command prefix (including dangling '[') and partial chat refs
        val cleanTail = pendingTailCommandRegex.replace(stripped, "")
        return pendingTailChatRefRegex.replace(cleanTail, "").trimEnd()
    }

    /**
     * Strips all completed command tags from final completed text, normalizing excessive whitespace.
     * Also cleans any dangling incomplete command tags if stream was cut off.
     */
    fun cleanFinal(raw: String): String {
        if (raw.isBlank()) return ""
        var stripped = completedCommandRegex.replace(raw, "")
        stripped = completedChatRefRegex.replace(stripped, "")
        val cleanTail = pendingTailCommandRegex.replace(stripped, "")
        val cleanRefTail = pendingTailChatRefRegex.replace(cleanTail, "")
        return cleanRefTail.replace(MULTI_NEWLINE_REGEX, "\n\n").trim()
    }

    /**
     * Extracts structured [NoteCommand] list from raw model output.
     */
    fun extractCommands(raw: String): List<NoteCommand> {
        if (raw.isBlank()) return emptyList()
        val commands = mutableListOf<NoteCommand>()

        for (match in completedCommandRegex.findAll(raw)) {
            val verb = match.groupValues[1].uppercase().trim()
            val body = match.groupValues[2].trim()

            when (verb) {
                "SHOW_NOTE" -> {
                    val id = body.toLongOrNull() ?: extractFirstLong(body)
                    if (id != null) {
                        commands.add(NoteCommand.Show(id))
                    }
                }

                "CREATE" -> {
                    val parsed = parseCreateParameters(body)
                    if (parsed != null) {
                        commands.add(parsed)
                    }
                }

                "APPEND" -> {
                    val parsed = parseAppendParameters(body)
                    if (parsed != null) {
                        commands.add(parsed)
                    }
                }

                "UPDATE" -> {
                    val parsed = parseUpdateParameters(body)
                    if (parsed != null) {
                        commands.add(parsed)
                    }
                }

                "DELETE" -> {
                    val id = body.toLongOrNull() ?: extractFirstLong(body)
                    if (id != null) {
                        commands.add(NoteCommand.Delete(id))
                    }
                }
            }
        }

        return commands
    }

    private fun extractFirstLong(text: String): Long? {
        val match = DIGITS_REGEX.find(text)
        return match?.value?.toLongOrNull()
    }

    private fun parseCreateParameters(body: String): NoteCommand.Create? {
        if (body.isBlank()) return null

        // 1. Prioritize '|' delimiter with limit = 3
        if (body.contains('|')) {
            val parts = body.split('|', limit = 3)
            if (parts.size < 2) return null

            val title = parts[0].trim()
            if (title.isBlank()) return null

            var content: String
            var isPrivate = false

            if (parts.size == 3) {
                val potentialPrivacy = parts[2].trim().lowercase()
                when (potentialPrivacy) {
                    "true", "private", "riêng tư", "rieng tu", "bí mật", "bi mat" -> {
                        isPrivate = true
                        content = parts[1].trim()
                    }
                    "false", "public", "thường", "thuong", "công khai", "cong khai" -> {
                        isPrivate = false
                        content = parts[1].trim()
                    }
                    else -> {
                        isPrivate = false
                        content = "${parts[1]}|${parts[2]}".trim()
                    }
                }
            } else {
                content = parts[1].trim()
                isPrivate = false
            }

            return NoteCommand.Create(
                title = title,
                content = content,
                isPrivate = isPrivate
            )
        }

        // 2. Backward compatibility fallback for ':' delimiter
        val firstSplitIndex = body.indexOf(':')
        if (firstSplitIndex == -1) return null

        val title = body.substring(0, firstSplitIndex).trim()
        val remainder = body.substring(firstSplitIndex + 1).trim()
        if (title.isBlank()) return null

        val secondSplitIndex = remainder.lastIndexOf(':')
        var content = remainder
        var isPrivate = false

        if (secondSplitIndex != -1) {
            val potentialPrivacy = remainder.substring(secondSplitIndex + 1).trim().lowercase()
            if (potentialPrivacy in setOf("true", "private", "riêng tư", "rieng tu", "bí mật", "bi mat")) {
                isPrivate = true
                content = remainder.substring(0, secondSplitIndex).trim()
            } else if (potentialPrivacy in setOf("false", "public", "thường", "thuong", "công khai", "cong khai")) {
                isPrivate = false
                content = remainder.substring(0, secondSplitIndex).trim()
            }
        }

        return NoteCommand.Create(
            title = title,
            content = content,
            isPrivate = isPrivate
        )
    }

    private fun parseAppendParameters(body: String): NoteCommand.Append? {
        if (body.isBlank()) return null

        // 1. Prioritize '|' delimiter with limit = 2
        if (body.contains('|')) {
            val parts = body.split('|', limit = 2)
            if (parts.size < 2) return null
            val idStr = parts[0].trim()
            val textToAppend = parts[1].trim()
            val id = idStr.toLongOrNull() ?: extractFirstLong(idStr) ?: return null
            if (textToAppend.isBlank()) return null
            return NoteCommand.Append(id, textToAppend)
        }

        // 2. Backward compatibility fallback for ':' delimiter
        val splitIndex = body.indexOf(':')
        if (splitIndex == -1) return null

        val idStr = body.substring(0, splitIndex).trim()
        val textToAppend = body.substring(splitIndex + 1).trim()
        val id = idStr.toLongOrNull() ?: extractFirstLong(idStr) ?: return null

        if (textToAppend.isBlank()) return null
        return NoteCommand.Append(id, textToAppend)
    }

    private fun parseUpdateParameters(body: String): NoteCommand.Update? {
        if (body.isBlank()) return null

        // 1. Prioritize '|' delimiter with limit = 2
        if (body.contains('|')) {
            val parts = body.split('|', limit = 2)
            if (parts.size < 2) return null
            val idStr = parts[0].trim()
            val newContent = parts[1].trim()
            val id = idStr.toLongOrNull() ?: extractFirstLong(idStr) ?: return null
            return NoteCommand.Update(id, newContent)
        }

        // 2. Backward compatibility fallback for ':' delimiter
        val splitIndex = body.indexOf(':')
        if (splitIndex == -1) return null

        val idStr = body.substring(0, splitIndex).trim()
        val newContent = body.substring(splitIndex + 1).trim()
        val id = idStr.toLongOrNull() ?: extractFirstLong(idStr) ?: return null

        return NoteCommand.Update(id, newContent)
    }
}

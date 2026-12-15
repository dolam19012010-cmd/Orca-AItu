package com.csorca.orcaaitu.domain

import android.content.Context
import android.util.Log
import com.csorca.orcaaitu.data.local.AppDatabase
import com.csorca.orcaaitu.data.local.SharedNoteEntity
import com.csorca.orcaaitu.data.local.SummaryHistoryEntity
import com.csorca.orcaaitu.data.local.getBestSummaryForSession
import com.csorca.orcaaitu.data.preferences.SummarySessionConfig
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.data.remote.ApiKeyConfig
import com.csorca.orcaaitu.data.remote.ProxyErrorCode
import com.csorca.orcaaitu.data.remote.ProxyRoundContext
import com.csorca.orcaaitu.data.remote.ProxyServiceException
import com.csorca.orcaaitu.data.remote.UniversalAiClient
import com.csorca.orcaaitu.domain.ai.SequentialAiQueue
import com.csorca.orcaaitu.domain.alarm.SystemAlarmHelper
import com.csorca.orcaaitu.domain.assistant.CommandStripper
import com.csorca.orcaaitu.domain.assistant.ContextPacker
import com.csorca.orcaaitu.domain.assistant.LocalRetriever
import com.csorca.orcaaitu.domain.assistant.Round1Router
import com.csorca.orcaaitu.domain.assistant.SessionSummaryIntentDetector
import com.csorca.orcaaitu.domain.filter.SessionMessageFilter
import com.csorca.orcaaitu.domain.filter.SummaryParser
import com.csorca.orcaaitu.domain.notes.CommandResult
import com.csorca.orcaaitu.domain.notes.NoteCommand
import com.csorca.orcaaitu.domain.notes.SharedNoteRepositoryImpl
import com.csorca.orcaaitu.domain.prompt.GeminiPromptBuilder
import com.csorca.orcaaitu.domain.prompt.PromptPersona
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Result data class for session summarization containing:
 * - summaryContent: clean 2-part summary text
 * - usedKey: API key used by the LLM
 * - shownCards: list of note cards to display on UI (from SHOW_NOTE / CREATE / referenced notes)
 */
data class SessionSummaryResult(
    val summaryContent: String,
    val usedKey: ApiKeyConfig,
    val shownCards: List<SharedNoteEntity> = emptyList()
) {
    fun toTriple(): Triple<String, ApiKeyConfig, List<SharedNoteEntity>> =
        Triple(summaryContent, usedKey, shownCards)
}

/**
 * UI-independent live state for in-app session summarization launched from [HistoryScreen].
 * Survives tab switches, navigation, and app backgrounding until completed, failed, or user-stopped.
 */
data class InAppSessionRunState(
    val isRunning: Boolean = false,
    val sessionId: String = "",
    val sessionName: String = "",
    val prompt: String = "",
    val statusText: String = "",
    val livePreview: String = "",
    val errorMessage: String? = null,
    val rawQuery: String = ""
)

object LiveAiChatHelper {

    private const val TAG = "LiveAiChatHelper"
    private const val IN_APP_PRE_TOKEN_TIMEOUT_MS = 175_000L
    private const val IN_APP_MID_STREAM_STALL_MS = 35_000L
    private const val IN_APP_GLOBAL_CEILING_MS = 240_000L

    private val inAppScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inAppRunLock = Any()
    private val inAppRunSequence = AtomicLong(0L)
    private val isInAppUserCancelled = AtomicBoolean(false)
    private var activeInAppJob: Job? = null
    private var activeInAppWatchdogJob: Job? = null
    private val _inAppRunState = MutableStateFlow(InAppSessionRunState())
    val inAppRunState: StateFlow<InAppSessionRunState> = _inAppRunState.asStateFlow()

    private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM", Locale.getDefault())
    private val TIME_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm - dd/MM", Locale.getDefault())
    private val NUMBERED_BULLET_LINE_REGEX = Regex("""^\d+\..*""")
    private val TASK_PREFIX_STRIP_REGEX = Regex("""^[\-*•\d.]+\s*""")
    private val CHECKBOX_STRIP_REGEX = Regex("""^\[[ xX]?\]\s*""")
    private val MARKDOWN_CHAR_STRIP_REGEX = Regex("""[*_`~]""")
    private val TASK_TIME_SUFFIX_REGEX = Regex("""\s*\((?:[Hh]ạn|[Mm]ục tiêu|[Tt]hời gian):[^)]+\)""")

    fun isMissingKeyOrCodeError(msg: String?): Boolean {
        val lower = msg?.lowercase().orEmpty()
        if (lower.isBlank()) return false
        return lower.contains("api key") ||
            lower.contains("mã truy cập") ||
            lower.contains("key sẵn") ||
            lower.contains("access code") ||
            lower.contains("cài đặt")
    }

    /**
     * Executes an instant on-demand AI call from the Chat Bubble for the active session.
     * Combines user's direct question/instruction with latest message context and persona.
     * Supports optional [onTokenDelta] streaming callback for real-time word-by-word token delivery.
     */
    suspend fun sendUserPrompt(
        context: Context,
        userQuery: String,
        onTokenDelta: ((String) -> Unit)? = null
    ): Result<SessionSummaryResult> = withContext(Dispatchers.IO) {
        val prefs = UserPreferences.getInstance(context)
        val session = prefs.getSelectedSession()
        summarizeSession(context, session, userQuery, onTokenDelta)
    }

    /**
     * Launches an in-app session summarization on an application-level scope so it continues
     * running in the background across tab switches and app backgrounding until completed, failed,
     * timed out, or explicitly stopped by the user.
     */
    fun startInAppSessionRun(
        context: Context,
        session: SummarySessionConfig,
        query: String,
        isEnglish: Boolean = false
    ): Boolean {
        val trimmed = query.trim()
        val appContext = context.applicationContext

        synchronized(inAppRunLock) {
            if (activeInAppJob?.isActive == true) {
                return false
            }

            val myRunId = inAppRunSequence.incrementAndGet()
            isInAppUserCancelled.set(false)
            val isWatchdogTimedOut = AtomicBoolean(false)
            val watchdogErrorMsg = AtomicReference<String?>(null)
            val isStreamActive = AtomicBoolean(true)
            val startedAtMs = System.currentTimeMillis()
            val lastActivityAtMs = AtomicLong(startedAtMs)
            val hasReceivedFirstToken = AtomicBoolean(false)
            val lastTokenAtMs = AtomicLong(0L)
            val lastEmitMs = AtomicLong(0L)
            val bufferLock = Any()
            val liveBuffer = StringBuilder()
            val throttleJobRef = AtomicReference<Job?>(null)

            fun buildCleanPreview(): String {
                val raw = synchronized(bufferLock) { liveBuffer.toString() }
                val liveSnippet = SummaryParser.extractLiveAdvicePreview(raw, isEnglish = isEnglish)
                return CommandStripper.cleanLive(liveSnippet)
            }

            _inAppRunState.value = InAppSessionRunState(
                isRunning = true,
                sessionId = session.id,
                sessionName = session.name,
                prompt = trimmed.ifBlank { if (isEnglish) "Session summary" else "Tóm tắt phiên" },
                statusText = if (isEnglish) "Analyzing '${session.name}'..." else "🔍 Đang phân tích phiên '${session.name}'...",
                rawQuery = trimmed
            )

            activeInAppWatchdogJob = inAppScope.launch {
                while (isActive && isStreamActive.get() && inAppRunSequence.get() == myRunId) {
                    delay(1000L)
                    if (!isStreamActive.get() || inAppRunSequence.get() != myRunId) break
                    val now = System.currentTimeMillis()
                    val reason = when {
                        now - startedAtMs >= IN_APP_GLOBAL_CEILING_MS ->
                            if (isEnglish) "Request timed out (>240s). Tap Retry." else "Yêu cầu vượt quá thời gian (240s). Bấm Thử lại."
                        hasReceivedFirstToken.get() && lastTokenAtMs.get() > 0L && (now - lastTokenAtMs.get() >= IN_APP_MID_STREAM_STALL_MS) ->
                            if (isEnglish) "AI stream stalled (>35s). Tap Retry." else "Luồng phản hồi bị đứng (>35s). Bấm Thử lại."
                        !hasReceivedFirstToken.get() && (now - lastActivityAtMs.get() >= IN_APP_PRE_TOKEN_TIMEOUT_MS) ->
                            if (isEnglish) "Server took too long to respond (>175s). Tap Retry." else "Máy chủ phản hồi quá lâu (>175s). Bấm Thử lại."
                        else -> null
                    }
                    if (reason != null) {
                        isWatchdogTimedOut.set(true)
                        watchdogErrorMsg.set(reason)
                        synchronized(inAppRunLock) {
                            if (inAppRunSequence.get() == myRunId) {
                                activeInAppJob?.cancel()
                            }
                        }
                        break
                    }
                }
            }

            activeInAppJob = inAppScope.launch {
                try {
                    val result = summarizeSession(
                        context = appContext,
                        session = session,
                        userQueryOrInstruction = trimmed,
                        onTokenDelta = { delta ->
                            if (!isStreamActive.get() || inAppRunSequence.get() != myRunId || isInAppUserCancelled.get()) {
                                return@summarizeSession
                            }
                            hasReceivedFirstToken.set(true)
                            val nowWall = System.currentTimeMillis()
                            lastTokenAtMs.set(nowWall)
                            lastActivityAtMs.set(nowWall)
                            synchronized(bufferLock) {
                                liveBuffer.append(delta)
                            }
                            val nowUp = android.os.SystemClock.uptimeMillis()
                            val prev = lastEmitMs.get()
                            if (nowUp - prev >= 60L && lastEmitMs.compareAndSet(prev, nowUp)) {
                                throttleJobRef.getAndSet(null)?.cancel()
                                val cleanLive = buildCleanPreview()
                                if (isStreamActive.get()) {
                                    updateInAppRunStateIfActive(myRunId) { cur ->
                                        if (cur.isRunning) {
                                            cur.copy(
                                                statusText = if (isEnglish) "Summarizing '${session.name}'..." else "⚡ Đang tổng hợp phiên '${session.name}'...",
                                                livePreview = cleanLive
                                            )
                                        } else {
                                            cur
                                        }
                                    }
                                }
                            } else if (isStreamActive.get() && throttleJobRef.get()?.isActive != true) {
                                val scheduled = inAppScope.launch {
                                    delay(60L)
                                    if (!isStreamActive.get() || inAppRunSequence.get() != myRunId || isInAppUserCancelled.get()) {
                                        return@launch
                                    }
                                    lastEmitMs.set(android.os.SystemClock.uptimeMillis())
                                    val cleanLive = buildCleanPreview()
                                    if (isStreamActive.get()) {
                                        updateInAppRunStateIfActive(myRunId) { cur ->
                                            if (cur.isRunning) {
                                                cur.copy(
                                                    statusText = if (isEnglish) "Summarizing '${session.name}'..." else "⚡ Đang tổng hợp phiên '${session.name}'...",
                                                    livePreview = cleanLive
                                                )
                                            } else {
                                                cur
                                            }
                                        }
                                    }
                                }
                                throttleJobRef.getAndSet(scheduled)?.cancel()
                                if (!isStreamActive.get()) {
                                    throttleJobRef.getAndSet(null)?.cancel()
                                }
                            }
                        },
                        onStatusUpdate = { statusMsg ->
                            if (!isStreamActive.get() || inAppRunSequence.get() != myRunId || isInAppUserCancelled.get()) {
                                return@summarizeSession
                            }
                            lastActivityAtMs.set(System.currentTimeMillis())
                            hasReceivedFirstToken.set(false)
                            lastTokenAtMs.set(0L)
                            synchronized(bufferLock) {
                                liveBuffer.setLength(0)
                            }
                            throttleJobRef.getAndSet(null)?.cancel()
                            updateInAppRunStateIfActive(myRunId) { cur ->
                                if (cur.isRunning) {
                                    cur.copy(statusText = statusMsg, livePreview = "")
                                } else {
                                    cur
                                }
                            }
                        },
                        onThinkingHeartbeat = {
                            if (isStreamActive.get() && inAppRunSequence.get() == myRunId) {
                                lastActivityAtMs.set(System.currentTimeMillis())
                            }
                        }
                    )

                    if (result.isSuccess) {
                        updateInAppRunStateIfActive(myRunId) { InAppSessionRunState() }
                    } else {
                        val errMsg = result.exceptionOrNull()?.message
                            ?: if (isEnglish) "Unable to summarize '${session.name}'" else "Không thể tóm tắt phiên '${session.name}'"
                        updateInAppRunStateIfActive(myRunId) { cur ->
                            cur.copy(isRunning = false, errorMessage = errMsg)
                        }
                    }
                } catch (e: CancellationException) {
                    if (isWatchdogTimedOut.get()) {
                        val timeoutMsg = watchdogErrorMsg.get()
                            ?: if (isEnglish) "Request timed out." else "Yêu cầu quá thời gian chờ."
                        updateInAppRunStateIfActive(myRunId) { cur ->
                            cur.copy(isRunning = false, errorMessage = timeoutMsg)
                        }
                    }
                    throw e
                } catch (t: Throwable) {
                    updateInAppRunStateIfActive(myRunId) { cur ->
                        cur.copy(isRunning = false, errorMessage = t.message ?: if (isEnglish) "Network error" else "Lỗi kết nối mạng")
                    }
                } finally {
                    isStreamActive.set(false)
                    throttleJobRef.getAndSet(null)?.cancel()
                    synchronized(inAppRunLock) {
                        if (inAppRunSequence.get() == myRunId) {
                            activeInAppWatchdogJob?.cancel()
                            activeInAppWatchdogJob = null
                            activeInAppJob = null
                        }
                    }
                }
            }
            return true
        }
    }

    /**
     * Explicitly stops any active in-app session run and resets live UI state.
     */
    fun cancelInAppSessionRun() {
        synchronized(inAppRunLock) {
            isInAppUserCancelled.set(true)
            inAppRunSequence.incrementAndGet()
            activeInAppWatchdogJob?.cancel()
            activeInAppWatchdogJob = null
            activeInAppJob?.cancel()
            activeInAppJob = null
            _inAppRunState.value = InAppSessionRunState()
        }
    }

    /**
     * Dismisses a sticky in-app run error card when no run is currently active.
     */
    fun dismissInAppError() {
        synchronized(inAppRunLock) {
            if (activeInAppJob?.isActive != true && !_inAppRunState.value.isRunning) {
                _inAppRunState.value = InAppSessionRunState()
            }
        }
    }

    private inline fun updateInAppRunStateIfActive(
        runId: Long,
        transform: (InAppSessionRunState) -> InAppSessionRunState
    ) {
        synchronized(inAppRunLock) {
            if (inAppRunSequence.get() == runId && !isInAppUserCancelled.get()) {
                _inAppRunState.value = transform(_inAppRunState.value)
            }
        }
    }

    /**
     * Executes AI summarization for a specific session via the Unified 2-Round Pipeline:
     * Stage 1: ContextPacker packs lightweight note catalog & 24h notification overview with ticket IDs.
     * Round 1: Round1Router uses lightweight model to select neededNoteIds, senderFilter, deleteSpamTicketIds.
     * Spam Deletion: Automatically deletes spam tickets from Room DB.
     * Intermediate Stage: LocalRetriever loads full note contents (Sealed Pointer for private notes).
     * Round 2: GeminiPromptBuilder builds clean 2-part prompt with internal reasoning guidelines.
     * Execution: SequentialAiQueue executes call sequentially (FIFO with session key prioritization).
     * Post-processing & persistence: CommandStripper extracts note commands, executes them via noteRepo,
     * collects shownCards, persists clean record to summary_history, and marks notifications processed.
     * Supports optional [onTokenDelta] for real-time token streaming.
     */
    suspend fun summarizeSession(
        context: Context,
        session: SummarySessionConfig,
        userQueryOrInstruction: String? = null,
        onTokenDelta: ((String) -> Unit)? = null,
        nominalShiftTag: String? = null,
        onStatusUpdate: ((String) -> Unit)? = null,
        onThinkingHeartbeat: (() -> Unit)? = null,
        thinkingLevelOverride: com.csorca.orcaaitu.data.preferences.AssistantThinkingLevel? = null,
        forceStream: Boolean = false
    ): Result<SessionSummaryResult> = withContext(Dispatchers.IO) {
        val db = AppDatabase.getDatabase(context)
        val prefs = UserPreferences.getInstance(context)
        val noteRepo = SharedNoteRepositoryImpl(db.sharedNoteDao())
        val notifDao = db.notificationDao()
        val universalClient = UniversalAiClient()
        val isManagedCodeMode = prefs.isManagedCodeMode()
        val proxyConfig = if (isManagedCodeMode) prefs.getProxyExecutionConfig() else null
        if (isManagedCodeMode && proxyConfig == null) {
            return@withContext Result.failure(
                ProxyServiceException(
                    errorCode = ProxyErrorCode.ACCESS_CODE_REQUIRED,
                    httpStatus = 403,
                    serverMessage = "Chưa nhập Mã truy cập Key sẵn! Vui lòng vào Cài đặt -> Cấu hình API Key để nhập Code."
                )
            )
        }
        val keyPool = if (!isManagedCodeMode) prefs.getKeyPool().filter { it.isEnabled && it.rawKey.isNotBlank() } else emptyList()
        val resolvedKeys = if (!isManagedCodeMode) SequentialAiQueue.resolveKeysForSession(session, keyPool) else emptyList()
        if (!isManagedCodeMode && resolvedKeys.isEmpty()) {
            return@withContext Result.failure(
                IllegalArgumentException("Chưa cấu hình API Key nào! Vui lòng vào Cài đặt để thêm API Key.")
            )
        }
        val proxyRoundContext = if (proxyConfig != null) {
            ProxyRoundContext(isFixedSession = !nominalShiftTag.isNullOrBlank())
        } else null

        // 1. Purge old notifications (>24h) and fetch up to 300 messages so high-volume chats never starve quiet VIP sessions
        val cutoff24h = System.currentTimeMillis() - (24 * 60 * 60 * 1000L)
        notifDao.deleteOldNotifications(cutoff24h)
        val allNotifications = notifDao.getNotificationsWithin24Hours(limit = 300)

        // 2. Filter notifications according to the session rules
        val sessionNotifications = SessionMessageFilter.filter(allNotifications, session)

        val latestSummaryRecord = db.summaryDao().getBestSummaryForSession(session.id)
        val rawPreviousSummary = if (prefs.isRecentSummaryContextEnabled()) latestSummaryRecord?.summaryContent.orEmpty() else ""

        val isPureSummaryRequest = userQueryOrInstruction.isNullOrBlank() ||
                userQueryOrInstruction.trim() == "Tóm tắt các tin nhắn quan trọng gần đây" ||
                SessionSummaryIntentDetector.detect(userQueryOrInstruction, listOf(session), session).isSummaryRequest

        if (sessionNotifications.isEmpty() && isPureSummaryRequest && rawPreviousSummary.isBlank() && nominalShiftTag.isNullOrBlank()) {
            val detail = if (allNotifications.isEmpty()) {
                "Chưa có tin nhắn nào được ghi nhận trong 24 giờ qua. Vui lòng kiểm tra quyền Đọc Thông Báo trong Cài đặt."
            } else {
                "Có ${allNotifications.size} tin nhắn trong 24h nhưng chưa có tin nào khớp bộ lọc/Whitelist của phiên '${session.name}'. Hãy kiểm tra lại Whitelist phiên trong Cài đặt."
            }
            return@withContext Result.failure(IllegalStateException(detail))
        }
        val activeAlarms = if (prefs.isContextualMemoryRollupEnabled() || prefs.isLongTermTasksContextEnabled()) db.smartAlarmDao().getActiveAlarms() else emptyList()

        // Prepare separate session instruction and user message (no fake filler in Round 2 prompt)
        val cleanUserMessage = userQueryOrInstruction?.trim().orEmpty()
        val cleanSessionInstruction = session.customInstruction.trim()
        val instructionParts = mutableListOf<String>()
        if (cleanSessionInstruction.isNotEmpty()) {
            instructionParts.add("【CHỈ THỊ RIÊNG CỦA PHIÊN '${session.name}'】:\n$cleanSessionInstruction")
        }
        if (cleanUserMessage.isNotEmpty()) {
            instructionParts.add(cleanUserMessage)
        }
        val routerInstruction = if (instructionParts.isNotEmpty()) {
            instructionParts.joinToString("\n\n")
        } else {
            "Tóm tắt các tin nhắn quan trọng gần đây trong phiên '${session.name}'"
        }

        // =========================================================================
        // Stage 1: ContextPacker
        // =========================================================================
        onStatusUpdate?.invoke("🔍 Đang phân tích bối cảnh phiên '${session.name}'...")
        val packer = ContextPacker(noteRepo, notifDao)
        val packagedContext = packer.pack(routerInstruction, preloadedNotifications = sessionNotifications)

        // =========================================================================
        // Round 1: Round1Router
        // =========================================================================
        val router = Round1Router(universalClient)
        val routerDecision = try {
            router.routeWithProxy(
                userPrompt = routerInstruction,
                packagedContext = packagedContext,
                keyPool = resolvedKeys,
                proxyConfig = proxyConfig,
                proxyRoundContext = proxyRoundContext
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: ProxyServiceException) {
            return@withContext Result.failure(e)
        }

        // =========================================================================
        // Delete Spam Tickets detected in Round 1
        // =========================================================================
        val deleteSpamTickets = routerDecision.deleteSpamTicketIds
        val realIdsToDelete = if (deleteSpamTickets.isNotEmpty()) {
            deleteSpamTickets.mapNotNull { packagedContext.ticketMap[it] }.distinct()
        } else {
            emptyList()
        }
        if (realIdsToDelete.isNotEmpty()) {
            try {
                notifDao.deleteByIds(realIdsToDelete)
                Log.i(TAG, "Đã xóa ${realIdsToDelete.size} tin nhắn rác khỏi Room DB: $realIdsToDelete")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Lỗi khi xóa tin nhắn rác: ${e.message}")
            }
        }

        // =========================================================================
        // Intermediate Stage: LocalRetriever (Sealed Pointer for private notes)
        // =========================================================================
        val retriever = LocalRetriever(noteRepo, notifDao, db.smartAlarmDao())
        val retrievedNotes = try {
            noteRepo.retrieveNotesForAi(routerDecision.neededNoteIds)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Không thể truy xuất ghi chú: ${e.message}")
            emptyList()
        }
        val notesSnippet = if (retrievedNotes.isNotEmpty()) {
            retriever.buildNotesSnippet(retrievedNotes)
        } else {
            ""
        }

        val filteredSessionNotifications = if (realIdsToDelete.isNotEmpty()) {
            sessionNotifications.filterNot { realIdsToDelete.contains(it.id) }
        } else {
            sessionNotifications
        }

        // =========================================================================
        // Round 2 Prompt: GeminiPromptBuilder (clean 2-part format, internal reasoning)
        // =========================================================================
        val fixedContext = if (session.customFixedContext.isNotBlank()) session.customFixedContext else prefs.getCustomFixedContext()
        val persona = if (session.promptPersonaId.isNotBlank()) {
            PromptPersona.fromId(session.promptPersonaId)
        } else {
            prefs.getPromptPersona()
        }
        val cancelledTasks = SystemAlarmHelper.filterRecentByStatus(
            db.smartAlarmDao().getCancelledAlarms(),
            com.csorca.orcaaitu.data.local.SmartAlarmStatus.CANCELLED,
            SystemAlarmHelper.AI_RESOLVED_RETENTION_MS
        )
        val completedTasks = SystemAlarmHelper.filterRecentByStatus(
            db.smartAlarmDao().getCompletedAlarms(),
            com.csorca.orcaaitu.data.local.SmartAlarmStatus.COMPLETED,
            SystemAlarmHelper.AI_RESOLVED_RETENTION_MS
        )

        val contextualMemorySnippet = if (prefs.isContextualMemoryRollupEnabled()) {
            try {
                val recent = db.dailyMemoryDao().getRecentDailyMemories(limit = 1).firstOrNull()
                if (recent != null && recent.condensedMemory.isNotBlank()) {
                    "[${recent.dateString}]\n${recent.condensedMemory}"
                } else ""
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ""
            }
        } else ""

        val previousSummary = if ((cancelledTasks.isNotEmpty() || completedTasks.isNotEmpty()) && rawPreviousSummary.isNotBlank()) {
            tagResolvedTasksInSummary(rawPreviousSummary, cancelledTasks, completedTasks)
        } else {
            rawPreviousSummary
        }

        val effectiveAiLang = when (session.safeAiLanguage) {
            "vi" -> com.csorca.orcaaitu.ui.locale.AppLanguage.VIETNAMESE
            "en" -> com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH
            else -> prefs.getEffectiveAiLanguage()
        }

        val prompt = GeminiPromptBuilder.buildSummaryPrompt(
            notifications = filteredSessionNotifications,
            customFixedContext = fixedContext,
            persona = persona,
            sessionInstruction = cleanSessionInstruction,
            userQueryOrInstruction = cleanUserMessage,
            previousSummary = previousSummary,
            activeAlarms = activeAlarms,
            cancelledTasks = cancelledTasks,
            completedTasks = completedTasks,
            timezoneId = prefs.getUserTimezone(),
            autoCompleteOverdue = session.autoCompleteOverdue,
            language = effectiveAiLang,
            notesSnippet = notesSnippet,
            contextualMemorySnippet = contextualMemorySnippet
        )

        // =========================================================================
        // Execution: SequentialAiQueue (FIFO with session key priorities)
        // =========================================================================
        onStatusUpdate?.invoke("⚡ Đang tổng hợp phiên '${session.name}' (${filteredSessionNotifications.size} tin)...")
        val result = SequentialAiQueue.execute(
            context = context,
            session = session,
            prompt = prompt,
            onTokenDelta = onTokenDelta,
            onStatusUpdate = onStatusUpdate,
            proxyConfig = proxyConfig,
            proxyRoundContext = proxyRoundContext,
            onThinkingHeartbeat = onThinkingHeartbeat,
            thinkingLevelOverride = thinkingLevelOverride,
            forceStream = forceStream
        )

        if (result.isSuccess) {
            val (rawAiOutput, usedKey) = result.getOrThrow()

            // =====================================================================
            // Post-processing & persistence
            // =====================================================================
            val commands = CommandStripper.extractCommands(rawAiOutput)
            val shownCards = mutableListOf<SharedNoteEntity>()

            // Execute each command via noteRepo.executeAiCommand(...)
            for (cmd in commands) {
                try {
                    val cmdRes = noteRepo.executeAiCommand(cmd)
                    if (cmdRes is CommandResult.Success && cmdRes.payload != null) {
                        val existingIdx = shownCards.indexOfFirst { it.id == cmdRes.payload.id }
                        if (existingIdx >= 0) {
                            shownCards[existingIdx] = cmdRes.payload
                        } else {
                            shownCards.add(cmdRes.payload)
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    Log.w(TAG, "Lỗi khi thực thi lệnh ghi chú $cmd: ${t.message}")
                }
            }

            // Also collect shownCards for any [SHOW_NOTE:...] or referenced notes
            for (cmd in commands) {
                if (cmd is NoteCommand.Show) {
                    try {
                        val noteEntity = noteRepo.getNoteById(cmd.noteId)
                        if (noteEntity != null && shownCards.none { it.id == noteEntity.id }) {
                            shownCards.add(noteEntity)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {}
                }
            }

            // If user asked about notes and router identified public notes, add them if not present
            for (noteId in routerDecision.neededNoteIds) {
                if (shownCards.none { it.id == noteId }) {
                    try {
                        val entity = noteRepo.getNoteById(noteId)
                        if (entity != null && (!entity.isPrivate || commands.any { it is NoteCommand.Show && it.noteId == noteId })) {
                            shownCards.add(entity)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {}
                }
            }

            val cleanSummary = CommandStripper.cleanFinal(rawAiOutput)
            val modelInfo = "${usedKey.provider.displayName} • ${usedKey.modelName}"

            // Save clean record into Room DB summary_history
            val now = ZonedDateTime.now()
            val cleanShift = nominalShiftTag
                ?.replaceFirst(Regex("^\\s*Ca\\s*:\\s*", RegexOption.IGNORE_CASE), "")
                ?.trim()
            val timeSlot = if (!cleanShift.isNullOrBlank()) {
                "$cleanShift – ${now.format(DATE_FORMATTER)}"
            } else {
                now.format(TIME_DATE_FORMATTER).replace(" - ", " – ")
            }
            val summaryRecord = SummaryHistoryEntity(
                timestamp = System.currentTimeMillis(),
                targetTimeSlot = timeSlot,
                messageCount = filteredSessionNotifications.size,
                summaryContent = cleanSummary,
                status = "SUCCESS",
                modelInfo = modelInfo,
                sessionId = session.id,
                sessionName = session.name
            )
            db.summaryDao().insert(summaryRecord)

            // Mark notifications as processed
            if (filteredSessionNotifications.isNotEmpty()) {
                notifDao.markAsProcessed(filteredSessionNotifications.map { it.id })
            }

            Result.success(SessionSummaryResult(cleanSummary, usedKey, shownCards))
        } else {
            Result.failure(result.exceptionOrNull() ?: Exception("Lỗi gọi AI"))
        }
    }

    /**
     * Tags cancelled tasks in previous summary with [ĐÃ HỦY] so the AI sees the explicit cancelled label.
     */
    fun tagCancelledTasksInSummary(
        summaryContent: String,
        cancelledTasks: List<com.csorca.orcaaitu.data.local.SmartAlarmEntity>
    ): String = tagResolvedTasksInSummary(summaryContent, cancelledTasks, emptyList())

    /**
     * Tags cancelled tasks with [ĐÃ HỦY] and completed tasks with [ĐÃ HOÀN THÀNH] inside Part 2 task sections
     * so AI prompts and daily memory rollups never resurrect resolved items.
     */
    fun tagResolvedTasksInSummary(
        summaryContent: String,
        cancelledTasks: List<com.csorca.orcaaitu.data.local.SmartAlarmEntity>,
        completedTasks: List<com.csorca.orcaaitu.data.local.SmartAlarmEntity> = emptyList()
    ): String {
        if ((cancelledTasks.isEmpty() && completedTasks.isEmpty()) || summaryContent.isBlank()) return summaryContent
        var inTaskSection = false
        val taggedLines = summaryContent.lines().map { line ->
            val trimmed = line.trim()
            val lower = trimmed.lowercase()
            val isBullet = trimmed.startsWith("-") || trimmed.startsWith("•") ||
                trimmed.startsWith("*") || trimmed.startsWith("[") || trimmed.matches(NUMBERED_BULLET_LINE_REGEX)

            if (!isBullet) {
                when {
                    lower.contains("nhiệm vụ") || lower.contains("kế hoạch") ||
                        lower.contains("phần 2") || lower.contains("to-do") ||
                        lower.contains("planned") || lower.contains("done") -> inTaskSection = true
                    lower.contains("phần 1") || lower.contains("góc nhìn") || lower.contains("lời khuyên") -> inTaskSection = false
                }
                return@map line
            }

            if (!inTaskSection || trimmed.contains("[ĐÃ HỦY]") || trimmed.contains("[ĐÃ HOÀN THÀNH]")) {
                return@map line
            }

            val rawTitleSegment = trimmed.substringBefore("|")
            val cleanLineTitle = rawTitleSegment
                .replace(TASK_PREFIX_STRIP_REGEX, "")
                .replace(CHECKBOX_STRIP_REGEX, "")
                .replace(MARKDOWN_CHAR_STRIP_REGEX, "")
                .replace(TASK_TIME_SUFFIX_REGEX, "")
                .trim()

            if (cleanLineTitle.isBlank()) return@map line

            when {
                cancelledTasks.any { SystemAlarmHelper.isTitleMatching(it.taskTitle, cleanLineTitle) } -> "$line [ĐÃ HỦY]"
                completedTasks.any { SystemAlarmHelper.isTitleMatching(it.taskTitle, cleanLineTitle) } -> "$line [ĐÃ HOÀN THÀNH]"
                else -> line
            }
        }
        return taggedLines.joinToString("\n")
    }
}

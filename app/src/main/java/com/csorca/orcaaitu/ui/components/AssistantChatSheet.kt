package com.csorca.orcaaitu.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.csorca.orcaaitu.R
import com.csorca.orcaaitu.data.local.SharedNoteEntity
import com.csorca.orcaaitu.data.preferences.AssistantThinkingLevel
import com.csorca.orcaaitu.ui.locale.AppLanguage
import com.csorca.orcaaitu.ui.locale.LocalAppStrings
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.domain.filter.SummaryParser
import com.csorca.orcaaitu.domain.filter.TaskItem
import com.csorca.orcaaitu.domain.LiveAiChatHelper
import com.csorca.orcaaitu.domain.assistant.AssistantPipeline
import com.csorca.orcaaitu.domain.assistant.AssistantStep
import com.csorca.orcaaitu.domain.assistant.AssistantUiState
import com.csorca.orcaaitu.domain.assistant.CommandStripper
import com.csorca.orcaaitu.domain.assistant.NoteCommandResult
import com.csorca.orcaaitu.domain.assistant.SessionSummaryIntentDetector
import com.csorca.orcaaitu.ui.theme.AccentAmber
import com.csorca.orcaaitu.ui.theme.AccentCyan
import com.csorca.orcaaitu.ui.theme.AccentEmerald
import com.csorca.orcaaitu.ui.theme.AccentRose
import com.csorca.orcaaitu.ui.theme.BackgroundDark
import com.csorca.orcaaitu.ui.theme.CardBorder
import com.csorca.orcaaitu.ui.theme.GlassBorderHighlight
import com.csorca.orcaaitu.ui.theme.GlassBorderSubtle
import com.csorca.orcaaitu.ui.theme.GlassSurfaceCard
import com.csorca.orcaaitu.ui.theme.GlassSurfaceDark
import com.csorca.orcaaitu.ui.theme.GlassSurfaceInner
import com.csorca.orcaaitu.ui.theme.PrimaryIndigo
import com.csorca.orcaaitu.ui.theme.PrimaryWhite
import com.csorca.orcaaitu.ui.theme.SurfaceDark
import com.csorca.orcaaitu.ui.theme.SurfaceVariantDark
import com.csorca.orcaaitu.ui.theme.TextMutedDark
import com.csorca.orcaaitu.ui.theme.TextPrimaryDark
import com.csorca.orcaaitu.ui.theme.TextSecondaryDark
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * In-memory representation of an Assistant chat bubble during the session.
 */
data class AssistantChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val thought: String = "",
    val state: AssistantUiState? = null,
    val isStreaming: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * AssistantChatSheet:
 * 2-Round Chat UX with real-time SSE Streaming and Sealed Pointer Room DB integration.
 *
 * KEY INVARIANTS & USER DIRECTIVES:
 * 1. Round 1 runs completely invisible in background ("Đang phân tích bối cảnh...").
 * 2. Round 2 streams text smoothly token-by-token with blinking cursor.
 * 3. Command stripping in real-time prevents raw tag leaks and flickering.
 * 4. LocalNoteCards are rendered directly under the answer after stream completion.
 * 5. UI State & IME padding: Virtual keyboard never conceals the input box.
 * 6. Smooth auto-scroll keeps the streaming response in view.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantChatSheet(
    onDismiss: () -> Unit,
    initialQuery: String? = null,
    forceSessionSummary: Boolean = false,
    onOpenApiKeySettings: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val messages = remember { mutableStateListOf<AssistantChatMessage>() }
    var inputText by remember { mutableStateOf("") }
    var isProcessing by remember { mutableStateOf(false) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    val userPrefs = remember { UserPreferences.getInstance(context) }
    val thinkingLevel by userPrefs.assistantThinkingLevelFlow.collectAsState()
    val strings = LocalAppStrings.current
    val isEn = strings.language == AppLanguage.ENGLISH

    val listState = rememberLazyListState()

    // Clean cancellation when dismissed or disposed
    DisposableEffect(Unit) {
        onDispose {
            activeJob?.cancel()
        }
    }

    // Only scroll to bottom when a new message is added, never jitter during streaming
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    // Execution dispatcher
    val sendMessage: (String) -> Unit = { query ->
        val trimmed = query.trim()
        if (trimmed.isNotBlank() && !isProcessing) {
            inputText = ""
            isProcessing = true

            // Add user message
            messages.add(
                AssistantChatMessage(
                    isUser = true,
                    text = trimmed
                )
            )

            // Add placeholder assistant message
            val assistantMsgId = UUID.randomUUID().toString()
            val initialAssistantMsg = AssistantChatMessage(
                id = assistantMsgId,
                isUser = false,
                text = "",
                isStreaming = true,
                state = AssistantUiState(
                    step = AssistantStep.STAGE_1_PACKING_INDEX,
                    stepDescription = if (isEn) "Analyzing context..." else "Đang phân tích bối cảnh..."
                )
            )
            messages.add(initialAssistantMsg)

            val assistantMsgIndexHint = messages.lastIndex
            activeJob = scope.launch {
                val activeParentScope = this
                fun updateAssistantMessage(transform: (AssistantChatMessage) -> AssistantChatMessage) {
                    val idx = if (assistantMsgIndexHint in messages.indices && messages[assistantMsgIndexHint].id == assistantMsgId) {
                        assistantMsgIndexHint
                    } else {
                        messages.indexOfFirst { it.id == assistantMsgId }
                    }
                    if (idx != -1) {
                        messages[idx] = transform(messages[idx])
                    }
                }

                try {
                    val sessions = userPrefs.loadSessions()
                    val currentSession = userPrefs.getSelectedSession()
                    val summaryIntent = SessionSummaryIntentDetector.detect(trimmed, sessions, currentSession)

                    if (forceSessionSummary || summaryIntent.isSummaryRequest) {
                        val targetSession = if (forceSessionSummary && !summaryIntent.isSummaryRequest) {
                            SessionSummaryIntentDetector.resolveTargetSession(trimmed, sessions, currentSession)
                        } else {
                            summaryIntent.targetSession ?: currentSession
                        }
                        if (targetSession.id != userPrefs.getSelectedSessionId()) {
                            userPrefs.setSelectedSessionId(targetSession.id)
                        }

                        val isStreamActive = AtomicBoolean(true)
                        val bufferLock = Any()
                        val liveBuffer = StringBuilder()
                        val lastEmitMs = AtomicLong(0L)
                        val throttleJobRef = AtomicReference<Job?>(null)

                        fun extractCleanPreview(): String = synchronized(bufferLock) {
                            SummaryParser.extractLiveAdvicePreview(
                                CommandStripper.cleanLive(liveBuffer.toString()),
                                isEnglish = isEn
                            )
                        }

                        val summaryResult = try {
                            withContext(Dispatchers.IO) {
                                LiveAiChatHelper.summarizeSession(
                                    context = context,
                                    session = targetSession,
                                    userQueryOrInstruction = trimmed,
                                    onTokenDelta = { delta ->
                                        if (!isStreamActive.get()) return@summarizeSession
                                        synchronized(bufferLock) {
                                            liveBuffer.append(delta)
                                        }
                                        val now = System.currentTimeMillis()
                                        val prev = lastEmitMs.get()
                                        if (now - prev >= 60L && lastEmitMs.compareAndSet(prev, now)) {
                                            val cleanLive = extractCleanPreview()
                                            throttleJobRef.getAndSet(null)?.cancel()
                                            activeParentScope.launch(Dispatchers.Main.immediate) {
                                                if (!isStreamActive.get() || !isActive) return@launch
                                                updateAssistantMessage { msg ->
                                                    msg.copy(
                                                        text = cleanLive,
                                                        isStreaming = true,
                                                        state = AssistantUiState(
                                                            step = AssistantStep.STAGE_4_STREAMING_ANSWER,
                                                            stepDescription = if (isEn) "Summarizing '${targetSession.name}'..." else "Đang tóm tắt phiên '${targetSession.name}'...",
                                                            streamedContentClean = cleanLive
                                                        )
                                                    )
                                                }
                                            }
                                        } else if (isStreamActive.get() && throttleJobRef.get()?.isActive != true) {
                                            val scheduled = activeParentScope.launch(Dispatchers.Main) {
                                                delay(60L)
                                                if (!isStreamActive.get() || !isActive) return@launch
                                                lastEmitMs.set(System.currentTimeMillis())
                                                val latestClean = withContext(Dispatchers.Default) { extractCleanPreview() }
                                                if (!isStreamActive.get() || !isActive) return@launch
                                                updateAssistantMessage { msg ->
                                                    msg.copy(
                                                        text = latestClean,
                                                        isStreaming = true,
                                                        state = AssistantUiState(
                                                            step = AssistantStep.STAGE_4_STREAMING_ANSWER,
                                                            stepDescription = if (isEn) "Summarizing '${targetSession.name}'..." else "Đang tóm tắt phiên '${targetSession.name}'...",
                                                            streamedContentClean = latestClean
                                                        )
                                                    )
                                                }
                                            }
                                            throttleJobRef.getAndSet(scheduled)?.cancel()
                                            if (!isStreamActive.get()) {
                                                throttleJobRef.getAndSet(null)?.cancel()
                                            }
                                        }
                                    },
                                    onStatusUpdate = { statusMsg ->
                                        synchronized(bufferLock) {
                                            liveBuffer.setLength(0)
                                        }
                                        throttleJobRef.getAndSet(null)?.cancel()
                                        activeParentScope.launch(Dispatchers.Main.immediate) {
                                            if (!isStreamActive.get() || !isActive) return@launch
                                            updateAssistantMessage { msg ->
                                                msg.copy(
                                                    state = AssistantUiState(
                                                        step = AssistantStep.STAGE_2_ROUND_1_ROUTING,
                                                        stepDescription = statusMsg
                                                    )
                                                )
                                            }
                                        }
                                    }
                                )
                            }
                        } finally {
                            isStreamActive.set(false)
                            throttleJobRef.getAndSet(null)?.cancel()
                        }

                        if (summaryResult.isSuccess) {
                            val data = summaryResult.getOrThrow()
                            updateAssistantMessage { msg ->
                                msg.copy(
                                    text = data.summaryContent,
                                    isStreaming = false,
                                    state = AssistantUiState(
                                        step = AssistantStep.COMPLETED,
                                        stepDescription = "Đã tóm tắt phiên '${targetSession.name}'",
                                        streamedContentClean = data.summaryContent,
                                        activeUsedKey = data.usedKey,
                                        shownNoteCards = data.shownCards
                                    )
                                )
                            }
                        } else {
                            val errMsg = summaryResult.exceptionOrNull()?.message
                                ?: "Không thể tóm tắt phiên '${targetSession.name}'"
                            updateAssistantMessage { msg ->
                                msg.copy(
                                    isStreaming = false,
                                    state = AssistantUiState(
                                        step = AssistantStep.ERROR,
                                        errorMessage = errMsg
                                    )
                                )
                            }
                        }
                    } else {
                        val pipeline = AssistantPipeline.create(context)
                        var lastUiUpdateMs = 0L
                        var lastFlushedStep: AssistantStep? = null
                        var lastFlushedDesc: String? = null
                        val latestPendingState = AtomicReference<AssistantUiState?>(null)
                        var pendingFlushJob: Job? = null

                        fun applyUiState(uiState: AssistantUiState) {
                            val isStillStreaming = uiState.step != AssistantStep.COMPLETED &&
                                uiState.step != AssistantStep.ERROR
                            updateAssistantMessage { msg ->
                                msg.copy(
                                    text = uiState.streamedContentClean,
                                    thought = uiState.streamedThought,
                                    state = uiState,
                                    isStreaming = isStillStreaming
                                )
                            }
                        }

                        try {
                            pipeline.askStreaming(trimmed).collect { uiState ->
                                if (!activeParentScope.isActive) return@collect
                                val isTerminalOrStepShift = uiState.step != AssistantStep.STAGE_4_STREAMING_ANSWER ||
                                    uiState.step != lastFlushedStep ||
                                    uiState.stepDescription != lastFlushedDesc
                                val now = android.os.SystemClock.uptimeMillis()
                                if (isTerminalOrStepShift || (now - lastUiUpdateMs) >= 60L) {
                                    pendingFlushJob?.cancel()
                                    pendingFlushJob = null
                                    latestPendingState.set(null)
                                    lastUiUpdateMs = now
                                    lastFlushedStep = uiState.step
                                    lastFlushedDesc = uiState.stepDescription
                                    applyUiState(uiState)
                                } else {
                                    latestPendingState.set(uiState)
                                    if (pendingFlushJob?.isActive != true) {
                                        pendingFlushJob = activeParentScope.launch {
                                            delay(60L)
                                            if (!isActive) return@launch
                                            val buffered = latestPendingState.getAndSet(null) ?: return@launch
                                            lastUiUpdateMs = android.os.SystemClock.uptimeMillis()
                                            lastFlushedStep = buffered.step
                                            lastFlushedDesc = buffered.stepDescription
                                            applyUiState(buffered)
                                        }
                                    }
                                }
                            }
                        } finally {
                            pendingFlushJob?.cancel()
                            pendingFlushJob = null
                            latestPendingState.set(null)
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    updateAssistantMessage { msg ->
                        msg.copy(
                            isStreaming = false,
                            state = AssistantUiState(
                                step = AssistantStep.ERROR,
                                errorMessage = t.message ?: "Lỗi kết nối mạng"
                            )
                        )
                    }
                } finally {
                    isProcessing = false
                    activeJob = null
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            activeJob?.cancel()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = SurfaceDark,
        dragHandle = {
            BottomSheetDefaults.DragHandle(
                color = GlassBorderSubtle
            )
        },
        windowInsets = WindowInsets.ime,
        modifier = Modifier.fillMaxHeight(0.94f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            // Header Bar
            AssistantSheetHeader(
                isProcessing = isProcessing,
                onClose = {
                    activeJob?.cancel()
                    onDismiss()
                }
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Chat Messages / Suggestions View
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (messages.isEmpty()) {
                    EmptyConversationView(
                        onSelectSuggestion = { suggestion ->
                            sendMessage(suggestion)
                        }
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp)
                    ) {
                        itemsIndexed(
                            items = messages,
                            key = { _, message -> message.id }
                        ) { index, message ->
                            if (message.isUser) {
                                UserChatBubble(message = message)
                            } else {
                                AssistantChatBubble(
                                    message = message,
                                    onRetry = {
                                        val promptToRetry = messages.take(index).lastOrNull { it.isUser }?.text
                                            ?: messages.lastOrNull { it.isUser }?.text
                                        if (!promptToRetry.isNullOrBlank()) {
                                            sendMessage(promptToRetry)
                                        }
                                    },
                                    onOpenSettings = onOpenApiKeySettings?.let { openSettings ->
                                        {
                                            activeJob?.cancel()
                                            onDismiss()
                                            openSettings()
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Auto-trigger initial query if launched from in-app input bar
            var hasSentInitial by rememberSaveable(initialQuery) { mutableStateOf(false) }
            LaunchedEffect(initialQuery) {
                if (!initialQuery.isNullOrBlank() && !hasSentInitial) {
                    hasSentInitial = true
                    sendMessage(initialQuery)
                }
            }

            // Input Bar with IME Padding and Thinking Level Chips
            AssistantInputBar(
                inputText = inputText,
                onInputChanged = { inputText = it },
                isProcessing = isProcessing,
                thinkingLevel = thinkingLevel,
                onThinkingLevelChanged = { newLevel ->
                    userPrefs.setAssistantThinkingLevel(newLevel)
                },
                onSend = { sendMessage(inputText) },
                onCancel = {
                    activeJob?.cancel()
                    isProcessing = false
                    val idx = messages.indexOfLast { !it.isUser && it.isStreaming }
                    if (idx != -1) {
                        val msg = messages[idx]
                        messages[idx] = if (msg.text.isBlank()) {
                            msg.copy(
                                isStreaming = false,
                                state = AssistantUiState(
                                    step = AssistantStep.ERROR,
                                    errorMessage = if (isEn) "Response cancelled." else "Đã dừng phản hồi."
                                )
                            )
                        } else {
                            msg.copy(
                                isStreaming = false,
                                state = AssistantUiState(
                                    step = AssistantStep.COMPLETED,
                                    stepDescription = if (isEn) "Stopped" else "Đã dừng",
                                    streamedContentClean = msg.text
                                )
                            )
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun AssistantSheetHeader(
    isProcessing: Boolean,
    onClose: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isEn = strings.language == AppLanguage.ENGLISH
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(AccentCyan.copy(alpha = 0.16f))
                    .border(1.dp, AccentCyan.copy(alpha = 0.4f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_aitu_logo),
                    contentDescription = "AItu",
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = if (isEn) "AItu Assistant" else "Trợ lý AItu",
                    color = TextPrimaryDark,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isProcessing) {
                        if (isEn) "Preparing response..." else "Đang chuẩn bị câu trả lời..."
                    } else {
                        if (isEn) "Ready to assist with notes & messages" else "Sẵn sàng hỗ trợ ghi chú & tin nhắn"
                    },
                    color = if (isProcessing) AccentCyan else TextMutedDark,
                    fontSize = 11.5.sp
                )
            }
        }

        IconButton(onClick = onClose) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = if (isEn) "Close" else "Đóng",
                tint = TextSecondaryDark
            )
        }
    }
}

@Composable
private fun UserChatBubble(message: AssistantChatMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.85f)
                .clip(
                    RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = 16.dp,
                        bottomEnd = 4.dp
                    )
                )
                .background(AccentCyan.copy(alpha = 0.16f))
                .border(
                    1.dp,
                    AccentCyan.copy(alpha = 0.35f),
                    RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = 16.dp,
                        bottomEnd = 4.dp
                    )
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            SelectionContainer {
                Text(
                    text = message.text,
                    color = TextPrimaryDark,
                    fontSize = 14.5.sp,
                    lineHeight = 20.sp
                )
            }
        }
    }
}

@Composable
private fun AssistantChatBubble(
    message: AssistantChatMessage,
    onRetry: () -> Unit,
    onOpenSettings: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val isEn = strings.language == AppLanguage.ENGLISH
    val state = message.state
    val step = state?.step ?: AssistantStep.IDLE
    val isStillStreaming = message.isStreaming

    val parsedTasks = remember(message.text, isStillStreaming) {
        if (!message.isUser && !isStillStreaming && message.text.isNotBlank()) {
            SummaryParser.parse(message.text)
        } else null
    }
    val hasStructuredOutput = remember(message.text, parsedTasks, isStillStreaming) {
        !isStillStreaming && parsedTasks != null && (
            parsedTasks.totalTaskCount > 0 || SummaryParser.hasStructuredHeaders(message.text)
        )
    }
    val displayText = remember(message.text, parsedTasks, hasStructuredOutput) {
        if (hasStructuredOutput && parsedTasks != null) {
            SummaryParser.cleanAdviceText(parsedTasks.conciseAdvice)
                .ifBlank { parsedTasks.conciseAdvice.ifBlank { message.text } }
        } else {
            message.text
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(
                    RoundedCornerShape(
                        topStart = 4.dp,
                        topEnd = 16.dp,
                        bottomStart = 16.dp,
                        bottomEnd = 16.dp
                    )
                )
                .background(GlassSurfaceCard)
                .border(
                    1.dp,
                    GlassBorderSubtle,
                    RoundedCornerShape(
                        topStart = 4.dp,
                        topEnd = 16.dp,
                        bottomStart = 16.dp,
                        bottomEnd = 16.dp
                    )
                )
                .padding(14.dp)
        ) {
            // Header row with Icon, Model tag & Copy action
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_aitu_logo),
                        contentDescription = "AItu",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isEn) "AI Assistant" else "Trợ lý AI",
                        color = AccentCyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val modelName = state?.activeUsedKey?.modelName
                    if (!modelName.isNullOrBlank()) {
                        Text(
                            text = modelName,
                            color = TextMutedDark,
                            fontSize = 11.sp
                        )
                    }
                    if (!isStillStreaming && displayText.isNotBlank()) {
                        IconButton(
                            onClick = {
                                val copyText = if (parsedTasks != null && parsedTasks.totalTaskCount > 0) {
                                    SummaryParser.formatForClipboard(parsedTasks, isEn)
                                } else {
                                    displayText
                                }
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("AItu Assistant", copyText))
                                Toast.makeText(
                                    context,
                                    if (isEn) "Copied response" else "Đã sao chép phản hồi",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = if (isEn) "Copy" else "Sao chép",
                                tint = TextSecondaryDark,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Sub-ground Round 1 Status Indicator
            if (step == AssistantStep.STAGE_1_PACKING_INDEX ||
                step == AssistantStep.STAGE_2_ROUND_1_ROUTING ||
                step == AssistantStep.STAGE_3_LOCAL_RETRIEVAL
            ) {
                Round1ThinkingIndicator(step = step, description = state?.stepDescription.orEmpty())
            }

            // Reasoning / Thinking Accordion (Stage 4)
            if (message.thought.isNotBlank()) {
                ReasoningAccordion(thoughtText = message.thought)
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Streamed / Final Answer Content
            if (displayText.isNotBlank()) {
                SelectionContainer {
                    Text(
                        text = if (isStillStreaming) "$displayText ▌" else displayText,
                        color = TextPrimaryDark,
                        fontSize = 14.5.sp,
                        lineHeight = 21.sp
                    )
                }
            } else if (isStillStreaming &&
                (step == AssistantStep.STAGE_4_STREAMING_ANSWER || step == AssistantStep.STAGE_5_EXECUTING_ACTIONS)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = AccentCyan,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isEn) "Streaming response..." else "Đang nhả chữ câu trả lời...",
                        color = TextSecondaryDark,
                        fontSize = 13.sp
                    )
                }
            }

            // Pending action indicators during streaming or execution
            if (step == AssistantStep.STAGE_5_EXECUTING_ACTIONS) {
                Spacer(modifier = Modifier.height(10.dp))
                ActionPendingIndicator(description = state?.stepDescription.orEmpty())
            }

            // Executed actions summary badges
            if (state != null && state.executedActions.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                ExecutedActionsSummary(actions = state.executedActions)
            }

            if (parsedTasks != null && (parsedTasks.tasksToDo.isNotEmpty() || parsedTasks.tasksPlanned.isNotEmpty() || parsedTasks.tasksDone.isNotEmpty())) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (isEn) "Extracted Tasks & Plans" else "Nhiệm vụ & Kế hoạch trích xuất",
                    color = AccentCyan,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    parsedTasks.tasksToDo.forEach { task ->
                        ChatTaskCard(task = task, badgeColor = AccentRose)
                    }
                    parsedTasks.tasksPlanned.forEach { task ->
                        ChatTaskCard(task = task, badgeColor = Color(0xFFF59E0B))
                    }
                    parsedTasks.tasksDone.forEach { task ->
                        ChatTaskCard(task = task, badgeColor = AccentEmerald)
                    }
                }
            }

            // Render Local Note Cards from SHOW_NOTE (Retrieved directly from Room DB)
            if (state != null && state.shownNoteCards.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = if (isEn) "Related Notes" else "Ghi chú liên quan",
                    color = AccentCyan,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.shownNoteCards.forEach { localNote ->
                        LocalNoteCard(note = localNote)
                    }
                }
            }

            // Error display
            if (step == AssistantStep.ERROR || !state?.errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                ErrorMessageCard(
                    errorMessage = state?.errorMessage ?: (if (isEn) "Unknown error occurred" else "Đã xảy ra lỗi không xác định"),
                    onRetry = onRetry,
                    onOpenSettings = onOpenSettings
                )
            }
        }
    }
}

@Composable
private fun ChatTaskCard(task: TaskItem, badgeColor: Color) {
    Card(
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceVariantDark.copy(alpha = 0.5f)),
        border = BorderStroke(1.dp, CardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Text(
                text = task.title,
                color = TextPrimaryDark,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.5.sp
            )
            if (task.deadline.isNotBlank() || task.source.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (task.deadline.isNotBlank()) {
                        Text(
                            text = "⏰ ${task.deadline}",
                            color = badgeColor,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (task.source.isNotBlank()) {
                        Text(
                            text = "💬 ${task.source}",
                            color = TextSecondaryDark,
                            fontSize = 10.5.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Round1ThinkingIndicator(step: AssistantStep, description: String) {
    val isEn = LocalAppStrings.current.language == AppLanguage.ENGLISH
    val infiniteTransition = rememberInfiniteTransition(label = "Pulsing")
    val alphaAnim by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "Alpha"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(AccentCyan.copy(alpha = 0.08f))
            .border(1.dp, AccentCyan.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
            .padding(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.alpha(alphaAnim)
        ) {
            Icon(
                imageVector = Icons.Default.Psychology,
                contentDescription = null,
                tint = AccentCyan,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (description.isNotBlank()) description else if (isEn) "Searching related information..." else "Đang tìm thông tin liên quan...",
                color = AccentCyan,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun ActionPendingIndicator(description: String) {
    val isEn = LocalAppStrings.current.language == AppLanguage.ENGLISH
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(AccentAmber.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(14.dp),
            color = AccentAmber,
            strokeWidth = 2.dp
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = description.ifBlank { if (isEn) "Updating notes..." else "Đang cập nhật ghi chú..." },
            color = AccentAmber,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun ReasoningAccordion(thoughtText: String) {
    val isEn = LocalAppStrings.current.language == AppLanguage.ENGLISH
    var isExpanded by remember { mutableStateOf(false) }
    val textToolbar = LocalTextToolbar.current

    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = GlassSurfaceInner),
        border = BorderStroke(1.dp, GlassBorderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (isExpanded) {
                            textToolbar.hide()
                        }
                        isExpanded = !isExpanded
                    },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Lightbulb,
                        contentDescription = null,
                        tint = AccentAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isEn) "Reasoning Process" else "Quá trình suy luận",
                        color = AccentAmber,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = TextSecondaryDark,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    val thoughtContent = @Composable {
                        Text(
                            text = thoughtText.trim(),
                            color = TextSecondaryDark,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    if (isExpanded) {
                        SelectionContainer {
                            thoughtContent()
                        }
                    } else {
                        thoughtContent()
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExecutedActionsSummary(actions: List<NoteCommandResult>) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        actions.forEach { action ->
            val bgCol = if (action.isSuccess) AccentEmerald.copy(alpha = 0.14f) else AccentRose.copy(alpha = 0.14f)
            val borderCol = if (action.isSuccess) AccentEmerald.copy(alpha = 0.4f) else AccentRose.copy(alpha = 0.4f)
            val textCol = if (action.isSuccess) AccentEmerald else AccentRose
            val icon = if (action.isSuccess) Icons.Default.CheckCircle else Icons.Default.Warning

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(bgCol)
                    .border(1.dp, borderCol, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = textCol,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = action.message.removePrefix("VIOLATION: "),
                        color = textCol,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

/**
 * Local Room DB Card rendered directly beneath assistant chat response.
 * Completely local, zero byte egress for private notes.
 */
@Composable
private fun LocalNoteCard(note: SharedNoteEntity) {
    val context = LocalContext.current
    val isEn = LocalAppStrings.current.language == AppLanguage.ENGLISH
    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
    val formattedDate = remember(note.updatedAt) {
        try {
            dateFormat.format(Date(note.updatedAt))
        } catch (e: Exception) {
            "${note.updatedAt}"
        }
    }

    val cardBorder = if (note.isPrivate) {
        BorderStroke(1.dp, AccentCyan.copy(alpha = 0.45f))
    } else {
        BorderStroke(1.dp, GlassBorderSubtle)
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = GlassSurfaceInner),
        border = cardBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            // Header: Category label & Copy button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Description,
                        contentDescription = null,
                        tint = AccentCyan,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    if (note.isPrivate) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(AccentCyan.copy(alpha = 0.16f))
                                .border(1.dp, AccentCyan.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = AccentCyan,
                                    modifier = Modifier.size(11.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isEn) "Private" else "Riêng tư",
                                    color = AccentCyan,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    } else {
                        Text(
                            text = if (isEn) "NOTE #${note.id}" else "GHI CHÚ #${note.id}",
                            color = TextSecondaryDark,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                IconButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("Note Content", "${note.title}\n\n${note.content}")
                        clipboard.setPrimaryClip(clip)
                        Toast.makeText(context, if (isEn) "Copied note content" else "Đã sao chép nội dung ghi chú", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = if (isEn) "Copy" else "Sao chép",
                        tint = TextSecondaryDark,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Title
            Text(
                text = note.title,
                color = TextPrimaryDark,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(4.dp))

            // Full content
            SelectionContainer {
                Text(
                    text = note.content.ifBlank { if (isEn) "(Empty note)" else "(Ghi chú chưa có nội dung)" },
                    color = if (note.content.isBlank()) TextMutedDark else TextSecondaryDark,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = if (isEn) "Updated: $formattedDate" else "Cập nhật lúc: $formattedDate",
                color = TextMutedDark,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun ErrorMessageCard(
    errorMessage: String,
    onRetry: () -> Unit,
    onOpenSettings: (() -> Unit)? = null
) {
    val strings = LocalAppStrings.current
    val isEn = strings.language == AppLanguage.ENGLISH
    val showSettingsAction = onOpenSettings != null && com.csorca.orcaaitu.domain.LiveAiChatHelper.isMissingKeyOrCodeError(errorMessage)
    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = AccentRose.copy(alpha = 0.12f)),
        border = BorderStroke(1.dp, AccentRose.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Error,
                    contentDescription = null,
                    tint = AccentRose,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = errorMessage,
                    color = AccentRose,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                if (showSettingsAction) {
                    TextButton(
                        onClick = { onOpenSettings?.invoke() },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (isEn) "Settings" else "Mở Cài đặt",
                            color = PrimaryIndigo,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                TextButton(
                    onClick = onRetry,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        tint = AccentCyan,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.retry, color = AccentCyan, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun EmptyConversationView(onSelectSuggestion: (String) -> Unit) {
    val isEn = LocalAppStrings.current.language == AppLanguage.ENGLISH
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(AccentCyan.copy(alpha = 0.14f))
                .border(1.dp, AccentCyan.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_aitu_logo),
                contentDescription = "AItu",
                modifier = Modifier.size(34.dp)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = if (isEn) "Messages & Notes Assistant" else "Trợ lý Ghi chú & Tin nhắn",
            color = TextPrimaryDark,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = if (isEn) {
                "Summarize messages quickly, review or update your personal notes — private content always stays safely on-device."
            } else {
                "Hỏi nhanh về tin nhắn gần đây, tìm lại hoặc cập nhật ghi chú cá nhân — nội dung riêng tư luôn được giữ an toàn trên máy."
            },
            color = TextSecondaryDark,
            fontSize = 13.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            lineHeight = 18.sp
        )

        Spacer(modifier = Modifier.height(24.dp))

        // Suggested Queries
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (isEn) "Suggested prompts:" else "Gợi ý câu hỏi:",
                color = TextMutedDark,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )

            val suggestions = if (isEn) {
                listOf(
                    "Summarize important messages from the last 24 hours",
                    "Review my private notes",
                    "Create a new note: Weekly work schedule",
                    "Overview of my notes catalog"
                )
            } else {
                listOf(
                    "Tóm tắt các tin nhắn quan trọng trong 24 giờ qua",
                    "Xem lại ghi chú riêng tư của tôi",
                    "Tạo ghi chú mới: Lịch công tác tuần này",
                    "Tổng quan danh mục kho ghi chú hiện có"
                )
            }

            suggestions.forEach { prompt ->
                Surface(
                    onClick = { onSelectSuggestion(prompt) },
                    shape = RoundedCornerShape(12.dp),
                    color = GlassSurfaceInner,
                    border = BorderStroke(1.dp, GlassBorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lightbulb,
                            contentDescription = null,
                            tint = AccentCyan,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = prompt,
                            color = TextPrimaryDark,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistantInputBar(
    inputText: String,
    onInputChanged: (String) -> Unit,
    isProcessing: Boolean,
    thinkingLevel: AssistantThinkingLevel,
    onThinkingLevelChanged: (AssistantThinkingLevel) -> Unit,
    onSend: () -> Unit,
    onCancel: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isEn = strings.language == AppLanguage.ENGLISH
    Surface(
        color = GlassSurfaceDark,
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            // Thinking level chip selector row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ThinkingLevelChip(
                    label = if (isEn) "⚡ Fast" else "⚡ Nhanh",
                    selected = thinkingLevel == AssistantThinkingLevel.FAST,
                    onClick = { onThinkingLevelChanged(AssistantThinkingLevel.FAST) },
                    modifier = Modifier.weight(1f)
                )
                ThinkingLevelChip(
                    label = if (isEn) "⚖ Balanced" else "⚖ Cân bằng",
                    selected = thinkingLevel == AssistantThinkingLevel.BALANCED,
                    onClick = { onThinkingLevelChanged(AssistantThinkingLevel.BALANCED) },
                    modifier = Modifier.weight(1f)
                )
                ThinkingLevelChip(
                    label = if (isEn) "🧠 Deep" else "🧠 Sâu sắc",
                    selected = thinkingLevel == AssistantThinkingLevel.DEEP,
                    onClick = { onThinkingLevelChanged(AssistantThinkingLevel.DEEP) },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = onInputChanged,
                    placeholder = {
                        Text(
                            text = if (isEn) "Ask assistant about messages, notes..." else "Hỏi trợ lý về tin nhắn, ghi chú...",
                            color = TextMutedDark,
                            fontSize = 13.5.sp
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextPrimaryDark,
                        unfocusedTextColor = TextPrimaryDark,
                        focusedContainerColor = GlassSurfaceInner,
                        unfocusedContainerColor = GlassSurfaceInner,
                        focusedBorderColor = AccentCyan,
                        unfocusedBorderColor = GlassBorderSubtle
                    ),
                    shape = RoundedCornerShape(22.dp),
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (!isProcessing && inputText.isNotBlank()) {
                                onSend()
                            }
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )

                if (isProcessing) {
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(AccentRose)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = if (isEn) "Cancel" else "Hủy phản hồi",
                            tint = PrimaryWhite,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = onSend,
                        enabled = inputText.isNotBlank(),
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(if (inputText.isNotBlank()) AccentCyan else GlassSurfaceInner)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = if (isEn) "Send" else "Gửi",
                            tint = if (inputText.isNotBlank()) BackgroundDark else TextMutedDark,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThinkingLevelChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val backgroundColor = if (selected) AccentCyan.copy(alpha = 0.18f) else GlassSurfaceInner.copy(alpha = 0.6f)
    val borderColor = if (selected) AccentCyan else GlassBorderSubtle
    val textColor = if (selected) AccentCyan else TextSecondaryDark
    val fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(backgroundColor)
            .border(BorderStroke(1.dp, borderColor), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 11.5.sp,
            fontWeight = fontWeight,
            maxLines = 1
        )
    }
}

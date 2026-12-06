package com.csorca.orcaaitu.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import com.csorca.orcaaitu.domain.InAppSessionRunState
import com.csorca.orcaaitu.domain.LiveAiChatHelper
import com.csorca.orcaaitu.data.preferences.AssistantThinkingLevel
import com.csorca.orcaaitu.service.FloatingBubbleService
import com.csorca.orcaaitu.domain.voice.VoiceBriefingManager
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.csorca.orcaaitu.ui.components.aituThemeShape
import com.csorca.orcaaitu.data.local.AppDatabase
import com.csorca.orcaaitu.data.local.NotificationEntity
import com.csorca.orcaaitu.data.local.getBestSummaryForSession
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.domain.alarm.SystemAlarmHelper
import com.csorca.orcaaitu.domain.filter.ParsedSummary
import com.csorca.orcaaitu.domain.filter.SummaryParser
import com.csorca.orcaaitu.ui.locale.AppLanguage
import com.csorca.orcaaitu.ui.locale.AppStrings
import com.csorca.orcaaitu.ui.locale.LocalAppStrings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Mic
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.csorca.orcaaitu.service.FloatingBubbleVoiceHelper
import com.csorca.orcaaitu.ui.components.AituIconKind
import com.csorca.orcaaitu.ui.components.AituVectorIcon
import com.csorca.orcaaitu.ui.components.SoundWaveVisualizerView
import com.csorca.orcaaitu.ui.components.aituThemedPanel
import com.csorca.orcaaitu.ui.components.pixelPanelFrame
import com.csorca.orcaaitu.ui.theme.AppThemePreset
import com.csorca.orcaaitu.ui.theme.LocalAituColors
import com.csorca.orcaaitu.worker.WorkScheduler
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay

@Composable
fun HistoryScreen(
    onOpenApiKeySettings: (() -> Unit)? = null,
    summarySelectionTrigger: Int = 0,
    onSummarySelectionTriggerConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val database = remember { AppDatabase.getDatabase(context) }
    val preferences = remember { com.csorca.orcaaitu.data.preferences.UserPreferences.getInstance(context) }
    val wallpaperPath by preferences.wallpaperPathFlow.collectAsState()
    val voiceManager = remember { VoiceBriefingManager.getInstance(context) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            voiceManager.stop()
        }
    }

    val shiftSummaries by database.summaryDao().getAllSummariesFlow().collectAsState(initial = emptyList())
    val smartAlarms by database.smartAlarmDao().getAllAlarmsFlow().collectAsState(initial = emptyList())
    val allAlarmMap = remember(smartAlarms) {
        smartAlarms.associateBy { it.alarmId }
    }
    val normalizedAlarmMap = remember(smartAlarms) {
        SystemAlarmHelper.buildNormalizedTitleMap(smartAlarms)
    }
    val pinnedTitles by preferences.pinnedTaskTitlesFlow.collectAsState()

    val sessions by preferences.sessionsFlow.collectAsState()
    val selectedSessionId by preferences.selectedSessionIdFlow.collectAsState()
    val queuedPromptsMap by preferences.queuedSessionPromptsFlow.collectAsState()
    val scheduledHours by preferences.scheduledHoursFlow.collectAsState()
    val activeSessionObj = remember(sessions, selectedSessionId) {
        sessions.find { it.id == selectedSessionId } ?: preferences.getSelectedSession()
    }
    val activeQueuedPrompts = queuedPromptsMap[activeSessionObj.id].orEmpty()
    val effectiveShiftHours = remember(activeSessionObj, scheduledHours) {
        if (!activeSessionObj.isMain && activeSessionObj.scheduledHours.isNotEmpty()) {
            activeSessionObj.scheduledHours
        } else {
            scheduledHours
        }
    }
    val nextShiftLabel = remember(effectiveShiftHours, activeQueuedPrompts.size) {
        WorkScheduler.findNextScheduledTimeLabel(effectiveShiftHours)
    }
    val displayedSummaries = remember(shiftSummaries, selectedSessionId) {
        shiftSummaries.filter { item ->
            if (selectedSessionId == com.csorca.orcaaitu.data.preferences.SummarySessionConfig.MAIN_SESSION_ID) {
                item.sessionId == com.csorca.orcaaitu.data.preferences.SummarySessionConfig.MAIN_SESSION_ID || item.sessionId.isBlank()
            } else {
                item.sessionId == selectedSessionId
            }
        }
    }

    val parsedSummaryCacheRef = remember { AtomicReference<Map<Long, Pair<String, ParsedSummary>>>(emptyMap()) }
    val parsedSummaryMap by produceState<Map<Long, ParsedSummary>>(
        initialValue = emptyMap(),
        key1 = displayedSummaries
    ) {
        value = withContext(Dispatchers.Default) {
            val prevCache = parsedSummaryCacheRef.get()
            val nextCache = HashMap<Long, Pair<String, ParsedSummary>>(displayedSummaries.size)
            val nextMap = HashMap<Long, ParsedSummary>(displayedSummaries.size)
            for (summary in displayedSummaries) {
                val cached = prevCache[summary.id]
                val parsed = if (cached != null && cached.first == summary.summaryContent) {
                    cached.second
                } else {
                    SummaryParser.parse(summary.summaryContent)
                }
                nextCache[summary.id] = summary.summaryContent to parsed
                nextMap[summary.id] = parsed
            }
            parsedSummaryCacheRef.set(nextCache)
            nextMap
        }
    }

    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var isSummarySelectionMode by remember { mutableStateOf(false) }
    var selectedSummaryIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showDeleteSummariesConfirm by remember { mutableStateOf(false) }
    LaunchedEffect(selectedTab) {
        if (selectedTab != 0) {
            isSummarySelectionMode = false
            selectedSummaryIds = emptySet()
        }
    }
    LaunchedEffect(selectedSessionId) {
        isSummarySelectionMode = false
        selectedSummaryIds = emptySet()
    }
    LaunchedEffect(displayedSummaries) {
        if (displayedSummaries.isEmpty()) {
            isSummarySelectionMode = false
            selectedSummaryIds = emptySet()
        } else if (selectedSummaryIds.isNotEmpty()) {
            val validIds = displayedSummaries.map { it.id }.toSet()
            if (!validIds.containsAll(selectedSummaryIds)) {
                selectedSummaryIds = selectedSummaryIds.intersect(validIds)
            }
        }
    }
    val inAppRunState by LiveAiChatHelper.inAppRunState.collectAsState()
    val showLiveCard = (inAppRunState.isRunning || !inAppRunState.errorMessage.isNullOrBlank()) &&
        (inAppRunState.sessionId.isBlank() || inAppRunState.sessionId == selectedSessionId)
    val strings = LocalAppStrings.current
    val isEn = strings.language == AppLanguage.ENGLISH
    val palette = LocalAituColors.current

    val summaryListState = rememberLazyListState()
    val notificationListState = rememberLazyListState()
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var headerHeightPx by remember { mutableIntStateOf(0) }
    var headerOffsetPx by remember { mutableFloatStateOf(0f) }
    val headerTopPaddingDp = with(density) { headerHeightPx.toDp() }
    val activeListState by rememberUpdatedState(if (selectedTab == 0) summaryListState else notificationListState)

    val nestedScrollConnection = remember(focusManager, keyboardController) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (kotlin.math.abs(available.y) > 2f) {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                }
                val canScroll = activeListState.canScrollForward || activeListState.canScrollBackward
                if (!canScroll) {
                    if (headerOffsetPx != 0f) headerOffsetPx = 0f
                    return Offset.Zero
                }
                if (headerHeightPx > 0) {
                    headerOffsetPx = (headerOffsetPx + available.y).coerceIn(-headerHeightPx.toFloat(), 0f)
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(selectedTab, selectedSessionId, displayedSummaries.isEmpty(), showLiveCard) {
        headerOffsetPx = 0f
    }

    LaunchedEffect(summarySelectionTrigger) {
        if (summarySelectionTrigger > 0) {
            selectedTab = 0
            headerOffsetPx = 0f
            if (displayedSummaries.isNotEmpty()) {
                isSummarySelectionMode = true
                selectedSummaryIds = emptySet()
                scope.launch { summaryListState.animateScrollToItem(0) }
            } else {
                isSummarySelectionMode = false
                selectedSummaryIds = emptySet()
                Toast.makeText(
                    context,
                    if (isEn) "No shift summaries to delete yet" else "Chưa có báo cáo phiên nào để xóa",
                    Toast.LENGTH_SHORT
                ).show()
            }
            onSummarySelectionTriggerConsumed()
        }
    }

    val topSummaryId = displayedSummaries.firstOrNull()?.id
    var previousTopSummaryId by remember(selectedSessionId) { mutableStateOf<Long?>(null) }
    LaunchedEffect(selectedSessionId, topSummaryId) {
        if (topSummaryId != null) {
            if (previousTopSummaryId != null && topSummaryId != previousTopSummaryId && selectedTab == 0) {
                headerOffsetPx = 0f
                summaryListState.animateScrollToItem(0)
            }
            previousTopSummaryId = topSummaryId
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .pointerInput(focusManager, keyboardController) {
                detectTapGestures(onTap = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                })
            }
            .padding(16.dp)
    ) {
        // Switch Tabs: Shift Summaries vs Raw Notifications (Only 2 clean tabs!)
        val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = palette.glassSurface,
            contentColor = palette.textPrimary,
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                    color = palette.primary
                )
            },
            divider = {},
            modifier = Modifier.then(
                if (isPixelNature) {
                    Modifier
                        .pixelPanelFrame(
                            accentColor = palette.primary,
                            cornerRadiusDp = 4.dp,
                            subtle = true
                        )
                        .clip(RoundedCornerShape(4.dp))
                } else {
                    Modifier
                        .border(1.dp, palette.glassBorder, RoundedCornerShape(12.dp))
                        .clip(RoundedCornerShape(12.dp))
                }
            )
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    selectedTab = 0
                },
                selectedContentColor = palette.textPrimary,
                unselectedContentColor = palette.textMuted,
                text = { Text("${strings.tabSummaries} (${displayedSummaries.size})", fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    selectedTab = 1
                },
                selectedContentColor = palette.textPrimary,
                unselectedContentColor = palette.textMuted,
                text = { NotificationTabTitle(database = database, label = strings.tabRawMessages) }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // GPU 1:1 Translation Container: Overlay Header sits above LazyColumn inside the same clipped Box
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .nestedScroll(nestedScrollConnection)
        ) {
            // Layer 1: Scrollable Content (Fixed layout bounds, zero re-measure on scroll)
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(180))
                },
                label = "HistoryTabTransition",
                modifier = Modifier.fillMaxSize()
            ) { currentTab ->
                when (currentTab) {
                    0 -> {
                        // Tab 1: Shift Summaries with 2-Part Section View
                        if (displayedSummaries.isEmpty() && !showLiveCard) {
                            val activeSession = sessions.find { it.id == selectedSessionId }
                            val emptyTitle = if (activeSession != null && !activeSession.isMain) {
                                "Chưa có tóm tắt cho phiên '${activeSession.name}'"
                            } else {
                                strings.emptySummariesTitle
                            }
                            val emptyDesc = if (activeSession != null && !activeSession.isMain) {
                                if (isEn) "Messages matching this session's whitelist will appear here." else "Các tin nhắn thuộc Whitelist của phiên này sẽ được hiển thị tại đây khi có tóm tắt mới."
                            } else {
                                strings.emptySummariesDesc
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = headerTopPaddingDp)
                            ) {
                                EmptyStateView(
                                    title = emptyTitle,
                                    desc = emptyDesc
                                )
                            }
                        } else {
                            LazyColumn(
                                state = summaryListState,
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                contentPadding = PaddingValues(top = headerTopPaddingDp, bottom = 80.dp)
                            ) {
                                if (showLiveCard) {
                                    item(key = "in_app_live_run_card") {
                                        InAppLiveRunCard(
                                            runState = inAppRunState,
                                            isEn = isEn,
                                            onRetry = {
                                                val targetSession = sessions.find { it.id == inAppRunState.sessionId }
                                                    ?: sessions.find { it.id == selectedSessionId }
                                                    ?: preferences.getSelectedSession()
                                                LiveAiChatHelper.startInAppSessionRun(
                                                    context = context.applicationContext,
                                                    session = targetSession,
                                                    query = inAppRunState.rawQuery,
                                                    isEnglish = isEn
                                                )
                                            },
                                            onDismissError = { LiveAiChatHelper.dismissInAppError() },
                                            onOpenSettings = onOpenApiKeySettings?.let { openSettings ->
                                                {
                                                    LiveAiChatHelper.dismissInAppError()
                                                    openSettings()
                                                }
                                            }
                                        )
                                    }
                                }
                                items(displayedSummaries, key = { it.id }) { item ->
                                    TwoPartSummaryCard(
                                        item = item,
                                        allAlarmMap = allAlarmMap,
                                        normalizedAlarmMap = normalizedAlarmMap,
                                        pinnedTitles = pinnedTitles,
                                        preParsed = parsedSummaryMap[item.id],
                                        isSelectionMode = isSummarySelectionMode,
                                        isSelected = item.id in selectedSummaryIds,
                                        onToggleSelect = {
                                            selectedSummaryIds = if (item.id in selectedSummaryIds) {
                                                selectedSummaryIds - item.id
                                            } else {
                                                selectedSummaryIds + item.id
                                            }
                                        },
                                        onCopy = { parsedSummary ->
                                            copyToClipboard(
                                                context,
                                                SummaryParser.formatForClipboard(
                                                    parsedSummary,
                                                    isEn
                                                )
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        HistoryNotificationsTab(
                            database = database,
                            notificationListState = notificationListState,
                            headerTopPadding = headerTopPaddingDp,
                            strings = strings,
                            onEmptyResetHeader = { headerOffsetPx = 0f },
                            onRequestClear = { showClearConfirmDialog = true },
                            onCopy = { content -> copyToClipboard(context, content) }
                        )
                    }
                }
            }

            // Layer 2: Collapsible Header Overlay driven purely on GPU graphicsLayer (0 re-layout frames)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .onSizeChanged { size ->
                        headerHeightPx = size.height
                        if (size.height > 0) {
                            headerOffsetPx = headerOffsetPx.coerceIn(-size.height.toFloat(), 0f)
                        }
                    }
                    .graphicsLayer {
                        translationY = headerOffsetPx
                        alpha = if (headerHeightPx > 0) (1f + headerOffsetPx / headerHeightPx).coerceIn(0f, 1f) else 1f
                    }
                    .padding(bottom = 10.dp)
            ) {
                HistoryAiPromptCard(
                    preferences = preferences,
                    database = database,
                    scope = scope,
                    isEn = isEn,
                    isRunning = inAppRunState.isRunning,
                    activeSessionId = activeSessionObj.id,
                    activeSessionName = activeSessionObj.name,
                    queuedPrompts = activeQueuedPrompts,
                    nextShiftLabel = nextShiftLabel,
                    onSubmitQuery = { query ->
                        val cleanQuery = query?.trim().orEmpty()
                        selectedTab = 0
                        headerOffsetPx = 0f
                        val targetSession = sessions.find { it.id == selectedSessionId }
                            ?: preferences.getSelectedSession()
                        val started = LiveAiChatHelper.startInAppSessionRun(
                            context = context.applicationContext,
                            session = targetSession,
                            query = cleanQuery,
                            isEnglish = isEn
                        )
                        if (started) {
                            scope.launch { summaryListState.animateScrollToItem(0) }
                        } else {
                            Toast.makeText(
                                context,
                                if (isEn) "AI is already summarizing, tap Stop first." else "AI đang chạy xử lý, hãy bấm Dừng nếu muốn hủy.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onStopRun = { LiveAiChatHelper.cancelInAppSessionRun() }
                )

                // Horizontal Session Tabs Bar (with discreet top-bar multi-delete toggle)
                if (selectedTab == 0 && (sessions.isNotEmpty() || isSummarySelectionMode)) {
                    Spacer(modifier = Modifier.height(8.dp))
                    if (isSummarySelectionMode) {
                        val allSelected = displayedSummaries.isNotEmpty() && selectedSummaryIds.size == displayedSummaries.size
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aituThemedPanel(
                                    isPixelNature = isPixelNature,
                                    fillColor = palette.glassSurface,
                                    borderColor = palette.rose.copy(alpha = 0.4f),
                                    accentColor = palette.rose,
                                    cornerRadiusDp = 12.dp,
                                    subtle = true
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isEn) "Selected ${selectedSummaryIds.size}" else "Đã chọn ${selectedSummaryIds.size}",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                TextButton(
                                    onClick = {
                                        selectedSummaryIds = if (allSelected) {
                                            emptySet()
                                        } else {
                                            displayedSummaries.map { it.id }.toSet()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    modifier = Modifier
                                        .height(28.dp)
                                        .defaultMinSize(minWidth = 1.dp)
                                ) {
                                    Text(
                                        text = if (allSelected) (if (isEn) "None" else "Bỏ chọn") else (if (isEn) "All" else "Chọn hết"),
                                        fontSize = 12.sp,
                                        color = palette.accent,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                                TextButton(
                                    enabled = selectedSummaryIds.isNotEmpty(),
                                    onClick = { showDeleteSummariesConfirm = true },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    modifier = Modifier
                                        .height(28.dp)
                                        .defaultMinSize(minWidth = 1.dp)
                                ) {
                                    Text(
                                        text = if (isEn) "Delete" else "Xóa",
                                        fontSize = 12.sp,
                                        color = if (selectedSummaryIds.isNotEmpty()) palette.rose else palette.textMuted,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        isSummarySelectionMode = false
                                        selectedSummaryIds = emptySet()
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    modifier = Modifier
                                        .height(28.dp)
                                        .defaultMinSize(minWidth = 1.dp)
                                ) {
                                    Text(
                                        text = if (isEn) "Cancel" else "Hủy",
                                        fontSize = 12.sp,
                                        color = palette.textSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    } else {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(sessions, key = { it.id }) { session ->
                                val isSelected = session.id == selectedSessionId
                                Surface(
                                    onClick = { preferences.setSelectedSessionId(session.id) },
                                    shape = RoundedCornerShape(if (isPixelNature) 4.dp else 16.dp),
                                    color = if (isSelected) palette.activePillBg else palette.glassSurface,
                                    border = BorderStroke(1.dp, if (isSelected) palette.activePillBg else palette.glassBorderSubtle),
                                    modifier = Modifier.height(32.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(text = session.iconEmoji, fontSize = 12.sp)
                                        Text(
                                            text = session.name,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) palette.activePillText else palette.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirmDialog) {
        var deleteCountdown by remember { mutableIntStateOf(3) }
        var confirmChecked by remember { mutableStateOf(false) }

        androidx.compose.runtime.LaunchedEffect(showClearConfirmDialog) {
            deleteCountdown = 3
            confirmChecked = false
            while (deleteCountdown > 0) {
                kotlinx.coroutines.delay(1000L)
                deleteCountdown--
            }
        }

        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text("Xác nhận xóa sạch tin nhắn?", fontWeight = FontWeight.Bold, color = palette.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Thao tác này sẽ xóa vĩnh viễn toàn bộ tin nhắn đã ghi nhận khỏi bộ nhớ tạm. Các bản tóm tắt ca đã tạo sẽ vẫn được giữ nguyên an toàn.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { confirmChecked = !confirmChecked }
                            .padding(vertical = 4.dp)
                    ) {
                        Checkbox(
                            checked = confirmChecked,
                            onCheckedChange = { confirmChecked = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = palette.rose,
                                uncheckedColor = palette.textMuted
                            )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Tôi chắc chắn muốn xóa toàn bộ tin nhắn",
                            color = palette.textPrimary,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = deleteCountdown == 0 && confirmChecked,
                    onClick = {
                        scope.launch {
                            database.notificationDao().clearAllNotifications()
                            Toast.makeText(context, "Đã xóa sạch bộ nhớ tạm tin nhắn!", Toast.LENGTH_SHORT).show()
                            showClearConfirmDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.rose,
                        disabledContainerColor = palette.surfaceVariant
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    val btnText = if (deleteCountdown > 0) "Chờ (${deleteCountdown}s)..." else "Xác nhận xóa ngay"
                    Text(
                        btnText,
                        color = if (deleteCountdown == 0 && confirmChecked) Color.White else palette.textMuted,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text("H\u1EE7y", color = palette.textSecondary)
                }
            },
            containerColor = palette.surface
        )
    }

    if (showDeleteSummariesConfirm && selectedSummaryIds.isNotEmpty()) {
        val countToDelete = selectedSummaryIds.size
        AlertDialog(
            onDismissRequest = { showDeleteSummariesConfirm = false },
            title = {
                Text(
                    text = if (isEn) "Delete $countToDelete report(s)?" else "Xóa $countToDelete báo cáo đã chọn?",
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
            },
            text = {
                Text(
                    text = if (isEn) {
                        "Selected shift reports will be permanently removed from history and future AI context."
                    } else {
                        "Các báo cáo ca đã chọn sẽ bị xóa vĩnh viễn khỏi lịch sử và ngữ cảnh các ca sau."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val ids = selectedSummaryIds.toList()
                        showDeleteSummariesConfirm = false
                        isSummarySelectionMode = false
                        selectedSummaryIds = emptySet()
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                database.summaryDao().deleteByIds(ids)
                            }
                            Toast.makeText(
                                context,
                                if (isEn) "Deleted ${ids.size} report(s)" else "Đã xóa ${ids.size} báo cáo",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.rose),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (isEn) "Delete" else "Xóa ngay",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteSummariesConfirm = false }) {
                    Text(if (isEn) "Cancel" else "Hủy", color = palette.textSecondary)
                }
            },
            containerColor = palette.surface
        )
    }
}

@Composable
private fun NotificationTabTitle(
    database: AppDatabase,
    label: String
) {
    val count by database.notificationDao().getRecentNotificationsCountFlow().collectAsState(initial = 0)
    Text("$label ($count)", fontWeight = FontWeight.Medium, fontSize = 13.sp)
}

@Composable
private fun HistoryNotificationsTab(
    database: AppDatabase,
    notificationListState: LazyListState,
    headerTopPadding: Dp,
    strings: AppStrings,
    onEmptyResetHeader: () -> Unit,
    onRequestClear: () -> Unit,
    onCopy: (String) -> Unit
) {
    val isEn = strings.language == AppLanguage.ENGLISH
    val palette = LocalAituColors.current
    val recentNotifications by database.notificationDao().getRecentNotificationsFlow().collectAsState(initial = emptyList())

    LaunchedEffect(recentNotifications.isEmpty()) {
        if (recentNotifications.isEmpty()) {
            onEmptyResetHeader()
        }
    }

    if (recentNotifications.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = headerTopPadding)
        ) {
            EmptyStateView(
                title = strings.emptyMessagesTitle,
                desc = strings.emptyMessagesDesc
            )
        }
    } else {
        LazyColumn(
            state = notificationListState,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(top = headerTopPadding, bottom = 80.dp)
        ) {
            item(key = "notif_sub_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.glassSurface, RoundedCornerShape(10.dp))
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isEn) "${recentNotifications.size} notifications" else "${recentNotifications.size} tin gần nhất",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary
                    )

                    OutlinedButton(
                        onClick = onRequestClear,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.rose),
                        border = BorderStroke(1.dp, palette.rose.copy(alpha = 0.5f))
                    ) {
                        AituVectorIcon(
                            kind = AituIconKind.TRASH,
                            tint = palette.rose,
                            size = 14.dp
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isEn) "Clear" else "X\u00F3a", color = palette.rose, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            items(recentNotifications, key = { it.id }) { notification ->
                RawNotificationCard(
                    notification = notification,
                    onCopy = { onCopy(notification.content) }
                )
            }
        }
    }
}

@Composable
private fun HistoryAiPromptCard(
    preferences: UserPreferences,
    database: AppDatabase,
    scope: CoroutineScope,
    isEn: Boolean,
    isRunning: Boolean,
    activeSessionId: String,
    activeSessionName: String,
    queuedPrompts: List<String>,
    nextShiftLabel: String?,
    onSubmitQuery: (String?) -> Unit,
    onStopRun: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val viewConfiguration = LocalViewConfiguration.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val thinkingLevel by preferences.assistantThinkingLevelFlow.collectAsState()
    var promptInput by rememberSaveable { mutableStateOf("") }
    var isDeferMode by rememberSaveable { mutableStateOf(false) }
    var showQueuedDialog by remember { mutableStateOf(false) }

    var isRecordingVoice by remember { mutableStateOf(false) }
    var isSlideCancelled by remember { mutableStateOf(false) }
    var isButtonPressed by remember { mutableStateOf(false) }

    val recognizerRef = remember { AtomicReference<SpeechRecognizer?>(null) }
    val soundWaveRef = remember { AtomicReference<SoundWaveVisualizerView?>(null) }
    val initialRecordedTextRef = remember { AtomicReference("") }
    val voiceAwaitingResultRef = remember { AtomicBoolean(false) }
    val safetyDestroyJobRef = remember { AtomicReference<Job?>(null) }

    val currentIsEn by rememberUpdatedState(isEn)
    val currentIsRunning by rememberUpdatedState(isRunning)
    val currentActiveSessionId by rememberUpdatedState(activeSessionId)
    val currentActiveSessionName by rememberUpdatedState(activeSessionName)
    val currentNextShiftLabel by rememberUpdatedState(nextShiftLabel)
    val currentPromptInput by rememberUpdatedState(promptInput)
    val currentIsDeferMode by rememberUpdatedState(isDeferMode)
    val palette = LocalAituColors.current
    val currentIsSlideCancelled by rememberUpdatedState(isSlideCancelled)
    val currentOnSubmitQuery by rememberUpdatedState(onSubmitQuery)
    val currentOnStopRun by rememberUpdatedState(onStopRun)

    fun cleanupVoiceSession(revertText: Boolean, destroyRecognizer: Boolean) {
        isRecordingVoice = false
        isButtonPressed = false
        soundWaveRef.get()?.apply {
            setCancelProgress(0f)
            stopVisualizer()
        }
        if (revertText) {
            voiceAwaitingResultRef.set(false)
            promptInput = initialRecordedTextRef.get()
        }
        isSlideCancelled = false
        if (destroyRecognizer) {
            safetyDestroyJobRef.getAndSet(null)?.cancel()
            voiceAwaitingResultRef.set(false)
            recognizerRef.getAndSet(null)?.let { rec ->
                try {
                    rec.cancel()
                    rec.destroy()
                } catch (_: Exception) {}
            }
        } else {
            recognizerRef.get()?.let { rec ->
                try {
                    rec.stopListening()
                } catch (_: Exception) {}
            }
            safetyDestroyJobRef.getAndSet(null)?.cancel()
            val timeoutJob = scope.launch {
                delay(3500L)
                voiceAwaitingResultRef.set(false)
                recognizerRef.getAndSet(null)?.let { rec ->
                    try {
                        rec.cancel()
                        rec.destroy()
                    } catch (_: Exception) {}
                }
            }
            safetyDestroyJobRef.set(timeoutJob)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            cleanupVoiceSession(revertText = false, destroyRecognizer = true)
        }
    }

    LaunchedEffect(activeSessionId) {
        if (isRecordingVoice || voiceAwaitingResultRef.get()) {
            cleanupVoiceSession(revertText = true, destroyRecognizer = true)
        }
    }

    val recordAudioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val msg = if (granted) {
            if (currentIsEn) "Microphone permission granted. Hold Send to speak!"
            else "Đã cấp quyền micro, hãy giữ nút Gửi để nói!"
        } else {
            if (currentIsEn) "Microphone permission is required for voice input."
            else "Cần cấp quyền micro để nhập liệu bằng giọng nói."
        }
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun startVoiceRecognitionSession(): Boolean {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return false
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            Toast.makeText(
                context,
                if (currentIsEn) "Speech recognition service is unavailable on this device." else "Thiết bị chưa hỗ trợ nhận diện giọng nói.",
                Toast.LENGTH_SHORT
            ).show()
            return false
        }

        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        initialRecordedTextRef.set(currentPromptInput)
        isSlideCancelled = false
        isRecordingVoice = true
        voiceAwaitingResultRef.set(true)
        soundWaveRef.get()?.apply {
            setCancelProgress(0f)
            startVisualizer()
        }

        return try {
            safetyDestroyJobRef.getAndSet(null)?.cancel()
            recognizerRef.getAndSet(null)?.let { prev ->
                try {
                    prev.cancel()
                    prev.destroy()
                } catch (_: Exception) {}
            }

            val recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
            recognizerRef.set(recognizer)
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {
                    if (recognizerRef.get() !== recognizer) return
                    soundWaveRef.get()?.setRmsDb(rmsdB)
                }
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    if (recognizerRef.get() !== recognizer) return
                    val message = when (error) {
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> if (currentIsEn) "Network connection error during voice recognition" else "Lỗi kết nối mạng khi nhận diện giọng nói"
                        SpeechRecognizer.ERROR_AUDIO -> if (currentIsEn) "Microphone audio recording error" else "Lỗi ghi âm từ microphone"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> if (currentIsEn) "Insufficient microphone permission" else "Chưa đủ quyền truy cập microphone"
                        else -> null
                    }
                    if (message != null) {
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    }
                    cleanupVoiceSession(revertText = false, destroyRecognizer = true)
                }
                override fun onResults(results: Bundle?) {
                    if (recognizerRef.get() !== recognizer) return
                    if (voiceAwaitingResultRef.get() && !currentIsSlideCancelled) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull()?.trim()
                        if (!text.isNullOrEmpty()) {
                            promptInput = FloatingBubbleVoiceHelper.combineTranscribedText(
                                initialRecordedTextRef.get(),
                                text
                            )
                        }
                    }
                    voiceAwaitingResultRef.set(false)
                    safetyDestroyJobRef.getAndSet(null)?.cancel()
                    if (recognizerRef.compareAndSet(recognizer, null)) {
                        try {
                            recognizer.destroy()
                        } catch (_: Exception) {}
                    }
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    if (recognizerRef.get() !== recognizer) return
                    if (voiceAwaitingResultRef.get() && !currentIsSlideCancelled) {
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull()?.trim()
                        if (!text.isNullOrEmpty()) {
                            promptInput = FloatingBubbleVoiceHelper.combineTranscribedText(
                                initialRecordedTextRef.get(),
                                text
                            )
                        }
                    }
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val speechIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                val langTag = if (currentIsEn) "en-US" else "vi-VN"
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, langTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            }
            recognizer.startListening(speechIntent)
            true
        } catch (_: Exception) {
            cleanupVoiceSession(revertText = false, destroyRecognizer = true)
            false
        }
    }

    fun handleSubmitOrQueue() {
        voiceAwaitingResultRef.set(false)
        focusManager.clearFocus()
        keyboardController?.hide()
        if (currentIsRunning) {
            currentOnStopRun()
            return
        }
        val trimmed = currentPromptInput.trim()
        if (currentIsDeferMode) {
            if (trimmed.isBlank()) {
                Toast.makeText(
                    context,
                    if (currentIsEn) "Type or hold Send to speak a note to queue." else "Hãy nhập hoặc giữ nút Gửi để nói lời nhắc đợi ca.",
                    Toast.LENGTH_SHORT
                ).show()
                return
            }
            preferences.enqueueSessionPrompt(currentActiveSessionId, trimmed)
            promptInput = ""
            val shiftTag = currentNextShiftLabel ?: if (currentIsEn) "next shift" else "ca sau"
            Toast.makeText(
                context,
                if (currentIsEn) "⏳ Queued for $shiftTag ($currentActiveSessionName)" else "⏳ Đã lưu đợi ca $shiftTag ($currentActiveSessionName)",
                Toast.LENGTH_SHORT
            ).show()
        } else {
            promptInput = ""
            currentOnSubmitQuery(trimmed)
        }
    }

    if (showQueuedDialog) {
        val shiftTitleTag = nextShiftLabel ?: if (isEn) "next shift" else "ca kế"
        AlertDialog(
            onDismissRequest = { showQueuedDialog = false },
            containerColor = palette.surface,
            title = {
                Text(
                    text = if (isEn) "Queued ($shiftTitleTag)" else "Ghi chú đợi ($shiftTitleTag)",
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = if (isEn) {
                            "Attached once to $activeSessionName on its next scheduled run:"
                        } else {
                            "Sẽ gửi kèm 1 lần cùng ca \"$activeSessionName\" vào giờ hẹn kế tiếp:"
                        },
                        color = palette.textSecondary,
                        fontSize = 12.sp
                    )
                    queuedPrompts.forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(palette.glassSurfaceInner, RoundedCornerShape(8.dp))
                                .border(1.dp, palette.amber.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${idx + 1}. $item",
                                color = palette.textPrimary,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    preferences.removeQueuedPrompt(activeSessionId, idx)
                                    if (queuedPrompts.size <= 1) showQueuedDialog = false
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                AituVectorIcon(
                                    kind = AituIconKind.TRASH,
                                    tint = palette.rose,
                                    size = 16.dp
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQueuedDialog = false }) {
                    Text(if (isEn) "Close" else "Đóng", color = palette.accent)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        preferences.clearQueuedPrompts(activeSessionId)
                        showQueuedDialog = false
                    }
                ) {
                    Text(if (isEn) "Clear all" else "Xóa hết", color = palette.rose)
                }
            }
        )
    }

    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isPixelNature) {
                    Modifier.pixelPanelFrame(
                        accentColor = if (isDeferMode) palette.amber else palette.accent,
                        cornerRadiusDp = 16.dp
                    )
                } else {
                    Modifier
                }
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = palette.glassSurface),
        border = if (isPixelNature) null else BorderStroke(1.dp, if (isDeferMode) palette.amber.copy(alpha = 0.45f) else palette.cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HistoryThinkingChip(
                        iconKind = AituIconKind.FAST,
                        label = if (isEn) "Fast" else "Nhanh",
                        selected = thinkingLevel == AssistantThinkingLevel.FAST,
                        onClick = {
                            preferences.setAssistantThinkingLevel(AssistantThinkingLevel.FAST)
                        }
                    )
                    HistoryThinkingChip(
                        iconKind = AituIconKind.BALANCED,
                        label = if (isEn) "Balanced" else "Cân bằng",
                        selected = thinkingLevel == AssistantThinkingLevel.BALANCED,
                        onClick = {
                            preferences.setAssistantThinkingLevel(AssistantThinkingLevel.BALANCED)
                        }
                    )
                    HistoryThinkingChip(
                        iconKind = AituIconKind.DEEP,
                        label = if (isEn) "Deep" else "Sâu sắc",
                        selected = thinkingLevel == AssistantThinkingLevel.DEEP,
                        onClick = {
                            preferences.setAssistantThinkingLevel(AssistantThinkingLevel.DEEP)
                        }
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                if (!isRecordingVoice && !isRunning) {
                    val isPixelChip = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
                    Surface(
                        onClick = { isDeferMode = !isDeferMode },
                        shape = aituThemeShape(isPixelChip, 12.dp),
                        color = if (isDeferMode) palette.amber.copy(alpha = 0.20f) else palette.glassSurfaceInner,
                        border = BorderStroke(
                            1.dp,
                            if (isDeferMode) palette.amber else palette.glassBorderSubtle
                        ),
                        modifier = Modifier.height(27.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 9.dp)
                        ) {
                            AituVectorIcon(
                                kind = AituIconKind.HOURGLASS,
                                tint = if (isDeferMode) palette.amber else palette.textSecondary,
                                size = 14.dp
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }

                Surface(
                    onClick = {
                            if (!FloatingBubbleService.isOverlayPermissionGranted(context)) {
                                Toast.makeText(
                                    context,
                                    if (isEn) "Please grant 'Display over other apps' permission to open the chat bubble." else "Vui lòng cấp quyền 'Hiển thị trên ứng dụng khác' để mở bong bóng chat.",
                                    Toast.LENGTH_LONG
                                ).show()
                                try {
                                    context.startActivity(FloatingBubbleService.getOverlayPermissionIntent(context))
                                } catch (_: Throwable) {}
                                return@Surface
                            }
                            scope.launch {
                                val selectedId = preferences.getSelectedSessionId()
                                val sessionRecord = database.summaryDao().getBestSummaryForSession(selectedId)
                                val activeSession = preferences.getSelectedSession()
                                val content = sessionRecord?.summaryContent?.ifBlank { null }
                                    ?: (if (isEn) "No summaries recorded yet for session ${activeSession.name}. Bubble is ready!" else "Chưa có bản tóm tắt nào cho ca ${activeSession.name}. Bong bóng đã sẵn sàng!")
                                FloatingBubbleService.show(
                                    context = context,
                                    summaryContent = content,
                                    modelInfo = sessionRecord?.modelInfo ?: "${activeSession.iconEmoji} ${activeSession.name}",
                                    sessionId = selectedId
                                )
                                Toast.makeText(context, if (isEn) "Opened chat bubble (${activeSession.name})!" else "Đã mở bong bóng chat (${activeSession.name})!", Toast.LENGTH_SHORT).show()
                            }
                        },
                        shape = aituThemeShape(!palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE, 12.dp),
                        color = palette.glassSurfaceInner,
                        border = BorderStroke(1.dp, palette.glassBorderSubtle),
                        modifier = Modifier.height(27.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 9.dp)
                        ) {
                            AituVectorIcon(
                                kind = AituIconKind.CHAT_BUBBLE,
                                tint = palette.accent,
                                active = true,
                                secondaryFill = palette.accent.copy(alpha = 0.16f),
                                size = 14.dp
                            )
                        }
                    }
            }

            if (queuedPrompts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                val shiftTag = nextShiftLabel?.let {
                    if (isEn) "Next $it" else "Đợi ca $it"
                } ?: if (isEn) "Queued" else "Đợi ca"
                val queuedBannerShape = aituThemeShape(
                    !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE,
                    10.dp
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(queuedBannerShape)
                        .background(palette.amber.copy(alpha = 0.12f))
                        .border(1.dp, palette.amber.copy(alpha = 0.4f), queuedBannerShape)
                        .clickable { showQueuedDialog = true }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        AituVectorIcon(kind = AituIconKind.HOURGLASS, tint = palette.amber, size = 12.dp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "$shiftTag (${queuedPrompts.size}): ${queuedPrompts.last()}",
                            color = palette.amber,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    AituVectorIcon(
                        kind = AituIconKind.CLOSE,
                        tint = palette.amber,
                        size = 15.dp,
                        modifier = Modifier.clickable { preferences.clearQueuedPrompts(activeSessionId) }
                    )
                }
            }

            AnimatedVisibility(visible = isRecordingVoice) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.surfaceVariant)
                        .border(
                            1.dp,
                            if (isSlideCancelled) palette.rose else palette.accent.copy(alpha = 0.55f),
                            RoundedCornerShape(14.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    AndroidView(
                        factory = { ctx ->
                            SoundWaveVisualizerView(ctx).also { wave ->
                                soundWaveRef.set(wave)
                                wave.startVisualizer()
                            }
                        },
                        onRelease = { wave ->
                            wave.stopVisualizer()
                            soundWaveRef.compareAndSet(wave, null)
                        },
                        modifier = Modifier
                            .width(120.dp)
                            .height(22.dp)
                    )
                    Text(
                        text = if (isSlideCancelled) {
                            if (isEn) "Release to cancel" else "Thả để huỷ"
                        } else {
                            if (isEn) "‹ Slide left to cancel" else "‹ Trượt sang trái để huỷ"
                        },
                        color = if (isSlideCancelled) palette.rose else palette.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = promptInput,
                    onValueChange = { newText ->
                        voiceAwaitingResultRef.set(false)
                        promptInput = newText
                    },
                    modifier = Modifier.weight(1f),
                    placeholder = {
                        Text(
                            text = when {
                                isDeferMode && isEn -> "Queue note for next scheduled shift..."
                                isDeferMode -> "Nhập lời nhắc gửi đợi ca cố định..."
                                isEn -> "Ask AItu or give a command..."
                                else -> "Hỏi AItu hoặc ra lệnh..."
                            },
                            fontSize = 13.sp,
                            color = palette.textMuted
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.glassSurfaceInner,
                        unfocusedContainerColor = palette.glassSurfaceInner,
                        focusedBorderColor = if (isDeferMode) palette.amber else palette.accent,
                        unfocusedBorderColor = if (isDeferMode) palette.amber.copy(alpha = 0.45f) else palette.glassBorderSubtle,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary,
                        cursorColor = if (isDeferMode) palette.amber else palette.accent
                    ),
                    shape = RoundedCornerShape(20.dp),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (isRunning) return@KeyboardActions
                            handleSubmitOrQueue()
                        }
                    )
                )

                Spacer(modifier = Modifier.width(8.dp))

                val buttonScale = when {
                    isRecordingVoice -> 1.15f
                    isButtonPressed -> 0.94f
                    else -> 1f
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                down.consume()
                                val downX = down.position.x
                                val downY = down.position.y
                                val touchSlopPx = viewConfiguration.touchSlop
                                val cancelThresholdPx = with(density) {
                                    FloatingBubbleVoiceHelper.CANCEL_THRESHOLD_DP.dp.toPx()
                                }

                                var isHoldTriggered = false
                                var isSlopExceeded = false
                                var hasCrossedThreshold = false
                                var gestureSlideCancelled = false
                                isButtonPressed = true

                                val holdJob = if (!currentIsRunning) {
                                    scope.launch {
                                        delay(FloatingBubbleVoiceHelper.HOLD_THRESHOLD_MS)
                                        if (!isSlopExceeded) {
                                            val started = startVoiceRecognitionSession()
                                            if (started) {
                                                isHoldTriggered = true
                                            } else {
                                                isSlopExceeded = true
                                                isButtonPressed = false
                                            }
                                        }
                                    }
                                } else null

                                var gestureFinishedCleanly = false
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                            ?: event.changes.firstOrNull()
                                        if (change == null || !change.pressed) {
                                            gestureFinishedCleanly = change != null &&
                                                !change.isConsumed &&
                                                change.changedToUpIgnoreConsumed()
                                            break
                                        }

                                        if (!isHoldTriggered) {
                                            val dx = kotlin.math.abs(change.position.x - downX)
                                            val dy = kotlin.math.abs(change.position.y - downY)
                                            if (dx > touchSlopPx || dy > touchSlopPx) {
                                                isSlopExceeded = true
                                                holdJob?.cancel()
                                                isButtonPressed = false
                                            }
                                        } else {
                                            change.consume()
                                            val progress = FloatingBubbleVoiceHelper.calculateCancelProgress(
                                                downX = downX,
                                                currentX = change.position.x,
                                                thresholdPx = cancelThresholdPx
                                            )
                                            soundWaveRef.get()?.setCancelProgress(progress)
                                            val isExceeded = FloatingBubbleVoiceHelper.isCancelThresholdExceeded(
                                                downX = downX,
                                                currentX = change.position.x,
                                                thresholdPx = cancelThresholdPx
                                            )
                                            if (FloatingBubbleVoiceHelper.didCrossCancelThreshold(hasCrossedThreshold, isExceeded)) {
                                                hasCrossedThreshold = true
                                                gestureSlideCancelled = true
                                                isSlideCancelled = true
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            } else if (FloatingBubbleVoiceHelper.didRevertFromCancel(hasCrossedThreshold, isExceeded)) {
                                                hasCrossedThreshold = false
                                                gestureSlideCancelled = false
                                                isSlideCancelled = false
                                            }
                                        }
                                    }
                                } finally {
                                    holdJob?.cancel()
                                    isButtonPressed = false
                                    if (!gestureFinishedCleanly && isHoldTriggered) {
                                        cleanupVoiceSession(revertText = true, destroyRecognizer = true)
                                    }
                                }

                                if (gestureFinishedCleanly) {
                                    val action = FloatingBubbleVoiceHelper.resolveTouchAction(
                                        isHoldTriggered = isHoldTriggered,
                                        isSlideCancelled = gestureSlideCancelled,
                                        isSlopExceeded = isSlopExceeded
                                    )
                                    when (action) {
                                        FloatingBubbleVoiceHelper.TouchAction.TAP -> {
                                            handleSubmitOrQueue()
                                        }
                                        FloatingBubbleVoiceHelper.TouchAction.HOLD_RELEASE_CANCEL -> {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            cleanupVoiceSession(revertText = true, destroyRecognizer = true)
                                        }
                                        FloatingBubbleVoiceHelper.TouchAction.HOLD_RELEASE_COMMIT -> {
                                            cleanupVoiceSession(revertText = false, destroyRecognizer = false)
                                        }
                                        FloatingBubbleVoiceHelper.TouchAction.HOLD_START,
                                        FloatingBubbleVoiceHelper.TouchAction.IGNORE -> Unit
                                    }
                                }
                            }
                        }
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .scale(buttonScale)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isRecordingVoice && isSlideCancelled -> palette.rose.copy(alpha = 0.22f)
                                    isRecordingVoice -> palette.accent.copy(alpha = 0.22f)
                                    isRunning -> palette.rose.copy(alpha = 0.18f)
                                    isDeferMode && promptInput.isNotBlank() -> palette.amber
                                    isDeferMode -> palette.amber.copy(alpha = 0.16f)
                                    promptInput.isNotBlank() -> palette.primary
                                    else -> palette.glassSurfaceInner
                                }
                            )
                            .border(
                                1.dp,
                                when {
                                    isRecordingVoice && isSlideCancelled -> palette.rose
                                    isRecordingVoice -> palette.accent
                                    isRunning -> palette.rose.copy(alpha = 0.7f)
                                    isDeferMode -> palette.amber
                                    promptInput.isNotBlank() -> palette.primary
                                    else -> palette.glassBorderSubtle
                                },
                                CircleShape
                            )
                    ) {
                        when {
                            isRecordingVoice -> AituVectorIcon(
                                kind = AituIconKind.MIC,
                                tint = if (isSlideCancelled) palette.rose else palette.accent,
                                size = 18.dp
                            )
                            isRunning -> AituVectorIcon(
                                kind = AituIconKind.STOP_SQUARE,
                                tint = palette.rose,
                                size = 18.dp
                            )
                            isDeferMode -> AituVectorIcon(
                                kind = AituIconKind.HOURGLASS,
                                tint = if (promptInput.isNotBlank()) palette.onPrimary else palette.amber,
                                size = 17.dp
                            )
                            else -> AituVectorIcon(
                                kind = AituIconKind.SEND_ARROW,
                                tint = if (promptInput.isNotBlank()) palette.onPrimary else palette.textSecondary,
                                size = 18.dp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InAppLiveRunCard(
    runState: InAppSessionRunState,
    isEn: Boolean,
    onRetry: () -> Unit,
    onDismissError: () -> Unit,
    onOpenSettings: (() -> Unit)? = null
) {
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    val isError = !runState.isRunning && !runState.errorMessage.isNullOrBlank()
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isPixelNature) {
                    Modifier.pixelPanelFrame(
                        accentColor = if (isError) palette.rose else palette.accent,
                        cornerRadiusDp = 16.dp
                    )
                } else {
                    Modifier
                }
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isError) palette.rose.copy(alpha = 0.10f) else palette.glassSurface
        ),
        border = if (isPixelNature) null else BorderStroke(
            1.dp,
            if (isError) palette.rose.copy(alpha = 0.5f) else palette.accent.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (runState.isRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = palette.accent
                        )
                    }
                    Text(
                        text = if (isError) {
                            runState.errorMessage.orEmpty()
                        } else {
                            runState.statusText.ifBlank {
                                if (isEn) "Running in background..." else "Đang xử lý ngầm..."
                            }
                        },
                        color = if (isError) palette.rose else palette.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                if (isError) {
                    IconButton(
                        onClick = onDismissError,
                        modifier = Modifier.size(28.dp)
                    ) {
                        AituVectorIcon(
                            kind = AituIconKind.CLOSE,
                            tint = palette.textMuted,
                            size = 16.dp
                        )
                    }
                }
            }

            if (isError) {
                val showSettingsAction = onOpenSettings != null && LiveAiChatHelper.isMissingKeyOrCodeError(runState.errorMessage)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showSettingsAction) {
                        TextButton(
                            onClick = { onOpenSettings?.invoke() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (isEn) "Settings" else "Mở Cài đặt",
                                color = palette.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    TextButton(
                        onClick = onRetry,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        AituVectorIcon(
                            kind = AituIconKind.RESTORE,
                            tint = palette.accent,
                            size = 15.dp
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isEn) "Retry" else "Thử lại",
                            color = palette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (runState.isRunning && runState.livePreview.isNotBlank()) {
                Text(
                    text = "${runState.livePreview} ▌",
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            }
        }
    }
}

@Composable
private fun HistoryThinkingChip(
    iconKind: AituIconKind,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    Surface(
        onClick = onClick,
        shape = aituThemeShape(isPixelNature, 12.dp),
        color = if (selected) palette.accent.copy(alpha = 0.16f) else palette.glassSurfaceInner,
        border = BorderStroke(1.dp, if (selected) palette.accent else palette.glassBorderSubtle),
        modifier = Modifier.height(27.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
        ) {
            AituVectorIcon(
                kind = iconKind,
                tint = if (selected) palette.accent else palette.textSecondary,
                active = selected,
                secondaryFill = palette.accent.copy(alpha = 0.18f),
                size = 12.dp
            )
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) (if (palette.isLight) palette.accent else palette.textPrimary) else palette.textSecondary
            )
        }
    }
}

private val RAW_NOTIF_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm • dd/MM", Locale.getDefault())

@Composable
fun RawNotificationCard(
    notification: NotificationEntity,
    onCopy: () -> Unit
) {
    val timeFormatted = remember(notification.timestamp) {
        Instant.ofEpochMilli(notification.timestamp)
            .atZone(ZoneId.systemDefault())
            .format(RAW_NOTIF_TIME_FORMATTER)
    }

    var isExpanded by remember { mutableStateOf(false) }
    val isLongContent = notification.content.length > 100

    val palette = LocalAituColors.current
    val (appTitle, appColor) = remember(notification.appPackage, palette.primary) {
        when {
            notification.appPackage.equals("com.csorca.orcaaitu", ignoreCase = true) -> "AItu" to palette.primary
            notification.appPackage.contains("zalo", ignoreCase = true) -> "Zalo" to Color(0xFF0068FF)
            notification.appPackage.contains("telegram", ignoreCase = true) -> "Telegram" to Color(0xFF229ED9)
            notification.appPackage.contains("orca", ignoreCase = true) || notification.appPackage.contains("messenger", ignoreCase = true) -> "Messenger" to Color(0xFF0084FF)
            else -> notification.appName to palette.accent
        }
    }

    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isPixelNature) {
                    Modifier.pixelPanelFrame(
                        accentColor = appColor,
                        cornerRadiusDp = 4.dp,
                        subtle = true
                    )
                } else {
                    Modifier.border(1.dp, palette.glassBorder, RoundedCornerShape(12.dp))
                }
            ),
        shape = aituThemeShape(isPixelNature, 12.dp),
        colors = CardDefaults.cardColors(containerColor = palette.glassSurface)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    val badgeShape = aituThemeShape(isPixelNature, 6.dp)
                    Box(
                        modifier = Modifier
                            .background(appColor.copy(alpha = 0.2f), badgeShape)
                            .border(1.dp, appColor.copy(alpha = 0.4f), badgeShape)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = appTitle,
                            color = appColor,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Text(
                        text = notification.sender,
                        color = palette.textPrimary,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .background(
                                if (notification.isProcessed) palette.emerald.copy(alpha = 0.15f) else palette.accent.copy(alpha = 0.15f),
                                aituThemeShape(isPixelNature, 6.dp)
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (notification.isProcessed) "Đã tóm tắt" else "Chờ tóm tắt",
                            color = if (notification.isProcessed) palette.emerald else palette.accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Text(
                        text = timeFormatted,
                        color = palette.textMuted,
                        fontSize = 10.sp
                    )

                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier.size(28.dp)
                    ) {
                        AituVectorIcon(
                            kind = AituIconKind.COPY,
                            tint = palette.textMuted,
                            size = 14.dp
                        )
                    }
                }
            }

            val bodyBoxShape = aituThemeShape(isPixelNature, 8.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.glassSurfaceInner, bodyBoxShape)
                    .border(1.dp, palette.glassBorderSubtle, bodyBoxShape)
                    .animateContentSize()
                    .clickable(enabled = isLongContent) { isExpanded = !isExpanded }
                    .padding(10.dp)
            ) {
                Column {
                    Text(
                        text = notification.content,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        lineHeight = 18.sp,
                        maxLines = if (isExpanded || !isLongContent) Int.MAX_VALUE else 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isLongContent) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isExpanded) "Thu gọn ▲" else "Xem thêm ▼",
                            color = palette.accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyStateView(title: String, desc: String) {
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 60.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .then(
                        if (isPixelNature) {
                            Modifier
                                .background(palette.surface, RoundedCornerShape(4.dp))
                                .pixelPanelFrame(
                                    accentColor = palette.primary,
                                    cornerRadiusDp = 4.dp,
                                    subtle = true
                                )
                        } else {
                            Modifier
                                .background(palette.surface, CircleShape)
                                .border(1.dp, palette.glassBorderSubtle, CircleShape)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                AituVectorIcon(
                    kind = AituIconKind.HISTORY,
                    tint = palette.textMuted,
                    size = 34.dp
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary
            )
            Text(
                text = desc,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textMuted,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("AItu Summary", text)
    clipboard.setPrimaryClip(clip)
    Toast.makeText(context, "Đã sao chép nội dung vào bộ nhớ tạm!", Toast.LENGTH_SHORT).show()
}

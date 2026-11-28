package com.orca.orcaauto.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import com.orca.orcaauto.worker.WorkScheduler
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import com.orca.orcaauto.ui.components.AssistantChatSheet
import com.orca.orcaauto.data.preferences.AssistantThinkingLevel
import com.orca.orcaauto.service.FloatingBubbleService
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.orca.orcaauto.domain.voice.VoiceBriefingManager
import com.orca.orcaauto.service.ChatIntentManager
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.orca.orcaauto.data.local.AppDatabase
import com.orca.orcaauto.data.local.NotificationEntity
import com.orca.orcaauto.data.local.SmartAlarmEntity
import com.orca.orcaauto.data.local.SmartAlarmStatus
import com.orca.orcaauto.data.local.SummaryHistoryEntity
import com.orca.orcaauto.data.local.getBestSummaryForSession
import com.orca.orcaauto.data.preferences.UserPreferences
import com.orca.orcaauto.domain.alarm.AlarmCascadeMode
import com.orca.orcaauto.domain.alarm.SystemAlarmHelper
import com.orca.orcaauto.domain.filter.ParsedSummary
import com.orca.orcaauto.domain.filter.SummaryParser
import com.orca.orcaauto.domain.filter.TaskItem
import com.orca.orcaauto.domain.filter.TaskStatus
import com.orca.orcaauto.ui.locale.AppLanguage
import com.orca.orcaauto.ui.locale.LocalAppStrings
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Locale
import com.orca.orcaauto.ui.theme.AccentCyan
import com.orca.orcaauto.ui.theme.AccentEmerald
import com.orca.orcaauto.ui.theme.AccentRose
import com.orca.orcaauto.ui.theme.BackgroundDark
import com.orca.orcaauto.ui.theme.CardBorder
import com.orca.orcaauto.ui.theme.GlassBorder
import com.orca.orcaauto.ui.theme.GlassBorderSubtle
import com.orca.orcaauto.ui.theme.GlassSurfaceCard
import com.orca.orcaauto.ui.theme.GlassSurfaceDark
import com.orca.orcaauto.ui.theme.GlassSurfaceInner
import com.orca.orcaauto.ui.theme.PrimaryIndigo
import com.orca.orcaauto.ui.theme.SurfaceDark
import com.orca.orcaauto.ui.theme.SurfaceVariantDark
import com.orca.orcaauto.ui.theme.TextMutedDark
import com.orca.orcaauto.ui.theme.TextPrimaryDark
import com.orca.orcaauto.ui.theme.TextSecondaryDark

@Composable
fun HistoryScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val database = remember { AppDatabase.getDatabase(context) }
    val preferences = remember { com.orca.orcaauto.data.preferences.UserPreferences.getInstance(context) }
    val wallpaperPath by preferences.wallpaperPathFlow.collectAsState()
    val voiceManager = remember { VoiceBriefingManager.getInstance(context) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            voiceManager.stop()
        }
    }

    val shiftSummaries by database.summaryDao().getAllSummariesFlow().collectAsState(initial = emptyList())
    val recentNotifications by database.notificationDao().getRecentNotificationsFlow().collectAsState(initial = emptyList())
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
    val displayedSummaries = remember(shiftSummaries, selectedSessionId) {
        shiftSummaries.filter { item ->
            if (selectedSessionId == com.orca.orcaauto.data.preferences.SummarySessionConfig.MAIN_SESSION_ID) {
                item.sessionId == com.orca.orcaauto.data.preferences.SummarySessionConfig.MAIN_SESSION_ID || item.sessionId.isBlank()
            } else {
                item.sessionId == selectedSessionId
            }
        }
    }

    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var promptInput by rememberSaveable { mutableStateOf("") }
    var activeChatQuery by rememberSaveable { mutableStateOf<String?>(null) }
    var showAssistantSheet by rememberSaveable { mutableStateOf(false) }
    val thinkingLevel by preferences.assistantThinkingLevelFlow.collectAsState()
    val strings = LocalAppStrings.current
    val isEn = strings.language == AppLanguage.ENGLISH
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val summaryListState = rememberLazyListState()
    val notificationListState = rememberLazyListState()
    val density = LocalDensity.current
    var headerHeightPx by remember { mutableIntStateOf(0) }
    var headerOffsetPx by remember { mutableFloatStateOf(0f) }
    val headerTopPaddingDp = with(density) { headerHeightPx.toDp() }
    val activeListState by rememberUpdatedState(if (selectedTab == 0) summaryListState else notificationListState)

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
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

    LaunchedEffect(selectedTab, selectedSessionId, displayedSummaries.isEmpty(), recentNotifications.isEmpty()) {
        headerOffsetPx = 0f
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .padding(16.dp)
    ) {
        // Fixed Top Bar: Title Header & TabRow
        Text(
            text = if (isEn) "AI Memory & Tasks" else "Trí nhớ AI",
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimaryDark,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = if (isEn) "Shift summaries & automated task dispatch" else "Báo cáo ca & Nhiệm vụ tự động",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondaryDark
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Switch Tabs: Shift Summaries vs Raw Notifications (Only 2 clean tabs!)
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = GlassSurfaceDark,
            contentColor = AccentCyan,
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                    color = PrimaryIndigo
                )
            },
            modifier = Modifier.border(1.dp, GlassBorder, RoundedCornerShape(12.dp))
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("${strings.tabSummaries} (${displayedSummaries.size})", fontWeight = FontWeight.Medium, fontSize = 13.sp) }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("${strings.tabRawMessages} (${recentNotifications.size})", fontWeight = FontWeight.Medium, fontSize = 13.sp) }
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
                        if (displayedSummaries.isEmpty()) {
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
                                items(displayedSummaries, key = { it.id }) { item ->
                                    TwoPartSummaryCard(
                                        item = item,
                                        allAlarmMap = allAlarmMap,
                                        normalizedAlarmMap = normalizedAlarmMap,
                                        pinnedTitles = pinnedTitles,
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
                        // Tab 2: Raw Logged Notifications (Last 24h, bounded capacity 200, 100 unprocessed)
                        if (recentNotifications.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = headerTopPaddingDp)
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
                                contentPadding = PaddingValues(top = headerTopPaddingDp, bottom = 80.dp)
                            ) {
                                item(key = "notif_sub_header") {
                                    // Sub-header bar with count and clear button
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(SurfaceDark, RoundedCornerShape(10.dp))
                                            .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = "Đang lưu trữ ${recentNotifications.size} tin gần nhất",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = TextPrimaryDark
                                            )
                                            Text(
                                                text = "Lưu trữ tối đa 200 tin trong 24h • Tối đa 100 tin chưa đọc",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextMutedDark,
                                                fontSize = 11.sp
                                            )
                                        }

                                        OutlinedButton(
                                            onClick = { showClearConfirmDialog = true },
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentRose),
                                            border = BorderStroke(1.dp, AccentRose.copy(alpha = 0.5f))
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "X\u00F3a",
                                                tint = AccentRose,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("X\u00F3a s\u1EA1ch", color = AccentRose, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                items(recentNotifications, key = { it.id }) { notification ->
                                    RawNotificationCard(
                                        notification = notification,
                                        onCopy = { copyToClipboard(context, notification.content) }
                                    )
                                }
                            }
                        }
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
                    .background(
                        if (wallpaperPath != null) Color(0xE009090B) else BackgroundDark.copy(alpha = 0.96f),
                        RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)
                    )
                    .padding(bottom = 10.dp)
            ) {
                // In-App AI Prompt Card (Hỏi AItu / Ra lệnh như trong bóng chat)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = GlassSurfaceCard),
                    border = BorderStroke(1.dp, CardBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        // Top row: Thinking Level Chips + Open Bubble Button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                HistoryThinkingChip(
                                    label = if (isEn) "⚡ Fast" else "⚡ Nhanh",
                                    selected = thinkingLevel == AssistantThinkingLevel.FAST,
                                    onClick = {
                                        preferences.setAssistantThinkingLevel(AssistantThinkingLevel.FAST)
                                    }
                                )
                                HistoryThinkingChip(
                                    label = if (isEn) "⚖ Balanced" else "⚖ Cân bằng",
                                    selected = thinkingLevel == AssistantThinkingLevel.BALANCED,
                                    onClick = {
                                        preferences.setAssistantThinkingLevel(AssistantThinkingLevel.BALANCED)
                                    }
                                )
                                HistoryThinkingChip(
                                    label = if (isEn) "🧠 Deep" else "🧠 Sâu sắc",
                                    selected = thinkingLevel == AssistantThinkingLevel.DEEP,
                                    onClick = {
                                        preferences.setAssistantThinkingLevel(AssistantThinkingLevel.DEEP)
                                    }
                                )
                            }

                            // Compact Bubble Action Pill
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
                                shape = RoundedCornerShape(12.dp),
                                color = GlassSurfaceInner,
                                border = BorderStroke(1.dp, GlassBorderSubtle),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ChatBubbleOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(12.dp),
                                        tint = AccentCyan
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (isEn) "Bubble" else "Bong bóng",
                                        fontSize = 11.sp,
                                        color = TextPrimaryDark,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Input Bar with Send Button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = promptInput,
                                onValueChange = { promptInput = it },
                                modifier = Modifier.weight(1f),
                                placeholder = {
                                    Text(
                                        text = if (isEn) "Ask AItu or give a command..." else "Hỏi AItu hoặc ra lệnh...",
                                        fontSize = 13.sp,
                                        color = TextMutedDark
                                    )
                                },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = GlassSurfaceInner,
                                    unfocusedContainerColor = GlassSurfaceInner,
                                    focusedBorderColor = AccentCyan,
                                    unfocusedBorderColor = GlassBorderSubtle,
                                    focusedTextColor = TextPrimaryDark,
                                    unfocusedTextColor = TextPrimaryDark,
                                    cursorColor = AccentCyan
                                ),
                                shape = RoundedCornerShape(20.dp),
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(
                                    onSend = {
                                        val trimmed = promptInput.trim()
                                        if (trimmed.isNotBlank()) {
                                            activeChatQuery = trimmed
                                            promptInput = ""
                                            focusManager.clearFocus()
                                            keyboardController?.hide()
                                            showAssistantSheet = true
                                        }
                                    }
                                )
                            )

                            Spacer(modifier = Modifier.width(8.dp))

                            IconButton(
                                onClick = {
                                    val trimmed = promptInput.trim()
                                    activeChatQuery = trimmed.ifBlank { null }
                                    promptInput = ""
                                    focusManager.clearFocus()
                                    keyboardController?.hide()
                                    showAssistantSheet = true
                                },
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (promptInput.isNotBlank()) PrimaryIndigo else GlassSurfaceInner
                                    )
                                    .border(
                                        1.dp,
                                        if (promptInput.isNotBlank()) AccentCyan else GlassBorderSubtle,
                                        CircleShape
                                    )
                            ) {
                                if (promptInput.isNotBlank()) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                        contentDescription = "Send",
                                        tint = BackgroundDark,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = "AI Assistant",
                                        tint = AccentCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Horizontal Session Tabs Bar (Slides smoothly with GPU Header)
                if (selectedTab == 0 && sessions.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(sessions, key = { it.id }) { session ->
                            val isSelected = session.id == selectedSessionId
                            Surface(
                                onClick = { preferences.setSelectedSessionId(session.id) },
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) Color(0xFF2563EB) else GlassSurfaceDark,
                                border = BorderStroke(1.dp, if (isSelected) Color(0xFF60A5FA) else GlassBorderSubtle),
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
                                        color = if (isSelected) Color.White else Color(0xFFCBD5E1)
                                    )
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
            title = { Text("Xác nhận xóa sạch tin nhắn?", fontWeight = FontWeight.Bold, color = TextPrimaryDark) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Thao tác này sẽ xóa vĩnh viễn toàn bộ tin nhắn đã ghi nhận khỏi bộ nhớ tạm. Các bản tóm tắt ca đã tạo sẽ vẫn được giữ nguyên an toàn.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondaryDark
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { confirmChecked = !confirmChecked }
                            .padding(vertical = 4.dp)
                    ) {
                        androidx.compose.material3.Checkbox(
                            checked = confirmChecked,
                            onCheckedChange = { confirmChecked = it },
                            colors = androidx.compose.material3.CheckboxDefaults.colors(
                                checkedColor = AccentRose,
                                uncheckedColor = TextMutedDark
                            )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Tôi chắc chắn muốn xóa toàn bộ tin nhắn",
                            color = TextPrimaryDark,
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
                        containerColor = AccentRose,
                        disabledContainerColor = SurfaceVariantDark
                    ),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    val btnText = if (deleteCountdown > 0) "Chờ (${deleteCountdown}s)..." else "Xác nhận xóa ngay"
                    Text(
                        btnText,
                        color = if (deleteCountdown == 0 && confirmChecked) Color.White else TextMutedDark,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text("H\u1EE7y", color = TextSecondaryDark)
                }
            },
            containerColor = SurfaceDark
        )
    }

    if (showAssistantSheet) {
        AssistantChatSheet(
            onDismiss = {
                showAssistantSheet = false
                activeChatQuery = null
            },
            initialQuery = activeChatQuery
        )
    }
}

@Composable
private fun HistoryThinkingChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) PrimaryIndigo.copy(alpha = 0.25f) else Color.Transparent,
        border = BorderStroke(1.dp, if (selected) AccentCyan else GlassBorderSubtle),
        modifier = Modifier.height(26.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) AccentCyan else TextSecondaryDark
            )
        }
    }
}

private data class ResolvedTaskAlarmInfo(
    val alarmId: String,
    val alarmEntity: SmartAlarmEntity?,
    val parsedDeadline: com.orca.orcaauto.domain.alarm.ParsedDateTime?
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TwoPartSummaryCard(
    item: SummaryHistoryEntity,
    allAlarmMap: Map<String, SmartAlarmEntity>,
    normalizedAlarmMap: Map<String, SmartAlarmEntity> = remember(allAlarmMap) {
        SystemAlarmHelper.buildNormalizedTitleMap(allAlarmMap.values)
    },
    pinnedTitles: Set<String> = emptySet(),
    onCopy: (ParsedSummary) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences.getInstance(context) }
    val parsed = remember(item.summaryContent) { SummaryParser.parse(item.summaryContent) }
    var showRawText by remember { mutableStateOf(false) }
    var selectedTaskForAlarm by remember { mutableStateOf<TaskItem?>(null) }
    var taskToConfirmCancel by remember { mutableStateOf<Pair<TaskItem, String>?>(null) }
    var taskToConfirmRestore by remember { mutableStateOf<Pair<TaskItem, String>?>(null) }
    var taskToConfirmUncomplete by remember { mutableStateOf<Pair<TaskItem, String>?>(null) }
    val localStatusOverrides = remember { mutableStateMapOf<String, SmartAlarmStatus>() }

    LaunchedEffect(normalizedAlarmMap) {
        val settled = localStatusOverrides.entries.filter { (title, overrideStatus) ->
            SystemAlarmHelper.findMatchingAlarmFast(title, normalizedAlarmMap)?.status == overrideStatus
        }.map { it.key }
        settled.forEach { localStatusOverrides.remove(it) }
    }

    val voiceManager = remember { VoiceBriefingManager.getInstance(context) }
    val isSpeaking by voiceManager.isSpeakingFlow.collectAsState()
    val currentSpeakingId by voiceManager.currentSummaryIdFlow.collectAsState()
    val isThisCardSpeaking = isSpeaking && currentSpeakingId == item.id
    val haptic = LocalHapticFeedback.current
    val strings = LocalAppStrings.current
    val isEn = strings.language == AppLanguage.ENGLISH

    val overridesSnapshot = localStatusOverrides.toMap()
    val resolvedTaskInfoMap = remember(parsed, allAlarmMap, normalizedAlarmMap, overridesSnapshot) {
        val map = java.util.IdentityHashMap<TaskItem, ResolvedTaskAlarmInfo>(parsed.totalTaskCount + 2)
        val fallbackNow = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) }

        fun computeInfo(task: TaskItem): ResolvedTaskAlarmInfo {
            val parsedDt = SystemAlarmHelper.parseDateTimeFromText(task.deadline)
            val taskCal = parsedDt?.calendar ?: fallbackNow
            val generatedAlarmId = SystemAlarmHelper.generateAlarmId(task.title, taskCal)
            val matchingAlarm = allAlarmMap[generatedAlarmId]
                ?: SystemAlarmHelper.findMatchingAlarmFast(task.title, normalizedAlarmMap)
            val finalAlarmId = matchingAlarm?.alarmId ?: generatedAlarmId
            val overrideStatus = overridesSnapshot[task.title]
            val effectiveAlarm = if (overrideStatus != null) {
                matchingAlarm?.copy(status = overrideStatus, updatedAt = System.currentTimeMillis()) ?: SmartAlarmEntity(
                    alarmId = finalAlarmId,
                    taskTitle = task.title,
                    targetTimeMillis = System.currentTimeMillis(),
                    targetDateLabel = if (overrideStatus == SmartAlarmStatus.COMPLETED) "Đã xong" else "Đã hủy",
                    status = overrideStatus,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                matchingAlarm
            }
            return ResolvedTaskAlarmInfo(finalAlarmId, effectiveAlarm, parsedDt)
        }

        parsed.tasksToDo.forEach { map[it] = computeInfo(it) }
        parsed.tasksPlanned.forEach { map[it] = computeInfo(it) }
        parsed.tasksDone.forEach { map[it] = computeInfo(it) }
        map
    }

    fun getResolvedInfo(task: TaskItem): ResolvedTaskAlarmInfo {
        return resolvedTaskInfoMap[task] ?: run {
            val parsedDt = SystemAlarmHelper.parseDateTimeFromText(task.deadline)
            val taskCal = parsedDt?.calendar ?: Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) }
            val generatedAlarmId = SystemAlarmHelper.generateAlarmId(task.title, taskCal)
            val matchingAlarm = allAlarmMap[generatedAlarmId]
                ?: SystemAlarmHelper.findMatchingAlarmFast(task.title, normalizedAlarmMap)
            ResolvedTaskAlarmInfo(matchingAlarm?.alarmId ?: generatedAlarmId, matchingAlarm, parsedDt)
        }
    }

    fun getAlarmInfoForTask(task: TaskItem): Pair<String, SmartAlarmEntity?> {
        val info = getResolvedInfo(task)
        return Pair(info.alarmId, info.alarmEntity)
    }

    val isPinnedLookup = remember(pinnedTitles) {
        val rawLower = pinnedTitles.map { SystemAlarmHelper.cleanTaskTitle(it).lowercase() }.toSet()
        val normSet = pinnedTitles.map { SystemAlarmHelper.normalizeTitle(it) }.filter { it.isNotEmpty() }.toSet()
        Pair(rawLower, normSet)
    }

    fun isTaskPinnedFast(title: String): Boolean {
        val (rawLower, normSet) = isPinnedLookup
        if (rawLower.isEmpty() && normSet.isEmpty()) return false
        val cleanLower = SystemAlarmHelper.cleanTaskTitle(title).lowercase()
        if (cleanLower in rawLower) return true
        val norm = SystemAlarmHelper.normalizeTitle(title)
        if (norm.isEmpty()) return false
        if (norm in normSet) return true
        if (norm.length >= 8) {
            return normSet.any { p ->
                val minLen = minOf(norm.length, p.length)
                val maxLen = maxOf(norm.length, p.length)
                minLen >= 8 && (maxLen - minLen) <= 4 && (norm.startsWith(p) || p.startsWith(norm))
            }
        }
        return false
    }

    fun handleQuickAlarmToggle(task: TaskItem, alarmId: String, existingAlarm: SmartAlarmEntity?) {
        val isCurrentlyActive = existingAlarm != null && existingAlarm.status == SmartAlarmStatus.ACTIVE
        if (isCurrentlyActive) {
            SystemAlarmHelper.cancelSmartAlarms(context, task.title, alarmId)
            Toast.makeText(context, "Đã tắt chuông báo: ${task.title.take(20)}...", Toast.LENGTH_SHORT).show()
        } else {
            val parsedDt = SystemAlarmHelper.parseDateTimeFromText(task.deadline)
            val taskCal = parsedDt?.calendar ?: Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) }
            val result = SystemAlarmHelper.scheduleSmartAlarms(
                context = context,
                taskTitle = task.title,
                targetCalendar = taskCal,
                mode = AlarmCascadeMode.X1
            )
            result.onSuccess {
                val timeText = parsedDt?.timeLabel ?: String.format(Locale.getDefault(), "%02d:%02d", taskCal.get(Calendar.HOUR_OF_DAY), taskCal.get(Calendar.MINUTE))
                Toast.makeText(context, "Đã đặt chuông báo $timeText: ${task.title.take(20)}...", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(context, "Không thể đặt báo thức: ${err.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, GlassBorder, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = GlassSurfaceDark)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Card Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .background(PrimaryIndigo.copy(alpha = 0.2f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = AccentCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = item.targetTimeSlot,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimaryDark
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Message,
                                contentDescription = null,
                                tint = TextMutedDark,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Phân tích ${item.messageCount} tin nhắn • ${parsed.totalTaskCount} việc",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondaryDark
                            )
                        }
                    }
                }

                Row {
                    IconButton(onClick = { onCopy(parsed) }) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Sao chép",
                            tint = AccentCyan
                        )
                    }
                }
            }

            if (showRawText) {
                // Raw View
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(GlassSurfaceInner, RoundedCornerShape(10.dp))
                        .border(1.dp, GlassBorderSubtle, RoundedCornerShape(10.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = parsed.rawCleanText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimaryDark,
                        lineHeight = 20.sp
                    )
                }
            } else {
                // ================= PHẦN 1: GÓC NHÌN PHẢN BIỆN & LỜI KHUYÊN (Nhấn giữ để nghe giọng đọc) =================
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 1.dp,
                            color = if (isThisCardSpeaking) AccentCyan else PrimaryIndigo.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .combinedClickable(
                            onClick = {
                                if (isThisCardSpeaking) {
                                    voiceManager.stop()
                                }
                            },
                            onDoubleClick = {
                                val textToCopy = parsed.conciseAdvice.ifBlank { item.summaryContent }.trim()
                                if (textToCopy.isNotBlank()) {
                                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                    clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("OrcaAuto Summary", textToCopy))
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    Toast.makeText(
                                        context,
                                        if (isEn) "✓ Summary copied to clipboard" else "✓ Đã sao chép tóm tắt",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                val speakableParsed = SystemAlarmHelper.filterOutCancelledFast(parsed, normalizedAlarmMap)
                                voiceManager.speakSummary(item.id, speakableParsed, isEnglish = isEn)
                            }
                        ),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isThisCardSpeaking) GlassSurfaceInner else GlassSurfaceCard
                    )
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Lightbulb,
                                    contentDescription = null,
                                    tint = AccentCyan,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isEn) "💡 Advice & Notes" else "💡 Lời khuyên & Lưu ý",
                                    color = AccentCyan,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (isThisCardSpeaking) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .background(AccentCyan.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = "Đang đọc",
                                        tint = AccentCyan,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (isEn) "Speaking (Tap to stop)" else "Đang đọc (Chạm dừng)",
                                        color = AccentCyan,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else {
                                Text(
                                    text = if (isEn) "Hold to listen 🎧" else "Nhấn giữ để nghe 🎧",
                                    color = TextMutedDark,
                                    fontSize = 10.5.sp
                                )
                            }
                        }

                        if (parsed.conciseAdvice.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(PrimaryIndigo.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                                    .border(1.dp, PrimaryIndigo.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = parsed.conciseAdvice,
                                    color = TextPrimaryDark,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // ================= PHẦN 2: BẢNG NHIỆM VỤ =================
                val (sortedToDo, sortedPlanned, allTasksDone, cancelledTasks) = remember(resolvedTaskInfoMap, isPinnedLookup) {
                    fun isCompleted(t: TaskItem): Boolean {
                        val info = getResolvedInfo(t)
                        return info.alarmEntity?.status == SmartAlarmStatus.COMPLETED || t.status == TaskStatus.DONE
                    }
                    fun isCancelled(t: TaskItem): Boolean {
                        return getResolvedInfo(t).alarmEntity?.status == SmartAlarmStatus.CANCELLED
                    }

                    val todo = parsed.tasksToDo
                        .filterNot { isCompleted(it) || isCancelled(it) }
                        .sortedByDescending { isTaskPinnedFast(it.title) }
                    val planned = parsed.tasksPlanned
                        .filterNot { isCompleted(it) || isCancelled(it) }
                        .sortedByDescending { isTaskPinnedFast(it.title) }
                    val done = (parsed.tasksDone.filterNot { isCancelled(it) } +
                        parsed.tasksToDo.filter { isCompleted(it) && !isCancelled(it) } +
                        parsed.tasksPlanned.filter { isCompleted(it) && !isCancelled(it) })
                        .distinctBy { it.title }
                    val cancelled = (parsed.tasksToDo + parsed.tasksPlanned + parsed.tasksDone)
                        .filter { isCancelled(it) }
                        .distinctBy { it.title }
                    listOf(todo, planned, done, cancelled)
                }
                var showCancelledTasks by remember(item.id) { mutableStateOf(false) }

                if (sortedToDo.isNotEmpty() || sortedPlanned.isNotEmpty() || allTasksDone.isNotEmpty() || cancelledTasks.isNotEmpty()) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, GlassBorderSubtle, RoundedCornerShape(12.dp)),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = GlassSurfaceCard)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.PendingActions,
                                    contentDescription = null,
                                    tint = AccentEmerald,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isEn) "📋 Tasks & Plans" else "📋 Nhiệm vụ & Kế hoạch",
                                    color = AccentEmerald,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            sortedToDo.forEach { task ->
                                val resolved = getResolvedInfo(task)
                                val alarmId = resolved.alarmId
                                val alarmEntity = resolved.alarmEntity
                                val isTaskPinned = isTaskPinnedFast(task.title)
                                androidx.compose.runtime.key("todo_${task.title}") {
                                    SwipeableTaskItemRow(
                                        task = task,
                                        badgeColor = AccentRose,
                                        alarmEntity = alarmEntity,
                                        preParsedDeadline = resolved.parsedDeadline,
                                        isPinned = isTaskPinned,
                                        onQuickAlarmToggle = { handleQuickAlarmToggle(task, alarmId, alarmEntity) },
                                        onOpenAlarmDetail = { selectedTaskForAlarm = task },
                                        onComplete = {
                                            localStatusOverrides[task.title] = SmartAlarmStatus.COMPLETED
                                            prefs.setTaskPinned(task.title, false)
                                            SystemAlarmHelper.markTaskCompleted(context, task.title, alarmId)
                                            Toast.makeText(context, "✓ Đã hoàn thành: ${task.title.take(20)}...", Toast.LENGTH_SHORT).show()
                                        },
                                        onRequestCancel = {
                                            taskToConfirmCancel = Pair(task, alarmId)
                                        },
                                        onRequestRestore = {
                                            taskToConfirmRestore = Pair(task, alarmId)
                                        },
                                        onRequestUncomplete = {
                                            taskToConfirmUncomplete = Pair(task, alarmId)
                                        }
                                    )
                                }
                            }

                            sortedPlanned.forEach { task ->
                                val resolved = getResolvedInfo(task)
                                val alarmId = resolved.alarmId
                                val alarmEntity = resolved.alarmEntity
                                val isTaskPinned = isTaskPinnedFast(task.title)
                                androidx.compose.runtime.key("planned_${task.title}") {
                                    SwipeableTaskItemRow(
                                        task = task,
                                        badgeColor = Color(0xFFF59E0B),
                                        alarmEntity = alarmEntity,
                                        preParsedDeadline = resolved.parsedDeadline,
                                        isPinned = isTaskPinned,
                                        onQuickAlarmToggle = { handleQuickAlarmToggle(task, alarmId, alarmEntity) },
                                        onOpenAlarmDetail = { selectedTaskForAlarm = task },
                                        onComplete = {
                                            localStatusOverrides[task.title] = SmartAlarmStatus.COMPLETED
                                            prefs.setTaskPinned(task.title, false)
                                            SystemAlarmHelper.markTaskCompleted(context, task.title, alarmId)
                                            Toast.makeText(context, "✓ Đã hoàn thành: ${task.title.take(20)}...", Toast.LENGTH_SHORT).show()
                                        },
                                        onRequestCancel = {
                                            taskToConfirmCancel = Pair(task, alarmId)
                                        },
                                        onRequestRestore = {
                                            taskToConfirmRestore = Pair(task, alarmId)
                                        },
                                        onRequestUncomplete = {
                                            taskToConfirmUncomplete = Pair(task, alarmId)
                                        }
                                    )
                                }
                            }

                            allTasksDone.forEach { task ->
                                val resolved = getResolvedInfo(task)
                                val alarmId = resolved.alarmId
                                val alarmEntity = resolved.alarmEntity
                                androidx.compose.runtime.key("done_${task.title}") {
                                    SwipeableTaskItemRow(
                                        task = task,
                                        badgeColor = AccentEmerald,
                                        alarmEntity = alarmEntity,
                                        preParsedDeadline = resolved.parsedDeadline,
                                        isPinned = false,
                                        onQuickAlarmToggle = { handleQuickAlarmToggle(task, alarmId, alarmEntity) },
                                        onOpenAlarmDetail = { selectedTaskForAlarm = task },
                                        onComplete = {
                                            localStatusOverrides[task.title] = SmartAlarmStatus.COMPLETED
                                            prefs.setTaskPinned(task.title, false)
                                            SystemAlarmHelper.markTaskCompleted(context, task.title, alarmId)
                                            Toast.makeText(context, "✓ Đã hoàn thành: ${task.title.take(20)}...", Toast.LENGTH_SHORT).show()
                                        },
                                        onRequestCancel = {
                                            taskToConfirmCancel = Pair(task, alarmId)
                                        },
                                        onRequestRestore = {
                                            taskToConfirmRestore = Pair(task, alarmId)
                                        },
                                        onRequestUncomplete = {
                                            taskToConfirmUncomplete = Pair(task, alarmId)
                                        }
                                    )
                                }
                            }

                            if (cancelledTasks.isNotEmpty()) {
                                Text(
                                    text = if (showCancelledTasks) {
                                        if (isEn) "Cancelled (${cancelledTasks.size}) ▴" else "Đã hủy (${cancelledTasks.size}) ▴"
                                    } else {
                                        if (isEn) "Cancelled (${cancelledTasks.size}) ▾" else "Đã hủy (${cancelledTasks.size}) ▾"
                                    },
                                    color = TextMutedDark,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clickable { showCancelledTasks = !showCancelledTasks }
                                        .padding(top = 4.dp, bottom = 2.dp)
                                )
                                if (showCancelledTasks) {
                                    cancelledTasks.forEach { task ->
                                        val resolved = getResolvedInfo(task)
                                        val alarmId = resolved.alarmId
                                        val alarmEntity = resolved.alarmEntity
                                        androidx.compose.runtime.key("cancelled_${task.title}") {
                                            SwipeableTaskItemRow(
                                                task = task,
                                                badgeColor = AccentRose,
                                                alarmEntity = alarmEntity,
                                                preParsedDeadline = resolved.parsedDeadline,
                                                isPinned = false,
                                                onQuickAlarmToggle = {},
                                                onOpenAlarmDetail = {},
                                                onComplete = {},
                                                onRequestCancel = {},
                                                onRequestRestore = {
                                                    taskToConfirmRestore = Pair(task, alarmId)
                                                },
                                                onRequestUncomplete = {}
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Toggle raw markdown view
            Text(
                text = if (showRawText) "← Quay lại dạng bảng phân tích" else "Xem văn bản gốc đầy đủ →",
                color = AccentCyan,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.clickable { showRawText = !showRawText }
            )
        }
    }

    if (selectedTaskForAlarm != null) {
        val task = selectedTaskForAlarm!!
        val (alarmId, existingAlarm) = getAlarmInfoForTask(task)
        val stateText = existingAlarm?.takeIf { it.status == SmartAlarmStatus.ACTIVE }?.let { "✓ ${it.targetDateLabel}" }
        TaskAlarmConfigDialog(
            task = task,
            currentAlarmState = stateText,
            currentAlarmId = alarmId,
            currentAlarmEntity = existingAlarm,
            onDismiss = { selectedTaskForAlarm = null },
            onAlarmSet = { _ ->
                selectedTaskForAlarm = null
            },
            onAlarmCancelled = {
                selectedTaskForAlarm = null
            },
            onPinChanged = {}
        )
    }

    if (taskToConfirmCancel != null) {
        val (cancellingTask, cancellingAlarmId) = taskToConfirmCancel!!
        AlertDialog(
            onDismissRequest = { taskToConfirmCancel = null },
            title = {
                Text("Hủy nhiệm vụ này?", fontWeight = FontWeight.Bold, color = TextPrimaryDark)
            },
            text = {
                Text(
                    "Nhiệm vụ \"${cancellingTask.title}\" sẽ được hủy và AI sẽ ghi nhớ để không đưa lại vào các ca sau.",
                    color = TextSecondaryDark,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        localStatusOverrides[cancellingTask.title] = SmartAlarmStatus.CANCELLED
                        prefs.setTaskPinned(cancellingTask.title, false)
                        SystemAlarmHelper.markTaskCancelled(context, cancellingTask.title, cancellingAlarmId)
                        Toast.makeText(context, "Đã hủy nhiệm vụ. AI sẽ không đề xuất lại.", Toast.LENGTH_SHORT).show()
                        taskToConfirmCancel = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentRose)
                ) {
                    Text("Xác nhận hủy", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { taskToConfirmCancel = null }) {
                    Text("Giữ lại", color = TextSecondaryDark)
                }
            },
            containerColor = SurfaceDark
        )
    }

    if (taskToConfirmRestore != null) {
        val (restoringTask, restoringAlarmId) = taskToConfirmRestore!!
        AlertDialog(
            onDismissRequest = { taskToConfirmRestore = null },
            title = {
                Text("Khôi phục nhiệm vụ?", fontWeight = FontWeight.Bold, color = TextPrimaryDark)
            },
            text = {
                Text(
                    "Bạn có muốn khôi phục lại nhiệm vụ \"${restoringTask.title}\" về danh sách việc cần làm không?",
                    color = TextSecondaryDark,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        localStatusOverrides.remove(restoringTask.title)
                        SystemAlarmHelper.restoreCancelledTask(context, restoringTask.title, restoringAlarmId)
                        Toast.makeText(context, "Đã khôi phục nhiệm vụ thành công!", Toast.LENGTH_SHORT).show()
                        taskToConfirmRestore = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentEmerald)
                ) {
                    Text("Khôi phục", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { taskToConfirmRestore = null }) {
                    Text("Hủy bỏ", color = TextSecondaryDark)
                }
            },
            containerColor = SurfaceDark
        )
    }

    if (taskToConfirmUncomplete != null) {
        val (uncompletingTask, uncompletingAlarmId) = taskToConfirmUncomplete!!
        AlertDialog(
            onDismissRequest = { taskToConfirmUncomplete = null },
            title = {
                Text("Đưa về chưa hoàn thành?", fontWeight = FontWeight.Bold, color = TextPrimaryDark)
            },
            text = {
                Text(
                    "Bạn có muốn đưa nhiệm vụ \"${uncompletingTask.title}\" về lại danh sách việc cần làm (chưa hoàn thành) để tiếp tục theo dõi không?",
                    color = TextSecondaryDark,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        localStatusOverrides.remove(uncompletingTask.title)
                        SystemAlarmHelper.uncompleteTask(context, uncompletingTask.title, uncompletingAlarmId)
                        Toast.makeText(context, "Đã đưa về trạng thái chưa hoàn thành!", Toast.LENGTH_SHORT).show()
                        taskToConfirmUncomplete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryIndigo,
                        contentColor = BackgroundDark
                    )
                ) {
                    Text("Xác nhận", color = BackgroundDark, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { taskToConfirmUncomplete = null }) {
                    Text("Hủy bỏ", color = TextSecondaryDark)
                }
            },
            containerColor = SurfaceDark
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun SwipeableTaskItemRow(
    task: TaskItem,
    badgeColor: Color,
    alarmEntity: SmartAlarmEntity?,
    preParsedDeadline: com.orca.orcaauto.domain.alarm.ParsedDateTime? = null,
    isPinned: Boolean = false,
    onQuickAlarmToggle: () -> Unit,
    onOpenAlarmDetail: () -> Unit,
    onComplete: () -> Unit,
    onRequestCancel: () -> Unit,
    onRequestRestore: () -> Unit = {},
    onRequestUncomplete: () -> Unit = {}
) {
    val isCompleted = alarmEntity?.status == SmartAlarmStatus.COMPLETED || task.status == TaskStatus.DONE
    val isCancelled = alarmEntity?.status == SmartAlarmStatus.CANCELLED
    val isAlarmActive = alarmEntity?.status == SmartAlarmStatus.ACTIVE
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val isEn = strings.language == AppLanguage.ENGLISH

    val parsedDt = preParsedDeadline ?: remember(task.deadline) { SystemAlarmHelper.parseDateTimeFromText(task.deadline) }
    val proposedTimeLabel = parsedDt?.timeLabel ?: (if (isEn) "Alarm" else "Hẹn giờ")

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { dismissValue ->
            when (dismissValue) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    onComplete()
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    onRequestCancel()
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = !isCompleted && !isCancelled,
        enableDismissFromEndToStart = !isCancelled,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val color = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> AccentEmerald.copy(alpha = 0.85f)
                SwipeToDismissBoxValue.EndToStart -> AccentRose.copy(alpha = 0.85f)
                else -> Color.Transparent
            }
            val alignment = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
                else -> Alignment.Center
            }
            val icon = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> Icons.Default.CheckCircle
                SwipeToDismissBoxValue.EndToStart -> Icons.Default.Delete
                else -> null
            }
            val text = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> if (isEn) "Complete ✓" else "Hoàn thành ✓"
                SwipeToDismissBoxValue.EndToStart -> if (isEn) "Cancel task ✕" else "Hủy việc ✕"
                else -> ""
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(color, RoundedCornerShape(10.dp))
                    .padding(horizontal = 16.dp),
                contentAlignment = alignment
            ) {
                if (icon != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(GlassSurfaceDark, RoundedCornerShape(10.dp))
                .border(
                    1.dp,
                    if (isCompleted) AccentEmerald.copy(alpha = 0.5f) else if (isCancelled) AccentRose.copy(alpha = 0.35f) else badgeColor.copy(alpha = 0.45f),
                    RoundedCornerShape(10.dp)
                )
                .combinedClickable(
                    onClick = {
                        if (!isCompleted && !isCancelled) {
                            onQuickAlarmToggle()
                        } else if (isCancelled) {
                            Toast.makeText(context, "Nhấn giữ để khôi phục nhiệm vụ đã hủy", Toast.LENGTH_SHORT).show()
                        } else if (isCompleted) {
                            Toast.makeText(context, "Nhấn giữ để đưa về trạng thái chưa hoàn thành", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onLongClick = {
                        if (!isCompleted && !isCancelled) {
                            onOpenAlarmDetail()
                        } else if (isCancelled) {
                            onRequestRestore()
                        } else if (isCompleted) {
                            onRequestUncomplete()
                        }
                    }
                )
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Task Title Row (Pure text, zero bullet dots, color expressed via border & badge tags)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isCompleted) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Đã xong",
                        tint = AccentEmerald,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = task.title,
                    color = if (isCompleted || isCancelled) TextMutedDark else TextPrimaryDark,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = if (isCompleted || isCancelled) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                    modifier = Modifier.weight(1f)
                )
                if (isCancelled) {
                    Box(
                        modifier = Modifier
                            .background(AccentRose.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(if (isEn) "Cancelled" else "Đã hủy", color = AccentRose, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // FlowRow for Badges & Quick Alarm Pill: Always wraps gracefully, zero squished layouts!
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (isPinned && !isCompleted && !isCancelled) {
                    Box(
                        modifier = Modifier
                            .background(Color(0xFFF59E0B).copy(alpha = 0.16f), RoundedCornerShape(6.dp))
                            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (isEn) "📌 Pinned" else "📌 Đã ghim",
                            color = Color(0xFFFBBF24),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.5.sp
                        )
                    }
                }
                if (task.deadline.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .background(badgeColor.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "⏰ ${task.deadline}",
                            color = badgeColor,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp
                        )
                    }
                }

                if (task.source.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .background(Color.White.copy(alpha = 0.06f), RoundedCornerShape(6.dp))
                            .clickable {
                                ChatIntentManager.jumpToChat(
                                    context = context,
                                    chatRefId = task.chatRefId,
                                    sourceText = task.source,
                                    taskTitle = task.title
                                )
                            }
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "💬 ${task.source}",
                            color = TextSecondaryDark,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 11.sp
                        )
                    }
                }

                // Quick Alarm Pill Button
                if (!isCompleted && !isCancelled) {
                    val pillBg = if (isAlarmActive) AccentEmerald.copy(alpha = 0.18f) else AccentCyan.copy(alpha = 0.12f)
                    val pillBorder = if (isAlarmActive) AccentEmerald.copy(alpha = 0.6f) else AccentCyan.copy(alpha = 0.35f)
                    val pillColor = if (isAlarmActive) AccentEmerald else AccentCyan

                    Box(
                        modifier = Modifier
                            .background(pillBg, RoundedCornerShape(6.dp))
                            .border(1.dp, pillBorder, RoundedCornerShape(6.dp))
                            .clickable { onQuickAlarmToggle() }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (isAlarmActive) Icons.Default.CheckCircle else Icons.Default.Alarm,
                                contentDescription = null,
                                tint = pillColor,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isAlarmActive) {
                                    alarmEntity?.targetDateLabel?.let { "✓ $it" } ?: (if (isEn) "✓ Set $proposedTimeLabel" else "✓ Đã đặt $proposedTimeLabel")
                                } else {
                                    if (isEn) "🔔 Set $proposedTimeLabel" else "🔔 Đặt $proposedTimeLabel"
                                },
                                color = pillColor,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TaskAlarmConfigDialog(
    task: TaskItem,
    currentAlarmState: String? = null,
    currentAlarmId: String? = null,
    currentAlarmEntity: SmartAlarmEntity? = null,
    onDismiss: () -> Unit,
    onAlarmSet: (String) -> Unit,
    onAlarmCancelled: () -> Unit = {},
    onPinChanged: () -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences.getInstance(context) }
    val isEn = remember { prefs.getAppLanguage() == AppLanguage.ENGLISH }
    val cleanTitle = remember(task.title) {
        SystemAlarmHelper.cleanTaskTitle(task.title)
    }
    var isPinned by remember { mutableStateOf(prefs.isTaskPinned(cleanTitle)) }
    var isAlarmEnabled by remember {
        mutableStateOf(currentAlarmState != null)
    }

    val parsedDateTime = remember(task.deadline, currentAlarmEntity?.targetTimeMillis) {
        val base = SystemAlarmHelper.parseDateTimeFromText(task.deadline)
        val existingMillis = currentAlarmEntity?.targetTimeMillis ?: 0L
        if (currentAlarmEntity != null && existingMillis > System.currentTimeMillis()) {
            val cal = Calendar.getInstance().apply { timeInMillis = existingMillis }
            val timeLbl = String.format(Locale.getDefault(), "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
            if (base != null) {
                base.copy(calendar = cal, timeLabel = timeLbl)
            } else {
                com.orca.orcaauto.domain.alarm.ParsedDateTime(cal, false, if (isEn) "Today" else "Hôm nay", timeLbl)
            }
        } else {
            base
        }
    }

    var hour by remember { mutableIntStateOf(parsedDateTime?.calendar?.get(Calendar.HOUR_OF_DAY) ?: 9) }
    var minute by remember { mutableIntStateOf(parsedDateTime?.calendar?.get(Calendar.MINUTE) ?: 0) }
    var cascadeMode by remember {
        mutableStateOf(currentAlarmEntity?.cascadeMode?.let { AlarmCascadeMode.fromCode(it) } ?: AlarmCascadeMode.X1)
    }
    var cascadeIntervalMinutes by remember {
        mutableIntStateOf(currentAlarmEntity?.intervalMinutes?.coerceIn(5, 60) ?: 15)
    }

    val targetCalendar = remember(hour, minute, parsedDateTime) {
        val cal = (parsedDateTime?.calendar?.clone() as? Calendar) ?: Calendar.getInstance().apply {
            add(Calendar.HOUR_OF_DAY, 1)
        }
        cal.set(Calendar.HOUR_OF_DAY, hour)
        cal.set(Calendar.MINUTE, minute)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        cal
    }

    fun adjustMinutes(delta: Int) {
        val total = (hour * 60 + minute + delta + 1440) % 1440
        hour = total / 60
        minute = total % 60
    }

    val previewSchedules = remember(task.title, targetCalendar, cascadeMode, cascadeIntervalMinutes) {
        SystemAlarmHelper.calculateAlarmSchedules(task.title, targetCalendar, cascadeMode, cascadeIntervalMinutes)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = null,
                    tint = AccentCyan,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Ghim & Báo Thức Nhiệm Vụ",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimaryDark
                    )
                    Text(
                        text = task.title.take(35) + if (task.title.length > 35) "..." else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondaryDark,
                        maxLines = 1
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Section 1: Ghim nhiệm vụ lên đầu bảng
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (isPinned) Color(0xFFF59E0B).copy(alpha = 0.15f) else SurfaceVariantDark.copy(alpha = 0.4f),
                            RoundedCornerShape(8.dp)
                        )
                        .border(
                            width = 1.dp,
                            color = if (isPinned) Color(0xFFF59E0B).copy(alpha = 0.5f) else CardBorder,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { isPinned = !isPinned }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = isPinned,
                        onCheckedChange = { isPinned = it },
                        colors = CheckboxDefaults.colors(checkedColor = Color(0xFFF59E0B))
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column {
                        Text(
                            text = "📌 Ghim nhiệm vụ lên đầu",
                            fontWeight = FontWeight.Bold,
                            color = if (isPinned) Color(0xFFFBBF24) else TextSecondaryDark,
                            fontSize = 13.sp
                        )
                        Text(
                            text = if (isPinned) "Đang ghim cố định ở vị trí trên cùng" else "Giữ nhiệm vụ ở đầu bảng dù có tóm tắt mới",
                            color = TextMutedDark,
                            fontSize = 10.5.sp
                        )
                    }
                }

                // Section 2: Checkbox Báo Thức
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceVariantDark.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                        .clickable { isAlarmEnabled = !isAlarmEnabled }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = isAlarmEnabled,
                        onCheckedChange = { isAlarmEnabled = it },
                        colors = CheckboxDefaults.colors(checkedColor = AccentCyan)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column {
                        Text(
                            text = "Đặt báo thức nhắc nhở",
                            fontWeight = FontWeight.Bold,
                            color = if (isAlarmEnabled) TextPrimaryDark else TextSecondaryDark,
                            fontSize = 13.sp
                        )
                        Text(
                            text = if (isAlarmEnabled) "Bật chuông báo hệ thống khi đến hạn" else "Không đặt chuông báo cho việc này",
                            color = TextMutedDark,
                            fontSize = 10.5.sp
                        )
                    }
                }

                // If alarm is enabled: show alarm controls
                AnimatedVisibility(visible = isAlarmEnabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Large Time Display & Date Label
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SurfaceVariantDark, RoundedCornerShape(12.dp))
                                .padding(vertical = 12.dp, horizontal = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = String.format(Locale.getDefault(), "%02d:%02d", hour, minute),
                                    fontSize = 36.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = AccentCyan
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "📅 ${parsedDateTime?.dateLabel ?: "Hôm nay"} • ${if (task.deadline.isNotBlank()) task.deadline else "Gợi ý tự động"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (parsedDateTime?.isFarFuture == true) Color(0xFFF59E0B) else TextMutedDark,
                                    fontWeight = if (parsedDateTime?.isFarFuture == true) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }

                        // Far future tip
                        if (parsedDateTime?.isFarFuture == true) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF451A03).copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                    .border(1.dp, Color(0xFFB45309), RoundedCornerShape(8.dp))
                                    .padding(8.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "💡 Lịch hẹn tương lai (> 24 giờ):",
                                        color = Color(0xFFFBBF24),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        text = "Hệ thống sẽ dùng AItu Exact Alarm để đánh thức và đổ chuông chính xác vào đúng ngày ${parsedDateTime.dateLabel}.",
                                        color = TextPrimaryDark,
                                        fontSize = 10.5.sp
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            SystemAlarmHelper.addToGoogleCalendar(context, task.title, targetCalendar)
                                        },
                                        shape = RoundedCornerShape(6.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.height(28.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentCyan),
                                        border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.6f))
                                    ) {
                                        Text("\uD83D\uDCC5 M\u1EDF th\u00EAm v\u00E0o L\u1ECBch Google / M\u00E1y", fontSize = 10.5.sp, color = AccentCyan)
                                    }
                                }
                            }
                        }

                        // Quick delta adjustment chips
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            listOf(-15, -5, 5, 15).forEach { delta ->
                                OutlinedButton(
                                    onClick = { adjustMinutes(delta) },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(32.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimaryDark),
                                    border = BorderStroke(1.dp, CardBorder)
                                ) {
                                    Text(
                                        text = if (delta > 0) "+${delta}p" else "${delta}p",
                                        fontSize = 11.sp,
                                        color = TextPrimaryDark,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        // Cascade mode selection (x1, x2, x3)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "CHẾ ĐỘ CHUÔNG BÁO LIÊN TIẾP",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = AccentEmerald
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AlarmCascadeMode.entries.forEach { mode ->
                                    val isSelected = (mode == cascadeMode)
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .border(
                                                width = if (isSelected) 1.5.dp else 1.dp,
                                                color = if (isSelected) AccentCyan else CardBorder,
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .background(
                                                color = if (isSelected) PrimaryIndigo.copy(alpha = 0.25f) else SurfaceVariantDark.copy(alpha = 0.4f),
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .clickable { cascadeMode = mode }
                                            .padding(vertical = 8.dp, horizontal = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = mode.code,
                                            color = if (isSelected) AccentCyan else TextPrimaryDark,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }

                            // Interval spacing adjustment row: Only shown for x2 and x3
                            if (cascadeMode != AlarmCascadeMode.X1) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Khoảng cách giữa các lượt chuông:",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondaryDark,
                                            fontSize = 11.sp
                                        )
                                        Text(
                                            text = "${cascadeIntervalMinutes} phút",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AccentCyan,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf(5, 10, 15, 20, 30).forEach { interval ->
                                            val isSelected = (cascadeIntervalMinutes == interval)
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .border(
                                                        width = if (isSelected) 1.5.dp else 1.dp,
                                                        color = if (isSelected) AccentCyan else CardBorder,
                                                        shape = RoundedCornerShape(8.dp)
                                                    )
                                                    .background(
                                                        color = if (isSelected) PrimaryIndigo.copy(alpha = 0.35f) else SurfaceVariantDark.copy(alpha = 0.4f),
                                                        shape = RoundedCornerShape(8.dp)
                                                    )
                                                    .clickable { cascadeIntervalMinutes = interval }
                                                    .padding(vertical = 6.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "${interval}p",
                                                    color = if (isSelected) Color.White else TextPrimaryDark,
                                                    fontSize = 11.sp,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Live Preview
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Danh sách mốc chuông sẽ kích hoạt (${parsedDateTime?.dateLabel ?: "Hôm nay"}):",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMutedDark,
                                fontSize = 10.sp
                            )
                            previewSchedules.forEach { s ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "🔔 ${s.formattedTime}",
                                        color = if (s.isPrimary) AccentRose else AccentCyan,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        text = "• ${s.label}",
                                        color = TextSecondaryDark,
                                        fontSize = 10.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // If alarm already placed: show instant Delete/Cancel button
                        if (currentAlarmState != null) {
                            Button(
                                onClick = {
                                    SystemAlarmHelper.cancelSmartAlarms(context, task.title, currentAlarmId)
                                    isAlarmEnabled = false
                                    onAlarmCancelled()
                                    Toast.makeText(context, "Đã hủy chuông báo cho: ${task.title.take(20)}...", Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AccentRose.copy(alpha = 0.15f)),
                                border = androidx.compose.foundation.BorderStroke(1.dp, AccentRose.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth().height(36.dp)
                            ) {
                                Text("🗑 Hủy bỏ chuông báo này ngay lập tức", color = AccentRose, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    // 1. Save pin state
                    prefs.setTaskPinned(cleanTitle, isPinned)
                    onPinChanged()

                    // 2. Handle alarm scheduling or cancellation
                    if (isAlarmEnabled) {
                        if (currentAlarmState != null && !currentAlarmId.isNullOrBlank()) {
                            SystemAlarmHelper.disarmAlarmHardwareOnly(context, task.title, currentAlarmId)
                        }
                        val result = SystemAlarmHelper.scheduleSmartAlarms(
                            context = context,
                            taskTitle = task.title,
                            targetCalendar = targetCalendar,
                            mode = cascadeMode,
                            intervalMinutes = cascadeIntervalMinutes
                        )
                        result.onSuccess { schedules ->
                            val summaryText = String.format(Locale.getDefault(), "%02d:%02d (%s)", hour, minute, cascadeMode.code)
                            val fullSummary = if (parsedDateTime?.dateLabel != null && parsedDateTime.dateLabel != "Hôm nay") {
                                "$summaryText ${parsedDateTime.dateLabel}"
                            } else summaryText

                            val pinMsg = if (isPinned) " và đã ghim" else ""
                            Toast.makeText(
                                context,
                                "Đã lên lịch ${schedules.size} báo thức$pinMsg (${parsedDateTime?.dateLabel ?: "Hôm nay"})!",
                                Toast.LENGTH_LONG
                            ).show()
                            onAlarmSet(fullSummary)
                        }.onFailure { err ->
                            Toast.makeText(
                                context,
                                "Không thể đặt báo thức: ${err.message}",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    } else {
                        // Alarm unchecked
                        if (currentAlarmState != null) {
                            SystemAlarmHelper.cancelSmartAlarms(context, task.title, currentAlarmId)
                            onAlarmCancelled()
                        }
                        val toastMsg = if (isPinned) "Đã ghim nhiệm vụ lên đầu!" else "Đã lưu thay đổi!"
                        Toast.makeText(context, toastMsg, Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryIndigo,
                    contentColor = BackgroundDark
                ),
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = BackgroundDark
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Lưu thiết lập",
                    fontWeight = FontWeight.Bold,
                    color = BackgroundDark
                )
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (task.source.isNotBlank() || !task.chatRefId.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = {
                            ChatIntentManager.jumpToChat(
                                context = context,
                                chatRefId = task.chatRefId,
                                sourceText = task.source,
                                taskTitle = task.title
                            )
                            onDismiss()
                        },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(if (isEn) "🚀 Open chat" else "🚀 Mở đoạn chat", fontSize = 12.sp)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(if (isEn) "Close" else "Đóng", color = TextSecondaryDark)
                }
            }
        }
    )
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

    val (appTitle, appColor) = remember(notification.appPackage) {
        when {
            notification.appPackage.equals("com.orca.orcaauto", ignoreCase = true) -> "Orca AItu" to Color.White
            notification.appPackage.contains("zalo", ignoreCase = true) -> "Zalo" to Color(0xFF0068FF)
            notification.appPackage.contains("telegram", ignoreCase = true) -> "Telegram" to Color(0xFF229ED9)
            notification.appPackage.contains("orca", ignoreCase = true) || notification.appPackage.contains("messenger", ignoreCase = true) -> "Messenger" to Color(0xFF0084FF)
            else -> notification.appName to AccentCyan
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, GlassBorder, RoundedCornerShape(12.dp)),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = GlassSurfaceDark)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header Row: App Badge, Sender Name, Status Pill & Timestamp
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    // App tag
                    Box(
                        modifier = Modifier
                            .background(appColor.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                            .border(1.dp, appColor.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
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
                        color = TextPrimaryDark,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Status Pill
                    Box(
                        modifier = Modifier
                            .background(
                                if (notification.isProcessed) AccentEmerald.copy(alpha = 0.15f) else AccentCyan.copy(alpha = 0.15f),
                                RoundedCornerShape(6.dp)
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (notification.isProcessed) "Đã tóm tắt" else "Chờ tóm tắt",
                            color = if (notification.isProcessed) AccentEmerald else AccentCyan,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Text(
                        text = timeFormatted,
                        color = TextMutedDark,
                        fontSize = 10.sp
                    )

                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Sao chép",
                            tint = TextMutedDark,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            // Message Content Box with smooth expansion animation
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(GlassSurfaceInner, RoundedCornerShape(8.dp))
                    .border(1.dp, GlassBorderSubtle, RoundedCornerShape(8.dp))
                    .animateContentSize()
                    .clickable(enabled = isLongContent) { isExpanded = !isExpanded }
                    .padding(10.dp)
            ) {
                Column {
                    Text(
                        text = notification.content,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondaryDark,
                        lineHeight = 18.sp,
                        maxLines = if (isExpanded || !isLongContent) Int.MAX_VALUE else 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isLongContent) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isExpanded) "Thu gọn ▲" else "Xem thêm ▼",
                            color = AccentCyan,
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
                    .background(SurfaceDark, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.History,
                    contentDescription = null,
                    tint = TextMutedDark,
                    modifier = Modifier.size(36.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = TextPrimaryDark
            )
            Text(
                text = desc,
                style = MaterialTheme.typography.bodyMedium,
                color = TextMutedDark,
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

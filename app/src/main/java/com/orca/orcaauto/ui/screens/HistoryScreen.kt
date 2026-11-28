package com.orca.orcaauto.ui.screens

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import com.orca.orcaauto.ui.components.AssistantChatSheet
import com.orca.orcaauto.data.preferences.AssistantThinkingLevel
import com.orca.orcaauto.service.FloatingBubbleService
import com.orca.orcaauto.domain.voice.VoiceBriefingManager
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
import com.orca.orcaauto.data.local.getBestSummaryForSession
import com.orca.orcaauto.data.preferences.UserPreferences
import com.orca.orcaauto.domain.alarm.SystemAlarmHelper
import com.orca.orcaauto.domain.filter.SummaryParser
import com.orca.orcaauto.ui.locale.AppLanguage
import com.orca.orcaauto.ui.locale.LocalAppStrings
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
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

package com.csorca.orcaaitu.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.csorca.orcaaitu.domain.voice.VoiceBriefingManager
import com.csorca.orcaaitu.service.ChatIntentManager
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.csorca.orcaaitu.R
import com.csorca.orcaaitu.data.local.SmartAlarmEntity
import com.csorca.orcaaitu.data.local.SmartAlarmStatus
import com.csorca.orcaaitu.data.local.SummaryHistoryEntity
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.domain.alarm.AlarmCascadeMode
import com.csorca.orcaaitu.domain.alarm.SystemAlarmHelper
import com.csorca.orcaaitu.domain.filter.ParsedSummary
import com.csorca.orcaaitu.domain.filter.SummaryParser
import com.csorca.orcaaitu.domain.filter.TaskItem
import com.csorca.orcaaitu.domain.filter.TaskStatus
import com.csorca.orcaaitu.ui.locale.AppLanguage
import com.csorca.orcaaitu.ui.locale.LocalAppStrings
import java.util.Calendar
import java.util.Locale
import com.csorca.orcaaitu.ui.theme.AccentCyan
import com.csorca.orcaaitu.ui.theme.AccentEmerald
import com.csorca.orcaaitu.ui.theme.AccentRose
import com.csorca.orcaaitu.ui.theme.BackgroundDark
import com.csorca.orcaaitu.ui.theme.GlassBorder
import com.csorca.orcaaitu.ui.theme.GlassBorderSubtle
import com.csorca.orcaaitu.ui.theme.GlassSurfaceCard
import com.csorca.orcaaitu.ui.theme.GlassSurfaceDark
import com.csorca.orcaaitu.ui.theme.GlassSurfaceInner
import com.csorca.orcaaitu.ui.theme.PrimaryIndigo
import com.csorca.orcaaitu.ui.theme.SurfaceDark
import com.csorca.orcaaitu.ui.theme.SurfaceVariantDark
import com.csorca.orcaaitu.ui.theme.TextMutedDark
import com.csorca.orcaaitu.ui.theme.TextPrimaryDark
import com.csorca.orcaaitu.ui.theme.TextSecondaryDark

private data class ResolvedTaskAlarmInfo(
    val alarmId: String,
    val alarmEntity: SmartAlarmEntity?,
    val parsedDeadline: com.csorca.orcaaitu.domain.alarm.ParsedDateTime?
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
    preParsed: ParsedSummary? = null,
    onCopy: (ParsedSummary) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences.getInstance(context) }
    val parsed = remember(preParsed, item.summaryContent) {
        preParsed ?: SummaryParser.parse(item.summaryContent)
    }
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
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .background(PrimaryIndigo.copy(alpha = 0.2f), RoundedCornerShape(8.dp)),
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
                            text = item.targetTimeSlot,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimaryDark
                        )
                        val metaSummary = buildString {
                            if (item.messageCount > 0) {
                                append(if (isEn) "${item.messageCount} msgs · " else "${item.messageCount} tin · ")
                            }
                            append(if (isEn) "${parsed.totalTaskCount} tasks" else "${parsed.totalTaskCount} việc")
                        }
                        Text(
                            text = metaSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondaryDark
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (isThisCardSpeaking) {
                                voiceManager.stop()
                            } else {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                val speakableParsed = SystemAlarmHelper.filterOutCancelledFast(parsed, normalizedAlarmMap)
                                voiceManager.speakSummary(item.id, speakableParsed, isEnglish = isEn)
                            }
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isEn) "Voice briefing" else "Đọc báo cáo",
                            tint = if (isThisCardSpeaking) AccentCyan else TextSecondaryDark,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onCopy(parsed)
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = if (isEn) "Copy summary" else "Sao chép báo cáo",
                            tint = TextSecondaryDark,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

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
                                    clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("AItu Summary", textToCopy))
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
                                    text = if (isEn) "Advice" else "Lời khuyên",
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
                                    text = if (isEn) "Tasks" else "Nhiệm vụ",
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
    preParsedDeadline: com.csorca.orcaaitu.domain.alarm.ParsedDateTime? = null,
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

    val haptic = LocalHapticFeedback.current
    val dismissState = rememberSwipeToDismissBoxState(
        positionalThreshold = { totalDistance -> totalDistance * 0.42f },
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

    val isArmed = dismissState.targetValue == SwipeToDismissBoxValue.StartToEnd ||
        dismissState.targetValue == SwipeToDismissBoxValue.EndToStart
    LaunchedEffect(isArmed) {
        if (isArmed) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = !isCompleted && !isCancelled,
        enableDismissFromEndToStart = !isCancelled,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val color = when {
                direction == SwipeToDismissBoxValue.Settled -> Color.Transparent
                !isArmed -> SurfaceVariantDark.copy(alpha = 0.45f)
                direction == SwipeToDismissBoxValue.StartToEnd -> AccentEmerald.copy(alpha = 0.85f)
                direction == SwipeToDismissBoxValue.EndToStart -> AccentRose.copy(alpha = 0.85f)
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
            val contentTint = if (isArmed) Color.White else TextMutedDark

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(color, RoundedCornerShape(10.dp))
                    .padding(horizontal = 16.dp),
                contentAlignment = alignment
            ) {
                if (icon != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(icon, contentDescription = null, tint = contentTint, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text, color = contentTint, fontWeight = FontWeight.Bold, fontSize = 12.sp)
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

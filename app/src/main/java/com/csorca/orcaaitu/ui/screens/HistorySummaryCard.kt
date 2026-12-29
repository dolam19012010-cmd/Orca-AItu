package com.csorca.orcaaitu.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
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
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.csorca.orcaaitu.ui.components.AituIconKind
import com.csorca.orcaaitu.ui.components.AituVectorIcon
import com.csorca.orcaaitu.ui.components.LocalPixelVfxController
import com.csorca.orcaaitu.ui.components.PixelTaskVisualState
import com.csorca.orcaaitu.ui.components.TaskDissolveContainer
import com.csorca.orcaaitu.ui.components.TaskDissolveKind
import com.csorca.orcaaitu.ui.components.pixelPanelFrame
import com.csorca.orcaaitu.ui.components.pixelTaskCardFrame
import com.csorca.orcaaitu.ui.components.resolvePixelTaskVisualState
import com.csorca.orcaaitu.ui.locale.AppLanguage
import com.csorca.orcaaitu.ui.locale.LocalAppStrings
import com.csorca.orcaaitu.ui.theme.AppThemePreset
import com.csorca.orcaaitu.ui.theme.LocalAituColors
import com.csorca.orcaaitu.ui.theme.Vt323FontFamily
import java.util.Calendar
import java.util.Locale

internal fun formatSummaryCardHeader(rawTimeSlot: String): String {
    return rawTimeSlot
        .replaceFirst(Regex("^\\s*Ca\\s*:\\s*", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s*\\[[^\\]]*\\]\\s*$"), "")
        .replace(" - ", " – ")
        .trim()
        .ifBlank { rawTimeSlot.trim() }
}

private val SUMMARY_TIME_HOUR_REGEX = Regex("\\b([01]?\\d|2[0-3]):[0-5]\\d\\b")

internal fun resolveSummaryHour(
    targetTimeSlot: String,
    timestampMs: Long,
    zoneId: java.time.ZoneId = java.time.ZoneId.systemDefault()
): Int {
    val match = SUMMARY_TIME_HOUR_REGEX.find(targetTimeSlot)
    if (match != null) {
        val parsedHour = match.groupValues[1].toIntOrNull()
        if (parsedHour != null && parsedHour in 0..23) return parsedHour
    }
    return java.time.Instant.ofEpochMilli(timestampMs).atZone(zoneId).hour
}

internal fun isDaytimeSummaryHour(hour: Int): Boolean = hour in 6..17

private data class ResolvedTaskAlarmInfo(
    val alarmId: String,
    val alarmEntity: SmartAlarmEntity?,
    val parsedDeadline: com.csorca.orcaaitu.domain.alarm.ParsedDateTime?
)

private data class DissolvingTaskState(
    val kind: TaskDissolveKind,
    val fromDoneList: Boolean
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
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: (() -> Unit)? = null,
    onCopy: (ParsedSummary) -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { UserPreferences.getInstance(context) }
    val parsed = remember(preParsed, item.summaryContent) {
        preParsed ?: SummaryParser.parse(item.summaryContent)
    }
    var selectedTaskForAlarm by remember { mutableStateOf<TaskItem?>(null) }
    var taskToConfirmCancel by remember { mutableStateOf<Triple<TaskItem, String, Boolean>?>(null) }
    var taskToConfirmRestore by remember { mutableStateOf<Pair<TaskItem, String>?>(null) }
    var taskToConfirmUncomplete by remember { mutableStateOf<Pair<TaskItem, String>?>(null) }
    val localStatusOverrides = remember { mutableStateMapOf<String, SmartAlarmStatus>() }
    val dissolvingTasks = remember(item.id) { mutableStateMapOf<String, DissolvingTaskState>() }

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
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    val completeDissolveKind = if (isPixelNature) TaskDissolveKind.PIXEL_SMOKE else TaskDissolveKind.DUST_COMPLETE
    val cancelDissolveKind = if (isPixelNature) TaskDissolveKind.PIXEL_BURN else TaskDissolveKind.DUST_CANCEL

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
                val overrideLabel = when (overrideStatus) {
                    SmartAlarmStatus.COMPLETED -> "Đã xong"
                    SmartAlarmStatus.CANCELLED -> "Đã hủy"
                    else -> ""
                }
                matchingAlarm?.copy(status = overrideStatus, targetDateLabel = overrideLabel, updatedAt = System.currentTimeMillis()) ?: SmartAlarmEntity(
                    alarmId = finalAlarmId,
                    taskTitle = task.title,
                    targetTimeMillis = System.currentTimeMillis(),
                    targetDateLabel = overrideLabel,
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
            .then(
                if (isPixelNature) {
                    Modifier.pixelPanelFrame(
                        accentColor = if (isSelectionMode && isSelected) palette.rose else palette.primary,
                        cornerRadiusDp = 16.dp
                    )
                } else {
                    Modifier.border(
                        width = if (isSelectionMode && isSelected) 1.5.dp else 1.dp,
                        color = if (isSelectionMode && isSelected) palette.rose else palette.glassBorder,
                        shape = RoundedCornerShape(16.dp)
                    )
                }
            )
            .then(
                if (isSelectionMode && onToggleSelect != null) {
                    Modifier.clickable { onToggleSelect() }
                } else {
                    Modifier
                }
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelectionMode && isSelected) {
                palette.rose.copy(alpha = 0.08f)
            } else {
                palette.glassSurface
            }
        )
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Card Header: 1 clean line for time + inline session/msg/task metadata below (no top-right buttons)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val userZone = remember(prefs.getUserTimezone()) {
                    try {
                        java.time.ZoneId.of(prefs.getUserTimezone())
                    } catch (_: Throwable) {
                        java.time.ZoneId.systemDefault()
                    }
                }
                val isDaytimeCard = remember(item.targetTimeSlot, item.timestamp, userZone) {
                    isDaytimeSummaryHour(resolveSummaryHour(item.targetTimeSlot, item.timestamp, userZone))
                }
                val isMonochromeWhite = !palette.isCustomWallpaper &&
                    palette.preset == com.csorca.orcaaitu.ui.theme.AppThemePreset.SWISS_PAPER
                val isPixelBadge = !palette.isCustomWallpaper &&
                    palette.preset == com.csorca.orcaaitu.ui.theme.AppThemePreset.PIXEL_NATURE
                val headerIconShape = com.csorca.orcaaitu.ui.components.aituThemeShape(isPixelBadge, 9.dp)
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .background(
                            if (isMonochromeWhite) palette.glassSurfaceInner else palette.primary.copy(alpha = 0.14f),
                            headerIconShape
                        )
                        .border(
                            1.dp,
                            if (isMonochromeWhite) palette.glassBorderSubtle else palette.primary.copy(alpha = 0.25f),
                            headerIconShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    AituVectorIcon(
                        kind = if (isDaytimeCard) AituIconKind.SUN_CLOUD else AituIconKind.MOON_CLOUD,
                        tint = palette.primary,
                        active = true,
                        size = 18.dp
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = formatSummaryCardHeader(item.targetTimeSlot),
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = when {
                            isPixelNature -> Vt323FontFamily
                            palette.useSerifHeaders -> FontFamily.Serif
                            else -> FontFamily.Default
                        },
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary
                    )
                    val sessionLabel = item.sessionName
                        ?.trim()
                        ?.takeIf { it.isNotBlank() }
                        ?: if (isEn) "Main session" else "Phiên chính"
                    val metaSummary = buildString {
                        append(sessionLabel)
                        append(" · ")
                        if (item.messageCount > 0) {
                            append(if (isEn) "${item.messageCount} msgs · " else "${item.messageCount} tin · ")
                        }
                        append(if (isEn) "${parsed.totalTaskCount} tasks" else "${parsed.totalTaskCount} việc")
                    }
                    Text(
                        text = metaSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )
                }
                if (isSelectionMode) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(if (isPixelNature) 3.dp else 6.dp))
                            .background(if (isSelected) palette.rose else Color.Transparent)
                            .border(
                                width = 1.5.dp,
                                color = if (isSelected) palette.rose else palette.textMuted,
                                shape = RoundedCornerShape(if (isPixelNature) 3.dp else 6.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            AituVectorIcon(
                                kind = AituIconKind.CHECK,
                                tint = Color.White,
                                size = 14.dp
                            )
                        }
                    }
                }
            }

            // ================= PHẦN 1: NỘI DUNG TÓM TẮT (Nhấn giữ để nghe · Đúp để chép) =================
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isPixelNature) {
                            Modifier.pixelPanelFrame(
                                accentColor = if (isThisCardSpeaking) palette.accent else palette.emerald,
                                cornerRadiusDp = 12.dp,
                                subtle = !isThisCardSpeaking
                            )
                        } else {
                            Modifier.border(
                                width = 1.dp,
                                color = if (isThisCardSpeaking) palette.accent else palette.glassBorderSubtle,
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    )
                    .then(
                        if (!isSelectionMode) {
                            Modifier.combinedClickable(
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
                            )
                        } else {
                            Modifier
                        }
                    ),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(
                    containerColor = palette.glassSurfaceInner
                )
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isThisCardSpeaking) {
                        val isPixelSpk = !palette.isCustomWallpaper &&
                            palette.preset == com.csorca.orcaaitu.ui.theme.AppThemePreset.PIXEL_NATURE
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .background(
                                    palette.accent.copy(alpha = 0.16f),
                                    com.csorca.orcaaitu.ui.components.aituThemeShape(isPixelSpk, 10.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            AituVectorIcon(
                                kind = AituIconKind.VOLUME_UP,
                                tint = palette.accent,
                                active = true,
                                secondaryFill = palette.accent.copy(alpha = 0.2f),
                                size = 13.dp
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isEn) "Speaking (Tap to stop)" else "Đang đọc (Chạm dừng)",
                                color = palette.accent,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (parsed.conciseAdvice.isNotBlank()) {
                        Text(
                            text = parsed.conciseAdvice,
                            color = palette.textPrimary,
                            style = MaterialTheme.typography.bodyMedium,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Normal
                        )
                    }
                }
            }

                // ================= PHẦN 2: BẢNG NHIỆM VỤ =================
                val dissolvingSnapshot = dissolvingTasks.toMap()
                val (sortedToDo, sortedPlanned, allTasksDone, cancelledTasks) = remember(
                    resolvedTaskInfoMap,
                    isPinnedLookup,
                    dissolvingSnapshot
                ) {
                    fun isCompleted(t: TaskItem): Boolean {
                        return SystemAlarmHelper.isTaskEffectivelyCompleted(t.status, getResolvedInfo(t).alarmEntity?.status)
                    }
                    fun isCancelled(t: TaskItem): Boolean {
                        return getResolvedInfo(t).alarmEntity?.status == SmartAlarmStatus.CANCELLED
                    }

                    val uncompletedFromDone = parsed.tasksDone.filter { !isCompleted(it) && !isCancelled(it) }
                    val todo = (
                        parsed.tasksToDo.filterNot {
                            val d = dissolvingSnapshot[it.title]
                            (isCompleted(it) || isCancelled(it)) && (d == null || d.fromDoneList)
                        } + uncompletedFromDone
                    ).distinctBy { it.title }
                        .sortedByDescending { isTaskPinnedFast(it.title) }
                    val planned = parsed.tasksPlanned
                        .filterNot {
                            val d = dissolvingSnapshot[it.title]
                            (isCompleted(it) || isCancelled(it)) && (d == null || d.fromDoneList)
                        }
                        .sortedByDescending { isTaskPinnedFast(it.title) }
                    val done = (
                        parsed.tasksDone.filter {
                            val d = dissolvingSnapshot[it.title]
                            isCompleted(it) && !(isCancelled(it) && d?.fromDoneList != true)
                        } +
                        parsed.tasksToDo.filter {
                            val d = dissolvingSnapshot[it.title]
                            isCompleted(it) && ((!isCancelled(it) && d == null) || d?.fromDoneList == true)
                        } +
                        parsed.tasksPlanned.filter {
                            val d = dissolvingSnapshot[it.title]
                            isCompleted(it) && ((!isCancelled(it) && d == null) || d?.fromDoneList == true)
                        }
                    ).distinctBy { it.title }
                    val cancelled = (parsed.tasksToDo + parsed.tasksPlanned + parsed.tasksDone)
                        .filter { isCancelled(it) && !dissolvingSnapshot.containsKey(it.title) }
                        .distinctBy { it.title }
                    listOf(todo, planned, done, cancelled)
                }
                var showCancelledTasks by remember(item.id) { mutableStateOf(false) }

                if (sortedToDo.isNotEmpty() || sortedPlanned.isNotEmpty() || allTasksDone.isNotEmpty() || cancelledTasks.isNotEmpty()) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (isPixelNature) {
                                    Modifier.pixelPanelFrame(
                                        accentColor = palette.emerald,
                                        cornerRadiusDp = 12.dp,
                                        subtle = true
                                    )
                                } else {
                                    Modifier.border(1.dp, palette.glassBorderSubtle, RoundedCornerShape(12.dp))
                                }
                            ),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = palette.glassSurfaceInner)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AituVectorIcon(
                                    kind = AituIconKind.TASKS_CHECK,
                                    tint = palette.emerald,
                                    active = true,
                                    secondaryFill = palette.emerald.copy(alpha = 0.16f),
                                    size = 14.dp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isEn) "Tasks" else "Nhiệm vụ",
                                    color = palette.emerald,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            sortedToDo.forEach { task ->
                                val resolved = getResolvedInfo(task)
                                val alarmId = resolved.alarmId
                                val alarmEntity = resolved.alarmEntity
                                val isTaskPinned = isTaskPinnedFast(task.title)
                                val dissolveState = dissolvingTasks[task.title]
                                val activeDissolveKind = dissolveState?.takeIf { !it.fromDoneList }?.kind
                                androidx.compose.runtime.key("todo_${task.title}") {
                                    SwipeableTaskItemRow(
                                        task = task,
                                        badgeColor = palette.rose,
                                        alarmEntity = alarmEntity,
                                        preParsedDeadline = resolved.parsedDeadline,
                                        isToDoSection = true,
                                        isPinned = isTaskPinned,
                                        isSelectionMode = isSelectionMode,
                                        dissolveKind = activeDissolveKind,
                                        onDissolveFinished = {
                                            localStatusOverrides[task.title] = if (activeDissolveKind?.isCompleteKind == true) {
                                                SmartAlarmStatus.COMPLETED
                                            } else {
                                                SmartAlarmStatus.CANCELLED
                                            }
                                            dissolvingTasks.remove(task.title)
                                        },
                                        onQuickAlarmToggle = { handleQuickAlarmToggle(task, alarmId, alarmEntity) },
                                        onOpenAlarmDetail = { selectedTaskForAlarm = task },
                                        onComplete = {
                                            if (dissolvingTasks.containsKey(task.title)) return@SwipeableTaskItemRow
                                            dissolvingTasks[task.title] = DissolvingTaskState(completeDissolveKind, fromDoneList = false)
                                            prefs.setTaskPinned(task.title, false)
                                            SystemAlarmHelper.markTaskCompleted(context, task.title, alarmId)
                                            Toast.makeText(context, "✓ Đã hoàn thành: ${task.title.take(20)}...", Toast.LENGTH_SHORT).show()
                                        },
                                        onRequestCancel = {
                                            taskToConfirmCancel = Triple(task, alarmId, false)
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
                                val dissolveState = dissolvingTasks[task.title]
                                val activeDissolveKind = dissolveState?.takeIf { !it.fromDoneList }?.kind
                                androidx.compose.runtime.key("planned_${task.title}") {
                                    SwipeableTaskItemRow(
                                        task = task,
                                        badgeColor = palette.amber,
                                        alarmEntity = alarmEntity,
                                        preParsedDeadline = resolved.parsedDeadline,
                                        isToDoSection = false,
                                        isPinned = isTaskPinned,
                                        isSelectionMode = isSelectionMode,
                                        dissolveKind = activeDissolveKind,
                                        onDissolveFinished = {
                                            localStatusOverrides[task.title] = if (activeDissolveKind?.isCompleteKind == true) {
                                                SmartAlarmStatus.COMPLETED
                                            } else {
                                                SmartAlarmStatus.CANCELLED
                                            }
                                            dissolvingTasks.remove(task.title)
                                        },
                                        onQuickAlarmToggle = { handleQuickAlarmToggle(task, alarmId, alarmEntity) },
                                        onOpenAlarmDetail = { selectedTaskForAlarm = task },
                                        onComplete = {
                                            if (dissolvingTasks.containsKey(task.title)) return@SwipeableTaskItemRow
                                            dissolvingTasks[task.title] = DissolvingTaskState(completeDissolveKind, fromDoneList = false)
                                            prefs.setTaskPinned(task.title, false)
                                            SystemAlarmHelper.markTaskCompleted(context, task.title, alarmId)
                                            Toast.makeText(context, "✓ Đã hoàn thành: ${task.title.take(20)}...", Toast.LENGTH_SHORT).show()
                                        },
                                        onRequestCancel = {
                                            taskToConfirmCancel = Triple(task, alarmId, false)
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
                                val dissolveState = dissolvingTasks[task.title]
                                val activeDissolveKind = dissolveState?.takeIf { it.fromDoneList }?.kind
                                androidx.compose.runtime.key("done_${task.title}") {
                                    SwipeableTaskItemRow(
                                        task = task,
                                        badgeColor = palette.emerald,
                                        alarmEntity = alarmEntity,
                                        preParsedDeadline = resolved.parsedDeadline,
                                        isPinned = false,
                                        isSelectionMode = isSelectionMode,
                                        dissolveKind = activeDissolveKind,
                                        onDissolveFinished = {
                                            localStatusOverrides[task.title] = SmartAlarmStatus.CANCELLED
                                            dissolvingTasks.remove(task.title)
                                        },
                                        onQuickAlarmToggle = { handleQuickAlarmToggle(task, alarmId, alarmEntity) },
                                        onOpenAlarmDetail = { selectedTaskForAlarm = task },
                                        onComplete = {
                                            localStatusOverrides[task.title] = SmartAlarmStatus.COMPLETED
                                            prefs.setTaskPinned(task.title, false)
                                            SystemAlarmHelper.markTaskCompleted(context, task.title, alarmId)
                                            Toast.makeText(context, "✓ Đã hoàn thành: ${task.title.take(20)}...", Toast.LENGTH_SHORT).show()
                                        },
                                        onRequestCancel = {},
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
                                    color = palette.textMuted,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .then(
                                            if (!isSelectionMode) {
                                                Modifier.clickable { showCancelledTasks = !showCancelledTasks }
                                            } else {
                                                Modifier
                                            }
                                        )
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
                                                badgeColor = palette.rose,
                                                alarmEntity = alarmEntity,
                                                preParsedDeadline = resolved.parsedDeadline,
                                                isPinned = false,
                                                isSelectionMode = isSelectionMode,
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
        val (cancellingTask, cancellingAlarmId, fromDoneList) = taskToConfirmCancel!!
        AlertDialog(
            onDismissRequest = { taskToConfirmCancel = null },
            title = {
                Text("Hủy nhiệm vụ này?", fontWeight = FontWeight.Bold, color = palette.textPrimary)
            },
            text = {
                Text(
                    "Nhiệm vụ \"${cancellingTask.title}\" sẽ được hủy và AI sẽ ghi nhớ để không đưa lại vào các ca sau.",
                    color = palette.textSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!dissolvingTasks.containsKey(cancellingTask.title)) {
                            dissolvingTasks[cancellingTask.title] = DissolvingTaskState(
                                kind = cancelDissolveKind,
                                fromDoneList = fromDoneList
                            )
                        }
                        prefs.setTaskPinned(cancellingTask.title, false)
                        SystemAlarmHelper.markTaskCancelled(context, cancellingTask.title, cancellingAlarmId)
                        Toast.makeText(context, "Đã hủy nhiệm vụ. AI sẽ không đề xuất lại.", Toast.LENGTH_SHORT).show()
                        taskToConfirmCancel = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.rose)
                ) {
                    Text("Xác nhận hủy", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { taskToConfirmCancel = null }) {
                    Text("Giữ lại", color = palette.textSecondary)
                }
            },
            containerColor = palette.surface
        )
    }

    if (taskToConfirmRestore != null) {
        val (restoringTask, restoringAlarmId) = taskToConfirmRestore!!
        AlertDialog(
            onDismissRequest = { taskToConfirmRestore = null },
            title = {
                Text("Khôi phục nhiệm vụ?", fontWeight = FontWeight.Bold, color = palette.textPrimary)
            },
            text = {
                Text(
                    "Bạn có muốn khôi phục lại nhiệm vụ \"${restoringTask.title}\" về danh sách việc cần làm không?",
                    color = palette.textSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        localStatusOverrides[restoringTask.title] = SmartAlarmStatus.PROPOSED
                        SystemAlarmHelper.restoreCancelledTask(context, restoringTask.title, restoringAlarmId)
                        Toast.makeText(context, "Đã khôi phục nhiệm vụ thành công!", Toast.LENGTH_SHORT).show()
                        taskToConfirmRestore = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.emerald)
                ) {
                    Text("Khôi phục", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { taskToConfirmRestore = null }) {
                    Text("Hủy bỏ", color = palette.textSecondary)
                }
            },
            containerColor = palette.surface
        )
    }

    if (taskToConfirmUncomplete != null) {
        val (uncompletingTask, uncompletingAlarmId) = taskToConfirmUncomplete!!
        AlertDialog(
            onDismissRequest = { taskToConfirmUncomplete = null },
            title = {
                Text("Đưa về chưa hoàn thành?", fontWeight = FontWeight.Bold, color = palette.textPrimary)
            },
            text = {
                Text(
                    "Bạn có muốn đưa nhiệm vụ \"${uncompletingTask.title}\" về lại danh sách việc cần làm (chưa hoàn thành) để tiếp tục theo dõi không?",
                    color = palette.textSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        localStatusOverrides[uncompletingTask.title] = SmartAlarmStatus.PROPOSED
                        SystemAlarmHelper.uncompleteTask(context, uncompletingTask.title, uncompletingAlarmId)
                        Toast.makeText(context, "Đã đưa về trạng thái chưa hoàn thành!", Toast.LENGTH_SHORT).show()
                        taskToConfirmUncomplete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primary,
                        contentColor = palette.onPrimary
                    )
                ) {
                    Text("Xác nhận", color = palette.onPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { taskToConfirmUncomplete = null }) {
                    Text("Hủy bỏ", color = palette.textSecondary)
                }
            },
            containerColor = palette.surface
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
    isToDoSection: Boolean = true,
    isPinned: Boolean = false,
    isSelectionMode: Boolean = false,
    dissolveKind: TaskDissolveKind? = null,
    onDissolveFinished: () -> Unit = {},
    onQuickAlarmToggle: () -> Unit,
    onOpenAlarmDetail: () -> Unit,
    onComplete: () -> Unit,
    onRequestCancel: () -> Unit,
    onRequestRestore: () -> Unit = {},
    onRequestUncomplete: () -> Unit = {}
) {
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    val pixelVfxController = LocalPixelVfxController.current
    val isCompleted = SystemAlarmHelper.isTaskEffectivelyCompleted(task.status, alarmEntity?.status)
    val isCancelled = alarmEntity?.status == SmartAlarmStatus.CANCELLED
    val isAlarmActive = alarmEntity?.status == SmartAlarmStatus.ACTIVE
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val isEn = strings.language == AppLanguage.ENGLISH

    val parsedDt = preParsedDeadline ?: remember(task.deadline) { SystemAlarmHelper.parseDateTimeFromText(task.deadline) }
    val proposedTimeLabel = parsedDt?.timeLabel ?: (if (isEn) "Alarm" else "Hẹn giờ")
    var cardRootBounds by remember(task.title) { mutableStateOf<Rect?>(null) }
    val isExternalPixelVfx = pixelVfxController != null &&
        (dissolveKind == TaskDissolveKind.PIXEL_SMOKE || dissolveKind == TaskDissolveKind.PIXEL_BURN)
    var hasLaunchedExternalVfx by remember(dissolveKind, task.title) { mutableStateOf(false) }

    LaunchedEffect(dissolveKind, task.title, cardRootBounds) {
        val controller = pixelVfxController ?: return@LaunchedEffect
        if (!hasLaunchedExternalVfx && isExternalPixelVfx) {
            val bounds = cardRootBounds ?: return@LaunchedEffect
            hasLaunchedExternalVfx = true
            controller.launch(
                kind = dissolveKind!!,
                boundsInRoot = bounds,
                seedBase = task.title.hashCode()
            )
        }
    }

    val haptic = LocalHapticFeedback.current
    val dismissState = rememberSwipeToDismissBoxState(
        positionalThreshold = { totalDistance -> totalDistance * 0.42f },
        confirmValueChange = { dismissValue ->
            if (dissolveKind != null) return@rememberSwipeToDismissBoxState false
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

    LaunchedEffect(dissolveKind) {
        if (dissolveKind != null && dismissState.currentValue != SwipeToDismissBoxValue.Settled) {
            dismissState.snapTo(SwipeToDismissBoxValue.Settled)
        }
    }

    val isArmed = dismissState.targetValue == SwipeToDismissBoxValue.StartToEnd ||
        dismissState.targetValue == SwipeToDismissBoxValue.EndToStart
    LaunchedEffect(isArmed) {
        if (isArmed) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        modifier = Modifier.onGloballyPositioned { coords ->
            cardRootBounds = coords.boundsInRoot()
        },
        enableDismissFromStartToEnd = !isSelectionMode && dissolveKind == null && !isCompleted && !isCancelled,
        enableDismissFromEndToStart = !isSelectionMode && dissolveKind == null && !isCompleted && !isCancelled,
        backgroundContent = {
            if (dissolveKind != null) return@SwipeToDismissBox
            val direction = dismissState.dismissDirection
            val color = when {
                direction == SwipeToDismissBoxValue.Settled -> Color.Transparent
                !isArmed -> palette.surfaceVariant.copy(alpha = 0.65f)
                direction == SwipeToDismissBoxValue.StartToEnd -> palette.emerald.copy(alpha = 0.85f)
                direction == SwipeToDismissBoxValue.EndToStart -> palette.rose.copy(alpha = 0.85f)
                else -> Color.Transparent
            }
            val alignment = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                SwipeToDismissBoxValue.EndToStart -> Alignment.CenterEnd
                else -> Alignment.Center
            }
            val iconKind = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> AituIconKind.CHECK
                SwipeToDismissBoxValue.EndToStart -> AituIconKind.TRASH
                else -> null
            }
            val text = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> if (isEn) "Complete ✓" else "Hoàn thành ✓"
                SwipeToDismissBoxValue.EndToStart -> if (isEn) "Cancel task ✕" else "Hủy việc ✕"
                else -> ""
            }
            val contentTint = if (isArmed) Color.White else palette.textMuted
            val isPixelTask = !palette.isCustomWallpaper &&
                palette.preset == com.csorca.orcaaitu.ui.theme.AppThemePreset.PIXEL_NATURE

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(color, com.csorca.orcaaitu.ui.components.aituThemeShape(isPixelTask, 10.dp))
                    .padding(horizontal = 16.dp),
                contentAlignment = alignment
            ) {
                if (iconKind != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AituVectorIcon(kind = iconKind, tint = contentTint, active = true, size = 16.dp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text, color = contentTint, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }
    ) {
        TaskDissolveContainer(
            dissolveKind = dissolveKind,
            seedKey = task.title,
            baseColor = palette.textSecondary,
            accentColor = if (dissolveKind?.isCompleteKind == true) palette.emerald else palette.rose,
            onDissolveFinished = onDissolveFinished,
            useExternalHost = isExternalPixelVfx
        ) {
            val pixelVisualState = remember(isCompleted, isCancelled, isToDoSection, isPinned, parsedDt) {
                resolvePixelTaskVisualState(
                    isCompleted = isCompleted,
                    isCancelled = isCancelled,
                    isToDoSection = isToDoSection,
                    isPinned = isPinned,
                    parsedDeadline = parsedDt
                )
            }
            val cardBgColor = if (isPixelNature) {
                when (pixelVisualState) {
                    PixelTaskVisualState.CANCELLED -> Color(0x8AE2E8F0)
                    PixelTaskVisualState.COMPLETED -> Color(0x88E4EDE8)
                    else -> palette.glassSurfaceCard
                }
            } else {
                palette.glassSurfaceCard
            }
            val borderMod = if (isPixelNature) {
                Modifier.pixelTaskCardFrame(
                    state = pixelVisualState,
                    seed = task.title.hashCode(),
                    cornerRadiusDp = 10.dp
                )
            } else {
                Modifier.border(
                    1.dp,
                    if (isCompleted) palette.emerald.copy(alpha = 0.5f) else if (isCancelled) palette.rose.copy(alpha = 0.35f) else badgeColor.copy(alpha = 0.45f),
                    RoundedCornerShape(10.dp)
                )
            }
            Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(cardBgColor, RoundedCornerShape(10.dp))
                .then(borderMod)
                .then(
                    if (!isSelectionMode) {
                        Modifier.combinedClickable(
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
                    } else {
                        Modifier
                    }
                )
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val pillShape4 = com.csorca.orcaaitu.ui.components.aituThemeShape(
                    !palette.isCustomWallpaper && palette.preset == com.csorca.orcaaitu.ui.theme.AppThemePreset.PIXEL_NATURE,
                    4.dp
                )
                val pillShape6 = com.csorca.orcaaitu.ui.components.aituThemeShape(
                    !palette.isCustomWallpaper && palette.preset == com.csorca.orcaaitu.ui.theme.AppThemePreset.PIXEL_NATURE,
                    6.dp
                )
                if (isCompleted) {
                    AituVectorIcon(
                        kind = AituIconKind.CHECK,
                        tint = palette.emerald,
                        active = true,
                        size = 15.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = task.title,
                    color = if (isCompleted || isCancelled) palette.textMuted else palette.textPrimary,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = if (isCompleted || isCancelled) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                    modifier = Modifier.weight(1f)
                )
                if (isCancelled) {
                    Box(
                        modifier = Modifier
                            .background(palette.rose.copy(alpha = 0.15f), pillShape4)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(if (isEn) "Cancelled" else "Đã hủy", color = palette.rose, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val badgeShape6 = com.csorca.orcaaitu.ui.components.aituThemeShape(
                    !palette.isCustomWallpaper && palette.preset == com.csorca.orcaaitu.ui.theme.AppThemePreset.PIXEL_NATURE,
                    6.dp
                )
                if (isPinned && !isCompleted && !isCancelled) {
                    Box(
                        modifier = Modifier
                            .background(palette.amber.copy(alpha = 0.16f), badgeShape6)
                            .border(1.dp, palette.amber.copy(alpha = 0.4f), badgeShape6)
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AituVectorIcon(
                                kind = AituIconKind.PIN,
                                tint = palette.amber,
                                active = true,
                                secondaryFill = palette.amber.copy(alpha = 0.2f),
                                size = 11.dp
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isEn) "Pinned" else "Đã ghim",
                                color = palette.amber,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.5.sp
                            )
                        }
                    }
                }
                if (task.deadline.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .background(badgeColor.copy(alpha = 0.15f), badgeShape6)
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AituVectorIcon(
                                kind = AituIconKind.ALARM_CLOCK,
                                tint = badgeColor,
                                active = true,
                                secondaryFill = badgeColor.copy(alpha = 0.18f),
                                size = 11.dp
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = task.deadline,
                                color = badgeColor,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                if (task.source.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .background(palette.surfaceVariant.copy(alpha = 0.6f), badgeShape6)
                            .then(
                                if (!isSelectionMode) {
                                    Modifier.clickable {
                                        ChatIntentManager.jumpToChat(
                                            context = context,
                                            chatRefId = task.chatRefId,
                                            sourceText = task.source,
                                            taskTitle = task.title
                                        )
                                    }
                                } else {
                                    Modifier
                                }
                            )
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AituVectorIcon(
                                kind = AituIconKind.CHAT_BUBBLE,
                                tint = palette.textSecondary,
                                size = 11.dp
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = task.source,
                                color = palette.textSecondary,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                if (!isCompleted && !isCancelled) {
                    val pillBg = if (isAlarmActive) palette.emerald.copy(alpha = 0.18f) else palette.accent.copy(alpha = 0.12f)
                    val pillBorder = if (isAlarmActive) palette.emerald.copy(alpha = 0.6f) else palette.accent.copy(alpha = 0.35f)
                    val pillColor = if (isAlarmActive) palette.emerald else palette.accent

                    Box(
                        modifier = Modifier
                            .background(pillBg, badgeShape6)
                            .border(1.dp, pillBorder, badgeShape6)
                            .then(
                                if (!isSelectionMode) {
                                    Modifier.clickable { onQuickAlarmToggle() }
                                } else {
                                    Modifier
                                }
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AituVectorIcon(
                                kind = if (isAlarmActive) AituIconKind.CHECK else AituIconKind.ALARM_CLOCK,
                                tint = pillColor,
                                active = isAlarmActive,
                                secondaryFill = pillColor.copy(alpha = 0.18f),
                                size = 11.dp
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isAlarmActive) {
                                    alarmEntity?.targetDateLabel?.let { "✓ $it" } ?: (if (isEn) "✓ Set $proposedTimeLabel" else "✓ Đã đặt $proposedTimeLabel")
                                } else {
                                    if (isEn) "Set $proposedTimeLabel" else "Đặt $proposedTimeLabel"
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
}

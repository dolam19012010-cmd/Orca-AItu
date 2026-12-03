package com.csorca.orcaaitu.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import com.csorca.orcaaitu.service.ChatIntentManager
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.csorca.orcaaitu.data.local.SmartAlarmEntity
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.domain.alarm.AlarmCascadeMode
import com.csorca.orcaaitu.domain.alarm.SystemAlarmHelper
import com.csorca.orcaaitu.domain.filter.TaskItem
import com.csorca.orcaaitu.ui.locale.AppLanguage
import java.util.Calendar
import java.util.Locale
import com.csorca.orcaaitu.ui.theme.AccentAmber
import com.csorca.orcaaitu.ui.theme.AccentCyan
import com.csorca.orcaaitu.ui.theme.AccentEmerald
import com.csorca.orcaaitu.ui.theme.AccentRose
import com.csorca.orcaaitu.ui.theme.CardBorder
import com.csorca.orcaaitu.ui.theme.LocalAituColors
import com.csorca.orcaaitu.ui.theme.PrimaryIndigo
import com.csorca.orcaaitu.ui.theme.SurfaceDark
import com.csorca.orcaaitu.ui.theme.SurfaceVariantDark
import com.csorca.orcaaitu.ui.theme.TextMutedDark
import com.csorca.orcaaitu.ui.theme.TextPrimaryDark
import com.csorca.orcaaitu.ui.theme.TextSecondaryDark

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
                com.csorca.orcaaitu.domain.alarm.ParsedDateTime(cal, false, if (isEn) "Today" else "Hôm nay", timeLbl)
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
                            if (isPinned) AccentAmber.copy(alpha = 0.15f) else SurfaceVariantDark.copy(alpha = 0.4f),
                            RoundedCornerShape(8.dp)
                        )
                        .border(
                            width = 1.dp,
                            color = if (isPinned) AccentAmber.copy(alpha = 0.5f) else CardBorder,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { isPinned = !isPinned }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = isPinned,
                        onCheckedChange = { isPinned = it },
                        colors = CheckboxDefaults.colors(checkedColor = AccentAmber)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column {
                        Text(
                            text = "📌 Ghim nhiệm vụ lên đầu",
                            fontWeight = FontWeight.Bold,
                            color = if (isPinned) AccentAmber else TextSecondaryDark,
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
                                    color = if (parsedDateTime?.isFarFuture == true) AccentAmber else TextMutedDark,
                                    fontWeight = if (parsedDateTime?.isFarFuture == true) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }

                        // Far future tip
                        if (parsedDateTime?.isFarFuture == true) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(AccentAmber.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                                    .border(1.dp, AccentAmber.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                                    .padding(8.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "💡 Lịch hẹn tương lai (> 24 giờ):",
                                        color = AccentAmber,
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
                                                        color = if (isSelected) PrimaryIndigo.copy(alpha = 0.18f) else SurfaceVariantDark.copy(alpha = 0.4f),
                                                        shape = RoundedCornerShape(8.dp)
                                                    )
                                                    .clickable { cascadeIntervalMinutes = interval }
                                                    .padding(vertical = 6.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "${interval}p",
                                                    color = if (isSelected) AccentCyan else TextPrimaryDark,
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
                                .background(SurfaceVariantDark.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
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
                    contentColor = LocalAituColors.current.onPrimary
                ),
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = LocalAituColors.current.onPrimary
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Lưu thiết lập",
                    fontWeight = FontWeight.Bold,
                    color = LocalAituColors.current.onPrimary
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

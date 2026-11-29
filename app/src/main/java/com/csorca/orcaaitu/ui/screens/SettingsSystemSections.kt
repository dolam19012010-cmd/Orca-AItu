package com.csorca.orcaaitu.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import com.csorca.orcaaitu.ui.locale.LocalAppStrings
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.BorderStroke
import com.csorca.orcaaitu.data.preferences.AppFilterRule
import com.csorca.orcaaitu.data.preferences.ChatFilterMode
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.csorca.orcaaitu.R
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.service.FloatingBubbleService
import com.csorca.orcaaitu.service.OemSurvivalHelper
import com.csorca.orcaaitu.ui.theme.AccentCyan
import com.csorca.orcaaitu.ui.theme.AccentEmerald
import com.csorca.orcaaitu.ui.theme.AccentRose
import com.csorca.orcaaitu.ui.theme.AccentAmber
import com.csorca.orcaaitu.ui.theme.BackgroundDark
import com.csorca.orcaaitu.ui.theme.CardBorder
import com.csorca.orcaaitu.ui.theme.GlassBorder
import com.csorca.orcaaitu.ui.theme.GlassBorderSubtle
import com.csorca.orcaaitu.ui.theme.GlassSurfaceDark
import com.csorca.orcaaitu.ui.theme.PrimaryIndigo
import com.csorca.orcaaitu.ui.theme.PrimaryIndigoLight
import com.csorca.orcaaitu.ui.theme.SurfaceDark
import com.csorca.orcaaitu.ui.theme.SurfaceVariantDark
import com.csorca.orcaaitu.ui.theme.TextMutedDark
import com.csorca.orcaaitu.ui.theme.TextPrimaryDark
import com.csorca.orcaaitu.ui.theme.TextSecondaryDark
import com.csorca.orcaaitu.ui.wallpaper.WallpaperMode

@Composable
internal fun ScheduledHoursSection(
    scheduledHours: List<String>,
    onAddHourClick: () -> Unit,
    onRemoveHour: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "AI sẽ quét thông báo và hiện bong bóng tổng hợp báo cáo vào đúng các khung giờ này.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondaryDark,
                modifier = Modifier.weight(1f)
            )

            Spacer(modifier = Modifier.width(8.dp))

            OutlinedButton(
                onClick = onAddHourClick,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentCyan),
                border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.6f))
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = AccentCyan)
                Spacer(modifier = Modifier.width(4.dp))
                Text("Th\u00EAm", fontSize = 12.sp, color = AccentCyan, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }

        // List of hour chips
        if (scheduledHours.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                scheduledHours.chunked(2).forEach { rowHours ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowHours.forEach { hourStr ->
                            RemovableHourChip(
                                time = hourStr,
                                modifier = Modifier.weight(1f),
                                onRemove = { onRemoveHour(hourStr) }
                            )
                        }
                        if (rowHours.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            Text(
                text = "Chưa có khung giờ nào. Bấm 'Thêm' để thiết lập.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMutedDark
            )
        }
    }
}

@Composable
private fun RemovableHourChip(
    time: String,
    modifier: Modifier = Modifier,
    onRemove: () -> Unit
) {
    Card(
        modifier = modifier.border(1.dp, CardBorder, RoundedCornerShape(12.dp)),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = time,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = AccentCyan
                )
                Text(
                    text = "Báo cáo tự động",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMutedDark,
                    fontSize = 10.sp
                )
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Xóa giờ",
                    tint = AccentRose.copy(alpha = 0.8f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun AppMonitoredSection(
    zaloEnabled: Boolean,
    telegramEnabled: Boolean,
    messengerEnabled: Boolean,
    filterRules: Map<String, AppFilterRule>,
    onToggleZalo: (Boolean) -> Unit,
    onToggleTelegram: (Boolean) -> Unit,
    onToggleMessenger: (Boolean) -> Unit,
    onOpenFilterDialog: (String) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "Chọn các ứng dụng nhận tin nhắn mà AI sẽ theo dõi để phát hiện công việc. Nhấn giữ vào từng ứng dụng để cài đặt Bộ lọc (Chặn hoặc Chỉ định riêng).",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondaryDark
        )

        AppToggleRow(
            appName = "Zalo",
            packageDescription = UserPreferences.PACKAGE_ZALO,
            isChecked = zaloEnabled,
            rule = filterRules[UserPreferences.PACKAGE_ZALO],
            onCheckedChange = onToggleZalo,
            onLongClick = { onOpenFilterDialog(UserPreferences.PACKAGE_ZALO) }
        )

        AppToggleRow(
            appName = "Telegram",
            packageDescription = UserPreferences.PACKAGE_TELEGRAM,
            isChecked = telegramEnabled,
            rule = filterRules[UserPreferences.PACKAGE_TELEGRAM],
            onCheckedChange = onToggleTelegram,
            onLongClick = { onOpenFilterDialog(UserPreferences.PACKAGE_TELEGRAM) }
        )

        AppToggleRow(
            appName = "Facebook Messenger",
            packageDescription = UserPreferences.PACKAGE_MESSENGER,
            isChecked = messengerEnabled,
            rule = filterRules[UserPreferences.PACKAGE_MESSENGER],
            onCheckedChange = onToggleMessenger,
            onLongClick = { onOpenFilterDialog(UserPreferences.PACKAGE_MESSENGER) }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppToggleRow(
    appName: String,
    packageDescription: String,
    isChecked: Boolean,
    rule: AppFilterRule? = null,
    onCheckedChange: (Boolean) -> Unit,
    onLongClick: () -> Unit
) {
    val ruleMode = rule?.mode ?: ChatFilterMode.NORMAL_WITH_BLOCK
    val ruleCount = rule?.chatNames?.size ?: 0
    val statusText = if (ruleCount > 0) {
        when (ruleMode) {
            ChatFilterMode.NORMAL_WITH_BLOCK -> "Nghe thường (Chặn $ruleCount chat)"
            ChatFilterMode.STRICT_WHITELIST -> "Chỉ định riêng ($ruleCount chat)"
        }
    } else {
        when (ruleMode) {
            ChatFilterMode.NORMAL_WITH_BLOCK -> "Nghe thường (chưa chặn ai)"
            ChatFilterMode.STRICT_WHITELIST -> "Chỉ định riêng (chưa thêm)"
        }
    }

    val statusColor = if (ruleCount > 0) {
        if (ruleMode == ChatFilterMode.STRICT_WHITELIST) AccentEmerald else AccentAmber
    } else {
        TextMutedDark
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = { onCheckedChange(!isChecked) },
                onLongClick = onLongClick
            )
            .background(SurfaceDark.copy(alpha = 0.5f))
            .border(0.5.dp, GlassBorderSubtle, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = appName,
                    color = TextPrimaryDark,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.5.sp
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "• Giữ để cài lọc",
                    color = PrimaryIndigoLight,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Normal
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "$statusText • $packageDescription",
                color = statusColor,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 11.5.sp
            )
        }
        Switch(
            checked = isChecked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = BackgroundDark,
                checkedTrackColor = PrimaryIndigo,
                uncheckedTrackColor = SurfaceDark,
                uncheckedBorderColor = CardBorder
            )
        )
    }
}

@Composable
internal fun RecommendedPermissionsBanner(
    isNotificationAccessGranted: Boolean,
    isBatteryOptIgnored: Boolean,
    isOverlayGranted: Boolean,
    isExactAlarmGranted: Boolean = true,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, PrimaryIndigo.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .background(PrimaryIndigo.copy(alpha = 0.2f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = AccentCyan,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Cấu Hình Đề Xuất (Cấp Quyền)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimaryDark
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Ẩn đề xuất",
                        tint = TextMutedDark,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Text(
                text = "Cấp các quyền cần thiết để AI có thể đọc thông báo và hiện bong bóng điều phối ổn định trong nền.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondaryDark
            )

            // Permissions list
            if (!isNotificationAccessGranted) {
                PermissionActionRow(
                    icon = Icons.Default.Notifications,
                    iconTint = AccentCyan,
                    title = "Quyền đọc thông báo",
                    desc = "Cho phép thu thập tin Zalo, Telegram, Messenger",
                    buttonText = "Cấp quyền",
                    onGrantClick = {
                        val intent = OemSurvivalHelper.getNotificationAccessIntent(context)
                        context.startActivity(intent)
                    }
                )
            }

            if (!isBatteryOptIgnored) {
                PermissionActionRow(
                    icon = Icons.Default.BatteryChargingFull,
                    iconTint = AccentEmerald,
                    title = "Tắt tối ưu hóa pin",
                    desc = "Giữ AI chạy đúng giờ hẹn, không bị hệ thống tắt",
                    buttonText = "Cấp quyền",
                    onGrantClick = {
                        val intent = OemSurvivalHelper.getIgnoreBatteryOptimizationIntent(context)
                        try {
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            Toast.makeText(context, "Mở cài đặt pin thất bại", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }

            if (!isOverlayGranted) {
                PermissionActionRow(
                    icon = Icons.Default.Security,
                    iconTint = Color(0xFFE4E4E7),
                    title = "Quyền bong bóng chat nổi",
                    desc = "Hiển thị bong bóng tóm tắt trên màn hình",
                    buttonText = "Cấp quyền",
                    onGrantClick = {
                        val intent = FloatingBubbleService.getOverlayPermissionIntent(context)
                        try {
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            Toast.makeText(context, "Mở cài đặt quyền hiển thị nổi thất bại", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }

            if (!isExactAlarmGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PermissionActionRow(
                    icon = Icons.Default.Schedule,
                    iconTint = AccentRose,
                    title = strings.permExactAlarmTitle,
                    desc = strings.permExactAlarmDesc,
                    buttonText = strings.btnGrant,
                    onGrantClick = {
                        try {
                            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            try {
                                val fallbackIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                                context.startActivity(fallbackIntent)
                            } catch (e2: Exception) {
                                Toast.makeText(context, "Mở cài đặt báo thức thất bại", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text("✕ Ẩn thông báo này", color = TextMutedDark, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun PermissionActionRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    desc: String,
    buttonText: String,
    onGrantClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceVariantDark.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
            .padding(10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(iconTint.copy(alpha = 0.15f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimaryDark
                )
                Text(
                    text = desc,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondaryDark,
                    fontSize = 11.sp
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Button(
            onClick = onGrantClick,
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = PrimaryIndigo,
                contentColor = BackgroundDark
            )
        ) {
            Text(buttonText, fontSize = 11.sp, color = BackgroundDark, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun WallpaperSection(
    wallpaperPath: String?,
    wallpaperMode: WallpaperMode,
    onRequestImportWallpaper: () -> Unit,
    onClearWallpaper: () -> Unit,
    onRequestSwitchMode: (WallpaperMode) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Hỗ trợ 3 chế độ: Trong suốt, Kính mờ và Động con quay hồi chuyển 3D Parallax.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondaryDark
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceVariantDark.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
                .padding(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (wallpaperPath != null) "Ảnh nền: Đang áp dụng" else "Ảnh nền: Mặc định tối giản",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = if (wallpaperPath != null) AccentEmerald else TextPrimaryDark
                        )
                        Text(
                            text = if (wallpaperPath != null) "Chế độ hiện tại: ${wallpaperMode.title}" else "Chưa cài đặt ảnh nền tùy chỉnh",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMutedDark,
                            fontSize = 11.sp
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = onRequestImportWallpaper,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrimaryIndigo,
                                contentColor = BackgroundDark
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text(
                                text = if (wallpaperPath != null) "Đổi Ảnh" else "Chọn Ảnh",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = BackgroundDark
                            )
                        }

                        if (wallpaperPath != null) {
                            OutlinedButton(
                                onClick = onClearWallpaper,
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentRose),
                                border = BorderStroke(1.dp, AccentRose.copy(alpha = 0.6f))
                            ) {
                                Text("G\u1EE1 B\u1ECF", fontSize = 11.5.sp, color = AccentRose, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                if (wallpaperPath != null) {
                    Text(
                        text = "CHẾ ĐỘ HIỂN THỊ HÌNH NỀN:",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = AccentCyan,
                        fontSize = 10.5.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WallpaperMode.entries.forEach { m ->
                            val isSelected = (wallpaperMode == m)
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
                                    .clickable { onRequestSwitchMode(m) }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = m.title,
                                        color = if (isSelected) AccentCyan else TextPrimaryDark,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (m == WallpaperMode.DYNAMIC) "👑 Thưởng" else "Miễn phí",
                                        color = if (m == WallpaperMode.DYNAMIC) Color(0xFFF59E0B) else TextMutedDark,
                                        fontSize = 9.sp,
                                        maxLines = 1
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

@Composable
internal fun PermissionsSection(
    isNotificationAccessGranted: Boolean,
    isBatteryOptIgnored: Boolean,
    isOverlayGranted: Boolean,
    isExactAlarmGranted: Boolean
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Trạng thái cấp các quyền hệ thống cốt lõi để trợ lý AI hoạt động bền bỉ trong nền.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondaryDark
        )

        PermissionStatusRow(
            title = "Quyền đọc thông báo",
            isGranted = isNotificationAccessGranted,
            onGrant = { context.startActivity(OemSurvivalHelper.getNotificationAccessIntent(context)) }
        )

        PermissionStatusRow(
            title = "Bỏ qua tối ưu pin",
            isGranted = isBatteryOptIgnored,
            onGrant = {
                try {
                    context.startActivity(OemSurvivalHelper.getIgnoreBatteryOptimizationIntent(context))
                } catch (e: Exception) {
                    Toast.makeText(context, "Mở cài đặt pin thất bại", Toast.LENGTH_SHORT).show()
                }
            }
        )

        PermissionStatusRow(
            title = "Bong bóng chat nổi",
            isGranted = isOverlayGranted,
            onGrant = {
                try {
                    context.startActivity(FloatingBubbleService.getOverlayPermissionIntent(context))
                } catch (e: Exception) {
                    Toast.makeText(context, "Mở cài đặt overlay thất bại", Toast.LENGTH_SHORT).show()
                }
            }
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PermissionStatusRow(
                title = strings.permExactAlarmTitle,
                isGranted = isExactAlarmGranted,
                onGrant = {
                    try {
                        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                        context.startActivity(intent)
                    } catch (e: Exception) {
                        try {
                            val fallbackIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(fallbackIntent)
                        } catch (e2: Exception) {
                            Toast.makeText(context, "Mở cài đặt báo thức thất bại", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            )
        }


        OutlinedButton(
            onClick = {
                val intent = OemSurvivalHelper.getOemAutostartIntent(context)
                if (intent != null) {
                    try {
                        context.startActivity(intent)
                    } catch (e: Exception) {
                        Toast.makeText(context, "Mở cài đặt tự khởi chạy thất bại", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(context, "Thiết bị này không yêu cầu cài đặt autostart riêng.", Toast.LENGTH_SHORT).show()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimaryDark),
            border = BorderStroke(1.dp, GlassBorder)
        ) {
            Text("\uD83D\uDE80 C\u00E0i \u0110\u1EB7t T\u1EF1 Kh\u1EDFi Ch\u1EA1y C\u00F9ng M\u00E1y (Autostart)", fontSize = 12.sp, color = TextPrimaryDark)
        }
    }
}

@Composable
private fun PermissionStatusRow(
    title: String,
    isGranted: Boolean,
    onGrant: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceVariantDark.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(if (isGranted) AccentEmerald else AccentRose, CircleShape)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimaryDark
            )
        }

        if (isGranted) {
            Text(
                text = "✓ Đã cấp",
                style = MaterialTheme.typography.labelSmall,
                color = AccentEmerald,
                fontWeight = FontWeight.Bold
            )
        } else {
            OutlinedButton(
                onClick = onGrant,
                shape = RoundedCornerShape(6.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentCyan),
                border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.6f))
            ) {
                Text("C\u1EA5p quy\u1EC1n", fontSize = 10.sp, color = AccentCyan)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TimezoneAndBackupSection(
    userTimezone: String,
    onSetUserTimezone: (String) -> Unit,
    isBackingUp: Boolean,
    onBackupClick: () -> Unit,
    onRestoreClick: () -> Unit
) {
    var showCustomTzDialog by remember { mutableStateOf(false) }
    var customTzInput by remember { mutableStateOf("") }

    val commonTimezones = listOf(
        "Asia/Ho_Chi_Minh" to "Việt Nam (GMT+7)",
        "Asia/Bangkok" to "Thái Lan (GMT+7)",
        "Asia/Tokyo" to "Nhật Bản (GMT+9)",
        "Asia/Seoul" to "Hàn Quốc (GMT+9)",
        "UTC" to "Giờ Quốc Tế (UTC)"
    )

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // --- Phần Múi Giờ ---
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Múi Giờ Hệ Thống & Thời Gian AI",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = AccentCyan
            )
            Text(
                text = "Múi giờ chuẩn để AI đặt báo thức và tổng hợp chính xác.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondaryDark
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceVariantDark.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                    .border(1.dp, CardBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Múi giờ hiện tại:", fontSize = 11.sp, color = TextMutedDark)
                        Text(userTimezone, fontWeight = FontWeight.Bold, color = AccentEmerald, fontSize = 13.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            customTzInput = userTimezone
                            showCustomTzDialog = true
                        },
                        shape = RoundedCornerShape(6.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(28.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentCyan),
                        border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.6f))
                    ) {
                        Text("T\u00F9y Ch\u1EC9nh Kh\u00E1c", fontSize = 11.sp, color = AccentCyan)
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                commonTimezones.forEach { (tzId, label) ->
                    val isSelected = (userTimezone == tzId)
                    Box(
                        modifier = Modifier
                            .background(
                                if (isSelected) PrimaryIndigo else SurfaceVariantDark.copy(alpha = 0.4f),
                                RoundedCornerShape(6.dp)
                            )
                            .border(
                                1.dp,
                                if (isSelected) AccentCyan else CardBorder,
                                RoundedCornerShape(6.dp)
                            )
                            .clickable { onSetUserTimezone(tzId) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            color = if (isSelected) BackgroundDark else TextPrimaryDark,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = GlassBorderSubtle, thickness = 0.8.dp)

        // --- Phần Sao Lưu & Phục Hồi ---
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Sao Lưu & Phục Hồi Dữ Liệu",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = AccentCyan
            )
            Text(
                text = "Sao lưu toàn bộ cấu hình vào JSON hoặc khôi phục từ bản cũ.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondaryDark
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onBackupClick,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryIndigo,
                        contentColor = BackgroundDark
                    ),
                    shape = RoundedCornerShape(10.dp),
                    enabled = !isBackingUp
                ) {
                    if (isBackingUp) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = BackgroundDark)
                    } else {
                        Text("Sao Lưu (Backup)", fontSize = 12.sp, color = BackgroundDark, fontWeight = FontWeight.Bold)
                    }
                }

                OutlinedButton(
                    onClick = onRestoreClick,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimaryDark),
                    border = BorderStroke(1.dp, CardBorder)
                ) {
                    Text("Ph\u1EE5c H\u1ED3i (Restore)", fontSize = 12.sp, color = TextPrimaryDark)
                }
            }
        }
    }

    if (showCustomTzDialog) {
        AlertDialog(
            onDismissRequest = { showCustomTzDialog = false },
            title = {
                Text("Nhập ID Múi Giờ", fontWeight = FontWeight.Bold, color = TextPrimaryDark)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Nhập mã định danh múi giờ chuẩn Java/IANA (Ví dụ: Asia/Ho_Chi_Minh, Asia/Tokyo, America/New_York, UTC):",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondaryDark
                    )
                    OutlinedTextField(
                        value = customTzInput,
                        onValueChange = { customTzInput = it },
                        singleLine = true,
                        placeholder = { Text("Asia/Ho_Chi_Minh") },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PrimaryIndigo,
                            unfocusedBorderColor = CardBorder,
                            focusedTextColor = TextPrimaryDark,
                            unfocusedTextColor = TextPrimaryDark
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = customTzInput.trim()
                        if (trimmed.isNotBlank()) {
                            onSetUserTimezone(trimmed)
                            showCustomTzDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryIndigo,
                        contentColor = BackgroundDark
                    )
                ) {
                    Text("Áp Dụng", color = BackgroundDark, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomTzDialog = false }) {
                    Text("Hủy", color = TextSecondaryDark)
                }
            },
            containerColor = SurfaceDark
        )
    }
}

@Composable
internal fun BubbleConfigSection(
    isOverlayGranted: Boolean,
    onRequestOverlayPermission: () -> Unit,
    onRestartBubble: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Bong bóng chat AItu hoạt động theo chu trình 3 trạng thái công thái học hoàn toàn tự động:",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondaryDark
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, CardBorder, RoundedCornerShape(12.dp)),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceVariantDark.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // State 1
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier
                            .background(PrimaryIndigo.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text("1", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AccentCyan)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Hiện rõ thò ra (Sáng 100%)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimaryDark
                        )
                        Text(
                            text = "Nhô ra ngoài mép 8dp, sáng rõ. Sau 1.5s không thao tác sẽ tự chuyển sang Trạng thái 2.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondaryDark,
                            fontSize = 11.5.sp
                        )
                    }
                }

                HorizontalDivider(color = CardBorder.copy(alpha = 0.5f))

                // State 2
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier
                            .background(AccentEmerald.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text("2", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AccentEmerald)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Mờ sâu & Thụt vào viền (Mờ 20%)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimaryDark
                        )
                        Text(
                            text = "Thụt sâu vào viền chỉ nhô 12dp, độ mờ sâu 20% không che mắt. Sau 4s không chạm sẽ tự động ẩn đi hoàn toàn.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondaryDark,
                            fontSize = 11.5.sp
                        )
                    }
                }

                HorizontalDivider(color = CardBorder.copy(alpha = 0.5f))

                // State 3
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier
                            .background(Color(0xFF27272A), RoundedCornerShape(6.dp))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text("3", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Tự động ẩn hoàn toàn (Tàng hình 100%)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimaryDark
                        )
                        Text(
                            text = "Ẩn 100% không vướng màn hình. Chỉ cần Lắc nhẹ cổ tay 2 nhịp (Shake to Wake) để mở lại Trạng thái 2. Màn hình thông suốt 100%, không bị che phím nhắn tin hay nút chơi game.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondaryDark,
                            fontSize = 11.5.sp
                        )
                    }
                }
            }
        }

        val context = LocalContext.current
        val prefs = remember { UserPreferences.getInstance(context) }
        var isShakeEnabled by remember { mutableStateOf(prefs.isShakeToWakeEnabled()) }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceVariantDark.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
                .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Lắc tay gọi bóng chat (Shake to Wake)",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimaryDark
                )
                Text(
                    text = "Lắc nhẹ cổ tay 2 nhịp để gọi bóng khi đang ẩn. Giải phóng 100% cảm ứng mép cho Game và Bàn phím.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondaryDark,
                    fontSize = 11.sp
                )
            }
            Switch(
                checked = isShakeEnabled,
                onCheckedChange = {
                    isShakeEnabled = it
                    prefs.setShakeToWakeEnabled(it)
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = BackgroundDark,
                    checkedTrackColor = PrimaryIndigo,
                    uncheckedTrackColor = SurfaceDark,
                    uncheckedBorderColor = CardBorder
                )
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        if (!isOverlayGranted) {
            Button(
                onClick = onRequestOverlayPermission,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentRose)
            ) {
                Text("⚠️ Cấp Quyền Cửa Sổ Nổi Để Dùng Bóng Chat", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
            }
        } else {
            OutlinedButton(
                onClick = onRestartBubble,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentCyan),
                border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.6f))
            ) {
                Text("\uD83D\uDE80 Kh\u1EDFi \u0110\u1ED9ng / M\u1EDF Bong B\u00F3ng Chat Ngay", fontSize = 12.5.sp, color = AccentCyan, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
internal fun AppInfoSection() {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, GlassBorder, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = GlassSurfaceDark)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header: App Logo, Name & Version
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(
                            Brush.linearGradient(listOf(Color(0xFF27272A), Color(0xFF09090B))),
                            RoundedCornerShape(12.dp)
                        )
                        .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_aitu_logo),
                        contentDescription = "AItu Logo",
                        modifier = Modifier.size(28.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "AItu",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimaryDark
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .background(AccentEmerald.copy(alpha = 0.15f), RoundedCornerShape(6.dp))
                                .border(1.dp, AccentEmerald.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "v2.4.0",
                                color = AccentEmerald,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Trợ Lý Tóm Tắt & Điều Phối Đa Mô Hình",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondaryDark,
                        fontSize = 11.sp
                    )
                }
            }

            HorizontalDivider(color = GlassBorderSubtle, thickness = 0.8.dp)

            // Technical Specs Grid
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppInfoRow(
                    label = "Bản dựng (Build)",
                    value = "2026.11.01-Release"
                )
                AppInfoRow(
                    label = "Nhà phát triển",
                    value = "CS AItu"
                )
                AppInfoRow(
                    label = "Động cơ AI",
                    value = "Universal Multi-LLM (Gemini, Groq, OpenRouter)"
                )
                AppInfoRow(
                    label = "Kiến trúc hệ thống",
                    value = "Local-First • On-Device Room & WorkManager"
                )
                AppInfoRow(
                    label = "Bảo vệ riêng tư",
                    value = "PII Data Masking • 100% Cục bộ"
                )
            }

            HorizontalDivider(color = GlassBorderSubtle, thickness = 0.8.dp)

            // Status Badge & Footer
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(AccentEmerald, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Hệ thống hoạt động ổn định",
                        style = MaterialTheme.typography.labelSmall,
                        color = AccentEmerald,
                        fontWeight = FontWeight.Medium
                    )
                }

                Text(
                    text = "© 2026 AItu • CS AItu",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMutedDark,
                    fontSize = 10.sp
                )
            }

            HorizontalDivider(color = GlassBorderSubtle, thickness = 0.8.dp)

            var showApiDebugDialog by remember { mutableStateOf(false) }

            OutlinedButton(
                onClick = { showApiDebugDialog = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentCyan),
                border = androidx.compose.foundation.BorderStroke(1.dp, PrimaryIndigoLight.copy(alpha = 0.6f))
            ) {
                Text(
                    text = "🛠️ Mở Bảng Debug API & Kiểm Tra Lỗi Hệ Thống",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = AccentCyan
                )
            }

            if (showApiDebugDialog) {
                ApiDebugConsoleDialog(
                    onDismiss = { showApiDebugDialog = false }
                )
            }
        }
    }
}

@Composable
private fun AppInfoRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondaryDark,
            fontSize = 11.5.sp
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimaryDark,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.5.sp
        )
    }
}

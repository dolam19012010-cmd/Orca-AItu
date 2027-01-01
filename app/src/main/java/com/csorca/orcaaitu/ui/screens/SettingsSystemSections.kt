package com.csorca.orcaaitu.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.csorca.orcaaitu.ui.locale.LocalAppStrings
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.csorca.orcaaitu.BuildConfig
import com.csorca.orcaaitu.R
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.data.remote.AppVersionInfo
import com.csorca.orcaaitu.data.remote.ManagedProxyClient
import com.csorca.orcaaitu.service.FloatingBubbleService
import com.csorca.orcaaitu.service.OemSurvivalHelper
import kotlinx.coroutines.launch
import com.csorca.orcaaitu.ui.components.AituIconKind
import com.csorca.orcaaitu.ui.components.AituVectorIcon
import com.csorca.orcaaitu.ui.components.aituButtonFrame
import com.csorca.orcaaitu.ui.components.aituThemeShape
import com.csorca.orcaaitu.ui.components.aituThemedPanel
import com.csorca.orcaaitu.ui.components.pixelPanelFrame
import com.csorca.orcaaitu.ui.theme.AccentCyan
import com.csorca.orcaaitu.ui.theme.AccentEmerald
import com.csorca.orcaaitu.ui.theme.AccentRose
import com.csorca.orcaaitu.ui.theme.AccentAmber
import com.csorca.orcaaitu.ui.theme.AppThemePreset
import com.csorca.orcaaitu.ui.theme.CardBorder
import com.csorca.orcaaitu.ui.theme.GlassBorder
import com.csorca.orcaaitu.ui.theme.GlassBorderSubtle
import com.csorca.orcaaitu.ui.theme.GlassSurfaceDark
import com.csorca.orcaaitu.ui.theme.LocalAituColors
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
                text = "Khung giờ tự động (${scheduledHours.size})",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondaryDark,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            val addHourPalette = LocalAituColors.current
            val isPixelAddHour = !addHourPalette.isCustomWallpaper && addHourPalette.preset == AppThemePreset.PIXEL_NATURE
            OutlinedButton(
                onClick = onAddHourClick,
                modifier = Modifier.aituButtonFrame(isPixelAddHour, AccentCyan, subtle = true),
                shape = aituThemeShape(isPixelAddHour, 8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentCyan),
                border = if (isPixelAddHour) null else BorderStroke(1.dp, AccentCyan.copy(alpha = 0.6f))
            ) {
                AituVectorIcon(kind = AituIconKind.PLUS, tint = AccentCyan, size = 16.dp)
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
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    Card(
        modifier = modifier.then(
            if (isPixelNature) {
                Modifier.pixelPanelFrame(
                    accentColor = AccentCyan,
                    cornerRadiusDp = 12.dp,
                    subtle = true
                )
            } else {
                Modifier.border(1.dp, CardBorder, RoundedCornerShape(12.dp))
            }
        ),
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
            Text(
                text = time,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = AccentCyan
            )
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(28.dp)
            ) {
                AituVectorIcon(
                    kind = AituIconKind.CLOSE,
                    tint = AccentRose.copy(alpha = 0.85f),
                    size = 16.dp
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
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AppToggleRow(
            appName = "Zalo",
            isChecked = zaloEnabled,
            rule = filterRules[UserPreferences.PACKAGE_ZALO],
            onCheckedChange = onToggleZalo,
            onLongClick = { onOpenFilterDialog(UserPreferences.PACKAGE_ZALO) }
        )

        AppToggleRow(
            appName = "Telegram",
            isChecked = telegramEnabled,
            rule = filterRules[UserPreferences.PACKAGE_TELEGRAM],
            onCheckedChange = onToggleTelegram,
            onLongClick = { onOpenFilterDialog(UserPreferences.PACKAGE_TELEGRAM) }
        )

        AppToggleRow(
            appName = "Facebook Messenger",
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
    isChecked: Boolean,
    rule: AppFilterRule? = null,
    onCheckedChange: (Boolean) -> Unit,
    onLongClick: () -> Unit
) {
    val ruleMode = rule?.mode ?: ChatFilterMode.NORMAL_WITH_BLOCK
    val ruleCount = rule?.chatNames?.size ?: 0
    val statusText: String? = when {
        ruleCount > 0 && ruleMode == ChatFilterMode.NORMAL_WITH_BLOCK -> "Chặn $ruleCount"
        ruleCount > 0 && ruleMode == ChatFilterMode.STRICT_WHITELIST -> "Chỉ định $ruleCount"
        ruleMode == ChatFilterMode.STRICT_WHITELIST -> "Chỉ định (trống)"
        else -> null
    }

    val statusColor = if (ruleCount > 0) {
        if (ruleMode == ChatFilterMode.STRICT_WHITELIST) AccentEmerald else AccentAmber
    } else {
        TextMutedDark
    }

    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .aituThemedPanel(
                isPixelNature = isPixelNature,
                fillColor = SurfaceDark.copy(alpha = 0.5f),
                borderColor = GlassBorderSubtle,
                accentColor = PrimaryIndigo,
                cornerRadiusDp = 12.dp,
                subtle = true
            )
            .combinedClickable(
                onClick = { onCheckedChange(!isChecked) },
                onLongClick = onLongClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = appName,
                color = TextPrimaryDark,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.5.sp
            )
            if (statusText != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = statusText,
                    color = statusColor,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 11.5.sp
                )
            }
        }
        Switch(
            checked = isChecked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = LocalAituColors.current.onPrimary,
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
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isPixelNature) {
                    Modifier.pixelPanelFrame(accentColor = PrimaryIndigo, cornerRadiusDp = 16.dp)
                } else {
                    Modifier.border(1.dp, PrimaryIndigo.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                }
            ),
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
                    val sysPalette = LocalAituColors.current
                    val isPixelSys = !sysPalette.isCustomWallpaper && sysPalette.preset == AppThemePreset.PIXEL_NATURE
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .background(PrimaryIndigo.copy(alpha = 0.2f), if (isPixelSys) RoundedCornerShape(4.dp) else CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        AituVectorIcon(
                            kind = AituIconKind.INFO,
                            tint = AccentCyan,
                            size = 16.dp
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
                    AituVectorIcon(
                        kind = AituIconKind.CLOSE,
                        tint = TextMutedDark,
                        size = 15.dp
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
                    icon = AituIconKind.NOTIFICATIONS,
                    iconTint = AccentCyan,
                    title = "Quyền đọc thông báo",
                    desc = "Cho phép thu thập tin Zalo, Telegram, Messenger",
                    buttonText = "Cấp quyền",
                    onGrantClick = {
                        OemSurvivalHelper.openNotificationAccessSettings(context)
                    }
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Android13RestrictedSettingsHint(
                        onOpenAppInfo = {
                            try {
                                context.startActivity(OemSurvivalHelper.getAppDetailsSettingsIntent(context))
                            } catch (_: Exception) {
                                Toast.makeText(context, "Không thể mở Thông tin ứng dụng", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }

            if (!isBatteryOptIgnored) {
                PermissionActionRow(
                    icon = AituIconKind.BATTERY,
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
                    icon = AituIconKind.SECURITY,
                    iconTint = PrimaryIndigo,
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
                    icon = AituIconKind.ALARM_CLOCK,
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
    icon: AituIconKind,
    iconTint: Color,
    title: String,
    desc: String,
    buttonText: String,
    onGrantClick: () -> Unit
) {
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceVariantDark.copy(alpha = 0.4f), aituThemeShape(isPixelNature, 10.dp))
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
                    .background(iconTint.copy(alpha = 0.15f), aituThemeShape(isPixelNature, 8.dp)),
                contentAlignment = Alignment.Center
            ) {
                AituVectorIcon(
                    kind = icon,
                    tint = iconTint,
                    active = true,
                    size = 18.dp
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
            shape = aituThemeShape(isPixelNature, 8.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = PrimaryIndigo,
                contentColor = LocalAituColors.current.onPrimary
            )
        ) {
            Text(buttonText, fontSize = 11.sp, color = LocalAituColors.current.onPrimary, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun WallpaperSection(
    wallpaperPath: String?,
    wallpaperMode: WallpaperMode,
    selectedTheme: AppThemePreset,
    useCustomWallpaper: Boolean,
    wallpaperAvgColor: Int,
    onRequestImportWallpaper: () -> Unit,
    onSelectCustomWallpaper: () -> Unit,
    onSelectPresetTheme: (AppThemePreset) -> Unit,
    onClearWallpaper: () -> Unit,
    onRequestSwitchMode: (WallpaperMode) -> Unit
) {
    val palette = LocalAituColors.current
    val hasCustomPhoto = !wallpaperPath.isNullOrBlank()
    val swatchShape = RoundedCornerShape(4.dp)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(SurfaceVariantDark.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
                .padding(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val dashColor = palette.textMuted.copy(alpha = 0.72f)
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(swatchShape)
                            .drawBehind {
                                drawRoundRect(
                                    color = dashColor,
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                    style = Stroke(
                                        width = 1.2.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
                                    )
                                )
                            }
                            .clickable(onClick = onRequestImportWallpaper),
                        contentAlignment = Alignment.Center
                    ) {
                        AituVectorIcon(
                            kind = AituIconKind.PLUS,
                            size = 13.dp,
                            tint = palette.textSecondary
                        )
                    }

                    if (hasCustomPhoto) {
                        val avgColor = if (wallpaperAvgColor != 0) Color(wallpaperAvgColor) else Color(0xFF64748B)
                        val isPhotoSelected = useCustomWallpaper
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(swatchShape)
                                .then(
                                    if (isPhotoSelected) {
                                        Modifier
                                            .border(1.8.dp, palette.primary, swatchShape)
                                            .padding(2.dp)
                                    } else {
                                        Modifier.border(0.8.dp, palette.glassBorder, swatchShape)
                                    }
                                )
                                .background(avgColor, RoundedCornerShape(if (isPhotoSelected) 2.5.dp else 4.dp))
                                .clickable(onClick = onSelectCustomWallpaper)
                        )
                    }

                    AppThemePreset.entries.forEach { preset ->
                        val isSelected = !useCustomWallpaper && selectedTheme == preset
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(swatchShape)
                                .then(
                                    if (isSelected) {
                                        Modifier
                                            .border(1.8.dp, preset.selectionRingColor, swatchShape)
                                            .padding(2.dp)
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable { onSelectPresetTheme(preset) }
                        ) {
                            if (preset == AppThemePreset.PIXEL_NATURE) {
                                val innerShape = RoundedCornerShape(if (isSelected) 2.5.dp else 4.dp)
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(innerShape)
                                        .border(
                                            0.8.dp,
                                            Color(0xFF7DD3FC),
                                            innerShape
                                        )
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                            .background(Color(0xFF7CC4F8))
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                            .background(Color(0xFF56B870))
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(preset.swatchColor, RoundedCornerShape(if (isSelected) 2.5.dp else 4.dp))
                                        .border(
                                            0.8.dp,
                                            if (preset.isLight) Color(0xFFD4D4D8) else palette.glassBorderSubtle,
                                            RoundedCornerShape(if (isSelected) 2.5.dp else 4.dp)
                                        )
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = useCustomWallpaper && hasCustomPhoto,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HorizontalDivider(
                            color = palette.glassBorderSubtle,
                            thickness = 0.8.dp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "HIỂN THỊ ẢNH NỀN:",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = AccentCyan,
                                fontSize = 10.5.sp
                            )
                            Text(
                                text = "Gỡ ảnh",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AccentRose,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(onClick = onClearWallpaper)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WallpaperMode.entries.forEach { m ->
                                val isSelected = (wallpaperMode == m)
                                val modeIcon = when (m) {
                                    WallpaperMode.CLEAR -> AituIconKind.MODE_CLEAR
                                    WallpaperMode.BLURRED -> AituIconKind.MODE_BLUR
                                    WallpaperMode.DYNAMIC -> AituIconKind.MODE_DYNAMIC
                                }
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .border(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) AccentCyan else CardBorder,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        .background(
                                            color = if (isSelected) PrimaryIndigo.copy(alpha = 0.16f) else SurfaceVariantDark.copy(alpha = 0.45f),
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        .clickable { onRequestSwitchMode(m) }
                                        .padding(vertical = 8.dp, horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AituVectorIcon(
                                        kind = modeIcon,
                                        tint = if (isSelected) AccentCyan else TextSecondaryDark,
                                        size = 13.dp
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = m.title,
                                        color = if (isSelected) AccentCyan else TextPrimaryDark,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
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
            onGrant = { OemSurvivalHelper.openNotificationAccessSettings(context) }
        )

        if (!isNotificationAccessGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Android13RestrictedSettingsHint(
                onOpenAppInfo = {
                    try {
                        context.startActivity(OemSurvivalHelper.getAppDetailsSettingsIntent(context))
                    } catch (_: Exception) {
                        Toast.makeText(context, "Không thể mở Thông tin ứng dụng", Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }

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


        val oemPalette = LocalAituColors.current
        val isPixelOem = !oemPalette.isCustomWallpaper && oemPalette.preset == AppThemePreset.PIXEL_NATURE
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
            modifier = Modifier
                .fillMaxWidth()
                .aituButtonFrame(isPixelOem, GlassBorder, subtle = true),
            shape = aituThemeShape(isPixelOem, 10.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimaryDark),
            border = if (isPixelOem) null else BorderStroke(1.dp, GlassBorder)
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
    val permPalette = LocalAituColors.current
    val isPixelPerm = !permPalette.isCustomWallpaper && permPalette.preset == AppThemePreset.PIXEL_NATURE
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .aituThemedPanel(
                isPixelNature = isPixelPerm,
                fillColor = SurfaceVariantDark.copy(alpha = 0.35f),
                borderColor = CardBorder,
                accentColor = if (isGranted) AccentEmerald else AccentRose,
                cornerRadiusDp = 8.dp,
                subtle = true
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(if (isGranted) AccentEmerald else AccentRose, if (isPixelPerm) RoundedCornerShape(1.dp) else CircleShape)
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
                modifier = Modifier.aituButtonFrame(isPixelPerm, AccentCyan, subtle = true),
                shape = aituThemeShape(isPixelPerm, 6.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentCyan),
                border = if (isPixelPerm) null else BorderStroke(1.dp, AccentCyan.copy(alpha = 0.6f))
            ) {
                Text("C\u1EA5p quy\u1EC1n", fontSize = 10.sp, color = AccentCyan)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TimezoneSection(
    userTimezone: String,
    onSetUserTimezone: (String) -> Unit
) {
    var showCustomTzDialog by remember { mutableStateOf(false) }
    var customTzInput by remember { mutableStateOf("") }

    val commonTimezones = listOf(
        "Asia/Ho_Chi_Minh" to "Việt Nam (GMT+7)",
        "Asia/Bangkok" to "Thái Lan (GMT+7)",
        "Asia/Tokyo" to "Nhật Bản (GMT+9)",
        "Asia/Seoul" to "Hàn Quốc (GMT+9)",
        "UTC" to "UTC"
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Múi giờ",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = TextPrimaryDark
        )

        val tzPalette = LocalAituColors.current
        val isPixelTz = !tzPalette.isCustomWallpaper && tzPalette.preset == AppThemePreset.PIXEL_NATURE
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aituThemedPanel(
                    isPixelNature = isPixelTz,
                    fillColor = SurfaceVariantDark.copy(alpha = 0.6f),
                    borderColor = CardBorder,
                    accentColor = AccentEmerald,
                    cornerRadiusDp = 8.dp,
                    subtle = true
                )
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(userTimezone, fontWeight = FontWeight.Bold, color = AccentEmerald, fontSize = 13.sp)
                OutlinedButton(
                    onClick = {
                        customTzInput = userTimezone
                        showCustomTzDialog = true
                    },
                    shape = aituThemeShape(isPixelTz, 6.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier
                        .height(28.dp)
                        .aituButtonFrame(isPixelTz, AccentCyan, subtle = true),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentCyan),
                    border = if (isPixelTz) null else BorderStroke(1.dp, AccentCyan.copy(alpha = 0.6f))
                ) {
                    Text("T\u00F9y Ch\u1EC9nh", fontSize = 11.sp, color = AccentCyan)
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
                        .aituThemedPanel(
                            isPixelNature = isPixelTz,
                            fillColor = if (isSelected) PrimaryIndigo else SurfaceVariantDark.copy(alpha = 0.4f),
                            borderColor = if (isSelected) AccentCyan else CardBorder,
                            accentColor = AccentCyan,
                            cornerRadiusDp = 6.dp,
                            subtle = !isSelected
                        )
                        .clickable { onSetUserTimezone(tzId) }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        color = if (isSelected) LocalAituColors.current.onPrimary else TextPrimaryDark,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                    )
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
                        text = "Ví dụ: Asia/Ho_Chi_Minh, Asia/Tokyo, UTC",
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
                        contentColor = LocalAituColors.current.onPrimary
                    )
                ) {
                    Text("Áp Dụng", color = LocalAituColors.current.onPrimary, fontWeight = FontWeight.Bold)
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
internal fun BackupRestoreSection(
    isBackingUp: Boolean,
    onBackupClick: () -> Unit,
    onRestoreClick: () -> Unit
) {
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Sao Lưu & Phục Hồi",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = AccentCyan
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onBackupClick,
                modifier = Modifier
                    .weight(1f)
                    .aituButtonFrame(isPixelNature, PrimaryIndigo),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryIndigo,
                    contentColor = LocalAituColors.current.onPrimary
                ),
                shape = aituThemeShape(isPixelNature, 10.dp),
                enabled = !isBackingUp
            ) {
                if (isBackingUp) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = LocalAituColors.current.onPrimary
                    )
                } else {
                    Text(
                        "Sao lưu",
                        fontSize = 12.sp,
                        color = LocalAituColors.current.onPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            OutlinedButton(
                onClick = onRestoreClick,
                modifier = Modifier
                    .weight(1f)
                    .aituButtonFrame(isPixelNature, CardBorder, subtle = true),
                shape = aituThemeShape(isPixelNature, 10.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimaryDark),
                border = if (isPixelNature) null else BorderStroke(1.dp, CardBorder)
            ) {
                Text("Ph\u1EE5c h\u1ED3i", fontSize = 12.sp, color = TextPrimaryDark)
            }
        }
    }
}

@Composable
internal fun BackupAndDataSection(
    isEnUi: Boolean,
    isBackingUp: Boolean,
    onBackupClick: () -> Unit,
    onRestoreClick: () -> Unit,
    onOpenSummaryDeleteMode: () -> Unit = {},
    onResetComplete: (isFactoryReset: Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE

    var showResetDialog by remember { mutableStateOf(false) }
    var isFactoryReset by remember { mutableStateOf(false) }
    var includeNotes by remember { mutableStateOf(false) }
    var confirmChecked by remember { mutableStateOf(false) }
    var countdownSec by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var isResetting by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(showResetDialog, isFactoryReset) {
        if (showResetDialog && isFactoryReset) {
            countdownSec = 3
            while (countdownSec > 0) {
                kotlinx.coroutines.delay(1000L)
                countdownSec--
            }
        } else {
            countdownSec = 0
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BackupRestoreSection(
            isBackingUp = isBackingUp,
            onBackupClick = onBackupClick,
            onRestoreClick = onRestoreClick
        )

        HorizontalDivider(color = GlassBorderSubtle, thickness = 0.8.dp)

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = if (isEnUi) "Data Cleanup & Factory Reset" else "Dọn Dữ Liệu & Khôi Phục Gốc",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = AccentRose
            )
            Text(
                text = if (isEnUi) {
                    "Pick specific shift summaries to delete on the main tab, clear shift history while keeping settings, or reset everything."
                } else {
                    "Chọn xóa từng báo cáo phiên ở màn hình chính, xóa dữ liệu ca (giữ API Key/cấu hình), hoặc đưa toàn bộ ứng dụng về mặc định."
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondaryDark,
                fontSize = 11.5.sp
            )
            OutlinedButton(
                onClick = onOpenSummaryDeleteMode,
                modifier = Modifier
                    .fillMaxWidth()
                    .aituButtonFrame(isPixelNature, PrimaryIndigo, subtle = true),
                shape = aituThemeShape(isPixelNature, 10.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentCyan),
                border = if (isPixelNature) null else BorderStroke(1.dp, AccentCyan.copy(alpha = 0.55f))
            ) {
                AituVectorIcon(kind = AituIconKind.DELETE_SWEEP, tint = AccentCyan, size = 16.dp)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isEnUi) "Select Shift Summaries to Delete" else "Chọn xóa báo cáo phiên",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = AccentCyan
                )
            }
            OutlinedButton(
                onClick = {
                    isFactoryReset = false
                    includeNotes = false
                    confirmChecked = false
                    showResetDialog = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .aituButtonFrame(isPixelNature, AccentRose, subtle = true),
                shape = aituThemeShape(isPixelNature, 10.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentRose),
                border = if (isPixelNature) null else BorderStroke(1.dp, AccentRose.copy(alpha = 0.55f))
            ) {
                AituVectorIcon(kind = AituIconKind.DELETE_FOREVER, tint = AccentRose, size = 16.dp)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isEnUi) "Reset / Wipe App Data" else "Đặt lại / Xóa dữ liệu",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = AccentRose
                )
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { if (!isResetting) showResetDialog = false },
            title = {
                Text(
                    text = if (isEnUi) "Choose Reset Level" else "Chọn Mức Đặt Lại Dữ Liệu",
                    fontWeight = FontWeight.Bold,
                    color = TextPrimaryDark
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aituThemedPanel(
                                    isPixelNature = isPixelNature,
                                    fillColor = if (!isFactoryReset) PrimaryIndigo.copy(alpha = 0.2f) else SurfaceVariantDark.copy(alpha = 0.4f),
                                    borderColor = if (!isFactoryReset) AccentCyan else CardBorder,
                                    accentColor = AccentCyan,
                                    cornerRadiusDp = 8.dp,
                                    subtle = isFactoryReset
                                )
                                .clickable(enabled = !isResetting) {
                                    isFactoryReset = false
                                    confirmChecked = false
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isEnUi) "Data Only" else "Giữ cấu hình",
                                fontSize = 11.5.sp,
                                fontWeight = if (!isFactoryReset) FontWeight.Bold else FontWeight.Medium,
                                color = if (!isFactoryReset) AccentCyan else TextSecondaryDark,
                                textAlign = TextAlign.Center
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aituThemedPanel(
                                    isPixelNature = isPixelNature,
                                    fillColor = if (isFactoryReset) AccentRose.copy(alpha = 0.2f) else SurfaceVariantDark.copy(alpha = 0.4f),
                                    borderColor = if (isFactoryReset) AccentRose else CardBorder,
                                    accentColor = AccentRose,
                                    cornerRadiusDp = 8.dp,
                                    subtle = !isFactoryReset
                                )
                                .clickable(enabled = !isResetting) {
                                    isFactoryReset = true
                                    confirmChecked = false
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isEnUi) "Factory Reset" else "Xóa sạch 100%",
                                fontSize = 11.5.sp,
                                fontWeight = if (isFactoryReset) FontWeight.Bold else FontWeight.Medium,
                                color = if (isFactoryReset) AccentRose else TextSecondaryDark,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Text(
                        text = if (isFactoryReset) {
                            if (isEnUi) {
                                "Erases ALL reports, notes, alarms, API keys, access codes, schedules, custom themes/wallpapers, and auto-backup snapshots."
                            } else {
                                "Xóa vĩnh viễn TẤT CẢ báo cáo, ghi chú, báo thức, API Key, mã truy cập, lịch trình, phiên, hình nền và snapshot tự động."
                            }
                        } else {
                            if (isEnUi) {
                                "Clears shift summaries, raw messages, daily memory, alarms, queued prompts, and debug logs. API keys, schedule & theme remain intact."
                            } else {
                                "Xóa sạch báo cáo ca, tin nhắn đã ghi, trí nhớ ngày, báo thức, hàng đợi đợi ca và log debug. Vẫn giữ nguyên API Key, lịch ca & giao diện."
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isFactoryReset) AccentRose else TextSecondaryDark
                    )

                    if (!isFactoryReset) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isResetting) { includeNotes = !includeNotes }
                                .padding(vertical = 2.dp)
                        ) {
                            androidx.compose.material3.Checkbox(
                                checked = includeNotes,
                                onCheckedChange = { if (!isResetting) includeNotes = it },
                                colors = androidx.compose.material3.CheckboxDefaults.colors(
                                    checkedColor = AccentAmber,
                                    uncheckedColor = TextMutedDark
                                )
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isEnUi) "Also wipe Notes vault" else "Xóa luôn Kho Ghi Chú",
                                color = TextPrimaryDark,
                                fontSize = 12.sp
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isResetting) { confirmChecked = !confirmChecked }
                            .padding(vertical = 2.dp)
                    ) {
                        androidx.compose.material3.Checkbox(
                            checked = confirmChecked,
                            onCheckedChange = { if (!isResetting) confirmChecked = it },
                            colors = androidx.compose.material3.CheckboxDefaults.colors(
                                checkedColor = AccentRose,
                                uncheckedColor = TextMutedDark
                            )
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isEnUi) "I confirm this permanent action" else "Tôi chắc chắn muốn xóa vĩnh viễn",
                            color = TextPrimaryDark,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            },
            confirmButton = {
                val canExecute = confirmChecked && !isResetting && (!isFactoryReset || countdownSec == 0)
                Button(
                    enabled = canExecute,
                    onClick = {
                        isResetting = true
                        scope.launch {
                            try {
                                if (isFactoryReset) {
                                    com.csorca.orcaaitu.data.backup.BackupManager.factoryResetAllData(context)
                                } else {
                                    com.csorca.orcaaitu.data.backup.BackupManager.resetOperationalData(
                                        context = context,
                                        includeNotes = includeNotes
                                    )
                                }
                                showResetDialog = false
                                Toast.makeText(
                                    context,
                                    if (isFactoryReset) {
                                        if (isEnUi) "Factory reset complete!" else "Đã khôi phục toàn bộ cài đặt gốc!"
                                    } else {
                                        if (isEnUi) "Operational data cleared!" else "Đã xóa sạch dữ liệu hoạt động!"
                                    },
                                    Toast.LENGTH_LONG
                                ).show()
                                onResetComplete(isFactoryReset)
                            } catch (e: Exception) {
                                Toast.makeText(context, "Lỗi xóa dữ liệu: ${e.message}", Toast.LENGTH_LONG).show()
                            } finally {
                                isResetting = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentRose,
                        disabledContainerColor = SurfaceVariantDark
                    ),
                    shape = aituThemeShape(isPixelNature, 8.dp)
                ) {
                    if (isResetting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        val btnLabel = if (isFactoryReset && countdownSec > 0) {
                            if (isEnUi) "Wait (${countdownSec}s)..." else "Chờ (${countdownSec}s)..."
                        } else if (isFactoryReset) {
                            if (isEnUi) "Reset Everything" else "Khôi phục gốc"
                        } else {
                            if (isEnUi) "Clear Data" else "Xóa dữ liệu"
                        }
                        Text(btnLabel, color = if (canExecute) Color.White else TextMutedDark, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(enabled = !isResetting, onClick = { showResetDialog = false }) {
                    Text(if (isEnUi) "Cancel" else "Hủy", color = TextSecondaryDark)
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
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val context = LocalContext.current
        val prefs = remember { UserPreferences.getInstance(context) }
        var isShakeEnabled by remember { mutableStateOf(prefs.isShakeToWakeEnabled()) }
        var isScreenAgentEnabled by remember { mutableStateOf(prefs.isScreenAgentEnabled()) }
        var isScreenAgentTtsEnabled by remember { mutableStateOf(prefs.isScreenAgentTtsEnabled()) }
        var wakeWordDraft by remember { mutableStateOf(prefs.getScreenAgentWakeWord()) }
        var isAccessibilityOn by remember {
            mutableStateOf(com.csorca.orcaaitu.service.AituScreenAccessibilityService.isConnected(context))
        }
        var isMicGranted by remember {
            mutableStateOf(
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            )
        }
        val isSttAvailable = remember { SpeechRecognizer.isRecognitionAvailable(context) }

        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    isAccessibilityOn = com.csorca.orcaaitu.service.AituScreenAccessibilityService.isConnected(context)
                    isMicGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        val micPermissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { granted ->
            isMicGranted = granted
            if (!granted) {
                Toast.makeText(context, "Cần quyền Micro để lắc nghe \"$wakeWordDraft\".", Toast.LENGTH_SHORT).show()
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .aituThemedPanel(
                    isPixelNature = isPixelNature,
                    fillColor = SurfaceVariantDark.copy(alpha = 0.4f),
                    borderColor = CardBorder,
                    accentColor = PrimaryIndigo,
                    cornerRadiusDp = 10.dp,
                    subtle = true
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Lắc mở bong bóng (Shake to Wake)",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = TextPrimaryDark,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = isShakeEnabled,
                onCheckedChange = {
                    isShakeEnabled = it
                    prefs.setShakeToWakeEnabled(it)
                    FloatingBubbleService.refreshShakeState()
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = LocalAituColors.current.onPrimary,
                    checkedTrackColor = PrimaryIndigo,
                    uncheckedTrackColor = SurfaceDark,
                    uncheckedBorderColor = CardBorder
                )
            )
        }

        if (!isOverlayGranted) {
            Button(
                onClick = onRequestOverlayPermission,
                modifier = Modifier
                    .fillMaxWidth()
                    .aituButtonFrame(isPixelNature, AccentRose),
                shape = aituThemeShape(isPixelNature, 10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentRose)
            ) {
                Text("Cấp quyền cửa sổ nổi", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
            }
        } else {
            OutlinedButton(
                onClick = onRestartBubble,
                modifier = Modifier
                    .fillMaxWidth()
                    .aituButtonFrame(isPixelNature, AccentCyan, subtle = true),
                shape = aituThemeShape(isPixelNature, 10.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentCyan),
                border = if (isPixelNature) null else BorderStroke(1.dp, AccentCyan.copy(alpha = 0.6f))
            ) {
                Text("Mở bong bóng nổi", fontSize = 12.5.sp, color = AccentCyan, fontWeight = FontWeight.SemiBold)
            }
        }

        // Trợ lý màn hình ("Orca" / Skydive Mode)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .aituThemedPanel(
                    isPixelNature = isPixelNature,
                    fillColor = SurfaceVariantDark.copy(alpha = 0.4f),
                    borderColor = CardBorder,
                    accentColor = AccentCyan,
                    cornerRadiusDp = 10.dp,
                    subtle = true
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Trợ lý màn hình (\"Orca\" · Skydive)",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = TextPrimaryDark
            )
            Text(
                text = "Lắc 1 lần để mở mic nghe tên \"Orca\". Có thể nói liền lệnh (vd: \"Orca mở Zalo\"). Chỉ hỏi xác nhận khi đụng mật khẩu, ngân hàng hoặc ví điện tử.",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondaryDark
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Lắc 1 lần nghe \"Orca\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimaryDark,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = isScreenAgentEnabled,
                    onCheckedChange = {
                        isScreenAgentEnabled = it
                        prefs.setScreenAgentEnabled(it)
                        FloatingBubbleService.refreshShakeState()
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = LocalAituColors.current.onPrimary,
                        checkedTrackColor = AccentCyan,
                        uncheckedTrackColor = SurfaceDark,
                        uncheckedBorderColor = CardBorder
                    )
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Đọc phản hồi bằng giọng nói (TTS)",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimaryDark,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = isScreenAgentTtsEnabled,
                    onCheckedChange = {
                        isScreenAgentTtsEnabled = it
                        prefs.setScreenAgentTtsEnabled(it)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = LocalAituColors.current.onPrimary,
                        checkedTrackColor = AccentCyan,
                        uncheckedTrackColor = SurfaceDark,
                        uncheckedBorderColor = CardBorder
                    )
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isAccessibilityOn) "Quyền Trợ năng: Đã bật" else "Quyền Trợ năng: Chưa bật",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isAccessibilityOn) AccentEmerald else AccentRose
                )
                OutlinedButton(
                    onClick = {
                        try {
                            context.startActivity(
                                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        } catch (_: Exception) {
                            Toast.makeText(context, "Không mở được Cài đặt Trợ năng.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = aituThemeShape(isPixelNature, 8.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    border = if (isPixelNature) null else BorderStroke(1.dp, (if (isAccessibilityOn) AccentEmerald else AccentRose).copy(alpha = 0.6f))
                ) {
                    Text(
                        text = if (isAccessibilityOn) "Mở cài đặt" else "Bật Trợ năng",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isAccessibilityOn) AccentEmerald else AccentRose
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isMicGranted) "Quyền Micro: Đã cấp" else "Quyền Micro: Chưa cấp",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isMicGranted) AccentEmerald else AccentRose
                )
                if (!isMicGranted) {
                    OutlinedButton(
                        onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        shape = aituThemeShape(isPixelNature, 8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        border = if (isPixelNature) null else BorderStroke(1.dp, AccentRose.copy(alpha = 0.6f))
                    ) {
                        Text("Cấp Micro", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = AccentRose)
                    }
                }
            }
            if (!isSttAvailable) {
                Text(
                    text = "Thiết bị chưa có dịch vụ nhận diện giọng nói (Google Speech).",
                    style = MaterialTheme.typography.labelSmall,
                    color = AccentRose
                )
            }
            OutlinedTextField(
                value = wakeWordDraft,
                onValueChange = { raw ->
                    wakeWordDraft = raw
                    val clean = raw.trim()
                    if (clean.isNotEmpty()) {
                        prefs.setScreenAgentWakeWord(clean)
                    }
                },
                label = { Text("Tên gọi kích hoạt", fontSize = 11.sp) },
                placeholder = { Text("Orca", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = aituThemeShape(isPixelNature, 8.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentCyan,
                    unfocusedBorderColor = CardBorder,
                    focusedTextColor = TextPrimaryDark,
                    unfocusedTextColor = TextPrimaryDark
                )
            )
            if (!isAccessibilityOn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Android13RestrictedSettingsHint(
                    onOpenAppInfo = {
                        try {
                            context.startActivity(OemSurvivalHelper.getAppDetailsSettingsIntent(context))
                        } catch (_: Exception) {
                            Toast.makeText(context, "Không thể mở Thông tin ứng dụng", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
        }
    }
}

@Composable
internal fun AppInfoSection() {
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isPixelNature) {
                    Modifier.pixelPanelFrame(accentColor = palette.primary, cornerRadiusDp = 16.dp)
                } else {
                    Modifier.border(1.dp, GlassBorder, RoundedCornerShape(16.dp))
                }
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = GlassSurfaceDark)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header: App Logo, Name, Version & Copyright
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(
                            color = Color(0xFF181A20),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .border(1.dp, LocalAituColors.current.glassBorder, RoundedCornerShape(12.dp)),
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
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
                                    text = "v${BuildConfig.VERSION_NAME}",
                                    color = AccentEmerald,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Text(
                            text = "© 2026 AItu • CS Orca",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMutedDark,
                            fontSize = 10.sp
                        )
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
                    label = "Bản dựng",
                    value = "#${BuildConfig.VERSION_CODE} (${BuildConfig.BUILD_TYPE})"
                )
                AppInfoRow(
                    label = "Nhà phát triển",
                    value = "CS Orca"
                )
                AppInfoRow(
                    label = "Động cơ AI",
                    value = "Universal Multi-LLM (Gemini, Groq, OpenRouter)"
                )
                AppInfoRow(
                    label = "Kiến trúc",
                    value = "Local-First • Room & WorkManager"
                )
                AppInfoRow(
                    label = "Riêng tư",
                    value = "PII Masking • 100% Cục bộ"
                )
            }

            HorizontalDivider(color = GlassBorderSubtle, thickness = 0.8.dp)

            val infoContext = LocalContext.current
            val infoScope = rememberCoroutineScope()
            var isCheckingUpdate by remember { mutableStateOf(false) }
            var checkedVersionInfo by remember { mutableStateOf<AppVersionInfo?>(null) }
            var updateCheckError by remember { mutableStateOf<String?>(null) }
            var hasCheckedUpdate by remember { mutableStateOf(false) }

            OutlinedButton(
                onClick = {
                    if (!isCheckingUpdate) {
                        isCheckingUpdate = true
                        updateCheckError = null
                        infoScope.launch {
                            val res = ManagedProxyClient().fetchLatestVersion()
                            isCheckingUpdate = false
                            hasCheckedUpdate = true
                            res.onSuccess { info ->
                                checkedVersionInfo = info
                            }.onFailure { err ->
                                checkedVersionInfo = null
                                updateCheckError = err.message ?: "Không thể kiểm tra cập nhật"
                            }
                        }
                    }
                },
                enabled = !isCheckingUpdate,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimaryDark),
                border = BorderStroke(1.dp, GlassBorder)
            ) {
                if (isCheckingUpdate) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        color = AccentCyan,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Đang kiểm tra bản mới...", fontSize = 12.sp, color = TextSecondaryDark)
                } else {
                    Text(
                        text = "Kiểm tra cập nhật",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimaryDark
                    )
                }
            }

            if (hasCheckedUpdate) {
                val info = checkedVersionInfo
                if (updateCheckError != null) {
                    Text(
                        text = "⚠️ Không thể kiểm tra cập nhật: $updateCheckError",
                        fontSize = 11.5.sp,
                        color = AccentAmber
                    )
                } else if (info != null && info.latestVersionCode > BuildConfig.VERSION_CODE) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (isPixelNature) {
                                    Modifier.pixelPanelFrame(
                                        accentColor = AccentCyan,
                                        cornerRadiusDp = 10.dp,
                                        subtle = true
                                    )
                                } else {
                                    Modifier.border(1.dp, AccentCyan.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                }
                            ),
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = AccentCyan.copy(alpha = 0.08f))
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "⬆ Có bản mới v${info.latestVersionName} (#${info.latestVersionCode})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = AccentCyan
                            )
                            if (info.releaseNotes.isNotBlank()) {
                                Text(
                                    text = info.releaseNotes,
                                    fontSize = 11.5.sp,
                                    color = TextSecondaryDark
                                )
                            }
                            if (info.downloadUrl.isNotBlank()) {
                                Button(
                                    onClick = {
                                        try {
                                            val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(info.downloadUrl))
                                            infoContext.startActivity(viewIntent)
                                        } catch (_: Exception) {
                                            Toast.makeText(infoContext, "Không thể mở liên kết tải bản mới!", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = PrimaryIndigo,
                                        contentColor = LocalAituColors.current.onPrimary
                                    )
                                ) {
                                    Text("Tải bản mới", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = LocalAituColors.current.onPrimary)
                                }
                            }
                        }
                    }
                } else if (info != null) {
                    Text(
                        text = "✓ Đang dùng bản mới nhất (v${BuildConfig.VERSION_NAME})",
                        fontSize = 11.5.sp,
                        color = AccentEmerald
                    )
                }
            }

            var showApiDebugDialog by remember { mutableStateOf(false) }

            OutlinedButton(
                onClick = { showApiDebugDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .aituButtonFrame(isPixelNature, AccentCyan, subtle = true),
                shape = aituThemeShape(isPixelNature, 10.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentCyan),
                border = if (isPixelNature) null else androidx.compose.foundation.BorderStroke(1.dp, PrimaryIndigoLight.copy(alpha = 0.6f))
            ) {
                Text(
                    text = "Bảng Debug",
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
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondaryDark,
            fontSize = 11.5.sp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimaryDark,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.5.sp,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun Android13RestrictedSettingsHint(
    onOpenAppInfo: () -> Unit
) {
    val hintPalette = LocalAituColors.current
    val isPixelHint = !hintPalette.isCustomWallpaper && hintPalette.preset == AppThemePreset.PIXEL_NATURE
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .aituThemedPanel(
                isPixelNature = isPixelHint,
                fillColor = AccentAmber.copy(alpha = 0.08f),
                borderColor = AccentAmber.copy(alpha = 0.35f),
                accentColor = AccentAmber,
                cornerRadiusDp = 10.dp,
                subtle = true
            )
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "Android 13+: Nếu công tắc bị làm mờ (Cài đặt bị hạn chế), mở Thông tin ứng dụng → bấm ⋮ góc trên phải → chọn 'Cho phép cài đặt bị hạn chế' rồi quay lại bật.",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondaryDark,
            fontSize = 11.sp,
            lineHeight = 16.sp
        )
        OutlinedButton(
            onClick = onOpenAppInfo,
            modifier = Modifier.aituButtonFrame(isPixelHint, AccentAmber, subtle = true),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
            shape = aituThemeShape(isPixelHint, 8.dp),
            border = if (isPixelHint) null else BorderStroke(1.dp, AccentAmber.copy(alpha = 0.55f))
        ) {
            Text(
                text = "Mở Thông tin ứng dụng",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = AccentAmber
            )
        }
    }
}

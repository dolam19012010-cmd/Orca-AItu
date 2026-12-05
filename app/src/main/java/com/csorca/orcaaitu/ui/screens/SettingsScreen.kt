package com.csorca.orcaaitu.ui.screens

import android.app.AlarmManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Psychology
import com.csorca.orcaaitu.ui.locale.AppLanguage
import com.csorca.orcaaitu.ui.locale.LocalAppStrings
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.BorderStroke
import com.csorca.orcaaitu.data.preferences.AppFilterRule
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.csorca.orcaaitu.data.local.SmartAlarmStatus
import com.csorca.orcaaitu.data.local.getBestSummaryForSession
import com.csorca.orcaaitu.data.preferences.SummarySessionConfig
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.data.remote.AiKeySourceMode
import com.csorca.orcaaitu.data.remote.ApiKeyConfig
import com.csorca.orcaaitu.data.remote.KeyTestReport
import com.csorca.orcaaitu.data.remote.ManagedProxyClient
import com.csorca.orcaaitu.data.remote.ProxyExecutionConfig
import com.csorca.orcaaitu.data.remote.UniversalAiClient
import com.csorca.orcaaitu.domain.prompt.PromptPersona
import com.csorca.orcaaitu.service.FloatingBubbleService
import com.csorca.orcaaitu.service.OemSurvivalHelper
import com.csorca.orcaaitu.ui.components.AituIconKind
import com.csorca.orcaaitu.ui.components.AituVectorIcon
import com.csorca.orcaaitu.ui.components.MultiSessionManagementSection
import com.csorca.orcaaitu.ui.components.OnboardingGuideDialog
import com.csorca.orcaaitu.ui.components.aituButtonFrame
import com.csorca.orcaaitu.ui.components.aituThemeShape
import com.csorca.orcaaitu.ui.components.aituThemedPanel
import com.csorca.orcaaitu.ui.components.pixelPanelFrame
import com.csorca.orcaaitu.ui.theme.AccentCyan
import com.csorca.orcaaitu.ui.theme.AccentEmerald
import com.csorca.orcaaitu.ui.theme.AccentRose
import com.csorca.orcaaitu.ui.theme.AppThemePreset
import com.csorca.orcaaitu.ui.theme.CardBorder
import com.csorca.orcaaitu.ui.theme.GlassBorder
import com.csorca.orcaaitu.ui.theme.GlassBorderSubtle
import com.csorca.orcaaitu.ui.theme.GlassSurfaceDark
import com.csorca.orcaaitu.ui.theme.GlassSurfaceInner
import com.csorca.orcaaitu.ui.theme.LocalAituColors
import com.csorca.orcaaitu.ui.theme.PrimaryIndigo
import com.csorca.orcaaitu.ui.theme.SurfaceDark
import com.csorca.orcaaitu.ui.theme.SurfaceVariantDark
import com.csorca.orcaaitu.ui.theme.TextMutedDark
import com.csorca.orcaaitu.ui.theme.TextPrimaryDark
import com.csorca.orcaaitu.ui.theme.TextSecondaryDark
import com.csorca.orcaaitu.ui.wallpaper.WallpaperColorExtractor
import com.csorca.orcaaitu.ui.wallpaper.WallpaperMode
import com.csorca.orcaaitu.worker.WorkScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HOUR_FORMAT_REGEX = Regex("^([01]?[0-9]|2[0-3]):[0-5][0-9]$")
private val BACKUP_TIMESTAMP_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.getDefault())

@Composable
private fun SettingsCategoryCard(
    isExpanded: Boolean,
    onToggle: () -> Unit,
    icon: ImageVector,
    pixelIcon: AituIconKind? = null,
    iconBgColor: Color,
    iconTint: Color = Color.White,
    title: String,
    content: @Composable () -> Unit
) {
    val rotationState by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "arrowRotation"
    )

    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isPixelNature) {
                    Modifier.pixelPanelFrame(
                        accentColor = iconBgColor,
                        cornerRadiusDp = 16.dp,
                        subtle = !isExpanded
                    )
                } else {
                    Modifier.border(
                        1.dp,
                        if (isExpanded) iconBgColor.copy(alpha = 0.5f) else GlassBorder,
                        RoundedCornerShape(16.dp)
                    )
                }
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = GlassSurfaceDark)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isPixelNature && pixelIcon != null) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .background(iconBgColor, RoundedCornerShape(4.dp))
                                .pixelPanelFrame(
                                    accentColor = iconBgColor,
                                    cornerRadiusDp = 4.dp,
                                    subtle = false
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            AituVectorIcon(
                                kind = pixelIcon,
                                tint = iconTint,
                                active = true,
                                secondaryFill = Color.White.copy(alpha = 0.24f),
                                size = 18.dp
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .background(iconBgColor, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TextPrimaryDark,
                        fontSize = 14.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = onToggle, modifier = Modifier.size(32.dp)) {
                    AituVectorIcon(
                        kind = AituIconKind.EXPAND_MORE,
                        tint = if (isExpanded) iconBgColor else TextMutedDark,
                        size = 18.dp,
                        modifier = Modifier.rotate(rotationState)
                    )
                }
            }

            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn(tween(250)) + expandVertically(tween(250)),
                exit = fadeOut(tween(200)) + shrinkVertically(tween(200))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(color = GlassBorderSubtle, thickness = 0.8.dp)
                    content()
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SettingsContextToggleRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val haptic = LocalHapticFeedback.current
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .aituThemedPanel(
                isPixelNature = isPixelNature,
                fillColor = SurfaceVariantDark.copy(alpha = 0.4f),
                borderColor = CardBorder,
                accentColor = palette.primary,
                cornerRadiusDp = 10.dp,
                subtle = true
            )
            .combinedClickable(
                onClick = { onCheckedChange(!checked) },
                onLongClick = onLongClick?.let { callback ->
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        callback()
                    }
                }
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = TextPrimaryDark
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondaryDark,
                    fontSize = 11.sp
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = LocalAituColors.current.onPrimary,
                checkedTrackColor = PrimaryIndigo
            )
        )
    }
}

@Composable
fun SettingsScreen(
    initialExpandedCategory: Int? = null,
    onInitialCategoryConsumed: () -> Unit = {},
    onOpenSummaryDeleteMode: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val preferences = remember { UserPreferences.getInstance(context) }
    val strings = LocalAppStrings.current
    val isEnUi = strings.language == AppLanguage.ENGLISH

    val keyPool by preferences.keyPoolFlow.collectAsState()
    val aiSourceMode by preferences.aiSourceModeFlow.collectAsState()
    val proxyAccessCode by preferences.proxyAccessCodeFlow.collectAsState()
    val proxyQuota by preferences.proxyQuotaFlow.collectAsState()
    val zaloEnabled by preferences.zaloEnabledFlow.collectAsState()
    val telegramEnabled by preferences.telegramEnabledFlow.collectAsState()
    val messengerEnabled by preferences.messengerEnabledFlow.collectAsState()
    val customFixedContext by preferences.customFixedContextFlow.collectAsState()
    val scheduledHours by preferences.scheduledHoursFlow.collectAsState()
    val currentPersona by preferences.promptPersonaFlow.collectAsState()

    val userTimezone by preferences.userTimezoneFlow.collectAsState()
    val isRecentSummaryContextEnabled by preferences.recentSummaryContextEnabledFlow.collectAsState()
    val isLongTermTasksContextEnabled by preferences.longTermTasksContextEnabledFlow.collectAsState()
    val isContextualMemoryEnabled by preferences.contextualMemoryEnabledFlow.collectAsState()
    val summaryStatusBarNotifEnabled by preferences.summaryStatusBarNotifFlow.collectAsState()
    val contextualMemories by remember {
        com.csorca.orcaaitu.data.local.AppDatabase.getDatabase(context).dailyMemoryDao().getAllDailyMemoriesFlow()
    }.collectAsState(initial = emptyList())
    val longTermAlarms by remember {
        com.csorca.orcaaitu.data.local.AppDatabase.getDatabase(context).smartAlarmDao().getAllAlarmsFlow()
    }.collectAsState(initial = emptyList())
    val wallpaperPath by preferences.wallpaperPathFlow.collectAsState()
    val wallpaperMode by preferences.wallpaperModeFlow.collectAsState()
    val selectedTheme by preferences.selectedThemeFlow.collectAsState()
    val useCustomWallpaper by preferences.useCustomWallpaperFlow.collectAsState()
    val wallpaperAvgColor by preferences.wallpaperAvgColorFlow.collectAsState()
    val filterRules by preferences.filterRulesFlow.collectAsState()
    val sessions by preferences.sessionsFlow.collectAsState()
    val selectedSessionId by preferences.selectedSessionIdFlow.collectAsState()
    val currentSession = sessions.find { it.id == selectedSessionId } ?: sessions.firstOrNull() ?: SummarySessionConfig.createMainSession()

    var showCreateSessionDialog by remember { mutableStateOf(false) }
    var newSessionNameInput by remember { mutableStateOf("") }
    var newSessionEmojiInput by remember { mutableStateOf("\u26A1") }
    val allRecentSenders = remember(filterRules) {
        listOf(
            UserPreferences.PACKAGE_ZALO,
            UserPreferences.PACKAGE_TELEGRAM,
            UserPreferences.PACKAGE_MESSENGER
        ).flatMap { preferences.getRecentSenders(it) }.distinct()
    }
    var appForFilterDialog by remember { mutableStateOf<String?>(null) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    val inputStream = context.contentResolver.openInputStream(uri)
                        ?: throw IllegalStateException("Không đọc được ảnh đã chọn")
                    val destFile = java.io.File(context.filesDir, "custom_wallpaper_${System.currentTimeMillis()}.jpg")
                    inputStream.use { stream ->
                        destFile.outputStream().use { out ->
                            stream.copyTo(out)
                        }
                    }
                    // Clean up previous custom_wallpaper files so cache stays bounded
                    context.filesDir.listFiles { f ->
                        f.name.startsWith("custom_wallpaper") && f.name.endsWith(".jpg") && f.absolutePath != destFile.absolutePath
                    }?.forEach { oldFile ->
                        oldFile.delete()
                    }
                    val extractedAvg = WallpaperColorExtractor.extractAverageColorFromFile(destFile.absolutePath)
                    withContext(Dispatchers.Main) {
                        preferences.setWallpaperPath(destFile.absolutePath)
                        preferences.setWallpaperAvgColor(extractedAvg)
                        preferences.setWallpaperMode(WallpaperMode.CLEAR)
                        preferences.setUseCustomWallpaper(true)
                        Toast.makeText(context, "\u0110\u00E3 \u00E1p d\u1EE5ng \u1EA3nh n\u1EC1n! (M\u1EB7c \u0111\u1ECBnh: Trong su\u1ED1t)", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Throwable) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "L\u1ED7i l\u01B0u \u1EA3nh: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    var isCheckingKeys by remember { mutableStateOf(false) }
    var isCheckingProxyCode by remember { mutableStateOf(false) }
    var testReports by remember { mutableStateOf<List<KeyTestReport>?>(null) }
    var showTestDialog by remember { mutableStateOf(false) }
    var keyToEditModel by remember { mutableStateOf<ApiKeyConfig?>(null) }

    var showAddHourDialog by remember { mutableStateOf(false) }
    var newHourInput by remember { mutableStateOf("") }

    val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current
    var isBackingUp by remember { mutableStateOf(false) }
    var showRestoreDialog by remember { mutableStateOf(false) }
    var restoreJsonInput by remember { mutableStateOf("") }
    var isRestoring by remember { mutableStateOf(false) }
    var longTermMemoryDialogTab by remember { mutableStateOf<Int?>(null) }

    val backupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            isBackingUp = true
            scope.launch {
                val res = com.csorca.orcaaitu.data.backup.BackupManager.exportBackupToUri(context, uri)
                isBackingUp = false
                if (res.isSuccess) {
                    Toast.makeText(context, "Đã xuất file sao lưu JSON thành công!", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(context, "Lỗi xuất file: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                }
            }
        } else {
            isBackingUp = false
        }
    }

    val restoreImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val res = com.csorca.orcaaitu.data.backup.BackupManager.readBackupFromUri(context, uri)
                if (res.isSuccess) {
                    restoreJsonInput = res.getOrThrow()
                    Toast.makeText(context, "Đã nạp file sao lưu! Bấm 'Tiến Hành Phục Hồi' để áp dụng.", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Không thể đọc file: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // System Permissions tracking
    var isNotificationAccessGranted by remember { mutableStateOf(false) }
    var isBatteryOptIgnored by remember { mutableStateOf(false) }
    var isOverlayGranted by remember { mutableStateOf(false) }
    var isExactAlarmGranted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.canScheduleExactAlarms() ?: true
            } else {
                true
            }
        )
    }
    var isBannerDismissed by remember { mutableStateOf(preferences.isPermissionBannerDismissed()) }
    var showIntroDialog by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                try {
                    val prevExactAlarmGranted = isExactAlarmGranted
                    isNotificationAccessGranted = OemSurvivalHelper.isNotificationAccessGranted(context)
                    isBatteryOptIgnored = OemSurvivalHelper.isBatteryOptimizationIgnored(context)
                    isOverlayGranted = FloatingBubbleService.isOverlayPermissionGranted(context)
                    isExactAlarmGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        (context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.canScheduleExactAlarms() ?: true
                    } else {
                        true
                    }
                    if (!prevExactAlarmGranted && isExactAlarmGranted) {
                        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            WorkScheduler.scheduleDailySummaries(context, forceReplace = true)
                        }
                    }
                } catch (e: Throwable) {
                    android.util.Log.w("SettingsScreen", "Lỗi kiểm tra quyền: ${e.message}")
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val allPermissionsGranted = isNotificationAccessGranted && isBatteryOptIgnored && isOverlayGranted && isExactAlarmGranted
    var expandedSectionIndex by rememberSaveable { mutableStateOf<Int?>(initialExpandedCategory) }

    androidx.compose.runtime.LaunchedEffect(initialExpandedCategory) {
        if (initialExpandedCategory != null) {
            expandedSectionIndex = initialExpandedCategory
            onInitialCategoryConsumed()
        }
    }

    val appLanguage by preferences.appLanguageFlow.collectAsState()
    val aiLanguage by preferences.aiLanguageFlow.collectAsState()
    val currentSessionPersona = PromptPersona.fromId(currentSession.promptPersonaId) ?: PromptPersona.GENTLE_ASSISTANT
    val listState = rememberLazyListState()

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isEnUi) "Settings" else "Cấu Hình & AI",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimaryDark,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(
                        onClick = { showIntroDialog = true },
                        modifier = Modifier.size(34.dp)
                    ) {
                        AituVectorIcon(
                            kind = AituIconKind.HELP,
                            tint = AccentCyan,
                            size = 20.dp
                        )
                    }
                }

                // Banner: Cấu hình đề xuất (Cấp quyền hệ thống) - Tự ẩn mượt mà khi cấp đủ hoặc khi người dùng bấm ẩn
                AnimatedVisibility(
                    visible = !allPermissionsGranted && !isBannerDismissed,
            enter = fadeIn(tween(250)) + expandVertically(tween(250)),
            exit = fadeOut(tween(200)) + shrinkVertically(tween(200))
        ) {
            RecommendedPermissionsBanner(
                isNotificationAccessGranted = isNotificationAccessGranted,
                isBatteryOptIgnored = isBatteryOptIgnored,
                isOverlayGranted = isOverlayGranted,
                isExactAlarmGranted = isExactAlarmGranted,
                onDismiss = {
                    preferences.setPermissionBannerDismissed(true)
                    isBannerDismissed = true
                }
            )
                }
            }
        }

        // Top-level Session Switcher Bar (App-Cloning Độc Lập)
        item(key = "session_switcher") {
        val switcherPalette = LocalAituColors.current
        val isPixelNatureSwitcher = !switcherPalette.isCustomWallpaper && switcherPalette.preset == AppThemePreset.PIXEL_NATURE
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isPixelNatureSwitcher) {
                        Modifier.pixelPanelFrame(
                            accentColor = switcherPalette.primary,
                            cornerRadiusDp = 16.dp
                        )
                    } else {
                        Modifier
                    }
                ),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = GlassSurfaceDark),
            border = if (isPixelNatureSwitcher) null else BorderStroke(1.dp, GlassBorder)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isEnUi) "Sessions" else "Phiên cấu hình",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimaryDark,
                        fontSize = 14.5.sp
                    )

                    Text(
                        text = "${sessions.size} ${if (isEnUi) "active" else "phiên"}",
                        fontSize = 11.5.sp,
                        color = TextSecondaryDark
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    sessions.forEach { session ->
                        val isSelected = session.id == currentSession.id
                        Box(
                            modifier = Modifier
                                .aituThemedPanel(
                                    isPixelNature = isPixelNatureSwitcher,
                                    fillColor = if (isSelected) PrimaryIndigo else SurfaceVariantDark.copy(alpha = 0.6f),
                                    borderColor = if (isSelected) AccentCyan else CardBorder,
                                    accentColor = if (isSelected) AccentCyan else switcherPalette.primary,
                                    cornerRadiusDp = 10.dp,
                                    subtle = !isSelected
                                )
                                .clickable {
                                    preferences.setSelectedSessionId(session.id)
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = session.iconEmoji.ifBlank { "\u26A1" },
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = session.name,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) LocalAituColors.current.onPrimary else TextPrimaryDark,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                if (isSelected) {
                                    AituVectorIcon(
                                        kind = AituIconKind.CHECK,
                                        tint = LocalAituColors.current.onPrimary,
                                        size = 13.dp
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .aituThemedPanel(
                                isPixelNature = isPixelNatureSwitcher,
                                fillColor = SurfaceVariantDark.copy(alpha = 0.3f),
                                borderColor = AccentCyan.copy(alpha = 0.6f),
                                accentColor = AccentCyan,
                                cornerRadiusDp = 10.dp,
                                subtle = true
                            )
                            .clickable {
                                newSessionNameInput = "Phi\u00EAn ${sessions.size + 1}"
                                newSessionEmojiInput = "\u26A1"
                                showCreateSessionDialog = true
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AituVectorIcon(
                                kind = AituIconKind.PLUS,
                                tint = AccentCyan,
                                size = 14.dp
                            )
                            Text(
                                text = "T\u1EA1o Phi\u00EAn M\u1EDBi",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AccentCyan,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
        }

        // Category 11: Ngôn ngữ (& Múi giờ)
        item(key = "cat_11") {
        SettingsCategoryCard(
            isExpanded = expandedSectionIndex == 11,
            onToggle = { expandedSectionIndex = if (expandedSectionIndex == 11) null else 11 },
            icon = Icons.Default.Language,
            pixelIcon = AituIconKind.LANGUAGE,
            iconBgColor = Color(0xFF06B6D4),
            title = if (isEnUi) "Language" else "Ngôn ngữ"
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                LanguageConfigSection(
                    appLanguage = appLanguage,
                    aiLanguage = aiLanguage,
                    onAppLanguageChange = { preferences.setAppLanguage(it) },
                    onAiLanguageChange = { preferences.setAiLanguage(it) }
                )
                HorizontalDivider(color = GlassBorderSubtle)
                TimezoneSection(
                    userTimezone = userTimezone,
                    onSetUserTimezone = { tz: String ->
                        preferences.setUserTimezone(tz)
                        Toast.makeText(context, if (isEnUi) "Timezone updated: $tz" else "Đã cập nhật múi giờ: $tz", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
        }

        // Category 0: Bộ lọc tin nhắn
        item(key = "cat_0") {
        SettingsCategoryCard(
            isExpanded = expandedSectionIndex == 0,
            onToggle = { expandedSectionIndex = if (expandedSectionIndex == 0) null else 0 },
            icon = Icons.Default.Notifications,
            pixelIcon = AituIconKind.NOTIFICATIONS,
            iconBgColor = Color(0xFF3B82F6),
            title = if (isEnUi) "Message Filter" else "Bộ lọc tin nhắn"
        ) {
            AppMonitoredSection(
                zaloEnabled = currentSession.zaloEnabled,
                telegramEnabled = currentSession.telegramEnabled,
                messengerEnabled = currentSession.messengerEnabled,
                filterRules = filterRules,
                onToggleZalo = {
                    val updated = currentSession.copy(zaloEnabled = it)
                    preferences.saveSession(updated)
                    if (currentSession.isMain) preferences.setZaloEnabled(it)
                },
                onToggleTelegram = {
                    val updated = currentSession.copy(telegramEnabled = it)
                    preferences.saveSession(updated)
                    if (currentSession.isMain) preferences.setTelegramEnabled(it)
                },
                onToggleMessenger = {
                    val updated = currentSession.copy(messengerEnabled = it)
                    preferences.saveSession(updated)
                    if (currentSession.isMain) preferences.setMessengerEnabled(it)
                },
                onOpenFilterDialog = { pkg -> appForFilterDialog = pkg }
            )
        }
        }

        // Category 1: Khung giờ tóm tắt
        item(key = "cat_1") {
        SettingsCategoryCard(
            isExpanded = expandedSectionIndex == 1,
            onToggle = { expandedSectionIndex = if (expandedSectionIndex == 1) null else 1 },
            icon = Icons.Default.Schedule,
            pixelIcon = AituIconKind.ALARM_CLOCK,
            iconBgColor = Color(0xFF10B981),
            title = if (isEnUi) "Summary Schedule" else "Khung giờ tóm tắt"
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ScheduledHoursSection(
                    scheduledHours = currentSession.scheduledHours,
                    onAddHourClick = {
                        newHourInput = ""
                        showAddHourDialog = true
                    },
                    onRemoveHour = { hourStr ->
                        val updatedHours = currentSession.scheduledHours.filterNot { it == hourStr }
                        val updated = currentSession.copy(scheduledHours = updatedHours)
                        preferences.saveSession(updated)
                        if (currentSession.isMain) {
                            preferences.removeScheduledHour(hourStr)
                        }
                        WorkScheduler.cancelScheduledHour(context, hourStr)
                        WorkScheduler.scheduleDailySummaries(context)
                        Toast.makeText(context, "\u0110\u00E3 x\u00F3a m\u1ED1c gi\u1EDD $hourStr c\u1EE7a [${currentSession.name}]", Toast.LENGTH_SHORT).show()
                    }
                )

                HorizontalDivider(color = GlassBorderSubtle)

                val cat1Palette = LocalAituColors.current
                val isPixelCat1 = !cat1Palette.isCustomWallpaper && cat1Palette.preset == AppThemePreset.PIXEL_NATURE
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aituThemedPanel(
                            isPixelNature = isPixelCat1,
                            fillColor = SurfaceVariantDark.copy(alpha = 0.4f),
                            borderColor = CardBorder,
                            accentColor = cat1Palette.primary,
                            cornerRadiusDp = 10.dp,
                            subtle = true
                        )
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isEnUi) "Show report on status bar" else "Hiện thông báo kết quả trên thanh trạng thái",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimaryDark
                        )
                        Text(
                            text = if (isEnUi) "Also post heads-up summary alerts to Android notification shade" else "Gửi thêm thẻ tóm tắt lên thanh thông báo khi hoàn tất mỗi ca",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondaryDark,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = summaryStatusBarNotifEnabled,
                        onCheckedChange = { preferences.setSummaryStatusBarNotificationEnabled(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = LocalAituColors.current.onPrimary,
                            checkedTrackColor = PrimaryIndigo
                        )
                    )
                }
            }
        }
        }

        // Category 2: Universal AI Key & Mô hình AI
        item(key = "cat_2") {
        androidx.compose.runtime.LaunchedEffect(expandedSectionIndex, aiSourceMode) {
            if (expandedSectionIndex == 2 && aiSourceMode == AiKeySourceMode.MANAGED_CODE && proxyAccessCode.isNotBlank() && !isCheckingProxyCode) {
                isCheckingProxyCode = true
                try {
                    val cfg = ProxyExecutionConfig(
                        accessCode = proxyAccessCode,
                        clientId = preferences.getOrCreateProxyClientId(),
                        onQuotaUpdated = { preferences.updateProxyQuotaSnapshot(it) },
                        onGateRejected = { open, valid, msg ->
                            preferences.markProxyGateRejected(open, valid, msg)
                        }
                    )
                    ManagedProxyClient().fetchQuota(cfg)
                } finally {
                    isCheckingProxyCode = false
                }
            }
        }
        SettingsCategoryCard(
            isExpanded = expandedSectionIndex == 2,
            onToggle = { expandedSectionIndex = if (expandedSectionIndex == 2) null else 2 },
            icon = Icons.Default.Key,
            pixelIcon = AituIconKind.KEY,
            iconBgColor = Color(0xFFF59E0B),
            title = if (isEnUi) "API Key Config" else "Cấu hình API Key"
        ) {
            AiKeyConfigurationSection(
                aiSourceMode = aiSourceMode,
                isEnUi = isEnUi,
                onSelectMode = { mode ->
                    preferences.setAiSourceMode(mode)
                },
                savedAccessCode = proxyAccessCode,
                proxyQuota = proxyQuota,
                isCheckingCode = isCheckingProxyCode,
                onVerifyAndSaveCode = { rawCode ->
                    val trimmed = rawCode.trim()
                    if (trimmed.isBlank()) {
                        Toast.makeText(context, if (isEnUi) "Please enter an access code" else "Vui lòng nhập Mã truy cập", Toast.LENGTH_SHORT).show()
                        return@AiKeyConfigurationSection
                    }
                    isCheckingProxyCode = true
                    preferences.setProxyAccessCode(trimmed)
                    scope.launch {
                        try {
                            val cfg = ProxyExecutionConfig(
                                accessCode = trimmed,
                                clientId = preferences.getOrCreateProxyClientId(),
                                onQuotaUpdated = { preferences.updateProxyQuotaSnapshot(it) },
                                onGateRejected = { open, valid, msg ->
                                    preferences.markProxyGateRejected(open, valid, msg)
                                }
                            )
                            val res = ManagedProxyClient().fetchQuota(cfg)
                            if (res.isSuccess) {
                                val snap = res.getOrThrow()
                                val msg = when {
                                    !snap.serviceOpen -> snap.lockMessage.ifBlank { "Hệ thống Key sẵn đang tạm đóng." }
                                    !snap.accessCodeValid -> if (isEnUi) "Invalid or expired Access Code." else "Mã truy cập chưa đúng hoặc đã hết hạn."
                                    else -> if (isEnUi) "Activated! ${snap.remaining}/${snap.limit} turns left." else "Đã kích hoạt! Còn ${snap.remaining}/${snap.limit} lượt hôm nay."
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    (if (isEnUi) "Check failed: " else "Không thể kiểm tra mã: ") + (res.exceptionOrNull()?.message ?: "Lỗi mạng"),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        } finally {
                            isCheckingProxyCode = false
                        }
                    }
                },
                onClearCode = {
                    preferences.setProxyAccessCode("")
                    Toast.makeText(context, if (isEnUi) "Access code cleared" else "Đã xoá mã truy cập", Toast.LENGTH_SHORT).show()
                },
                keyPool = keyPool,
                isCheckingKeys = isCheckingKeys,
                onToggleKey = { id, enabled -> preferences.toggleApiKey(id, enabled) },
                onDeleteKey = { id -> preferences.removeApiKey(id) },
                onEditKeyModel = { config -> keyToEditModel = config },
                onAddKey = { rawKey, model ->
                    val added = preferences.addApiKey(rawKey, model)
                    if (added != null) {
                        Toast.makeText(context, "Đã thêm [${added.provider.displayName} - ${added.modelName}]!", Toast.LENGTH_SHORT).show()
                        true
                    } else {
                        Toast.makeText(context, "Key này đã có trong danh sách!", Toast.LENGTH_SHORT).show()
                        false
                    }
                },
                onTestAllKeys = {
                    if (keyPool.isEmpty()) {
                        Toast.makeText(context, "Vui lòng thêm ít nhất 1 Key để kiểm tra", Toast.LENGTH_SHORT).show()
                        return@AiKeyConfigurationSection
                    }
                    isCheckingKeys = true
                    scope.launch {
                        val client = UniversalAiClient()
                        val reports = client.testAllKeys(keyPool)
                        isCheckingKeys = false
                        testReports = reports
                        showTestDialog = true
                    }
                }
            )
        }
        }

        // Category Quáº£n LÃ½ Äa PhiÃªn (App Cloning)
        item(key = "cat_99") {
        SettingsCategoryCard(
            isExpanded = expandedSectionIndex == 99,
            onToggle = { expandedSectionIndex = if (expandedSectionIndex == 99) null else 99 },
            icon = Icons.Default.FilterAlt,
            pixelIcon = AituIconKind.FILTER,
            iconBgColor = Color(0xFF8B5CF6),
            title = if (isEnUi) "Multi-Session" else "Quản lý đa phiên"
        ) {
            MultiSessionManagementSection(
                sessions = sessions,
                keyPool = keyPool,
                recentSenders = allRecentSenders,
                onSaveSession = { session ->
                    val previousHours = sessions.find { it.id == session.id }?.scheduledHours.orEmpty()
                    preferences.saveSession(session)
                    if (session.isMain) {
                        preferences.setScheduledHours(session.scheduledHours)
                    }
                    previousHours.filterNot { it in session.scheduledHours }.forEach { WorkScheduler.cancelScheduledHour(context, it) }
                    if (!session.isScheduled) {
                        session.scheduledHours.forEach { WorkScheduler.cancelScheduledHour(context, it) }
                    }
                    WorkScheduler.scheduleDailySummaries(context)
                    Toast.makeText(context, "\u0110\u00E3 l\u01B0u phi\u00EAn '${session.name}'!", Toast.LENGTH_SHORT).show()
                },
                onDeleteSession = { sessionId ->
                    val removedSession = sessions.find { it.id == sessionId }
                    scope.launch {
                        try {
                            com.csorca.orcaaitu.data.local.AppDatabase.getDatabase(context).summaryDao().deleteBySessionId(sessionId)
                        } catch (e: Exception) {
                            android.util.Log.w("SettingsScreen", "Lỗi xóa dữ liệu phiên: ${e.message}")
                        }
                    }
                    val deleted = preferences.deleteSession(sessionId)
                    if (deleted) {
                        removedSession?.scheduledHours?.forEach { WorkScheduler.cancelScheduledHour(context, it) }
                        WorkScheduler.scheduleDailySummaries(context)
                        Toast.makeText(context, "\u0110\u00E3 x\u00F3a phi\u00EAn th\u00E0nh c\u00F4ng!", Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }
        }

        // Category 4: Trí nhớ ngữ cảnh (gộp Văn phong AI vào cùng mục)
        item(key = "cat_4") {
        SettingsCategoryCard(
            isExpanded = expandedSectionIndex == 4,
            onToggle = { expandedSectionIndex = if (expandedSectionIndex == 4) null else 4 },
            icon = Icons.Default.Psychology,
            pixelIcon = AituIconKind.BRAIN,
            iconBgColor = Color(0xFF06B6D4),
            title = if (isEnUi) "Contextual Memory" else "Trí nhớ ngữ cảnh"
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PersonaStyleSection(
                    currentPersona = currentSessionPersona,
                    onSelectPersona = { persona ->
                        val updated = currentSession.copy(promptPersonaId = persona.id)
                        preferences.saveSession(updated)
                        if (currentSession.isMain) preferences.setPromptPersona(persona)
                        Toast.makeText(context, "\u0110\u00E3 ch\u1ECDn: ${persona.title} cho [${currentSession.name}]", Toast.LENGTH_SHORT).show()
                    }
                )

                HorizontalDivider(color = GlassBorderSubtle)

                SettingsContextToggleRow(
                    title = if (isEnUi) "Include latest shift summary" else "Nạp tóm tắt ca gần nhất",
                    checked = isRecentSummaryContextEnabled,
                    onCheckedChange = { preferences.setRecentSummaryContextEnabled(it) }
                )

                SettingsContextToggleRow(
                    title = if (isEnUi) "Auto-complete overdue tasks" else "Tự hoàn thành việc quá hạn",
                    checked = currentSession.autoCompleteOverdue,
                    onCheckedChange = { isChecked ->
                        val updated = currentSession.copy(autoCompleteOverdue = isChecked)
                        preferences.saveSession(updated)
                        Toast.makeText(
                            context,
                            if (isChecked) "Đã bật tự hoàn thành quá hạn [${currentSession.name}]" else "Đã tắt tự hoàn thành quá hạn [${currentSession.name}]",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                )

                FixedContextSection(
                    customFixedContext = currentSession.customFixedContext,
                    onSaveContext = { newContext ->
                        val updated = currentSession.copy(customFixedContext = newContext)
                        preferences.saveSession(updated)
                        if (currentSession.isMain) {
                            preferences.setCustomFixedContext(newContext)
                        }
                        Toast.makeText(context, "\u0110\u00E3 l\u01B0u b\u1ED1i c\u1EA3nh cho [${currentSession.name}]!", Toast.LENGTH_SHORT).show()
                    }
                )

                HorizontalDivider(color = GlassBorderSubtle)

                SettingsContextToggleRow(
                    title = if (isEnUi) "Contextual Memory (daily unified)" else "Trí nhớ ngữ cảnh",
                    checked = isContextualMemoryEnabled,
                    onCheckedChange = { enabled ->
                        preferences.setContextualMemoryRollupEnabled(enabled)
                        preferences.setLongTermTasksContextEnabled(enabled)
                    },
                    onLongClick = { longTermMemoryDialogTab = 1 }
                )

                val cat4Palette = LocalAituColors.current
                val isPixelCat4 = !cat4Palette.isCustomWallpaper && cat4Palette.preset == AppThemePreset.PIXEL_NATURE
                OutlinedButton(
                    onClick = { longTermMemoryDialogTab = 1 },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aituButtonFrame(isPixelCat4, AccentCyan, subtle = true),
                    shape = aituThemeShape(isPixelCat4, 10.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentCyan),
                    border = if (isPixelCat4) null else BorderStroke(1.dp, AccentCyan.copy(alpha = 0.45f))
                ) {
                    AituVectorIcon(
                        kind = AituIconKind.VISIBILITY,
                        tint = AccentCyan,
                        size = 16.dp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isEnUi) {
                            "Inspect Contextual Memory (${contextualMemories.size} · ${longTermAlarms.size} tasks)"
                        } else {
                            "Xem trí nhớ ngữ cảnh (${longTermAlarms.size} việc)"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AccentCyan
                    )
                }
            }
        }
        }

        // Category 5: Hình nền
        item(key = "cat_5") {
        SettingsCategoryCard(
            isExpanded = expandedSectionIndex == 5,
            onToggle = { expandedSectionIndex = if (expandedSectionIndex == 5) null else 5 },
            icon = Icons.Default.Wallpaper,
            pixelIcon = AituIconKind.PHOTO,
            iconBgColor = Color(0xFFEC4899),
            title = if (isEnUi) "Wallpaper" else "Hình nền"
        ) {
            WallpaperSection(
                wallpaperPath = wallpaperPath,
                wallpaperMode = wallpaperMode,
                selectedTheme = selectedTheme,
                useCustomWallpaper = useCustomWallpaper,
                wallpaperAvgColor = wallpaperAvgColor,
                onRequestImportWallpaper = { imagePickerLauncher.launch("image/*") },
                onSelectCustomWallpaper = {
                    if (!wallpaperPath.isNullOrBlank()) {
                        preferences.setUseCustomWallpaper(true)
                    }
                },
                onSelectPresetTheme = { preset ->
                    preferences.setSelectedTheme(preset, disableCustomWallpaper = true)
                },
                onClearWallpaper = {
                    preferences.clearWallpaper(context)
                    Toast.makeText(context, "Đã gỡ bỏ ảnh nền tùy chỉnh", Toast.LENGTH_SHORT).show()
                },
                onRequestSwitchMode = { targetMode: WallpaperMode ->
                    preferences.setWallpaperMode(targetMode)
                    Toast.makeText(context, "\u0110\u00E3 chuy\u1EC3n sang ch\u1EBF \u0111\u1ED9: ${targetMode.title}", Toast.LENGTH_SHORT).show()
                }
            )
        }
        }

        // Category 6: Bong bóng nổi
        item(key = "cat_6") {
        SettingsCategoryCard(
            isExpanded = expandedSectionIndex == 6,
            onToggle = { expandedSectionIndex = if (expandedSectionIndex == 6) null else 6 },
            icon = Icons.Default.Visibility,
            pixelIcon = AituIconKind.VISIBILITY,
            iconBgColor = Color(0xFF475569),
            title = if (isEnUi) "Floating Bubble" else "Bong bóng nổi"
        ) {
            BubbleConfigSection(
                isOverlayGranted = isOverlayGranted,
                onRequestOverlayPermission = {
                    try {
                        context.startActivity(FloatingBubbleService.getOverlayPermissionIntent(context))
                    } catch (e: Throwable) {
                        Toast.makeText(context, "Không thể mở cài đặt quyền: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                },
                onRestartBubble = {
                    val isEn = preferences.getAppLanguage() == com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH
                    if (!FloatingBubbleService.isOverlayPermissionGranted(context)) {
                        Toast.makeText(
                            context,
                            if (isEn) "Please grant 'Display over other apps' permission first." else "Vui lòng cấp quyền 'Hiển thị trên ứng dụng khác' trước khi mở bong bóng.",
                            Toast.LENGTH_LONG
                        ).show()
                        try {
                            context.startActivity(FloatingBubbleService.getOverlayPermissionIntent(context))
                        } catch (_: Throwable) {}
                    } else {
                        scope.launch {
                            val db = com.csorca.orcaaitu.data.local.AppDatabase.getDatabase(context)
                            val selectedId = preferences.getSelectedSessionId()
                            val sessionRecord = db.summaryDao().getBestSummaryForSession(selectedId)
                            val activeSession = preferences.getSelectedSession()
                            val content = sessionRecord?.summaryContent?.ifBlank { null }
                                ?: (if (isEn) "AItu floating bubble is ready! No summaries recorded yet for session ${activeSession.name}." else "Bong bóng chat AItu đã sẵn sàng! Chưa có bản tóm tắt nào cho ca ${activeSession.name}.")
                            val model = sessionRecord?.modelInfo ?: "${activeSession.iconEmoji} ${activeSession.name}"
                            FloatingBubbleService.show(
                                context = context,
                                summaryContent = content,
                                modelInfo = model,
                                sessionId = selectedId
                            )
                            Toast.makeText(context, if (isEn) "Opened chat bubble (${activeSession.name})!" else "Đã khởi động bong bóng chat (${activeSession.name})", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            )
        }
        }

        // Category 7: Quyền hệ thống
        item(key = "cat_7") {
        SettingsCategoryCard(
            isExpanded = expandedSectionIndex == 7,
            onToggle = { expandedSectionIndex = if (expandedSectionIndex == 7) null else 7 },
            icon = Icons.Default.Security,
            pixelIcon = AituIconKind.SECURITY,
            iconBgColor = Color(0xFFEF4444),
            title = if (isEnUi) "System Permissions" else "Quyền hệ thống"
        ) {
            PermissionsSection(
                isNotificationAccessGranted = isNotificationAccessGranted,
                isBatteryOptIgnored = isBatteryOptIgnored,
                isOverlayGranted = isOverlayGranted,
                isExactAlarmGranted = isExactAlarmGranted
            )
        }
        }

        // Category 12: Sao lưu & Dữ liệu (Tách từ Thông tin + Đặt lại dữ liệu)
        item(key = "cat_12") {
        SettingsCategoryCard(
            isExpanded = expandedSectionIndex == 12,
            onToggle = { expandedSectionIndex = if (expandedSectionIndex == 12) null else 12 },
            icon = Icons.Default.Info,
            pixelIcon = AituIconKind.STORAGE,
            iconBgColor = Color(0xFF0EA5E9),
            title = if (isEnUi) "Backup & Data" else "Sao lưu & Dữ liệu"
        ) {
            BackupAndDataSection(
                isEnUi = isEnUi,
                isBackingUp = isBackingUp,
                onBackupClick = {
                    val timeStamp = ZonedDateTime.now().format(BACKUP_TIMESTAMP_FORMATTER)
                    backupExportLauncher.launch("AItu_Backup_$timeStamp.json")
                },
                onRestoreClick = {
                    restoreJsonInput = ""
                    showRestoreDialog = true
                },
                onOpenSummaryDeleteMode = onOpenSummaryDeleteMode,
                onResetComplete = { isFactoryReset ->
                    if (isFactoryReset) {
                        expandedSectionIndex = null
                    }
                }
            )
        }
        }

        // Category 10: Thông tin về AItu
        item(key = "cat_10") {
        SettingsCategoryCard(
            isExpanded = expandedSectionIndex == 10,
            onToggle = { expandedSectionIndex = if (expandedSectionIndex == 10) null else 10 },
            icon = Icons.Default.Info,
            pixelIcon = AituIconKind.INFO,
            iconBgColor = Color(0xFF64748B),
            title = if (isEnUi) "About AItu" else "Thông tin về AItu"
        ) {
            AppInfoSection()
        }
        }
    }

    if (keyToEditModel != null) {
        EditKeyModelDialog(
            config = keyToEditModel!!,
            onDismiss = { keyToEditModel = null },
            onSaveModel = { newModel ->
                preferences.updateKeyModel(keyToEditModel!!.rawKey, newModel)
                Toast.makeText(context, "Đã cập nhật model: $newModel", Toast.LENGTH_SHORT).show()
                keyToEditModel = null
            }
        )
    }

    if (showIntroDialog) {
        OnboardingGuideDialog(
            initialDontShowAgain = preferences.isIntroDismissedPermanently(),
            onDismiss = { dontShowAgain ->
                preferences.setIntroDismissedPermanently(dontShowAgain)
                showIntroDialog = false
            }
        )
    }

    // Modal Dialog: Add New Scheduled Hour
    if (showAddHourDialog) {
        AlertDialog(
            onDismissRequest = { showAddHourDialog = false },
            title = {
                Text("Thêm Khung Giờ Báo Cáo", fontWeight = FontWeight.Bold, color = TextPrimaryDark)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Nhập giờ theo định dạng 24h (HH:mm), ví dụ: 08:30, 14:00, 21:00", style = MaterialTheme.typography.bodySmall, color = TextSecondaryDark)
                    OutlinedTextField(
                        value = newHourInput,
                        onValueChange = { newHourInput = it },
                        singleLine = true,
                        placeholder = { Text("08:00") },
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
                        val formatted = newHourInput.trim()
                        if (formatted.matches(HOUR_FORMAT_REGEX)) {
                            val normalized = if (formatted.length == 4) "0$formatted" else formatted
                            val updatedHours = (currentSession.scheduledHours + normalized).distinct().sorted()
                            val updated = currentSession.copy(scheduledHours = updatedHours)
                            preferences.saveSession(updated)
                            if (currentSession.isMain) {
                                preferences.addScheduledHour(normalized)
                            }
                            WorkScheduler.scheduleDailySummaries(context)
                            Toast.makeText(context, "\u0110\u00E3 th\u00EAm khung gi\u1EDD $normalized cho [${currentSession.name}]", Toast.LENGTH_SHORT).show()
                            showAddHourDialog = false
                        } else {
                            Toast.makeText(context, "\u0110\u1ECBnh d\u1EA1ng kh\u00F4ng h\u1EE3p l\u1EC7 (HH:mm)!", Toast.LENGTH_LONG).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryIndigo,
                        contentColor = LocalAituColors.current.onPrimary
                    )
                ) {
                    Text("X\u00E1c Nh\u1EADn", color = LocalAituColors.current.onPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddHourDialog = false }) {
                    Text("H\u1EE7y", color = TextSecondaryDark)
                }
            },
            containerColor = SurfaceDark
        )
    }

    // Modal Dialog: Create New Cloned Session
    if (showCreateSessionDialog) {
        val emojis = listOf("\u26A1", "\uD83D\uDCBC", "\uD83D\uDCDA", "\uD83C\uDFE0", "\uD83C\uDFAF", "\uD83D\uDCAC", "\uD83E\uDD16", "\uD83D\uDD25")
        AlertDialog(
            onDismissRequest = { showCreateSessionDialog = false },
            title = {
                Text("T\u1EA1o Phi\u00EAn M\u1EDBi (App-Cloning)", fontWeight = FontWeight.Bold, color = TextPrimaryDark)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Phi\u00EAn m\u1EDBi l\u00E0 m\u1ED9t b\u1EA3n c\u1EA5u h\u00ECnh ho\u00E0n to\u00E0n \u0111\u1ED9c l\u1EADp: b\u1ED1i c\u1EA3nh ri\u00EAng, c\u00E0i \u0111\u1EB7t ri\u00EAng, kh\u00F4ng b\u1ECB tr\u00F9ng l\u1EB7p.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondaryDark
                    )

                    OutlinedTextField(
                        value = newSessionNameInput,
                        onValueChange = { newSessionNameInput = it },
                        singleLine = true,
                        label = { Text("T\u00EAn phi\u00EAn (v\u00ED d\u1EE5: C\u00F4ng Vi\u1EC7c, H\u1ECDc T\u1EADp)") },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PrimaryIndigo,
                            unfocusedBorderColor = CardBorder,
                            focusedTextColor = TextPrimaryDark,
                            unfocusedTextColor = TextPrimaryDark
                        )
                    )

                    Text(
                        text = "Bi\u1EC3u t\u01B0\u1EE3ng:",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondaryDark
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        emojis.forEach { emoji ->
                            val isSelected = newSessionEmojiInput == emoji
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSelected) PrimaryIndigo else SurfaceVariantDark.copy(alpha = 0.5f))
                                    .border(1.dp, if (isSelected) AccentCyan else CardBorder, RoundedCornerShape(8.dp))
                                    .clickable { newSessionEmojiInput = emoji },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(emoji, fontSize = 16.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val name = newSessionNameInput.trim().ifBlank { "Phi\u00EAn ${sessions.size + 1}" }
                        val newSession = SummarySessionConfig(
                            id = java.util.UUID.randomUUID().toString(),
                            name = name,
                            iconEmoji = newSessionEmojiInput.trim().ifBlank { "\u26A1" },
                            isMain = false,
                            zaloEnabled = true,
                            telegramEnabled = true,
                            messengerEnabled = true,
                            scheduledHours = listOf("12:00", "18:00"),
                            customFixedContext = "",
                            promptPersonaId = "gentle_assistant",
                            autoCompleteOverdue = false
                        )
                        preferences.saveSession(newSession)
                        preferences.setSelectedSessionId(newSession.id)
                        WorkScheduler.scheduleDailySummaries(context)
                        showCreateSessionDialog = false
                        Toast.makeText(context, "\u0110\u00E3 t\u1EA1o v\u00E0 chuy\u1EC3n sang [${newSession.name}]!", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryIndigo,
                        contentColor = LocalAituColors.current.onPrimary
                    )
                ) {
                    Text("T\u1EA1o & K\u00EDch Ho\u1EA1t", color = LocalAituColors.current.onPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateSessionDialog = false }) {
                    Text("H\u1EE7y", color = TextSecondaryDark)
                }
            },
            containerColor = SurfaceDark
        )
    }

    // Modal Dialog: Detailed Test Results for All Keys
    if (showTestDialog && testReports != null) {
        val reports = testReports!!
        val successCount = reports.count { it.isSuccess }

        AlertDialog(
            onDismissRequest = { showTestDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Kết Quả Kiểm Tra API Key",
                        fontWeight = FontWeight.Bold,
                        color = TextPrimaryDark,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .background(
                                if (successCount > 0) AccentEmerald.copy(alpha = 0.2f) else AccentRose.copy(alpha = 0.2f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "$successCount/${reports.size} OK",
                            color = if (successCount > 0) AccentEmerald else AccentRose,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(reports) { report ->
                        KeyReportItem(report)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showTestDialog = false },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryIndigo,
                        contentColor = LocalAituColors.current.onPrimary
                    )
                ) {
                    Text("Đóng", color = LocalAituColors.current.onPrimary, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = SurfaceDark
        )
    }

    // Modal Dialog: Restore Backup
    if (showRestoreDialog) {
        AlertDialog(
            onDismissRequest = { if (!isRestoring) showRestoreDialog = false },
            title = {
                Text("Phục Hồi Dữ Liệu (Restore)", fontWeight = FontWeight.Bold, color = TextPrimaryDark)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Dán đoạn mã sao lưu JSON, chọn file .json hoặc bấm 'Dán Từ Clipboard' để khôi phục toàn bộ (Key, Ghi chú, Phiên, Bộ lọc, Lịch sử):",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondaryDark
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                restoreImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentEmerald),
                            border = BorderStroke(1.dp, AccentEmerald.copy(alpha = 0.6f))
                        ) {
                            Text("📂 Chọn File .json", fontSize = 11.5.sp, color = AccentEmerald, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                val clipText = clipboardManager.getText()?.text.orEmpty()
                                if (clipText.isNotBlank()) {
                                    restoreJsonInput = clipText
                                    Toast.makeText(context, "\u0110\u00E3 d\u00E1n t\u1EEB b\u1ED9 nh\u1EDB t\u1EA1m!", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "B\u1ED9 nh\u1EDB t\u1EA1m \u0111ang tr\u1ED1ng!", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentCyan),
                            border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.6f))
                        ) {
                            Text("\uD83D\uDCCB D\u00E1n Clipboard", fontSize = 11.5.sp, color = AccentCyan, fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedTextField(
                        value = restoreJsonInput,
                        onValueChange = { restoreJsonInput = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 100.dp, max = 200.dp),
                        placeholder = { Text("{\"version\": 1, ...}", color = TextMutedDark, fontSize = 12.sp) },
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
                        if (restoreJsonInput.isBlank()) {
                            Toast.makeText(context, "Vui lòng dán dữ liệu sao lưu trước!", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        isRestoring = true
                        scope.launch {
                            val res = com.csorca.orcaaitu.data.backup.BackupManager.restoreFromJson(context, restoreJsonInput)
                            isRestoring = false
                            if (res.isSuccess) {
                                Toast.makeText(context, res.getOrThrow(), Toast.LENGTH_LONG).show()
                                showRestoreDialog = false
                            } else {
                                Toast.makeText(context, "Lỗi phục hồi: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryIndigo,
                        contentColor = LocalAituColors.current.onPrimary
                    ),
                    enabled = !isRestoring
                ) {
                    if (isRestoring) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = LocalAituColors.current.onPrimary)
                    } else {
                        Text("Tiến Hành Phục Hồi", color = LocalAituColors.current.onPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreDialog = false }, enabled = !isRestoring) {
                    Text("Hủy", color = TextSecondaryDark)
                }
            },
            containerColor = SurfaceDark
        )
    }

    longTermMemoryDialogTab?.let { selectedMemoryTab ->
        val sortedLongTermAlarms = remember(longTermAlarms) {
            val priority = mapOf(
                SmartAlarmStatus.ACTIVE to 0,
                SmartAlarmStatus.PROPOSED to 1,
                SmartAlarmStatus.COMPLETED to 2,
                SmartAlarmStatus.CANCELLED to 3,
                SmartAlarmStatus.EXPIRED to 4
            )
            longTermAlarms.sortedWith(compareBy<com.csorca.orcaaitu.data.local.SmartAlarmEntity> { priority[it.status] ?: 5 }.thenByDescending { it.updatedAt })
        }
        val activeCount = sortedLongTermAlarms.count { it.status == SmartAlarmStatus.ACTIVE }
        val completedCount = sortedLongTermAlarms.count { it.status == SmartAlarmStatus.COMPLETED }

        AlertDialog(
            onDismissRequest = { longTermMemoryDialogTab = null },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isEnUi) "Long-Term Memory" else "Trí Nhớ Dài Hạn AI",
                            fontWeight = FontWeight.Bold,
                            color = TextPrimaryDark,
                            fontSize = 16.sp
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val snapshot = buildString {
                                        appendLine("=== LONG-TERM MEMORY DEBUG SNAPSHOT ===")
                                        appendLine("Tasks Context Enabled: $isLongTermTasksContextEnabled (active=$activeCount, done=$completedCount)")
                                        appendLine("Daily Rollup Enabled: $isContextualMemoryEnabled (days=${contextualMemories.size})")
                                        appendLine()
                                        appendLine("--- SMART ALARMS / LONG-TERM TASKS ---")
                                        sortedLongTermAlarms.forEach { task ->
                                            appendLine("[${task.status}] ${task.taskTitle} | ${task.targetDateLabel} | id=${task.alarmId}")
                                        }
                                        appendLine()
                                        appendLine("--- DAILY CONTEXTUAL MEMORIES ---")
                                        contextualMemories.forEach { mem ->
                                            appendLine("[${mem.dateString}] (${mem.shiftCount} ca, ${mem.totalMessagesProcessed} tin)")
                                            appendLine(mem.condensedMemory)
                                            appendLine()
                                        }
                                    }
                                    clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(snapshot))
                                    Toast.makeText(
                                        context,
                                        if (isEnUi) "Debug snapshot copied!" else "Đã sao chép debug snapshot!",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = if (isEnUi) "Copy snapshot" else "Sao chép snapshot",
                                    tint = AccentCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            if (selectedMemoryTab == 1 && contextualMemories.isNotEmpty()) {
                                TextButton(
                                    onClick = {
                                        scope.launch(Dispatchers.IO) {
                                            try {
                                                com.csorca.orcaaitu.data.local.AppDatabase.getDatabase(context).dailyMemoryDao().clearAll()
                                                withContext(Dispatchers.Main) {
                                                    Toast.makeText(
                                                        context,
                                                        if (isEnUi) "Cleared contextual memory archive!" else "Đã dọn sạch kho trí nhớ ngữ cảnh!",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            } catch (e: kotlinx.coroutines.CancellationException) {
                                                throw e
                                            } catch (e: Exception) {
                                                withContext(Dispatchers.Main) {
                                                    Toast.makeText(
                                                        context,
                                                        (if (isEnUi) "Clear failed: " else "Lỗi khi xóa: ") + (e.message ?: ""),
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (isEnUi) "Clear all" else "Xóa hết",
                                        color = AccentRose,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    TabRow(
                        selectedTabIndex = selectedMemoryTab,
                        containerColor = SurfaceVariantDark.copy(alpha = 0.5f),
                        contentColor = AccentCyan,
                        indicator = { tabPositions ->
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(tabPositions[selectedMemoryTab]),
                                color = AccentCyan
                            )
                        }
                    ) {
                        Tab(
                            selected = selectedMemoryTab == 0,
                            onClick = { longTermMemoryDialogTab = 0 },
                            text = {
                                Text(
                                    text = if (isEnUi) "Tasks (${sortedLongTermAlarms.size})" else "Việc (${sortedLongTermAlarms.size})",
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }
                        )
                        Tab(
                            selected = selectedMemoryTab == 1,
                            onClick = { longTermMemoryDialogTab = 1 },
                            text = {
                                Text(
                                    text = if (isEnUi) "Digest (${contextualMemories.size})" else "Ngữ cảnh (${contextualMemories.size})",
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
            },
            text = {
                if (selectedMemoryTab == 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isEnUi) {
                                "Contextual Memory: ${if (isContextualMemoryEnabled) "ON" else "OFF"} • $activeCount active · $completedCount done"
                            } else {
                                "Trí nhớ ngữ cảnh: ${if (isContextualMemoryEnabled) "BẬT" else "TẮT"} • $activeCount đang theo dõi · $completedCount hoàn thành"
                            },
                            color = if (isContextualMemoryEnabled) AccentEmerald else TextMutedDark,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        if (sortedLongTermAlarms.isEmpty()) {
                            Text(
                                text = if (isEnUi) "No long-term tasks stored in DB yet." else "Chưa có nhiệm vụ dài hạn nào trong DB.",
                                color = TextSecondaryDark,
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 360.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(sortedLongTermAlarms, key = { it.alarmId }) { task ->
                                    val statusColor = when (task.status) {
                                        SmartAlarmStatus.ACTIVE -> AccentCyan
                                        SmartAlarmStatus.COMPLETED -> AccentEmerald
                                        SmartAlarmStatus.PROPOSED -> PrimaryIndigo
                                        SmartAlarmStatus.CANCELLED -> AccentRose
                                        SmartAlarmStatus.EXPIRED -> TextMutedDark
                                    }
                                    val diagPalette = LocalAituColors.current
                                    val isPixelNatureDiag = !diagPalette.isCustomWallpaper && diagPalette.preset == AppThemePreset.PIXEL_NATURE
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(
                                                if (isPixelNatureDiag) {
                                                    Modifier.pixelPanelFrame(
                                                        accentColor = statusColor,
                                                        cornerRadiusDp = 10.dp,
                                                        subtle = true
                                                    )
                                                } else {
                                                    Modifier.border(1.dp, statusColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                                }
                                            ),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = CardDefaults.cardColors(containerColor = GlassSurfaceInner)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = task.status.name,
                                                        color = statusColor,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    if (task.targetDateLabel.isNotBlank()) {
                                                        Text(
                                                            text = "• ${task.targetDateLabel}",
                                                            color = TextSecondaryDark,
                                                            fontSize = 10.5.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = task.taskTitle,
                                                    color = TextPrimaryDark,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                                Text(
                                                    text = "id: ${task.alarmId}",
                                                    color = TextMutedDark,
                                                    fontSize = 10.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    scope.launch(Dispatchers.IO) {
                                                        if (task.status == SmartAlarmStatus.ACTIVE) {
                                                            com.csorca.orcaaitu.domain.alarm.SystemAlarmHelper.cancelAlarmManagerIntents(
                                                                context,
                                                                task.alarmId,
                                                                task.intervalMinutes
                                                            )
                                                        }
                                                        com.csorca.orcaaitu.data.local.AppDatabase.getDatabase(context).smartAlarmDao().deleteAlarmById(task.alarmId)
                                                    }
                                                },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = if (isEnUi) "Delete" else "Xóa", tint = AccentRose, modifier = Modifier.size(15.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (contextualMemories.isEmpty()) {
                        Text(
                            text = if (isEnUi) {
                                "No contextual memories summarized yet (runs daily at 23:50 when enabled)."
                            } else {
                                "Chưa có bản trí nhớ ngữ cảnh nào được tổng hợp (tự chạy lúc 23:50 mỗi ngày khi bật)."
                            },
                            color = TextSecondaryDark,
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 380.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(contextualMemories, key = { it.id }) { memory ->
                                val memPalette = LocalAituColors.current
                                val isPixelNatureMem = !memPalette.isCustomWallpaper && memPalette.preset == AppThemePreset.PIXEL_NATURE
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (isPixelNatureMem) {
                                                Modifier.pixelPanelFrame(
                                                    accentColor = AccentEmerald,
                                                    cornerRadiusDp = 10.dp,
                                                    subtle = true
                                                )
                                            } else {
                                                Modifier.border(1.dp, AccentEmerald.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                            }
                                        ),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = CardDefaults.cardColors(containerColor = GlassSurfaceInner)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (isEnUi) {
                                                    "${memory.dateString} • ${memory.shiftCount} shifts (${memory.totalMessagesProcessed} msgs)"
                                                } else {
                                                    "${memory.dateString} • ${memory.shiftCount} ca (${memory.totalMessagesProcessed} tin)"
                                                },
                                                color = AccentEmerald,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.5.sp
                                            )
                                            Row {
                                                IconButton(
                                                    onClick = {
                                                        clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(memory.condensedMemory))
                                                        Toast.makeText(
                                                            context,
                                                            if (isEnUi) "Copied contextual memory!" else "Đã sao chép trí nhớ ngữ cảnh!",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(Icons.Default.ContentCopy, contentDescription = if (isEnUi) "Copy" else "Sao chép", tint = AccentCyan, modifier = Modifier.size(15.dp))
                                                }
                                                IconButton(
                                                    onClick = {
                                                        scope.launch(Dispatchers.IO) {
                                                            com.csorca.orcaaitu.data.local.AppDatabase.getDatabase(context).dailyMemoryDao().deleteById(memory.id)
                                                        }
                                                    },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(Icons.Default.Delete, contentDescription = if (isEnUi) "Delete" else "Xóa", tint = AccentRose, modifier = Modifier.size(15.dp))
                                                }
                                            }
                                        }
                                        Text(
                                            text = memory.condensedMemory,
                                            color = TextPrimaryDark,
                                            fontSize = 12.sp,
                                            lineHeight = 17.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { longTermMemoryDialogTab = null }) {
                    Text(strings.close, color = AccentCyan, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = SurfaceDark
        )
    }

    appForFilterDialog?.let { pkg ->
        AppChatFilterDialog(
            packageName = pkg,
            appName = preferences.getTargetAppName(pkg),
            initialRule = filterRules[pkg] ?: AppFilterRule(appPackage = pkg),
            recentSenders = preferences.getRecentSenders(pkg),
            onDismiss = { appForFilterDialog = null },
            onSaveRule = { updatedRule ->
                preferences.saveAppFilterRule(updatedRule)
                Toast.makeText(context, "Đã lưu bộ lọc cho ${preferences.getTargetAppName(pkg)}", Toast.LENGTH_SHORT).show()
                appForFilterDialog = null
            }
        )
    }
}

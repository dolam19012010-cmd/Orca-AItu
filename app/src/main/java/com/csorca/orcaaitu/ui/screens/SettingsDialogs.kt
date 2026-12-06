package com.csorca.orcaaitu.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import com.csorca.orcaaitu.ui.components.AituIconKind
import com.csorca.orcaaitu.ui.components.AituVectorIcon
import com.csorca.orcaaitu.ui.components.aituThemeShape
import com.csorca.orcaaitu.ui.components.pixelPanelFrame
import com.csorca.orcaaitu.ui.theme.AppThemePreset
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.csorca.orcaaitu.data.preferences.UserPreferences
import com.csorca.orcaaitu.data.remote.ApiKeyConfig
import com.csorca.orcaaitu.data.remote.ApiDebugLogManager
import com.csorca.orcaaitu.data.remote.ManagedProxyClient
import com.csorca.orcaaitu.data.remote.UniversalAiClient
import com.csorca.orcaaitu.ui.theme.AccentCyan
import com.csorca.orcaaitu.ui.theme.AccentEmerald
import com.csorca.orcaaitu.ui.theme.AccentRose
import com.csorca.orcaaitu.ui.theme.AccentAmber
import com.csorca.orcaaitu.ui.theme.CardBorder
import com.csorca.orcaaitu.ui.theme.GlassBorder
import com.csorca.orcaaitu.ui.theme.GlassBorderSubtle
import com.csorca.orcaaitu.ui.theme.GlassSurfaceInner
import com.csorca.orcaaitu.ui.theme.LocalAituColors
import com.csorca.orcaaitu.ui.theme.PrimaryIndigo
import com.csorca.orcaaitu.ui.theme.PrimaryIndigoLight
import com.csorca.orcaaitu.ui.theme.SurfaceDark
import com.csorca.orcaaitu.ui.theme.SurfaceVariantDark
import com.csorca.orcaaitu.ui.theme.TextMutedDark
import com.csorca.orcaaitu.ui.theme.TextPrimaryDark
import com.csorca.orcaaitu.ui.theme.TextSecondaryDark
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EditKeyModelDialog(
    config: ApiKeyConfig,
    onDismiss: () -> Unit,
    onSaveModel: (String) -> Unit
) {
    var modelInput by remember(config) { mutableStateOf(config.modelName) }

    val suggestions = remember(config.provider) {
        config.provider.supportedModels.ifEmpty {
            listOf("gemini-3.8-flash", "gemini-3.5-flash-lite", "deepseek-flash", "openai/gpt-oss-120b", "llama-3.3-70b-versatile", "gpt-5-mini", "openrouter/free")
        }
    }

    val editPalette = LocalAituColors.current
    val isPixelEdit = !editPalette.isCustomWallpaper && editPalette.preset == AppThemePreset.PIXEL_NATURE
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = aituThemeShape(isPixelEdit, 20.dp),
        modifier = if (isPixelEdit) {
            Modifier.pixelPanelFrame(accentColor = PrimaryIndigo, cornerRadiusDp = 4.dp, subtle = true)
        } else {
            Modifier
        },
        title = {
            Column {
                Text("Sửa Mô Hình AI (Model)", fontWeight = FontWeight.Bold, color = TextPrimaryDark)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${config.provider.displayName} • ${config.maskedKey}",
                    fontSize = 11.sp,
                    color = AccentCyan
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Nhập tên mã mô hình AI bạn muốn chạy với API Key này:",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondaryDark
                )

                OutlinedTextField(
                    value = modelInput,
                    onValueChange = { modelInput = it },
                    singleLine = true,
                    placeholder = { Text("Ví dụ: gemini-3.8-flash, deepseek-flash, openai/gpt-oss-120b") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PrimaryIndigo,
                        unfocusedBorderColor = CardBorder,
                        focusedTextColor = TextPrimaryDark,
                        unfocusedTextColor = TextPrimaryDark
                    )
                )

                Text(
                    text = "Gợi ý mô hình phổ biến:",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMutedDark,
                    fontWeight = FontWeight.SemiBold
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    suggestions.forEach { sug ->
                        val isSelected = modelInput.trim() == sug
                        Box(
                            modifier = Modifier
                                .background(
                                    if (isSelected) PrimaryIndigo else SurfaceVariantDark,
                                    RoundedCornerShape(6.dp)
                                )
                                .border(
                                    1.dp,
                                    if (isSelected) AccentCyan else CardBorder,
                                    RoundedCornerShape(6.dp)
                                )
                                .clickable { modelInput = sug }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = sug,
                                fontSize = 11.sp,
                                color = if (isSelected) LocalAituColors.current.onPrimary else TextPrimaryDark,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = modelInput.trim()
                    if (trimmed.isNotBlank()) {
                        onSaveModel(trimmed)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryIndigo,
                    contentColor = LocalAituColors.current.onPrimary
                ),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Lưu Mô Hình", fontWeight = FontWeight.Bold, color = LocalAituColors.current.onPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy", color = TextSecondaryDark)
            }
        },
        containerColor = SurfaceDark
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppChatFilterDialog(
    packageName: String,
    appName: String,
    initialRule: AppFilterRule,
    recentSenders: List<String>,
    onDismiss: () -> Unit,
    onSaveRule: (AppFilterRule) -> Unit
) {
    var selectedMode by remember { mutableStateOf(initialRule.mode) }
    val chatNamesList = remember { mutableStateListOf<String>().apply { addAll(initialRule.chatNames) } }
    var newChatInput by remember { mutableStateOf("") }

    val diagPalette = LocalAituColors.current
    val isPixelFilter = !diagPalette.isCustomWallpaper && diagPalette.preset == AppThemePreset.PIXEL_NATURE
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        shape = aituThemeShape(isPixelFilter, 20.dp),
        modifier = if (isPixelFilter) {
            Modifier.pixelPanelFrame(accentColor = PrimaryIndigo, cornerRadiusDp = 4.dp, subtle = true)
        } else {
            Modifier
        },
        title = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .background(PrimaryIndigo.copy(alpha = 0.2f), aituThemeShape(isPixelFilter, 8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        AituVectorIcon(
                            kind = AituIconKind.FILTER,
                            tint = PrimaryIndigoLight,
                            active = true,
                            size = 18.dp
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Bộ Lọc — $appName",
                        fontWeight = FontWeight.Bold,
                        color = TextPrimaryDark,
                        fontSize = 17.sp
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Gói ứng dụng: $packageName",
                    color = TextMutedDark,
                    fontSize = 11.5.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "CHẾ ĐỘ NHẬN TIN NHẮN:",
                    color = TextPrimaryDark,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )

                // Option 1: NORMAL_WITH_BLOCK
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { selectedMode = ChatFilterMode.NORMAL_WITH_BLOCK }
                        .background(
                            if (selectedMode == ChatFilterMode.NORMAL_WITH_BLOCK) PrimaryIndigo.copy(alpha = 0.15f)
                            else SurfaceDark.copy(alpha = 0.5f)
                        )
                        .border(
                            1.dp,
                            if (selectedMode == ChatFilterMode.NORMAL_WITH_BLOCK) PrimaryIndigo
                            else GlassBorderSubtle,
                            RoundedCornerShape(10.dp)
                        )
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selectedMode == ChatFilterMode.NORMAL_WITH_BLOCK,
                        onClick = { selectedMode = ChatFilterMode.NORMAL_WITH_BLOCK },
                        colors = RadioButtonDefaults.colors(selectedColor = PrimaryIndigo)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "🟢 Nghe thường (Có kèm chặn)",
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimaryDark,
                            fontSize = 13.5.sp
                        )
                        Text(
                            text = "Đọc mọi tin nhắn, TRỪ danh sách bị chặn bên dưới.",
                            color = TextSecondaryDark,
                            fontSize = 11.5.sp
                        )
                    }
                }

                // Option 2: STRICT_WHITELIST
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { selectedMode = ChatFilterMode.STRICT_WHITELIST }
                        .background(
                            if (selectedMode == ChatFilterMode.STRICT_WHITELIST) AccentEmerald.copy(alpha = 0.15f)
                            else SurfaceDark.copy(alpha = 0.5f)
                        )
                        .border(
                            1.dp,
                            if (selectedMode == ChatFilterMode.STRICT_WHITELIST) AccentEmerald
                            else GlassBorderSubtle,
                            RoundedCornerShape(10.dp)
                        )
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selectedMode == ChatFilterMode.STRICT_WHITELIST,
                        onClick = { selectedMode = ChatFilterMode.STRICT_WHITELIST },
                        colors = RadioButtonDefaults.colors(selectedColor = AccentEmerald)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "🎯 Chỉ định riêng (Whitelist)",
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimaryDark,
                            fontSize = 13.5.sp
                        )
                        Text(
                            text = "Chỉ nhận DUY NHẤT danh sách bên dưới, bỏ qua tất cả còn lại.",
                            color = TextSecondaryDark,
                            fontSize = 11.5.sp
                        )
                    }
                }

                HorizontalDivider(color = GlassBorderSubtle, thickness = 0.5.dp)

                val listTitle = if (selectedMode == ChatFilterMode.NORMAL_WITH_BLOCK) {
                    "DANH SÁCH ĐOẠN CHAT BỊ CHẶN (${chatNamesList.size}):"
                } else {
                    "DANH SÁCH ĐOẠN CHAT ĐƯỢC CHỈ ĐỊNH (${chatNamesList.size}):"
                }
                Text(
                    text = listTitle,
                    color = TextPrimaryDark,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )

                if (chatNamesList.isEmpty()) {
                    Text(
                        text = if (selectedMode == ChatFilterMode.NORMAL_WITH_BLOCK)
                            "Chưa có đoạn chat nào bị chặn. Đang nghe bình thường tất cả."
                        else "⚠️ Chú ý: Danh sách đang trống! Ứng dụng sẽ tạm ngưng ghi nhận mọi tin nhắn từ $appName cho đến khi bạn thêm ít nhất 1 đoạn chat.",
                        color = if (selectedMode == ChatFilterMode.NORMAL_WITH_BLOCK) TextMutedDark else AccentAmber,
                        fontSize = 11.5.sp,
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        chatNamesList.forEach { name ->
                            InputChip(
                                selected = false,
                                onClick = {},
                                shape = aituThemeShape(isPixelFilter, 8.dp),
                                label = { Text(text = name, fontSize = 12.sp, color = TextPrimaryDark) },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { chatNamesList.remove(name) },
                                        modifier = Modifier.size(16.dp)
                                    ) {
                                        AituVectorIcon(
                                            kind = AituIconKind.CLOSE,
                                            tint = AccentRose,
                                            size = 13.dp
                                        )
                                    }
                                },
                                colors = InputChipDefaults.inputChipColors(
                                    containerColor = SurfaceDark,
                                    labelColor = TextPrimaryDark
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (selectedMode == ChatFilterMode.NORMAL_WITH_BLOCK) AccentRose.copy(alpha = 0.5f) else AccentEmerald.copy(alpha = 0.5f)
                                )
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newChatInput,
                        onValueChange = { newChatInput = it },
                        placeholder = { Text("Chính xác (vd: Chi) hoặc bao quát (vd: *Dự Án*)...", fontSize = 12.sp, color = TextMutedDark) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimaryDark,
                            unfocusedTextColor = TextPrimaryDark,
                            focusedBorderColor = PrimaryIndigo,
                            unfocusedBorderColor = GlassBorderSubtle,
                            focusedContainerColor = SurfaceDark,
                            unfocusedContainerColor = SurfaceDark
                        ),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val trimmed = newChatInput.trim()
                            if (trimmed.isNotBlank() && !chatNamesList.contains(trimmed)) {
                                chatNamesList.add(trimmed)
                                newChatInput = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryIndigo,
                            contentColor = LocalAituColors.current.onPrimary
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("+ Th\u00EAm", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = LocalAituColors.current.onPrimary)
                    }
                }

                Text(
                    text = "💡 Mẹo: Dùng dấu * ở 2 đầu (vd: *Dự Án*) để tìm bao quát bất kể icon. Gõ không có dấu * (vd: Chi) để chặn đích danh 1 người.",
                    color = TextMutedDark,
                    fontSize = 10.5.sp
                )

                val unaddedRecents = recentSenders.filter { !chatNamesList.contains(it) }
                if (unaddedRecents.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "🕒 Vừa phát hiện gần đây từ $appName (chạm để thêm nhanh):",
                            color = TextSecondaryDark,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            unaddedRecents.take(8).forEach { recentName ->
                                SuggestionChip(
                                    onClick = { chatNamesList.add(recentName) },
                                    label = { Text("+ $recentName", fontSize = 11.5.sp, color = AccentCyan) },
                                    colors = SuggestionChipDefaults.suggestionChipColors(
                                        containerColor = GlassSurfaceInner
                                    ),
                                    border = BorderStroke(
                                        1.dp,
                                        AccentCyan.copy(alpha = 0.3f)
                                    )
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val updatedRule = AppFilterRule(
                        appPackage = packageName,
                        mode = selectedMode,
                        chatNames = chatNamesList.toSet()
                    )
                    onSaveRule(updatedRule)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryIndigo,
                    contentColor = LocalAituColors.current.onPrimary
                ),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("L\u01B0u C\u1EA5u H\u00ECnh", fontWeight = FontWeight.Bold, color = LocalAituColors.current.onPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy", color = TextSecondaryDark)
            }
        }
    )
}

@Composable
internal fun ApiDebugConsoleDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val logs by ApiDebugLogManager.logsFlow.collectAsState()
    val preferences = remember { UserPreferences.getInstance(context) }
    val keyPool by preferences.keyPoolFlow.collectAsState()

    var isRunningPingTest by remember { mutableStateOf(false) }
    var pingTestResult by remember { mutableStateOf<String?>(null) }
    var expandedLogId by remember { mutableStateOf<String?>(null) }

    val dbgPalette = LocalAituColors.current
    val isPixelDbg = !dbgPalette.isCustomWallpaper && dbgPalette.preset == AppThemePreset.PIXEL_NATURE
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = aituThemeShape(isPixelDbg, 20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 680.dp)
            .then(
                if (isPixelDbg) {
                    Modifier.pixelPanelFrame(accentColor = AccentCyan, cornerRadiusDp = 4.dp, subtle = true)
                } else {
                    Modifier
                }
            ),
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🛠️", fontSize = 20.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Bảng Debug API Hệ Thống",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimaryDark
                        )
                        Text(
                            text = "Dành cho nhà phát triển kiểm tra lỗi & phản hồi thô",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondaryDark,
                            fontSize = 10.5.sp
                        )
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    AituVectorIcon(kind = AituIconKind.CLOSE, tint = TextSecondaryDark, size = 16.dp)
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
                // Actions Toolbar: 2x2 grid to avoid button clipping on narrow screens
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                isRunningPingTest = true
                                pingTestResult = null
                                scope.launch {
                                    try {
                                        if (preferences.isManagedCodeMode()) {
                                            val proxyCfg = preferences.getProxyExecutionConfig()
                                            if (proxyCfg == null) {
                                                pingTestResult = "⚠️ Đang chọn Key sẵn nhưng chưa nhập Mã truy cập!"
                                            } else {
                                                val t0 = System.currentTimeMillis()
                                                val quotaRes = ManagedProxyClient().fetchQuota(proxyCfg)
                                                val elapsed = System.currentTimeMillis() - t0
                                                pingTestResult = if (quotaRes.isSuccess) {
                                                    val s = quotaRes.getOrThrow()
                                                    when {
                                                        !s.serviceOpen -> "✗ Dịch vụ Key sẵn đang đóng (${elapsed}ms): ${s.lockMessage}"
                                                        !s.accessCodeValid -> "✗ Mã truy cập không hợp lệ (${elapsed}ms)"
                                                        else -> "✓ Ping Key sẵn thành công (${elapsed}ms)\nCòn ${s.remaining}/${s.limit} lượt • Làm mới ${s.resetAt}"
                                                    }
                                                } else {
                                                    "✗ Ping Key sẵn thất bại (${elapsed}ms): ${quotaRes.exceptionOrNull()?.message}"
                                                }
                                            }
                                        } else {
                                            val client = UniversalAiClient()
                                            val activeKeys = keyPool.filter { it.isEnabled && it.rawKey.isNotBlank() }
                                            if (activeKeys.isEmpty()) {
                                                pingTestResult = "⚠️ Chưa có API Key nào được kích hoạt trong cài đặt!"
                                            } else {
                                                val testRes = client.testSingleKey(activeKeys.first())
                                                pingTestResult = if (testRes.isSuccess) {
                                                    "✓ Ping thành công [${testRes.config.provider.displayName} - ${testRes.config.modelName}]: ${testRes.latencyMs}ms\nPhản hồi: ${testRes.responsePreview}"
                                                } else {
                                                    "✗ Ping thất bại [${testRes.config.provider.displayName} - ${testRes.config.modelName}]: ${testRes.latencyMs}ms\nLỗi: ${testRes.errorMessage}"
                                                }
                                            }
                                        }
                                    } catch (e: Throwable) {
                                        pingTestResult = "Lỗi khi chạy ping test: ${e.message}"
                                    } finally {
                                        isRunningPingTest = false
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            enabled = !isRunningPingTest,
                            shape = aituThemeShape(
                                !LocalAituColors.current.isCustomWallpaper &&
                                    LocalAituColors.current.preset == AppThemePreset.PIXEL_NATURE,
                                8.dp
                            ),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PrimaryIndigo,
                                contentColor = LocalAituColors.current.onPrimary
                            )
                        ) {
                            if (isRunningPingTest) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), color = LocalAituColors.current.onPrimary, strokeWidth = 2.dp)
                            } else {
                                Text(
                                    "⚡ Ping Test",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = LocalAituColors.current.onPrimary,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                try {
                                    val text = ApiDebugLogManager.exportFormattedText()
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "AItu Debug Logs")
                                        putExtra(Intent.EXTRA_TEXT, text)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Chia sẻ nhật ký lỗi AItu"))
                                } catch (_: Exception) {
                                    Toast.makeText(context, "Không tìm thấy ứng dụng để chia sẻ!", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(8.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, AccentCyan.copy(alpha = 0.5f))
                        ) {
                            Text(
                                "📤 Chia sẻ",
                                fontSize = 11.5.sp,
                                color = AccentCyan,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                val text = ApiDebugLogManager.exportFormattedText()
                                clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(text))
                                Toast.makeText(context, "Đã sao chép toàn bộ nhật ký debug vào Clipboard!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(8.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, GlassBorder)
                        ) {
                            Text(
                                "📋 Chép",
                                fontSize = 11.5.sp,
                                color = TextPrimaryDark,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                ApiDebugLogManager.clear()
                                Toast.makeText(context, "Đã xóa sạch nhật ký debug!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(8.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, CardBorder)
                        ) {
                            Text(
                                "🗑️ Xóa",
                                fontSize = 11.5.sp,
                                color = AccentRose,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (pingTestResult != null) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, if (pingTestResult!!.startsWith("✓")) AccentEmerald else AccentRose, RoundedCornerShape(8.dp)),
                        shape = RoundedCornerShape(8.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (pingTestResult!!.startsWith("✓")) AccentEmerald.copy(alpha = 0.12f) else AccentRose.copy(alpha = 0.12f)
                        )
                    ) {
                        Text(
                            text = pingTestResult!!,
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimaryDark,
                            fontSize = 11.sp
                        )
                    }
                }

                // Summary Stats
                val totalCalls = logs.size
                val successCalls = logs.count { it.isSuccess }
                val failedCalls = totalCalls - successCalls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceVariantDark.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Tổng gọi: $totalCalls", fontSize = 11.sp, color = TextSecondaryDark)
                    Text("Thành công: $successCalls", fontSize = 11.sp, color = AccentEmerald, fontWeight = FontWeight.Bold)
                    Text("Lỗi / Thất bại: $failedCalls", fontSize = 11.sp, color = if (failedCalls > 0) AccentRose else TextSecondaryDark, fontWeight = FontWeight.Bold)
                }

                // Logs List
                if (logs.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Chưa có lượt gọi API nào được ghi lại.\nHãy bấm '⚡ Ping Test API' ở trên để kiểm tra kết nối ngay!",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondaryDark,
                            fontSize = 11.5.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                } else {
                    logs.forEach { log ->
                        val isExpanded = expandedLogId == log.id
                        val badgeColor = when {
                            log.isSuccess -> AccentEmerald
                            log.httpCode == 429 -> AccentAmber
                            log.httpCode == 401 || log.httpCode == 403 -> AccentRose
                            else -> Color(0xFFEF4444)
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, badgeColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                .clickable { expandedLogId = if (isExpanded) null else log.id },
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = GlassSurfaceInner)
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f, fill = false),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .background(badgeColor.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                                                .border(0.8.dp, badgeColor.copy(alpha = 0.4f), RoundedCornerShape(4.dp))
                                                .padding(horizontal = 5.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = log.httpCode?.let { "HTTP $it" } ?: if (log.isSuccess) "OK" else "LỖI",
                                                color = badgeColor,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "${log.provider} • ${log.model}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimaryDark,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${log.durationMs}ms | ${log.formattedTime}",
                                        fontSize = 10.sp,
                                        color = TextSecondaryDark,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }

                                if (!log.isSuccess && !log.errorMessage.isNullOrBlank()) {
                                    Text(
                                        text = log.errorMessage,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AccentRose,
                                        fontSize = 11.sp,
                                        maxLines = if (isExpanded) Int.MAX_VALUE else 2
                                    )
                                }
                                if (log.rawResponseSnippet.isNotBlank() && (isExpanded || log.isSuccess || log.errorMessage.isNullOrBlank())) {
                                    Text(
                                        text = log.rawResponseSnippet,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondaryDark,
                                        fontSize = 10.5.sp,
                                        maxLines = if (isExpanded) Int.MAX_VALUE else 2
                                    )
                                }

                                if (isExpanded) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    HorizontalDivider(color = GlassBorderSubtle, thickness = 0.6.dp)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Endpoint: ${log.endpoint}",
                                            fontSize = 10.sp,
                                            color = AccentCyan,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = {
                                                val fullDetail = buildString {
                                                    appendLine("${log.provider} • ${log.model} | HTTP ${log.httpCode ?: "N/A"} | ${log.durationMs}ms")
                                                    if (!log.errorMessage.isNullOrBlank()) {
                                                        appendLine("ERROR: ${ApiDebugLogManager.redactSecrets(log.errorMessage)}")
                                                    }
                                                    if (log.promptPreview.isNotBlank()) {
                                                        appendLine("=== PROMPT ===")
                                                        appendLine(ApiDebugLogManager.redactSecrets(log.promptPreview))
                                                    }
                                                    if (log.rawResponseSnippet.isNotBlank()) {
                                                        appendLine("=== RAW RESPONSE ===")
                                                        appendLine(ApiDebugLogManager.redactSecrets(log.rawResponseSnippet))
                                                    }
                                                }.trim()
                                                clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(fullDetail))
                                                Toast.makeText(context, "Đã sao chép log chi tiết!", Toast.LENGTH_SHORT).show()
                                            },
                                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            modifier = Modifier.height(26.dp)
                                        ) {
                                            Text("Sao chép", fontSize = 10.sp, color = AccentCyan, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    if (log.promptPreview.isNotBlank()) {
                                        Text(
                                            text = "Prompt: ${log.promptPreview}",
                                            fontSize = 10.sp,
                                            color = TextSecondaryDark
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Đóng", color = AccentCyan, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = SurfaceDark
    )
}

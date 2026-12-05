package com.csorca.orcaaitu.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Psychology
import com.csorca.orcaaitu.domain.prompt.AiLanguage
import com.csorca.orcaaitu.ui.locale.AppLanguage
import com.csorca.orcaaitu.ui.locale.LocalAppStrings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.csorca.orcaaitu.data.remote.AiKeySourceMode
import com.csorca.orcaaitu.data.remote.ApiKeyConfig
import com.csorca.orcaaitu.data.remote.KeyTestReport
import com.csorca.orcaaitu.data.remote.ProxyQuotaSnapshot
import com.csorca.orcaaitu.domain.prompt.PromptPersona
import com.csorca.orcaaitu.ui.components.AituIconKind
import com.csorca.orcaaitu.ui.components.AituVectorIcon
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
import com.csorca.orcaaitu.ui.theme.LocalAituColors
import com.csorca.orcaaitu.ui.theme.PrimaryIndigo
import com.csorca.orcaaitu.ui.theme.SurfaceDark
import com.csorca.orcaaitu.ui.theme.SurfaceVariantDark
import com.csorca.orcaaitu.ui.theme.TextMutedDark
import com.csorca.orcaaitu.ui.theme.TextPrimaryDark
import com.csorca.orcaaitu.ui.theme.TextSecondaryDark

@Composable
internal fun AiKeyConfigurationSection(
    aiSourceMode: AiKeySourceMode,
    isEnUi: Boolean,
    onSelectMode: (AiKeySourceMode) -> Unit,
    savedAccessCode: String,
    proxyQuota: ProxyQuotaSnapshot?,
    isCheckingCode: Boolean,
    onVerifyAndSaveCode: (String) -> Unit,
    onClearCode: () -> Unit,
    keyPool: List<ApiKeyConfig>,
    isCheckingKeys: Boolean,
    onToggleKey: (String, Boolean) -> Unit,
    onDeleteKey: (String) -> Unit,
    onEditKeyModel: (ApiKeyConfig) -> Unit,
    onAddKey: (String, String) -> Boolean,
    onTestAllKeys: () -> Unit
) {
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 2-Option AI Source Selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .aituThemedPanel(
                    isPixelNature = isPixelNature,
                    fillColor = SurfaceVariantDark.copy(alpha = 0.45f),
                    borderColor = GlassBorder,
                    accentColor = PrimaryIndigo,
                    cornerRadiusDp = 12.dp,
                    subtle = true
                )
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AiModeChip(
                label = if (isEnUi) "Own Key (BYOK)" else "Tự nhập Key riêng",
                selected = aiSourceMode == AiKeySourceMode.CUSTOM_KEYS,
                onClick = { onSelectMode(AiKeySourceMode.CUSTOM_KEYS) },
                modifier = Modifier.weight(1f)
            )
            AiModeChip(
                label = if (isEnUi) "Preset Key (Code)" else "Key sẵn (Cần Code)",
                selected = aiSourceMode == AiKeySourceMode.MANAGED_CODE,
                onClick = { onSelectMode(AiKeySourceMode.MANAGED_CODE) },
                modifier = Modifier.weight(1f)
            )
        }

        if (aiSourceMode == AiKeySourceMode.CUSTOM_KEYS) {
            MultiKeyPoolSection(
                keyPool = keyPool,
                isCheckingKeys = isCheckingKeys,
                onToggleKey = onToggleKey,
                onDeleteKey = onDeleteKey,
                onEditKeyModel = onEditKeyModel,
                onAddKey = onAddKey,
                onTestAllKeys = onTestAllKeys
            )
        } else {
            ManagedCodeKeyPanel(
                isEnUi = isEnUi,
                savedAccessCode = savedAccessCode,
                proxyQuota = proxyQuota,
                isCheckingCode = isCheckingCode,
                onVerifyAndSaveCode = onVerifyAndSaveCode,
                onClearCode = onClearCode
            )
        }
    }
}

@Composable
private fun AiModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    Box(
        modifier = modifier
            .aituThemedPanel(
                isPixelNature = isPixelNature && selected,
                fillColor = if (selected) PrimaryIndigo.copy(alpha = 0.22f) else Color.Transparent,
                borderColor = if (selected) PrimaryIndigo.copy(alpha = 0.65f) else Color.Transparent,
                accentColor = PrimaryIndigo,
                cornerRadiusDp = 9.dp,
                subtle = false
            )
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp, horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) AccentCyan else TextSecondaryDark,
            maxLines = 1
        )
    }
}

@Composable
private fun ManagedCodeKeyPanel(
    isEnUi: Boolean,
    savedAccessCode: String,
    proxyQuota: ProxyQuotaSnapshot?,
    isCheckingCode: Boolean,
    onVerifyAndSaveCode: (String) -> Unit,
    onClearCode: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    var codeInput by remember(savedAccessCode) { mutableStateOf(savedAccessCode) }
    var isCodeVisible by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Status Card
        val (statusText, statusColor) = when {
            isCheckingCode -> (if (isEnUi) "Checking access code with server..." else "Đang kiểm tra mã với máy chủ...") to AccentCyan
            savedAccessCode.isBlank() -> (if (isEnUi) "No access code entered yet." else "Chưa nhập mã truy cập.") to TextMutedDark
            proxyQuota == null -> (if (isEnUi) "Code saved. Tap 'Verify & Activate' to check quota." else "Đã lưu mã. Bấm 'Kích hoạt & Kiểm tra' để xác thực.") to AccentCyan
            !proxyQuota.serviceOpen -> proxyQuota.lockMessage.ifBlank {
                if (isEnUi) "Managed service is currently paused." else "Hệ thống Key sẵn đang tạm đóng."
            } to AccentRose
            !proxyQuota.accessCodeValid -> (if (isEnUi) "Invalid or expired access code." else "Mã truy cập chưa đúng hoặc đã hết hiệu lực.") to AccentRose
            else -> {
                val msg = if (isEnUi) {
                    "Active • ${proxyQuota.remaining}/${proxyQuota.limit} turns left today (Resets ${proxyQuota.resetAt})"
                } else {
                    "Đang hoạt động • Còn ${proxyQuota.remaining}/${proxyQuota.limit} lượt hôm nay (Làm mới ${proxyQuota.resetAt})"
                }
                msg to AccentEmerald
            }
        }

        val palette = LocalAituColors.current
        val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aituThemedPanel(
                    isPixelNature = isPixelNature,
                    fillColor = statusColor.copy(alpha = 0.1f),
                    borderColor = statusColor.copy(alpha = 0.35f),
                    accentColor = statusColor,
                    cornerRadiusDp = 10.dp,
                    subtle = true
                )
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                color = statusColor,
                fontWeight = FontWeight.SemiBold
            )
        }

        OutlinedTextField(
            value = codeInput,
            onValueChange = { codeInput = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(if (isEnUi) "Access Code" else "Nhập Mã truy cập (Code)") },
            placeholder = { Text("ORCA2026...") },
            singleLine = true,
            visualTransformation = if (isCodeVisible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    if (codeInput.isNotBlank() && !isCheckingCode) {
                        onVerifyAndSaveCode(codeInput)
                    }
                }
            ),
            trailingIcon = {
                IconButton(onClick = { isCodeVisible = !isCodeVisible }) {
                    Icon(
                        imageVector = if (isCodeVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = null,
                        tint = TextSecondaryDark
                    )
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = PrimaryIndigo,
                unfocusedBorderColor = CardBorder,
                focusedTextColor = TextPrimaryDark,
                unfocusedTextColor = TextPrimaryDark
            )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    focusManager.clearFocus()
                    onVerifyAndSaveCode(codeInput)
                },
                modifier = Modifier
                    .weight(1f)
                    .aituButtonFrame(isPixelNature, PrimaryIndigo),
                enabled = codeInput.isNotBlank() && !isCheckingCode,
                shape = aituThemeShape(isPixelNature, 10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryIndigo,
                    contentColor = LocalAituColors.current.onPrimary
                )
            ) {
                if (isCheckingCode) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = LocalAituColors.current.onPrimary)
                } else {
                    AituVectorIcon(kind = AituIconKind.CHECK, tint = LocalAituColors.current.onPrimary, size = 16.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isEnUi) "Verify & Activate" else "Kích hoạt & Kiểm tra",
                        color = LocalAituColors.current.onPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (savedAccessCode.isNotBlank()) {
                OutlinedButton(
                    onClick = {
                        codeInput = ""
                        focusManager.clearFocus()
                        onClearCode()
                    },
                    enabled = !isCheckingCode,
                    modifier = Modifier.aituButtonFrame(isPixelNature, AccentRose, subtle = true),
                    shape = aituThemeShape(isPixelNature, 10.dp),
                    border = if (isPixelNature) null else BorderStroke(1.dp, AccentRose.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentRose)
                ) {
                    Text(
                        text = if (isEnUi) "Clear" else "Xoá mã",
                        color = AccentRose,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Text(
            text = if (isEnUi) {
                "Note: Trial Preset Key routes requests through third-party free AI endpoints (messages automatically mask PII). Choose 'Own Key (BYOK)' for strict personal control."
            } else {
                "Lưu ý: Key sẵn dùng thử định tuyến qua các mô hình AI miễn phí của bên thứ ba (tin nhắn đã được tự động che PII). Nếu cần riêng tư tối đa, hãy chọn 'Tự nhập Key riêng'."
            },
            style = MaterialTheme.typography.labelSmall,
            color = TextMutedDark,
            fontSize = 11.sp,
            lineHeight = 15.sp
        )
    }
}

@Composable
internal fun MultiKeyPoolSection(
    keyPool: List<ApiKeyConfig>,
    isCheckingKeys: Boolean,
    onToggleKey: (String, Boolean) -> Unit,
    onDeleteKey: (String) -> Unit,
    onEditKeyModel: (ApiKeyConfig) -> Unit,
    onAddKey: (String, String) -> Boolean,
    onTestAllKeys: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    var inputKey by remember { mutableStateOf("") }
    var isKeyVisible by remember { mutableStateOf(false) }

    val detectedConfig = remember(inputKey) {
        if (inputKey.isNotBlank()) ApiKeyConfig.fromRawKey(inputKey) else null
    }

    var selectedModel by remember(detectedConfig) {
        mutableStateOf(detectedConfig?.modelName ?: "")
    }
    var isModelMenuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Tự nhận diện nhà cung cấp & tự chuyển Key dự phòng khi quá tải.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondaryDark
        )

            // List of Configured Keys
            if (keyPool.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    keyPool.forEachIndexed { index, config ->
                        KeyItemRow(
                            index = index + 1,
                            config = config,
                            onToggle = { onToggleKey(config.id, it) },
                            onDelete = { onDeleteKey(config.id) },
                            onLongClick = { onEditKeyModel(config) }
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SurfaceVariantDark.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Chưa có Key nào. Dán API Key bên dưới để thêm.",
                        color = TextMutedDark,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Input Field for new Key (Only this section recomposes while typing)
            OutlinedTextField(
                value = inputKey,
                onValueChange = { inputKey = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Dán API Key (Gemini, Groq, DeepSeek, v.v.)") },
                placeholder = { Text("AIzaSy... hoặc gsk_... hoặc sk-...") },
                singleLine = true,
                visualTransformation = if (isKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                trailingIcon = {
                    IconButton(onClick = { isKeyVisible = !isKeyVisible }) {
                        Icon(
                            imageVector = if (isKeyVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = null,
                            tint = TextSecondaryDark
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PrimaryIndigo,
                    unfocusedBorderColor = CardBorder,
                    focusedTextColor = TextPrimaryDark,
                    unfocusedTextColor = TextPrimaryDark
                )
            )

            // Detected Provider & Model Selector
            if (detectedConfig != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Nhà cung cấp: ",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondaryDark
                        )
                        Box(
                            modifier = Modifier
                                .background(PrimaryIndigo.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = detectedConfig.provider.displayName,
                                color = AccentCyan,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Model Selector Dropdown
                    Box {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SurfaceVariantDark.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                .border(1.dp, CardBorder, RoundedCornerShape(8.dp))
                                .clickable { isModelMenuExpanded = true }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Model kích hoạt:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMutedDark,
                                    fontSize = 10.sp
                                )
                                Text(
                                    text = selectedModel.ifBlank { detectedConfig.modelName },
                                    color = AccentEmerald,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = null,
                                tint = TextSecondaryDark
                            )
                        }

                        DropdownMenu(
                            expanded = isModelMenuExpanded,
                            onDismissRequest = { isModelMenuExpanded = false },
                            modifier = Modifier
                                .background(SurfaceDark)
                                .border(1.dp, CardBorder, RoundedCornerShape(8.dp))
                        ) {
                            detectedConfig.provider.supportedModels.forEach { modelOption ->
                                DropdownMenuItem(
                                    text = { Text(modelOption, color = TextPrimaryDark) },
                                    onClick = {
                                        selectedModel = modelOption
                                        isModelMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Action Buttons
            val btnPalette = LocalAituColors.current
            val isPixelNatureBtn = !btnPalette.isCustomWallpaper && btnPalette.preset == AppThemePreset.PIXEL_NATURE
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (inputKey.isBlank()) return@Button
                        val model = if (detectedConfig != null && selectedModel.isNotBlank()) selectedModel else detectedConfig?.modelName ?: ""
                        val success = onAddKey(inputKey, model)
                        if (success) {
                            inputKey = ""
                            focusManager.clearFocus()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .aituButtonFrame(isPixelNatureBtn, PrimaryIndigo),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryIndigo,
                        contentColor = LocalAituColors.current.onPrimary
                    ),
                    shape = aituThemeShape(isPixelNatureBtn, 10.dp)
                ) {
                    AituVectorIcon(kind = AituIconKind.PLUS, tint = LocalAituColors.current.onPrimary, size = 16.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Th\u00EAm Key", color = LocalAituColors.current.onPrimary, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onTestAllKeys,
                    modifier = Modifier
                        .weight(1f)
                        .aituButtonFrame(isPixelNatureBtn, AccentCyan, subtle = true),
                    shape = aituThemeShape(isPixelNatureBtn, 10.dp),
                    enabled = !isCheckingKeys,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentCyan),
                    border = if (isPixelNatureBtn) null else BorderStroke(1.dp, AccentCyan.copy(alpha = 0.6f))
                ) {
                    if (isCheckingKeys) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = AccentCyan)
                    } else {
                        AituVectorIcon(kind = AituIconKind.SEND_ARROW, tint = AccentCyan, size = 16.dp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ki\u1EC3m Tra T\u1EA5t C\u1EA3", color = AccentCyan, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

@Composable
internal fun PersonaStyleSection(
    currentPersona: PromptPersona,
    onSelectPersona: (PromptPersona) -> Unit
) {
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isPixelNature) {
                    Modifier.pixelPanelFrame(accentColor = palette.emerald, cornerRadiusDp = 16.dp)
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .background(AccentEmerald.copy(alpha = 0.2f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🎭", fontSize = 12.sp)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Phong Cách Văn Phong Trợ Lý AI",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimaryDark
                )
            }

            Text(
                text = "Chọn giọng điệu tóm tắt phù hợp với bạn. Trợ lý sẽ điều chỉnh cách nhắc nhở nhẹ nhàng, không gây áp lực.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondaryDark
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PromptPersona.entries.forEach { persona ->
                    val isSelected = persona == currentPersona
                    val borderColor = if (isSelected) PrimaryIndigo else CardBorder
                    val bgColor = if (isSelected) PrimaryIndigo.copy(alpha = 0.15f) else SurfaceVariantDark.copy(alpha = 0.35f)

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (isPixelNature) {
                                    Modifier.pixelPanelFrame(
                                        accentColor = if (isSelected) PrimaryIndigo else palette.emerald,
                                        cornerRadiusDp = 12.dp,
                                        subtle = !isSelected
                                    )
                                } else {
                                    Modifier.border(if (isSelected) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(12.dp))
                                }
                            )
                            .clickable { onSelectPersona(persona) },
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = bgColor)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = persona.icon, fontSize = 20.sp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = persona.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) AccentCyan else TextPrimaryDark
                                    )
                                    Text(
                                        text = persona.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondaryDark,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .background(PrimaryIndigo, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                        tint = LocalAituColors.current.onPrimary,
                                        modifier = Modifier.size(14.dp)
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
internal fun FixedContextSection(
    customFixedContext: String,
    onSaveContext: (String) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    var fixedContextInput by remember(customFixedContext) { mutableStateOf(customFixedContext) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isPixelNature) {
                    Modifier.pixelPanelFrame(accentColor = palette.accent, cornerRadiusDp = 16.dp)
                } else {
                    Modifier.border(1.dp, GlassBorder, RoundedCornerShape(16.dp))
                }
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = GlassSurfaceDark)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .background(AccentCyan.copy(alpha = 0.2f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("📌", fontSize = 12.sp)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Bối Cảnh & Thông Tin Cố Định Của Bạn",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimaryDark
                )
            }

            Text(
                text = "Thông tin này được đính kèm tự động vào mỗi lệnh AI (chức danh, phong cách làm việc, khách VIP, quy tắc cá nhân...)",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondaryDark
            )

            OutlinedTextField(
                value = fixedContextInput,
                onValueChange = { fixedContextInput = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                maxLines = 6,
                placeholder = {
                    Text(
                        "Ví dụ: Tôi là Giám đốc công ty. Các khách VIP cần chú ý cao nhất là anh Hải (0901...) và chị Mai. Báo cáo cần ngắn gọn, trực diện, không dài dòng.",
                        fontSize = 13.sp,
                        color = TextMutedDark
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PrimaryIndigo,
                    unfocusedBorderColor = CardBorder,
                    focusedTextColor = TextPrimaryDark,
                    unfocusedTextColor = TextPrimaryDark
                ),
                shape = RoundedCornerShape(10.dp)
            )

            Button(
                onClick = {
                    onSaveContext(fixedContextInput)
                    focusManager.clearFocus()
                },
                modifier = Modifier
                    .align(Alignment.End)
                    .aituButtonFrame(isPixelNature, PrimaryIndigo),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryIndigo,
                    contentColor = LocalAituColors.current.onPrimary
                ),
                shape = aituThemeShape(isPixelNature, 8.dp)
            ) {
                AituVectorIcon(kind = AituIconKind.CHECK, tint = LocalAituColors.current.onPrimary, size = 16.dp)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Lưu Bối Cảnh", fontSize = 13.sp, color = LocalAituColors.current.onPrimary, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun LanguageConfigSection(
    appLanguage: AppLanguage,
    aiLanguage: AiLanguage,
    onAppLanguageChange: (AppLanguage) -> Unit,
    onAiLanguageChange: (AiLanguage) -> Unit
) {
    val strings = LocalAppStrings.current
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. UI Language Selection
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AituVectorIcon(
                    kind = AituIconKind.LANGUAGE,
                    tint = AccentCyan,
                    size = 16.dp
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = strings.labelUiLanguage,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimaryDark
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Vietnamese Pill
                val isViSelected = appLanguage == AppLanguage.VIETNAMESE
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .aituThemedPanel(
                            isPixelNature = isPixelNature,
                            fillColor = if (isViSelected) PrimaryIndigo.copy(alpha = 0.2f) else SurfaceDark,
                            borderColor = if (isViSelected) AccentCyan else CardBorder,
                            accentColor = AccentCyan,
                            cornerRadiusDp = 10.dp,
                            subtle = !isViSelected
                        )
                        .clickable { onAppLanguageChange(AppLanguage.VIETNAMESE) },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("🇻🇳 ", fontSize = 16.sp)
                        Text(
                            text = "Tiếng Việt",
                            color = if (isViSelected) AccentCyan else TextPrimaryDark,
                            fontWeight = if (isViSelected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 13.sp
                        )
                    }
                }

                // English Pill
                val isEnSelected = appLanguage == AppLanguage.ENGLISH
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .aituThemedPanel(
                            isPixelNature = isPixelNature,
                            fillColor = if (isEnSelected) PrimaryIndigo.copy(alpha = 0.2f) else SurfaceDark,
                            borderColor = if (isEnSelected) AccentCyan else CardBorder,
                            accentColor = AccentCyan,
                            cornerRadiusDp = 10.dp,
                            subtle = !isEnSelected
                        )
                        .clickable { onAppLanguageChange(AppLanguage.ENGLISH) },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("🇬🇧 ", fontSize = 16.sp)
                        Text(
                            text = "English",
                            color = if (isEnSelected) AccentCyan else TextPrimaryDark,
                            fontWeight = if (isEnSelected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = GlassBorderSubtle)

        // 2. AI Output & Prompt Language Selection
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AituVectorIcon(
                    kind = AituIconKind.BRAIN,
                    tint = Color(0xFF8B5CF6),
                    size = 16.dp
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = strings.labelAiLanguage,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimaryDark
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark, RoundedCornerShape(10.dp))
                    .border(1.dp, CardBorder, RoundedCornerShape(10.dp))
                    .padding(vertical = 4.dp)
            ) {
                AiLanguage.entries.forEach { option ->
                    val isSelected = aiLanguage == option
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAiLanguageChange(option) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { onAiLanguageChange(option) },
                            colors = RadioButtonDefaults.colors(
                                selectedColor = AccentCyan,
                                unselectedColor = TextMutedDark
                            )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        val flag = when (option) {
                            AiLanguage.AUTO -> "🔄"
                            AiLanguage.VIETNAMESE -> "🇻🇳"
                            AiLanguage.ENGLISH -> "🇬🇧"
                        }
                        Text(
                            text = "$flag ${option.getDisplayName(appLanguage)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) AccentCyan else TextPrimaryDark,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun KeyReportItem(report: KeyTestReport) {
    val borderColor = if (report.isSuccess) AccentEmerald.copy(alpha = 0.5f) else AccentRose.copy(alpha = 0.5f)
    val bgColor = if (report.isSuccess) AccentEmerald.copy(alpha = 0.08f) else AccentRose.copy(alpha = 0.08f)
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isPixelNature) {
                    Modifier.pixelPanelFrame(
                        accentColor = if (report.isSuccess) AccentEmerald else AccentRose,
                        cornerRadiusDp = 10.dp,
                        subtle = true
                    )
                } else {
                    Modifier.border(1.dp, borderColor, RoundedCornerShape(10.dp))
                }
            ),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${report.config.provider.displayName} • ${report.config.modelName}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimaryDark
                )
                Text(
                    text = "${report.latencyMs}ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMutedDark
                )
            }

            Text(
                text = "Key: ${report.config.maskedKey}",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondaryDark
            )

            if (report.isSuccess) {
                Text(
                    text = "✅ Phản hồi: ${report.responsePreview.ifBlank { "OK" }}",
                    color = AccentEmerald,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
            } else {
                Text(
                    text = "❌ Lỗi: ${report.errorMessage}",
                    color = AccentRose,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeyItemRow(
    index: Int,
    config: ApiKeyConfig,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onLongClick: () -> Unit
) {
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .aituThemedPanel(
                isPixelNature = isPixelNature,
                fillColor = GlassSurfaceDark,
                borderColor = GlassBorderSubtle,
                accentColor = PrimaryIndigo,
                cornerRadiusDp = 10.dp,
                subtle = true
            )
            .combinedClickable(
                onClick = onLongClick,
                onLongClick = onLongClick
            )
            .padding(10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .background(PrimaryIndigo, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$index",
                        color = LocalAituColors.current.onPrimary,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = config.provider.displayName,
                    color = AccentCyan,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "${config.modelName} • ${config.maskedKey}",
                color = AccentEmerald,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Switch(
                checked = config.isEnabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = LocalAituColors.current.onPrimary,
                    checkedTrackColor = PrimaryIndigo
                )
            )
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Xóa Key",
                    tint = AccentRose.copy(alpha = 0.8f)
                )
            }
        }
    }
}

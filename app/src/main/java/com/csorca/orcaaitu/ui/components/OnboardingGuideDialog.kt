package com.csorca.orcaaitu.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.csorca.orcaaitu.R
import com.csorca.orcaaitu.ui.theme.AccentCyan
import com.csorca.orcaaitu.ui.theme.AccentEmerald
import com.csorca.orcaaitu.ui.theme.AccentRose
import com.csorca.orcaaitu.ui.theme.AppThemePreset
import com.csorca.orcaaitu.ui.theme.CardBorder
import com.csorca.orcaaitu.ui.theme.GlassBorderSubtle
import com.csorca.orcaaitu.ui.theme.LocalAituColors
import com.csorca.orcaaitu.ui.theme.PrimaryIndigo
import com.csorca.orcaaitu.ui.theme.SurfaceDark
import com.csorca.orcaaitu.ui.theme.SurfaceVariantDark
import com.csorca.orcaaitu.ui.theme.TextMutedDark
import com.csorca.orcaaitu.ui.theme.TextPrimaryDark
import com.csorca.orcaaitu.ui.theme.TextSecondaryDark
import com.csorca.orcaaitu.ui.components.aituThemeShape
import com.csorca.orcaaitu.ui.components.pixelPanelFrame

/**
 * Detailed, categorized User Guide formatted like Android System Settings (Menu Item + Icon + Expandable Accordion).
 * Collapsed by default so users can tap specifically into the topic they want without being overwhelmed by a wall of text.
 */
@Composable
fun OnboardingGuideDialog(
    initialDontShowAgain: Boolean = false,
    onOpenApiKeySettings: (() -> Unit)? = null,
    onDismiss: (dontShowAgain: Boolean) -> Unit
) {
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    var dontShowAgain by remember { mutableStateOf(initialDontShowAgain) }
    // Keeps track of the currently expanded section index (null = all collapsed)
    var expandedSectionIndex by remember { mutableStateOf<Int?>(0) } // Default expand API Guide

    AlertDialog(
        onDismissRequest = { onDismiss(dontShowAgain) },
        shape = aituThemeShape(isPixelNature, 20.dp),
        containerColor = SurfaceDark,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isPixelNature) {
                    Modifier.pixelPanelFrame(
                        accentColor = palette.primary,
                        cornerRadiusDp = 4.dp,
                        subtle = false
                    )
                } else {
                    Modifier.border(1.dp, CardBorder, RoundedCornerShape(20.dp))
                }
            ),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val logoShape = if (isPixelNature) RoundedCornerShape(4.dp) else CircleShape
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(Color(0xFF181A20), logoShape)
                        .border(1.dp, palette.glassBorder, logoShape),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_aitu_logo),
                        contentDescription = "AItu Logo",
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "Hướng Dẫn Chi Tiết AItu",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimaryDark
                    )
                    Text(
                        text = "Chọn mục bên dưới để xem hướng dẫn từng bước",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondaryDark
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Scrollable List of Settings-like Menu Sections
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Item 1: Kích hoạt AI (Key sẵn & API Key riêng)
                    ExpandableGuideSection(
                        index = 0,
                        isExpanded = expandedSectionIndex == 0,
                        onToggle = { expandedSectionIndex = if (expandedSectionIndex == 0) null else 0 },
                        icon = AituIconKind.KEY,
                        iconBgColor = Color(0xFF0284C7),
                        title = "Kích hoạt AI (Key sẵn & API Key riêng)",
                        subtitle = "Dùng ngay bằng Mã truy cập beta hoặc tự thêm API Key cá nhân"
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            GuideStepCard(
                                title = "⚡ Key sẵn (Cần Code) — Bắt đầu nhanh nhất",
                                steps = listOf(
                                    "Mở Cài đặt ➔ Cấu hình API Key ➔ chọn tab 'Key sẵn (Cần Code)'.",
                                    "Nhập Mã truy cập dùng thử do nhóm phát triển cấp ➔ bấm 'Kích hoạt & Kiểm tra'.",
                                    "Lưu ý quyền riêng tư: chế độ dùng thử định tuyến qua các mô hình AI miễn phí của bên thứ ba (tin nhắn đã được tự động che SĐT, email, STK, CCCD, OTP trước khi gửi). Nếu cần riêng tư tối đa, hãy chọn 'Tự nhập Key riêng'."
                                )
                            )

                            GuideStepCard(
                                title = "1. Google Gemini API (Khuyên dùng khi tự nhập Key - Miễn phí)",
                                steps = listOf(
                                    "Truy cập trang web: aistudio.google.com (trên điện thoại hoặc PC).",
                                    "Đăng nhập bằng tài khoản Google (Gmail) của bạn.",
                                    "Bấm nút 'Get API key' ở góc trên bên trái.",
                                    "Bấm 'Create API key' ➔ Chọn 'Create key in new project'.",
                                    "Bấm 'Copy' đoạn mã bắt đầu bằng: AIzaSy...",
                                    "Mở AItu ➔ Cài đặt ➔ Dán Key vào ô ➔ Bấm 'Thêm Key'!",
                                    "⚡ Mẹo: Google cấp miễn phí 15 lượt gọi/phút, hoàn toàn không tốn tiền. Model khuyên dùng: gemini-3.8-flash hoặc gemini-3.5-flash-lite."
                                )
                            )

                            GuideStepCard(
                                title = "2. Groq Cloud API (Phản hồi siêu tốc ~500 tokens/s)",
                                steps = listOf(
                                    "Truy cập: console.groq.com/keys và đăng nhập.",
                                    "Bấm 'Create API Key' ➔ Đặt tên bất kỳ ➔ Bấm Submit.",
                                    "Copy đoạn mã bắt đầu bằng: gsk_...",
                                    "Dán vào AItu để nhận phân tích tức thì sau 1 giây!"
                                )
                            )

                            GuideStepCard(
                                title = "3. OpenRouter API (Dùng DeepSeek-V3, Claude, GPT)",
                                steps = listOf(
                                    "Truy cập: openrouter.ai/keys và đăng nhập.",
                                    "Bấm tạo Key mới ➔ Copy key dạng: sk-or-...",
                                    "Dán vào AItu để trải nghiệm các mô hình mã nguồn mở hàng đầu."
                                )
                            )

                            GuideStepCard(
                                title = "💡 Mẹo đổi mô hình linh hoạt",
                                steps = listOf(
                                    "Tại danh sách Key trong Cài đặt, bạn chỉ cần nhấn giữ vào Key bất kỳ để đổi sang model khác (ví dụ: gemini-3.8-flash, gemini-3.5-flash-lite, deepseek-flash, llama-3.3-70b-versatile) mà không cần xóa đi nhập lại!"
                                )
                            )
                        }
                    }

                    // Item 2: Bảo mật & Cấp quyền hệ thống (Tương tự mục Bảo mật trong ảnh)
                    ExpandableGuideSection(
                        index = 1,
                        isExpanded = expandedSectionIndex == 1,
                        onToggle = { expandedSectionIndex = if (expandedSectionIndex == 1) null else 1 },
                        icon = AituIconKind.SECURITY,
                        iconBgColor = Color(0xFFEC4899), // Pink icon like in user's screenshot
                        title = "Bảo mật & Cấp quyền hệ thống",
                        subtitle = "Quyền đọc thông báo, tối ưu pin, cửa sổ nổi & tự khởi chạy"
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            GuideStepCard(
                                title = "🔒 Cam kết quyền riêng tư & Bảo mật PII",
                                steps = listOf(
                                    "AItu chạy hoàn toàn cục bộ trên máy bạn (Local-First).",
                                    "Bộ lọc PII Sanitizer tự động che giấu số điện thoại, email, CCCD/CMND, thẻ/STK ngân hàng và mã OTP/mật khẩu trước khi gửi đến AI (đồng thời giữ nguyên địa chỉ giao hàng/họp để không mất thông tin công việc).",
                                    "Tin nhắn thô không lưu trên bất kỳ máy chủ bên ngoài nào."
                                )
                            )

                            GuideStepCard(
                                title = "⚡ Các quyền cần cấp để app chạy ngầm ổn định",
                                steps = listOf(
                                    "0. Android 13–15+ (APK cài ngoài): Nếu công tắc 'Quyền đọc thông báo' bị làm mờ (Cài đặt bị hạn chế), mở Thông tin ứng dụng ➔ bấm ⋮ góc trên phải ➔ chọn 'Cho phép cài đặt bị hạn chế' rồi quay lại bật.",
                                    "1. Quyền đọc thông báo: Cho phép app lắng nghe tin nhắn từ Zalo, Telegram, Messenger.",
                                    "2. Bỏ qua tối ưu hóa pin: Rất quan trọng! Giúp Android không tắt tiến trình ngầm, báo thức và tóm tắt đúng giờ.",
                                    "3. Cửa sổ nổi: Cho phép bong bóng chat hiển thị trên các ứng dụng khác.",
                                    "4. Tự khởi chạy (Autostart - Xiaomi HyperOS, Samsung, Oppo, Vivo): Mở Cài đặt hệ thống ➔ Ứng dụng ➔ AItu ➔ Bật Tự khởi chạy."
                                )
                            )
                        }
                    }

                    // Item 3: Cử chỉ & Bảng điều phối nhiệm vụ
                    ExpandableGuideSection(
                        index = 2,
                        isExpanded = expandedSectionIndex == 2,
                        onToggle = { expandedSectionIndex = if (expandedSectionIndex == 2) null else 2 },
                        icon = AituIconKind.SWIPE,
                        iconBgColor = AccentEmerald,
                        title = "Cử chỉ điều phối nhiệm vụ",
                        subtitle = "Vuốt phải hoàn thành, vuốt trái hủy, bấm nhanh đặt báo thức"
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            GuideStepCard(
                                title = "👉 Thao tác cử chỉ thông minh trên từng thẻ",
                                steps = listOf(
                                    "👉 Vuốt sang PHẢI ➔ Hoàn thành (✓): Thẻ chuyển màu xanh, việc chuyển vào lịch sử đã xong.",
                                    "👈 Vuốt sang TRÁI ➔ Hủy việc (✕): AI tự động ghi nhớ và cấm tiệt việc đề xuất lại việc này trong các ca sau.",
                                    "👆 Chạm nhanh (Single Tap) ➔ Bật/tắt báo thức tức thì theo giờ AI đề xuất (ví dụ: 'Đặt 14:00').",
                                    "⏱️ Nhấn giữ (Long Press) ➔ Xem chi tiết hạn chót, người gửi và hướng dẫn cử chỉ."
                                )
                            )
                        }
                    }

                    // Item 4: Báo thức thông minh & Lịch
                    ExpandableGuideSection(
                        index = 3,
                        isExpanded = expandedSectionIndex == 3,
                        onToggle = { expandedSectionIndex = if (expandedSectionIndex == 3) null else 3 },
                        icon = AituIconKind.ALARM_CLOCK,
                        iconBgColor = PrimaryIndigo,
                        title = "Báo thức thông minh & Lịch",
                        subtitle = "Chuông dồn x1/x2/x3, tự hủy báo thức quá hạn & Google Lịch"
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            GuideStepCard(
                                title = "⏰ Cơ chế báo thức không gây phiền toái",
                                steps = listOf(
                                    "Hẹn giờ trực tiếp qua hệ thống báo thức chuẩn Android, không phụ thuộc vào ứng dụng thứ ba.",
                                    "Chế độ chuông dồn x2, x3 reo liên tiếp cách nhau 5 - 15 phút chống ngủ quên.",
                                    "Báo thức đã qua hoặc bị bạn hủy sẽ tự động được dọn dẹp sạch sẽ, không làm rác ứng dụng Đồng hồ của máy.",
                                    "Các sự kiện dài hạn (>24h) hỗ trợ thêm nhanh vào Google Calendar chỉ với 1 chạm."
                                )
                            )
                        }
                    }

                    // Item 5: Bong bóng chat & Lệnh trực tiếp
                    ExpandableGuideSection(
                        index = 4,
                        isExpanded = expandedSectionIndex == 4,
                        onToggle = { expandedSectionIndex = if (expandedSectionIndex == 4) null else 4 },
                        icon = AituIconKind.CHAT_BUBBLE,
                        iconBgColor = Color(0xFF475569),
                        title = "Bong bóng chat & Lệnh trực tiếp",
                        subtitle = "Thanh nhập lệnh sát cạnh dưới, hỏi đáp AI tức thì"
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            GuideStepCard(
                                title = "💬 Tương tác tiện lợi mọi lúc mọi nơi",
                                steps = listOf(
                                    "Bong bóng chat thu gọn vào góc màn hình khi không dùng.",
                                    "Thanh nhập lệnh đặt sát cạnh dưới cùng màn hình giúp ngón cái gõ phím cực kỳ thuận tiện.",
                                    "Hỏi đáp hoặc ra lệnh trực tiếp: 'Tóm tắt tin nhắn gấp nhất', 'Hôm nay tôi còn việc gì?'",
                                    "Nút 'Mở app ↗' ở góc trên giúp truy cập ngay màn hình ứng dụng đầy đủ."
                                )
                            )
                            GuideStepCard(
                                title = "✨ Dành riêng cho Samsung One UI (Gộp cụm Zalo & MacroDroid)",
                                steps = listOf(
                                    "Vào Cài đặt máy > Thông báo > Cài đặt nâng cao > Thông báo nổi.",
                                    "Tích chọn 'Xem dạng pop-up thông minh' (Smart pop-up view).",
                                    "Nhấn 'Ứng dụng được bao gồm' và bật AItu.",
                                    "Khi có báo cáo AI, AItu sẽ tự động gom chung hàng bóng tròn với Zalo, MacroDroid (có nút +) cực kỳ tiện lợi mà không cần cài thêm gì!"
                                )
                            )
                        }
                    }

                    // Item 6: Hình nền tùy chỉnh & Hiệu ứng 3D Parallax
                    ExpandableGuideSection(
                        index = 5,
                        isExpanded = expandedSectionIndex == 5,
                        onToggle = { expandedSectionIndex = if (expandedSectionIndex == 5) null else 5 },
                        icon = AituIconKind.PHOTO,
                        iconBgColor = Color(0xFFF59E0B),
                        title = "Hình nền cá nhân & 3D Parallax",
                        subtitle = "Trong suốt, mờ Frosted Glass và hiệu ứng con quay 3D"
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            GuideStepCard(
                                title = "🎨 3 Chế độ hiển thị hình nền",
                                steps = listOf(
                                    "1. Trong suốt (Clear): Hiển thị hình nền sắc nét kèm lớp phủ tối dịu mắt.",
                                    "2. Mờ (Blurred): Hiệu ứng kính mờ Frosted Glass sang trọng và tăng độ tương phản chữ.",
                                    "3. Động (Dynamic 3D): Tận dụng cảm biến con quay hồi chuyển, hình nền nghiêng 3D sống động theo tay cầm và tự động quy hồi tâm không lo kịch góc."
                                )
                            )
                        }
                    }

                    // Item 7: Múi giờ, Sao lưu & Khôi phục
                    ExpandableGuideSection(
                        index = 6,
                        isExpanded = expandedSectionIndex == 6,
                        onToggle = { expandedSectionIndex = if (expandedSectionIndex == 6) null else 6 },
                        icon = AituIconKind.SETTINGS,
                        iconBgColor = Color(0xFF38BDF8),
                        title = "Múi giờ & Sao lưu dữ liệu",
                        subtitle = "Cấu hình múi giờ chuẩn xác, xuất file JSON đồng bộ máy khác"
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            GuideStepCard(
                                title = "⚙️ Thiết lập chuyên sâu",
                                steps = listOf(
                                    "Múi giờ: Thiết lập múi giờ (mặc định Asia/Ho_Chi_Minh GMT+7) giúp AI tính đúng hạn chót.",
                                    "Sao lưu: Bấm 'Sao lưu ngay' để xuất toàn bộ danh sách API Key, khung giờ và bối cảnh thành file JSON.",
                                    "Khôi phục: Dán mã JSON đã sao lưu vào điện thoại mới để phục hồi toàn bộ cấu hình chỉ trong 1 giây."
                                )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                // Checkbox: Không hiển thị lại
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { dontShowAgain = !dontShowAgain },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = dontShowAgain,
                        onCheckedChange = { dontShowAgain = it },
                        colors = CheckboxDefaults.colors(
                            checkedColor = PrimaryIndigo,
                            checkmarkColor = LocalAituColors.current.onPrimary,
                            uncheckedColor = TextMutedDark
                        )
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Không tự động hiện lại khi mở ứng dụng",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimaryDark,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        },
        confirmButton = {
            if (onOpenApiKeySettings != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onDismiss(dontShowAgain)
                            onOpenApiKeySettings()
                        },
                        shape = aituThemeShape(isPixelNature, 10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, AccentCyan.copy(alpha = 0.6f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            "Mở Cài đặt AI",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AccentCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = { onDismiss(dontShowAgain) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryIndigo,
                            contentColor = LocalAituColors.current.onPrimary
                        ),
                        shape = aituThemeShape(isPixelNature, 10.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            "Đã Hiểu & Đóng",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = LocalAituColors.current.onPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Button(
                    onClick = { onDismiss(dontShowAgain) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryIndigo,
                        contentColor = LocalAituColors.current.onPrimary
                    ),
                    shape = aituThemeShape(isPixelNature, 10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Đã Hiểu & Đóng", fontWeight = FontWeight.Bold, color = LocalAituColors.current.onPrimary)
                }
            }
        }
    )
}

/**
 * Expandable Settings-like list row: Icon in colored badge, title, subtitle, and rotating chevron.
 * Expands inline only when tapped.
 */
@Composable
private fun ExpandableGuideSection(
    index: Int,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    icon: AituIconKind,
    iconBgColor: Color,
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    val rowShape = aituThemeShape(isPixelNature, 12.dp)
    val iconShape = if (isPixelNature) RoundedCornerShape(4.dp) else CircleShape
    val rotationAngle by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        label = "ChevronRotation"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceVariantDark.copy(alpha = 0.40f), rowShape)
            .border(
                1.dp,
                if (isExpanded) iconBgColor.copy(alpha = 0.45f) else GlassBorderSubtle,
                rowShape
            )
    ) {
        // Menu item row (clickable header)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggle() }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(iconBgColor, iconShape),
                contentAlignment = Alignment.Center
            ) {
                AituVectorIcon(
                    kind = icon,
                    tint = Color.White,
                    active = true,
                    size = 18.dp
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isExpanded) iconBgColor else TextPrimaryDark
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondaryDark,
                    fontSize = 11.sp,
                    maxLines = if (isExpanded) 2 else 1
                )
            }

            AituVectorIcon(
                kind = AituIconKind.EXPAND_MORE,
                tint = if (isExpanded) iconBgColor else TextMutedDark,
                size = 18.dp,
                modifier = Modifier.rotate(rotationAngle)
            )
        }

        // Expanded content section
        AnimatedVisibility(
            visible = isExpanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp, top = 2.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                content()
            }
        }
    }
}

@Composable
private fun GuideStepCard(
    title: String,
    steps: List<String>
) {
    val palette = LocalAituColors.current
    val isPixelNature = !palette.isCustomWallpaper && palette.preset == AppThemePreset.PIXEL_NATURE
    val stepShape = aituThemeShape(isPixelNature, 10.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceDark.copy(alpha = 0.65f), stepShape)
            .border(1.dp, GlassBorderSubtle, stepShape)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = AccentCyan
        )
        steps.forEach { step ->
            Text(
                text = "• $step",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondaryDark,
                lineHeight = 16.sp
            )
        }
    }
}

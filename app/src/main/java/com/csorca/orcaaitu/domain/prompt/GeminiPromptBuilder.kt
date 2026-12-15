package com.csorca.orcaaitu.domain.prompt

import com.csorca.orcaaitu.data.local.NotificationEntity
import com.csorca.orcaaitu.data.local.SmartAlarmEntity
import com.csorca.orcaaitu.domain.assistant.ContextPacker
import com.csorca.orcaaitu.domain.assistant.MessageCoalescer
import com.csorca.orcaaitu.domain.filter.PiiSanitizer
import com.csorca.orcaaitu.ui.locale.AppLanguage
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object GeminiPromptBuilder {

    private val VI_LOCALE = Locale("vi", "VN")
    private val VI_DATE_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEEE, 'ngày' dd/MM/yyyy 'lúc' HH:mm", VI_LOCALE)
    private val EN_DATE_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEEE, MMMM dd, yyyy 'at' HH:mm", Locale.US)

    /**
     * Builds a structured AI prompt supporting dynamic PromptPersonas (Gentle Assistant, Executive Secretary, etc.)
     * Includes real-time timestamp, custom fixed user context, and optional live interactive user instructions.
     * Supports both VIETNAMESE and ENGLISH prompt generation and output language enforcement.
     */
    fun buildSummaryPrompt(
        notifications: List<NotificationEntity>,
        customFixedContext: String = "",
        persona: PromptPersona = PromptPersona.GENTLE_ASSISTANT,
        userQueryOrInstruction: String = "",
        sessionInstruction: String = "",
        previousSummary: String = "",
        activeAlarms: List<SmartAlarmEntity> = emptyList(),
        cancelledTasks: List<SmartAlarmEntity> = emptyList(),
        completedTasks: List<SmartAlarmEntity> = emptyList(),
        timezoneId: String = "Asia/Ho_Chi_Minh",
        autoCompleteOverdue: Boolean = false,
        language: AppLanguage = AppLanguage.VIETNAMESE,
        notesSnippet: String = "",
        contextualMemorySnippet: String = ""
    ): String {
        return if (language == AppLanguage.ENGLISH) {
            buildEnglishPrompt(
                notifications = notifications,
                customFixedContext = customFixedContext,
                persona = persona,
                userQueryOrInstruction = userQueryOrInstruction,
                sessionInstruction = sessionInstruction,
                previousSummary = previousSummary,
                activeAlarms = activeAlarms,
                cancelledTasks = cancelledTasks,
                completedTasks = completedTasks,
                timezoneId = timezoneId,
                autoCompleteOverdue = autoCompleteOverdue,
                notesSnippet = notesSnippet,
                contextualMemorySnippet = contextualMemorySnippet
            )
        } else {
            buildVietnamesePrompt(
                notifications = notifications,
                customFixedContext = customFixedContext,
                persona = persona,
                userQueryOrInstruction = userQueryOrInstruction,
                sessionInstruction = sessionInstruction,
                previousSummary = previousSummary,
                activeAlarms = activeAlarms,
                cancelledTasks = cancelledTasks,
                completedTasks = completedTasks,
                timezoneId = timezoneId,
                autoCompleteOverdue = autoCompleteOverdue,
                notesSnippet = notesSnippet,
                contextualMemorySnippet = contextualMemorySnippet
            )
        }
    }

    private fun buildVietnamesePrompt(
        notifications: List<NotificationEntity>,
        customFixedContext: String,
        persona: PromptPersona,
        userQueryOrInstruction: String,
        sessionInstruction: String,
        previousSummary: String,
        activeAlarms: List<SmartAlarmEntity>,
        cancelledTasks: List<SmartAlarmEntity>,
        completedTasks: List<SmartAlarmEntity>,
        timezoneId: String,
        autoCompleteOverdue: Boolean,
        notesSnippet: String,
        contextualMemorySnippet: String
    ): String {
        val tz = ContextPacker.resolveTimeZone(timezoneId)
        val rawDateStr = ZonedDateTime.now(tz.toZoneId()).format(VI_DATE_FORMATTER)
        val nowFormatted = rawDateStr.replaceFirstChar { if (it.isLowerCase()) it.titlecase(VI_LOCALE) else it.toString() }
        val offsetHours = tz.rawOffset / (3600 * 1000)
        val offsetStr = if (offsetHours >= 0) "+$offsetHours" else "$offsetHours"

        val contentBuilder = StringBuilder()

        // 1. Role & Tone instruction based on Persona
        contentBuilder.append(persona.systemRole).append("\n\n")
        contentBuilder.append("=== NGUYÊN TẮC VĂN PHONG ===\n")
        contentBuilder.append(persona.promptInstructions).append("\n\n")

        // 2. Real-time Anchor & Time Estimation
        contentBuilder.append("=== THỜI GIAN THỰC TẾ & MỐC HẸN ===\n")
        contentBuilder.append("⏰ Thời điểm hiện tại: $nowFormatted (Múi giờ: ${tz.id}, GMT$offsetStr).\n")
        contentBuilder.append("• Đối chiếu mốc thời gian trong tin nhắn với thời điểm hiện tại để tính đúng ngày giờ và ước tính mốc báo thức đề xuất hợp lý.\n")
        contentBuilder.append("• Nếu việc cần làm chưa có giờ cụ thể, hãy ghi 'Hạn: Hôm nay (Chờ chốt giờ)' hoặc giờ ước tính kèm ngày.\n")
        if (autoCompleteOverdue) {
            contentBuilder.append("• [TỰ ĐỘNG HOÀN THÀNH KHI QUÁ HẠN]: Bất kỳ việc nào đã quá hạn so với thời điểm hiện tại thì BẮT BUỘC tự động xếp vào mục [### 🟢 NHIỆM VỤ ĐÃ LÀM (DONE)] với ghi chú '(Tự động hết hạn)'. Tuyệt đối không giữ lại ở mục PHẢI LÀM.\n\n")
        } else {
            contentBuilder.append("• Đối với những việc chưa xong mà đã quá hạn hoặc hoàn thành thụ động theo thời gian: Vẫn giữ lại theo dõi thêm 1 đến 2 phiên sau khi quá hạn, tránh vội vàng xóa bỏ làm trôi việc của người dùng.\n\n")
        }

        // 3. Ngữ cảnh nhiệm vụ dài hạn (Long-term Context & Trạng thái 2 ngày gần nhất)
        val distinctCancelled = cancelledTasks.map { it.taskTitle.trim() }.filter { it.isNotBlank() }.distinct().take(35)
        val distinctCompleted = completedTasks.map { it.taskTitle.trim() }.filter { it.isNotBlank() }.distinct().take(15)
        val hasLongTermData = activeAlarms.isNotEmpty() || distinctCancelled.isNotEmpty() || distinctCompleted.isNotEmpty()

        if (hasLongTermData) {
            contentBuilder.append("=== BỐI CẢNH DÀI HẠN & TRẠNG THÁI NHIỆM VỤ (2 NGÀY GẦN NHẤT) ===\n")
            if (activeAlarms.isNotEmpty()) {
                contentBuilder.append("• Việc đang theo dõi / hẹn giờ:\n")
                for (alarm in activeAlarms.take(15)) {
                    contentBuilder.append("  - ${alarm.taskTitle} | Hạn: ${alarm.targetDateLabel} [ĐANG THEO DÕI]\n")
                }
            }
            if (distinctCancelled.isNotEmpty()) {
                contentBuilder.append("• Việc đã bị người dùng HỦY (trong vòng 2 ngày qua):\n")
                for (title in distinctCancelled) {
                    contentBuilder.append("  - $title [ĐÃ HỦY] -> Người dùng đã hủy, tuyệt đối không tạo lại\n")
                }
            }
            if (distinctCompleted.isNotEmpty()) {
                contentBuilder.append("• Việc đã giải quyết xong:\n")
                for (title in distinctCompleted) {
                    contentBuilder.append("  - $title [ĐÃ HOÀN THÀNH]\n")
                }
            }
            contentBuilder.append("⚡ Bắt buộc tôn trọng các nhãn trên: Việc có nhãn [ĐÃ HỦY] hoặc [ĐÃ HOÀN THÀNH] thì tuyệt đối không xếp vào mục cần làm (To-Do/Planned). Trạng thái [ĐÃ HỦY] và [ĐÃ HOÀN THÀNH] LUÔN có độ ưu tiên cao hơn [TRÍ NHỚ NGỮ CẢNH GẦN ĐÂY] và [BÁO CÁO CA TRƯỚC]: nếu một việc đã hủy hoặc hoàn thành vẫn xuất hiện ở đó (kể cả khác cách diễn đạt), tuyệt đối bỏ qua và không tạo lại sự kiện cũ đó (chỉ tạo mới nếu tin nhắn MỚI phát sinh mốc ngày/giờ mới).\n\n")
        }

        // 7. Custom User Context
        if (customFixedContext.isNotBlank()) {
            contentBuilder.append("=== BỐI CẢNH CỦA NGƯỜI DÙNG ===\n")
            contentBuilder.append(customFixedContext.trim())
            contentBuilder.append("\n\n")
        }

        // 8. Recent Contextual Memory (condensed digest from recent days)
        if (contextualMemorySnippet.isNotBlank()) {
            contentBuilder.append("=== TRÍ NHỚ NGỮ CẢNH GẦN ĐÂY ===\n")
            contentBuilder.append(contextualMemorySnippet.trim().take(1500))
            contentBuilder.append("\n\n")
        }

        // 9. Previous Summary Context
        if (previousSummary.isNotBlank()) {
            val compactPrev = previousSummary.trim().take(3000)
            contentBuilder.append("=== BÁO CÁO CA TRƯỚC (THAM CHIẾU TIẾN ĐỘ) ===\n")
            contentBuilder.append(compactPrev)
            contentBuilder.append("\n⚡ Nối tiếp tiến độ từ ca trước; những việc chưa hoàn thành hoặc quá hạn vẫn duy trì trong danh sách thêm 1-2 phiên theo quy tắc trên.\n\n")
        }

        // 9.1. Notes Snippet (Retrieved from Local Note Repository with Sealed Pointer for private notes)
        if (notesSnippet.isNotBlank()) {
            contentBuilder.append("=== KHO GHI CHÚ LIÊN QUAN (TRÍ NHỚ DÀI HẠN) ===\n")
            contentBuilder.append(notesSnippet.trim())
            contentBuilder.append("\n\n")
            contentBuilder.append("⚡ Hướng dẫn về ghi chú:\n")
            contentBuilder.append("- Bạn có thể sử dụng thông tin từ các ghi chú trên để trả lời người dùng.\n")
            contentBuilder.append("- Để hiển thị thẻ ghi chú trên màn hình, hãy dùng cú pháp lệnh [SHOW_NOTE:id].\n")
            contentBuilder.append("- Để tạo ghi chú mới: [CREATE:tiêu đề|nội dung]. Để thêm vào ghi chú: [APPEND:id|nội dung].\n\n")
        }

        // 10. Session Instruction + Permanent Fixed User Message Section
        if (sessionInstruction.isNotBlank()) {
            contentBuilder.append("=== CHỈ THỊ RIÊNG CỦA PHIÊN ===\n")
            contentBuilder.append(sessionInstruction.trim())
            contentBuilder.append("\n\n")
        }
        val cleanUserQuery = userQueryOrInstruction.trim()
        contentBuilder.append("=== LỜI NHẮN CỦA NGƯỜI DÙNG (NẾU CÓ) ===\n")
        if (cleanUserQuery.isNotEmpty()) {
            contentBuilder.append("$cleanUserQuery\n")
            contentBuilder.append("👉 Trả lời trực tiếp trong [${persona.adviceSectionTitle}], đồng thời VẪN giữ và cập nhật đầy đủ bảng nhiệm vụ ở Phần 2.\n\n")
        } else {
            contentBuilder.append("(Không có)\n\n")
        }

        // 11. Notifications Data
        contentBuilder.append("=== DỮ LIỆU TIN NHẮN (${notifications.size} tin nhắn) ===\n")

        if (notifications.isEmpty()) {
            contentBuilder.append("(Không có tin nhắn mới nào trong ca).\n")
        } else {
            val coalesced = MessageCoalescer.coalesce(
                notifications = notifications,
                assignTicketIds = false,
                sanitizePii = true
            )
            contentBuilder.append(MessageCoalescer.formatForPrompt(coalesced, withTicketIds = false))
            contentBuilder.append("\n\n")
        }

        // 12. CHỈ THỊ TƯ DUY NỘI BỘ (SYSTEM REASONING GUIDELINES)
        contentBuilder.append("\n=== CHỈ THỊ TƯ DUY NỘI BỘ (SYSTEM REASONING GUIDELINES) ===\n")
        contentBuilder.append("Trước khi xuất bản nội dung báo cáo chính thức, bạn BẮT BUỘC phải tư duy logic ngầm theo đúng 5 bước (TUYỆT ĐỐI KHÔNG in ra thẻ nháp hay bước suy luận, chỉ tính toán nội bộ để xuất thẳng kết quả sạch):\n")
        contentBuilder.append("1. Neo thời gian: Xác định NOW là thời điểm nào (dd/MM/yyyy HH:mm). Liệt kê các mốc thời gian tương đối trong tin nhắn (\"mai\", \"chiều nay\", \"15h\") và quy đổi sang mốc thời gian cụ thể.\n")
        contentBuilder.append("2. Lọc ý định & cam kết: Bỏ qua tin rác, tán gẫu. Ưu tiên độ chắc chắn: chỉ ghi nhận việc khi có yêu cầu hoặc cam kết hành động rõ ràng, tránh suy diễn phỏng đoán.\n")
        contentBuilder.append("3. Phân giải mâu thuẫn: Tìm các tin nhắn dời lịch/hủy việc/đính chính; đối chiếu với danh sách việc đã làm/đã hủy để không tạo lặp.\n")
        contentBuilder.append("4. Kiểm toán quá hạn: So sánh hạn của từng việc với NOW. Nếu việc chưa hoàn thành mà đã quá hạn, đánh dấu và giữ lại theo dõi thêm 1-2 phiên theo lệnh người dùng.\n")
        contentBuilder.append("5. Đề xuất báo thức: Tính toán giờ kích hoạt chuông hợp lý (họp/hẹn báo trước 15-30p; việc trong ngày chưa có giờ cụ thể thì ước tính 09:30 hoặc 14:30).\n\n")

        contentBuilder.append("=== QUY TẮC ĐỊNH DẠNG ĐẦU RA BẮT BUỘC (TRỰC TIẾP XUẤT 2 PHẦN) ===\n\n")
        contentBuilder.append("Bạn BẮT BUỘC xuất trực tiếp đúng cấu trúc 2 PHẦN như sau (Tuyệt đối không xuất bất kỳ thẻ nháp, thẻ XML hay lời dẫn thừa thãi nào ngoài 2 phần này):\n\n")

        contentBuilder.append("=== PHẦN 1: ${persona.adviceSectionTitle.uppercase()} & ${persona.noteSectionTitle.uppercase()} ===\n")
        contentBuilder.append("1. [${persona.adviceSectionTitle}]: ${persona.adviceDescription}\n")
        contentBuilder.append("2. [${persona.noteSectionTitle}]: ${persona.noteDescription}\n\n")

        contentBuilder.append("=== PHẦN 2: BẢNG ĐIỀU PHỐI NHIỆM VỤ ===\n")
        contentBuilder.append("QUY TẮC CÚ PHÁP TỪNG DÒNG NHIỆM VỤ (BẮT BUỘC CHUẨN XÁC ĐỂ HỆ THỐNG PARSE MÁY):\n")
        contentBuilder.append("• BẮT BUỘC duy trì ở Phần 2 MỌI nhiệm vụ, lịch học, lịch hẹn còn tồn/chưa hoàn thành từ BÁO CÁO CA TRƯỚC hoặc đã nhắc ở Phần 1 — tuyệt đối không bỏ trống Phần 2 kể cả khi chỉ cập nhật nhẹ hoặc trả lời lời nhắn người dùng.\n")
        contentBuilder.append("• Nếu nhóm nào thật sự không có đầu việc hợp lệ, để trống dưới tiêu đề nhóm — TUYỆT ĐỐI KHÔNG tự viết dòng giả kiểu '- Không có nhiệm vụ... | Nguồn: Hệ thống'.\n")
        contentBuilder.append("• Mỗi nhiệm vụ trên ĐÚNG 1 DÒNG DUY NHẤT bắt đầu bằng '- ' theo cú pháp: - [Tên nhiệm vụ ngắn gọn] | Nguồn: [Tên người gửi ngắn] [#refId] | Hạn: [Thời gian/Giờ đề xuất]\n")
        contentBuilder.append("• Nếu nguồn việc xuất phát từ tin nhắn/hội thoại có mã [#refId] (ví dụ [#z4k9m]), BẮT BUỘC gắn kèm mã [#refId] ngay sau tên Người gửi ở trường Nguồn: (ví dụ: Nguồn: Sếp Hùng [#z4k9m]).\n")
        contentBuilder.append("• Nếu nhiệm vụ do người dùng tự yêu cầu trực tiếp hoặc không bắt nguồn từ tin nhắn hội thoại, để trống/không ghi mã [#refId] (ví dụ: Nguồn: Người dùng).\n")
        contentBuilder.append("• TUYỆT ĐỐI KHÔNG dùng dấu sao in đậm (**) trong tên nhiệm vụ.\n")
        contentBuilder.append("• TUYỆT ĐỐI KHÔNG tự ý ngắt dòng, xuống dòng giữa chừng trong một nhiệm vụ.\n")
        contentBuilder.append("• Bắt buộc dùng đúng 3 nhóm tiêu đề chuẩn sau:\n\n")

        contentBuilder.append("### 🔴 NHIỆM VỤ PHẢI LÀM (TO-DO)\n")
        contentBuilder.append("(Bao gồm việc mới và các việc quá hạn/hoàn thành thụ động được giữ lại theo dõi thêm 1-2 phiên)\n")
        contentBuilder.append("- [Tên nhiệm vụ cần làm] | Nguồn: [Người gửi] [#refId] | Hạn: [Giờ/Ngày đề xuất]\n\n")

        contentBuilder.append("### 🟢 NHIỆM VỤ ĐÃ LÀM (DONE)\n")
        contentBuilder.append("(Chỉ giữ tối đa 1-2 việc quan trọng vừa hoàn tất gần đây có mốc giờ rõ; không liệt kê việc lặt vặt đã xong)\n")
        contentBuilder.append("- [Tên việc quan trọng đã xong] | Nguồn: [Người gửi] [#refId] | Thời gian: [Đã xong lúc HH:mm]\n\n")

        contentBuilder.append("### 🟡 KẾ HOẠCH DỰ KIẾN (PLANNED)\n")
        contentBuilder.append("- [Tên lịch hẹn/kế hoạch tương lai] | Nguồn: [Người gửi] [#refId] | Mục tiêu: [Ngày/Giờ]\n")

        return contentBuilder.toString()
    }

    private fun buildEnglishPrompt(
        notifications: List<NotificationEntity>,
        customFixedContext: String,
        persona: PromptPersona,
        userQueryOrInstruction: String,
        sessionInstruction: String,
        previousSummary: String,
        activeAlarms: List<SmartAlarmEntity>,
        cancelledTasks: List<SmartAlarmEntity>,
        completedTasks: List<SmartAlarmEntity>,
        timezoneId: String,
        autoCompleteOverdue: Boolean,
        notesSnippet: String,
        contextualMemorySnippet: String
    ): String {
        val tz = ContextPacker.resolveTimeZone(timezoneId)
        val nowFormatted = ZonedDateTime.now(tz.toZoneId()).format(EN_DATE_FORMATTER)
        val offsetHours = tz.rawOffset / (3600 * 1000)
        val offsetStr = if (offsetHours >= 0) "+$offsetHours" else "$offsetHours"

        val contentBuilder = StringBuilder()

        // 1. Role & Tone instruction based on Persona
        contentBuilder.append(persona.getSystemRole(AppLanguage.ENGLISH)).append("\n\n")
        contentBuilder.append("=== TONE & REASONING PRINCIPLES ===\n")
        contentBuilder.append(persona.getPromptInstructions(AppLanguage.ENGLISH)).append("\n\n")

        // 2. Real-time Anchor & Time Estimation
        contentBuilder.append("=== REAL-TIME ANCHOR & DEADLINE REASONING ===\n")
        contentBuilder.append("⏰ Current Time: $nowFormatted (Timezone: ${tz.id}, GMT$offsetStr).\n")
        contentBuilder.append("• Correlate relative timestamps in messages with current time to accurately compute target dates and sensible alarm trigger proposals.\n")
        contentBuilder.append("• If an actionable task lacks a specific hour, output 'Due: Today (Pending exact hour)' or sensible estimated time with date.\n")
        if (autoCompleteOverdue) {
            contentBuilder.append("• [AUTO-COMPLETE WHEN OVERDUE]: Any task whose deadline has passed relative to NOW MUST be automatically classified under [### 🟢 COMPLETED TASKS (DONE)] with note '(Auto-expired)'. Never keep it under TO-DO.\n\n")
        } else {
            contentBuilder.append("• For tasks not yet completed that are overdue or passively finished over time: Retain and track them for 1 to 2 more sessions after passing deadline, avoiding premature removal that could cause user to drop tasks.\n\n")
        }

        // 3. Long-term Context & Task Status (Last 2 Days)
        val distinctCancelled = cancelledTasks.map { it.taskTitle.trim() }.filter { it.isNotBlank() }.distinct().take(35)
        val distinctCompleted = completedTasks.map { it.taskTitle.trim() }.filter { it.isNotBlank() }.distinct().take(15)
        val hasLongTermData = activeAlarms.isNotEmpty() || distinctCancelled.isNotEmpty() || distinctCompleted.isNotEmpty()

        if (hasLongTermData) {
            contentBuilder.append("=== LONG-TERM CONTEXT & TASK STATUS (LAST 2 DAYS) ===\n")
            if (activeAlarms.isNotEmpty()) {
                contentBuilder.append("• Tasks currently tracked / scheduled:\n")
                for (alarm in activeAlarms.take(15)) {
                    contentBuilder.append("  - ${alarm.taskTitle} | Due: ${alarm.targetDateLabel} [IN PROGRESS]\n")
                }
            }
            if (distinctCancelled.isNotEmpty()) {
                contentBuilder.append("• Tasks CANCELLED by user (within last 2 days):\n")
                for (title in distinctCancelled) {
                    contentBuilder.append("  - $title [CANCELLED] -> User cancelled this task, DO NOT recreate\n")
                }
            }
            if (distinctCompleted.isNotEmpty()) {
                contentBuilder.append("• Completed tasks:\n")
                for (title in distinctCompleted) {
                    contentBuilder.append("  - $title [COMPLETED]\n")
                }
            }
            contentBuilder.append("⚡ Strictly respect the above labels: Items with [CANCELLED] or [COMPLETED] MUST NOT be placed into To-Do or Planned tasks. [CANCELLED] and [COMPLETED] statuses ALWAYS override [RECENT CONTEXTUAL MEMORY] and [PREVIOUS SHIFT REPORT]: if a cancelled or completed task still appears there (even with different wording), ignore it and never recreate that old occurrence (only create a new task if NEW messages introduce a genuinely new date/time).\n\n")
        }

        // 7. Custom User Context
        if (customFixedContext.isNotBlank()) {
            contentBuilder.append("=== USER CONTEXT ===\n")
            contentBuilder.append(customFixedContext.trim())
            contentBuilder.append("\n\n")
        }

        // 8. Recent Contextual Memory
        if (contextualMemorySnippet.isNotBlank()) {
            contentBuilder.append("=== RECENT CONTEXTUAL MEMORY ===\n")
            contentBuilder.append(contextualMemorySnippet.trim().take(1500))
            contentBuilder.append("\n\n")
        }

        // 9. Previous Summary Context
        if (previousSummary.isNotBlank()) {
            val compactPrev = previousSummary.trim().take(3000)
            contentBuilder.append("=== PREVIOUS SHIFT REPORT (PROGRESS REFERENCE) ===\n")
            contentBuilder.append(compactPrev)
            contentBuilder.append("\n⚡ Continue progress from previous shift; incomplete or overdue tasks should be maintained according to rules above.\n\n")
        }

        // 9.1. Notes Snippet (Retrieved from Local Note Repository with Sealed Pointer for private notes)
        if (notesSnippet.isNotBlank()) {
            contentBuilder.append("=== RELEVANT NOTES REPOSITORY (LONG-TERM MEMORY) ===\n")
            contentBuilder.append(notesSnippet.trim())
            contentBuilder.append("\n\n")
            contentBuilder.append("⚡ Notes Instructions:\n")
            contentBuilder.append("- You can use information from these notes to answer the user.\n")
            contentBuilder.append("- To display a note card on screen, use command syntax [SHOW_NOTE:id].\n")
            contentBuilder.append("- To create a new note: [CREATE:title|content]. To append to a note: [APPEND:id|content].\n\n")
        }

        // 10. Session Instruction + Permanent Fixed User Message Section
        if (sessionInstruction.isNotBlank()) {
            contentBuilder.append("=== SESSION INSTRUCTION ===\n")
            contentBuilder.append(sessionInstruction.trim())
            contentBuilder.append("\n\n")
        }
        val cleanUserQuery = userQueryOrInstruction.trim()
        contentBuilder.append("=== USER MESSAGE (IF ANY) ===\n")
        if (cleanUserQuery.isNotEmpty()) {
            contentBuilder.append("$cleanUserQuery\n")
            contentBuilder.append("👉 Address this directly in [${persona.getAdviceSectionTitle(AppLanguage.ENGLISH)}] while STILL keeping and updating the full Part 2 task board.\n\n")
        } else {
            contentBuilder.append("(None)\n\n")
        }

        // 11. Notifications Data
        contentBuilder.append("=== MESSAGE DATA (${notifications.size} messages) ===\n")

        if (notifications.isEmpty()) {
            contentBuilder.append("(No new messages in this shift).\n")
        } else {
            val coalesced = MessageCoalescer.coalesce(
                notifications = notifications,
                assignTicketIds = false,
                sanitizePii = true
            )
            contentBuilder.append(MessageCoalescer.formatForPrompt(coalesced, withTicketIds = false))
            contentBuilder.append("\n\n")
        }

        // 12. SYSTEM REASONING GUIDELINES (INTERNAL REASONING ONLY - NO SCRATCHPAD TAGS)
        contentBuilder.append("\n=== SYSTEM REASONING GUIDELINES (INTERNAL REASONING ONLY) ===\n")
        contentBuilder.append("Before outputting the official report, you MUST perform logical analysis internally following these 5 steps in English (DO NOT output scratchpad tags or reasoning steps, output directly clean results):\n")
        contentBuilder.append("1. Time Anchor: Determine current time NOW (dd/MM/yyyy HH:mm). Convert relative time expressions (\"tomorrow\", \"this afternoon\", \"3pm\") into concrete dates/times.\n")
        contentBuilder.append("2. Filter Intent & Commitment: Discard spam, OTP codes, social chitchat without action items. Retain only tasks with clear assigners or commitments.\n")
        contentBuilder.append("3. Conflict Resolution: Identify reschedule, cancellation, and correction messages; cross-check with completed and cancelled tasks to prevent duplicate creation.\n")
        contentBuilder.append("4. Overdue Audit: Compare each task's deadline with NOW. If overdue and unfinished, mark and retain for 1-2 sessions or auto-expire per user policy.\n")
        contentBuilder.append("5. Smart Alarm Proposal: Calculate optimal alert triggers (15-30m prior for meetings; estimate 09:30 or 14:30 for open tasks).\n\n")

        contentBuilder.append("=== MANDATORY OUTPUT FORMAT RULES (DIRECT 2-PART OUTPUT) ===\n\n")
        contentBuilder.append("You MUST output directly in the following 2-PART structure (All content must be in ENGLISH, no scratchpad leaks or extra conversational filler):\n\n")

        val adviceTitle = persona.getAdviceSectionTitle(AppLanguage.ENGLISH)
        val noteTitle = persona.getNoteSectionTitle(AppLanguage.ENGLISH)
        contentBuilder.append("=== PART 1: ${adviceTitle.uppercase()} & ${noteTitle.uppercase()} ===\n")
        contentBuilder.append("1. [$adviceTitle]: ${persona.getAdviceDescription(AppLanguage.ENGLISH)}\n")
        contentBuilder.append("2. [$noteTitle]: ${persona.getNoteDescription(AppLanguage.ENGLISH)}\n\n")

        contentBuilder.append("=== PART 2: TASK DISPATCH BOARD ===\n")
        contentBuilder.append("LINE-BY-LINE SYNTAX RULES (CRITICAL FOR PARSER COMPATIBILITY):\n")
        contentBuilder.append("• You MUST retain in Part 2 EVERY unfinished/non-overdue task, class, or event from PREVIOUS SHIFT REPORT or mentioned in Part 1 — never leave Part 2 empty just because there is a user message or casual reply.\n")
        contentBuilder.append("• If a section genuinely has zero valid tasks, leave it empty under its heading — NEVER emit placeholder lines like '- No tasks | Source: System'.\n")
        contentBuilder.append("• Each task MUST be on EXACTLY ONE SINGLE LINE starting with '- ' using syntax: - [Concise task title] | Source: [Sender name] [#refId] | Due: [Proposed time/date]\n")
        contentBuilder.append("• If the task originates from a chat conversation with a [#refId] tag (e.g. [#z4k9m]), you MUST append [#refId] directly after the sender name in the Source field (e.g., Source: Boss [#z4k9m]).\n")
        contentBuilder.append("• If the task was requested directly by the user or has no chat origin, omit the [#refId] tag (e.g., Source: User).\n")
        contentBuilder.append("• NEVER use bold markdown (**) within the task title.\n")
        contentBuilder.append("• NEVER insert line breaks within a single task line.\n")
        contentBuilder.append("• You MUST use these exact 3 section headings:\n\n")

        contentBuilder.append("### 🔴 TO-DO TASKS\n")
        contentBuilder.append("(Includes new actionable tasks and retained overdue/ongoing items)\n")
        contentBuilder.append("- [Task to do] | Source: [Sender] [#refId] | Due: [Proposed time/date]\n\n")

        contentBuilder.append("### 🟢 COMPLETED TASKS (DONE)\n")
        contentBuilder.append("(Keep at most 1-2 important recently finished tasks with timestamps; do not list trivial finished items)\n")
        contentBuilder.append("- [Important finished task] | Source: [Sender] [#refId] | Time: [Completed at HH:mm]\n\n")

        contentBuilder.append("### 🟡 PLANNED TASKS\n")
        contentBuilder.append("- [Upcoming event/future plan] | Source: [Sender] [#refId] | Target: [Date/Time]\n")

        return contentBuilder.toString()
    }
}

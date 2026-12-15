package com.csorca.orcaaitu.domain.prompt

import com.csorca.orcaaitu.data.local.NotificationEntity
import com.csorca.orcaaitu.data.local.SmartAlarmEntity
import com.csorca.orcaaitu.data.local.SmartAlarmStatus
import com.csorca.orcaaitu.worker.DataLifecycleWorker
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiPromptBuilderTest {

    @Test
    fun testBuildSummaryPromptDoesNotContainScratchpadTagsAndHasInternalReasoningGuidelines() {
        val prompt = GeminiPromptBuilder.buildSummaryPrompt(
            notifications = emptyList(),
            customFixedContext = "Bối cảnh kiểm thử",
            persona = PromptPersona.GENTLE_ASSISTANT
        )

        // Khẳng định prompt Vòng 2 hoàn toàn không chứa thẻ nháp
        assertFalse("Prompt không được chứa thẻ mở <scratchpad>", prompt.contains("<scratchpad>"))
        assertFalse("Prompt không được chứa thẻ đóng </scratchpad>", prompt.contains("</scratchpad>"))

        // Khẳng định có chỉ thị tư duy nội bộ và yêu cầu xuất trực tiếp 2 phần
        assertTrue("Prompt phải có Chỉ thị tư duy nội bộ", prompt.contains("CHỈ THỊ TƯ DUY NỘI BỘ (SYSTEM REASONING GUIDELINES)"))
        assertTrue("Prompt phải yêu cầu xuất trực tiếp 2 phần", prompt.contains("TRỰC TIẾP XUẤT 2 PHẦN"))
    }

    @Test
    fun testBuildSummaryPromptInjectsCustomContextAndPersona() {
        val notifications = listOf(
            NotificationEntity(
                id = 1,
                appPackage = "com.zing.zalo",
                appName = "Zalo",
                sender = "Nguyễn Văn A",
                content = "Giao hợp đồng trước 17h nhé"
            )
        )

        val prompt = GeminiPromptBuilder.buildSummaryPrompt(
            notifications = notifications,
            customFixedContext = "Tôi là Giám đốc kinh doanh công ty X",
            persona = PromptPersona.GENTLE_ASSISTANT,
            userQueryOrInstruction = "Tập trung vào đơn hàng lớn",
            previousSummary = "Ca trước đã chốt đơn thành công"
        )

        // Verify that custom context is injected
        assertTrue(prompt.contains("Tôi là Giám đốc kinh doanh công ty X"))

        // Verify persona instructions
        assertTrue(prompt.contains(PromptPersona.GENTLE_ASSISTANT.systemRole))

        // Verify user interactive query
        assertTrue(prompt.contains("Tập trung vào đơn hàng lớn"))

        // Verify reference to previous summary and overdue task retention
        assertTrue(prompt.contains("Ca trước đã chốt đơn thành công"))
        assertTrue(prompt.contains("thêm 1 đến 2 phiên sau khi quá hạn"))

        // Verify notification content
        assertTrue(prompt.contains("Nguyễn Văn A"))
        assertTrue(prompt.contains("Giao hợp đồng trước 17h"))
    }

    @Test
    fun testBuildEnglishSummaryPromptDoesNotContainScratchpadAndHasEnglishGuidelines() {
        val notifications = listOf(
            NotificationEntity(
                id = 2,
                appPackage = "com.google.android.talk",
                appName = "Google Chat",
                sender = "Alice",
                content = "Please submit the quarterly report by 5 PM"
            )
        )

        val prompt = GeminiPromptBuilder.buildSummaryPrompt(
            notifications = notifications,
            customFixedContext = "I am a Product Manager at TechCorp",
            persona = PromptPersona.GENTLE_ASSISTANT,
            language = com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH,
            userQueryOrInstruction = "Focus on urgent deliverables",
            previousSummary = "Previous session had 2 pending tickets",
            notesSnippet = "[MEMORY BANK: User prefers concise bullet points]"
        )

        // Verify no scratchpad tags
        assertFalse("English prompt must not contain <scratchpad>", prompt.contains("<scratchpad>"))
        assertFalse("English prompt must not contain </scratchpad>", prompt.contains("</scratchpad>"))

        // Verify English reasoning guidelines and output format
        assertTrue("English prompt must contain internal reasoning guidelines", prompt.contains("=== SYSTEM REASONING GUIDELINES (INTERNAL REASONING ONLY) ==="))
        assertTrue("English prompt must specify direct 2-part format", prompt.contains("DIRECT 2-PART OUTPUT"))

        // Verify persona English fields
        assertTrue(prompt.contains(PromptPersona.GENTLE_ASSISTANT.getSystemRole(com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH)))

        // Verify injected context, user query, previous summary, memory bank, and notifications
        assertTrue(prompt.contains("I am a Product Manager at TechCorp"))
        assertTrue(prompt.contains("Focus on urgent deliverables"))
        assertTrue(prompt.contains("Previous session had 2 pending tickets"))
        assertTrue(prompt.contains("[MEMORY BANK: User prefers concise bullet points]"))
        assertTrue(prompt.contains("Alice"))
        assertTrue(prompt.contains("Please submit the quarterly report by 5 PM"))
    }

    @Test
    fun testBuildSummaryPromptDoesNotContainTaskNotesSectionInVietnamese() {
        val prompt = GeminiPromptBuilder.buildSummaryPrompt(
            notifications = emptyList(),
            language = com.csorca.orcaaitu.ui.locale.AppLanguage.VIETNAMESE
        )
        assertFalse(
            "Prompt tiếng Việt không được chứa phần Lời dặn riêng của người dùng",
            prompt.contains("LỜI DẶN RIÊNG CỦA NGƯỜI DÙNG CHO CÁC NHIỆM VỤ")
        )
        assertFalse(
            "Prompt tiếng Việt không được chứa chỉ thị bắt buộc tuân thủ lời dặn",
            prompt.contains("Bắt buộc tuân thủ lời dặn này")
        )
    }

    @Test
    fun testBuildSummaryPromptDoesNotContainTaskNotesSectionInEnglish() {
        val prompt = GeminiPromptBuilder.buildSummaryPrompt(
            notifications = emptyList(),
            language = com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH
        )
        assertFalse(
            "English prompt must not contain task notes section",
            prompt.contains("USER'S SPECIFIC INSTRUCTIONS FOR TASKS")
        )
        assertFalse(
            "English prompt must not contain instructions directive",
            prompt.contains("Must follow these instructions to adjust priority")
        )
    }

    @Test
    fun testBuildSummaryPromptContainsChatRefIdInstructionsInVietnamese() {
        val prompt = GeminiPromptBuilder.buildSummaryPrompt(
            notifications = emptyList(),
            language = com.csorca.orcaaitu.ui.locale.AppLanguage.VIETNAMESE
        )
        assertTrue("Prompt tiếng Việt phải chứa hướng dẫn mã [#refId]", prompt.contains("[#refId]"))
        assertTrue(
            "Prompt tiếng Việt phải có quy tắc gắn [#refId] sau tên Người gửi",
            prompt.contains("BẮT BUỘC gắn kèm mã [#refId] ngay sau tên Người gửi ở trường Nguồn:")
        )
    }

    @Test
    fun testBuildSummaryPromptContainsChatRefIdInstructionsInEnglish() {
        val prompt = GeminiPromptBuilder.buildSummaryPrompt(
            notifications = emptyList(),
            language = com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH
        )
        assertTrue("Prompt tiếng Anh phải chứa hướng dẫn mã [#refId]", prompt.contains("[#refId]"))
        assertTrue(
            "Prompt tiếng Anh phải có quy tắc gắn [#refId] trong trường Source",
            prompt.contains("you MUST append [#refId] directly after the sender name in the Source field")
        )
    }

    @Test
    fun testBuildSummaryPromptWithNotificationsIncludesRefIdInConversationHeader() {
        val notifications = listOf(
            NotificationEntity(
                id = 1,
                appPackage = "com.zing.zalo",
                appName = "Zalo",
                sender = "Sếp Hùng",
                content = "Gửi báo cáo gấp trước 15h",
                timestamp = System.currentTimeMillis()
            )
        )
        val prompt = GeminiPromptBuilder.buildSummaryPrompt(
            notifications = notifications,
            language = com.csorca.orcaaitu.ui.locale.AppLanguage.VIETNAMESE
        )
        assertTrue("Hội thoại Zalo phải được gắn tag [#z...]", prompt.contains("[#z"))
        assertTrue("Hội thoại phải chứa tên người gửi Sếp Hùng", prompt.contains("💬 Hội thoại: Sếp Hùng [#z"))
    }

    @Test
    fun testBuildSummaryPromptAlwaysIncludesFixedUserMessageAndRetainRules() {
        val viEmpty = GeminiPromptBuilder.buildSummaryPrompt(
            notifications = emptyList(),
            sessionInstruction = "Ưu tiên việc trường học",
            userQueryOrInstruction = "",
            language = com.csorca.orcaaitu.ui.locale.AppLanguage.VIETNAMESE
        )
        assertTrue(viEmpty.contains("=== CHỈ THỊ RIÊNG CỦA PHIÊN ==="))
        assertTrue(viEmpty.contains("Ưu tiên việc trường học"))
        assertTrue(viEmpty.contains("=== LỜI NHẮN CỦA NGƯỜI DÙNG (NẾU CÓ) ==="))
        assertTrue(viEmpty.contains("(Không có)"))
        assertTrue(viEmpty.contains("BẮT BUỘC duy trì ở Phần 2"))
        assertTrue(viEmpty.contains("TUYỆT ĐỐI KHÔNG tự viết dòng giả"))

        val viWithMsg = GeminiPromptBuilder.buildSummaryPrompt(
            notifications = emptyList(),
            userQueryOrInstruction = "Kiểm tra lịch học cuối tuần",
            language = com.csorca.orcaaitu.ui.locale.AppLanguage.VIETNAMESE
        )
        assertTrue(viWithMsg.contains("=== LỜI NHẮN CỦA NGƯỜI DÙNG (NẾU CÓ) ==="))
        assertTrue(viWithMsg.contains("Kiểm tra lịch học cuối tuần"))
        assertFalse(viWithMsg.contains("=== LỜI NHẮN CỦA NGƯỜI DÙNG (NẾU CÓ) ===\n(Không có)"))

        val enEmpty = GeminiPromptBuilder.buildSummaryPrompt(
            notifications = emptyList(),
            userQueryOrInstruction = "",
            language = com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH
        )
        assertTrue(enEmpty.contains("=== USER MESSAGE (IF ANY) ==="))
        assertTrue(enEmpty.contains("(None)"))
        assertTrue(enEmpty.contains("MUST retain in Part 2"))
    }

    @Test
    fun testBuildSummaryPrompt_includesResolvedPrecedenceOverContextualMemory() {
        val now = System.currentTimeMillis()
        val cancelled = listOf(
            SmartAlarmEntity("TASK_C", "Đặt vé tàu", now, "Đã hủy", status = SmartAlarmStatus.CANCELLED)
        )
        val completed = listOf(
            SmartAlarmEntity("TASK_D", "Nộp hồ sơ", now, "Đã xong", status = SmartAlarmStatus.COMPLETED)
        )

        val viPrompt = GeminiPromptBuilder.buildSummaryPrompt(
            notifications = emptyList(),
            cancelledTasks = cancelled,
            completedTasks = completed,
            contextualMemorySnippet = "- Đặt vé tàu trước thứ 6",
            language = com.csorca.orcaaitu.ui.locale.AppLanguage.VIETNAMESE
        )
        assertTrue(viPrompt.contains("Đặt vé tàu [ĐÃ HỦY]"))
        assertTrue(viPrompt.contains("Nộp hồ sơ [ĐÃ HOÀN THÀNH]"))
        assertTrue(viPrompt.contains("LUÔN có độ ưu tiên cao hơn [TRÍ NHỚ NGỮ CẢNH GẦN ĐÂY]"))

        val enPrompt = GeminiPromptBuilder.buildSummaryPrompt(
            notifications = emptyList(),
            cancelledTasks = cancelled,
            completedTasks = completed,
            contextualMemorySnippet = "- Book train tickets",
            language = com.csorca.orcaaitu.ui.locale.AppLanguage.ENGLISH
        )
        assertTrue(enPrompt.contains("Đặt vé tàu [CANCELLED]"))
        assertTrue(enPrompt.contains("Nộp hồ sơ [COMPLETED]"))
        assertTrue(enPrompt.contains("[CANCELLED] and [COMPLETED] statuses ALWAYS override [RECENT CONTEXTUAL MEMORY]"))
    }

    @Test
    fun testDataLifecycleRollupPrompt_includesCancelledCompletedPruneSection() {
        val now = System.currentTimeMillis()
        val active = listOf(
            SmartAlarmEntity("ALM_A", "Khám sức khỏe định kỳ", now + 86_400_000L, "09:00 Ngày mai", status = SmartAlarmStatus.ACTIVE)
        )
        val cancelled = listOf(
            SmartAlarmEntity("TASK_C", "Mua bàn phím mới", now, "Đã hủy", status = SmartAlarmStatus.CANCELLED)
        )
        val completed = listOf(
            SmartAlarmEntity("TASK_D", "Đóng tiền điện", now, "Đã xong", status = SmartAlarmStatus.COMPLETED)
        )

        val viPrompt = DataLifecycleWorker.buildContextualMemoryRollupPrompt(
            todayStr = "15/12/2026",
            previousMemory = "- Mua bàn phím mới\n- Đóng tiền điện",
            fixedContext = "",
            combinedText = "【Ca: 18:00】\n- Đóng tiền điện [ĐÃ HOÀN THÀNH]",
            activeAlarms = active,
            cancelledAlarms = cancelled,
            completedAlarms = completed,
            isEn = false
        )
        assertTrue(viPrompt.contains("[VIỆC ĐÃ HỦY / ĐÃ HOÀN THÀNH (7 NGÀY QUA) — BẮT BUỘC XÓA KHỎI TRÍ NHỚ]"))
        assertTrue(viPrompt.contains("- Mua bàn phím mới [ĐÃ HỦY]"))
        assertTrue(viPrompt.contains("- Đóng tiền điện [ĐÃ HOÀN THÀNH]"))
        assertTrue(viPrompt.contains("Khám sức khỏe định kỳ"))

        val enPrompt = DataLifecycleWorker.buildContextualMemoryRollupPrompt(
            todayStr = "15/12/2026",
            previousMemory = "- Buy new keyboard",
            fixedContext = "",
            combinedText = "【Ca: 18:00】",
            activeAlarms = active,
            cancelledAlarms = cancelled,
            completedAlarms = completed,
            isEn = true
        )
        assertTrue(enPrompt.contains("[CANCELLED / COMPLETED TASKS (LAST 7 DAYS) — MUST PRUNE FROM MEMORY]"))
        assertTrue(enPrompt.contains("- Mua bàn phím mới [CANCELLED]"))
        assertTrue(enPrompt.contains("- Đóng tiền điện [COMPLETED]"))
    }
}

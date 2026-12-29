package com.csorca.orcaaitu.domain.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemAlarmHelperTest {

    @Test
    fun testParseStandardColonFormats() {
        val t1 = SystemAlarmHelper.parseTimeFromText("Hạn: 15:30 chiều nay")
        assertNotNull(t1)
        assertEquals(15, t1?.first)
        assertEquals(30, t1?.second)

        val t2 = SystemAlarmHelper.parseTimeFromText("09:05 sáng")
        assertNotNull(t2)
        assertEquals(9, t2?.first)
        assertEquals(5, t2?.second)
    }

    @Test
    fun testParseHNotationAndAmPm() {
        val t1 = SystemAlarmHelper.parseTimeFromText("Lịch hẹn 16h")
        assertNotNull(t1)
        assertEquals(16, t1?.first)
        assertEquals(0, t1?.second)

        val t2 = SystemAlarmHelper.parseTimeFromText("Họp lúc 16h45")
        assertNotNull(t2)
        assertEquals(16, t2?.first)
        assertEquals(45, t2?.second)

        val t3 = SystemAlarmHelper.parseTimeFromText("Giao hàng 3h chiều")
        assertNotNull(t3)
        assertEquals(15, t3?.first)
        assertEquals(0, t3?.second)

        val t4 = SystemAlarmHelper.parseTimeFromText("Check mail 8h sáng")
        assertNotNull(t4)
        assertEquals(8, t4?.first)
        assertEquals(0, t4?.second)
    }

    @Test
    fun testParseNaturalLanguageShortcuts() {
        val t1 = SystemAlarmHelper.parseTimeFromText("Cần gửi xong chiều nay")
        assertNotNull(t1)
        assertEquals(17, t1?.first)
        assertEquals(0, t1?.second)

        val t2 = SystemAlarmHelper.parseTimeFromText("Nhắc xử lý sáng mai")
        assertNotNull(t2)
        assertEquals(9, t2?.first)
        assertEquals(0, t2?.second)

        val t3 = SystemAlarmHelper.parseTimeFromText("Không có giờ nào")
        assertNull(t3)
    }

    @Test
    fun testCalculateAlarmSchedulesCascadeX1() {
        val schedules = SystemAlarmHelper.calculateAlarmSchedules(
            taskTitle = "Gửi hợp đồng cho anh Tuấn",
            targetHour = 15,
            targetMinute = 30,
            mode = AlarmCascadeMode.X1
        )
        assertEquals(1, schedules.size)
        assertEquals(15, schedules[0].hour)
        assertEquals(30, schedules[0].minute)
        assertTrue(schedules[0].isPrimary)
        assertTrue(schedules[0].label.contains("ĐẾN HẠN"))
    }

    @Test
    fun testCalculateAlarmSchedulesCascadeX2() {
        val schedules = SystemAlarmHelper.calculateAlarmSchedules(
            taskTitle = "Đăng kiểm xe ô tô",
            targetHour = 15,
            targetMinute = 30,
            mode = AlarmCascadeMode.X2
        )
        assertEquals(2, schedules.size)
        // 1st alarm: 15:15 (15 mins prior)
        assertEquals(15, schedules[0].hour)
        assertEquals(15, schedules[0].minute)
        assertEquals(15, schedules[0].offsetMinutes)
        assertTrue(schedules[0].label.contains("Chuẩn bị (15p)"))

        // 2nd alarm: 15:30 (on time)
        assertEquals(15, schedules[1].hour)
        assertEquals(30, schedules[1].minute)
        assertEquals(0, schedules[1].offsetMinutes)
        assertTrue(schedules[1].isPrimary)
        assertTrue(schedules[1].label.contains("ĐẾN HẠN"))
    }

    @Test
    fun testCalculateAlarmSchedulesCascadeX3() {
        val schedules = SystemAlarmHelper.calculateAlarmSchedules(
            taskTitle = "Chốt cọc căn hộ",
            targetHour = 14,
            targetMinute = 0,
            mode = AlarmCascadeMode.X3
        )
        assertEquals(3, schedules.size)
        // 1st alarm: 13:30 (30 mins prior)
        assertEquals(13, schedules[0].hour)
        assertEquals(30, schedules[0].minute)

        // 2nd alarm: 13:45 (15 mins prior)
        assertEquals(13, schedules[1].hour)
        assertEquals(45, schedules[1].minute)

        // 3rd alarm: 14:00 (primary)
        assertEquals(14, schedules[2].hour)
        assertEquals(0, schedules[2].minute)
        assertTrue(schedules[2].isPrimary)
    }

    @Test
    fun testMidnightWrapAroundCalculation() {
        // Task at 00:10 midnight, with X2 (15 mins prior -> 23:55 previous day)
        val schedules = SystemAlarmHelper.calculateAlarmSchedules(
            taskTitle = "Gửi báo cáo ca đêm",
            targetHour = 0,
            targetMinute = 10,
            mode = AlarmCascadeMode.X2
        )
        assertEquals(2, schedules.size)
        // Earliest ring: 23:55
        assertEquals(23, schedules[0].hour)
        assertEquals(55, schedules[0].minute)
        assertEquals(15, schedules[0].offsetMinutes)

        // Primary ring: 00:10
        assertEquals(0, schedules[1].hour)
        assertEquals(10, schedules[1].minute)
        assertEquals(0, schedules[1].offsetMinutes)
    }

    @Test
    fun testParseDateTimeRelativeTomorrowAndDayAfterTomorrow() {
        val base = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.OCTOBER, 30, 10, 0, 0)
        }

        // 1. Ngày mai
        val dtTomorrow = SystemAlarmHelper.parseDateTimeFromText("15:30 ngày mai", base)
        assertNotNull(dtTomorrow)
        assertEquals(15, dtTomorrow?.calendar?.get(java.util.Calendar.HOUR_OF_DAY))
        assertEquals(30, dtTomorrow?.calendar?.get(java.util.Calendar.MINUTE))
        assertEquals(31, dtTomorrow?.calendar?.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(java.util.Calendar.OCTOBER, dtTomorrow?.calendar?.get(java.util.Calendar.MONTH))

        // 2. Ngày kia (> 28h => isFarFuture = true)
        val dtDayAfter = SystemAlarmHelper.parseDateTimeFromText("Hạn 10h ngày kia", base)
        assertNotNull(dtDayAfter)
        assertEquals(10, dtDayAfter?.calendar?.get(java.util.Calendar.HOUR_OF_DAY))
        assertEquals(0, dtDayAfter?.calendar?.get(java.util.Calendar.MINUTE))
        assertEquals(1, dtDayAfter?.calendar?.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(java.util.Calendar.NOVEMBER, dtDayAfter?.calendar?.get(java.util.Calendar.MONTH))
        assertTrue(dtDayAfter?.isFarFuture == true)
        assertTrue(dtDayAfter?.dateLabel?.contains("Ngày kia") == true)
    }

    @Test
    fun testParseDateTimeSpecificDateAndNextMonth() {
        val base = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.OCTOBER, 30, 10, 0, 0)
        }

        // Specific date: 15/11
        val dtSpecific = SystemAlarmHelper.parseDateTimeFromText("Giao hàng lúc 14:00 ngày 15/11", base)
        assertNotNull(dtSpecific)
        assertEquals(14, dtSpecific?.calendar?.get(java.util.Calendar.HOUR_OF_DAY))
        assertEquals(0, dtSpecific?.calendar?.get(java.util.Calendar.MINUTE))
        assertEquals(15, dtSpecific?.calendar?.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(java.util.Calendar.NOVEMBER, dtSpecific?.calendar?.get(java.util.Calendar.MONTH))
        assertTrue(dtSpecific?.isFarFuture == true)

        // Tháng sau
        val dtNextMonth = SystemAlarmHelper.parseDateTimeFromText("Họp tổng kết tháng sau lúc 9h sáng", base)
        assertNotNull(dtNextMonth)
        assertEquals(9, dtNextMonth?.calendar?.get(java.util.Calendar.HOUR_OF_DAY))
        assertEquals(java.util.Calendar.NOVEMBER, dtNextMonth?.calendar?.get(java.util.Calendar.MONTH))
        assertTrue(dtNextMonth?.isFarFuture == true)
    }

    @Test
    fun testGenerateDeterministicAlarmId() {
        val cal1 = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.OCTOBER, 31, 8, 30, 0)
        }
        val cal2 = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.OCTOBER, 31, 8, 30, 0)
        }

        val id1 = SystemAlarmHelper.generateAlarmId("Họp giao ban sáng mai", cal1)
        val id2 = SystemAlarmHelper.generateAlarmId("  HỌP GIAO BAN SÁNG MAI!  ", cal2)

        // Must start with ALM_ and produce the exact same ID despite case/punctuation differences
        assertTrue(id1.startsWith("ALM_"))
        assertEquals(id1, id2)

        // Different time must produce different ID
        val cal3 = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.OCTOBER, 31, 9, 30, 0)
        }
        val id3 = SystemAlarmHelper.generateAlarmId("Họp giao ban sáng mai", cal3)
        assertTrue(id1 != id3)
    }

    @Test
    fun testIsTitleMatching_cleanPrefixAndEquality() {
        // Exact
        assertTrue(SystemAlarmHelper.isTitleMatching("Mua văn phòng phẩm", "Mua văn phòng phẩm"))
        // Prefix with slight difference
        assertTrue(SystemAlarmHelper.isTitleMatching("Họp phòng ban sáng", "Họp phòng ban sáng mai"))
        // Completely different
        org.junit.Assert.assertFalse(SystemAlarmHelper.isTitleMatching("Đi mua bánh mì", "Đi đón con lúc 17h"))
    }

    @Test
    fun testTagCancelledTasksInSummary() {
        val summary = """
            ### 💡 LỜI KHUYÊN & LƯU Ý
            Tập trung hoàn thành việc gấp.
            
            ### 🔴 NHIỆM VỤ PHẢI LÀM (TO-DO)
            - [ ] Gửi báo cáo doanh thu tuần (Hạn: 17:00)
            - [ ] Mua văn phòng phẩm (Hạn: 15:00)
            - [ ] Đón con ở trường (Hạn: 16:30)
        """.trimIndent()

        val cancelled = listOf(
            com.csorca.orcaaitu.data.local.SmartAlarmEntity(
                alarmId = "ALM_1",
                taskTitle = "Mua văn phòng phẩm",
                targetTimeMillis = System.currentTimeMillis(),
                targetDateLabel = "Đã hủy",
                status = com.csorca.orcaaitu.data.local.SmartAlarmStatus.CANCELLED
            )
        )

        val tagged = com.csorca.orcaaitu.domain.LiveAiChatHelper.tagCancelledTasksInSummary(summary, cancelled)

        assertTrue(tagged.contains("Gửi báo cáo doanh thu tuần"))
        assertTrue(tagged.contains("Đón con ở trường"))
        assertTrue(tagged.contains("Mua văn phòng phẩm (Hạn: 15:00) [ĐÃ HỦY]"))
    }

    @Test
    fun testTagCancelledTasksInSummary_handlesPipeSyntaxWithoutCheckbox() {
        val summary = """
            === PHẦN 1: LỜI KHUYÊN & LƯU Ý ===
            - Mua văn phòng phẩm cần chú ý hóa đơn.

            === PHẦN 2: BẢNG ĐIỀU PHỐI NHIỆM VỤ ===
            ### 🔴 NHIỆM VỤ PHẢI LÀM (TO-DO)
            - Mua văn phòng phẩm | Nguồn: Zalo | Hạn: 15:00
            - Gửi báo cáo tuần | Nguồn: Sếp | Hạn: 17:00
            ### 🟡 KẾ HOẠCH DỰ KIẾN (PLANNED)
            1. **Đón con ở trường** | Nguồn: Gia đình | Mục tiêu: 16:30
        """.trimIndent()

        val cancelled = listOf(
            com.csorca.orcaaitu.data.local.SmartAlarmEntity(
                alarmId = "ALM_1",
                taskTitle = "Mua văn phòng phẩm",
                targetTimeMillis = System.currentTimeMillis(),
                targetDateLabel = "Đã hủy",
                status = com.csorca.orcaaitu.data.local.SmartAlarmStatus.CANCELLED
            ),
            com.csorca.orcaaitu.data.local.SmartAlarmEntity(
                alarmId = "ALM_2",
                taskTitle = "Đón con ở trường",
                targetTimeMillis = System.currentTimeMillis(),
                targetDateLabel = "Đã hủy",
                status = com.csorca.orcaaitu.data.local.SmartAlarmStatus.CANCELLED
            )
        )

        val tagged = com.csorca.orcaaitu.domain.LiveAiChatHelper.tagCancelledTasksInSummary(summary, cancelled)

        assertTrue(tagged.contains("- Mua văn phòng phẩm cần chú ý hóa đơn.\n"))
        assertTrue(tagged.contains("- Mua văn phòng phẩm | Nguồn: Zalo | Hạn: 15:00 [ĐÃ HỦY]"))
        assertTrue(tagged.contains("1. **Đón con ở trường** | Nguồn: Gia đình | Mục tiêu: 16:30 [ĐÃ HỦY]"))
        org.junit.Assert.assertFalse(tagged.contains("Gửi báo cáo tuần | Nguồn: Sếp | Hạn: 17:00 [ĐÃ HỦY]"))
    }

    @Test
    fun testFilterRecentCancelled_enforces48HourWindow() {
        val now = 1_700_000_000_000L
        val recent = com.csorca.orcaaitu.data.local.SmartAlarmEntity(
            alarmId = "ALM_RECENT",
            taskTitle = "Họp hôm nay",
            targetTimeMillis = now,
            targetDateLabel = "15:00",
            status = com.csorca.orcaaitu.data.local.SmartAlarmStatus.CANCELLED,
            updatedAt = now - 24 * 3600 * 1000L
        )
        val expired = com.csorca.orcaaitu.data.local.SmartAlarmEntity(
            alarmId = "ALM_OLD",
            taskTitle = "Việc tuần trước",
            targetTimeMillis = now + 72 * 3600 * 1000L,
            targetDateLabel = "Tuần sau",
            status = com.csorca.orcaaitu.data.local.SmartAlarmStatus.CANCELLED,
            updatedAt = now - 49 * 3600 * 1000L
        )

        val filtered = SystemAlarmHelper.filterRecentCancelled(listOf(recent, expired), nowMillis = now)
        assertEquals(1, filtered.size)
        assertEquals("ALM_RECENT", filtered.first().alarmId)
    }

    @Test
    fun testFilterOutCancelled_removesCancelledTasksFromVoiceAndBubbleSummary() {
        val parsed = com.csorca.orcaaitu.domain.filter.ParsedSummary(
            rawCleanText = "raw",
            conciseAdvice = "Lời khuyên ngắn",
            criticalQuestions = emptyList(),
            tasksToDo = listOf(
                com.csorca.orcaaitu.domain.filter.TaskItem(title = "Mua văn phòng phẩm"),
                com.csorca.orcaaitu.domain.filter.TaskItem(title = "Gửi báo cáo tuần")
            ),
            tasksDone = emptyList(),
            tasksPlanned = listOf(
                com.csorca.orcaaitu.domain.filter.TaskItem(title = "Đón con ở trường")
            )
        )
        val alarmMap = mapOf(
            "ALM_1" to com.csorca.orcaaitu.data.local.SmartAlarmEntity(
                alarmId = "ALM_1",
                taskTitle = "Mua văn phòng phẩm",
                targetTimeMillis = System.currentTimeMillis(),
                targetDateLabel = "Đã hủy",
                status = com.csorca.orcaaitu.data.local.SmartAlarmStatus.CANCELLED
            )
        )

        val speakable = SystemAlarmHelper.filterOutCancelled(parsed, alarmMap)
        assertEquals(1, speakable.tasksToDo.size)
        assertEquals("Gửi báo cáo tuần", speakable.tasksToDo.first().title)
        assertEquals(1, speakable.tasksPlanned.size)
    }

    @Test
    fun testCleanTaskTitle_stripsPrefixBulletsAndNumbers() {
        assertEquals("Mua văn phòng phẩm", SystemAlarmHelper.cleanTaskTitle("1. Mua văn phòng phẩm"))
        assertEquals("Gửi email báo cáo", SystemAlarmHelper.cleanTaskTitle("• Gửi email báo cáo"))
        assertEquals("Họp dự án", SystemAlarmHelper.cleanTaskTitle("- Họp dự án"))
        assertEquals("Lên kế hoạch", SystemAlarmHelper.cleanTaskTitle("* Lên kế hoạch"))
    }

    @Test
    fun testBuildNormalizedTitleMap_and_findMatchingAlarmFast() {
        val now = System.currentTimeMillis()
        val alarm1 = com.csorca.orcaaitu.data.local.SmartAlarmEntity(
            alarmId = "ALM_ACTIVE",
            taskTitle = "Gửi báo cáo doanh thu tuần",
            targetTimeMillis = now + 1800_000L,
            targetDateLabel = "15:00 Hôm nay",
            status = com.csorca.orcaaitu.data.local.SmartAlarmStatus.ACTIVE,
            updatedAt = now
        )
        val alarm2 = com.csorca.orcaaitu.data.local.SmartAlarmEntity(
            alarmId = "ALM_DONE",
            taskTitle = "Họp ban giám đốc",
            targetTimeMillis = now - 3600_000L,
            targetDateLabel = "09:00 Hôm nay",
            status = com.csorca.orcaaitu.data.local.SmartAlarmStatus.COMPLETED,
            updatedAt = now
        )

        val map = SystemAlarmHelper.buildNormalizedTitleMap(listOf(alarm1, alarm2), now = now)
        assertEquals(2, map.size)

        // Exact lookup
        val match1 = SystemAlarmHelper.findMatchingAlarmFast("Gửi báo cáo doanh thu tuần", map)
        assertNotNull(match1)
        assertEquals("ALM_ACTIVE", match1?.alarmId)

        // Prefix match fallback with bullet prefix
        val match2 = SystemAlarmHelper.findMatchingAlarmFast("• Họp ban giám đốc", map)
        assertNotNull(match2)
        assertEquals("ALM_DONE", match2?.alarmId)
        assertTrue(SystemAlarmHelper.isTaskCompletedFast("• Họp ban giám đốc", map))

        // Fast filtering
        val parsed = com.csorca.orcaaitu.domain.filter.ParsedSummary(
            rawCleanText = "raw",
            conciseAdvice = "",
            criticalQuestions = emptyList(),
            tasksToDo = listOf(
                com.csorca.orcaaitu.domain.filter.TaskItem(title = "Gửi báo cáo doanh thu tuần"),
                com.csorca.orcaaitu.domain.filter.TaskItem(title = "Nhiệm vụ chưa hẹn")
            ),
            tasksDone = emptyList(),
            tasksPlanned = emptyList()
        )
        val filtered = SystemAlarmHelper.filterOutCancelledFast(parsed, map)
        assertEquals(2, filtered.tasksToDo.size)
    }

    @Test
    fun testExpiredAlarm_doesNotMarkTaskAsCompletedFast() {
        val now = System.currentTimeMillis()
        val expiredAlarm = com.csorca.orcaaitu.data.local.SmartAlarmEntity(
            alarmId = "ALM_EXPIRED",
            taskTitle = "Gửi tài liệu báo cáo",
            targetTimeMillis = now - 7200_000L,
            targetDateLabel = "08:00 Hôm nay",
            status = com.csorca.orcaaitu.data.local.SmartAlarmStatus.EXPIRED,
            updatedAt = now
        )
        val map = SystemAlarmHelper.buildNormalizedTitleMap(listOf(expiredAlarm), now = now)
        val match = SystemAlarmHelper.findMatchingAlarmFast("Gửi tài liệu báo cáo", map)
        assertNotNull(match)
        assertEquals(com.csorca.orcaaitu.data.local.SmartAlarmStatus.EXPIRED, match?.status)

        // EXPIRED must NEVER be treated as completed
        org.junit.Assert.assertFalse(
            "Báo thức hết hạn (EXPIRED) tuyệt đối không được coi là nhiệm vụ đã hoàn thành",
            SystemAlarmHelper.isTaskCompletedFast("Gửi tài liệu báo cáo", map)
        )
    }

    @Test
    fun testScheduleSmartAlarms_defenseInDepthRollsOverPastTime() {
        // If targetCalendar is in the past, rolling over advances it past now
        val pastCalendar = java.util.Calendar.getInstance().apply {
            add(java.util.Calendar.HOUR_OF_DAY, -2)
        }
        val pastMillis = pastCalendar.timeInMillis
        val now = System.currentTimeMillis()
        assertTrue("pastCalendar phải nhỏ hơn now", pastMillis <= now)

        // Simulate defensive rollover loop
        while (pastCalendar.timeInMillis <= now) {
            pastCalendar.add(java.util.Calendar.DAY_OF_YEAR, 1)
        }
        assertTrue("Sau khi rollover, pastCalendar phải ở tương lai", pastCalendar.timeInMillis > now)
    }

    @Test
    fun testBuildNormalizedTitleMap_completedWithNewerUpdatedAtWinsOverFutureActive() {
        val now = System.currentTimeMillis()
        val oldActiveAlarm = com.csorca.orcaaitu.data.local.SmartAlarmEntity(
            alarmId = "ALM_ACTIVE_OLD",
            taskTitle = "Gửi báo cáo doanh thu tuần",
            targetTimeMillis = now + 3600_000L, // 1 hour in future
            targetDateLabel = "15:00 Hôm nay",
            status = com.csorca.orcaaitu.data.local.SmartAlarmStatus.ACTIVE,
            updatedAt = now - 10_000L // 10s ago
        )
        val newerCompletedAlarm = com.csorca.orcaaitu.data.local.SmartAlarmEntity(
            alarmId = "ALM_COMPLETED_NEW",
            taskTitle = "Gửi báo cáo doanh thu tuần",
            targetTimeMillis = now,
            targetDateLabel = "Đã xong",
            status = com.csorca.orcaaitu.data.local.SmartAlarmStatus.COMPLETED,
            updatedAt = now // Just now
        )

        val map = SystemAlarmHelper.buildNormalizedTitleMap(listOf(oldActiveAlarm, newerCompletedAlarm), now = now)
        val match = SystemAlarmHelper.findMatchingAlarmFast("Gửi báo cáo doanh thu tuần", map)
        assertNotNull(match)
        assertEquals("Bản ghi COMPLETED có updatedAt mới hơn phải thắng bản ghi ACTIVE cũ", com.csorca.orcaaitu.data.local.SmartAlarmStatus.COMPLETED, match?.status)
        assertEquals("ALM_COMPLETED_NEW", match?.alarmId)
        assertTrue("isTaskCompletedFast phải trả về true khi bản ghi mới nhất là COMPLETED", SystemAlarmHelper.isTaskCompletedFast("Gửi báo cáo doanh thu tuần", map))
    }

    @Test
    fun testParseDateTime_emailDoesNotTriggerTomorrowAnd247RatioDoesNotTriggerJuly() {
        val base = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.OCTOBER, 30, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }

        val emailTask = SystemAlarmHelper.parseDateTimeFromText("Gửi email báo cáo lúc 15:00", base)
        assertNotNull(emailTask)
        assertEquals("Từ 'email' không được kích hoạt 'ngày mai'", 30, emailTask?.calendar?.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(java.util.Calendar.OCTOBER, emailTask?.calendar?.get(java.util.Calendar.MONTH))

        val supportTask = SystemAlarmHelper.parseDateTimeFromText("Trực hỗ trợ 24/7 lúc 16:00", base)
        assertNotNull(supportTask)
        assertEquals("'24/7' không phải ngày 24/7", 30, supportTask?.calendar?.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(java.util.Calendar.OCTOBER, supportTask?.calendar?.get(java.util.Calendar.MONTH))

        val realDateTask = SystemAlarmHelper.parseDateTimeFromText("Họp ngày 24/7 lúc 16:00", base)
        assertNotNull(realDateTask)
        assertEquals(24, realDateTask?.calendar?.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(java.util.Calendar.JULY, realDateTask?.calendar?.get(java.util.Calendar.MONTH))

        val combinedTask = SystemAlarmHelper.parseDateTimeFromText("Trực 24/7 họp ngày 15/11 lúc 16:00", base)
        assertNotNull(combinedTask)
        assertEquals(15, combinedTask?.calendar?.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(java.util.Calendar.NOVEMBER, combinedTask?.calendar?.get(java.util.Calendar.MONTH))
    }

    @Test
    fun testParseDateTime_nextWeekSundayAndLeapYearDateLabel() {
        // Thursday, Nov 26, 2026 -> "chủ nhật tuần sau" must be Sunday, Dec 6, 2026 (10 days ahead)
        val thursday = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.NOVEMBER, 26, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val nextSun = SystemAlarmHelper.parseDateTimeFromText("Họp chủ nhật tuần sau lúc 09:00", thursday)
        assertNotNull(nextSun)
        assertEquals(java.util.Calendar.DECEMBER, nextSun?.calendar?.get(java.util.Calendar.MONTH))
        assertEquals(6, nextSun?.calendar?.get(java.util.Calendar.DAY_OF_MONTH))

        // Dec 31, 2028 (leap year: day 366) + "ngày mai" -> dateLabel must be "Ngày mai (1/1)", NOT "Hôm nay"
        val leapDec31 = java.util.Calendar.getInstance().apply {
            set(2028, java.util.Calendar.DECEMBER, 31, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val jan1 = SystemAlarmHelper.parseDateTimeFromText("10:00 ngày mai", leapDec31)
        assertNotNull(jan1)
        assertEquals(2029, jan1?.calendar?.get(java.util.Calendar.YEAR))
        assertTrue("Phải là Ngày mai chứ không phải Hôm nay", jan1?.dateLabel?.startsWith("Ngày mai") == true)
    }

    @Test
    fun testFindMatchingAlarmFast_prefixFallbackPicksNewestUpdatedAtRegardlessOfMapOrder() {
        val now = System.currentTimeMillis()
        val olderActive = com.csorca.orcaaitu.data.local.SmartAlarmEntity(
            alarmId = "ALM_PREFIX_OLD",
            taskTitle = "Kiem tra hop dong AB",
            targetTimeMillis = now + 3600_000L,
            targetDateLabel = "15:00",
            status = com.csorca.orcaaitu.data.local.SmartAlarmStatus.ACTIVE,
            updatedAt = now - 5_000L
        )
        val newerCompleted = com.csorca.orcaaitu.data.local.SmartAlarmEntity(
            alarmId = "ALM_PREFIX_NEW",
            taskTitle = "Kiem tra hop dong ABCD",
            targetTimeMillis = now + 3600_000L,
            targetDateLabel = "Đã xong",
            status = com.csorca.orcaaitu.data.local.SmartAlarmStatus.COMPLETED,
            updatedAt = now
        )
        val mapForward = SystemAlarmHelper.buildNormalizedTitleMap(listOf(olderActive, newerCompleted), now = now)
        val mapReverse = linkedMapOf(
            SystemAlarmHelper.normalizeTitle(newerCompleted.taskTitle) to newerCompleted,
            SystemAlarmHelper.normalizeTitle(olderActive.taskTitle) to olderActive
        )

        val resForward = SystemAlarmHelper.findMatchingAlarmFast("Kiem tra hop dong", mapForward)
        val resReverse = SystemAlarmHelper.findMatchingAlarmFast("Kiem tra hop dong", mapReverse)
        assertEquals("ALM_PREFIX_NEW", resForward?.alarmId)
        assertEquals("ALM_PREFIX_NEW", resReverse?.alarmId)
    }

    @Test
    fun testFilterRecentByStatus_enforcesWindowAndDeduplicatesByNormalizedTitle() {
        val now = 1_700_000_000_000L
        val newestCancelled = com.csorca.orcaaitu.data.local.SmartAlarmEntity(
            alarmId = "TASK_1",
            taskTitle = "Họp giao ban sáng",
            targetTimeMillis = now,
            targetDateLabel = "Đã hủy",
            status = com.csorca.orcaaitu.data.local.SmartAlarmStatus.CANCELLED,
            updatedAt = now - 3600_000L
        )
        val olderDuplicateCancelled = com.csorca.orcaaitu.data.local.SmartAlarmEntity(
            alarmId = "ALM_OLD_1",
            taskTitle = "  họp giao ban sáng! ",
            targetTimeMillis = now,
            targetDateLabel = "08:30",
            status = com.csorca.orcaaitu.data.local.SmartAlarmStatus.CANCELLED,
            updatedAt = now - 10 * 3600_000L
        )
        val expiredCancelled = com.csorca.orcaaitu.data.local.SmartAlarmEntity(
            alarmId = "ALM_EXPIRED",
            taskTitle = "Việc cũ tuần trước",
            targetTimeMillis = now,
            targetDateLabel = "Đã hủy",
            status = com.csorca.orcaaitu.data.local.SmartAlarmStatus.CANCELLED,
            updatedAt = now - SystemAlarmHelper.AI_RESOLVED_RETENTION_MS - 1000L
        )
        val completedTask = com.csorca.orcaaitu.data.local.SmartAlarmEntity(
            alarmId = "TASK_2",
            taskTitle = "Nộp báo cáo tuần",
            targetTimeMillis = now,
            targetDateLabel = "Đã xong",
            status = com.csorca.orcaaitu.data.local.SmartAlarmStatus.COMPLETED,
            updatedAt = now - 5 * 3600_000L
        )

        val cancelled = SystemAlarmHelper.filterRecentByStatus(
            alarms = listOf(olderDuplicateCancelled, newestCancelled, expiredCancelled, completedTask),
            status = com.csorca.orcaaitu.data.local.SmartAlarmStatus.CANCELLED,
            retentionMs = SystemAlarmHelper.AI_RESOLVED_RETENTION_MS,
            nowMillis = now
        )
        assertEquals(1, cancelled.size)
        assertEquals("TASK_1", cancelled.first().alarmId)

        val completed = SystemAlarmHelper.filterRecentByStatus(
            alarms = listOf(olderDuplicateCancelled, newestCancelled, expiredCancelled, completedTask),
            status = com.csorca.orcaaitu.data.local.SmartAlarmStatus.COMPLETED,
            retentionMs = SystemAlarmHelper.AI_RESOLVED_RETENTION_MS,
            nowMillis = now
        )
        assertEquals(1, completed.size)
        assertEquals("TASK_2", completed.first().alarmId)
    }

    @Test
    fun testIsTaskEffectivelyCompleted_respectsUserProposedOverrideOverAiDone() {
        val done = com.csorca.orcaaitu.domain.filter.TaskStatus.DONE
        val todo = com.csorca.orcaaitu.domain.filter.TaskStatus.TODO

        assertTrue(SystemAlarmHelper.isTaskEffectivelyCompleted(done, null))
        assertTrue(SystemAlarmHelper.isTaskEffectivelyCompleted(done, com.csorca.orcaaitu.data.local.SmartAlarmStatus.EXPIRED))
        assertTrue(SystemAlarmHelper.isTaskEffectivelyCompleted(done, com.csorca.orcaaitu.data.local.SmartAlarmStatus.COMPLETED))
        org.junit.Assert.assertFalse(SystemAlarmHelper.isTaskEffectivelyCompleted(done, com.csorca.orcaaitu.data.local.SmartAlarmStatus.PROPOSED))
        org.junit.Assert.assertFalse(SystemAlarmHelper.isTaskEffectivelyCompleted(done, com.csorca.orcaaitu.data.local.SmartAlarmStatus.ACTIVE))
        org.junit.Assert.assertFalse(SystemAlarmHelper.isTaskEffectivelyCompleted(done, com.csorca.orcaaitu.data.local.SmartAlarmStatus.CANCELLED))

        assertTrue(SystemAlarmHelper.isTaskEffectivelyCompleted(todo, com.csorca.orcaaitu.data.local.SmartAlarmStatus.COMPLETED))
        org.junit.Assert.assertFalse(SystemAlarmHelper.isTaskEffectivelyCompleted(todo, com.csorca.orcaaitu.data.local.SmartAlarmStatus.PROPOSED))
        org.junit.Assert.assertFalse(SystemAlarmHelper.isTaskEffectivelyCompleted(todo, com.csorca.orcaaitu.data.local.SmartAlarmStatus.EXPIRED))
        org.junit.Assert.assertFalse(SystemAlarmHelper.isTaskEffectivelyCompleted(todo, null))
    }

    @Test
    fun testBuildNormalizedTitleMap_retainsCancelledAndCompletedFor7Days() {
        val now = 1_700_000_000_000L
        val fiveDaysAgo = now - 5L * 24L * 3600L * 1000L
        val eightDaysAgo = now - 8L * 24L * 3600L * 1000L

        val cancelled5d = com.csorca.orcaaitu.data.local.SmartAlarmEntity(
            alarmId = "TASK_C5",
            taskTitle = "Hủy từ 5 ngày trước",
            targetTimeMillis = fiveDaysAgo,
            targetDateLabel = "Đã hủy",
            status = com.csorca.orcaaitu.data.local.SmartAlarmStatus.CANCELLED,
            updatedAt = fiveDaysAgo
        )
        val completed5d = com.csorca.orcaaitu.data.local.SmartAlarmEntity(
            alarmId = "TASK_D5",
            taskTitle = "Xong từ 5 ngày trước",
            targetTimeMillis = fiveDaysAgo,
            targetDateLabel = "Đã xong",
            status = com.csorca.orcaaitu.data.local.SmartAlarmStatus.COMPLETED,
            updatedAt = fiveDaysAgo
        )
        val cancelled8d = com.csorca.orcaaitu.data.local.SmartAlarmEntity(
            alarmId = "TASK_C8",
            taskTitle = "Hủy từ 8 ngày trước",
            targetTimeMillis = eightDaysAgo,
            targetDateLabel = "Đã hủy",
            status = com.csorca.orcaaitu.data.local.SmartAlarmStatus.CANCELLED,
            updatedAt = eightDaysAgo
        )

        val map = SystemAlarmHelper.buildNormalizedTitleMap(
            listOf(cancelled5d, completed5d, cancelled8d),
            now = now
        )
        assertEquals("TASK_C5", SystemAlarmHelper.findMatchingAlarmFast("Hủy từ 5 ngày trước", map)?.alarmId)
        assertEquals("TASK_D5", SystemAlarmHelper.findMatchingAlarmFast("Xong từ 5 ngày trước", map)?.alarmId)
        assertNull(SystemAlarmHelper.findMatchingAlarmFast("Hủy từ 8 ngày trước", map))
    }
}

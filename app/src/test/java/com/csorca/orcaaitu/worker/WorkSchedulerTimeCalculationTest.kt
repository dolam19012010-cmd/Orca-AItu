package com.csorca.orcaaitu.worker

import com.csorca.orcaaitu.data.preferences.SummarySessionConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class WorkSchedulerTimeCalculationTest {

    @Test
    fun calculateInitialDelay_whenBeforeTargetTime_calculatesExactDelayOnSameDay() {
        val calendar = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 10, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMillis = calendar.timeInMillis

        val delay = WorkScheduler.calculateInitialDelay(12, 0, nowMillis)
        val expectedDelay = 3 * 3600 * 1000L

        assertEquals(expectedDelay, delay)

        val triggerTime = Calendar.getInstance().apply { timeInMillis = nowMillis + delay }
        assertEquals(2026, triggerTime.get(Calendar.YEAR))
        assertEquals(Calendar.MAY, triggerTime.get(Calendar.MONTH))
        assertEquals(10, triggerTime.get(Calendar.DAY_OF_MONTH))
        assertEquals(12, triggerTime.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, triggerTime.get(Calendar.MINUTE))
        assertEquals(0, triggerTime.get(Calendar.SECOND))
        assertEquals(0, triggerTime.get(Calendar.MILLISECOND))
    }

    @Test
    fun calculateInitialDelay_whenExactlyAtTargetTime_schedulesForNextDay() {
        val calendar = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 10, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMillis = calendar.timeInMillis

        val delay = WorkScheduler.calculateInitialDelay(12, 0, nowMillis)
        val expectedDelay = 24 * 3600 * 1000L

        assertEquals(expectedDelay, delay)

        val triggerTime = Calendar.getInstance().apply { timeInMillis = nowMillis + delay }
        assertEquals(11, triggerTime.get(Calendar.DAY_OF_MONTH))
        assertEquals(12, triggerTime.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, triggerTime.get(Calendar.MINUTE))
        assertEquals(0, triggerTime.get(Calendar.SECOND))
    }

    @Test
    fun calculateInitialDelay_whenAfterTargetTime_schedulesForTomorrow() {
        val calendar = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 10, 14, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMillis = calendar.timeInMillis

        val delay = WorkScheduler.calculateInitialDelay(12, 0, nowMillis)
        val expectedDelay = (21 * 3600 + 30 * 60) * 1000L

        assertEquals(expectedDelay, delay)

        val triggerTime = Calendar.getInstance().apply { timeInMillis = nowMillis + delay }
        assertEquals(11, triggerTime.get(Calendar.DAY_OF_MONTH))
        assertEquals(12, triggerTime.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, triggerTime.get(Calendar.MINUTE))
    }

    @Test
    fun driftRecovery_whenDelayedByDozeMode_anchorsExactlyToNominalTargetNextDay() {
        val actualExecutionCal = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 15, 12, 47, 35)
            set(Calendar.MILLISECOND, 890)
        }
        val actualExecutionMillis = actualExecutionCal.timeInMillis

        val nextDelay = WorkScheduler.calculateNextOccurrenceDelay(12, 0, actualExecutionMillis)
        val scheduledTriggerTime = actualExecutionMillis + nextDelay

        val targetCal = Calendar.getInstance().apply { timeInMillis = scheduledTriggerTime }
        assertEquals("Target day must be the following day", 16, targetCal.get(Calendar.DAY_OF_MONTH))
        assertEquals("Target hour must remain 12:00", 12, targetCal.get(Calendar.HOUR_OF_DAY))
        assertEquals("Target minute must remain 00", 0, targetCal.get(Calendar.MINUTE))
        assertEquals("Target second must be 00", 0, targetCal.get(Calendar.SECOND))
        assertEquals("Target millisecond must be 000", 0, targetCal.get(Calendar.MILLISECOND))

        val nominalNextDayCal = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 16, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        assertEquals(nominalNextDayCal.timeInMillis, scheduledTriggerTime)
    }

    @Test
    fun calculateInitialDelay_acrossMonthAndYearBoundary_anchorsCorrectly() {
        val calendar = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 31, 23, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMillis = calendar.timeInMillis

        val delay = WorkScheduler.calculateInitialDelay(12, 0, nowMillis)
        val expectedDelay = (12 * 3600 + 30 * 60) * 1000L

        assertEquals(expectedDelay, delay)

        val triggerTime = Calendar.getInstance().apply { timeInMillis = nowMillis + delay }
        assertEquals(2027, triggerTime.get(Calendar.YEAR))
        assertEquals(Calendar.JANUARY, triggerTime.get(Calendar.MONTH))
        assertEquals(1, triggerTime.get(Calendar.DAY_OF_MONTH))
        assertEquals(12, triggerTime.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, triggerTime.get(Calendar.MINUTE))
        assertEquals(0, triggerTime.get(Calendar.SECOND))
    }

    @Test
    fun shiftTagAndNamingFormatting_formatsStandardPaddedStrings() {
        assertEquals("Ca: 12:00", WorkScheduler.formatShiftTag(12, 0))
        assertEquals("Ca: 08:05", WorkScheduler.formatShiftTag(8, 5))
        assertEquals("12:00", WorkScheduler.formatShiftTime(12, 0))
        assertEquals("08:05", WorkScheduler.formatShiftTime(8, 5))
        assertEquals("Aitu_Summary_12h0", WorkScheduler.getWorkName(12, 0))
        assertEquals("Aitu_Summary_Tag_8h5", WorkScheduler.getTag(8, 5))
    }

    @Test
    fun invarianceUnderVaryingExecutionTimes_anchorsToTargetSecond() {
        val baseCal = Calendar.getInstance().apply {
            set(2026, Calendar.AUGUST, 20, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }

        for (minuteOffset in listOf(1, 15, 47, 120, 300, 600)) {
            val executionTime = baseCal.timeInMillis + (minuteOffset * 60 * 1000L)
            val delay = WorkScheduler.calculateNextOccurrenceDelay(12, 0, executionTime)
            val trigger = Calendar.getInstance().apply { timeInMillis = executionTime + delay }

            assertEquals(21, trigger.get(Calendar.DAY_OF_MONTH))
            assertEquals(12, trigger.get(Calendar.HOUR_OF_DAY))
            assertEquals(0, trigger.get(Calendar.MINUTE))
            assertEquals(0, trigger.get(Calendar.SECOND))
            assertEquals(0, trigger.get(Calendar.MILLISECOND))
        }
    }

    @Test
    fun formatQueuedPromptsForInstruction_handlesEmptySingleAndMultiple() {
        assertEquals(null, WorkScheduler.formatQueuedPromptsForInstruction(emptyList()))
        assertEquals(null, WorkScheduler.formatQueuedPromptsForInstruction(listOf("   ", "")))
        assertEquals(
            "Nhớ nhắc mang hợp đồng",
            WorkScheduler.formatQueuedPromptsForInstruction(listOf("  Nhớ nhắc mang hợp đồng  "))
        )
        assertEquals(
            "1. Nhớ nhắc mang hợp đồng\n2. Hỏi sếp lịch họp",
            WorkScheduler.formatQueuedPromptsForInstruction(listOf("Nhớ nhắc mang hợp đồng", "  ", "Hỏi sếp lịch họp"))
        )
    }

    @Test
    fun findNextScheduledTimeLabel_selectsNearestUpcomingValidHour() {
        val baseCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 1, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val hours = listOf("06:00", "invalid", "25:99", "11:40", "20:00", "23:40")
        assertEquals("20:00", WorkScheduler.findNextScheduledTimeLabel(hours, baseCal.timeInMillis))

        val lateCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 1, 23, 50, 0)
            set(Calendar.MILLISECOND, 0)
        }
        assertEquals("06:00", WorkScheduler.findNextScheduledTimeLabel(hours, lateCal.timeInMillis))
        assertEquals(null, WorkScheduler.findNextScheduledTimeLabel(emptyList(), lateCal.timeInMillis))
    }

    @Test
    fun consumeLeadingSnapshot_removesCompletedItemsWhilePreservingConcurrentAdditions() {
        val snapshot = listOf("Câu 1", "Câu 2")
        assertEquals(emptyList<String>(), WorkScheduler.consumeLeadingSnapshot(listOf("Câu 1", "Câu 2"), snapshot))
        assertEquals(
            listOf("Câu mới thêm lúc đang chạy"),
            WorkScheduler.consumeLeadingSnapshot(listOf("Câu 1", "Câu 2", "Câu mới thêm lúc đang chạy"), snapshot)
        )
        assertEquals(
            listOf("Câu 1"),
            WorkScheduler.consumeLeadingSnapshot(listOf("Câu 2", "Câu 1"), snapshot)
        )
    }

    @Test
    fun dateKeyedWorkNamesAndTargetCalendar_isolateTodayAndTomorrowCleanly() {
        val beforeShift = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 2, 11, 39, 59)
            set(Calendar.MILLISECOND, 0)
        }
        val calToday = WorkScheduler.calculateTargetCalendar(11, 40, beforeShift.timeInMillis)
        assertEquals("2026-12-02", WorkScheduler.formatDateKey(calToday))

        val duringOrAfterShift = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 2, 11, 40, 1)
            set(Calendar.MILLISECOND, 0)
        }
        val calTomorrow = WorkScheduler.calculateTargetCalendar(11, 40, duringOrAfterShift.timeInMillis)
        assertEquals("2026-12-03", WorkScheduler.formatDateKey(calTomorrow))

        assertEquals(
            "Aitu_Summary_2026-12-02_11h40",
            WorkScheduler.getWorkNameForDate(11, 40, "2026-12-02")
        )
        assertEquals(
            "Aitu_Summary_Backup_2026-12-02_11h40",
            WorkScheduler.getBackupWorkNameForDate(11, 40, "2026-12-02")
        )
        assertEquals(
            false,
            WorkScheduler.getShiftAlarmRequestCode(11, 40) == WorkScheduler.getShiftAlarmRequestCode(11, 41)
        )

        val earlyWakeCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 2, 11, 59, 59)
            set(Calendar.MILLISECOND, 950)
        }
        val nextOcc = WorkScheduler.calculateNextOccurrenceCalendar(
            targetHour = 12,
            targetMinute = 0,
            nowMillis = earlyWakeCal.timeInMillis,
            executedDateKey = "2026-12-02"
        )
        assertEquals("2026-12-03", WorkScheduler.formatDateKey(nextOcc))
    }

    @Test
    fun completedShiftSlotsRecord_tracksCrossMidnightAndCapsRetentionAtThreeDays() {
        var record = ""
        assertEquals(false, WorkScheduler.isSlotCompletedInRecord(record, "2026-12-02", "11:40"))

        record = WorkScheduler.addCompletedSlotToRecord(record, "2026-12-02", "11:40")
        record = WorkScheduler.addCompletedSlotToRecord(record, "2026-12-02", "06:00")
        record = WorkScheduler.addCompletedSlotToRecord(record, "2026-12-02", "11:40")
        assertEquals("2026-12-02|06:00,11:40", record)
        assertEquals(true, WorkScheduler.isSlotCompletedInRecord(record, "2026-12-02", "11:40"))
        assertEquals(false, WorkScheduler.isSlotCompletedInRecord(record, "2026-12-02", "20:00"))

        record = WorkScheduler.removeCompletedSlotFromRecord(record, "2026-12-02", "11:40")
        assertEquals(false, WorkScheduler.isSlotCompletedInRecord(record, "2026-12-02", "11:40"))
        assertEquals(true, WorkScheduler.isSlotCompletedInRecord(record, "2026-12-02", "06:00"))

        record = WorkScheduler.addCompletedSlotToRecord(record, "2026-12-03", "00:05")
        record = WorkScheduler.addCompletedSlotToRecord(record, "2026-12-02", "23:55")
        assertEquals(true, WorkScheduler.isSlotCompletedInRecord(record, "2026-12-03", "00:05"))
        assertEquals(true, WorkScheduler.isSlotCompletedInRecord(record, "2026-12-02", "23:55"))
        assertEquals(true, WorkScheduler.isSlotCompletedInRecord(record, "2026-12-02", "06:00"))

        record = WorkScheduler.addCompletedSlotToRecord(record, "2026-12-04", "06:00")
        record = WorkScheduler.addCompletedSlotToRecord(record, "2026-12-05", "06:00")
        assertEquals(false, WorkScheduler.isSlotCompletedInRecord(record, "2026-12-02", "23:55"))
        assertEquals(true, WorkScheduler.isSlotCompletedInRecord(record, "2026-12-03", "00:05"))
        assertEquals(true, WorkScheduler.isSlotCompletedInRecord(record, "2026-12-05", "06:00"))
    }

    @Test
    fun shouldSessionRunForShift_respectsSessionHoursAndManualTriggers() {
        val mainSession = SummarySessionConfig.createMainSession().copy(
            scheduledHours = listOf("12:00", "18:00")
        )
        val projectSession = SummarySessionConfig(
            id = "proj-1",
            name = "Dự án",
            isMain = false,
            isScheduled = true,
            scheduledHours = listOf("9:00", "17:30")
        )
        val pausedSession = SummarySessionConfig(
            id = "paused-1",
            name = "Tạm dừng",
            isMain = false,
            isScheduled = false,
            scheduledHours = listOf("09:00", "12:00")
        )

        assertTrue(WorkScheduler.shouldSessionRunForShift(mainSession, "12:00", listOf("12:00", "18:00")))
        assertFalse(WorkScheduler.shouldSessionRunForShift(projectSession, "12:00", listOf("12:00", "18:00")))

        assertTrue(WorkScheduler.shouldSessionRunForShift(projectSession, "09:00", listOf("12:00", "18:00")))
        assertFalse(WorkScheduler.shouldSessionRunForShift(mainSession, "09:00", listOf("12:00", "18:00")))

        assertFalse(WorkScheduler.shouldSessionRunForShift(pausedSession, "09:00", listOf("12:00")))
        assertFalse(WorkScheduler.shouldSessionRunForShift(pausedSession, null, listOf("12:00")))

        assertTrue(WorkScheduler.shouldSessionRunForShift(mainSession, null, listOf("12:00")))
        assertTrue(WorkScheduler.shouldSessionRunForShift(projectSession, null, listOf("12:00")))
    }

    @Test
    fun computeDeviceJitterMs_isDeterministicBoundedAndSpreadsDevices() {
        assertEquals(0L, WorkScheduler.computeDeviceJitterMs(""))
        assertEquals(0L, WorkScheduler.computeDeviceJitterMs("   "))
        assertEquals(0L, WorkScheduler.computeDeviceJitterMs("device-abc", maxJitterMs = 0L))

        val j1a = WorkScheduler.computeDeviceJitterMs("client-uuid-alpha-001")
        val j1b = WorkScheduler.computeDeviceJitterMs("  client-uuid-alpha-001 ")
        assertEquals(j1a, j1b)
        assertTrue(j1a in 0L until WorkScheduler.MAX_SHIFT_JITTER_MS)

        val distinctSamples = (1..20).map { idx ->
            WorkScheduler.computeDeviceJitterMs("tester-device-$idx")
        }.toSet()
        assertTrue("Different devices must fan out across jitter window", distinctSamples.size >= 15)
        assertTrue(distinctSamples.all { it in 0L until WorkScheduler.MAX_SHIFT_JITTER_MS })
    }
}

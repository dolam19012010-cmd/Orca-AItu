package com.csorca.orcaaitu.data.local

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Immutable
enum class SmartAlarmStatus {
    PROPOSED,
    ACTIVE,
    EXPIRED,
    CANCELLED,
    COMPLETED
}

@Immutable
@Entity(
    tableName = "smart_alarms",
    indices = [
        Index(value = ["alarmId"], unique = true),
        Index(value = ["status", "targetTimeMillis"]),
        Index(value = ["isClockAppStaged", "targetTimeMillis"])
    ]
)
data class SmartAlarmEntity(
    @PrimaryKey
    val alarmId: String,
    val taskTitle: String,
    val targetTimeMillis: Long,
    val targetDateLabel: String,
    val cascadeMode: String = "x2",
    val intervalMinutes: Int = 15,
    val status: SmartAlarmStatus = SmartAlarmStatus.ACTIVE,
    val isClockAppStaged: Boolean = false,
    val clockAppStageTimeMillis: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

package com.csorca.orcaaitu.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.csorca.orcaaitu.data.preferences.SummarySessionConfig

@Entity(
    tableName = "summary_history",
    indices = [
        Index(value = ["timestamp"]),
        Index(value = ["sessionId"])
    ]
)
data class SummaryHistoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val targetTimeSlot: String,
    val messageCount: Int,
    val summaryContent: String,
    val status: String = "SUCCESS",
    val modelInfo: String = "",
    val sessionId: String = SummarySessionConfig.MAIN_SESSION_ID,
    val sessionName: String = "Phiên chính"
)

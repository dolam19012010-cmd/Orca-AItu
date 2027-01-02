package com.csorca.orcaaitu.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "daily_memories",
    indices = [
        Index(value = ["dateString"], unique = true),
        Index(value = ["timestamp"])
    ]
)
data class DailyMemoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val dateString: String,
    val timestamp: Long = System.currentTimeMillis(),
    val totalMessagesProcessed: Int,
    val shiftCount: Int,
    val condensedMemory: String
)

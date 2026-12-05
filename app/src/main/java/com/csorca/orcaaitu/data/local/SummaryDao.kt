package com.csorca.orcaaitu.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface SummaryDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(summary: SummaryHistoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(summaries: List<SummaryHistoryEntity>): List<Long>

    @Query("SELECT * FROM summary_history ORDER BY timestamp DESC")
    suspend fun getAllSummaries(): List<SummaryHistoryEntity>

    @Query("SELECT * FROM summary_history ORDER BY timestamp DESC")
    fun getAllSummariesFlow(): Flow<List<SummaryHistoryEntity>>

    @Query("SELECT * FROM summary_history ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestSummary(): SummaryHistoryEntity?

    @Query("SELECT * FROM summary_history ORDER BY timestamp DESC LIMIT 1")
    fun getLatestSummaryFlow(): Flow<SummaryHistoryEntity?>

    @Query("SELECT * FROM summary_history WHERE sessionId = :sessionId OR (:sessionId = 'session_main_default' AND (sessionId = '' OR sessionId IS NULL)) ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestSummaryForSession(sessionId: String): SummaryHistoryEntity?

    @Query("SELECT * FROM summary_history WHERE sessionId = :sessionId OR (:sessionId = 'session_main_default' AND (sessionId = '' OR sessionId IS NULL)) ORDER BY timestamp DESC LIMIT 1")
    fun getLatestSummaryForSessionFlow(sessionId: String): Flow<SummaryHistoryEntity?>

    @Query("SELECT * FROM summary_history WHERE sessionId = :sessionId OR (:sessionId = 'session_main_default' AND (sessionId = '' OR sessionId IS NULL)) ORDER BY timestamp DESC")
    fun getSummariesForSessionFlow(sessionId: String): Flow<List<SummaryHistoryEntity>>

    @Query("SELECT * FROM summary_history WHERE timestamp >= :fromTimestamp AND timestamp <= :toTimestamp ORDER BY timestamp ASC")
    suspend fun getSummariesInRange(fromTimestamp: Long, toTimestamp: Long): List<SummaryHistoryEntity>

    @Query("DELETE FROM summary_history WHERE timestamp < :beforeTimestamp")
    suspend fun deleteOldSummaries(beforeTimestamp: Long)

    @Query("DELETE FROM summary_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM summary_history WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>): Int

    @Query("DELETE FROM summary_history WHERE sessionId = :sessionId")
    suspend fun deleteBySessionId(sessionId: String): Int

    @Query("DELETE FROM summary_history")
    suspend fun clearAllSummaries()

    @Query("SELECT * FROM summary_history WHERE sessionId = :sessionId OR (:sessionId = 'session_main_default' AND (sessionId = '' OR sessionId IS NULL)) ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentSummariesForSession(sessionId: String, limit: Int = 10): List<SummaryHistoryEntity>
}

/**
 * Returns the latest authoritative non-blank summary record for the given session,
 * preserving 0-task updates so the floating bubble, AI context, and History tab remain synced.
 */
suspend fun SummaryDao.getBestSummaryForSession(sessionId: String): SummaryHistoryEntity? {
    return getRecentSummariesForSession(sessionId, limit = 10)
        .firstOrNull { it.summaryContent.isNotBlank() }
}

package com.freellm.android.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Delete
import kotlinx.coroutines.flow.Flow

@Dao
interface RequestLogDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(log: RequestLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(logs: List<RequestLogEntity>): List<Long>

    @Query("SELECT * FROM request_logs ORDER BY timestamp DESC LIMIT :limit OFFSET :offset")
    fun getLogs(limit: Int, offset: Int): Flow<List<RequestLogEntity>>

    @Query("SELECT * FROM request_logs ORDER BY timestamp DESC LIMIT :limit OFFSET :offset")
    suspend fun getLogsList(limit: Int, offset: Int): List<RequestLogEntity>

    @Query("SELECT * FROM request_logs WHERE timestamp >= :since ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getLogsSince(since: Long, limit: Int): List<RequestLogEntity>

    @Query("SELECT * FROM request_logs WHERE providerId = :providerId ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getLogsByProvider(providerId: Long, limit: Int): List<RequestLogEntity>

    @Query("SELECT COUNT(*) FROM request_logs")
    suspend fun getTotalCount(): Long

    @Query("SELECT COUNT(*) FROM request_logs WHERE statusCode >= 400")
    suspend fun getErrorCount(): Long

    @Query("DELETE FROM request_logs WHERE timestamp < :before")
    suspend fun deleteOldLogs(before: Long): Int

    @Query("DELETE FROM request_logs")
    suspend fun clearAll(): Int

    @Query("SELECT * FROM request_logs WHERE statusCode IS NOT NULL AND statusCode >= 400 ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getErrorLogs(limit: Int): List<RequestLogEntity>
}
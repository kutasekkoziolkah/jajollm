package com.freellm.android.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Delete
import kotlinx.coroutines.flow.Flow

@Dao
interface ApiKeyDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(apiKey: ApiKeyEntity): Long

    @Update
    suspend fun update(apiKey: ApiKeyEntity): Int

    @Delete
    suspend fun delete(apiKey: ApiKeyEntity): Int

    @Query("DELETE FROM api_keys WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("SELECT * FROM api_keys WHERE enabled = 1 ORDER BY createdAt DESC")
    fun getEnabled(): Flow<List<ApiKeyEntity>>

    @Query("SELECT * FROM api_keys WHERE enabled = 1 ORDER BY createdAt DESC")
    suspend fun getEnabledList(): List<ApiKeyEntity>

    @Query("SELECT * FROM api_keys WHERE keyHash = :keyHash")
    suspend fun findByKeyHash(keyHash: String): ApiKeyEntity?

    @Query("SELECT * FROM api_keys ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLatest(): ApiKeyEntity?

    @Query("UPDATE api_keys SET lastUsedAt = :now, requestCount = requestCount + 1 WHERE id = :id")
    suspend fun incrementUsage(id: Long, now: Long): Int
}
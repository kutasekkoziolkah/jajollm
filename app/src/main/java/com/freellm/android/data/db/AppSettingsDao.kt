package com.freellm.android.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AppSettingsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(setting: AppSettingsEntity): Long

    @Update
    suspend fun update(setting: AppSettingsEntity): Int

    @Query("SELECT * FROM app_settings WHERE key = :key")
    suspend fun get(key: String): AppSettingsEntity?

    @Query("SELECT value FROM app_settings WHERE key = :key")
    suspend fun getValue(key: String): String?

    @Query("SELECT * FROM app_settings")
    fun getAll(): Flow<List<AppSettingsEntity>>

    @Query("DELETE FROM app_settings WHERE key = :key")
    suspend fun delete(key: String): Int

    // Convenience methods with defaults
    @Query("SELECT value FROM app_settings WHERE key = 'server_port'")
    suspend fun getServerPort(): String?

    @Query("SELECT value FROM app_settings WHERE key = 'unified_api_key_hash'")
    suspend fun getUnifiedApiKeyHash(): String?

    @Query("SELECT value FROM app_settings WHERE key = 'auto_start'")
    suspend fun getAutoStart(): String?

    @Query("SELECT value FROM app_settings WHERE key = 'log_level'")
    suspend fun getLogLevel(): String?

    @Query("SELECT value FROM app_settings WHERE key = 'max_log_entries'")
    suspend fun getMaxLogEntries(): String?

    @Query("SELECT value FROM app_settings WHERE key = 'request_timeout_ms'")
    suspend fun getRequestTimeoutMs(): String?

    @Query("SELECT value FROM app_settings WHERE key = 'enable_streaming'")
    suspend fun getEnableStreaming(): String?

    @Query("SELECT value FROM app_settings WHERE key = 'default_model'")
    suspend fun getDefaultModel(): String?

    @Query("SELECT value FROM app_settings WHERE key = 'routing_strategy'")
    suspend fun getRoutingStrategy(): String?
}
package com.freellm.android.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Delete
import kotlinx.coroutines.flow.Flow

@Dao
interface ProviderDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(provider: ProviderEntity): Long

    @Update
    suspend fun update(provider: ProviderEntity): Int

    @Delete
    suspend fun delete(provider: ProviderEntity): Int

    @Query("DELETE FROM providers WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("SELECT * FROM providers ORDER BY priority DESC, createdAt ASC")
    fun getAll(): Flow<List<ProviderEntity>>

    @Query("SELECT * FROM providers ORDER BY priority DESC, createdAt ASC")
    suspend fun getAllList(): List<ProviderEntity>

    @Query("SELECT * FROM providers WHERE enabled = 1 ORDER BY priority DESC, createdAt ASC")
    fun getEnabled(): Flow<List<ProviderEntity>>

    @Query("SELECT * FROM providers WHERE enabled = 1 ORDER BY priority DESC, createdAt ASC")
    suspend fun getEnabledList(): List<ProviderEntity>

    @Query("SELECT * FROM providers WHERE id = :id")
    suspend fun getById(id: Long): ProviderEntity?

    @Query("SELECT * FROM providers WHERE type = :type AND enabled = 1 ORDER BY priority DESC")
    suspend fun getByType(type: ProviderType): List<ProviderEntity>

    @Query("UPDATE providers SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean): Int
}
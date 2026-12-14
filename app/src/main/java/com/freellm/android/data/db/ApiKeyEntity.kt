package com.freellm.android.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(tableName = "api_keys")
@Serializable
data class ApiKeyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val keyHash: String, // SHA-256 hash of the API key
    val keyPrefix: String, // First 8 chars for display
    val label: String = "",
    val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val lastUsedAt: Long? = null,
    val requestCount: Long = 0
)
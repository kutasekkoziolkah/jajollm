package com.freellm.android.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(tableName = "request_logs", indices = [androidx.room.Index(value = ["timestamp"]), androidx.room.Index(value = ["providerId"])])
@Serializable
data class RequestLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val method: String,
    val path: String,
    val statusCode: Int? = null,
    val providerId: Long? = null,
    val providerName: String? = null,
    val model: String? = null,
    val requestTokens: Int? = null,
    val responseTokens: Int? = null,
    val latencyMs: Long? = null,
    val errorMessage: String? = null,
    val isStreaming: Boolean = false,
    val requestBody: String? = null,
    val responseBody: String? = null
)
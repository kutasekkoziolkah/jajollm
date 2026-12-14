package com.freellm.android.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(tableName = "app_settings")
@Serializable
data class AppSettingsEntity(
    @PrimaryKey val key: String,
    val value: String,
    val updatedAt: Long = System.currentTimeMillis()
)

object AppSettingsKeys {
    const val SERVER_PORT = "server_port"
    const val UNIFIED_API_KEY = "unified_api_key"
    const val UNIFIED_API_KEY_HASH = "unified_api_key_hash"
    const val AUTO_START = "auto_start"
    const val LOG_LEVEL = "log_level"
    const val MAX_LOG_ENTRIES = "max_log_entries"
    const val REQUEST_TIMEOUT_MS = "request_timeout_ms"
    const val ENABLE_STREAMING = "enable_streaming"
    const val DEFAULT_MODEL = "default_model"
    const val ROUTING_STRATEGY = "routing_strategy"
}
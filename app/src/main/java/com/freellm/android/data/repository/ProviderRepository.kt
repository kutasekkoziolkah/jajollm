package com.freellm.android.data.repository

import com.freellm.android.data.db.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProviderRepository @Inject constructor(
    private val providerDao: ProviderDao,
    private val apiKeyDao: ApiKeyDao,
    private val requestLogDao: RequestLogDao,
    private val appSettingsDao: AppSettingsDao
) {
    // Provider operations
    suspend fun addProvider(provider: ProviderEntity): Long = providerDao.insert(provider)

    suspend fun updateProvider(provider: ProviderEntity) = providerDao.update(provider)

    suspend fun deleteProvider(id: Long) = providerDao.deleteById(id)

    suspend fun setProviderEnabled(id: Long, enabled: Boolean) = providerDao.setEnabled(id, enabled)

    fun getAllProviders(): Flow<List<ProviderEntity>> = providerDao.getAll()

    fun getEnabledProviders(): Flow<List<ProviderEntity>> = providerDao.getEnabled()

    suspend fun getProviderById(id: Long): ProviderEntity? = providerDao.getById(id)

    suspend fun getEnabledProvidersList(): List<ProviderEntity> = providerDao.getEnabledList()

    suspend fun getProvidersByType(type: ProviderType): List<ProviderEntity> = providerDao.getByType(type)

    // API Key operations
    suspend fun addApiKey(apiKey: ApiKeyEntity): Long = apiKeyDao.insert(apiKey)

    suspend fun updateApiKey(apiKey: ApiKeyEntity) = apiKeyDao.update(apiKey)

    suspend fun deleteApiKey(id: Long) = apiKeyDao.deleteById(id)

    fun getEnabledApiKeys(): Flow<List<ApiKeyEntity>> = apiKeyDao.getEnabled()

    suspend fun findApiKeyByHash(keyHash: String): ApiKeyEntity? = apiKeyDao.findByKeyHash(keyHash)

    suspend fun getLatestApiKey(): ApiKeyEntity? = apiKeyDao.getLatest()

    suspend fun incrementApiKeyUsage(id: Long) = apiKeyDao.incrementUsage(id, System.currentTimeMillis())

    // Request Log operations
    suspend fun logRequest(log: RequestLogEntity): Long = requestLogDao.insert(log)

    suspend fun logRequests(logs: List<RequestLogEntity>) = requestLogDao.insertAll(logs)

    fun getLogs(limit: Int = 100, offset: Int = 0): Flow<List<RequestLogEntity>> = requestLogDao.getLogs(limit, offset)

    suspend fun getLogsList(limit: Int = 100, offset: Int = 0): List<RequestLogEntity> = requestLogDao.getLogsList(limit, offset)

    suspend fun getLogsSince(since: Long, limit: Int = 100): List<RequestLogEntity> = requestLogDao.getLogsSince(since, limit)

    suspend fun getErrorLogs(limit: Int = 50): List<RequestLogEntity> = requestLogDao.getErrorLogs(limit)

    suspend fun getTotalRequestCount(): Long = requestLogDao.getTotalCount()

    suspend fun getErrorCount(): Long = requestLogDao.getErrorCount()

    suspend fun clearLogs() = requestLogDao.clearAll()

    suspend fun deleteOldLogs(before: Long) = requestLogDao.deleteOldLogs(before)

    // App Settings operations
    suspend fun setSetting(key: String, value: String) {
        appSettingsDao.insert(AppSettingsEntity(key, value))
    }

    suspend fun getSetting(key: String): String? = appSettingsDao.getValue(key)

    suspend fun getSettingOrDefault(key: String, default: String): String {
        return appSettingsDao.getValue(key) ?: default
    }

    fun getAllSettings(): Flow<List<AppSettingsEntity>> = appSettingsDao.getAll()

    // Convenience settings with defaults
    suspend fun getServerPort(): Int = getSettingOrDefault(AppSettingsKeys.SERVER_PORT, "8080").toIntOrNull() ?: 8080

    suspend fun setServerPort(port: Int) = setSetting(AppSettingsKeys.SERVER_PORT, port.toString())

    suspend fun getUnifiedApiKeyHash(): String? = appSettingsDao.getUnifiedApiKeyHash()

    suspend fun setUnifiedApiKeyHash(hash: String?) = hash?.let { setSetting(AppSettingsKeys.UNIFIED_API_KEY_HASH, it) } ?: run { appSettingsDao.delete(AppSettingsKeys.UNIFIED_API_KEY_HASH) }

    suspend fun getAutoStart(): Boolean = getSettingOrDefault(AppSettingsKeys.AUTO_START, "false").toBoolean()

    suspend fun setAutoStart(enabled: Boolean) = setSetting(AppSettingsKeys.AUTO_START, enabled.toString())

    suspend fun getLogLevel(): String = getSettingOrDefault(AppSettingsKeys.LOG_LEVEL, "INFO")

    suspend fun setLogLevel(level: String) = setSetting(AppSettingsKeys.LOG_LEVEL, level)

    suspend fun getMaxLogEntries(): Int = getSettingOrDefault(AppSettingsKeys.MAX_LOG_ENTRIES, "1000").toIntOrNull() ?: 1000

    suspend fun setMaxLogEntries(count: Int) = setSetting(AppSettingsKeys.MAX_LOG_ENTRIES, count.toString())

    suspend fun getRequestTimeoutMs(): Int = getSettingOrDefault(AppSettingsKeys.REQUEST_TIMEOUT_MS, "60000").toIntOrNull() ?: 60000

    suspend fun setRequestTimeoutMs(timeout: Int) = setSetting(AppSettingsKeys.REQUEST_TIMEOUT_MS, timeout.toString())

    suspend fun getEnableStreaming(): Boolean = getSettingOrDefault(AppSettingsKeys.ENABLE_STREAMING, "true").toBoolean()

    suspend fun setEnableStreaming(enabled: Boolean) = setSetting(AppSettingsKeys.ENABLE_STREAMING, enabled.toString())

    suspend fun getDefaultModel(): String? = appSettingsDao.getDefaultModel()

    suspend fun setDefaultModel(model: String?) = model?.let { setSetting(AppSettingsKeys.DEFAULT_MODEL, it) } ?: run { appSettingsDao.delete(AppSettingsKeys.DEFAULT_MODEL) }

    suspend fun getRoutingStrategy(): String = getSettingOrDefault(AppSettingsKeys.ROUTING_STRATEGY, "balanced")

    suspend fun setRoutingStrategy(strategy: String) = setSetting(AppSettingsKeys.ROUTING_STRATEGY, strategy)
}
package com.freellm.android.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.freellm.android.data.db.ProviderEntity
import com.freellm.android.data.db.ProviderType
import com.freellm.android.data.db.RequestLogEntity
import com.freellm.android.data.model.ChatCompletionChunk
import com.freellm.android.data.model.ChatCompletionRequest
import com.freellm.android.data.model.ChatCompletionResponse
import com.freellm.android.data.model.ChatMessage
import com.freellm.android.data.model.ModelList
import com.freellm.android.data.repository.ProviderRepository
import com.freellm.android.server.provider.ProviderFactory
import com.freellm.android.service.ProxyForegroundService
import com.freellm.android.service.ProxyServerManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import io.ktor.utils.io.readUTF8Line
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: ProviderRepository,
    val serverManager: ProxyServerManager
) : ViewModel() {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    val isRunning: StateFlow<Boolean> = serverManager.isRunning
    val port: StateFlow<Int> = serverManager.port
    val requestCount: StateFlow<Long> = serverManager.requestCount
    val startTimeMs: StateFlow<Long> = serverManager.startTimeMs
    val activeProviders: StateFlow<List<String>> = serverManager.activeProviders
    val lastError: StateFlow<String?> = serverManager.lastError

    val providers: StateFlow<List<ProviderEntity>> = repository.getAllProviders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val logs: StateFlow<List<RequestLogEntity>> = repository.getLogs(limit = 200, offset = 0)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _autoStart = MutableStateFlow(false)
    val autoStart: StateFlow<Boolean> = _autoStart.asStateFlow()

    private val _enableStreaming = MutableStateFlow(true)
    val enableStreaming: StateFlow<Boolean> = _enableStreaming.asStateFlow()

    private val _requestTimeout = MutableStateFlow("60000")
    val requestTimeout: StateFlow<String> = _requestTimeout.asStateFlow()

    private val _routingStrategy = MutableStateFlow("BALANCED")
    val routingStrategy: StateFlow<String> = _routingStrategy.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _isChatLoading = MutableStateFlow(false)
    val isChatLoading: StateFlow<Boolean> = _isChatLoading.asStateFlow()

    private val _availableModels = MutableStateFlow(listOf("auto"))
    val availableModels: StateFlow<List<String>> = _availableModels.asStateFlow()

    private var lastRawApiKey: String = ""

    init {
        viewModelScope.launch(Dispatchers.IO) {
            serverManager.setPort(repository.getServerPort())
            _autoStart.value = repository.getAutoStart()
            _enableStreaming.value = repository.getEnableStreaming()
            _requestTimeout.value = repository.getRequestTimeoutMs().toString()
            _routingStrategy.value = repository.getRoutingStrategy().uppercase()
        }
    }

    fun toggleServer() {
        if (isRunning.value) {
            ProxyForegroundService.stopService(context)
        } else {
            ProxyForegroundService.startService(context)
        }
    }

    fun saveSettings(
        portText: String,
        apiKeyText: String,
        autoStartEnabled: Boolean,
        streamingEnabled: Boolean,
        timeoutText: String,
        strategy: String
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val parsedPort = portText.toIntOrNull()?.coerceIn(1024, 65535) ?: 8080
            val parsedTimeout = timeoutText.toIntOrNull()?.coerceAtLeast(1000) ?: 60000

            repository.setServerPort(parsedPort)
            serverManager.setPort(parsedPort)

            lastRawApiKey = apiKeyText.trim()
            if (lastRawApiKey.isNotEmpty()) {
                val hash = MessageDigest.getInstance("SHA-256")
                    .digest(lastRawApiKey.toByteArray())
                    .joinToString("") { "%02x".format(it) }
                repository.setUnifiedApiKeyHash(hash)
            } else {
                repository.setUnifiedApiKeyHash(null)
            }

            repository.setAutoStart(autoStartEnabled)
            _autoStart.value = autoStartEnabled

            repository.setEnableStreaming(streamingEnabled)
            _enableStreaming.value = streamingEnabled

            repository.setRequestTimeoutMs(parsedTimeout)
            _requestTimeout.value = parsedTimeout.toString()

            repository.setRoutingStrategy(strategy.lowercase())
            _routingStrategy.value = strategy.uppercase()

            if (isRunning.value) {
                ProxyForegroundService.reloadService(context)
            }
        }
    }

    fun addProvider(
        name: String,
        type: ProviderType,
        apiKey: String,
        baseUrl: String,
        models: String
    ) {
        if (name.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.addProvider(
                ProviderEntity(
                    name = name.trim(),
                    type = type,
                    apiKey = apiKey.trim(),
                    baseUrl = baseUrl.trim().takeIf { it.isNotEmpty() },
                    models = models.trim(),
                    enabled = true
                )
            )
            if (isRunning.value) {
                ProxyForegroundService.reloadService(context)
            }
        }
    }

    fun toggleProviderEnabled(provider: ProviderEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setProviderEnabled(provider.id, !provider.enabled)
            if (isRunning.value) {
                ProxyForegroundService.reloadService(context)
            }
        }
    }

    fun deleteProvider(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteProvider(id)
            if (isRunning.value) {
                ProxyForegroundService.reloadService(context)
            }
        }
    }

    fun clearLogs() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearLogs()
        }
    }

    fun refreshModels() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val client = ProviderFactory.createClient()
                val response = client.get("http://127.0.0.1:${port.value}/v1/models") {
                    if (lastRawApiKey.isNotEmpty()) {
                        headers { append("Authorization", "Bearer $lastRawApiKey") }
                    }
                }
                if (response.status.isSuccess()) {
                    val list = json.decodeFromString<ModelList>(response.bodyAsText())
                    val ids = list.data.map { it.id }.distinct()
                    if (ids.isNotEmpty()) {
                        _availableModels.value = ids
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    fun clearChat() {
        _chatMessages.value = emptyList()
    }

    fun sendTestMessage(text: String, model: String, temperature: Float, maxTokens: Int, stream: Boolean) {
        if (text.isBlank() || _isChatLoading.value) return
        val userMsg = ChatMessage.text("user", text.trim())
        val updated = _chatMessages.value + userMsg
        _chatMessages.value = updated
        _isChatLoading.value = true

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val client = ProviderFactory.createClient()
                val url = "http://127.0.0.1:${port.value}/v1/chat/completions"
                val req = ChatCompletionRequest(
                    model = model,
                    messages = updated,
                    temperature = temperature,
                    max_tokens = maxTokens,
                    stream = stream
                )
                val bodyJson = json.encodeToString(req)

                if (stream) {
                    val sb = StringBuilder()
                    _chatMessages.value = updated + ChatMessage.text("assistant", "")
                    client.preparePost(url) {
                        if (lastRawApiKey.isNotEmpty()) {
                            headers { append("Authorization", "Bearer $lastRawApiKey") }
                        }
                        setBody(TextContent(bodyJson, ContentType.Application.Json))
                    }.execute { response ->
                        if (!response.status.isSuccess()) {
                            throw IllegalStateException("HTTP ${response.status.value}: ${response.bodyAsText()}")
                        }
                        val channel = response.bodyAsChannel()
                        while (!channel.isClosedForRead) {
                            val line = channel.readUTF8Line() ?: break
                            val trimmed = line.trim()
                            if (trimmed.startsWith("data:")) {
                                val data = trimmed.removePrefix("data:").trim()
                                if (data == "[DONE]") break
                                runCatching {
                                    val chunk = json.decodeFromString<ChatCompletionChunk>(data)
                                    val delta = chunk.choices.firstOrNull()?.delta?.content
                                    if (!delta.isNullOrEmpty()) {
                                        sb.append(delta)
                                        _chatMessages.value = updated + ChatMessage.text("assistant", sb.toString())
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val response = client.post(url) {
                        if (lastRawApiKey.isNotEmpty()) {
                            headers { append("Authorization", "Bearer $lastRawApiKey") }
                        }
                        setBody(TextContent(bodyJson, ContentType.Application.Json))
                    }
                    val respText = response.bodyAsText()
                    if (!response.status.isSuccess()) {
                        throw IllegalStateException("HTTP ${response.status.value}: $respText")
                    }
                    val parsed = json.decodeFromString<ChatCompletionResponse>(respText)
                    val reply = parsed.choices.firstOrNull()?.message?.contentAsText() ?: "(empty)"
                    _chatMessages.value = updated + ChatMessage.text("assistant", reply)
                }
            } catch (e: Exception) {
                _chatMessages.value = updated + ChatMessage.text("assistant", "Błąd: ${e.message}")
            } finally {
                _isChatLoading.value = false
            }
        }
    }
}

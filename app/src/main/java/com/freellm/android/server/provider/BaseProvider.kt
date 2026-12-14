package com.freellm.android.server.provider

import com.freellm.android.data.model.*
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.plugins.logging.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.channels.Channel
import kotlinx.serialization.json.Json
import kotlinx.serialization.decodeFromString
import java.time.Instant
import java.util.UUID

abstract class BaseProvider(
    protected val config: ProviderConfig,
    protected val client: HttpClient,
    protected val json: Json = Json { ignoreUnknownKeys = true }
) : LLMProvider {

    override val id: String = config.id
    override val name: String = config.name
    override val type: ProviderType = config.type
    override val models: List<String> = config.models
    override val supportsVision: Boolean = config.supportsVision
    override val supportsTools: Boolean = config.supportsTools
    override val contextWindow: Int? = config.contextWindow
    override val isEnabled: Boolean = config.enabled
    override val priority: Int = config.priority

    protected val baseUrl: String = config.baseUrl ?: getDefaultBaseUrl()
    protected val apiKey: String = config.apiKey

    protected abstract fun getDefaultBaseUrl(): String
    protected abstract fun buildChatUrl(): String
    protected abstract fun buildModelsUrl(): String
    protected abstract fun buildHeaders(): Map<String, String>
    protected abstract fun transformRequest(request: ChatCompletionRequest): Any
    protected abstract fun parseResponse(response: Any): ChatCompletionResponse
    protected abstract fun parseStreamLine(line: String): ChatCompletionChunk?
    protected abstract fun parseModelsResponse(response: Any): List<Model>

    override suspend fun chatCompletion(request: ChatCompletionRequest): ChatCompletionResponse {
        val transformedRequest = transformRequest(request)
        val url = buildChatUrl()
        val headers = buildHeaders()

        val response = client.post(url) {
            headers.appendAll(headers)
            contentType(ContentType.Application.Json)
            setBody(transformedRequest)
        }

        return parseResponse(response.body())
    }

    override fun streamChatCompletion(request: ChatCompletionRequest): Flow<ChatCompletionChunk> = callbackFlow {
        val transformedRequest = transformRequest(request)
        val url = buildChatUrl()
        val headers = buildHeaders()

        val job = launch {
            try {
                client.executeRequest(HttpRequestBuilder().apply {
                    this.url(url)
                    this.method = HttpMethod.Post
                    this.headers.appendAll(headers)
                    this.contentType(ContentType.Application.Json)
                    this.setBody(transformedRequest)
                }).use { response ->
                    if (response.status.isSuccess()) {
                        response.bodyAsChannel().consumeEach { packet ->
                            val text = packet.readText(Charsets.UTF_8)
                            val lines = text.split("\n")
                            for (line in lines) {
                                val trimmed = line.trim()
                                if (trimmed.startsWith("data:")) {
                                    val data = trimmed.substring(5).trim()
                                    if (data == "[DONE]") {
                                        close()
                                        return@launch
                                    }
                                    try {
                                        val chunk = parseStreamLine(data)
                                        chunk?.let { trySend(it) }
                                    } catch (e: Exception) {
                                        // Skip malformed chunks
                                    }
                                }
                            }
                        }
                    } else {
                        val errorBody = response.bodyAsText()
                        throw ProviderException("HTTP ${response.status.value}: $errorBody")
                    }
                }
            } catch (e: Exception) {
                close(e)
            }
        }

        awaitClose { job.cancel() }
    }

    override suspend fun validateKey(): Boolean {
        try {
            val url = buildModelsUrl()
            val headers = buildHeaders()
            val response = client.get(url) {
                headers.appendAll(headers)
            }
            return response.status.isSuccess()
        } catch (e: Exception) {
            return false
        }
    }

    override suspend fun getModels(): List<Model> {
        try {
            val url = buildModelsUrl()
            val headers = buildHeaders()
            val response = client.get(url) {
                headers.appendAll(headers)
            }
            return parseModelsResponse(response.body())
        } catch (e: Exception) {
            return emptyList()
        }
    }

    protected fun generateId(): String = "chatcmpl-${UUID.randomUUID().toString().replace("-", "").substring(0, 24)}"
    protected fun currentTimestamp(): Long = Instant.now().epochSecond
}

class ProviderException(message: String, cause: Throwable? = null) : Exception(message, cause)
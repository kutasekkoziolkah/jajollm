package com.freellm.android.server.provider

import com.freellm.android.data.db.ProviderType
import com.freellm.android.data.model.ChatCompletionChunk
import com.freellm.android.data.model.ChatCompletionRequest
import com.freellm.android.data.model.ChatCompletionResponse
import com.freellm.android.data.model.Model
import io.ktor.client.HttpClient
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.Json
import java.time.Instant
import java.util.UUID

abstract class BaseProvider(
    protected val config: ProviderConfig,
    protected val client: HttpClient,
    protected val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }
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

    protected val baseUrl: String = (config.baseUrl?.takeIf { it.isNotBlank() } ?: getDefaultBaseUrl()).trimEnd('/')
    protected val apiKey: String = config.apiKey

    protected abstract fun getDefaultBaseUrl(): String
    protected abstract fun buildChatUrl(model: String, stream: Boolean = false): String
    protected abstract fun buildModelsUrl(): String
    protected abstract fun buildHeaders(): Map<String, String>
    protected abstract fun transformRequestJson(request: ChatCompletionRequest): String
    protected abstract fun parseResponse(responseBody: String, model: String): ChatCompletionResponse
    protected abstract fun parseStreamLine(line: String, model: String): ChatCompletionChunk?
    protected abstract fun parseModelsResponse(responseBody: String): List<Model>

    override suspend fun chatCompletion(request: ChatCompletionRequest): ChatCompletionResponse {
        val bodyJson = transformRequestJson(request)
        val url = buildChatUrl(request.model, stream = false)
        val hdrs = buildHeaders()

        val response = client.post(url) {
            headers {
                hdrs.forEach { (k, v) -> append(k, v) }
            }
            setBody(TextContent(bodyJson, ContentType.Application.Json))
        }

        val text = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw ProviderException("HTTP ${response.status.value}: $text")
        }
        return parseResponse(text, request.model)
    }

    override fun streamChatCompletion(request: ChatCompletionRequest): Flow<ChatCompletionChunk> = flow {
        val bodyJson = transformRequestJson(request)
        val url = buildChatUrl(request.model, stream = true)
        val hdrs = buildHeaders()

        client.preparePost(url) {
            headers {
                hdrs.forEach { (k, v) -> append(k, v) }
            }
            setBody(TextContent(bodyJson, ContentType.Application.Json))
        }.execute { response ->
            if (!response.status.isSuccess()) {
                val errorBody = response.bodyAsText()
                throw ProviderException("HTTP ${response.status.value}: $errorBody")
            }

            val channel = response.bodyAsChannel()
            while (!channel.isClosedForRead) {
                val line = channel.readUTF8Line() ?: break
                val trimmed = line.trim()
                if (trimmed.startsWith("data:")) {
                    val data = trimmed.removePrefix("data:").trim()
                    if (data == "[DONE]") break
                    if (data.isNotEmpty()) {
                        val chunk = parseStreamLine(data, request.model)
                        if (chunk != null) emit(chunk)
                    }
                }
            }
        }
    }

    override suspend fun validateKey(): Boolean {
        return try {
            val url = buildModelsUrl()
            val hdrs = buildHeaders()
            val response = client.get(url) {
                headers {
                    hdrs.forEach { (k, v) -> append(k, v) }
                }
            }
            response.status.isSuccess()
        } catch (_: Exception) {
            false
        }
    }

    override suspend fun getModels(): List<Model> {
        return try {
            val url = buildModelsUrl()
            val hdrs = buildHeaders()
            val response = client.get(url) {
                headers {
                    hdrs.forEach { (k, v) -> append(k, v) }
                }
            }
            if (!response.status.isSuccess()) return emptyList()
            parseModelsResponse(response.bodyAsText())
        } catch (_: Exception) {
            emptyList()
        }
    }

    protected fun generateId(): String = "chatcmpl-${UUID.randomUUID().toString().replace("-", "").take(24)}"
    protected fun currentTimestamp(): Long = Instant.now().epochSecond
}

class ProviderException(message: String, cause: Throwable? = null) : Exception(message, cause)

package com.freellm.android.server.provider

import com.freellm.android.data.model.*
import io.ktor.client.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.plugins.logging.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.decodeFromString

class OpenAICompatibleProvider(
    config: ProviderConfig,
    client: HttpClient
) : BaseProvider(config, client) {

    override fun getDefaultBaseUrl(): String = "https://api.openai.com/v1"

    override fun buildChatUrl(): String = "$baseUrl/chat/completions"

    override fun buildModelsUrl(): String = "$baseUrl/models"

    override fun buildHeaders(): Map<String, String> {
        return mapOf(
            "Authorization" to "Bearer $apiKey",
            "Content-Type" to "application/json"
        )
    }

    override fun transformRequest(request: ChatCompletionRequest): Any {
        return request
    }

    override fun parseResponse(response: Any): ChatCompletionResponse {
        val jsonString = when (response) {
            is String -> response
            else -> json.encodeToString(response)
        }
        return json.decodeFromString<ChatCompletionResponse>(jsonString)
    }

    override fun parseStreamLine(line: String): ChatCompletionChunk? {
        return try {
            json.decodeFromString<ChatCompletionChunk>(line)
        } catch (e: Exception) {
            null
        }
    }

    override fun parseModelsResponse(response: Any): List<Model> {
        val jsonString = when (response) {
            is String -> response
            else -> json.encodeToString(response)
        }
        val modelList = json.decodeFromString<ModelList>(jsonString)
        return modelList.data.map { model ->
            model.copy(
                ownedBy = name.toLowerCase(),
                available = true
            )
        }
    }
}
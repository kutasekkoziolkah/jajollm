package com.freellm.android.server.provider

import com.freellm.android.data.model.ChatCompletionChunk
import com.freellm.android.data.model.ChatCompletionRequest
import com.freellm.android.data.model.ChatCompletionResponse
import com.freellm.android.data.model.Model
import com.freellm.android.data.model.ModelList
import io.ktor.client.HttpClient
import kotlinx.serialization.encodeToString

class OpenAICompatibleProvider(
    config: ProviderConfig,
    client: HttpClient
) : BaseProvider(config, client) {

    override fun getDefaultBaseUrl(): String = "https://api.openai.com/v1"

    override fun buildChatUrl(model: String, stream: Boolean): String = "$baseUrl/chat/completions"

    override fun buildModelsUrl(): String = "$baseUrl/models"

    override fun buildHeaders(): Map<String, String> = buildMap {
        if (apiKey.isNotBlank()) {
            put("Authorization", "Bearer $apiKey")
        }
    }

    override fun transformRequestJson(request: ChatCompletionRequest): String {
        val targetModel = if (request.model == "auto" && config.models.isNotEmpty()) {
            config.models.first()
        } else {
            request.model
        }
        return json.encodeToString(request.copy(model = targetModel))
    }

    override fun parseResponse(responseBody: String, model: String): ChatCompletionResponse {
        return json.decodeFromString<ChatCompletionResponse>(responseBody)
    }

    override fun parseStreamLine(line: String, model: String): ChatCompletionChunk? {
        return try {
            json.decodeFromString<ChatCompletionChunk>(line)
        } catch (_: Exception) {
            null
        }
    }

    override fun parseModelsResponse(responseBody: String): List<Model> {
        val modelList = json.decodeFromString<ModelList>(responseBody)
        return modelList.data.map { model ->
            model.copy(
                owned_by = name.lowercase(),
                available = true
            )
        }
    }
}

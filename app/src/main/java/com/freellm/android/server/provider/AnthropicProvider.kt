package com.freellm.android.server.provider

import com.freellm.android.data.model.ChatCompletionChunk
import com.freellm.android.data.model.ChatCompletionRequest
import com.freellm.android.data.model.ChatCompletionResponse
import com.freellm.android.data.model.ChatMessage
import com.freellm.android.data.model.Choice
import com.freellm.android.data.model.ChunkChoice
import com.freellm.android.data.model.Delta
import com.freellm.android.data.model.Model
import com.freellm.android.data.model.Usage
import io.ktor.client.HttpClient
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

class AnthropicProvider(
    config: ProviderConfig,
    client: HttpClient
) : BaseProvider(config, client) {

    override fun getDefaultBaseUrl(): String = "https://api.anthropic.com/v1"

    private fun resolveModel(requested: String): String {
        return if (requested == "auto" || requested.isBlank()) {
            config.models.firstOrNull() ?: "claude-3-5-haiku-latest"
        } else {
            requested
        }
    }

    override fun buildChatUrl(model: String, stream: Boolean): String = "$baseUrl/messages"

    override fun buildModelsUrl(): String = "$baseUrl/models"

    override fun buildHeaders(): Map<String, String> = mapOf(
        "x-api-key" to apiKey,
        "anthropic-version" to "2023-06-01"
    )

    override fun transformRequestJson(request: ChatCompletionRequest): String {
        var systemPrompt: String? = null
        val messages = buildJsonArray {
            for (message in request.messages) {
                val text = message.contentAsText()
                if (message.role == "system" || message.role == "developer") {
                    systemPrompt = listOfNotNull(systemPrompt, text).joinToString("\n")
                } else if (message.role == "user" || message.role == "assistant") {
                    add(buildJsonObject {
                        put("role", message.role)
                        put("content", text)
                    })
                }
            }
        }

        val body = buildJsonObject {
            put("model", resolveModel(request.model))
            put("messages", messages)
            put("max_tokens", request.max_tokens ?: 4096)
            put("stream", request.stream == true)
            systemPrompt?.let { put("system", it) }
            request.temperature?.let { put("temperature", it) }
            request.top_p?.let { put("top_p", it) }
        }
        return body.toString()
    }

    override fun parseResponse(responseBody: String, model: String): ChatCompletionResponse {
        val parsed = json.parseToJsonElement(responseBody).jsonObject
        val contentArr = parsed["content"]?.jsonArray ?: JsonArray(emptyList())
        val text = contentArr.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }.joinToString("")
        val usageObj = parsed["usage"]?.jsonObject

        val usage = usageObj?.let {
            val input = it["input_tokens"]?.jsonPrimitive?.intOrNull ?: 0
            val output = it["output_tokens"]?.jsonPrimitive?.intOrNull ?: 0
            Usage(prompt_tokens = input, completion_tokens = output, total_tokens = input + output)
        }

        return ChatCompletionResponse(
            id = parsed["id"]?.jsonPrimitive?.contentOrNull ?: generateId(),
            model = parsed["model"]?.jsonPrimitive?.contentOrNull ?: resolveModel(model),
            choices = listOf(
                Choice(
                    index = 0,
                    message = ChatMessage.text("assistant", text),
                    finish_reason = parsed["stop_reason"]?.jsonPrimitive?.contentOrNull
                )
            ),
            usage = usage
        )
    }

    override fun parseStreamLine(line: String, model: String): ChatCompletionChunk? {
        return try {
            val parsed = json.parseToJsonElement(line).jsonObject
            when (parsed["type"]?.jsonPrimitive?.contentOrNull) {
                "content_block_delta" -> {
                    val text = parsed["delta"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull ?: ""
                    ChatCompletionChunk(
                        id = generateId(),
                        model = resolveModel(model),
                        choices = listOf(
                            ChunkChoice(
                                index = 0,
                                delta = Delta(content = text, role = "assistant")
                            )
                        )
                    )
                }
                "message_delta" -> {
                    val stopReason = parsed["delta"]?.jsonObject?.get("stop_reason")?.jsonPrimitive?.contentOrNull
                    ChatCompletionChunk(
                        id = generateId(),
                        model = resolveModel(model),
                        choices = listOf(
                            ChunkChoice(
                                index = 0,
                                delta = Delta(),
                                finish_reason = stopReason
                            )
                        )
                    )
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    override fun parseModelsResponse(responseBody: String): List<Model> {
        val parsed = json.parseToJsonElement(responseBody).jsonObject
        val models = parsed["data"]?.jsonArray ?: return emptyList()
        return models.mapNotNull { el ->
            val obj = el.jsonObject
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val displayName = obj["display_name"]?.jsonPrimitive?.contentOrNull ?: id
            Model(
                id = id,
                name = displayName,
                owned_by = "anthropic",
                context_window = 200000,
                context_length = 200000,
                available = true
            )
        }
    }
}

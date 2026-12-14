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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

class GoogleProvider(
    config: ProviderConfig,
    client: HttpClient
) : BaseProvider(config, client) {

    override fun getDefaultBaseUrl(): String = "https://generativelanguage.googleapis.com/v1beta"

    private fun resolveModel(requested: String): String {
        return if (requested == "auto" || requested.isBlank()) {
            config.models.firstOrNull() ?: "gemini-2.0-flash"
        } else {
            requested
        }
    }

    override fun buildChatUrl(model: String, stream: Boolean): String {
        val target = resolveModel(model)
        val action = if (stream) "streamGenerateContent?alt=sse&key=$apiKey" else "generateContent?key=$apiKey"
        return "$baseUrl/models/$target:$action"
    }

    override fun buildModelsUrl(): String = "$baseUrl/models?key=$apiKey"

    override fun buildHeaders(): Map<String, String> = emptyMap()

    override fun transformRequestJson(request: ChatCompletionRequest): String {
        var systemText: String? = null
        val contents = buildJsonArray {
            for (message in request.messages) {
                val text = message.contentAsText()
                if (message.role == "system" || message.role == "developer") {
                    systemText = listOfNotNull(systemText, text).joinToString("\n")
                } else if (message.role == "user" || message.role == "assistant") {
                    val role = if (message.role == "assistant") "model" else "user"
                    add(buildJsonObject {
                        put("role", role)
                        put("parts", buildJsonArray {
                            add(buildJsonObject { put("text", text) })
                        })
                    })
                }
            }
        }

        val body = buildJsonObject {
            put("contents", contents)
            systemText?.let { sys ->
                put("system_instruction", buildJsonObject {
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", sys) })
                    })
                })
            }
            put("generationConfig", buildJsonObject {
                request.temperature?.let { put("temperature", it) }
                request.top_p?.let { put("topP", it) }
                request.max_tokens?.let { put("maxOutputTokens", it) }
            })
        }
        return body.toString()
    }

    override fun parseResponse(responseBody: String, model: String): ChatCompletionResponse {
        val parsed = json.parseToJsonElement(responseBody).jsonObject
        val candidates = parsed["candidates"]?.jsonArray ?: JsonArray(emptyList())
        val usageMeta = parsed["usageMetadata"]?.jsonObject

        val choices = candidates.mapIndexed { index, el ->
            val cand = el.jsonObject
            val parts = cand["content"]?.jsonObject?.get("parts")?.jsonArray ?: JsonArray(emptyList())
            val text = parts.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }.joinToString("")
            val finishReason = cand["finishReason"]?.jsonPrimitive?.contentOrNull?.lowercase()
            Choice(
                index = index,
                message = ChatMessage.text("assistant", text),
                finish_reason = finishReason
            )
        }

        val usage = usageMeta?.let {
            Usage(
                prompt_tokens = it["promptTokenCount"]?.jsonPrimitive?.intOrNull ?: 0,
                completion_tokens = it["candidatesTokenCount"]?.jsonPrimitive?.intOrNull ?: 0,
                total_tokens = it["totalTokenCount"]?.jsonPrimitive?.intOrNull ?: 0
            )
        }

        return ChatCompletionResponse(
            id = generateId(),
            model = resolveModel(model),
            choices = choices,
            usage = usage
        )
    }

    override fun parseStreamLine(line: String, model: String): ChatCompletionChunk? {
        return try {
            val parsed = json.parseToJsonElement(line).jsonObject
            val cand = parsed["candidates"]?.jsonArray?.firstOrNull()?.jsonObject ?: return null
            val parts = cand["content"]?.jsonObject?.get("parts")?.jsonArray ?: JsonArray(emptyList())
            val text = parts.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }.joinToString("")
            val finishReason = cand["finishReason"]?.jsonPrimitive?.contentOrNull?.lowercase()

            ChatCompletionChunk(
                id = generateId(),
                model = resolveModel(model),
                choices = listOf(
                    ChunkChoice(
                        index = 0,
                        delta = Delta(content = text, role = "assistant"),
                        finish_reason = finishReason
                    )
                )
            )
        } catch (_: Exception) {
            null
        }
    }

    override fun parseModelsResponse(responseBody: String): List<Model> {
        val parsed = json.parseToJsonElement(responseBody).jsonObject
        val models = parsed["models"]?.jsonArray ?: return emptyList()
        return models.mapNotNull { el ->
            val obj = el.jsonObject
            val fullName = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val displayName = obj["displayName"]?.jsonPrimitive?.contentOrNull ?: fullName
            val inputLimit = obj["inputTokenLimit"]?.jsonPrimitive?.intOrNull
            val modelId = fullName.substringAfterLast("/")
            Model(
                id = modelId,
                name = displayName,
                owned_by = "google",
                context_window = inputLimit,
                context_length = inputLimit,
                available = true
            )
        }
    }
}

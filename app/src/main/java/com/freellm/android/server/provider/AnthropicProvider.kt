package com.freellm.android.server.provider

import com.freellm.android.data.model.*
import io.ktor.client.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.plugins.logging.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.serialization.json.Json

class AnthropicProvider(
    config: ProviderConfig,
    client: HttpClient
) : BaseProvider(config, client) {

    override fun getDefaultBaseUrl(): String = "https://api.anthropic.com/v1"

    override fun buildChatUrl(): String = "$baseUrl/messages"

    override fun buildModelsUrl(): String = "$baseUrl/models"

    override fun buildHeaders(): Map<String, String> {
        return mapOf(
            "x-api-key" to apiKey,
            "anthropic-version" to "2023-06-01",
            "Content-Type" to "application/json"
        )
    }

    override fun transformRequest(request: ChatCompletionRequest): Map<String, Any> {
        val messages = mutableListOf<Map<String, Any>>()
        var systemPrompt: String? = null

        for (message in request.messages) {
            when (message.role) {
                "system" -> {
                    systemPrompt = contentToString(message.content)
                }
                "user", "assistant" -> {
                    val content = message.content
                    val contentBlocks = mutableListOf<Map<String, Any>>()
                    if (content is String) {
                        contentBlocks.add(mapOf("type" to "text", "text" to content))
                    } else if (content is List<*>) {
                        for (block in content) {
                            if (block is ContentBlock) {
                                when (block.type) {
                                    "text" -> contentBlocks.add(mapOf("type" to "text", "text" to block.text))
                                    "image_url" -> block.image_url?.let { contentBlocks.add(mapOf("type" to "image", "source" to mapOf("type" to "base64", "media_type" to "image/jpeg", "data" to it.url.substringAfter(",")))) }
                                }
                            }
                        }
                    }
                    if (contentBlocks.isNotEmpty()) {
                        messages.add(mapOf("role" to message.role, "content" to contentBlocks))
                    }
                }
                "tool" -> {
                    // Tool results
                    messages.add(mapOf(
                        "role" to "user",
                        "content" to listOf(mapOf(
                            "type" to "tool_result",
                            "tool_use_id" to message.tool_call_id,
                            "content" to contentToString(message.content)
                        ))
                    ))
                }
            }
        }

        val tools = request.tools?.map { tool ->
            mapOf(
                "name" to tool.function.name,
                "description" to tool.function.description ?: "",
                "input_schema" to tool.function.parameters
            )
        }

        val toolChoice = request.tool_choice?.let {
            when (it) {
                is String -> when (it) {
                    "none" -> mapOf("type" to "none")
                    "auto" -> mapOf("type" to "auto")
                    "required" -> mapOf("type" to "any")
                    else -> null
                }
                is ToolChoice -> it.function?.let { mapOf("type" to "tool", "name" to it.name) }
                else -> null
            }
        }

        val requestBody = mutableMapOf<String, Any>(
            "model" to (config.models.firstOrNull() ?: "claude-3-haiku-20240307"),
            "messages" to messages,
            "max_tokens" to (request.max_tokens ?: 4096),
            "stream" to (request.stream == true)
        )
        systemPrompt?.let { requestBody["system"] = it }
        request.temperature?.let { requestBody["temperature"] = it }
        request.top_p?.let { requestBody["top_p"] = it }
        request.stop?.let {
            val stops = when (it) {
                is String -> listOf(it)
                is List<*> -> it.map { it.toString() }
                else -> emptyList()
            }
            if (stops.isNotEmpty()) requestBody["stop_sequences"] = stops
        }
        tools?.ifNotNull { requestBody["tools"] = it }
        toolChoice?.let { requestBody["tool_choice"] = it }

        return requestBody
    }

    override fun parseResponse(response: Any): ChatCompletionResponse {
        val jsonString = when (response) {
            is String -> response
            else -> json.encodeToString(response)
        }

        val parsed = json.decodeFromString<Map<String, Any>>(jsonString)
        val content = parsed["content"] as? List<*> ?: emptyList()
        val usage = parsed["usage"] as? Map<String, Any>

        val text = content.mapNotNull { (it as Map<String, Any>)["text"] as? String }.joinToString("\n")
        val toolCalls = content.mapNotNull { block ->
            val blockMap = block as Map<String, Any>
            if (blockMap["type"] == "tool_use") {
                val id = blockMap["id"] as? String ?: ""
                val name = blockMap["name"] as? String ?: ""
                val input = blockMap["input"] as? Map<String, Any> ?: emptyMap()
                ToolCall(
                    id = id,
                    function = FunctionCall(name = name, arguments = json.encodeToString(input))
                )
            } else null
        }

        val message = ChatMessage(
            role = "assistant",
            content = text,
            tool_calls = toolCalls.ifEmpty { null }
        )

        val usageObj = usage?.let {
            Usage(
                prompt_tokens = (it["input_tokens"] as? Int) ?: 0,
                completion_tokens = (it["output_tokens"] as? Int) ?: 0,
                total_tokens = ((it["input_tokens"] as? Int) ?: 0) + ((it["output_tokens"] as? Int) ?: 0)
            )
        }

        return ChatCompletionResponse(
            id = parsed["id"] as? String ?: generateId(),
            model = parsed["model"] as? String ?: config.models.firstOrNull() ?: "claude-3-haiku-20240307",
            choices = listOf(Choice(index = 0, message = message, finish_reason = parsed["stop_reason"] as? String)),
            usage = usageObj
        )
    }

    override fun parseStreamLine(line: String): ChatCompletionChunk? {
        return try {
            val parsed = json.decodeFromString<Map<String, Any>>(line)
            val eventType = parsed["type"] as? String

            when (eventType) {
                "content_block_delta" -> {
                    val delta = parsed["delta"] as? Map<String, Any>
                    val text = delta?.get("text") as? String ?: ""
                    ChatCompletionChunk(
                        id = generateId(),
                        model = config.models.firstOrNull() ?: "claude-3-haiku-20240307",
                        choices = listOf(ChunkChoice(
                            index = 0,
                            delta = Delta(content = text, role = "assistant")
                        ))
                    )
                }
                "message_delta" -> {
                    val delta = parsed["delta"] as? Map<String, Any>
                    val stopReason = delta?.get("stop_reason") as? String
                    ChatCompletionChunk(
                        id = generateId(),
                        model = config.models.firstOrNull() ?: "claude-3-haiku-20240307",
                        choices = listOf(ChunkChoice(
                            index = 0,
                            delta = Delta(),
                            finish_reason = stopReason
                        ))
                    )
                }
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }

    override fun parseModelsResponse(response: Any): List<Model> {
        val jsonString = when (response) {
            is String -> response
            else -> json.encodeToString(response)
        }

        val parsed = json.decodeFromString<Map<String, Any>>(jsonString)
        val models = parsed["data"] as? List<*> ?: emptyList()

        return models.mapNotNull { model ->
            val modelMap = model as Map<String, Any>
            val id = modelMap["id"] as? String ?: return@mapNotNull null
            val displayName = modelMap["display_name"] as? String ?: id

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

    private fun contentToString(content: Any?): String {
        return when (content) {
            null -> ""
            is String -> content
            is List<*> -> content.mapNotNull { (it as? ContentBlock)?.text }.joinToString("\n")
            else -> content.toString()
        }
    }
}
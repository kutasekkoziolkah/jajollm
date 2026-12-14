package com.freellm.android.server.provider

import com.freellm.android.data.model.*
import io.ktor.client.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.plugins.logging.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.decodeFromString

class GoogleProvider(
    config: ProviderConfig,
    client: HttpClient
) : BaseProvider(config, client) {

    override fun getDefaultBaseUrl(): String = "https://generativelanguage.googleapis.com/v1beta"

    override fun buildChatUrl(): String {
        val model = config.models.firstOrNull() ?: "gemini-pro"
        return "$baseUrl/models/$model:generateContent?key=$apiKey"
    }

    override fun buildModelsUrl(): String = "$baseUrl/models?key=$apiKey"

    override fun buildHeaders(): Map<String, String> {
        return mapOf(
            "Content-Type" to "application/json"
        )
    }

    override fun transformRequest(request: ChatCompletionRequest): Map<String, Any> {
        val contents = mutableListOf<Map<String, Any>>()
        var systemInstruction: Map<String, Any>? = null

        for (message in request.messages) {
            when (message.role) {
                "system" -> {
                    systemInstruction = mapOf(
                        "parts" to listOf(mapOf("text" to contentToString(message.content)))
                    )
                }
                "user", "assistant" -> {
                    val role = if (message.role == "assistant") "model" else "user"
                    val parts = mutableListOf<Map<String, Any>>()
                    val content = message.content
                    if (content is String) {
                        parts.add(mapOf("text" to content))
                    } else if (content is List<*>) {
                        for (block in content) {
                            if (block is ContentBlock) {
                                when (block.type) {
                                    "text" -> parts.add(mapOf("text" to block.text))
                                    "image_url" -> block.image_url?.let { parts.add(mapOf("inline_data" to mapOf("mime_type" to "image/jpeg", "data" to it.url))) }
                                }
                            }
                        }
                    }
                    if (parts.isNotEmpty()) {
                        contents.add(mapOf("role" to role, "parts" to parts))
                    }
                }
                "tool" -> {
                    // Tool results - add as user message with function response
                    contents.add(mapOf(
                        "role" to "user",
                        "parts" to listOf(mapOf(
                            "function_response" to mapOf(
                                "name" to message.name,
                                "response" to mapOf("content" to contentToString(message.content))
                            )
                        ))
                    ))
                }
            }
        }

        val generationConfig = mutableMapOf<String, Any>()
        request.temperature?.let { generationConfig["temperature"] = it }
        request.top_p?.let { generationConfig["top_p"] = it }
        request.max_tokens?.let { generationConfig["max_output_tokens"] = it }
        request.stop?.let {
            val stops = when (it) {
                is String -> listOf(it)
                is List<*> -> it.map { it.toString() }
                else -> emptyList()
            }
            if (stops.isNotEmpty()) generationConfig["stop_sequences"] = stops
        }

        val tools = request.tools?.map { tool ->
            mapOf(
                "function_declarations" to listOf(mapOf(
                    "name" to tool.function.name,
                    "description" to tool.function.description,
                    "parameters" to tool.function.parameters
                ))
            )
        }

        val toolConfig = request.tool_choice?.let {
            when (it) {
                is String -> when (it) {
                    "none" -> mapOf("mode" to "NONE")
                    "auto" -> mapOf("mode" to "AUTO")
                    "required" -> mapOf("mode" to "ANY")
                    else -> null
                }
                is ToolChoice -> it.function?.let { mapOf("mode" to "ANY", "allowed_function_names" to listOf(it.name)) }
                else -> null
            }
        }

        val requestBody = mutableMapOf<String, Any>(
            "contents" to contents,
            "generation_config" to generationConfig
        )
        systemInstruction?.let { requestBody["system_instruction"] = it }
        tools?.ifNotNull { requestBody["tools"] = it }
        toolConfig?.let { requestBody["tool_config"] = it }

        return requestBody
    }

    override fun parseResponse(response: Any): ChatCompletionResponse {
        val jsonString = when (response) {
            is String -> response
            else -> json.encodeToString(response)
        }

        val parsed = json.decodeFromString<Map<String, Any>>(jsonString)
        val candidates = parsed["candidates"] as? List<*> ?: emptyList()
        val usage = parsed["usageMetadata"] as? Map<String, Any>

        val choices = candidates.mapIndexed { index, candidate ->
            val candidateMap = candidate as Map<String, Any>
            val content = candidateMap["content"] as? Map<String, Any>
            val parts = content?.get("parts") as? List<*> ?: emptyList()
            val text = parts.mapNotNull { (it as Map<String, Any>)["text"] as? String }.joinToString("\n")
            val finishReason = candidateMap["finishReason"] as? String

            Choice(
                index = index,
                message = ChatMessage(
                    role = "assistant",
                    content = text
                ),
                finish_reason = finishReason?.lowercase()
            )
        }

        val usageObj = usage?.let {
            Usage(
                prompt_tokens = (it["promptTokenCount"] as? Int) ?: 0,
                completion_tokens = (it["candidatesTokenCount"] as? Int) ?: 0,
                total_tokens = (it["totalTokenCount"] as? Int) ?: 0
            )
        }

        return ChatCompletionResponse(
            id = generateId(),
            model = config.models.firstOrNull() ?: "gemini-pro",
            choices = choices,
            usage = usageObj
        )
    }

    override fun parseStreamLine(line: String): ChatCompletionChunk? {
        // Gemini doesn't use SSE by default, but we can parse the response
        return try {
            val parsed = json.decodeFromString<Map<String, Any>>(line)
            val candidates = parsed["candidates"] as? List<*> ?: emptyList()
            val candidate = candidates.firstOrNull() as? Map<String, Any>
            val content = candidate?.get("content") as? Map<String, Any>
            val parts = content?.get("parts") as? List<*> ?: emptyList()
            val text = parts.mapNotNull { (it as Map<String, Any>)["text"] as? String }.joinToString("\n")
            val finishReason = candidate?.get("finishReason") as? String

            ChatCompletionChunk(
                id = generateId(),
                model = config.models.firstOrNull() ?: "gemini-pro",
                choices = listOf(ChunkChoice(
                    index = 0,
                    delta = Delta(content = text, role = "assistant"),
                    finish_reason = finishReason?.lowercase()
                ))
            )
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
        val models = parsed["models"] as? List<*> ?: emptyList()

        return models.mapNotNull { model ->
            val modelMap = model as Map<String, Any>
            val name = modelMap["name"] as? String ?: return@mapNotNull null
            val displayName = modelMap["displayName"] as? String ?: name
            val version = modelMap["version"] as? String
            val inputTokenLimit = modelMap["inputTokenLimit"] as? Int
            val outputTokenLimit = modelMap["outputTokenLimit"] as? Int

            // Extract model ID from name (e.g., "models/gemini-1.5-pro" -> "gemini-1.5-pro")
            val modelId = name.substringAfterLast("/")

            Model(
                id = modelId,
                name = displayName,
                owned_by = "google",
                context_window = inputTokenLimit,
                context_length = inputTokenLimit,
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
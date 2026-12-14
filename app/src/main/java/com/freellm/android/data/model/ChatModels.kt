package com.freellm.android.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class ChatMessage(
    val role: String,
    val content: JsonElement? = null,
    val name: String? = null,
    val tool_calls: List<ToolCall>? = null,
    val tool_call_id: String? = null,
    val reasoning_content: String? = null,
    val partial: Boolean? = null
) {
    fun contentAsText(): String {
        val el = content ?: return ""
        return when {
            el is JsonPrimitive -> el.contentOrNull ?: ""
            else -> try {
                el.jsonArray.mapNotNull { item ->
                    item.jsonObject["text"]?.jsonPrimitive?.contentOrNull
                }.joinToString("\n")
            } catch (_: Exception) {
                el.toString()
            }
        }
    }

    companion object {
        fun text(role: String, text: String): ChatMessage =
            ChatMessage(role = role, content = JsonPrimitive(text))
    }
}

@Serializable
data class ContentBlock(
    val type: String,
    val text: String? = null,
    val image_url: ImageUrl? = null
)

@Serializable
data class ImageUrl(
    val url: String,
    val detail: String? = null
)

@Serializable
data class ToolCall(
    val id: String,
    val type: String = "function",
    val function: FunctionCall
)

@Serializable
data class FunctionCall(
    val name: String,
    val arguments: String
)

@Serializable
data class ChatCompletionRequest(
    val model: String,
    val messages: List<ChatMessage>,
    val temperature: Float? = null,
    val top_p: Float? = null,
    val n: Int? = null,
    val stream: Boolean? = null,
    val stop: JsonElement? = null,
    val max_tokens: Int? = null,
    val presence_penalty: Float? = null,
    val frequency_penalty: Float? = null,
    val logit_bias: Map<String, Float>? = null,
    val user: String? = null,
    val tools: List<Tool>? = null,
    val tool_choice: JsonElement? = null,
    val parallel_tool_calls: Boolean? = null,
    val stream_options: StreamOptions? = null,
    val response_format: ResponseFormat? = null,
    val seed: Long? = null
)

@Serializable
data class Tool(
    val type: String = "function",
    val function: FunctionDefinition
)

@Serializable
data class FunctionDefinition(
    val name: String,
    val description: String? = null,
    val parameters: JsonObject? = null
)

@Serializable
data class ToolChoice(
    val type: String,
    val function: FunctionReference? = null
)

@Serializable
data class FunctionReference(
    val name: String
)

@Serializable
data class StreamOptions(
    val include_usage: Boolean? = null
)

@Serializable
data class ResponseFormat(
    val type: String,
    val json_schema: JsonSchema? = null
)

@Serializable
data class JsonSchema(
    val name: String,
    val schema: JsonObject,
    val strict: Boolean? = null
)

@Serializable
data class ChatCompletionResponse(
    val id: String,
    @SerialName("object") val obj: String = "chat.completion",
    val created: Long = System.currentTimeMillis() / 1000,
    val model: String,
    val choices: List<Choice>,
    val usage: Usage? = null,
    val system_fingerprint: String? = null
)

@Serializable
data class Choice(
    val index: Int,
    val message: ChatMessage,
    val finish_reason: String? = null,
    val logprobs: JsonElement? = null
)

@Serializable
data class Usage(
    val prompt_tokens: Int,
    val completion_tokens: Int,
    val total_tokens: Int,
    val prompt_tokens_details: PromptTokensDetails? = null,
    val completion_tokens_details: CompletionTokensDetails? = null
)

@Serializable
data class PromptTokensDetails(
    val cached_tokens: Int? = null
)

@Serializable
data class CompletionTokensDetails(
    val reasoning_tokens: Int? = null
)

@Serializable
data class ChatCompletionChunk(
    val id: String,
    @SerialName("object") val obj: String = "chat.completion.chunk",
    val created: Long = System.currentTimeMillis() / 1000,
    val model: String,
    val choices: List<ChunkChoice>,
    val system_fingerprint: String? = null
)

@Serializable
data class ChunkChoice(
    val index: Int,
    val delta: Delta,
    val finish_reason: String? = null,
    val logprobs: JsonElement? = null
)

@Serializable
data class Delta(
    val role: String? = null,
    val content: String? = null,
    val tool_calls: List<ToolCallDelta>? = null,
    val reasoning_content: String? = null
)

@Serializable
data class ToolCallDelta(
    val index: Int,
    val id: String? = null,
    val type: String? = null,
    val function: FunctionCallDelta? = null
)

@Serializable
data class FunctionCallDelta(
    val name: String? = null,
    val arguments: String? = null
)

@Serializable
data class ModelList(
    @SerialName("object") val obj: String = "list",
    val data: List<Model>
)

@Serializable
data class Model(
    val id: String,
    @SerialName("object") val obj: String = "model",
    val created: Long = System.currentTimeMillis() / 1000,
    val owned_by: String = "freellm",
    val name: String? = null,
    val context_window: Int? = null,
    val context_length: Int? = null,
    val max_context_window: Int? = null,
    val available: Boolean = true,
    val unavailable_reason: String? = null,
    val execution_status: String? = null,
    val supported_parameters: List<String>? = null
)

@Serializable
data class ErrorResponse(
    val error: ErrorDetail
)

@Serializable
data class ErrorDetail(
    val message: String,
    val type: String,
    val code: String? = null,
    val param: String? = null
)

@Serializable
data class HealthResponse(
    val status: String = "ok",
    val timestamp: String = java.time.Instant.now().toString()
)

@Serializable
data class UsageResponse(
    @SerialName("object") val obj: String = "usage",
    val month: String,
    val resetsAt: String,
    val requests: Long,
    val tokens: Long,
    val byPlatform: List<PlatformUsage>,
    val byKey: List<KeyUsage>
)

@Serializable
data class PlatformUsage(
    val platform: String,
    val requests: Long,
    val tokens: Long
)

@Serializable
data class KeyUsage(
    val keyId: Long,
    val platform: String,
    val label: String,
    val enabled: Boolean,
    val requests: Long,
    val tokens: Long,
    val requestCap: Long? = null,
    val tokenCap: Long? = null
)

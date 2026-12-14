package com.freellm.android.data.model

import kotlinx.serialization.Serializable

@Serializable
data class ChatMessage(
    val role: String,
    val content: Any?, // Can be String or List<ContentBlock>
    val name: String? = null,
    val tool_calls: List<ToolCall>? = null,
    val tool_call_id: String? = null,
    val reasoning_content: String? = null,
    val partial: Boolean? = null
)

@Serializable
data class ContentBlock(
    val type: String, // "text", "image_url", etc.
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
    val arguments: String // JSON string
)

@Serializable
data class ChatCompletionRequest(
    val model: String,
    val messages: List<ChatMessage>,
    val temperature: Float? = null,
    val top_p: Float? = null,
    val n: Int? = null,
    val stream: Boolean? = null,
    val stop: Any? = null, // String or List<String>
    val max_tokens: Int? = null,
    val presence_penalty: Float? = null,
    val frequency_penalty: Float? = null,
    val logit_bias: Map<String, Float>? = null,
    val user: String? = null,
    val tools: List<Tool>? = null,
    val tool_choice: Any? = null, // String or ToolChoice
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
    val parameters: Map<String, Any> // JSON Schema
)

@Serializable
data class ToolChoice(
    val type: String, // "none", "auto", "required", "function"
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
    val type: String, // "text", "json_object", "json_schema"
    val json_schema: JsonSchema? = null
)

@Serializable
data class JsonSchema(
    val name: String,
    val schema: Map<String, Any>,
    val strict: Boolean? = null
)

@Serializable
data class ChatCompletionResponse(
    val id: String,
    val object: String = "chat.completion",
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
    val logprobs: Any? = null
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

// Streaming
@Serializable
data class ChatCompletionChunk(
    val id: String,
    val object: String = "chat.completion.chunk",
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
    val logprobs: Any? = null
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

// Models endpoint
@Serializable
data class ModelList(
    val object: String = "list",
    val data: List<Model>
)

@Serializable
data class Model(
    val id: String,
    val object: String = "model",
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

// Error response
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

// Health check
@Serializable
data class HealthResponse(
    val status: String = "ok",
    val timestamp: String = java.time.Instant.now().toString()
)

// Usage
@Serializable
data class UsageResponse(
    val object: String = "usage",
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
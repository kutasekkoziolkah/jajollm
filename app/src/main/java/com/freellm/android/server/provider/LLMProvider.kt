package com.freellm.android.server.provider

import com.freellm.android.data.model.*
import kotlinx.coroutines.flow.Flow

interface LLMProvider {
    val id: String
    val name: String
    val type: ProviderType
    val models: List<String>
    val supportsVision: Boolean
    val supportsTools: Boolean
    val contextWindow: Int?
    val isEnabled: Boolean
    val priority: Int

    suspend fun chatCompletion(request: ChatCompletionRequest): ChatCompletionResponse
    suspend fun streamChatCompletion(request: ChatCompletionRequest): Flow<ChatCompletionChunk>
    suspend fun validateKey(): Boolean
    suspend fun getModels(): List<Model>
}

enum class ProviderType {
    OPENAI,
    GOOGLE,
    ANTHROPIC,
    CUSTOM,
    OPENAI_COMPATIBLE
}

data class ProviderConfig(
    val id: String,
    val name: String,
    val type: ProviderType,
    val apiKey: String,
    val baseUrl: String? = null,
    val models: List<String> = emptyList(),
    val enabled: Boolean = true,
    val priority: Int = 0,
    val rpmLimit: Int? = null,
    val rpdLimit: Int? = null,
    val tpmLimit: Int? = null,
    val tpdLimit: Int? = null,
    val supportsVision: Boolean = false,
    val supportsTools: Boolean = false,
    val contextWindow: Int? = null
)
package com.freellm.android.server.provider

import com.freellm.android.data.db.ProviderType
import com.freellm.android.data.model.ChatCompletionChunk
import com.freellm.android.data.model.ChatCompletionRequest
import com.freellm.android.data.model.ChatCompletionResponse
import com.freellm.android.data.model.Model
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
    fun streamChatCompletion(request: ChatCompletionRequest): Flow<ChatCompletionChunk>
    suspend fun validateKey(): Boolean
    suspend fun getModels(): List<Model>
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

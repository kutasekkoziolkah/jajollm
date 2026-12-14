package com.freellm.android.server.provider

import com.freellm.android.data.db.ProviderEntity
import com.freellm.android.data.db.ProviderType
import io.ktor.client.*
import io.ktor.client.engine.okhttp.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.plugins.logging.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.serialization.json.Json

object ProviderFactory {

    private val json = Json { ignoreUnknownKeys = true }

    private val sharedClient: HttpClient by lazy {
        HttpClient(OkHttp) {
            install(ContentNegotiation) {
                json(json)
            }
            install(Logging) {
                level = LogLevel.NONE
            }
            expectSuccess = false
        }
    }

    fun createProvider(entity: ProviderEntity): LLMProvider {
        val config = ProviderConfig(
            id = entity.id.toString(),
            name = entity.name,
            type = entity.type,
            apiKey = entity.apiKey,
            baseUrl = entity.baseUrl,
            models = entity.models.split(",").map { it.trim() }.filter { it.isNotEmpty() },
            enabled = entity.enabled,
            priority = entity.priority,
            rpmLimit = entity.rpmLimit,
            rpdLimit = entity.rpdLimit,
            tpmLimit = entity.tpmLimit,
            tpdLimit = entity.tpdLimit,
            supportsVision = entity.supportsVision,
            supportsTools = entity.supportsTools,
            contextWindow = entity.contextWindow
        )

        return when (entity.type) {
            ProviderType.OPENAI, ProviderType.OPENAI_COMPATIBLE, ProviderType.CUSTOM -> {
                OpenAICompatibleProvider(config, sharedClient)
            }
            ProviderType.GOOGLE -> {
                GoogleProvider(config, sharedClient)
            }
            ProviderType.ANTHROPIC -> {
                AnthropicProvider(config, sharedClient)
            }
        }
    }

    fun createClient(): HttpClient = sharedClient
}
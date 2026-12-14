package com.freellm.android.server.route

import com.freellm.android.data.model.*
import com.freellm.android.server.provider.LLMProvider
import com.freellm.android.server.routing.Router
import com.freellm.android.server.routing.RouteAttempt
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.call.*
import io.ktor.server.call.logging.*
import io.ktor.server.contentnegotiation.*
import io.ktor.server.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.websocket.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID

class ProxyServer(
    private val providers: List<LLMProvider>,
    private val router: Router,
    private val unifiedApiKeyHash: String?,
    private val requestLogger: (RequestLogEntry) -> Unit
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val requestCount = AtomicLong(0)
    private val startTime = System.currentTimeMillis()

    private val activeProviders = MutableStateFlow(providers.filter { it.isEnabled }.map { it.name })
    val activeProvidersFlow = activeProviders.asStateFlow()

    fun getRequestCount(): Long = requestCount.get()
    fun getUptime(): Long = System.currentTimeMillis() - startTime

    fun createRouting(): Routing {
        return routing {
            // CORS
            install(CORS) {
                anyHost()
                allowMethods = setOf(HttpMethod.Get, HttpMethod.Post, HttpMethod.Options, HttpMethod.Put, HttpMethod.Delete)
                allowHeaders = setOf("Authorization", "Content-Type", "X-Request-ID")
                exposeHeaders = setOf("X-Request-ID")
            }

            // Authentication for /v1 endpoints
            authenticate("unified-key") {
                jwt("unified-key") {
                    realm = "FreeLLM Proxy"
                    verifier(unifiedApiKeyHash?.let { UnifiedKeyVerifier(it) } ?: NoOpVerifier())
                    validate { credential ->
                        if (credential is JWTPrincipal) {
                            JWTPrincipal(credential.payload)
                        } else {
                            null
                        }
                    }
                }
            }

            // Health check (no auth)
            get("/v1/health") {
                call.respond(HealthResponse())
            }

            // Models endpoint
            get("/v1/models") {
                val auth = call.authentication.principal<JWTPrincipal>()
                if (unifiedApiKeyHash != null && auth == null) {
                    call.respond(HttpStatusCode.Unauthorized, ErrorResponse(ErrorDetail("Invalid API key", "authentication_error")))
                    return@get
                }

                val onlyAvailable = call.request.queryParameters["available"]?.toBoolean() ?: false
                val models = mutableListOf<Model>()

                // Add router models
                models.add(Model(
                    id = "auto",
                    name = "Auto (router picks best)",
                    owned_by = "freellm",
                    context_window = 128000,
                    available = providers.any { it.isEnabled }
                ))

                // Add provider models
                for (provider in providers.filter { it.isEnabled }) {
                    for (modelId in provider.models) {
                        models.add(Model(
                            id = modelId,
                            name = modelId,
                            owned_by = provider.name.toLowerCase(),
                            context_window = provider.contextWindow,
                            available = true
                        ))
                    }
                }

                call.respond(ModelList(data = models))
            }

            get("/v1/models/{modelId}") {
                val auth = call.authentication.principal<JWTPrincipal>()
                if (unifiedApiKeyHash != null && auth == null) {
                    call.respond(HttpStatusCode.Unauthorized, ErrorResponse(ErrorDetail("Invalid API key", "authentication_error")))
                    return@get
                }

                val modelId = call.parameters["modelId"] ?: ""
                val model = providers.filter { it.isEnabled }
                    .flatMap { it.models }
                    .firstOrNull { it == modelId }
                    ?.let { Model(id = it, name = it, owned_by = "freellm", available = true) }

                if (model == null) {
                    call.respond(HttpStatusCode.NotFound, ErrorResponse(ErrorDetail("Model not found: $modelId", "invalid_request_error", code = "model_not_found")))
                } else {
                    call.respond(model.copy(object = "model"))
                }
            }

            // Chat completions
            post("/v1/chat/completions") {
                val auth = call.authentication.principal<JWTPrincipal>()
                if (unifiedApiKeyHash != null && auth == null) {
                    call.respond(HttpStatusCode.Unauthorized, ErrorResponse(ErrorDetail("Invalid API key", "authentication_error")))
                    return@post
                }

                val request = call.receive<ChatCompletionRequest>()
                val requestId = call.request.headers["X-Request-ID"] ?: UUID.randomUUID().toString()
                val startTime = System.currentTimeMillis()

                requestCount.incrementAndGet()

                val model = request.model
                val isStreaming = request.stream == true

                // Find provider
                val selectedProvider = router.selectProvider(model)
                if (selectedProvider == null) {
                    logRequest(RequestLogEntry(
                        requestId = requestId,
                        method = "POST",
                        path = "/v1/chat/completions",
                        statusCode = 503,
                        model = model,
                        latencyMs = System.currentTimeMillis() - startTime,
                        errorMessage = "No available provider for model: $model"
                    ))
                    call.respond(HttpStatusCode.ServiceUnavailable, ErrorResponse(ErrorDetail("No available provider for model: $model", "service_unavailable")))
                    return@post
                }

                if (isStreaming) {
                    handleStreaming(request, selectedProvider, requestId, startTime)
                } else {
                    handleNonStreaming(request, selectedProvider, requestId, startTime)
                }
            }

            // Embeddings (stub)
            post("/v1/embeddings") {
                val auth = call.authentication.principal<JWTPrincipal>()
                if (unifiedApiKeyHash != null && auth == null) {
                    call.respond(HttpStatusCode.Unauthorized, ErrorResponse(ErrorDetail("Invalid API key", "authentication_error")))
                    return@post
                }
                call.respond(HttpStatusCode.NotImplemented, ErrorResponse(ErrorDetail("Embeddings not implemented yet", "not_implemented")))
            }

            // Moderation (stub)
            post("/v1/moderations") {
                val auth = call.authentication.principal<JWTPrincipal>()
                if (unifiedApiKeyHash != null && auth == null) {
                    call.respond(HttpStatusCode.Unauthorized, ErrorResponse(ErrorDetail("Invalid API key", "authentication_error")))
                    return@post
                }
                call.respond(HttpStatusCode.NotImplemented, ErrorResponse(ErrorDetail("Moderation not implemented yet", "not_implemented")))
            }
        }
    }

    private suspend fun handleNonStreaming(
        request: ChatCompletionRequest,
        provider: LLMProvider,
        requestId: String,
        startTime: Long
    ) {
        var attemptCount = 0
        val maxAttempts = 3
        var lastError: String? = null

        while (attemptCount < maxAttempts) {
            attemptCount++
            val attemptStart = System.currentTimeMillis()

            try {
                val response = provider.chatCompletion(request)
                val latency = System.currentTimeMillis() - attemptStart

                // Record success
                router.recordAttempt(RouteAttempt(
                    providerId = provider.id,
                    providerName = provider.name,
                    model = request.model,
                    success = true,
                    latencyMs = latency
                ))

                logRequest(RequestLogEntry(
                    requestId = requestId,
                    method = "POST",
                    path = "/v1/chat/completions",
                    statusCode = 200,
                    providerId = provider.id.toLongOrNull(),
                    providerName = provider.name,
                    model = request.model,
                    requestTokens = response.usage?.prompt_tokens,
                    responseTokens = response.usage?.completion_tokens,
                    latencyMs = System.currentTimeMillis() - startTime,
                    isStreaming = false
                ))

                call.respond(response)
                return
            } catch (e: Exception) {
                lastError = e.message
                val latency = System.currentTimeMillis() - attemptStart

                router.recordAttempt(RouteAttempt(
                    providerId = provider.id,
                    providerName = provider.name,
                    model = request.model,
                    success = false,
                    latencyMs = latency,
                    error = e.message
                ))

                // Try next provider
                val nextProvider = router.selectProvider(request.model, setOf(provider.id))
                if (nextProvider == null) break
                // Continue loop with next provider
            }
        }

        // All attempts failed
        logRequest(RequestLogEntry(
            requestId = requestId,
            method = "POST",
            path = "/v1/chat/completions",
            statusCode = 502,
            model = request.model,
            latencyMs = System.currentTimeMillis() - startTime,
            errorMessage = lastError ?: "All providers failed"
        ))

        call.respond(HttpStatusCode.BadGateway, ErrorResponse(ErrorDetail(lastError ?: "All providers failed", "bad_gateway")))
    }

    private suspend fun handleStreaming(
        request: ChatCompletionRequest,
        provider: LLMProvider,
        requestId: String,
        startTime: Long
    ) {
        call.respondWriter(ContentType.Text.EventStream) {
            var attemptCount = 0
            val maxAttempts = 3
            var lastError: String? = null

            while (attemptCount < maxAttempts) {
                attemptCount++
                val attemptStart = System.currentTimeMillis()

                try {
                    var firstChunk = true
                    var chunkCount = 0

                    provider.streamChatCompletion(request).collect { chunk ->
                        if (firstChunk) {
                            firstChunk = false
                            // Send initial response
                        }
                        chunkCount++

                        val data = json.encodeToString(chunk)
                        write("data: $data\n\n")
                        flush()
                    }

                    val latency = System.currentTimeMillis() - attemptStart

                    router.recordAttempt(RouteAttempt(
                        providerId = provider.id,
                        providerName = provider.name,
                        model = request.model,
                        success = true,
                        latencyMs = latency
                    ))

                    write("data: [DONE]\n\n")
                    flush()

                    logRequest(RequestLogEntry(
                        requestId = requestId,
                        method = "POST",
                        path = "/v1/chat/completions",
                        statusCode = 200,
                        providerId = provider.id.toLongOrNull(),
                        providerName = provider.name,
                        model = request.model,
                        latencyMs = System.currentTimeMillis() - startTime,
                        isStreaming = true
                    ))
                    return
                } catch (e: Exception) {
                    lastError = e.message
                    val latency = System.currentTimeMillis() - attemptStart

                    router.recordAttempt(RouteAttempt(
                        providerId = provider.id,
                        providerName = provider.name,
                        model = request.model,
                        success = false,
                        latencyMs = latency,
                        error = e.message
                    ))

                    val nextProvider = router.selectProvider(request.model, setOf(provider.id))
                    if (nextProvider == null) break
                }
            }

            // All attempts failed
            val errorResponse = ErrorResponse(ErrorDetail(lastError ?: "All providers failed", "bad_gateway"))
            val data = json.encodeToString(errorResponse)
            write("data: $data\n\n")
            write("data: [DONE]\n\n")
            flush()

            logRequest(RequestLogEntry(
                requestId = requestId,
                method = "POST",
                path = "/v1/chat/completions",
                statusCode = 502,
                model = request.model,
                latencyMs = System.currentTimeMillis() - startTime,
                errorMessage = lastError ?: "All providers failed",
                isStreaming = true
            ))
        }
    }

    private fun logRequest(entry: RequestLogEntry) {
        requestLogger(entry)
    }

    data class RequestLogEntry(
        val requestId: String,
        val method: String,
        val path: String,
        val statusCode: Int?,
        val providerId: Long? = null,
        val providerName: String? = null,
        val model: String? = null,
        val requestTokens: Int? = null,
        val responseTokens: Int? = null,
        val latencyMs: Long,
        val errorMessage: String? = null,
        val isStreaming: Boolean = false
    )
}

// Simple JWT verifier for unified API key
class UnifiedKeyVerifier(private val expectedHash: String) : JWTVerifier {
    override fun verify(token: String): JWTPayload? {
        // For simplicity, we just check if the token matches our expected hash
        // In production, you'd use proper JWT validation
        val hash = hashToken(token)
        return if (hash == expectedHash) {
            JWTPayload(mapOf("sub" to "unified-key"))
        } else null
    }

    private fun hashToken(token: String): String {
        return MessageDigest.getInstance("SHA-256").digest(token.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}

class NoOpVerifier : JWTVerifier {
    override fun verify(token: String): JWTPayload? = JWTPayload(mapOf("sub" to "anonymous"))
}
package com.freellm.android.server.route

import com.freellm.android.data.model.ChatCompletionRequest
import com.freellm.android.data.model.ErrorDetail
import com.freellm.android.data.model.ErrorResponse
import com.freellm.android.data.model.HealthResponse
import com.freellm.android.data.model.Model
import com.freellm.android.data.model.ModelList
import com.freellm.android.server.provider.LLMProvider
import com.freellm.android.server.routing.RouteAttempt
import com.freellm.android.server.routing.Router
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.call
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondTextWriter
import io.ktor.server.routing.Routing
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

class ProxyServer(
    private val providers: List<LLMProvider>,
    private val router: Router,
    private val unifiedApiKeyHash: String?,
    private val requestLogger: (RequestLogEntry) -> Unit
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }
    private val requestCount = AtomicLong(0)
    private val startTime = System.currentTimeMillis()

    private val activeProviders = MutableStateFlow(providers.filter { it.isEnabled }.map { it.name })
    val activeProvidersFlow = activeProviders.asStateFlow()

    fun getRequestCount(): Long = requestCount.get()
    fun getUptime(): Long = System.currentTimeMillis() - startTime

    private fun isAuthorized(call: ApplicationCall): Boolean {
        val expectedHash = unifiedApiKeyHash?.takeIf { it.isNotBlank() } ?: return true
        val bearer = call.request.headers["Authorization"]
            ?.replace(Regex("^Bearer\\s+", RegexOption.IGNORE_CASE), "")
            ?.trim()
        val xApiKey = call.request.headers["x-api-key"]?.trim()
        val token = bearer?.takeIf { it.isNotEmpty() } ?: xApiKey?.takeIf { it.isNotEmpty() } ?: return false
        return sha256(token) == expectedHash
    }

    private fun sha256(input: String): String {
        return MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray())
            .joinToString("") { "%02x".format(it) }
    }

    fun configureRouting(routing: Routing) {
        routing.apply {
            get("/v1/health") {
                call.respond(HealthResponse())
            }

            get("/v1/models") {
                if (!isAuthorized(call)) {
                    call.respond(HttpStatusCode.Unauthorized, ErrorResponse(ErrorDetail("Invalid API key", "authentication_error")))
                    return@get
                }

                val models = mutableListOf<Model>()
                models.add(
                    Model(
                        id = "auto",
                        name = "Auto (router picks best)",
                        owned_by = "freellm",
                        context_window = 128000,
                        available = providers.any { it.isEnabled }
                    )
                )

                for (provider in providers.filter { it.isEnabled }) {
                    for (modelId in provider.models) {
                        models.add(
                            Model(
                                id = modelId,
                                name = modelId,
                                owned_by = provider.name.lowercase(),
                                context_window = provider.contextWindow,
                                available = true
                            )
                        )
                    }
                }

                call.respond(ModelList(data = models))
            }

            get("/v1/models/{modelId}") {
                if (!isAuthorized(call)) {
                    call.respond(HttpStatusCode.Unauthorized, ErrorResponse(ErrorDetail("Invalid API key", "authentication_error")))
                    return@get
                }

                val modelId = call.parameters["modelId"] ?: ""
                val model = providers.filter { it.isEnabled }
                    .flatMap { it.models }
                    .firstOrNull { it == modelId }
                    ?.let { Model(id = it, name = it, owned_by = "freellm", available = true) }

                if (model == null) {
                    call.respond(
                        HttpStatusCode.NotFound,
                        ErrorResponse(ErrorDetail("Model not found: $modelId", "invalid_request_error", code = "model_not_found"))
                    )
                } else {
                    call.respond(model.copy(obj = "model"))
                }
            }

            post("/v1/chat/completions") {
                if (!isAuthorized(call)) {
                    call.respond(HttpStatusCode.Unauthorized, ErrorResponse(ErrorDetail("Invalid API key", "authentication_error")))
                    return@post
                }

                val request = call.receive<ChatCompletionRequest>()
                val requestId = call.request.headers["X-Request-ID"] ?: UUID.randomUUID().toString()
                val reqStart = System.currentTimeMillis()

                requestCount.incrementAndGet()

                val model = request.model
                val isStreaming = request.stream == true

                val selectedProvider = router.selectProvider(model)
                if (selectedProvider == null) {
                    logRequest(
                        RequestLogEntry(
                            requestId = requestId,
                            method = "POST",
                            path = "/v1/chat/completions",
                            statusCode = 503,
                            model = model,
                            latencyMs = System.currentTimeMillis() - reqStart,
                            errorMessage = "No available provider for model: $model"
                        )
                    )
                    call.respond(
                        HttpStatusCode.ServiceUnavailable,
                        ErrorResponse(ErrorDetail("No available provider for model: $model", "service_unavailable"))
                    )
                    return@post
                }

                if (isStreaming) {
                    handleStreaming(call, request, selectedProvider, requestId, reqStart)
                } else {
                    handleNonStreaming(call, request, selectedProvider, requestId, reqStart)
                }
            }

            post("/v1/embeddings") {
                if (!isAuthorized(call)) {
                    call.respond(HttpStatusCode.Unauthorized, ErrorResponse(ErrorDetail("Invalid API key", "authentication_error")))
                    return@post
                }
                call.respond(HttpStatusCode.NotImplemented, ErrorResponse(ErrorDetail("Embeddings not implemented yet", "not_implemented")))
            }

            post("/v1/moderations") {
                if (!isAuthorized(call)) {
                    call.respond(HttpStatusCode.Unauthorized, ErrorResponse(ErrorDetail("Invalid API key", "authentication_error")))
                    return@post
                }
                call.respond(HttpStatusCode.NotImplemented, ErrorResponse(ErrorDetail("Moderation not implemented yet", "not_implemented")))
            }
        }
    }

    private suspend fun handleNonStreaming(
        call: ApplicationCall,
        request: ChatCompletionRequest,
        initialProvider: LLMProvider,
        requestId: String,
        reqStart: Long
    ) {
        var currentProvider: LLMProvider? = initialProvider
        val tried = mutableSetOf<String>()
        var lastError: String? = null

        while (currentProvider != null && tried.size < 3) {
            val provider = currentProvider
            tried.add(provider.id)
            val attemptStart = System.currentTimeMillis()

            try {
                val response = provider.chatCompletion(request)
                val latency = System.currentTimeMillis() - attemptStart

                router.recordAttempt(
                    RouteAttempt(
                        providerId = provider.id,
                        providerName = provider.name,
                        model = request.model,
                        success = true,
                        latencyMs = latency
                    )
                )

                logRequest(
                    RequestLogEntry(
                        requestId = requestId,
                        method = "POST",
                        path = "/v1/chat/completions",
                        statusCode = 200,
                        providerId = provider.id.toLongOrNull(),
                        providerName = provider.name,
                        model = request.model,
                        requestTokens = response.usage?.prompt_tokens,
                        responseTokens = response.usage?.completion_tokens,
                        latencyMs = System.currentTimeMillis() - reqStart,
                        isStreaming = false
                    )
                )

                call.respond(response)
                return
            } catch (e: Exception) {
                lastError = e.message
                val latency = System.currentTimeMillis() - attemptStart
                router.recordAttempt(
                    RouteAttempt(
                        providerId = provider.id,
                        providerName = provider.name,
                        model = request.model,
                        success = false,
                        latencyMs = latency,
                        error = e.message
                    )
                )
                currentProvider = router.selectProvider(request.model, tried)
            }
        }

        logRequest(
            RequestLogEntry(
                requestId = requestId,
                method = "POST",
                path = "/v1/chat/completions",
                statusCode = 502,
                model = request.model,
                latencyMs = System.currentTimeMillis() - reqStart,
                errorMessage = lastError ?: "All providers failed"
            )
        )

        call.respond(HttpStatusCode.BadGateway, ErrorResponse(ErrorDetail(lastError ?: "All providers failed", "bad_gateway")))
    }

    private suspend fun handleStreaming(
        call: ApplicationCall,
        request: ChatCompletionRequest,
        initialProvider: LLMProvider,
        requestId: String,
        reqStart: Long
    ) {
        call.respondTextWriter(contentType = ContentType.Text.EventStream) {
            var currentProvider: LLMProvider? = initialProvider
            val tried = mutableSetOf<String>()
            var lastError: String? = null

            while (currentProvider != null && tried.size < 3) {
                val provider = currentProvider
                tried.add(provider.id)
                val attemptStart = System.currentTimeMillis()

                try {
                    provider.streamChatCompletion(request).collect { chunk ->
                        val data = json.encodeToString(chunk)
                        write("data: $data\n\n")
                        flush()
                    }

                    val latency = System.currentTimeMillis() - attemptStart
                    router.recordAttempt(
                        RouteAttempt(
                            providerId = provider.id,
                            providerName = provider.name,
                            model = request.model,
                            success = true,
                            latencyMs = latency
                        )
                    )

                    write("data: [DONE]\n\n")
                    flush()

                    logRequest(
                        RequestLogEntry(
                            requestId = requestId,
                            method = "POST",
                            path = "/v1/chat/completions",
                            statusCode = 200,
                            providerId = provider.id.toLongOrNull(),
                            providerName = provider.name,
                            model = request.model,
                            latencyMs = System.currentTimeMillis() - reqStart,
                            isStreaming = true
                        )
                    )
                    return@respondTextWriter
                } catch (e: Exception) {
                    lastError = e.message
                    val latency = System.currentTimeMillis() - attemptStart
                    router.recordAttempt(
                        RouteAttempt(
                            providerId = provider.id,
                            providerName = provider.name,
                            model = request.model,
                            success = false,
                            latencyMs = latency,
                            error = e.message
                        )
                    )
                    currentProvider = router.selectProvider(request.model, tried)
                }
            }

            val errorResponse = ErrorResponse(ErrorDetail(lastError ?: "All providers failed", "bad_gateway"))
            write("data: ${json.encodeToString(errorResponse)}\n\n")
            write("data: [DONE]\n\n")
            flush()

            logRequest(
                RequestLogEntry(
                    requestId = requestId,
                    method = "POST",
                    path = "/v1/chat/completions",
                    statusCode = 502,
                    model = request.model,
                    latencyMs = System.currentTimeMillis() - reqStart,
                    errorMessage = lastError ?: "All providers failed",
                    isStreaming = true
                )
            )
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

package com.freellm.android.server.route

import io.ktor.server.application.*
import io.ktor.server.http.*
import io.ktor.server.plugins.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.util.*

class CORS : ApplicationPlugin<CORS.Configuration> {
    override val key: AttributeKey<CORS> = AttributeKey("CORS")

    override fun install(plugin: CORS, configure: Configuration.() -> Unit) {
        val config = Configuration().apply(configure)
        plugin.intercept(ApplicationCallPipeline.Call) { call ->
            if (config.enabled) {
                handleCors(call, config)
            }
        }
    }

    private fun handleCors(call: ApplicationCall, config: Configuration) {
        val origin = call.request.origin
        val allowedOrigin = when {
            config.anyHost -> origin
            origin in config.allowedOrigins -> origin
            else -> null
        }

        allowedOrigin?.let {
            call.response.headers.append(HttpHeaders.AccessControlAllowOrigin, it)
            call.response.headers.append(HttpHeaders.AccessControlAllowCredentials, "true")
            call.response.headers.append(HttpHeaders.AccessControlAllowMethods, config.allowMethods.joinToString(", "))
            call.response.headers.append(HttpHeaders.AccessControlAllowHeaders, config.allowHeaders.joinToString(", "))
            config.exposeHeaders.ifNotEmpty { call.response.headers.append(HttpHeaders.AccessControlExposeHeaders, it.joinToString(", ")) }
        }

        if (call.request.method == HttpMethod.Options) {
            call.respond(HttpStatusCode.OK)
            call.response.complete()
        }
    }

    class Configuration {
        var enabled: Boolean = true
        var anyHost: Boolean = false
        var allowedOrigins: Set<String> = emptySet()
        var allowMethods: Set<String> = setOf("GET", "POST", "PUT", "DELETE", "OPTIONS", "HEAD", "PATCH")
        var allowHeaders: Set<String> = setOf("Authorization", "Content-Type", "X-Requested-With", "Accept", "Origin")
        var exposeHeaders: Set<String> = emptySet()
    }

    companion object {
        fun Route.cors(block: Configuration.() -> Unit) {
            val plugin = CORS()
            plugin.install(this @Route, block)
        }
    }
}
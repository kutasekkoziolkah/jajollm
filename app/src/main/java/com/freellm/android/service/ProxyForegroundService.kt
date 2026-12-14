package com.freellm.android.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.freellm.android.R
import com.freellm.android.data.db.RequestLogEntity
import com.freellm.android.data.repository.ProviderRepository
import com.freellm.android.server.provider.ProviderFactory
import com.freellm.android.server.route.ProxyServer
import com.freellm.android.server.routing.Router
import com.freellm.android.server.routing.RoutingStrategy
import com.freellm.android.ui.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.engine.ApplicationEngine
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.routing.routing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject

@AndroidEntryPoint
class ProxyForegroundService : LifecycleService() {

    @Inject
    lateinit var providerRepository: ProviderRepository

    @Inject
    lateinit var serverManager: ProxyServerManager

    private val serverInstance = AtomicReference<ApplicationEngine?>(null)
    private val isRunning = AtomicBoolean(false)

    private val notificationManager by lazy {
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }
    private val notificationId = 1001
    private val channelId = "freellm_proxy_channel"

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action ?: ACTION_START) {
            ACTION_START -> startServer()
            ACTION_STOP -> stopServer()
            ACTION_RELOAD -> reloadConfiguration()
        }
        return START_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "FreeLLM Proxy Server Status"
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun startServer() {
        if (isRunning.getAndSet(true)) return

        // Promote to foreground immediately on startForegroundService
        val initialPort = serverManager.port.value
        startForegroundWithNotification(initialPort)

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val port = providerRepository.getServerPort()
                val providers = providerRepository.getEnabledProvidersList()
                val apiKeyHash = providerRepository.getUnifiedApiKeyHash()
                val strategyStr = providerRepository.getRoutingStrategy()
                val strategy = runCatching { RoutingStrategy.valueOf(strategyStr.uppercase()) }
                    .getOrDefault(RoutingStrategy.BALANCED)

                val llmProviders = providers.map { ProviderFactory.createProvider(it) }
                val router = Router(llmProviders, strategy)

                serverManager.setActiveProviders(llmProviders.map { it.name })

                val proxyServer = ProxyServer(llmProviders, router, apiKeyHash) { entry ->
                    serverManager.incrementRequestCount()
                    lifecycleScope.launch(Dispatchers.IO) {
                        providerRepository.logRequest(
                            RequestLogEntity(
                                method = entry.method,
                                path = entry.path,
                                statusCode = entry.statusCode,
                                providerId = entry.providerId,
                                providerName = entry.providerName,
                                model = entry.model,
                                requestTokens = entry.requestTokens,
                                responseTokens = entry.responseTokens,
                                latencyMs = entry.latencyMs,
                                errorMessage = entry.errorMessage,
                                isStreaming = entry.isStreaming
                            )
                        )
                    }
                }

                val engine = embeddedServer(Netty, port = port, host = "127.0.0.1") {
                    install(ContentNegotiation) {
                        json(Json {
                            ignoreUnknownKeys = true
                            encodeDefaults = true
                            explicitNulls = false
                        })
                    }
                    install(CORS) {
                        anyHost()
                        allowMethod(HttpMethod.Options)
                        allowMethod(HttpMethod.Get)
                        allowMethod(HttpMethod.Post)
                        allowMethod(HttpMethod.Put)
                        allowMethod(HttpMethod.Delete)
                        allowHeader(HttpHeaders.Authorization)
                        allowHeader(HttpHeaders.ContentType)
                        allowHeader("X-Request-ID")
                        allowHeader("x-api-key")
                    }
                    routing {
                        proxyServer.configureRouting(this)
                    }
                }.apply { start(wait = false) }

                serverInstance.set(engine)
                serverManager.setRunning(true, port)
                startForegroundWithNotification(port)
            } catch (e: Exception) {
                isRunning.set(false)
                serverManager.setError(e.message ?: "Failed to start server")
                serverManager.setRunning(false, serverManager.port.value)
                stopSelf()
            }
        }
    }

    private fun stopServer() {
        isRunning.set(false)
        val engine = serverInstance.getAndSet(null)
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { engine?.stop(500, 1500) }
        }
        serverManager.setRunning(false, serverManager.port.value)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun reloadConfiguration() {
        if (isRunning.get()) {
            val engine = serverInstance.getAndSet(null)
            lifecycleScope.launch(Dispatchers.IO) {
                runCatching { engine?.stop(500, 1500) }
                isRunning.set(false)
                startServer()
            }
        }
    }

    private fun startForegroundWithNotification(port: Int) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)

        val stopIntent = Intent(this, ProxyForegroundService::class.java).apply { action = ACTION_STOP }
        val stopPendingIntent = PendingIntent.getService(this, 1, stopIntent, PendingIntent.FLAG_IMMUTABLE)

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text, port))
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(R.drawable.ic_stop, getString(R.string.notification_stop), stopPendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(notificationId, notification)
        }
    }

    override fun onDestroy() {
        isRunning.set(false)
        val engine = serverInstance.getAndSet(null)
        runCatching { engine?.stop(200, 500) }
        serverManager.setRunning(false, serverManager.port.value)
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "START"
        const val ACTION_STOP = "STOP"
        const val ACTION_RELOAD = "RELOAD"

        fun startService(context: Context) {
            val intent = Intent(context, ProxyForegroundService::class.java).apply { action = ACTION_START }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, ProxyForegroundService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }

        fun reloadService(context: Context) {
            val intent = Intent(context, ProxyForegroundService::class.java).apply { action = ACTION_RELOAD }
            context.startService(intent)
        }
    }
}

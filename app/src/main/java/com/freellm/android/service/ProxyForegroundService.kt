package com.freellm.android.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import com.freellm.android.FreeLLMApplication
import com.freellm.android.R
import com.freellm.android.data.db.AppDatabase
import com.freellm.android.data.db.ProviderEntity
import com.freellm.android.data.model.ChatModelsKt
import com.freellm.android.data.repository.ProviderRepository
import com.freellm.android.server.provider.*
import com.freellm.android.server.route.ProxyServer
import com.freellm.android.server.routing.Router
import com.freellm.android.server.routing.RoutingStrategy
import com.freellm.android.ui.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.netty.freePort
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject

@AndroidEntryPoint
class ProxyForegroundService : LifecycleService() {

    @Inject
    lateinit var providerRepository: ProviderRepository

    @Inject
    lateinit var database: AppDatabase

    private val serverJob = AtomicReference<Job?>(null)
    private val serverInstance = AtomicReference<io.ktor.server.application.ApplicationEngine?>(null)
    private val isRunning = AtomicBoolean(false)
    private val currentPort = AtomicReference<Int>(8080)
    private val providersRef = AtomicReference<List<ProviderEntity>>(emptyList())
    private val unifiedApiKeyHashRef = AtomicReference<String?>(null)
    private val routingStrategyRef = AtomicReference<RoutingStrategy>(RoutingStrategy.BALANCED)
    private val requestLoggerRef = AtomicReference<(ProxyServer.RequestLogEntry) -> Unit>({ })
    private val activeProvidersFlow = AtomicReference<kotlinx.coroutines.flow.StateFlow<List<String>>?>(null)
    private val requestCountRef = AtomicReference<() -> Long>({ 0L })
    private val uptimeRef = AtomicReference<() -> Long>({ 0L })

    private val notificationManager by lazy { getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager }
    private val notificationId = 1001
    private val channelId = "freellm_proxy_channel"

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        loadConfiguration()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: "START"
        when (action) {
            "START" -> startServer()
            "STOP" -> stopServer()
            "RELOAD" -> reloadConfiguration()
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

    private fun loadConfiguration() {
        CoroutineScope(Dispatchers.IO).launch {
            val port = providerRepository.getServerPort()
            currentPort.set(port)

            val providers = providerRepository.getEnabledProvidersList()
            providersRef.set(providers)

            val apiKeyHash = providerRepository.getUnifiedApiKeyHash()
            unifiedApiKeyHashRef.set(apiKeyHash)

            val strategyStr = providerRepository.getRoutingStrategy()
            routingStrategyRef.set(RoutingStrategy.valueOf(strategyStr.uppercase()))
        }
    }

    private fun startServer() {
        if (isRunning.getAndSet(true)) return

        CoroutineScope(Dispatchers.IO).launch {
            val providers = providersRef.get()
            val port = currentPort.get()
            val apiKeyHash = unifiedApiKeyHashRef.get()
            val strategy = routingStrategyRef.get()

            val llmProviders = providers.map { ProviderFactory.createProvider(it) }
            val router = Router(llmProviders, strategy)

            val requestLogger: (ProxyServer.RequestLogEntry) -> Unit = { entry ->
                // Log to database
                CoroutineScope(Dispatchers.IO).launch {
                    providerRepository.logRequest(
                        com.freellm.android.data.db.RequestLogEntity(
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
                // Update UI via callback
                requestLoggerRef.get()(entry)
            }

            val proxyServer = ProxyServer(llmProviders, router, apiKeyHash, requestLogger)

            activeProvidersFlow.set(proxyServer.activeProvidersFlow)
            requestCountRef.set({ proxyServer.getRequestCount() })
            uptimeRef.set({ proxyServer.getUptime() })

            val engine = embeddedServer(Netty, port = port, host = "127.0.0.1") {
                install(io.ktor.server.contentnegotiation.ContentNegotiation) {
                    io.ktor.serialization.kotlinx.json.json()
                }
                install(io.ktor.server.call.logging.CallLogging)
                routing {
                    proxyServer.createRouting()
                }
            }.apply { start(wait = false) }

            serverInstance.set(engine)
            serverJob.set(kotlinx.coroutines.Job(engine.job))

            // Update notification
            updateNotification(port, true)

            // Broadcast status change
            sendBroadcast(Intent("com.freellm.android.SERVER_STATUS_CHANGED").apply {
                putExtra("running", true)
                putExtra("port", port)
            })
        }
    }

    private fun stopServer() {
        if (!isRunning.getAndSet(false)) return

        serverJob.get()?.cancel()
        serverInstance.get()?.close()
        serverJob.set(null)
        serverInstance.set(null)

        updateNotification(currentPort.get(), false)

        sendBroadcast(Intent("com.freellm.android.SERVER_STATUS_CHANGED").apply {
            putExtra("running", false)
            putExtra("port", currentPort.get())
        })
    }

    private fun reloadConfiguration() {
        loadConfiguration()
        if (isRunning.get()) {
            stopServer()
            startServer()
        }
    }

    private fun updateNotification(port: Int, running: Boolean) {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)

        val stopIntent = Intent(this, ProxyForegroundService::class.java).apply { action = "STOP" }
        val stopPendingIntent = PendingIntent.getService(this, 0, stopIntent, PendingIntent.FLAG_IMMUTABLE)

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text, port))
            .setContentIntent(pendingIntent)
            .setOngoing(running)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(R.drawable.ic_stop, getString(R.string.notification_stop), stopPendingIntent)
            .build()

        if (running) {
            startForeground(notificationId, notification)
        } else {
            stopForeground(true)
            notificationManager.notify(notificationId, notification)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopServer()
        super.onDestroy()
    }

    // Getters for UI
    fun getCurrentPort(): Int = currentPort.get()
    fun isServerRunning(): Boolean = isRunning.get()
    fun getActiveProvidersFlow() = activeProvidersFlow.get()
    fun getRequestCount() = requestCountRef.get()()
    fun getUptime() = uptimeRef.get()()

    companion object {
        fun startService(context: Context) {
            val intent = Intent(context, ProxyForegroundService::class.java).apply { action = "START" }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, ProxyForegroundService::class.java).apply { action = "STOP" }
            context.startService(intent)
        }

        fun reloadService(context: Context) {
            val intent = Intent(context, ProxyForegroundService::class.java).apply { action = "RELOAD" }
            context.startService(intent)
        }
    }
}
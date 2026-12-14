package com.freellm.android.server.routing

import com.freellm.android.data.model.*
import com.freellm.android.server.provider.LLMProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.ConcurrentHashMap

data class RouteAttempt(
    val providerId: String,
    val providerName: String,
    val model: String,
    val success: Boolean,
    val latencyMs: Long,
    val error: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

data class ProviderStats(
    val providerId: String,
    val providerName: String,
    val totalRequests: AtomicLong = AtomicLong(0),
    val successfulRequests: AtomicLong = AtomicLong(0),
    val failedRequests: AtomicLong = AtomicLong(0),
    val totalLatencyMs: AtomicLong = AtomicLong(0),
    val consecutiveFailures: AtomicLong = AtomicLong(0),
    val lastSuccess: AtomicLong = AtomicLong(0),
    val lastFailure: AtomicLong = AtomicLong(0),
    val isOnCooldown: Boolean = false,
    val cooldownUntil: Long = 0
) {
    val successRate: Double
        get() = if (totalRequests.get() > 0) successfulRequests.get().toDouble() / totalRequests.get() else 0.0

    val avgLatencyMs: Long
        get() = if (successfulRequests.get() > 0) totalLatencyMs.get() / successfulRequests.get() else 0
}

enum class RoutingStrategy {
    BALANCED,      // Balance between speed and reliability
    FASTEST,       // Prefer lowest latency
    MOST_RELIABLE, // Prefer highest success rate
    PRIORITY,      // Use provider priority order
    ROUND_ROBIN    // Round robin through providers
}

class Router(
    private val providers: List<LLMProvider>,
    private val strategy: RoutingStrategy = RoutingStrategy.BALANCED
) {
    private val providerStats = ConcurrentHashMap<String, ProviderStats>()
    private val recentAttempts = ConcurrentHashMap<String, MutableList<RouteAttempt>>()
    private val roundRobinIndex = AtomicLong(0)

    init {
        for (provider in providers) {
            providerStats[provider.id] = ProviderStats(
                providerId = provider.id,
                providerName = provider.name
            )
            recentAttempts[provider.id] = mutableListOf()
        }
    }

    fun getProvidersForModel(model: String): List<LLMProvider> {
        val isAuto = model.isBlank() || model.equals("auto", ignoreCase = true) || model.startsWith("auto:", ignoreCase = true)
        return providers.filter { provider ->
            provider.isEnabled && (isAuto || provider.models.isEmpty() || provider.models.contains(model) || provider.models.contains("*"))
        }.sortedByDescending { it.priority }
    }

    fun selectProvider(model: String, exclude: Set<String> = emptySet()): LLMProvider? {
        val candidates = getProvidersForModel(model).filter { it.id !in exclude }
        if (candidates.isEmpty()) return null

        return when (strategy) {
            RoutingStrategy.PRIORITY -> candidates.firstOrNull()
            RoutingStrategy.ROUND_ROBIN -> selectRoundRobin(candidates)
            RoutingStrategy.FASTEST -> selectFastest(candidates)
            RoutingStrategy.MOST_RELIABLE -> selectMostReliable(candidates)
            RoutingStrategy.BALANCED -> selectBalanced(candidates)
        }
    }

    private fun selectRoundRobin(candidates: List<LLMProvider>): LLMProvider? {
        if (candidates.isEmpty()) return null
        val index = (roundRobinIndex.getAndIncrement() % candidates.size).toInt()
        return candidates[index]
    }

    private fun selectFastest(candidates: List<LLMProvider>): LLMProvider? {
        return candidates.minByOrNull { provider ->
            val stats = providerStats[provider.id]
            stats?.avgLatencyMs ?: Long.MAX_VALUE
        }
    }

    private fun selectMostReliable(candidates: List<LLMProvider>): LLMProvider? {
        return candidates.maxByOrNull { provider ->
            val stats = providerStats[provider.id]
            stats?.successRate ?: 0.0
        }
    }

    private fun selectBalanced(candidates: List<LLMProvider>): LLMProvider? {
        // Score = (successRate * 0.5) + (1 / (1 + avgLatencyMs/1000) * 0.3) + (priority / 100 * 0.2)
        return candidates.maxByOrNull { provider ->
            val stats = providerStats[provider.id] ?: return@maxByOrNull 0.0
            val successScore = stats.successRate * 0.5
            val latencyScore = (1.0 / (1.0 + stats.avgLatencyMs / 1000.0)) * 0.3
            val priorityScore = (provider.priority / 100.0) * 0.2
            successScore + latencyScore + priorityScore
        }
    }

    fun recordAttempt(attempt: RouteAttempt) {
        val stats = providerStats[attempt.providerId] ?: return
        stats.totalRequests.incrementAndGet()
        stats.totalLatencyMs.addAndGet(attempt.latencyMs)

        if (attempt.success) {
            stats.successfulRequests.incrementAndGet()
            stats.consecutiveFailures.set(0)
            stats.lastSuccess.set(attempt.timestamp)
        } else {
            stats.failedRequests.incrementAndGet()
            stats.consecutiveFailures.incrementAndGet()
            stats.lastFailure.set(attempt.timestamp)

            // Put on cooldown after 3 consecutive failures
            if (stats.consecutiveFailures.get() >= 3) {
                // Cooldown for 30 seconds, exponential backoff
                val cooldownMs = 30_000L * (2L.coerceAtMost(stats.consecutiveFailures.get() - 2))
                // Note: In a real implementation, we'd update the stats object
            }
        }

        // Keep recent attempts (last 100)
        val attempts = recentAttempts[attempt.providerId] ?: mutableListOf()
        attempts.add(0, attempt)
        if (attempts.size > 100) attempts.removeAt(attempts.lastIndex)
    }

    fun getStats(providerId: String): ProviderStats? = providerStats[providerId]

    fun getAllStats(): Map<String, ProviderStats> = providerStats.toMap()

    fun getRecentAttempts(providerId: String): List<RouteAttempt> = recentAttempts[providerId]?.toList() ?: emptyList()

    fun isProviderHealthy(providerId: String): Boolean {
        val stats = providerStats[providerId] ?: return true
        return stats.consecutiveFailures.get() < 3 && System.currentTimeMillis() > stats.cooldownUntil
    }

    fun updateStrategy(newStrategy: RoutingStrategy) {
        // Strategy is immutable in this implementation, would need to recreate router
    }
}
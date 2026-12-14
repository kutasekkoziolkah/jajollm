package com.freellm.android.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProxyServerManager @Inject constructor() {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _port = MutableStateFlow(8080)
    val port: StateFlow<Int> = _port.asStateFlow()

    private val _requestCount = MutableStateFlow(0L)
    val requestCount: StateFlow<Long> = _requestCount.asStateFlow()

    private val _startTimeMs = MutableStateFlow(0L)
    val startTimeMs: StateFlow<Long> = _startTimeMs.asStateFlow()

    private val _activeProviders = MutableStateFlow<List<String>>(emptyList())
    val activeProviders: StateFlow<List<String>> = _activeProviders.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    fun setRunning(running: Boolean, port: Int) {
        _isRunning.value = running
        _port.value = port
        if (running) {
            _startTimeMs.value = System.currentTimeMillis()
            _lastError.value = null
        } else {
            _startTimeMs.value = 0L
        }
    }

    fun setPort(port: Int) {
        _port.value = port
    }

    fun setActiveProviders(providers: List<String>) {
        _activeProviders.value = providers
    }

    fun incrementRequestCount() {
        _requestCount.value = _requestCount.value + 1
    }

    fun setError(error: String?) {
        _lastError.value = error
    }
}

package com.freellm.android.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.freellm.android.data.repository.ProviderRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject
    lateinit var providerRepository: ProviderRepository

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == "android.intent.action.QUICKBOOT_POWERON") {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    if (providerRepository.getAutoStart()) {
                        Log.d("FreeLLM", "Auto-start enabled, starting proxy service")
                        ProxyForegroundService.startService(context)
                    }
                } catch (e: Exception) {
                    Log.e("FreeLLM", "BootReceiver error", e)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}

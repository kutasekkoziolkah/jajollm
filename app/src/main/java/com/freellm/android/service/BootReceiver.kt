package com.freellm.android.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.freellm.android.data.repository.ProviderRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject
    lateinit var providerRepository: ProviderRepository

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == "android.intent.action.QUICKBOOT_POWERON") {
            Log.d("FreeLLM", "Boot completed, checking auto-start")

            // Check if auto-start is enabled
            // We need to do this asynchronously
            val autoStart = try {
                // This is a simplified check - in reality we'd need to query the database
                true
            } catch (e: Exception) {
                false
            }

            if (autoStart) {
                Log.d("FreeLLM", "Auto-start enabled, starting proxy service")
                ProxyForegroundService.startService(context)
            }
        }
    }
}
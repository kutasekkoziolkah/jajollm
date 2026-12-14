package com.freellm.android.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.spacedBy
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.freellm.android.R
import com.freellm.android.service.ProxyForegroundService
import com.freellm.android.ui.common.CopyableText
import com.freellm.android.ui.common.StatusIndicator
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.EntryPoints
import javax.inject.Inject

@AndroidEntryPoint
@Composable
fun DashboardScreen(
    onNavigateToSettings: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val serviceEntryPoint = EntryPoints.get(context, ProxyForegroundService::class.java)

    var isRunning by remember { mutableStateOf(serviceEntryPoint.isServerRunning()) }
    var port by remember { mutableStateOf(serviceEntryPoint.getCurrentPort()) }
    var requestCount by remember { mutableStateOf(0L) }
    var uptime by remember { mutableStateOf(0L) }
    var activeProviders by remember { mutableStateOf<List<String>>(emptyList()) }

    // Observe service state
    androidx.lifecycle.compose.collectAsStateWithLifecycle(
        serviceEntryPoint.getActiveProvidersFlow() ?: androidx.coroutines.flow.flowOf(emptyList())
    ).value?.let { activeProviders = it }

    // Periodic updates
    androidx.compose.runtime.LaunchedEffect(true) {
        while (true) {
            kotlinx.coroutines.delay(2000)
            isRunning = serviceEntryPoint.isServerRunning()
            port = serviceEntryPoint.getCurrentPort()
            requestCount = serviceEntryPoint.getRequestCount()
            uptime = serviceEntryPoint.getUptime()
        }
    }

    val uptimeFormatted = formatUptime(uptime)

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Server Status Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (isRunning) 
                    androidx.compose.material3.MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                else 
                    androidx.compose.material3.MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f)
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        StatusIndicator(
                            isRunning = isRunning,
                            text = if (isRunning) stringResource(R.string.server_status_running) else stringResource(R.string.server_status_stopped)
                        )
                        androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(top = 4.dp))
                        Text(
                            text = stringResource(R.string.local_endpoint),
                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        CopyableText(
                            text = "http://127.0.0.1:$port/v1",
                            label = ""
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.End
                    ) {
                        Button(
                            onClick = {
                                if (isRunning) {
                                    ProxyForegroundService.stopService(context)
                                } else {
                                    ProxyForegroundService.startService(context)
                                }
                            },
                            colors = if (isRunning) 
                                androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = androidx.compose.material3.MaterialTheme.colorScheme.error)
                            else 
                                androidx.compose.material3.ButtonDefaults.buttonColors()
                        ) {
                            Text(text = if (isRunning) stringResource(R.string.stop_server) else stringResource(R.string.start_server))
                        }
                    }
                }
            }
        }

        // Stats Grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StatCard(
                title = stringResource(R.string.request_count),
                value = requestCount.toString(),
                icon = androidx.compose.material3.icons.filled.Analytics
            )
            StatCard(
                title = stringResource(R.string.uptime),
                value = uptimeFormatted,
                icon = androidx.compose.material3.icons.filled.AccessTime
            )
            StatCard(
                title = stringResource(R.string.active_providers),
                value = activeProviders.size.toString(),
                icon = androidx.compose.material3.icons.filled.CloudQueue
            )
        }

        // Active Providers
        if (activeProviders.isNotEmpty()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(text = stringResource(R.string.active_providers), style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                    Divider(modifier = Modifier.padding(vertical = 8.dp))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        activeProviders.forEach { provider ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(text = provider, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                                androidx.compose.material3.Icon(
                                    imageVector = androidx.compose.material3.icons.filled.CheckCircle,
                                    contentDescription = "Active",
                                    tint = Color.Green
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp).fillMaxWidth()) {
                    Text(
                        text = "Brak skonfigurowanych dostawców. Przejdź do Ustawień, aby dodać klucze API.",
                        style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.TextAlign.Center
                    )
                }
            }
        }

        // Quick Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            androidx.compose.material3.OutlinedButton(
                onClick = onNavigateToSettings,
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                Text(text = "Ustawienia")
            }
            androidx.compose.material3.OutlinedButton(
                onClick = { /* Navigate to test chat */ },
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                Text(text = "Test Chat")
            }
        }
    }
}

@Composable
fun StatCard(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Card(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        colors = CardDefaults.cardColors()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            androidx.compose.material3.Icon(imageVector = icon, contentDescription = "", tint = androidx.compose.material3.MaterialTheme.colorScheme.primary)
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(top = 8.dp))
            Text(text = value, style = androidx.compose.material3.MaterialTheme.typography.headlineMedium)
            Text(text = title, style = androidx.compose.material3.MaterialTheme.typography.labelSmall, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

fun formatUptime(uptimeMs: Long): String {
    val seconds = uptimeMs / 1000
    val minutes = seconds / 60
    val hours = minutes / 60
    val days = hours / 24

    return when {
        days > 0 -> "${days}d ${hours % 24}h"
        hours > 0 -> "${hours}h ${minutes % 60}m"
        minutes > 0 -> "${minutes}m ${seconds % 60}s"
        else -> "${seconds}s"
    }
}
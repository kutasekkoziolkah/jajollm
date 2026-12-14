package com.freellm.android.ui.logs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.spacedBy
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.freellm.android.R
import com.freellm.android.data.db.RequestLogEntity
import com.freellm.android.data.repository.ProviderRepository
import com.freellm.android.service.ProxyForegroundService
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.EntryPoints
import kotlinx.coroutines.flow.collectAsStateWithLifecycle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
@Composable
fun LogsScreen(
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val repository = EntryPoints.get(context, ProviderRepository::class.java)

    var logs by remember { mutableStateOf<List<RequestLogEntity>>(emptyList()) }
    var filterLevel by remember { mutableStateOf("ALL") }
    var autoScroll by remember { mutableStateOf(true) }
    var isLoading by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()

    // Load logs
    androidx.compose.runtime.LaunchedEffect(true) {
        loadLogs()
    }

    fun loadLogs() {
        isLoading = true
        kotlinx.coroutines.launch(androidx.lifecycle.lifecycleScope) {
            val result = repository.getLogsList(limit = 200)
            logs = result.filter { log ->
                when (filterLevel) {
                    "ERROR" -> log.statusCode != null && log.statusCode!! >= 400
                    "WARNING" -> log.statusCode != null && log.statusCode!! >= 300
                    "INFO" -> log.statusCode != null && log.statusCode!! < 400
                    else -> true
                }
            }
            isLoading = false
        }
    }

    val dateFormat = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()) }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Filter Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = { filterLevel = "ALL" }) {
                Text("Wszystkie")
            }
            OutlinedButton(onClick = { filterLevel = "INFO" }) {
                Text("Info")
            }
            OutlinedButton(onClick = { filterLevel = "WARNING" }) {
                Text("Ostrzeżenia")
            }
            OutlinedButton(onClick = { filterLevel = "ERROR" }) {
                Text("Błędy")
            }
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Auto-scroll")
                androidx.compose.material3.Switch(checked = autoScroll, onCheckedChange = { autoScroll = it })
            }
            Button(onClick = { loadLogs() }, enabled = !isLoading) {
                if (isLoading) Text("Ładowanie...") else Text("Odśwież")
            }
            Button(onClick = { /* clear logs */ }) {
                Text("Wyczyść")
            }
        }

        // Logs List
        Card(modifier = Modifier.fillMaxSize().weight(1f)) {
            if (logs.isEmpty()) {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Brak logów",
                        style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(8.dp)
                ) {
                    items(logs.reversed()) { log ->
                        LogEntry(log = log, dateFormat = dateFormat)
                    }
                }
            }
        }
    }
}

@Composable
fun LogEntry(
    log: RequestLogEntity,
    dateFormat: SimpleDateFormat
) {
    val time = dateFormat.format(Date(log.timestamp))
    val statusColor = when {
        log.statusCode == null -> Color.Gray
        log.statusCode!! >= 500 -> Color.Red
        log.statusCode!! >= 400 -> Color.Red
        log.statusCode!! >= 300 -> Color.Yellow
        else -> Color.Green
    }

    val statusText = log.statusCode?.toString() ?: "PENDING"

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = time, style = androidx.compose.material3.MaterialTheme.typography.labelSmall, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (log.providerName != null) {
                        Text(text = log.providerName!!, style = androidx.compose.material3.MaterialTheme.typography.labelSmall, color = androidx.compose.material3.MaterialTheme.colorScheme.primary)
                    }
                    if (log.model != null) {
                        Text(text = log.model!!, style = androidx.compose.material3.MaterialTheme.typography.labelSmall, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                            .background(statusColor.copy(alpha = 0.2f))
                            .padding(8.dp)
                    ) {
                        Text(text = statusText, style = androidx.compose.material3.MaterialTheme.typography.labelSmall, color = statusColor)
                    }
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = "${log.method} ${log.path}", style = androidx.compose.material3.MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                Text(text = "${log.latencyMs}ms", style = androidx.compose.material3.MaterialTheme.typography.labelSmall, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
            )

            if (log.errorMessage != null) {
                Text(
                    text = log.errorMessage!!,
                    style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    color = Color.Red,
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.overflow.Ellipsis
                )
            }

            if (log.requestTokens != null || log.responseTokens != null) {
                Text(
                    text = "Tokens: ${log.requestTokens ?: 0} → ${log.responseTokens ?: 0}",
                    style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
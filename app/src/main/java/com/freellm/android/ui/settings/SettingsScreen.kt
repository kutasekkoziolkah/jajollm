package com.freellm.android.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.spacedBy
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.freellm.android.R
import com.freellm.android.data.db.ProviderEntity
import com.freellm.android.data.db.ProviderType
import com.freellm.android.service.ProxyForegroundService
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.EntryPoints
import javax.inject.Inject

@AndroidEntryPoint
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val serviceEntryPoint = EntryPoints.get(context, ProxyForegroundService::class.java)

    var serverPort by remember { mutableStateOf("8080") }
    var apiKey by remember { mutableStateOf("") }
    var autoStart by remember { mutableStateOf(false) }
    var enableStreaming by remember { mutableStateOf(true) }
    var requestTimeout by remember { mutableStateOf("60000") }
    var routingStrategy by remember { mutableStateOf("BALANCED") }

    var providers by remember { mutableStateOf<List<ProviderEntity>>(emptyList()) }
    var showingAddProvider by remember { mutableStateOf(false) }
    var newProviderName by remember { mutableStateOf("") }
    var newProviderType by remember { mutableStateOf(ProviderType.OPENAI_COMPATIBLE) }
    var newProviderApiKey by remember { mutableStateOf("") }
    var newProviderBaseUrl by remember { mutableStateOf("") }
    var newProviderModels by remember { mutableStateOf("") }
    var newProviderEnabled by remember { mutableStateOf(true) }

    // Load settings
    androidx.compose.runtime.LaunchedEffect(true) {
        serverPort = serviceEntryPoint.getCurrentPort().toString()
        // In a real app, you'd load these from the repository
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Server Settings
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(text = "Ustawienia serwera", style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                Divider(modifier = Modifier.padding(vertical = 8.dp))

                OutlinedTextField(
                    value = serverPort,
                    onValueChange = { serverPort = it },
                    label = { Text(stringResource(R.string.server_port)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(top = 16.dp))

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text(stringResource(R.string.api_key)) },
                    placeholder = { Text(stringResource(R.string.api_key_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    visualTransformation = androidx.compose.foundation.text.PasswordVisualTransformation()
                )

                androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(top = 16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Auto-start przy starcie systemu")
                    androidx.compose.foundation.layout.Spacer(modifier = Modifier.weight(1f))
                    Switch(checked = autoStart, onCheckedChange = { autoStart = it })
                }

                androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(top = 16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Włącz streaming")
                    androidx.compose.foundation.layout.Spacer(modifier = Modifier.weight(1f))
                    Switch(checked = enableStreaming, onCheckedChange = { enableStreaming = it })
                }
            }
        }

        // Provider Settings
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = stringResource(R.string.providers_config), style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                    Button(onClick = { showingAddProvider = true }) {
                        Text(text = stringResource(R.string.add_provider))
                    }
                }
                Divider(modifier = Modifier.padding(vertical = 8.dp))

                if (providers.isEmpty()) {
                    Text(
                        text = "Brak skonfigurowanych dostawców",
                        style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)
                    )
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        providers.forEach { provider ->
                            ProviderCard(provider = provider, onDelete = { /* delete */ }, onEdit = { /* edit */ })
                        }
                    }
                }
            }
        }

        // Advanced Settings
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(text = "Ustawienia zaawansowane", style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                Divider(modifier = Modifier.padding(vertical = 8.dp))

                OutlinedTextField(
                    value = requestTimeout,
                    onValueChange = { requestTimeout = it },
                    label = { Text("Timeout zapytania (ms)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(top = 16.dp))

                // Routing strategy dropdown would go here
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Strategia routingu")
                    androidx.compose.foundation.layout.Spacer(modifier = Modifier.weight(1f))
                    Text(text = routingStrategy, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, color = androidx.compose.material3.MaterialTheme.colorScheme.primary)
                }
            }
        }

        // Save Button
        Button(
            onClick = {
                // Save settings
                serviceEntryPoint.reloadService(context)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = "Zapisz i zrestartuj serwer")
        }
    }

    // Add Provider Dialog
    if (showingAddProvider) {
        AddProviderDialog(
            onDismiss = { showingAddProvider = false },
            onAdd = { name, type, apiKey, baseUrl, models, enabled ->
                // Add provider logic
                showingAddProvider = false
            }
        )
    }
}

@Composable
fun ProviderCard(
    provider: ProviderEntity,
    onDelete: () -> Unit,
    onEdit: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(text = provider.name, style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
                    Text(text = provider.type.value, style = androidx.compose.material3.MaterialTheme.typography.labelSmall, color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(text = "Modele: ${provider.models}", style = androidx.compose.material3.MaterialTheme.typography.labelSmall, maxLines = 1, overflow = androidx.compose.ui.text.overflow.Ellipsis)
                }
                Column(
                    horizontalAlignment = Alignment.End
                ) {
                    androidx.compose.material3.IconButton(onClick = onEdit) {
                        Icon(androidx.compose.material3.icons.filled.Edit, contentDescription = "Edytuj")
                    }
                    androidx.compose.material3.IconButton(onClick = onDelete) {
                        Icon(androidx.compose.material3.icons.filled.Delete, contentDescription = "Usuń", tint = Color.Red)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddProviderDialog(
    onDismiss: () -> Unit,
    onAdd: (String, ProviderType, String, String, String, Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(ProviderType.OPENAI_COMPATIBLE) }
    var apiKey by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf("") }
    var models by remember { mutableStateOf("") }
    var enabled by remember { mutableStateOf(true) }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Dodaj dostawcę") },
        text = {
            Column(modifier = Modifier.padding(16.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nazwa") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text("Klucz API") }, modifier = Modifier.fillMaxWidth(), visualTransformation = androidx.compose.foundation.text.PasswordVisualTransformation())
                OutlinedTextField(value = baseUrl, onValueChange = { baseUrl = it }, label = { Text("Base URL (opcjonalnie)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = models, onValueChange = { models = it }, label = { Text("Modele (oddzielone przecinkami)") }, modifier = Modifier.fillMaxWidth())
                // Type selector would go here
            }
        },
        confirmButton = {
            Button(onClick = { onAdd(name, type, apiKey, baseUrl, models, enabled) }) {
                Text("Dodaj")
            }
        },
        dismissButton = {
            Button(onClick = onDismiss) {
                Text("Anuluj")
            }
        }
    )
}
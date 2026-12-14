package com.freellm.android.ui.testchat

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.freellm.android.R
import com.freellm.android.data.model.ChatCompletionRequest
import com.freellm.android.data.model.ChatMessage
import com.freellm.android.service.ProxyForegroundService
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.EntryPoints
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import java.util.UUID

@AndroidEntryPoint
@Composable
fun TestChatScreen(
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val serviceEntryPoint = EntryPoints.get(context, ProxyForegroundService::class.java)

    var messages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var inputText by remember { mutableStateOf("") }
    var selectedModel by remember { mutableStateOf("auto") }
    var temperature by remember { mutableStateOf(0.7f) }
    var maxTokens by remember { mutableStateOf(2048) }
    var streaming by remember { mutableStateOf(true) }
    var isLoading by remember { mutableStateOf(false) }
    var availableModels by remember { mutableStateOf<List<String>>(listOf("auto")) }

    // Load models when server is running
    androidx.compose.runtime.LaunchedEffect(serviceEntryPoint.isServerRunning()) {
        if (serviceEntryPoint.isServerRunning()) {
            loadModels()
        }
    }

    fun loadModels() {
        kotlinx.coroutines.launch(androidx.lifecycle.lifecycleScope) {
            // In a real implementation, you'd call the /v1/models endpoint
            // For now, use a static list
            availableModels = listOf("auto", "gpt-3.5-turbo", "gpt-4", "gemini-pro", "claude-3-haiku")
        }
    }

    fun sendMessage() {
        if (inputText.isBlank() || isLoading) return

        val userMessage = ChatMessage(role = "user", content = inputText.trim())
        val newMessages = messages + userMessage
        messages = newMessages
        val currentInput = inputText
        inputText = ""
        isLoading = true

        kotlinx.coroutines.launch(androidx.lifecycle.lifecycleScope) {
            try {
                val port = serviceEntryPoint.getCurrentPort()
                val url = "http://127.0.0.1:$port/v1/chat/completions"

                val request = ChatCompletionRequest(
                    model = selectedModel,
                    messages = newMessages,
                    temperature = temperature,
                    max_tokens = maxTokens,
                    stream = streaming
                )

                // In a real implementation, you'd use Ktor client to make the request
                // For now, simulate a response
                kotlinx.coroutines.delay(1000)

                val assistantMessage = ChatMessage(
                    role = "assistant",
                    content = "To jest symulowana odpowiedź od modelu $selectedModel. W pełnej implementacji tutaj byłaby odpowiedź z serwera proxy."
                )
                messages = newMessages + assistantMessage
            } catch (e: Exception) {
                val errorMessage = ChatMessage(
                    role = "assistant",
                    content = "Błąd: ${e.message}"
                )
                messages = newMessages + errorMessage
            } finally {
                isLoading = false
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Model Selection
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(onClick = { /* show model picker */ }) {
                Text("Model: $selectedModel")
            }
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.weight(1f))
            Switch(checked = streaming, onCheckedChange = { streaming = it }) {
                Text(stringResource(R.string.streaming))
            }
        }

        // Chat Messages
        Card(modifier = Modifier.fillMaxSize().weight(1f)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)
            ) {
                items(messages) { message ->
                    MessageBubble(message = message)
                }
            }
        }

        // Input Area
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text(stringResource(R.string.message_hint)) },
                    modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    onImeActionPerformed = { action, _ ->
                        if (action == ImeAction.Send) sendMessage()
                    },
                    singleLine = false,
                    maxLines = 5
                )
                Button(onClick = { sendMessage() }, enabled = !isLoading && inputText.isNotBlank()) {
                    if (isLoading) {
                        androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    } else {
                        Icon(androidx.compose.material3.icons.filled.Send, contentDescription = "Wyślij")
                    }
                }
            }

            // Parameters
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text("Temp: ${"%.1f".format(temperature)}")
                androidx.compose.material3.Slider(
                    value = temperature,
                    onValueChange = { temperature = it },
                    valueRange = 0f..2f,
                    modifier = Modifier.weight(1f)
                )
                Text("Max tokens: $maxTokens")
            }
        }
    }
}

@Composable
fun MessageBubble(message: ChatMessage) {
    val isUser = message.role == "user"
    val content = when (message.content) {
        is String -> message.content
        else -> message.content.toString()
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.8f)
                .padding(vertical = 4.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isUser) 
                    androidx.compose.material3.MaterialTheme.colorScheme.primaryContainer
                else 
                    androidx.compose.material3.MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isUser) "Ty" else "Asystent",
                        style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (message.reasoning_content != null) {
                        Text(text = "💭", style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
                    }
                }
                Text(text = content, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium)
                if (message.reasoning_content != null) {
                    Text(
                        text = "Myślenie: ${message.reasoning_content}",
                        style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
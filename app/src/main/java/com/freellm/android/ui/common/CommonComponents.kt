package com.freellm.android.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AppBarDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.icons.Icons
import androidx.compose.material3.icons.filled.Menu
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.freellm.android.R
import com.freellm.android.ui.dashboard.DashboardScreen
import com.freellm.android.ui.logs.LogsScreen
import com.freellm.android.ui.settings.SettingsScreen
import com.freellm.android.ui.testchat.TestChatScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FreeLLMTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    MaterialTheme {
        content()
    }
}

@Composable
fun AppScaffold(
    navController: NavController,
    snackbarHostState: SnackbarHostState,
    currentRoute: String?,
    onNavigationClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("FreeLLM Android", fontSize = 20.sp) },
                navigationIcon = {
                    IconButton(onClick = onNavigationClick) {
                        Icon(Icons.Default.Menu, contentDescription = "Menu")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            content()
        }
    }
}

@Composable
fun AppNavHost(
    navController: NavController,
    startDestination: String = "dashboard"
) {
    NavHost(navController, startDestination) {
        composable("dashboard") {
            DashboardScreen(onNavigateToSettings = { navController.navigate("settings") })
        }
        composable("settings") {
            SettingsScreen(onNavigateBack = { navController.popBackStack() })
        }
        composable("logs") {
            LogsScreen(onNavigateBack = { navController.popBackStack() })
        }
        composable("testchat") {
            TestChatScreen(onNavigateBack = { navController.popBackStack() })
        }
    }
}

@Composable
fun NavigationDrawer(
    isOpen: Boolean,
    onClose: () -> Unit,
    currentRoute: String?,
    onNavigate: (String) -> Unit
) {
    // Simplified - would use ModalNavigationDrawer in full implementation
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
    ) {
        if (isOpen) {
            Card(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(280.dp)
                    .padding(16.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Menu", style = MaterialTheme.typography.headlineMedium)
                    Divider()
                    NavItem("Dashboard", "dashboard", currentRoute == "dashboard", onNavigate)
                    NavItem("Test Chat", "testchat", currentRoute == "testchat", onNavigate)
                    NavItem("Logi", "logs", currentRoute == "logs", onNavigate)
                    NavItem("Ustawienia", "settings", currentRoute == "settings", onNavigate)
                }
            }
        }
    }
}

@Composable
fun NavItem(
    title: String,
    route: String,
    isSelected: Boolean,
    onClick: (String) -> Unit
) {
    val colors = if (isSelected) {
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    } else {
        CardDefaults.cardColors()
    }

    Card(
        onClick = { onClick(route) },
        colors = colors,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(text = title, modifier = Modifier.padding(16.dp))
    }
}

@Composable
fun StatusIndicator(
    isRunning: Boolean,
    text: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(12.dp)
                .background(if (isRunning) Color.Green else Color.Red)
                .clip(androidx.compose.ui.graphics.CircleShape)
        )
        androidx.compose.foundation.layout.Spacer(modifier = Modifier.padding(start = 8.dp))
        Text(text = text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun CopyableText(
    text: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(text = text, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = androidx.compose.ui.text.overflow.Ellipsis)
        }
        androidx.compose.material3.IconButton(onClick = {
            android.content.ClipboardManager.getInstance().setText(text)
        }) {
            Icon(Icons.Default.ContentCopy, contentDescription = "Kopiuj")
        }
    }
}
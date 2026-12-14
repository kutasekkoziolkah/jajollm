package com.freellm.android.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.freellm.android.R
import com.freellm.android.ui.common.FreeLLMTheme
import com.freellm.android.ui.dashboard.DashboardScreen
import com.freellm.android.ui.logs.LogsScreen
import com.freellm.android.ui.settings.SettingsScreen
import com.freellm.android.ui.testchat.TestChatScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val snackbarHostState = remember { SnackbarHostState() }
    private val navController = rememberNavController()
    private var drawerOpen by remember { mutableStateOf(false) }
    private var currentRoute by remember { mutableStateOf("dashboard") }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FreeLLMTheme {
                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    drawerContent = {
                        NavigationDrawer(
                            isOpen = drawerOpen,
                            onClose = { drawerOpen = false },
                            currentRoute = currentRoute,
                            onNavigate = { route ->
                                navController.navigate(route) { popUpTo("dashboard") { inclusive = false } }
                                drawerOpen = false
                                currentRoute = route
                            }
                        )
                    },
                    drawerGesturesEnabled = true
                ) { padding ->
                    NavHost(navController, "dashboard", modifier = Modifier.fillMaxSize().padding(padding)) {
                        composable("dashboard") {
                            DashboardScreen(onNavigateToSettings = { drawerOpen = true })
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
            }
        }
    }
}

@Composable
fun NavigationDrawer(
    isOpen: Boolean,
    onClose: () -> Unit,
    currentRoute: String,
    onNavigate: (String) -> Unit
) {
    androidx.compose.material3.ModalNavigationDrawer(
        drawerState = rememberDrawerState(initialValue = if (isOpen) androidx.compose.material3.DrawerValue.Open else androidx.compose.material3.DrawerValue.Closed),
        drawerContent = {
            androidx.compose.material3.NavigationDrawer(
                modifier = Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp).fillMaxSize(),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                ) {
                    Text("FreeLLM Android", style = androidx.compose.material3.MaterialTheme.typography.headlineMedium, color = androidx.compose.material3.MaterialTheme.colorScheme.primary)
                    androidx.compose.material3.Divider()

                    NavigationDrawerItem(
                        label = { Text("Dashboard") },
                        selected = currentRoute == "dashboard",
                        onClick = { onNavigate("dashboard") },
                        icon = { androidx.compose.material3.Icon(androidx.compose.material3.icons.filled.Dashboard, contentDescription = "") }
                    )
                    NavigationDrawerItem(
                        label = { Text("Test Chat") },
                        selected = currentRoute == "testchat",
                        onClick = { onNavigate("testchat") },
                        icon = { androidx.compose.material3.Icon(androidx.compose.material3.icons.filled.Chat, contentDescription = "") }
                    )
                    NavigationDrawerItem(
                        label = { Text("Logi") },
                        selected = currentRoute == "logs",
                        onClick = { onNavigate("logs") },
                        icon = { androidx.compose.material3.Icon(androidx.compose.material3.icons.filled.Article, contentDescription = "") }
                    )
                    NavigationDrawerItem(
                        label = { Text("Ustawienia") },
                        selected = currentRoute == "settings",
                        onClick = { onNavigate("settings") },
                        icon = { androidx.compose.material3.Icon(androidx.compose.material3.icons.filled.Settings, contentDescription = "") }
                    )
                }
            }
        }
    )
}
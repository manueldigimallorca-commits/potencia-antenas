package com.manuelcoso.potenciaantenas.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.manuelcoso.potenciaantenas.R
import com.manuelcoso.potenciaantenas.ui.LocalAppContainer
import com.manuelcoso.potenciaantenas.ui.live.LiveScreen
import com.manuelcoso.potenciaantenas.ui.live.LiveViewModel
import com.manuelcoso.potenciaantenas.ui.measure.SignalMeasureScreen
import com.manuelcoso.potenciaantenas.ui.measure.SignalMeasureViewModel
import com.manuelcoso.potenciaantenas.ui.sessions.SessionDetailScreen
import com.manuelcoso.potenciaantenas.ui.sessions.SessionDetailViewModel
import com.manuelcoso.potenciaantenas.ui.sessions.SessionsScreen
import com.manuelcoso.potenciaantenas.ui.sessions.SessionsViewModel
import com.manuelcoso.potenciaantenas.ui.settings.SettingsScreen

private data class Destination(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector,
)

private val destinations = listOf(
    Destination("live", R.string.live_tab, Icons.Default.Place),
    Destination("sessions", R.string.sessions_title, Icons.AutoMirrored.Filled.List),
    Destination("settings", R.string.settings_title, Icons.Default.Settings),
)

@Composable
fun AppNavigation() {
    val container = LocalAppContainer.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        bottomBar = {
            if (currentRoute != "measure" && currentRoute?.startsWith("session/") != true) NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                destinations.forEach { destination ->
                    val selected = currentRoute == destination.route ||
                        (destination.route == "sessions" && currentRoute?.startsWith("session/") == true)
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(destination.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(destination.icon, contentDescription = null) },
                        label = { Text(stringResource(destination.labelRes)) },
                    )
                }
            }
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "live",
            modifier = Modifier.padding(padding),
        ) {
            composable("live") {
                val viewModel: LiveViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            LiveViewModel(container.sessionRepository, container.settingsRepository)
                        }
                    },
                )
                LiveScreen(
                    viewModel = viewModel,
                    onMeasure = { navController.navigate("measure") { launchSingleTop = true } },
                )
            }

            composable("measure") {
                val viewModel: SignalMeasureViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            SignalMeasureViewModel(
                                container.createTelephonyCollector(),
                                container.settingsRepository,
                            )
                        }
                    },
                )
                SignalMeasureScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }

            composable("sessions") {
                val viewModel: SessionsViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer { SessionsViewModel(container.sessionRepository) }
                    },
                )
                SessionsScreen(
                    viewModel = viewModel,
                    onOpenSession = { id -> navController.navigate("session/$id") },
                )
            }

            composable(
                route = "session/{sessionId}",
                arguments = listOf(navArgument("sessionId") { type = NavType.LongType }),
            ) { entry ->
                val sessionId = entry.arguments?.getLong("sessionId") ?: 0L
                val viewModel: SessionDetailViewModel = viewModel(
                    key = "session-$sessionId",
                    factory = viewModelFactory {
                        initializer {
                            SessionDetailViewModel(container.sessionRepository, sessionId)
                        }
                    },
                )
                SessionDetailScreen(
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onDeleted = {
                        navController.popBackStack("sessions", inclusive = false)
                    },
                )
            }

            composable("settings") {
                SettingsScreen()
            }
        }
    }
}

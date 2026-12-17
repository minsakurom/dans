package com.nexo.wear

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.nexo.core.designsystem.components.NexoMonogram
import com.nexo.core.designsystem.theme.NexoTheme
import com.nexo.core.navigation.NexoDestination
import com.nexo.core.navigation.NexoNavigator
import com.nexo.module.health.NexoHealthDescriptor
import com.nexo.module.health.ui.ActivityScreen
import com.nexo.module.health.ui.HealthDashboardScreen
import com.nexo.module.health.ui.HealthSettingsScreen
import com.nexo.module.health.ui.HealthViewModel
import com.nexo.module.health.ui.HeartRateScreen
import com.nexo.module.health.ui.HistoryScreen
import com.nexo.module.health.ui.InsightsScreen
import com.nexo.wear.feature.diagnostics.DiagnosticsRoute
import com.nexo.wear.feature.diagnostics.DiagnosticsViewModel
import com.nexo.wear.feature.modules.ModulesRoute
import com.nexo.wear.feature.modules.ModulesViewModel
import com.nexo.wear.feature.options.AboutRoute
import com.nexo.wear.feature.options.AppInfoViewModel
import com.nexo.wear.feature.options.OptionsScreen
import com.nexo.wear.feature.options.UpdatesRoute
import com.nexo.wear.feature.settings.SettingsRoute
import com.nexo.wear.feature.settings.SettingsViewModel
import kotlinx.coroutines.delay

/** Duración del splash de marca antes de mostrar la portada. */
private const val SPLASH_DURATION_MS = 900L

/**
 * Raíz de la interfaz: tema, splash de marca y grafo de navegación.
 *
 * Cada destino obtiene su ViewModel con una fábrica explícita que recibe solo los contratos que
 * necesita. Las features no conocen el contenedor ni el `NavController`.
 */
@Composable
fun NexoApp(container: NexoContainer) {
    NexoTheme {
        var showSplash by rememberSaveable { mutableStateOf(true) }
        LaunchedEffect(Unit) {
            if (showSplash) {
                delay(SPLASH_DURATION_MS)
                showSplash = false
            }
        }
        AppScaffold {
            Crossfade(targetState = showSplash) { splash ->
                if (splash) {
                    NexoSplash()
                } else {
                    NexoNavHost(container)
                }
            }
        }
    }
}

/** Splash de marca: solo el monograma "N" y el nombre, sin textos de estado. */
@Composable
private fun NexoSplash() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            NexoMonogram(modifier = Modifier.size(68.dp))
            Spacer(Modifier.height(10.dp))
            Text(
                text = "NEXO",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                letterSpacing = 5.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun NexoNavHost(container: NexoContainer) {
    val navController = rememberSwipeDismissableNavController()
    val navigator: NexoNavigator = remember(navController) {
        object : NexoNavigator {
            override fun navigateTo(destination: NexoDestination) {
                if (destination == NexoDestination.START) {
                    navController.popBackStack(NexoDestination.START.route, inclusive = false)
                } else {
                    navController.navigate(destination.route)
                }
            }

            override fun navigateBack(): Boolean = navController.popBackStack()
        }
    }

    SwipeDismissableNavHost(
        navController = navController,
        startDestination = NexoDestination.START.route,
        modifier = Modifier.fillMaxSize(),
    ) {
        composable(NexoDestination.MODULES.route) {
            val viewModel: ModulesViewModel = viewModel(
                factory = ModulesViewModel.factory(
                    moduleManager = container.moduleManager,
                    moduleCatalog = container.moduleCatalog,
                ),
            )
            ModulesRoute(
                viewModel = viewModel,
                onOpenOptions = { navigator.navigateTo(NexoDestination.OPTIONS) },
                openableModuleIds = setOf(NexoHealthDescriptor.MODULE_ID),
                onOpenModule = { moduleId ->
                    if (moduleId == NexoHealthDescriptor.MODULE_ID) {
                        navigator.navigateTo(NexoDestination.HEALTH_DASHBOARD)
                    }
                },
            )
        }

        composable(NexoDestination.OPTIONS.route) {
            OptionsScreen(
                onOpenSettings = { navigator.navigateTo(NexoDestination.SETTINGS) },
                onOpenDiagnostics = { navigator.navigateTo(NexoDestination.DIAGNOSTICS) },
                onOpenUpdates = { navigator.navigateTo(NexoDestination.UPDATES) },
                onOpenAbout = { navigator.navigateTo(NexoDestination.ABOUT) },
            )
        }

        composable(NexoDestination.SETTINGS.route) {
            val viewModel: SettingsViewModel = viewModel(
                factory = SettingsViewModel.factory(
                    settingsRepository = container.settingsRepository,
                    connectivityMonitor = container.connectivityMonitor,
                    appInfoProvider = container.appInfoProvider,
                ),
            )
            SettingsRoute(viewModel = viewModel)
        }

        composable(NexoDestination.DIAGNOSTICS.route) {
            val viewModel: DiagnosticsViewModel = viewModel(
                factory = DiagnosticsViewModel.factory(
                    diagnosticsService = container.diagnosticsService,
                ),
            )
            DiagnosticsRoute(viewModel = viewModel)
        }

        composable(NexoDestination.UPDATES.route) {
            val viewModel: AppInfoViewModel = viewModel(
                factory = AppInfoViewModel.factory(container.appInfoProvider),
            )
            UpdatesRoute(viewModel = viewModel)
        }

        composable(NexoDestination.ABOUT.route) {
            val viewModel: AppInfoViewModel = viewModel(
                factory = AppInfoViewModel.factory(container.appInfoProvider),
            )
            AboutRoute(viewModel = viewModel)
        }

        composable(NexoDestination.HEALTH_DASHBOARD.route) {
            val healthVm = rememberHealthViewModel(container)
            val uiState by healthVm.uiState.collectAsStateWithLifecycle()
            val permissionLauncher = rememberHealthPermissionLauncher(healthVm)
            HealthDashboardScreen(
                uiState = uiState,
                onOpenHeartRate = { navigator.navigateTo(NexoDestination.HEALTH_HEART_RATE) },
                onOpenActivity = { navigator.navigateTo(NexoDestination.HEALTH_ACTIVITY) },
                onOpenHistory = { navigator.navigateTo(NexoDestination.HEALTH_HISTORY) },
                onOpenInsights = { navigator.navigateTo(NexoDestination.HEALTH_INSIGHTS) },
                onOpenSettings = { navigator.navigateTo(NexoDestination.HEALTH_SETTINGS) },
                onRequestPermissions = {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.BODY_SENSORS,
                            Manifest.permission.ACTIVITY_RECOGNITION,
                        ),
                    )
                },
            )
        }

        composable(NexoDestination.HEALTH_HEART_RATE.route) {
            val healthVm = rememberHealthViewModel(container)
            val uiState by healthVm.uiState.collectAsStateWithLifecycle()
            val permissionLauncher = rememberHealthPermissionLauncher(healthVm)
            HeartRateScreen(
                uiState = uiState,
                onStartMeasure = healthVm::startHeartRateMeasure,
                onStopMeasure = healthVm::stopHeartRateMeasure,
                onRequestBodySensors = {
                    permissionLauncher.launch(arrayOf(Manifest.permission.BODY_SENSORS))
                },
            )
        }

        composable(NexoDestination.HEALTH_ACTIVITY.route) {
            val healthVm = rememberHealthViewModel(container)
            val uiState by healthVm.uiState.collectAsStateWithLifecycle()
            val permissionLauncher = rememberHealthPermissionLauncher(healthVm)
            ActivityScreen(
                uiState = uiState,
                onRequestActivityPermission = {
                    permissionLauncher.launch(arrayOf(Manifest.permission.ACTIVITY_RECOGNITION))
                },
            )
        }

        composable(NexoDestination.HEALTH_HISTORY.route) {
            val healthVm = rememberHealthViewModel(container)
            val uiState by healthVm.uiState.collectAsStateWithLifecycle()
            HistoryScreen(uiState = uiState)
        }

        composable(NexoDestination.HEALTH_INSIGHTS.route) {
            val healthVm = rememberHealthViewModel(container)
            val uiState by healthVm.uiState.collectAsStateWithLifecycle()
            InsightsScreen(uiState = uiState)
        }

        composable(NexoDestination.HEALTH_SETTINGS.route) {
            val healthVm = rememberHealthViewModel(container)
            val uiState by healthVm.uiState.collectAsStateWithLifecycle()
            val permissionLauncher = rememberHealthPermissionLauncher(healthVm)
            HealthSettingsScreen(
                uiState = uiState,
                onTogglePassiveTracking = healthVm::setPassiveTrackingEnabled,
                onToggleReminder = healthVm::setReminderEnabled,
                onChangeReminderInterval = healthVm::setReminderIntervalMinutes,
                onRequestPermissions = {
                    permissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.BODY_SENSORS,
                            Manifest.permission.ACTIVITY_RECOGNITION,
                        ),
                    )
                },
                onClearData = healthVm::clearLocalData,
            )
        }
    }
}

@Composable
private fun rememberHealthViewModel(container: NexoContainer): HealthViewModel {
    val coord = container.healthCoordinator
    return viewModel(
        factory = HealthViewModel.factory(
            sensorGateway = coord.sensorGateway,
            historyRepository = coord.historyRepository,
            permissionProvider = coord.permissionProvider,
            moduleEnabled = coord.moduleEnabled,
        ),
    )
}

@Composable
private fun rememberHealthPermissionLauncher(healthVm: HealthViewModel) =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        healthVm.refreshPermissionsAndCapabilities()
    }

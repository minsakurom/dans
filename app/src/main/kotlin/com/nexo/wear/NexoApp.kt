package com.nexo.wear

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.nexo.core.designsystem.theme.NexoTheme
import com.nexo.core.navigation.NexoDestination
import com.nexo.core.navigation.NexoNavigator
import com.nexo.wear.feature.diagnostics.DiagnosticsRoute
import com.nexo.wear.feature.diagnostics.DiagnosticsViewModel
import com.nexo.wear.feature.home.HomeRoute
import com.nexo.wear.feature.home.HomeViewModel
import com.nexo.wear.feature.modules.ModulesRoute
import com.nexo.wear.feature.modules.ModulesViewModel
import com.nexo.wear.feature.settings.SettingsRoute
import com.nexo.wear.feature.settings.SettingsViewModel

/**
 * Raíz de la interfaz: tema, scaffold de Wear y grafo de navegación.
 *
 * Cada destino obtiene su ViewModel con una fábrica explícita que recibe solo los contratos que
 * necesita. Las features no conocen el contenedor ni el `NavController`.
 */
@Composable
fun NexoApp(container: NexoContainer) {
    NexoTheme {
        AppScaffold {
            val navController = rememberSwipeDismissableNavController()
            val navigator: NexoNavigator = remember(navController) {
                object : NexoNavigator {
                    override fun navigateTo(destination: NexoDestination) {
                        if (destination == NexoDestination.HOME) {
                            navController.popBackStack(NexoDestination.HOME.route, inclusive = false)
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
                composable(NexoDestination.HOME.route) {
                    val viewModel: HomeViewModel = viewModel(
                        factory = HomeViewModel.factory(
                            moduleManager = container.moduleManager,
                            diagnosticsService = container.diagnosticsService,
                        ),
                    )
                    HomeRoute(
                        viewModel = viewModel,
                        onOpenModules = { navigator.navigateTo(NexoDestination.MODULES) },
                        onOpenSettings = { navigator.navigateTo(NexoDestination.SETTINGS) },
                        onOpenDiagnostics = { navigator.navigateTo(NexoDestination.DIAGNOSTICS) },
                    )
                }

                composable(NexoDestination.MODULES.route) {
                    val viewModel: ModulesViewModel = viewModel(
                        factory = ModulesViewModel.factory(
                            moduleManager = container.moduleManager,
                            moduleCatalog = container.moduleCatalog,
                        ),
                    )
                    ModulesRoute(viewModel = viewModel)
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
            }
        }
    }
}

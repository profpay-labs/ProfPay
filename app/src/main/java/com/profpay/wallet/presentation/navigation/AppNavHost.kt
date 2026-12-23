package com.profpay.wallet.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.domain.user.model.AppState
import com.profpay.domain.user.repository.UserAgreement
import com.profpay.feature.auth.presentation.AppLockChallenge
import com.profpay.feature.auth.presentation.SessionGate
import com.profpay.feature.auth.presentation.model.LockState
import com.profpay.feature.auth.presentation.model.PinLockViewModel
import com.profpay.feature.onboarding.presentation.welcome.WelcomeRoute
import com.profpay.feature.settings.presentation.security.recovery.ProfileRecoveryFileRoute
import com.profpay.wallet.notification.NotificationOpenViewModel
import com.profpay.wallet.presentation.connection.ConnectionHost
import com.profpay.wallet.presentation.connection.ProvideOnboardingConnection
import com.profpay.wallet.presentation.startup.AppStateUiState
import com.profpay.wallet.presentation.startup.AppStateViewModel

@Composable
fun AppNavHost(
    navController: NavHostController,
    networkMonitor: NetworkMonitor,
    agreement: UserAgreement,
    splash: @Composable () -> Unit,
    pinLockViewModel: PinLockViewModel = hiltViewModel(),
    appStateViewModel: AppStateViewModel = hiltViewModel(),
    notifications: NotificationOpenViewModel = hiltViewModel(),
) {
    val appState by appStateViewModel.appState.collectAsStateWithLifecycle()
    val lock by pinLockViewModel.lockState.collectAsStateWithLifecycle(minActiveState = Lifecycle.State.CREATED)
    val connection by networkMonitor.state.collectAsStateWithLifecycle()
    val profileRestore by appStateViewModel.profileRestore.collectAsStateWithLifecycle()

    val loaded = appState as? AppStateUiState.Loaded
    if (loaded == null) {
        splash()
        return
    }

    SessionGate(
        unlocked = lock == LockState.None,
        challenge = {
            AppLockChallenge(
                state = lock,
                viewModel = pinLockViewModel,
                frame = pinScreenFrame(),
                splash = splash,
            )
        },
    ) {
        ProfileRecoveryFileRoute(
            recovery = appStateViewModel.profileRecovery,
            phase = profileRestore,
            unlocked = lock == LockState.None,
        ) { openProfileFile ->
            ConnectionHost(connection, appStateViewModel::retryConnection, profileRestore, openProfileFile) {
                val start = remember(navController) {
                    determineStartRoute(loaded.appState, agreement.isAccepted())
                }

                ProvideOnboardingConnection {
                    NavHost(navController = navController, startDestination = start) {
                        composable<Route.Welcome> {
                            WelcomeRoute {
                                navController.navigate(Route.OnboardingGraph) {
                                    popUpTo(Route.Welcome) { inclusive = true }
                                    launchSingleTop = true
                                }
                            }
                        }

                        composable<Route.MainGraph> {
                            MainScreen(notifications = notifications)
                        }

                        onboardingNavGraph(navController, appStateViewModel::refresh)
                    }
                }
            }
        }
    }
}

/**
 * Определяет стартовый route на основе AppState.
 *
 * Логика:
 * - Не принял соглашение → Welcome
 * - Не зарегистрирован → OnboardingGraph
 * - Зарегистрирован, но нет кошельков → OnboardingGraph (нужно создать кошелёк)
 * - Зарегистрирован и есть кошельки → MainGraph
 */
internal fun determineStartRoute(
    appState: AppState,
    isAcceptedRules: Boolean,
): Route {
    // 1. Соглашение не принято — показываем welcome
    if (!isAcceptedRules) {
        return Route.Welcome
    }

    // 2. Определяем по AppState
    return when (appState) {
        is AppState.NotRegistered -> Route.OnboardingGraph
        AppState.NeedsProfileRestore -> Route.MainGraph

        is AppState.Registered -> {
            if (appState.hasWallets) {
                Route.MainGraph
            } else {
                // Зарегистрирован, но кошельков нет (edge case)
                Route.OnboardingGraph
            }
        }
    }
}

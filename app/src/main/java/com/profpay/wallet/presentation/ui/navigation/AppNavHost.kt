package com.profpay.wallet.presentation.ui.navigation

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.domain.user.model.AppState
import com.profpay.wallet.PrefKeys
import com.profpay.wallet.presentation.ui.connection.ConnectionHost
import com.profpay.wallet.presentation.ui.navigation.graphs.authNavGraph
import com.profpay.wallet.presentation.ui.navigation.graphs.mainNavGraph
import com.profpay.wallet.presentation.ui.navigation.graphs.onboardingNavGraph
import com.profpay.wallet.presentation.ui.shared.sharedPref
import com.profpay.wallet.presentation.viewmodel.AppStateUiState
import com.profpay.wallet.presentation.viewmodel.AppStateViewModel
import com.profpay.wallet.presentation.viewmodel.pinlock.LockState
import com.profpay.wallet.presentation.viewmodel.pinlock.PinLockViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter

@RequiresApi(Build.VERSION_CODES.S)
@Composable
fun AppNavHost(
    navController: NavHostController,
    networkMonitor: NetworkMonitor,
    splash: @Composable () -> Unit,
    pinLockViewModel: PinLockViewModel = hiltViewModel(),
    appStateViewModel: AppStateViewModel = hiltViewModel(),
) {
    val sharedPref = sharedPref()

    // Проверяем PIN-состояние при первом запуске
    LaunchedEffect(Unit) {
        pinLockViewModel.checkPinState()
    }

    // Обработка navigation: ждём ОБА состояния
    LaunchedEffect(Unit) {
        combine(
            pinLockViewModel.navigationEvents,
            appStateViewModel.appState
        ) { lockState, appStateUi ->
            Pair(lockState, appStateUi)
        }
            .filter { (_, appStateUi) -> appStateUi is AppStateUiState.Loaded }
            .collect { (lockState, appStateUi) ->
                val currentAppState = (appStateUi as AppStateUiState.Loaded).appState

                val targetRoute: Route = when (lockState) {
                    LockState.RequireCreation -> Route.PinCreate
                    LockState.RequireUnlock -> Route.PinUnlock
                    LockState.None -> determineStartRoute(
                        appState = currentAppState,
                        // Согласие могло измениться после запуска, до следующей разблокировки.
                        isAcceptedRules = sharedPref.getBoolean(PrefKeys.ACCEPTED_RULES, false),
                    )
                }

                // Восстановление серверного профиля не должно сбрасывать открытый экран.
                val alreadyOpen = navController.currentDestination?.hierarchy?.any {
                    it.route == targetRoute::class.qualifiedName
                } == true
                if (!alreadyOpen) {
                    if (lockState == LockState.None) {
                        // При разблокировке очищаем backstack и переходим
                        navController.navigate(targetRoute) {
                            popUpTo(0) { inclusive = true }
                            launchSingleTop = true
                        }
                    } else {
                        navController.navigate(targetRoute) {
                            launchSingleTop = true
                        }
                    }
                }
            }
    }

    val connection by networkMonitor.state.collectAsStateWithLifecycle()
    val profileRestore by appStateViewModel.profileRestore.collectAsStateWithLifecycle()
    ConnectionHost(connection, appStateViewModel::retryConnection, profileRestore) {
        NavHost(
            navController = navController,
            startDestination = Route.Splash,
        ) {
            // Splash
            composable<Route.Splash> {
                splash()
            }

            // Auth screens (Lock, Create Lock)
            authNavGraph(navController, pinLockViewModel)

            // Main app (Bottom bar + nested graphs)
            mainNavGraph()

            // Onboarding / Recovery
            onboardingNavGraph(navController, appStateViewModel::refresh)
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

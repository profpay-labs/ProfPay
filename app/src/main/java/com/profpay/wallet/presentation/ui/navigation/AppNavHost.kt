package com.profpay.wallet.presentation.ui.navigation

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import com.profpay.core.network.monitor.NetworkMonitor
import com.profpay.domain.user.model.AppState
import com.profpay.wallet.PrefKeys
import com.profpay.wallet.notification.NotificationOpenViewModel
import com.profpay.wallet.presentation.ui.components.custom.PrismError
import com.profpay.wallet.presentation.ui.connection.ConnectionHost
import com.profpay.wallet.presentation.ui.feature.settings.ProfileRecoveryFileDialog
import com.profpay.wallet.presentation.ui.navigation.graphs.authNavGraph
import com.profpay.wallet.presentation.ui.navigation.graphs.mainNavGraph
import com.profpay.wallet.presentation.ui.navigation.graphs.onboardingNavGraph
import com.profpay.wallet.presentation.ui.screens.lockScreen.CreateLockScreen
import com.profpay.wallet.presentation.ui.screens.lockScreen.LockScreen
import com.profpay.wallet.presentation.ui.shared.sharedPref
import com.profpay.wallet.presentation.viewmodel.AppStateUiState
import com.profpay.wallet.presentation.viewmodel.AppStateViewModel
import com.profpay.wallet.presentation.viewmodel.ProfileRestoreState
import com.profpay.wallet.presentation.viewmodel.pinlock.LockState
import com.profpay.wallet.presentation.viewmodel.pinlock.PinLockViewModel

@Composable
fun AppNavHost(
    navController: NavHostController,
    networkMonitor: NetworkMonitor,
    splash: @Composable () -> Unit,
    pinLockViewModel: PinLockViewModel = hiltViewModel(),
    appStateViewModel: AppStateViewModel = hiltViewModel(),
    notifications: NotificationOpenViewModel = hiltViewModel(),
) {
    val preferences = sharedPref()
    val appState by appStateViewModel.appState.collectAsStateWithLifecycle()
    val lock by pinLockViewModel.lockState.collectAsStateWithLifecycle(minActiveState = Lifecycle.State.CREATED)
    val connection by networkMonitor.state.collectAsStateWithLifecycle()
    val profileRestore by appStateViewModel.profileRestore.collectAsStateWithLifecycle()
    val resolver = LocalContext.current.contentResolver
    var profileFile by remember { mutableStateOf<Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        appStateViewModel.recoveryDocumentReturned()
        profileFile = uri
    }

    val loaded = appState as? AppStateUiState.Loaded
    if (loaded == null) {
        splash()
        return
    }

    SessionGate(
        unlocked = lock == LockState.None,
        challenge = {
            when (lock) {
                LockState.Checking, LockState.Switching -> splash()
                LockState.RequireCreation -> CreateLockScreen(toNavigate = {}, viewModel = pinLockViewModel)
                LockState.RequireUnlock -> LockScreen(toNavigate = {}, viewModel = pinLockViewModel)
                LockState.Unavailable -> {
                    splash()
                    PrismError(
                        title = "Не удалось проверить защиту",
                        message = "Не удалось прочитать настройки PIN-кода.",
                        actionLabel = "Повторить",
                        onAction = pinLockViewModel::checkPinState,
                        onDismiss = pinLockViewModel::checkPinState,
                    )
                }
                LockState.None -> Unit
            }
        },
    ) {
        val file = profileFile
        val canRecover = profileRestore == ProfileRestoreState.DeviceApproval || profileRestore == ProfileRestoreState.InvalidFile
        if (file != null && lock == LockState.None && canRecover) {
            ProfileRecoveryFileDialog(fileToOpen = file, dismiss = { profileFile = null }) { password ->
                profileFile = null
                appStateViewModel.recoverKnownProfile(resolver, file, password)
            }
        }

        ConnectionHost(connection, appStateViewModel::retryConnection, profileRestore, openProfileFile = {
            appStateViewModel.recoveryDocumentLaunched()
            try {
                picker.launch(arrayOf("application/octet-stream", "*/*"))
            } catch (_: ActivityNotFoundException) {
                appStateViewModel.recoveryDocumentUnavailable()
            } catch (_: SecurityException) {
                appStateViewModel.recoveryDocumentUnavailable()
            }
        }) {
            val start = remember(navController) {
                determineStartRoute(loaded.appState, preferences.getBoolean(PrefKeys.ACCEPTED_RULES, false))
            }

            NavHost(navController = navController, startDestination = start) {
                authNavGraph(navController)
                mainNavGraph(notifications)
                onboardingNavGraph(navController, appStateViewModel::refresh)
            }
        }
    }
}

@Composable
internal fun SessionGate(
    unlocked: Boolean,
    challenge: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    // Не сохраняем разрешение в Bundle. После гибели процесса сначала требуется вход.
    var opened by remember { mutableStateOf(false) }
    if (unlocked && !opened) SideEffect { opened = true }

    if (opened || unlocked) {
        // Сохраняем граф, состояние форм и обработчики ActivityResult под защищённым окном.
        val mask = if (unlocked) Modifier else Modifier.drawWithContent { }.clearAndSetSemantics { }
        Box(Modifier.fillMaxSize().then(mask)) {
            content()
        }
    }

    if (!unlocked) {
        Dialog(
            onDismissRequest = {},
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
                securePolicy = SecureFlagPolicy.SecureOn,
            ),
        ) {
            Box(Modifier.fillMaxSize()) { challenge() }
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

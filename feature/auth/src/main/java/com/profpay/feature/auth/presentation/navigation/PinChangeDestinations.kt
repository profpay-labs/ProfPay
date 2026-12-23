package com.profpay.feature.auth.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.profpay.feature.auth.presentation.biometric.biometricLoginEnabled
import com.profpay.feature.auth.presentation.components.PinScreenFrame
import com.profpay.feature.auth.presentation.model.PinLockViewModel
import com.profpay.feature.auth.presentation.setup.CreateLockScreen
import com.profpay.feature.auth.presentation.unlock.LockScreen
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

fun NavGraphBuilder.pinChangeDestinations(navController: NavController, frame: @Composable () -> PinScreenFrame) {
    composable<SettingsPinChange> {
        val viewModel = hiltViewModel<PinLockViewModel>()

        LockScreen(
            viewModel = viewModel,
            biometricEnabled = biometricLoginEnabled(viewModel),
            frame = frame(),
            toNavigate = {
                navController.navigate(SettingsPinCreate) {
                    popUpTo<SettingsPinChange> { inclusive = true }
                }
            },
            goingBack = true,
            goToBack = { navController.navigateUp() },
        )
    }

    composable<SettingsPinCreate> {
        CreateLockScreen(
            frame = frame(),
            toNavigate = { navController.navigateUp() },
            goingBack = true,
            goToBack = { navController.navigateUp() },
        )
    }
}

fun NavController.openPinChange() = navigate(SettingsPinChange)

// Используем прежние идентификаторы для восстановления стека после обновления приложения.
@Serializable
@SerialName("com.profpay.wallet.presentation.ui.navigation.Route.SettingsPinChange")
internal data object SettingsPinChange

@Serializable
@SerialName("com.profpay.wallet.presentation.ui.navigation.Route.SettingsPinCreate")
internal data object SettingsPinCreate

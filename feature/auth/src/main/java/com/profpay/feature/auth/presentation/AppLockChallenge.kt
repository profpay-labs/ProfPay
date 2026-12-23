package com.profpay.feature.auth.presentation

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.profpay.feature.auth.R
import com.profpay.feature.auth.presentation.biometric.biometricLoginEnabled
import com.profpay.feature.auth.presentation.components.PinScreenFrame
import com.profpay.feature.auth.presentation.model.LockState
import com.profpay.feature.auth.presentation.model.PinLockViewModel
import com.profpay.feature.auth.presentation.setup.CreateLockScreen
import com.profpay.feature.auth.presentation.unlock.LockScreen
import com.profpay.wallet.presentation.ui.components.custom.PrismError

@Composable
fun AppLockChallenge(
    state: LockState,
    viewModel: PinLockViewModel,
    frame: PinScreenFrame,
    splash: @Composable () -> Unit,
) {
    when (state) {
        LockState.Checking, LockState.Switching -> splash()
        LockState.RequireCreation -> CreateLockScreen(toNavigate = {}, viewModel = viewModel, frame = frame)
        LockState.RequireUnlock -> LockScreen(
            toNavigate = {},
            viewModel = viewModel,
            frame = frame,
            biometricEnabled = biometricLoginEnabled(viewModel),
        )
        LockState.Unavailable -> {
            splash()
            PrismError(
                title = stringResource(R.string.pin_security_check_failed),
                message = stringResource(R.string.pin_settings_read_failed),
                actionLabel = stringResource(R.string.pin_retry),
                onAction = viewModel::checkPinState,
                onDismiss = viewModel::checkPinState,
            )
        }
        LockState.None -> Unit
    }
}

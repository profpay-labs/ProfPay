package com.profpay.feature.auth.presentation.unlock

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.feature.auth.R
import com.profpay.feature.auth.presentation.biometric.rememberBiometricLogin
import com.profpay.feature.auth.presentation.components.PinScreenFrame
import com.profpay.feature.auth.presentation.components.PinScreenLayout
import com.profpay.feature.auth.presentation.model.PinLockViewModel
import com.profpay.feature.auth.presentation.model.PinUiState
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

@Composable
fun LockScreen(
    toNavigate: () -> Unit,
    viewModel: PinLockViewModel = hiltViewModel(),
    goToBack: () -> Unit = {},
    goingBack: Boolean = false,
    frame: PinScreenFrame = PinScreenFrame(),
    biometricEnabled: Boolean = false,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pinOnly by viewModel.notificationPinOnly.collectAsStateWithLifecycle()

    val cooldown = uiState as? PinUiState.Cooldown
    val canEdit = uiState == PinUiState.Idle
    val inputPinCode = remember { mutableStateListOf<Int>() }
    var isError by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Обработка состояний от ViewModel
    LaunchedEffect(uiState) {
        when (uiState) {
            PinUiState.Success -> {
                toNavigate()
            }
            is PinUiState.Cooldown -> inputPinCode.clear()
            PinUiState.ValidationFailed -> {
                isError = true
                inputPinCode.clear()
                viewModel.resetState()
            }
            is PinUiState.Error -> {
                val errorMessage = (uiState as PinUiState.Error).message
                snackbarHostState.showSnackbar(errorMessage)
                isError = true
                inputPinCode.clear()
                viewModel.resetState()
            }
            else -> { /* Idle, Loading */ }
        }
    }

    // Автоматическая валидация при вводе 4 цифр
    LaunchedEffect(inputPinCode.size) {
        if (inputPinCode.size == 4) {
            delay(250.milliseconds)
            val pinCode = inputPinCode.joinToString(separator = "")
            viewModel.validatePin(pinCode)
        }
    }

    val biometricLogin = if (biometricEnabled && !pinOnly) {
        rememberBiometricLogin(onAuthenticated = viewModel::unlockWithBiometric)
    } else {
        null
    }

    PinScreenLayout(
        prompt = if (goingBack) stringResource(R.string.pin_enter_current) else stringResource(R.string.pin_enter),
        frame = frame,
        enteredDigits = inputPinCode.size,
        hint = cooldown?.let { stringResource(R.string.pin_retry_in_seconds, it.seconds.toString()) },
        canDelete = canEdit && inputPinCode.isNotEmpty(),
        snackbarHostState = snackbarHostState,
        isError = isError,
        onErrorReset = { isError = false },
        onBack = if (goingBack) goToBack else null,
        onDigit = { digit ->
            if (canEdit && inputPinCode.size < 4) {
                isError = false
                inputPinCode.add(digit)
            }
        },
        onDelete = { if (canEdit) inputPinCode.removeLastOrNull() },
        onBiometric = biometricLogin,
    )
}

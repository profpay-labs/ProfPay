package com.profpay.wallet.presentation.ui.screens.lockScreen

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.wallet.presentation.ui.feature.biometricAuth.rememberBiometricLogin
import com.profpay.wallet.presentation.viewmodel.pinlock.PinLockViewModel
import com.profpay.wallet.presentation.viewmodel.pinlock.PinUiState
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun LockScreen(
    toNavigate: () -> Unit,
    viewModel: PinLockViewModel = hiltViewModel(),
    goToBack: () -> Unit = {},
    goingBack: Boolean = false,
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

    val biometricLogin = if (pinOnly) null else rememberBiometricLogin(onAuthenticated = viewModel::unlockWithBiometric)

    PinScreenLayout(
        prompt = if (goingBack) "Текущий\nPIN-код" else "Введите\nPIN-код",
        enteredDigits = inputPinCode.size,
        hint = cooldown?.let { "Повторите через ${it.seconds} с" },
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

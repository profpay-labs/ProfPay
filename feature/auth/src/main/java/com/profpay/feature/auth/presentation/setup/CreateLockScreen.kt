package com.profpay.feature.auth.presentation.setup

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
import com.profpay.feature.auth.presentation.components.PinScreenFrame
import com.profpay.feature.auth.presentation.components.PinScreenLayout
import com.profpay.feature.auth.presentation.model.PinLockViewModel
import com.profpay.feature.auth.presentation.model.PinUiState
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

@Composable
fun CreateLockScreen(
    toNavigate: () -> Unit,
    viewModel: PinLockViewModel = hiltViewModel(),
    goToBack: () -> Unit = {},
    goingBack: Boolean = false,
    frame: PinScreenFrame = PinScreenFrame(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val canEdit = uiState == PinUiState.Idle
    val inputPinCode = remember { mutableStateListOf<Int>() }
    val repeatInputPinCode = remember { mutableStateListOf<Int>() }
    var isError by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    val isRepeatPhase = inputPinCode.size == 4

    // Обработка состояний от ViewModel
    LaunchedEffect(uiState) {
        when (uiState) {
            PinUiState.Success -> {
                toNavigate()
            }
            is PinUiState.Error -> {
                val errorMessage = (uiState as PinUiState.Error).message
                snackbarHostState.showSnackbar(errorMessage)

                // Сбрасываем всё при ошибке сохранения
                inputPinCode.clear()
                repeatInputPinCode.clear()
                viewModel.resetState()
            }
            else -> { /* Idle, Loading, ValidationFailed */ }
        }
    }

    // Проверка совпадения PIN-кодов и сохранение
    LaunchedEffect(inputPinCode.size, repeatInputPinCode.size) {
        if (inputPinCode.size == 4 && repeatInputPinCode.size == 4) {
            delay(250.milliseconds)

            val firstPin = inputPinCode.joinToString(separator = "")
            val repeatPin = repeatInputPinCode.joinToString(separator = "")

            if (firstPin == repeatPin) {
                viewModel.saveNewPin(repeatPin)
            } else {
                isError = true
                repeatInputPinCode.clear()
            }
        }
    }

    val activeInput = if (isRepeatPhase) repeatInputPinCode else inputPinCode

    PinScreenLayout(
        prompt = when {
            isRepeatPhase -> stringResource(R.string.pin_repeat)
            goingBack -> stringResource(R.string.pin_enter_new)
            else -> stringResource(R.string.pin_create)
        },
        frame = frame,
        enteredDigits = activeInput.size,
        hint = if (!isRepeatPhase && !goingBack) stringResource(R.string.pin_four_digits) else null,
        snackbarHostState = snackbarHostState,
        onBack = if (goingBack) goToBack else null,
        isError = isError,
        onErrorReset = { isError = false },
        onDigit = digitInput@{ digit ->
            if (!canEdit) return@digitInput

            isError = false
            if (inputPinCode.size < 4) {
                inputPinCode.add(digit)
            } else if (repeatInputPinCode.size < 4) {
                repeatInputPinCode.add(digit)
            }
        },
        canDelete = canEdit && inputPinCode.isNotEmpty(),
        onDelete = deleteInput@{
            if (!canEdit) return@deleteInput

            isError = false

            // В начале повтора можно вернуться к последней цифре первого ввода.
            if (repeatInputPinCode.isEmpty()) {
                inputPinCode.removeLastOrNull()
            } else {
                repeatInputPinCode.removeLastOrNull()
            }
        },
    )
}

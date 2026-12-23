package com.profpay.feature.settings.presentation.security.emergency

import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.core.ui.documents.rememberDocumentLauncher
import com.profpay.feature.settings.presentation.components.SettingsFrame

@Composable
fun EmergencyRoute(
    frame: @Composable () -> SettingsFrame,
    goToBack: () -> Unit,
    pinEntry: @Composable (
        prompt: String,
        enteredDigits: Int,
        hint: String?,
        onDigit: (Int) -> Unit,
        onDelete: () -> Unit,
        onBack: () -> Unit,
    ) -> Unit,
    seedVerification: @Composable (
        address: String,
        checking: Boolean,
        error: String?,
        onSubmit: (String) -> Unit,
        onBack: () -> Unit,
    ) -> Unit,
) {
    val viewModel = hiltViewModel<EmergencyViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker = rememberDocumentLauncher(ActivityResultContracts.OpenDocument())
    val back = if (state.step == EmergencyStep.Overview) goToBack else viewModel::back

    BackHandler(enabled = state.busy || state.step != EmergencyStep.Overview) { viewModel.back() }

    when (state.step) {
        EmergencyStep.Seed -> key(state.session, state.address) {
            seedVerification(state.address, state.busy, state.message, viewModel::verifyPhrase, back)
        }

        EmergencyStep.Overview, EmergencyStep.Reserve, EmergencyStep.Confirm -> {
            EmergencyContent(
                state = EmergencyUiState(state.step, state.mode, state.busy, state.message),
                onBack = back,
                frame = frame(),
            ) { action ->
                when (action) {
                    EmergencyAction.Setup -> viewModel.requestSetup()
                    EmergencyAction.Disable -> viewModel.requestDisable()
                    EmergencyAction.Disarm -> viewModel.disarm()
                    EmergencyAction.Verify -> viewModel.startVerification()
                    EmergencyAction.PickFile -> viewModel.pickFile { request ->
                        picker.launch(arrayOf("*/*"), onAbandoned = { viewModel.pickerFailed(request) }) { uri ->
                            viewModel.fileReturned(request, uri)
                        }
                    }
                    EmergencyAction.ConfirmRemoval -> viewModel.confirmRemoval()
                    EmergencyAction.Retry -> viewModel.reload()
                }
            }
        }

        else -> key(state.session) {
            EmergencyPin(state, viewModel::enter, back, pinEntry)
        }
    }
}

@Composable
private fun EmergencyPin(
    state: EmergencyState,
    submit: (String) -> Unit,
    back: () -> Unit,
    content: @Composable (String, Int, String?, (Int) -> Unit, () -> Unit, () -> Unit) -> Unit,
) {
    var digits by remember(state.step) { mutableStateOf("") }
    val prompt = when (state.step) {
        EmergencyStep.Choose -> "Придумайте второй PIN-код"
        EmergencyStep.Repeat -> "Повторите второй PIN-код"
        EmergencyStep.Reactivate -> "Введите прежний второй PIN-код"
        EmergencyStep.Arm -> "Основной PIN для включения удаления"
        EmergencyStep.Disable -> "Основной PIN для отключения входа"
        EmergencyStep.Disarm -> "Основной PIN для отмены удаления"
        else -> "Введите основной PIN-код"
    }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { digits = "" }

    content(
        prompt,
        digits.length,
        state.message,
        { digit ->
            if (!state.busy) {
                digits += digit

                if (digits.length == 4) {
                    submit(digits)
                    digits = ""
                }
            }
        },
        { digits = digits.dropLast(1) },
        back,
    )
}

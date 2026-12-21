package com.profpay.wallet.presentation.ui.screens.settings

import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.wallet.presentation.ui.components.custom.WalletMessageHost
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import com.profpay.wallet.presentation.ui.feature.createOrRecoveryWallet.RecoveryPhrase
import com.profpay.wallet.presentation.ui.feature.settings.emergency.EmergencyAction
import com.profpay.wallet.presentation.ui.feature.settings.emergency.EmergencyContent
import com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet.RecoveryContent
import com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet.SecureSeedWindow
import com.profpay.wallet.presentation.ui.screens.lockScreen.PinScreenLayout
import com.profpay.wallet.presentation.viewmodel.settings.EmergencyState
import com.profpay.wallet.presentation.viewmodel.settings.EmergencyStep
import com.profpay.wallet.presentation.viewmodel.settings.EmergencyViewModel
import com.profpay.wallet.presentation.ui.shared.rememberDocumentLauncher
import kotlinx.coroutines.launch

@Composable
internal fun EmergencyScreen(goToBack: () -> Unit, viewModel: EmergencyViewModel = hiltViewModel()) {
    SecureSeedWindow()

    val state by viewModel.state.collectAsStateWithLifecycle()
    val picker = rememberDocumentLauncher(ActivityResultContracts.OpenDocument())
    val back = if (state.step == EmergencyStep.Overview) goToBack else viewModel::back

    BackHandler(enabled = state.busy || state.step != EmergencyStep.Overview) { viewModel.back() }

    when (state.step) {
        EmergencyStep.Seed -> key(state.session, state.address) {
            VerifySeed(state, viewModel::verifyPhrase, back)
        }

        EmergencyStep.Overview, EmergencyStep.Reserve, EmergencyStep.Confirm -> {
            EmergencyContent(state, onBack = back) { action ->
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
            EmergencyPin(state, viewModel::enter, back)
        }
    }
}

@Composable
private fun EmergencyPin(state: EmergencyState, submit: (String) -> Unit, back: () -> Unit) {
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

    PinScreenLayout(
        prompt = prompt,
        enteredDigits = digits.length,
        snackbarHostState = remember { SnackbarHostState() },
        onDigit = { digit ->
            if (!state.busy) {
                digits += digit
                if (digits.length == 4) {
                    submit(digits)
                    digits = ""
                }
            }
        },
        onDelete = { digits = digits.dropLast(1) },
        onBack = back,
        hint = state.message,
    )
}

@Composable
private fun VerifySeed(state: EmergencyState, submit: (String) -> Unit, back: () -> Unit) {
    val phrase = remember { RecoveryPhrase() }
    val messages = rememberWalletMessages()
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { phrase.masked = true }
    DisposableEffect(phrase) { onDispose { phrase.clear() } }

    LaunchedEffect(state.message) {
        state.message?.let { messages.signal("Проверьте фразу", it, transient = true) }
    }

    Box(Modifier.fillMaxSize()) {
        RecoveryContent(
            phrase = phrase,
            checking = state.busy,
            onPaste = {
                scope.launch {
                    val text = try {
                        clipboard
                            .getClipEntry()
                            ?.clipData
                            ?.getItemAt(0)
                            ?.text
                            ?.toString()
                    } catch (_: SecurityException) {
                        null
                    }

                    if (text.isNullOrBlank() || !phrase.paste(text)) {
                        messages.signal("Не удалось вставить", "Проверьте содержимое буфера обмена", transient = true)
                    }
                }
            },
            onBack = back,
            onSubmit = submit,
            verificationAddress = "Проверка ${state.address.take(7)}…${state.address.takeLast(6)}",
        )

        WalletMessageHost(messages, Modifier.align(Alignment.TopCenter).statusBarsPadding())
    }
}

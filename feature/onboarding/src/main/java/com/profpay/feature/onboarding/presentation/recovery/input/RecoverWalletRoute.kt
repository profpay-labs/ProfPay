package com.profpay.feature.onboarding.presentation.recovery.input

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.core.ui.R
import com.profpay.domain.wallet.model.RecoveryResult
import com.profpay.feature.onboarding.presentation.components.LocalOnboardingConnection
import com.profpay.feature.onboarding.presentation.components.SecureSeedWindow
import com.profpay.wallet.presentation.ui.components.custom.SignalAction
import com.profpay.wallet.presentation.ui.components.custom.WalletMessageHost
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import kotlinx.coroutines.launch

@Composable
fun RecoverWalletRoute(
    goToRecoveringWalletAdding: () -> Unit,
    viewModel: RecoverWalletViewModel = hiltViewModel(),
    goToBack: () -> Unit,
) {
    SecureSeedWindow()

    val phrase = remember { RecoveryPhrase() }
    val result by viewModel.submission.collectAsStateWithLifecycle()
    val checking by viewModel.checking.collectAsStateWithLifecycle()
    val clipboard = LocalClipboard.current
    val messages = rememberWalletMessages()
    val scope = rememberCoroutineScope()

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { phrase.masked = true }

    val connection = LocalOnboardingConnection.current
    LaunchedEffect(result) {
        when (result) {
            is RecoveryResult.Success -> {
                viewModel.consumeSubmission()
                phrase.clear()
                goToRecoveringWalletAdding()
                return@LaunchedEffect
            }
            RecoveryResult.RepeatingMnemonic -> messages.signal(
                "Кошелёк уже добавлен", "Он доступен в списке кошельков.",
            )
            RecoveryResult.InvalidMnemonic -> messages.signal(
                "Проверьте сид-фразу",
                "Проверьте написание и порядок слов сид-фразы.",
                icon = R.drawable.pp_ui_edit,
                action = SignalAction("К вводу фразы", { phrase.keyboardOpen = true }),
            )
            is RecoveryResult.Error, RecoveryResult.AddressNotFound -> {
                if (connection.issue != null) {
                    connection.showIssue(
                        "Для импорта нового кошелька нужна связь. Введённые слова останутся на этом экране.",
                    )
                } else {
                    messages.critical("Не удалось проверить кошелёк", "Проверьте данные и повторите попытку.")
                }
            }
            else -> return@LaunchedEffect
        }

        viewModel.consumeSubmission()
    }

    Box(Modifier.fillMaxSize()) {
        RecoverWalletScreen(
            phrase = phrase,
            checking = checking,
            onPaste = {
                scope.launch {
                    val text = try {
                        clipboard.getClipEntry()?.clipData?.getItemAt(0)?.text?.toString()
                    } catch (_: SecurityException) {
                        null
                    }

                    if (viewModel.checking.value) return@launch
                    val error = when {
                        text.isNullOrBlank() -> "В буфере обмена нет доступного текста"
                        !phrase.paste(text) -> "Вставьте одно слово или фразу из 12, 15, 18, 21 или 24 английских слов"
                        else -> return@launch
                    }
                    messages.signal("Не удалось вставить", error, transient = true)
                }
            },
            onBack = goToBack,
            onSubmit = viewModel::recoverWallet,
        )

        WalletMessageHost(
            messages,
            Modifier.align(if (phrase.keyboardOpen) Alignment.TopCenter else Alignment.BottomCenter)
                .statusBarsPadding().padding(top = 8.dp, bottom = if (phrase.keyboardOpen) 0.dp else 88.dp),
        )
    }
}

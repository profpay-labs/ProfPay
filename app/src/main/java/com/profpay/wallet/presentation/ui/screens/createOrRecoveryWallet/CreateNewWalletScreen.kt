package com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet

import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.PrismError
import com.profpay.wallet.presentation.ui.components.custom.WalletMessageHost
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import com.profpay.wallet.presentation.ui.components.custom.walletNavigationPadding
import com.profpay.wallet.presentation.ui.theme.walletBackdrop
import com.profpay.wallet.presentation.ui.widgets.CreateNewWalletWidget
import com.profpay.wallet.presentation.viewmodel.createorrecovery.CreateNewWalletState
import com.profpay.wallet.presentation.viewmodel.createorrecovery.CreateNewWalletViewModel
import kotlinx.coroutines.launch
import com.profpay.wallet.presentation.ui.shared.utils.sensitiveTextClip

@Composable
fun CreateNewWalletScreen(
    viewModel: CreateNewWalletViewModel = hiltViewModel(),
    goToSeedPhraseConfirmation: () -> Unit,
    goToBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.start() }

    SecureSeedWindow()

    when (val current = state) {
        is CreateNewWalletState.Success -> {
            val clipboard = LocalClipboard.current
            val messages = rememberWalletMessages()
            val scope = rememberCoroutineScope()

            Box(Modifier.fillMaxSize()) {
                CreateNewWalletWidget(
                    words = current.walletData.mnemonicWords,
                    goToBack = goToBack,
                    goToSeedPhraseConfirmation = goToSeedPhraseConfirmation,
                    onCopy = {
                        scope.launch {
                            val clip = sensitiveTextClip(current.walletData.mnemonicPhrase)

                            messages.copy(clipboard, clip, "Скопировано")
                        }
                    },
                )
                WalletMessageHost(messages, Modifier.align(Alignment.BottomCenter))
            }
        }

        CreateNewWalletState.Loading -> Box(
            Modifier.fillMaxSize().walletBackdrop(184.dp).walletNavigationPadding(),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }

        CreateNewWalletState.Expired -> {
            Box(Modifier.fillMaxSize().walletBackdrop(184.dp))
            PrismError(
                title = "Создание прервано",
                message = "Приложение было перезапущено. Если вы сохранили слова, " +
                    "выберите «Восстановить кошелёк» и введите их.",
                actionLabel = "К выбору кошелька",
                onAction = goToBack,
                onDismiss = goToBack,
            )
        }

        CreateNewWalletState.Failed -> {
            Box(Modifier.fillMaxSize().walletBackdrop(184.dp))
            PrismError(
                title = "Не удалось создать кошелёк",
                message = "Вернитесь назад и попробуйте ещё раз.",
                actionLabel = "Назад",
                onAction = goToBack,
                onDismiss = goToBack,
            )
        }
    }
}

@Composable
internal fun SecureSeedWindow() {
    val window = LocalActivity.current?.window ?: return

    DisposableEffect(window) {
        // При переходе между шагами оба экрана некоторое время находятся в композиции.
        val decor = window.decorView
        val owners = decor.getTag(R.id.seed_window_owners) as? Int ?: 0
        val manageFlag = owners > 0 || window.attributes.flags and FLAG_SECURE == 0
        if (manageFlag) {
            if (owners == 0) window.addFlags(FLAG_SECURE)
            decor.setTag(R.id.seed_window_owners, owners + 1)
        }

        onDispose {
            if (manageFlag) {
                val remaining = (decor.getTag(R.id.seed_window_owners) as Int) - 1
                decor.setTag(R.id.seed_window_owners, remaining.takeIf { it > 0 })
                if (remaining == 0) window.clearFlags(FLAG_SECURE)
            }
        }
    }
}

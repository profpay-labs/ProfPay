package com.profpay.feature.onboarding.presentation.seed

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.core.ui.clipboard.sensitiveTextClip
import com.profpay.feature.onboarding.presentation.components.SecureSeedWindow
import com.profpay.wallet.presentation.ui.components.custom.WalletMessageHost
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import kotlinx.coroutines.launch

@Composable
fun CreateNewWalletRoute(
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
                CreateWalletSeedScreen(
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

        CreateNewWalletState.Loading -> SeedDraftPlaceholder(SeedDraftStatus.Loading, goToBack)
        CreateNewWalletState.Expired -> SeedDraftPlaceholder(SeedDraftStatus.Expired, goToBack)
        CreateNewWalletState.Failed -> SeedDraftPlaceholder(SeedDraftStatus.Failed, goToBack)
    }
}

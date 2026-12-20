package com.profpay.wallet.presentation.ui.screens.createOrRecoveryWallet

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.wallet.presentation.ui.theme.walletBackdrop
import com.profpay.wallet.presentation.ui.widgets.SeedPhraseConfirmationWidget
import com.profpay.wallet.presentation.viewmodel.createorrecovery.CreateNewWalletState
import com.profpay.wallet.presentation.viewmodel.createorrecovery.CreateNewWalletViewModel

@Composable
fun SeedPhraseConfirmationScreen(
    goToWalletAdded: () -> Unit,
    viewModel: CreateNewWalletViewModel,
    goToBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    SecureSeedWindow()

    when (val current = state) {
        CreateNewWalletState.Loading,
        CreateNewWalletState.Expired,
        CreateNewWalletState.Failed -> {
            LaunchedEffect(Unit) { goToBack() }
            Box(
                Modifier.fillMaxSize().walletBackdrop(520.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }

        is CreateNewWalletState.Success -> SeedPhraseConfirmationWidget(
            words = current.walletData.mnemonicWords,
            goToBack = goToBack,
            goToWalletAdded = goToWalletAdded,
        )
    }
}

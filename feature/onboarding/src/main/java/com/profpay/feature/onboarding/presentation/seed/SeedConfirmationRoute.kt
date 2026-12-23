package com.profpay.feature.onboarding.presentation.seed

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.feature.onboarding.presentation.components.SecureSeedWindow

@Composable
fun SeedConfirmationRoute(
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
            SeedConfirmationPending()
        }

        is CreateNewWalletState.Success -> {
            SeedConfirmationScreen(
                words = current.walletData.mnemonicWords,
                goToBack = goToBack,
                goToWalletAdded = goToWalletAdded,
            )
        }
    }
}

package com.profpay.feature.onboarding.presentation.choice

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun WalletChoiceRoute(
    goToCreateNewWallet: () -> Unit,
    goToRecoverWallet: () -> Unit,
    goToBack: () -> Unit,
    viewModel: CreateOrRecoverViewModel = hiltViewModel(),
) {
    val isFirstStart by viewModel.isFirstStart.collectAsStateWithLifecycle()

    WalletChoiceScreen(
        onCreate = goToCreateNewWallet,
        onRecover = goToRecoverWallet,
        onBack = if (isFirstStart) null else goToBack,
    )
}

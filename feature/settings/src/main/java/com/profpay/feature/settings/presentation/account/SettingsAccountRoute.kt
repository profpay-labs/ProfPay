package com.profpay.feature.settings.presentation.account

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.feature.settings.presentation.components.SettingsFrame
import com.profpay.wallet.presentation.ui.components.custom.WithWalletMessages

@Composable
fun SettingsAccountRoute(
    frame: SettingsFrame,
    goToBack: () -> Unit,
    viewModel: SettingsAccountViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()

    LifecycleResumeEffect(frame.hasConnectionIssue) {
        if (!frame.hasConnectionIssue) viewModel.refreshTelegram()
        onPauseOrDispose { }
    }

    WithWalletMessages { messages ->
        AccountScreen(
            state = state,
            onBack = goToBack,
            frame = frame,
            onLink = { context.openSettingsBot(it, messages) },
            messages = messages,
        )
    }
}

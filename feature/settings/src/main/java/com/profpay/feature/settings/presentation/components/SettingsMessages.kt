package com.profpay.feature.settings.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.profpay.feature.settings.presentation.main.SettingsEvent
import com.profpay.feature.settings.presentation.main.SettingsViewModel
import com.profpay.wallet.presentation.ui.components.custom.WalletMessages
import com.profpay.wallet.presentation.ui.components.custom.WithWalletMessages

@Composable
internal fun WithSettingsMessages(
    viewModel: SettingsViewModel,
    content: @Composable (WalletMessages) -> Unit,
) {
    WithWalletMessages { messages ->
        val owner = LocalLifecycleOwner.current

        LaunchedEffect(owner, viewModel) {
            owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                viewModel.events.collect { event ->
                    when (event) {
                        is SettingsEvent.ShowError -> messages.signal("Настройки", event.message, transient = true)
                    }
                }
            }
        }

        content(messages)
    }
}

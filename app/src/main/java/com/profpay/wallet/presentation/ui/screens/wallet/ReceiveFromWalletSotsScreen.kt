package com.profpay.wallet.presentation.ui.screens.wallet

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import com.profpay.wallet.presentation.ui.feature.wallet.receiveFromWalletSots.ReceiveContent
import com.profpay.wallet.presentation.viewmodel.wallet.ReceiveViewModel
import kotlinx.coroutines.launch

@Composable
internal fun ReceiveFromWalletSotsScreen(
    goToBack: () -> Unit,
    viewModel: ReceiveViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = rememberWalletMessages()

    ReceiveContent(
        state = state,
        messages = messages,
        onBack = goToBack,
        onCopy = { address ->
            scope.launch {
                val clip = ClipData.newPlainText("Wallet address", address)
                messages.copy(clipboard, clip, "Адрес скопирован")
            }
        },
        onShare = { address, tokenName ->
            try {
                context.startActivity(Intent.createChooser(receiveShareIntent(address, tokenName), "Поделиться адресом"))
            } catch (_: ActivityNotFoundException) {
                messages.signal("Не удалось поделиться", "Скопируйте адрес вручную.")
            }
        },
    )
}

internal fun receiveShareIntent(address: String, tokenName: String): Intent =
    Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Пополнение кошелька")
        putExtra(
            Intent.EXTRA_TEXT,
            "Мой публичный адрес для получения $tokenName:\n$address\n\n" +
                "Данное сообщение отправлено с помощью приложения ProfPay Wallet",
        )
    }

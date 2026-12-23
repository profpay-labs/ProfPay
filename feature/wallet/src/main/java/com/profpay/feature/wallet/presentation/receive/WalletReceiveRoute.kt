package com.profpay.feature.wallet.presentation.receive

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.core.ui.components.connection.ConnectionCapsule
import com.profpay.core.ui.components.layout.CustomScaffoldWallet
import com.profpay.wallet.presentation.ui.components.custom.SuccessCapsuleSpace
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import com.profpay.feature.wallet.presentation.components.share.receiveShareIntent
import kotlinx.coroutines.launch

@Composable
fun WalletReceiveRoute(
    addressId: Long,
    tokenName: String,
    onBack: () -> Unit,
    viewModel: ReceiveViewModel = hiltViewModel<ReceiveViewModel, ReceiveViewModel.Factory>(
        creationCallback = { it.create(addressId, tokenName) },
    ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val messages = rememberWalletMessages()

    CustomScaffoldWallet(messages = messages, headerHeight = 560.dp) { bottomPadding ->
        ReceiveScreen(
            state = state,
            bottomPadding = bottomPadding.dp,
            onBack = onBack,
            onCopy = { address ->
                scope.launch {
                    val clip = ClipData.newPlainText("Wallet address", address)
                    messages.copy(clipboard, clip, "Адрес скопирован")
                }
            },
            onShare = { address, asset ->
                val chooser = Intent.createChooser(receiveShareIntent(address, asset), "Поделиться адресом")

                try {
                    context.startActivity(chooser)
                } catch (_: ActivityNotFoundException) {
                    messages.signal("Не удалось поделиться", "Скопируйте адрес вручную.")
                }
            },
            connectionIndicator = { ConnectionCapsule(compact = true) },
            afterHeader = { SuccessCapsuleSpace() },
        )
    }
}

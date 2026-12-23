package com.profpay.feature.wallet.presentation.address

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.core.ui.components.connection.ConnectionCapsule
import com.profpay.core.ui.components.layout.CustomScaffoldWallet
import com.profpay.core.ui.components.layout.WalletItemStatus
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import com.profpay.feature.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.SignalAction
import com.profpay.wallet.presentation.ui.components.custom.SuccessCapsuleSpace
import com.profpay.wallet.presentation.ui.components.custom.WalletMessages
import com.profpay.wallet.presentation.ui.components.custom.rememberWalletMessages
import com.profpay.feature.wallet.presentation.components.sot.sotTitle

@Composable
fun WalletAddressRoute(
    address: String,
    tokenName: String,
    online: Boolean,
    onConnectionDetails: () -> Unit,
    onBack: () -> Unit,
    onSend: (Long, String) -> Unit,
    onReceive: (Long, String) -> Unit,
    onDetails: (Long) -> Unit,
    onSystemTrx: () -> Unit,
    receiptSheet: @Composable (AddressWithTokensLocal, TransactionSummary, String, WalletMessages, () -> Unit) -> Unit,
    viewModel: WalletAddressViewModel = hiltViewModel<WalletAddressViewModel, WalletAddressViewModel.Factory>(
        creationCallback = { it.create(address, tokenName) },
    ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val selectedAddress = state

    if (selectedAddress !is WalletAddressState.Ready) {
        WalletItemStatus(
            title = stringResource(R.string.wallet_address_title),
            unavailableMessage = stringResource(R.string.wallet_address_unavailable),
            loading = selectedAddress == WalletAddressState.Loading,
            onBack = onBack,
        )
        return
    }

    val entry = selectedAddress.entry
    val walletId = entry.address.walletId
    var token by rememberSaveable {
        mutableStateOf(TokenType.fromName(viewModel.initialTokenName) ?: TokenType.USDT)
    }
    val cells by remember(viewModel, walletId, token.blockchainName) {
        viewModel.observeCells(walletId, token.blockchainName)
    }.collectAsStateWithLifecycle(initialValue = emptyMap())
    val activated by viewModel.isActivated.collectAsStateWithLifecycle()
    val messages = rememberWalletMessages()

    val resources = LocalContext.current.resources
    LifecycleResumeEffect(entry.address.id, online) {
        val check = if (online) viewModel.checkActivation() else null
        onPauseOrDispose { check?.cancel() }
    }

    fun requireActivation(action: () -> Unit) {
        if (!online) return onConnectionDetails()

        when (activated) {
            true -> action()
            null -> messages.signal(
                title = resources.getString(R.string.wallet_address_activation_title),
                message = resources.getString(R.string.wallet_address_activation_pending),
            )
            false -> messages.signal(
                title = resources.getString(R.string.wallet_address_transfer_unavailable),
                message = resources.getString(R.string.wallet_address_activation_required),
                action = SignalAction(
                    label = resources.getString(R.string.wallet_address_go_to_system_trx),
                    onClick = onSystemTrx,
                ),
            )
        }
    }

    // При смене актива не показываем предыдущую историю и не переносим сумму из формы перевода.
    key(entry.address.id, token) {
        val history by remember(viewModel, walletId, token) {
            viewModel.observeHistory(walletId, token.tokenName)
        }.collectAsStateWithLifecycle(initialValue = null)
        var selected by remember { mutableStateOf<TransactionSummary?>(null) }

        val transfer = selected
        if (transfer != null) {
            receiptSheet(entry, transfer, entry.address.sotTitle(), messages) { selected = null }
        }

        CustomScaffoldWallet(messages = messages, headerHeight = 340.dp) { bottomPadding ->
            AddressScreen(
                entry = entry,
                cells = cells,
                token = token,
                history = history,
                onBack = onBack,
                onTokenChange = { token = it },
                onSend = { cell ->
                    requireActivation { onSend(cell.id, token.tokenName) }
                },
                onReceive = { onReceive(entry.address.id, token.tokenName) },
                onDetails = { onDetails(it.transactionId) },
                onAccept = { transaction ->
                    requireActivation { selected = transaction }
                },
                bottomPadding = bottomPadding.dp,
                connectionIndicator = { ConnectionCapsule(Modifier.padding(end = 5.dp), compact = true) },
                afterHeader = { SuccessCapsuleSpace() },
            )
        }
    }
}

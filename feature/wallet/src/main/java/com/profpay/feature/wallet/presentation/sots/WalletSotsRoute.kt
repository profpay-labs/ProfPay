package com.profpay.feature.wallet.presentation.sots

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.core.ui.components.connection.ConnectionCapsule
import com.profpay.domain.wallet.model.TokenType
import com.profpay.feature.wallet.R
import com.profpay.wallet.presentation.ui.components.custom.PrismError
import com.profpay.wallet.presentation.ui.components.custom.getBottomPadding

@Composable
fun WalletSotsRoute(
    initialTokenName: String,
    onBack: () -> Unit,
    onAddress: (String, String) -> Unit,
    onReceive: (Long, String) -> Unit,
    onArchive: (String) -> Unit,
    whenOnline: (() -> Unit) -> Unit,
    viewModel: WalletSotViewModel = hiltViewModel(),
) {
    var token by rememberSaveable(initialTokenName) {
        mutableStateOf(TokenType.fromName(initialTokenName) ?: TokenType.USDT)
    }

    val addresses by remember(viewModel, token.blockchainName) {
        viewModel.observeCells(token.blockchainName)
    }.collectAsStateWithLifecycle(initialValue = null)
    val replacementError by viewModel.replacementError.collectAsStateWithLifecycle()

    replacementError?.let { message ->
        PrismError(
            title = stringResource(R.string.wallet_sots_replace_failed),
            message = message,
            actionLabel = stringResource(R.string.wallet_action_understood),
            onAction = viewModel::clearError,
            onDismiss = viewModel::clearError,
        )
    }

    SotsScreen(
        addresses = addresses,
        token = token,
        onTokenChange = { token = it },
        onBack = onBack,
        onAddress = { address -> onAddress(address.address, token.tokenName) },
        onReceive = { address -> onReceive(address.id, token.tokenName) },
        onReplace = { cell -> whenOnline { viewModel.replaceCell(cell) } },
        onArchive = { onArchive(token.tokenName) },
        bottomPadding = getBottomPadding().dp,
        connectionIndicator = { ConnectionCapsule(Modifier.padding(end = 5.dp), compact = true) },
    )
}

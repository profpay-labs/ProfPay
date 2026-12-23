package com.profpay.feature.wallet.presentation.archive

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.core.ui.components.layout.CustomScaffoldWallet
import com.profpay.core.ui.components.navigation.CustomTopAppBar
import com.profpay.domain.wallet.model.TokenType
import com.profpay.feature.wallet.R

@Composable
fun ArchivedCellsRoute(
    tokenName: String,
    onBack: () -> Unit,
    onOpenAddress: (String, String) -> Unit,
    viewModel: ArchivedCellsViewModel = hiltViewModel(),
) {
    val token = TokenType.fromName(tokenName) ?: TokenType.USDT
    val addresses by remember(viewModel, token.blockchainName) {
        viewModel.observeCells(token.blockchainName)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    CustomScaffoldWallet { bottomPadding ->
        CustomTopAppBar(
            title = stringResource(R.string.wallet_archive_title),
            goToBack = onBack,
        )
        ArchivedCellsScreen(
            token = token,
            addresses = addresses,
            bottomPadding = bottomPadding.dp,
            onOpenAddress = { address ->
                onOpenAddress(address, token.tokenName)
            },
        )
    }
}

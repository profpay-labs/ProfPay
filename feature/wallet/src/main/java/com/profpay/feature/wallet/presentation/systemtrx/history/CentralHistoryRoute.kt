package com.profpay.feature.wallet.presentation.systemtrx.history

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.core.ui.components.layout.CustomScaffoldWallet
import com.profpay.core.ui.components.navigation.CustomTopAppBar
import com.profpay.feature.wallet.R

@Composable
fun CentralHistoryRoute(
    initialTransactionId: Long?,
    onBack: () -> Unit,
    viewModel: CentralAddressTxHistoryViewModel = hiltViewModel(),
) {
    val history by viewModel.history.collectAsStateWithLifecycle()

    CustomScaffoldWallet(headerHeight = 250.dp) { bottomPadding ->
        CentralHistoryScreen(
            history = history,
            bottomPadding = bottomPadding.dp,
            initialTransactionId = initialTransactionId,
            header = { showNetwork ->
                CustomTopAppBar(
                    title = stringResource(R.string.central_history_title),
                    goToBack = onBack,
                    showNetwork = showNetwork,
                )
            },
        )
    }
}

package com.profpay.feature.home.presentation

import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.paging.PagingData
import com.profpay.core.network.monitor.ConnectionIssue
import com.profpay.core.ui.components.connection.ConnectionStatus
import com.profpay.core.ui.components.connection.OfflinePrism
import com.profpay.core.ui.components.connection.StatusChip
import com.profpay.core.ui.components.navigation.CustomTopAppBar
import com.profpay.domain.transfer.model.TransferOutcome
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.feature.home.R
import com.profpay.wallet.presentation.ui.components.custom.getBottomPadding
import kotlinx.coroutines.flow.Flow
import com.profpay.core.ui.R as UiR

class HomeConnection(
    val issue: ConnectionIssue?,
    val status: (ConnectionIssue) -> ConnectionStatus,
    val details: () -> Unit,
    val retry: () -> Unit,
)

@Composable
fun HomeRoute(
    connection: HomeConnection,
    describePartial: (TransferOutcome) -> String,
    pagerState: PagerState,
    onSend: (Long, String) -> Unit,
    onWallets: () -> Unit,
    onSystemTrx: () -> Unit,
    onTokenClick: (String) -> Unit,
    onTransactionClick: (Long) -> Unit,
    viewModel: WalletInfoViewModel = hiltViewModel(),
) {
    val state = viewModel.collectHomeState()

    WalletPartialAlert(state.syncStatus, describePartial, viewModel::dismissPartial)

    HomeContent(
        connection = connection,
        pagerState = pagerState,
        state = state,
        historyPages = viewModel.historyPages,
        onRefresh = viewModel::refreshBalances,
        onSend = onSend,
        onWallets = onWallets,
        onSystemTrx = onSystemTrx,
        onTokenClick = onTokenClick,
        onTransactionClick = onTransactionClick,
    )
}

@Composable
fun HomeContent(
    connection: HomeConnection,
    pagerState: PagerState,
    state: HomeUiState,
    historyPages: Flow<PagingData<TransactionSummary>>,
    onRefresh: () -> Boolean,
    onSend: (Long, String) -> Unit,
    onWallets: () -> Unit,
    onSystemTrx: () -> Unit,
    onTokenClick: (String) -> Unit,
    onTransactionClick: (Long) -> Unit,
) {
    HomeScreen(
        pagerState = pagerState,
        state = state,
        historyPages = historyPages,
        issue = connection.issue,
        bottomPadding = getBottomPadding().dp,
        onRefresh = {
            if (connection.issue == null) {
                onRefresh()
            } else {
                connection.retry()
                false
            }
        },
        onConnectionDetails = connection.details,
        onSendAsset = { address, token ->
            if (connection.issue == null) onSend(address, token) else connection.details()
        },
        onSystemTrx = onSystemTrx,
        onTokenClick = onTokenClick,
        onTransactionClick = onTransactionClick,
        walletHeader = { name -> CustomTopAppBar(title = name, onWalletClick = onWallets, showNetwork = true) },
        historyHeader = { onBack ->
            CustomTopAppBar(
                title = stringResource(R.string.home_history_title),
                goToBack = onBack,
                showNetwork = true,
            )
        },
        offlineArtwork = { issue, modifier ->
            val icon = if (issue == ConnectionIssue.Profile) UiR.drawable.pp_ui_person else connection.status(issue).icon
            OfflinePrism(icon, modifier)
        },
        offlineStatus = { issue -> StatusChip(connection.status(issue), prism = true, onClick = connection.details) },
    )
}

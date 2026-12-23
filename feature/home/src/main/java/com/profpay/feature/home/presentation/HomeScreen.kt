package com.profpay.feature.home.presentation

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import com.profpay.core.network.monitor.ConnectionIssue
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.feature.home.presentation.components.HomeBalance
import com.profpay.feature.home.presentation.components.HomePager
import com.profpay.feature.home.presentation.components.SendAssetSheet
import com.profpay.feature.home.presentation.components.WalletHistory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    pagerState: PagerState,
    state: HomeUiState,
    historyPages: Flow<PagingData<TransactionSummary>>,
    issue: ConnectionIssue?,
    bottomPadding: Dp,
    onRefresh: () -> Boolean,
    onConnectionDetails: () -> Unit,
    onSendAsset: (addressId: Long, tokenName: String) -> Unit,
    onSystemTrx: () -> Unit,
    onTokenClick: (String) -> Unit,
    onTransactionClick: (Long) -> Unit,
    walletHeader: @Composable (walletName: String) -> Unit,
    historyHeader: @Composable (onBack: () -> Unit) -> Unit,
    offlineArtwork: @Composable (ConnectionIssue, Modifier) -> Unit,
    offlineStatus: @Composable (ConnectionIssue) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var hidden by rememberSaveable { mutableStateOf(false) }
    var showSendAssets by remember { mutableStateOf(false) }

    val portfolio = state.portfolio

    fun showWallet() {
        scope.launch { pagerState.animateScrollToPage(0) }
    }

    BackHandler(enabled = pagerState.currentPage == 1) { showWallet() }

    if (showSendAssets) {
        SendAssetSheet(
            tokens = portfolio.tokens,
            rate = portfolio.rate,
            hidden = hidden,
            onDismiss = { showSendAssets = false },
            onSelect = onSendAsset,
        )
    }

    HomePager(
        modifier = if (showSendAssets) modifier.blur(1.7.dp) else modifier,
        pagerState = pagerState,
        bottomPadding = bottomPadding,
        offline = issue != null,
        tokens = portfolio.tokens,
        changes = portfolio.changes,
        rate = portfolio.rate,
        recentTransactions = state.recentTransactions.filter { it.walletId == state.walletId },
        hidden = hidden,
        refreshing = state.syncStatus.refreshing && issue == null,
        onRefresh = onRefresh,
        onShowHistory = { scope.launch { pagerState.animateScrollToPage(1) } },
        onTokenClick = onTokenClick,
        onTransactionClick = onTransactionClick,
        walletHeader = { walletHeader(portfolio.walletName) },
        historyHeader = { historyHeader(::showWallet) },
        history = {
            key(state.walletId) {
                val transactions = historyPages.collectAsLazyPagingItems()
                WalletHistory(
                    transactions = transactions,
                    walletId = state.walletId,
                    rate = portfolio.rate,
                    hidden = hidden,
                    bottomPadding = bottomPadding,
                    onClick = onTransactionClick,
                )
            }
        },
    ) {
        HomeBalance(
            syncStatus = state.syncStatus,
            totalBalance = portfolio.totalBalance,
            hasValuation = portfolio.hasValuation,
            pricePercentage24h = portfolio.change24h,
            onSend = { if (issue == null) showSendAssets = true else onConnectionDetails() },
            onSystemTrx = onSystemTrx,
            hidden = hidden,
            onToggleBalance = { hidden = !hidden },
            issue = issue,
            offlineArtwork = offlineArtwork,
            offlineStatus = offlineStatus,
        )
    }
}

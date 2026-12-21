package com.profpay.wallet.presentation.ui.screens.wallet

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.feature.wallet.walletInfo.HorizontalPagerWalletInfoFeature
import com.profpay.wallet.presentation.ui.feature.wallet.walletInfo.SendAssetSheet
import com.profpay.wallet.presentation.ui.feature.wallet.walletInfo.WalletHistory
import com.profpay.wallet.presentation.ui.feature.wallet.walletInfo.WalletInfoCardInfoFeature
import com.profpay.wallet.presentation.ui.feature.wallet.walletInfo.WalletPartialAlert
import com.profpay.wallet.presentation.viewmodel.wallet.WalletInfoViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun WalletInfoScreen(
    pagerState: PagerState,
    viewModel: WalletInfoViewModel = hiltViewModel(),
    goToSendWalletInfo: (addressId: Long, tokenName: String) -> Unit,
    goToWalletSystem: () -> Unit,
    goToWalletSystemTRX: () -> Unit,
    goToWalletSots: (String) -> Unit,
    goToTXDetailsScreen: (Long) -> Unit,
) {
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val portfolio by viewModel.portfolio.collectAsStateWithLifecycle()
    val walletId by viewModel.walletId.collectAsStateWithLifecycle()
    val recent by viewModel.recentTransactions.collectAsStateWithLifecycle()
    val connection = LocalConnection.current

    val scope = rememberCoroutineScope()
    var hidden by rememberSaveable { mutableStateOf(false) }
    var showSendAssets by remember { mutableStateOf(false) }

    fun showWallet() {
        scope.launch { pagerState.animateScrollToPage(0) }
    }

    BackHandler(enabled = pagerState.currentPage == 1) { showWallet() }
    WalletPartialAlert(syncStatus, viewModel::dismissPartial)

    if (showSendAssets) {
        SendAssetSheet(
            tokens = portfolio.tokens,
            rate = portfolio.rate,
            hidden = hidden,
            onDismiss = { showSendAssets = false },
            onSelect = { address, token -> connection.whenOnline { goToSendWalletInfo(address, token) } },
        )
    }

    HorizontalPagerWalletInfoFeature(
        modifier = if (showSendAssets) Modifier.blur(1.7.dp) else Modifier,
        pagerState = pagerState,
        walletName = portfolio.walletName,
        tokens = portfolio.tokens,
        changes = portfolio.changes,
        rate = portfolio.rate,
        recentTransactions = recent.filter { it.walletId == walletId },
        hidden = hidden,
        refreshing = syncStatus.refreshing && connection.issue == null,
        onRefresh = {
            if (connection.issue == null) viewModel.refreshBalances()
            else {
                connection.retry()
                false
            }
        },
        onWalletClick = goToWalletSystem,
        onBack = ::showWallet,
        onShowHistory = { scope.launch { pagerState.animateScrollToPage(1) } },
        onTokenClick = goToWalletSots,
        onTransactionClick = goToTXDetailsScreen,
        history = {
            key(walletId) {
                val transactions = viewModel.historyPages.collectAsLazyPagingItems()
                WalletHistory(transactions, walletId, portfolio.rate, hidden, goToTXDetailsScreen)
            }
        },
    ) {
        WalletInfoCardInfoFeature(
            syncStatus = syncStatus,
            totalBalance = portfolio.totalBalance,
            hasValuation = portfolio.hasValuation,
            pricePercentage24h = portfolio.change24h,
            setIsOpenSheetChoiceTokenToSend = { showSendAssets = true },
            goToWalletSystemTRX = goToWalletSystemTRX,
            hidden = hidden,
            onToggleBalance = { hidden = !hidden },
        )
    }
}

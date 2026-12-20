package com.profpay.wallet.presentation.ui.screens.wallet

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.wallet.presentation.ui.connection.LocalConnection
import com.profpay.wallet.presentation.ui.feature.wallet.walletInfo.HorizontalPagerWalletInfoFeature
import com.profpay.wallet.presentation.ui.feature.wallet.walletInfo.SendAssetSheet
import com.profpay.wallet.presentation.ui.feature.wallet.walletInfo.WalletInfoCardInfoFeature
import com.profpay.wallet.presentation.ui.feature.wallet.walletInfo.WalletPartialAlert
import com.profpay.wallet.presentation.ui.shared.sharedPref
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
    goToWalletSots: () -> Unit,
    goToTXDetailsScreen: () -> Unit,
) {
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val walletName by viewModel.walletName.collectAsStateWithLifecycle()

    val tokensWithTotalBalance by viewModel.tokensWithTotalBalance.collectAsStateWithLifecycle()
    val totalBalance by viewModel.totalBalance.collectAsStateWithLifecycle()
    val totalPercentage24h by viewModel.totalPercentage24h.collectAsStateWithLifecycle()

    val transactionsByDate by viewModel.transactionsByDate.collectAsStateWithLifecycle()
    val addresses by viewModel.addresses.collectAsStateWithLifecycle()

    val rate by viewModel.trxUsdtRate.collectAsStateWithLifecycle()
    val changes by viewModel.changes24h.collectAsStateWithLifecycle()

    val connection = LocalConnection.current
    val quotes by viewModel.marketRevision.collectAsStateWithLifecycle()

    // Восстановление сети запускает HistorySync. Старый импорт может активировать адреса за TRX.
    LaunchedEffect(viewModel, connection.issue) {
        if (connection.issue == null) viewModel.syncTransactions()
    }

    LaunchedEffect(addresses) {
        viewModel.getWalletNameById()
        viewModel.loadTokensWithTotalBalance(addresses)
    }

    LaunchedEffect(tokensWithTotalBalance, quotes) {
        viewModel.calculateTotalBalance(tokensWithTotalBalance)
        viewModel.calculateTotalPercentage24h(tokensWithTotalBalance)
    }

    val preferences = sharedPref()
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
            tokens = tokensWithTotalBalance,
            rate = rate,
            hidden = hidden,
            onDismiss = { showSendAssets = false },
            onSelect = { address, token -> connection.whenOnline { goToSendWalletInfo(address, token) } },
        )
    }

    HorizontalPagerWalletInfoFeature(
        modifier = if (showSendAssets) Modifier.blur(1.7.dp) else Modifier,
        pagerState = pagerState,
        walletName = walletName.orEmpty(),
        tokens = tokensWithTotalBalance,
        changes = changes,
        rate = rate,
        transactions = transactionsByDate,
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
        onTokenClick = { name ->
            preferences.edit { putString("token_name", name) }
            goToWalletSots()
        },
        onTransactionClick = { id ->
            preferences.edit { putLong("transaction_id", id) }
            goToTXDetailsScreen()
        },
    ) {
        WalletInfoCardInfoFeature(
            syncStatus = syncStatus,
            totalBalance = totalBalance,
            hasValuation = rate.signum() > 0 ||
                tokensWithTotalBalance.none {
                    it.tokenName == "TRX" && it.balance.signum() > 0
                },
            pricePercentage24h = totalPercentage24h.takeIf {
                tokensWithTotalBalance.isNotEmpty() &&
                    tokensWithTotalBalance.all { token ->
                        token.balance.signum() == 0 || token.tokenName in changes
                    }
            },
            setIsOpenSheetChoiceTokenToSend = { showSendAssets = true },
            goToWalletSystemTRX = goToWalletSystemTRX,
            hidden = hidden,
            onToggleBalance = { hidden = !hidden },
        )
    }
}

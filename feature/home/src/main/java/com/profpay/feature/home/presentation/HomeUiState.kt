package com.profpay.feature.home.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.profpay.domain.transfer.model.WalletHistoryStatus
import com.profpay.domain.wallet.model.TransactionSummary

data class HomeUiState(
    val walletId: Long,
    val portfolio: WalletPortfolio,
    val recentTransactions: List<TransactionSummary> = emptyList(),
    val syncStatus: WalletHistoryStatus = WalletHistoryStatus(),
)

@Composable
fun WalletInfoViewModel.collectHomeState(): HomeUiState {
    val syncStatus by this.syncStatus.collectAsStateWithLifecycle()
    val portfolio by this.portfolio.collectAsStateWithLifecycle()
    val walletId by this.walletId.collectAsStateWithLifecycle()
    val recentTransactions by this.recentTransactions.collectAsStateWithLifecycle()

    return HomeUiState(walletId, portfolio, recentTransactions, syncStatus)
}

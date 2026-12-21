package com.profpay.wallet.presentation.viewmodel.wallet

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.profpay.core.common.di.IoDispatcher
import com.profpay.domain.market.model.BinanceSymbol
import com.profpay.domain.market.repository.ExchangeRatesLocalRepository
import com.profpay.domain.wallet.model.Transaction
import com.profpay.domain.wallet.repository.local.TransactionLocalRepository
import com.profpay.domain.wallet.repository.local.WalletProfileLocalRepository
import com.profpay.wallet.presentation.ui.navigation.Route
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class TXDetailsViewModel @Inject constructor(
    wallets: WalletProfileLocalRepository,
    transactions: TransactionLocalRepository,
    exchangeRates: ExchangeRatesLocalRepository,
    @param:IoDispatcher io: CoroutineDispatcher,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<Route.TransactionDetails>()
    val focusAml = route.focusAml

    private val details = route.transactionId?.takeIf { it > 0 }?.let { id ->
        transactions.observeById(id).map { transaction ->
            if (transaction == null) {
                TransactionDetailsState.Unavailable
            } else {
                TransactionDetailsState.Ready(
                    transaction = transaction,
                    walletName = wallets.getNameById(transaction.walletId),
                    trxRate = exchangeRates.getRate(BinanceSymbol.TRX_USDT.symbol),
                )
            }
        }
    } ?: flowOf(TransactionDetailsState.Unavailable)

    val state = details.flowOn(io)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TransactionDetailsState.Loading)
}

sealed interface TransactionDetailsState {
    data object Loading : TransactionDetailsState
    data object Unavailable : TransactionDetailsState
    data class Ready(
        val transaction: Transaction,
        val walletName: String?,
        val trxRate: Double,
    ) : TransactionDetailsState
}

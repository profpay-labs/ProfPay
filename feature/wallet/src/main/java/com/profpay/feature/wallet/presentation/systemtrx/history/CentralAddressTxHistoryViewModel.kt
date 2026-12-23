package com.profpay.feature.wallet.presentation.systemtrx.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.di.IoDispatcher
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.domain.wallet.repository.local.TransactionLocalRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class CentralAddressTxHistoryViewModel @Inject constructor(
    private val transactionLocalRepository: TransactionLocalRepository,
    centralAddressLocalRepository: CentralAddressLocalRepository,
    @IoDispatcher ioDispatcher: CoroutineDispatcher,
) : ViewModel() {
    @OptIn(ExperimentalCoroutinesApi::class)
    val history = centralAddressLocalRepository.observeSummary()
        .map { it?.address.orEmpty() to it?.trxBalance }
        .distinctUntilChanged()
        .flatMapLatest { (address, balance) ->
            if (address.isBlank()) return@flatMapLatest flowOf(CentralHistory("", null, emptyList()))

            combine(transfers(address, true), transfers(address, false)) { sent, received ->
                CentralHistory.from(address, balance, sent, received)
            }
        }
        .flowOn(ioDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), null)

    private fun transfers(address: String, isSender: Boolean) =
        transactionLocalRepository.observeByAddressAndToken(
            walletId = 0,
            address = address,
            tokenName = "TRX",
            isSender = isSender,
            isCentralAddress = true,
        )
}

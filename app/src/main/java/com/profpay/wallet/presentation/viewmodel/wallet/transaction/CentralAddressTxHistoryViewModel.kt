package com.profpay.wallet.presentation.viewmodel.wallet.transaction

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.profpay.core.common.di.IoDispatcher
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.domain.wallet.repository.local.TransactionLocalRepository
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.model.groupTransfersByDay
import dagger.hilt.android.lifecycle.HiltViewModel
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
import java.math.BigInteger
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

internal data class CentralHistory(
    val address: String,
    val balanceSun: BigInteger?,
    val days: List<CentralDay>,
)

internal data class CentralDay(
    val date: LocalDate,
    val transactions: List<TransactionSummary>,
    val changeSun: BigInteger?,
)

internal fun centralDays(
    address: String,
    sent: List<TransactionSummary>,
    received: List<TransactionSummary>,
    zone: ZoneId = ZoneId.systemDefault(),
): List<CentralDay> = groupTransfersByDay(sent, received, zone).map { (date, transactions) ->
    // Суммируем подтверждённые переводы в SUN. Перевод себе не меняет итог.
    val change = transactions.asSequence()
        .filter { it.statusCode == TransactionStatusCode.SUCCESS }
        .map { tx ->
            when {
                tx.senderAddress == tx.receiverAddress -> BigInteger.ZERO
                tx.receiverAddress == address -> tx.amount
                else -> -tx.amount
            }
        }
        .reduceOrNull(BigInteger::add)

    CentralDay(date, transactions, change)
}

@HiltViewModel
class CentralAddressTxHistoryViewModel @Inject constructor(
    private val transactionLocalRepository: TransactionLocalRepository,
    centralAddressLocalRepository: CentralAddressLocalRepository,
    @IoDispatcher ioDispatcher: CoroutineDispatcher,
) : ViewModel() {
    @OptIn(ExperimentalCoroutinesApi::class)
    internal val history = centralAddressLocalRepository.observeSummary()
        .map { it?.address.orEmpty() to it?.trxBalance }
        .distinctUntilChanged()
        .flatMapLatest { (address, balance) ->
            if (address.isBlank()) return@flatMapLatest flowOf(CentralHistory("", null, emptyList()))

            combine(transfers(address, true), transfers(address, false)) { sent, received ->
                CentralHistory(address, balance, centralDays(address, sent, received))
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

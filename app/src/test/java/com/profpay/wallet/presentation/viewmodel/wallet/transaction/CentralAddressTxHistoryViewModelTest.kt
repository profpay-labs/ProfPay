package com.profpay.wallet.presentation.viewmodel.wallet.transaction

import androidx.lifecycle.viewModelScope
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.TransactionType
import com.profpay.domain.wallet.model.local.CentralAddressSummary
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.domain.wallet.repository.local.TransactionLocalRepository
import com.profpay.feature.wallet.presentation.systemtrx.history.CentralAddressTxHistoryViewModel
import com.profpay.feature.wallet.presentation.systemtrx.history.CentralDay
import com.profpay.feature.wallet.presentation.systemtrx.history.CentralHistory
import io.mockk.every
import io.mockk.mockk
import java.math.BigInteger
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class CentralAddressTxHistoryViewModelTest {
    private val tx = TransactionSummary(
        walletId = 0, transactionId = 1, txId = "shared", senderAddress = "sender", receiverAddress = "central",
        tokenName = "TRX", amount = BigInteger.ONE, timestamp = Instant.parse("2026-11-24T21:00:00Z").toEpochMilli(),
        transactionDate = "2026-11-24", type = TransactionType.CENTRAL_ADDRESS,
        statusCode = TransactionStatusCode.SUCCESS, isProcessed = false,
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun clearsOldRowsWhenHistoryEmptiesOrTheAddressChanges() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        var model: CentralAddressTxHistoryViewModel? = null

        try {
            val address = CentralAddressSummary(address = "central", trxBalance = BigInteger.ONE, keyAvailable = false)
            val account = MutableStateFlow<CentralAddressSummary?>(address)
            val incoming = MutableStateFlow(listOf(tx))
            val addresses = mockk<CentralAddressLocalRepository>()
            val transfers = mockk<TransactionLocalRepository>()
            every { addresses.observeSummary() } returns account
            every { transfers.observeByAddressAndToken(0, any(), "TRX", true, true) } returns flowOf(emptyList())
            every { transfers.observeByAddressAndToken(0, "central", "TRX", false, true) } returns incoming
            every { transfers.observeByAddressAndToken(0, "new", "TRX", false, true) } returns flowOf(emptyList())

            model = CentralAddressTxHistoryViewModel(transfers, addresses, dispatcher)
            val history = model.history
            backgroundScope.launch { history.collect() }
            runCurrent()
            assertEquals(listOf(tx), history.value?.days?.single()?.transactions)

            incoming.value = emptyList()
            runCurrent()
            assertEquals(emptyList<CentralDay>(), history.value?.days)

            account.value = address.copy(address = "new", trxBalance = BigInteger.TEN)
            runCurrent()
            incoming.value = listOf(tx)
            runCurrent()
            assertEquals(CentralHistory("new", BigInteger.TEN, emptyList()), history.value)

            account.value = null
            runCurrent()
            assertEquals(CentralHistory("", null, emptyList()), history.value)
        } finally {
            model?.viewModelScope?.cancel()
            runCurrent()
            Dispatchers.resetMain()
        }
    }
}

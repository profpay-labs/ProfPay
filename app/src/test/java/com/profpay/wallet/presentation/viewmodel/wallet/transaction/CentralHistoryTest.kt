package com.profpay.wallet.presentation.viewmodel.wallet.transaction

import androidx.lifecycle.viewModelScope
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.TransactionType
import com.profpay.domain.wallet.model.local.CentralAddressSummary
import com.profpay.domain.wallet.repository.local.CentralAddressLocalRepository
import com.profpay.domain.wallet.repository.local.TransactionLocalRepository
import com.profpay.wallet.presentation.ui.feature.wallet.transaction.historyAmount
import io.mockk.every
import io.mockk.mockk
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
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.math.BigInteger
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class CentralHistoryTest {
    private val zone = ZoneId.of("Europe/Moscow")
    private val tx = TransactionSummary(
        walletId = 0, transactionId = 1, txId = "shared", senderAddress = "sender", receiverAddress = "central",
        tokenName = "TRX", amount = BigInteger.ONE, timestamp = Instant.parse("2026-11-24T21:00:00Z").toEpochMilli(),
        transactionDate = "2026-11-24", type = TransactionType.CENTRAL_ADDRESS,
        statusCode = TransactionStatusCode.SUCCESS, isProcessed = false,
    )

    @Test
    fun keepsDistinctEventsOfOneHashAndGroupsByLocalMidnight() {
        val other = tx.copy(transactionId = 2, timestamp = tx.timestamp - 1)
        val later = tx.copy(transactionId = 3, amount = 5_440_005.toBigInteger(), timestamp = tx.timestamp + 1)

        val days = centralDays("central", emptyList(), listOf(other, tx, later), zone)

        assertEquals(listOf(LocalDate.of(2026, 11, 25), LocalDate.of(2026, 11, 24)), days.map { it.date })
        assertEquals(listOf(later, tx), days.first().transactions)
        assertEquals("+5,440006 TRX", days.first().changeSun.historyAmount(false))
        assertEquals("+0,000001 TRX", days.last().changeSun.historyAmount(false))
    }

    @Test
    fun countsOnlyConfirmedChangesAndKeepsEveryStatusInHistory() {
        val sent = tx.copy(transactionId = 2, senderAddress = "central", receiverAddress = "other", amount = 2.toBigInteger())
        val self = tx.copy(transactionId = 3, senderAddress = "central")
        val unresolved = listOf(TransactionStatusCode.FAILED, TransactionStatusCode.UNKNOWN, TransactionStatusCode.PENDING)
            .mapIndexed { index, status -> tx.copy(statusCode = status, transactionId = index + 4L) }

        val day = centralDays("central", listOf(sent, self), listOf(self, tx) + unresolved, zone).single()

        assertEquals(6, day.transactions.size)
        assertEquals("−0,000001 TRX", day.changeSun.historyAmount(false))
        assertEquals("••••• TRX", day.changeSun.historyAmount(true))
        assertNull(centralDays("central", emptyList(), unresolved, zone).single().changeSun)
        assertEquals(BigInteger.ZERO, centralDays("central", listOf(self), listOf(self), zone).single().changeSun)
    }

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

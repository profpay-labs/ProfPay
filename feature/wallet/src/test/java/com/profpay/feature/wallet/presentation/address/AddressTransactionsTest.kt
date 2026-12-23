package com.profpay.feature.wallet.presentation.address

import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.TransactionType
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.feature.wallet.presentation.history.GroupedTransactions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.time.Instant
import java.time.ZoneId

class AddressTransactionsTest {
    private val cell = WalletAddressLocal(3, 1, "Tron", "cell3", "", false, 2, 2)
    private val main = WalletAddressLocal(1, 1, "Tron", "main", "", true, 0, 0)
    private val cells = listOf(main, cell).associateBy { it.address }
    private val tx = TransactionSummary(
        walletId = 1, transactionId = 1, txId = "same", senderAddress = main.address, receiverAddress = cell.address,
        tokenName = "TRX", amount = BigInteger.ONE, timestamp = Instant.parse("2026-11-24T21:15:00Z").toEpochMilli(),
        transactionDate = "2026-11-24", type = TransactionType.BETWEEN_YOURSELF,
        statusCode = TransactionStatusCode.SUCCESS, isProcessed = false,
    )

    private fun sotTitle(address: WalletAddressLocal): String =
        if (address == main) "Главная сота" else "Сота 3"

    @Test
    fun transferDirectionDependsOnTheOpenCellAndRetainsEachSun() {
        val received = tx.toAddressTransaction(cell, cells, ::sotTitle, Int::toString)
        val sent = tx.toAddressTransaction(main, cells, ::sotTitle, Int::toString)

        assertEquals("Главная сота → Сота 3", received.details)
        assertEquals("+0,000001 TRX", received.amount)
        assertEquals("−0,000001 TRX", sent.amount)
        assertTrue(received.showGeneralReceiveCard)
        assertFalse(sent.showGeneralReceiveCard)
        assertFalse(tx.copy(isProcessed = true).toAddressTransaction(cell, cells, ::sotTitle, Int::toString).showGeneralReceiveCard)
        assertFalse(tx.copy(receiverAddress = main.address).toAddressTransaction(main, cells, ::sotTitle, Int::toString).showGeneralReceiveCard)
    }

    @Test
    fun unconfirmedTransfersDoNotLookCreditedOrOfferToMoveFunds() {
        for (status in listOf(TransactionStatusCode.FAILED, TransactionStatusCode.PENDING, TransactionStatusCode.UNKNOWN)) {
            val model = tx.copy(statusCode = status).toAddressTransaction(cell, cells, ::sotTitle, Int::toString)
            assertFalse(model.showGeneralReceiveCard)
            assertEquals("0,000001 TRX", model.amount)
        }
    }

    @Test
    fun mergesOnlyIdenticalRowsAndGroupsByLocalCalendarDay() {
        val self = tx.copy(senderAddress = cell.address)
        val otherEvent = tx.copy(transactionId = 2, timestamp = tx.timestamp - 3_600_000)
        val result = GroupedTransactions.from(listOf(self), listOf(self, otherEvent), ZoneId.of("Europe/Moscow"))

        assertEquals(listOf(listOf(self), listOf(otherEvent)), result.all)
        assertEquals(listOf(listOf(self)), result.sender)
        assertEquals(result.all, result.receiver)
        assertEquals("0,000001 TRX", self.toAddressTransaction(cell, cells, ::sotTitle, Int::toString).amount)
    }
}

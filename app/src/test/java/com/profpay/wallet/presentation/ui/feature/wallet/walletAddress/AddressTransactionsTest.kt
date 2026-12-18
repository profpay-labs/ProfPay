package com.profpay.wallet.presentation.ui.feature.wallet.walletAddress

import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.TransactionType
import com.profpay.domain.wallet.model.local.WalletAddressLocal
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.model.GroupedTransactions
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.model.toUiModel
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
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

    @Test
    fun transferDirectionDependsOnTheOpenCellAndRetainsEachSun() {
        val received = tx.toUiModel(cell, cells)
        val sent = tx.toUiModel(main, cells)

        assertEquals("Главная сота → Сота 3", received.details)
        assertEquals("+0,000001 TRX", received.amount)
        assertEquals("−0,000001 TRX", sent.amount)
        assertTrue(received.showGeneralReceiveCard)
        assertFalse(sent.showGeneralReceiveCard)
        assertFalse(tx.copy(isProcessed = true).toUiModel(cell, cells).showGeneralReceiveCard)
        assertFalse(tx.copy(receiverAddress = main.address).toUiModel(main, cells).showGeneralReceiveCard)
    }

    @Test
    fun unconfirmedTransfersDoNotLookCreditedOrOfferToMoveFunds() {
        for (status in listOf(TransactionStatusCode.FAILED, TransactionStatusCode.PENDING, TransactionStatusCode.UNKNOWN)) {
            val model = tx.copy(statusCode = status).toUiModel(cell, cells)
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
        assertEquals("0,000001 TRX", self.toUiModel(cell, cells).amount)
    }
}

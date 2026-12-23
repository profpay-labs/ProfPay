package com.profpay.feature.wallet.presentation.systemtrx.history

import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.TransactionType
import com.profpay.feature.wallet.presentation.systemtrx.history.components.historyAmount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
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

        val days = CentralHistory.from("central", null, emptyList(), listOf(other, tx, later), zone).days

        assertEquals(listOf(LocalDate.of(2026, 11, 25), LocalDate.of(2026, 11, 24)), days.map { it.date })
        assertEquals(listOf(later, tx), days.first().transactions)
        assertEquals("+5,440006 TRX", days.first().changeSun.historyAmount(false))
        assertEquals("+0,000001 TRX", days.last().changeSun.historyAmount(false))
    }

    @Test
    fun countsOnlyConfirmedChangesAndKeepsEveryStatusInHistory() {
        val sent = tx.copy(
            transactionId = 2,
            senderAddress = "central",
            receiverAddress = "other",
            amount = 2.toBigInteger(),
        )
        val self = tx.copy(transactionId = 3, senderAddress = "central")
        val unresolved = listOf(TransactionStatusCode.FAILED, TransactionStatusCode.UNKNOWN, TransactionStatusCode.PENDING)
            .mapIndexed { index, status -> tx.copy(statusCode = status, transactionId = index + 4L) }

        val day = CentralHistory.from("central", null, listOf(sent, self), listOf(self, tx) + unresolved, zone).days.single()

        assertEquals(6, day.transactions.size)
        assertEquals("−0,000001 TRX", day.changeSun.historyAmount(false))
        assertEquals("••••• TRX", day.changeSun.historyAmount(true))

        val unresolvedOnly = CentralHistory.from("central", null, emptyList(), unresolved, zone)
        val selfOnly = CentralHistory.from("central", null, listOf(self), listOf(self), zone)

        assertNull(unresolvedOnly.days.single().changeSun)
        assertEquals(BigInteger.ZERO, selfOnly.days.single().changeSun)
    }
}

package com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.model

import com.profpay.domain.wallet.model.TransactionSummary
import java.time.Instant
import java.time.ZoneId

internal data class GroupedTransactions(
    val all: List<List<TransactionSummary>>,
    val sender: List<List<TransactionSummary>>,
    val receiver: List<List<TransactionSummary>>,
) {
    companion object {
        fun from(
            sent: List<TransactionSummary>,
            received: List<TransactionSummary>,
            zone: ZoneId = ZoneId.systemDefault(),
        ): GroupedTransactions {
            val days = groupTransfersByDay(sent, received, zone).values
            val sentIds = sent.mapTo(HashSet()) { it.transactionId }
            val receivedIds = received.mapTo(HashSet()) { it.transactionId }

            fun filtered(ids: Set<Long>) = days.map { day -> day.filter { it.transactionId in ids } }
                .filter { it.isNotEmpty() }

            return GroupedTransactions(days.toList(), filtered(sentIds), filtered(receivedIds))
        }
    }
}

internal fun groupTransfersByDay(
    sent: List<TransactionSummary>,
    received: List<TransactionSummary>,
    zone: ZoneId,
) = (sent + received)
    // Перевод себе попадает в обе выборки. У разных событий одного txId разные локальные ID.
    .distinctBy { it.transactionId }
    .sortedByDescending { it.timestamp }
    .groupBy { Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() }

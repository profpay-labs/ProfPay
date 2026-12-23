package com.profpay.feature.wallet.presentation.systemtrx.history

import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.feature.wallet.presentation.history.groupTransfersByDay
import java.math.BigInteger
import java.time.LocalDate
import java.time.ZoneId

data class CentralHistory(
    val address: String,
    val balanceSun: BigInteger?,
    val days: List<CentralDay>,
) {
    companion object {
        fun from(
            address: String,
            balanceSun: BigInteger?,
            sent: List<TransactionSummary>,
            received: List<TransactionSummary>,
            zone: ZoneId = ZoneId.systemDefault(),
        ): CentralHistory {
            val days = groupTransfersByDay(sent, received, zone).map { (date, transactions) ->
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

            return CentralHistory(address, balanceSun, days)
        }
    }
}

data class CentralDay(
    val date: LocalDate,
    val transactions: List<TransactionSummary>,
    val changeSun: BigInteger?,
)

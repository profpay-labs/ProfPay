package com.profpay.wallet.presentation.ui.components.feature.transaction

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.wallet.presentation.ui.feature.wallet.transaction.CACardHistoryTransactionsFeature
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.horizontalListsTrans.CardHistoryTransactionsForWAFeature
import com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.model.toUiModel

@Composable
internal fun UnifiedTransactionCard(
    transaction: TransactionSummary,
    type: TransactionCardType,
    modifier: Modifier = Modifier,
) {
    when (type) {
        is TransactionCardType.WA -> {
            val model = remember(transaction, type.cell, type.cells) {
                transaction.toUiModel(type.cell, type.cells)
            }
            CardHistoryTransactionsForWAFeature(
                model = model,
                onClick = { type.onDetails(transaction) },
                onAccept = { type.onAccept(transaction) },
                modifier = modifier,
            )
        }

        is TransactionCardType.CA -> CACardHistoryTransactionsFeature(
            transaction = transaction,
            address = type.address,
            hidden = type.hidden,
            onClick = { type.onDetails(transaction) },
            modifier = modifier,
        )
    }
}

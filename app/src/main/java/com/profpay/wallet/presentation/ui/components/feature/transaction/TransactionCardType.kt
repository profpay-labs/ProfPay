package com.profpay.wallet.presentation.ui.components.feature.transaction

import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.local.WalletAddressLocal

internal sealed interface TransactionCardType {
    class CA(
        val address: String,
        val hidden: Boolean,
        val onDetails: (TransactionSummary) -> Unit,
    ) : TransactionCardType

    class WA(
        val cell: WalletAddressLocal,
        val cells: Map<String, WalletAddressLocal>,
        val onDetails: (TransactionSummary) -> Unit,
        val onAccept: (TransactionSummary) -> Unit,
    ) : TransactionCardType
}

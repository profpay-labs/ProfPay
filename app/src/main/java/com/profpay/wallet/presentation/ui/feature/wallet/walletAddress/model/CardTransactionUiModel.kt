package com.profpay.wallet.presentation.ui.feature.wallet.walletAddress.model

import com.profpay.domain.wallet.model.TransactionStatusCode

internal data class CardTransactionUiModel(
    val title: String,
    val details: String,
    val amount: String,
    val time: String,
    val incoming: Boolean,
    val status: TransactionStatusCode,
    val betweenCells: Boolean,
    val showGeneralReceiveCard: Boolean,
)

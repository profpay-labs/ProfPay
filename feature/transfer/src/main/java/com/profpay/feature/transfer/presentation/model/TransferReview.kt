package com.profpay.feature.transfer.presentation.model

import com.profpay.domain.transfer.model.RecipientStatus
import com.profpay.domain.transfer.model.TransferAuthorization
import com.profpay.domain.transfer.model.TransferCosts
import java.math.BigDecimal

data class TransferReview(
    val transfer: SendQuote,
    val recipient: RecipientStatus? = null,
    val authorization: TransferAuthorization? = null,
) {
    private val costs = recipient?.let {
        TransferCosts(
            token = transfer.token,
            amount = transfer.amount,
            commission = transfer.commission,
            activationFee = it.activationFee ?: BigDecimal.ZERO,
        )
    }

    val receivedAmount: BigDecimal? = costs?.receivedAmount
    val canConfirm: Boolean get() = receivedAmount != null && receivedAmount.signum() > 0

    fun totalUsd(trxRate: BigDecimal): BigDecimal? = costs?.totalUsd(trxRate)
}

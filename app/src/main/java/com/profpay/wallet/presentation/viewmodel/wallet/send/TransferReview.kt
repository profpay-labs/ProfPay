package com.profpay.wallet.presentation.viewmodel.wallet.send

import com.profpay.domain.transfer.model.RecipientStatus
import com.profpay.domain.transfer.model.TransferAuthorization
import com.profpay.domain.transfer.model.TransferCosts
import com.profpay.wallet.presentation.ui.feature.wallet.send.bottomsheet.ModelTransferFromBS
import java.math.BigDecimal

internal data class TransferReview(
    val transfer: ModelTransferFromBS,
    val recipient: RecipientStatus? = null,
    val authorization: TransferAuthorization? = null,
) {
    private val costs = recipient?.let {
        TransferCosts(
            token = transfer.tokenName.tokenType,
            amount = transfer.amount,
            commission = transfer.commission,
            activationFee = it.activationFee ?: BigDecimal.ZERO,
        )
    }

    val receivedAmount: BigDecimal? = costs?.receivedAmount
    val canConfirm: Boolean get() = receivedAmount != null && receivedAmount.signum() > 0

    fun totalUsd(trxRate: BigDecimal): BigDecimal? = costs?.totalUsd(trxRate)
}

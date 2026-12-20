package com.profpay.wallet.presentation.viewmodel.wallet.send

import com.profpay.wallet.presentation.ui.feature.wallet.send.bottomsheet.ModelTransferFromBS
import com.profpay.wallet.presentation.viewmodel.dto.TokenName
import java.math.BigDecimal

internal data class RecipientStatus(
    val isContract: Boolean,
    val isActivated: Boolean,
    val activationFee: BigDecimal?,
    val feePayer: String? = null,
)

internal data class TransferReview(
    val transfer: ModelTransferFromBS,
    val recipient: RecipientStatus? = null,
) {
    // В TRX расходы уже входят во введённую сумму. В USDT комиссия оплачивается отдельно в TRX.
    val receivedAmount: BigDecimal? = when {
        recipient == null -> null
        transfer.tokenName == TokenName.TRX ->
            transfer.amount - transfer.commission - (recipient.activationFee ?: BigDecimal.ZERO)
        else -> transfer.amount
    }

    val canConfirm: Boolean get() = receivedAmount != null && receivedAmount.signum() > 0

    fun totalUsd(trxRate: BigDecimal): BigDecimal? {
        if (trxRate.signum() <= 0 || recipient == null) return null

        return when (transfer.tokenName) {
            TokenName.TRX -> transfer.amount * trxRate
            TokenName.USDT -> transfer.amount + transfer.commission * trxRate
        }
    }
}

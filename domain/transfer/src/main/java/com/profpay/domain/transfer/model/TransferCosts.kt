package com.profpay.domain.transfer.model

import com.profpay.domain.wallet.model.TokenType
import java.math.BigDecimal

data class TransferCosts(
    val token: TokenType,
    val amount: BigDecimal,
    val commission: BigDecimal,
    val activationFee: BigDecimal = BigDecimal.ZERO,
) {
    // В TRX расходы входят в сумму списания. Для USDT комиссия оплачивается отдельно в TRX.
    val receivedAmount: BigDecimal
        get() = when (token) {
            TokenType.TRX -> amount - commission - activationFee
            TokenType.USDT -> amount
        }

    fun totalUsd(trxRate: BigDecimal): BigDecimal? {
        if (trxRate.signum() <= 0) return null

        return when (token) {
            TokenType.TRX -> amount * trxRate
            TokenType.USDT -> amount + commission * trxRate
        }
    }
}

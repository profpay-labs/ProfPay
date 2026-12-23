package com.profpay.feature.transfer.presentation.model

import com.profpay.domain.transfer.model.EstimateCommissionResult
import com.profpay.domain.wallet.model.TokenType
import com.profpay.domain.wallet.model.local.AddressWithTokensLocal
import java.math.BigDecimal

data class SendQuote(
    val amount: BigDecimal,
    val token: TokenType,
    val addressReceiver: String,
    val addressSender: String,
    val commission: BigDecimal,
    val addressWithTokens: AddressWithTokensLocal?,
    val commissionResult: EstimateCommissionResult,
)

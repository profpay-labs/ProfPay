package com.profpay.domain.aml.usecase

import com.profpay.domain.aml.model.AmlPaymentQuote
import com.profpay.domain.aml.model.AmlRequestAuthorization
import java.math.BigInteger

interface PayAmlReport {
    suspend fun quote(authorization: AmlRequestAuthorization): AmlPaymentQuote?

    suspend fun pay(
        address: String,
        txId: String,
        tokenName: String?,
        confirmedQuote: AmlPaymentQuote? = null,
        automatic: Boolean = false,
        authorization: AmlRequestAuthorization,
        canSubmit: () -> Boolean = { true },
    ): AmlPaymentOutcome
}

sealed interface AmlPaymentOutcome {
    data object Accepted : AmlPaymentOutcome

    data object Pending : AmlPaymentOutcome

    data object Unavailable : AmlPaymentOutcome

    data object PayerChanged : AmlPaymentOutcome

    data class InsufficientBalance(
        val requiredSun: BigInteger,
    ) : AmlPaymentOutcome

    data class Rejected(
        val error: Throwable? = null,
    ) : AmlPaymentOutcome
}

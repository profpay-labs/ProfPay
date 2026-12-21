package com.profpay.domain.transfer.model

import java.math.BigDecimal

data class RecipientStatus(
    val isContract: Boolean,
    val isActivated: Boolean,
    val activationFee: BigDecimal?,
    val feePayer: String? = null,
)

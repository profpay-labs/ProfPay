package com.profpay.domain.aml.model

class AmlRequestAuthorization(
    val userId: Long,
    val walletAddress: String,
    val isCurrent: () -> Boolean,
)

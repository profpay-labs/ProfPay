package com.profpay.domain.aml.model

data class AmlPaymentQuote(
    val serviceFeeSun: Long,
    val bandwidthFeeSun: Long,
    val totalSun: Long,
    val paymentAddress: String,
    val payerAddress: String,
)

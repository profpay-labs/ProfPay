package com.profpay.data.aml.dto

import kotlinx.serialization.Serializable

@Serializable
data class AmlPaymentQuoteDto(
    val serviceFeeSun: Long,
    val bandwidthFeeSun: Long,
    val totalSun: Long,
    val paymentAddress: String,
)

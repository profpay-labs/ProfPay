package com.profpay.data.transfer.dto

import kotlinx.serialization.Serializable

@Serializable
internal data class TransferRequestStatusDto(
    val requestId: String,
    val state: String,
    val txId: String? = null,
    val mainStatus: String? = null,
    val commissionStatus: String? = null,
    val checkedAtMs: Long? = null,
)

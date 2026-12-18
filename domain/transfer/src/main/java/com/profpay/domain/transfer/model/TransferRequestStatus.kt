package com.profpay.domain.transfer.model

data class TransferRequestStatus(
    val requestId: String,
    val state: State,
    val txId: String?,
    val mainStatus: String?,
    val commissionStatus: String? = null,
    val checkedAtMs: Long? = null,
) {
    enum class State {
        NOT_FOUND, PROCESSING, BROADCASTED, CONFIRMED, FAILED, PARTIAL,
    }
}

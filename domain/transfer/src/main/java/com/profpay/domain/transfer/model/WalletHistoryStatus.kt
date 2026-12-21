package com.profpay.domain.transfer.model

data class WalletHistoryStatus(
    val lastSuccessAt: Long? = null,
    val unavailable: Boolean = false,
    val partial: TransferOutcome? = null,
    val requestId: String? = null,
    val refreshing: Boolean = false,
    val reserveHistoryUnavailable: Boolean = false,
    val balanceUnavailable: Boolean = false,
)

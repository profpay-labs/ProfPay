package com.profpay.domain.transfer.model

data class SyncFreshness(
    val lastSuccessAt: Long? = null,
    val unavailable: Boolean = false,
)

data class WalletHistoryStatus(
    val history: SyncFreshness = SyncFreshness(),
    val balances: SyncFreshness = SyncFreshness(),
    val reserve: SyncFreshness? = null,
    val partial: TransferOutcome? = null,
    val requestId: String? = null,
    val refreshing: Boolean = false,
)

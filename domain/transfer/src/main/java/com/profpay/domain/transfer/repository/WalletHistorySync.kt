package com.profpay.domain.transfer.repository

import com.profpay.domain.transfer.model.WalletHistoryStatus
import kotlinx.coroutines.flow.Flow

interface WalletHistorySync {
    val reserveAddress: Flow<String?>

    fun status(walletId: Long): Flow<WalletHistoryStatus>

    fun requestBalanceRefresh(walletId: Long): Boolean

    suspend fun dismissPartial(requestId: String)

    suspend fun observe(
        walletId: Long,
        autoAmlSince: () -> Long? = { null },
        onAutomaticAmlQueued: () -> Unit = {},
    )
}

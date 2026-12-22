package com.profpay.data.transfer.service

import com.profpay.domain.transfer.repository.PendingTransactionLocalRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PendingTransactionCleanup @Inject constructor(
    private val pendingTransactions: PendingTransactionLocalRepository,
) {
    suspend fun cleanupExpiredTransactions() {
        pendingTransactions.cleanupExpired(System.currentTimeMillis())
    }
}

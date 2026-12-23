package com.profpay.domain.transfer.usecase

import com.profpay.domain.transfer.repository.PendingTransactionLocalRepository
import javax.inject.Inject

class CleanupExpiredTransactions @Inject constructor(
    private val pendingTransactions: PendingTransactionLocalRepository,
) {
    suspend operator fun invoke() {
        pendingTransactions.cleanupExpired(System.currentTimeMillis())
    }
}

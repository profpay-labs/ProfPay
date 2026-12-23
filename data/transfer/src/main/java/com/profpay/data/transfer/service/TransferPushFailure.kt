package com.profpay.data.transfer.service

import androidx.room.withTransaction
import com.profpay.core.database.AppDatabase
import com.profpay.domain.transfer.repository.PendingTransactionLocalRepository
import com.profpay.domain.wallet.model.TransactionStatusCode
import javax.inject.Inject

class TransferPushFailure @Inject constructor(
    private val db: AppDatabase,
    private val pending: PendingTransactionLocalRepository,
) {
    suspend fun record(txId: String): Boolean = db.withTransaction {
        val attempts = db.getTransferAttemptDao()
        // История и заявки, которые ещё сверяются с TRON, имеют приоритет над push.
        if (attempts.tracked(txId) || db.getTransactionsDao().isTransactionSuccessful(txId)) return@withTransaction false

        attempts.finishPending(txId, TransactionStatusCode.FAILED.code, "Failed")
        pending.deleteByTxId(txId)
        true
    }
}

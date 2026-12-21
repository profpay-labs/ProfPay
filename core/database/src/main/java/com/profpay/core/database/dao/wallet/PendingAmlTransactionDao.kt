package com.profpay.core.database.dao.wallet

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.profpay.core.database.entities.wallet.PendingAmlTransactionEntity

@Dao
interface PendingAmlTransactionDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(pendingAmlTransactionEntity: PendingAmlTransactionEntity): Long

    @Query("UPDATE automatic_aml_jobs SET submissionStarted = 1 WHERE txId = :txId AND submissionStarted = 0")
    suspend fun markAutomaticSubmissionStarted(txId: String): Int

    @Transaction
    suspend fun reservePayment(payment: PendingAmlTransactionEntity, automatic: Boolean): Long {
        val claimed = markAutomaticSubmissionStarted(payment.txid)
        if (automatic && claimed == 0) return -1L
        if (blockingPaymentId(payment.txid) != null) return -1L

        return insert(payment)
    }

    @Query("UPDATE pending_aml_transactions SET is_successful = 1 WHERE tx_id = :txId")
    suspend fun markAsSuccessful(txId: String)

    @Query("UPDATE pending_aml_transactions SET is_error = 1 WHERE id = :paymentId AND is_successful = 0")
    suspend fun markAsError(paymentId: Long)

    // Пауза между отправкой и ответом сервера не доказывает, что оплаты не было.
    @Query(
        """
        SELECT id FROM pending_aml_transactions
        WHERE tx_id = :txId AND (is_error = 0 OR is_successful = 1)
        ORDER BY id DESC LIMIT 1
        """,
    )
    suspend fun blockingPaymentId(txId: String): Long?
}

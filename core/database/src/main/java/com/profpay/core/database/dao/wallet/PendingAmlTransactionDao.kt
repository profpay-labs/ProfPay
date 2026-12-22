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

    @Query(
        """
        UPDATE automatic_aml_jobs SET submissionStarted = 1
        WHERE txId = :txId AND (address = :address OR :address = '') AND (token = :token OR :token = '')
          AND submissionStarted = 0
        """,
    )
    suspend fun markAutomaticSubmissionStarted(txId: String, address: String, token: String): Int

    @Transaction
    suspend fun reservePayment(payment: PendingAmlTransactionEntity, automatic: Boolean): Long {
        if (blockingPayment(payment.txid, payment.address, payment.token) != null) return -1L
        val claimed = markAutomaticSubmissionStarted(payment.txid, payment.address, payment.token)
        if (automatic && claimed == 0) return -1L

        return insert(payment)
    }

    @Query(
        """
        UPDATE pending_aml_transactions SET is_successful = 1
        WHERE tx_id = :txId AND address = :address AND token = :token AND is_error = 0
        """,
    )
    suspend fun markAsSuccessful(txId: String, address: String = "", token: String = "")

    @Query("UPDATE pending_aml_transactions SET is_error = 1 WHERE id = :paymentId AND is_successful = 0")
    suspend fun markFailedPayment(paymentId: Long)

    @Query(
        """
        UPDATE automatic_aml_jobs SET submissionStarted = 0
        WHERE EXISTS (
            SELECT 1 FROM pending_aml_transactions p
            WHERE p.id = :paymentId AND p.is_error = 1 AND p.is_successful = 0
              AND p.tx_id = automatic_aml_jobs.txId AND p.address = automatic_aml_jobs.address
              AND p.token = automatic_aml_jobs.token
        )
        """,
    )
    suspend fun releaseFailedJob(paymentId: Long)

    @Transaction
    suspend fun markAsError(paymentId: Long) {
        markFailedPayment(paymentId)
        releaseFailedJob(paymentId)
    }

    // Записи со старой схемой не содержат адреса и продолжают блокировать повторную оплату.
    @Query(
        """
        SELECT * FROM pending_aml_transactions
        WHERE tx_id = :txId AND (is_error = 0 OR is_successful = 1)
          AND (address = :address OR address = '' OR :address = '')
          AND (token = :token OR token = '' OR :token = '')
        ORDER BY id DESC LIMIT 1
        """,
    )
    suspend fun blockingPayment(txId: String, address: String, token: String): PendingAmlTransactionEntity?

    suspend fun blockingPaymentId(txId: String): Long? = blockingPayment(txId, "", "")?.id
}

package com.profpay.core.database.dao.wallet

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.profpay.core.database.entities.wallet.TransferAttempt
import kotlinx.coroutines.flow.Flow

@Dao
interface TransferAttemptDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun claim(attempt: TransferAttempt): Long

    @Query("""SELECT * FROM transfer_attempts WHERE owner = :owner AND sender = :sender
              AND recipient = :recipient AND token = :token AND amount = :amount""")
    suspend fun find(owner: String, sender: String, recipient: String, token: String, amount: String): TransferAttempt?

    @Query("SELECT * FROM transfer_attempts WHERE requestId = :id")
    suspend fun byId(id: String): TransferAttempt?

    @Query("SELECT * FROM transfer_attempts WHERE owner = :owner AND outcome IS NULL")
    suspend fun pending(owner: String): List<TransferAttempt>

    @Query("""SELECT t.* FROM transfer_attempts t JOIN addresses a ON a.address = t.owner
              WHERE a.wallet_id = :walletId AND a.is_general_address = 1
              AND t.outcome IN ('ONLY_MAIN','ONLY_COMMISSION') ORDER BY t.rowid LIMIT 1""")
    fun partial(walletId: Long): Flow<TransferAttempt?>

    @Query("SELECT EXISTS(SELECT 1 FROM transfer_attempts WHERE txId = :txId) OR EXISTS(SELECT 1 FROM transactions WHERE tx_id = :txId AND status IN ('ONLY_MAIN','ONLY_COMMISSION'))")
    suspend fun tracked(txId: String): Boolean

    @Query("UPDATE transfer_attempts SET accepted = 1 WHERE requestId = :id")
    suspend fun accepted(id: String)

    @Query("UPDATE transfer_attempts SET accepted = 1, canonicalId = :canonicalId WHERE requestId = :id")
    suspend fun rememberAcceptance(id: String, canonicalId: String?)

    @Query("SELECT EXISTS(SELECT 1 FROM transfer_attempts WHERE sourceTransactionId = :id AND outcome IS NULL)")
    suspend fun hasPendingReceipt(id: Long): Boolean

    @Query("""
        SELECT reservedCommission FROM transfer_attempts
        WHERE commissionPayer = :payer AND outcome IS NULL AND reservedCommission IS NOT NULL
    """)
    suspend fun reservedCommissions(payer: String): List<String>

    @Query("UPDATE transfer_attempts SET outcome = :outcome WHERE requestId = :id AND outcome IS NULL")
    suspend fun finish(id: String, outcome: String): Int

    @Query("DELETE FROM transfer_attempts WHERE requestId = :id AND outcome IS NOT NULL")
    suspend fun dismiss(id: String)

    @Query("DELETE FROM transfer_attempts WHERE requestId = :id AND accepted = 0 AND outcome IS NULL")
    suspend fun deleteUnsubmitted(id: String): Int

    // История могла уже заменить локальную строку подтверждённым событием до ответа о комиссии.
    @Query("""UPDATE transactions SET status_code = :code, status = :outcome,
              commission = CASE WHEN :outcome = 'ONLY_MAIN' THEN '0' ELSE commission END
              WHERE transaction_id = (
                  SELECT t.transaction_id FROM transactions t JOIN transfer_attempts a ON t.tx_id = a.txId
                  WHERE a.requestId = :requestId AND a.sender = t.sender_address AND a.recipient = t.receiver_address
                  AND a.token = t.token_name AND t.wallet_id <> 0
                  ORDER BY t.transaction_id LIMIT 1
              )""")
    suspend fun recordPartial(requestId: String, code: Int, outcome: String)

    @Query(
        """
        UPDATE transactions SET status_code = :code, status = :label
        WHERE tx_id = :txId AND event_key = ''
            AND (status_code = 0 OR (status_code = 3 AND status = 'Unknown'))
        """,
    )
    suspend fun finishPending(txId: String, code: Int, label: String)
}

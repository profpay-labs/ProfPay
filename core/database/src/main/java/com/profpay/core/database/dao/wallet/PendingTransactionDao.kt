package com.profpay.core.database.dao.wallet

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.profpay.core.database.entities.wallet.PendingTransactionEntity

@Dao
interface PendingTransactionDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(pendingTransactionEntity: PendingTransactionEntity): Long

    @Query("SELECT EXISTS(SELECT 1 FROM pending_transaction WHERE tx_id = :txid)")
    suspend fun pendingTransactionIsExistsByTxId(txid: String): Boolean

    @Query("DELETE FROM pending_transaction WHERE tx_id = :txid")
    suspend fun deletePendingTransactionByTxId(txid: String)

    @Query("""
        DELETE FROM pending_transaction WHERE tx_id = :txid
        AND NOT EXISTS (SELECT 1 FROM transfer_attempts WHERE txId = :txid AND outcome IS NULL)
    """)
    suspend fun deleteUntracked(txid: String)

    @Transaction
    suspend fun cleanupExpired(currentTime: Long) {
        // Истечение резерва не определяет результат перевода. Позднее подтверждение обновит тот же ID.
        markExpiredHistoryUnknown(currentTime)
        deleteExpiredUntracked(currentTime)
    }

    @Query(
        """
        UPDATE transactions SET status = 'Unknown', status_code = 3
        WHERE transaction_id IN (
            SELECT history.transaction_id
            FROM pending_transaction p
            JOIN tokens token ON token.token_id = p.token_id
            JOIN addresses sender ON sender.address_id = token.address_id
            JOIN transactions history ON history.tx_id = p.tx_id
                AND history.wallet_id = sender.wallet_id
                AND history.sender_address_id = sender.address_id
                AND history.token_name = token.token_name
            WHERE history.status_code = 0 AND history.event_key = '' AND history.type IN (1, 2)
                AND NOT EXISTS (SELECT 1 FROM transfer_attempts t WHERE t.txId = p.tx_id)
            GROUP BY history.transaction_id
            HAVING MAX(p.timestamp + p.ttl_mills) < :currentTime
        )
        """,
    )
    suspend fun markExpiredHistoryUnknown(currentTime: Long)

    @Query(
        """
        DELETE FROM pending_transaction
        WHERE timestamp + ttl_mills < :currentTime
            AND NOT EXISTS (SELECT 1 FROM transfer_attempts t WHERE t.txId = pending_transaction.tx_id)
        """,
    )
    suspend fun deleteExpiredUntracked(currentTime: Long)
}

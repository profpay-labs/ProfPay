package com.profpay.core.database.dao.wallet

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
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

    @Query("""SELECT * FROM pending_transaction p WHERE timestamp + ttl_mills < :currentTime
              AND NOT EXISTS (SELECT 1 FROM transfer_attempts t WHERE t.txId = p.tx_id)""")
    suspend fun getExpiredTransactions(currentTime: Long): List<PendingTransactionEntity>
}

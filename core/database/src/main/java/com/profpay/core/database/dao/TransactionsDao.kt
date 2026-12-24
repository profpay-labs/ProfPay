package com.profpay.core.database.dao

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RewriteQueriesToDropUnusedColumns
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import com.profpay.core.database.entities.wallet.HistoryCursor
import com.profpay.core.database.entities.wallet.TransactionEntity
import com.profpay.core.database.entities.wallet.TransactionStatusCode
import com.profpay.core.database.models.TransactionModel
import kotlinx.coroutines.flow.Flow

@Dao
@RewriteQueriesToDropUnusedColumns
interface TransactionsDao {
    @Insert
    suspend fun insertRow(row: TransactionEntity)

    @Update
    suspend fun updateRow(row: TransactionEntity)

    @Query("SELECT position FROM history_cursors WHERE address = :address")
    suspend fun historyPosition(address: String): Long?

    @Upsert
    suspend fun saveHistoryPosition(cursor: HistoryCursor)

    @Query("SELECT * FROM transactions WHERE tx_id = :txId AND wallet_id = :walletId")
    suspend fun events(txId: String, walletId: Long): List<TransactionEntity>

    @Query("""
        SELECT * FROM transactions
        WHERE wallet_id = 0 AND receiver_address = :address AND sender_address <> :address
          AND token_name = 'TRX' AND status_code = 1
        ORDER BY timestamp DESC, transaction_id DESC
        LIMIT 1
    """)
    suspend fun latestReserveCredit(address: String): TransactionEntity?

    @Query("""
        DELETE FROM transactions
        WHERE tx_id = :txId AND wallet_id = :walletId AND status_code = 0 AND event_key = ''
    """)
    suspend fun deleteUnsubmittedTransfer(txId: String, walletId: Long): Int

    @Transaction
    suspend fun insertIfMissing(row: TransactionEntity): Boolean {
        // Ответ истории по адресу не содержит позиции лога. Не дублируем уже разобранную транзакцию.
        if (events(row.txId, row.walletId).isNotEmpty()) return false
        insertRow(row)
        return true
    }

    @Query("UPDATE transactions SET incoming_claimed = 1 WHERE tx_id = :txId AND wallet_id = :walletId")
    suspend fun markIncomingClaimed(txId: String, walletId: Long)

    @Query("""
        INSERT OR IGNORE INTO automatic_aml_jobs
            (txId, walletId, userId, address, token, createdAt, submissionStarted, retryAt, fromHistory)
        SELECT :txId, :walletId, user_id, :recipient, :token, :recordedAt,
               EXISTS (
                   SELECT 1 FROM pending_aml_transactions WHERE tx_id = :txId
                     AND (address = '' OR address = :recipient) AND (token = '' OR token = :token)
                     AND (is_error = 0 OR is_successful = 1)
               ), :recordedAt, :fromHistory
        FROM profile
        WHERE user_id > 0 AND EXISTS (SELECT 1 FROM wallet_profile WHERE id = :walletId)
        LIMIT 1
    """)
    suspend fun enqueueAutomaticAml(
        txId: String,
        walletId: Long,
        recipient: String,
        token: String,
        recordedAt: Long,
        fromHistory: Boolean,
    ): Long

    @Query("UPDATE transactions SET auto_aml_claimed = 1 WHERE tx_id = :txId AND wallet_id = :walletId")
    suspend fun markAutoAmlClaimed(txId: String, walletId: Long)

    @Transaction
    suspend fun claimAutomaticAml(row: TransactionEntity, fromHistory: Boolean): Boolean {
        val existing = events(row.txId, row.walletId)
        // Ранее обработанный push мог прийти при выключенной автопроверке.
        if (existing.isEmpty() || existing.any { it.autoAmlClaimed || (fromHistory && it.incomingClaimed) }) return false

        val id = enqueueAutomaticAml(
            row.txId, row.walletId, row.receiverAddress, row.tokenName,
            if (fromHistory) row.timestamp else System.currentTimeMillis(), fromHistory,
        )
        if (id == -1L) return false

        markAutoAmlClaimed(row.txId, row.walletId)
        return true
    }

    @Transaction
    suspend fun recordIncoming(row: TransactionEntity, enqueueAml: Boolean = false): Boolean {
        // История и push могут прийти в любом порядке. AML и активацию запускаем один раз на транзакцию.
        val existing = events(row.txId, row.walletId)
        mergeConfirmed(row, existing)
        if (existing.any { it.incomingClaimed }) return false
        markIncomingClaimed(row.txId, row.walletId)

        if (enqueueAml) {
            claimAutomaticAml(row, fromHistory = false)
        }

        return true
    }

    @Transaction
    suspend fun mergeConfirmed(row: TransactionEntity): Boolean =
        mergeConfirmed(row, events(row.txId, row.walletId))

    private suspend fun mergeConfirmed(row: TransactionEntity, rows: List<TransactionEntity>): Boolean {
        val hasEventKey = row.eventKey.isNotEmpty()
        if (hasEventKey && rows.any { it.eventKey == row.eventKey }) return false

        val matching = rows.filter { it.matchesTransfer(row) }
        if (!hasEventKey && matching.any { !it.isUnindexed() }) return false

        val previous = matching.firstOrNull { it.isUnindexed() }
        if (previous == null) {
            insertRow(row.copy(eventKey = row.eventKey.ifEmpty { row.unindexedKey() }))
            return true
        }

        if (!hasEventKey && previous.statusCode == TransactionStatusCode.SUCCESS.index) return false

        // Обновляем строку на месте: её ID уже может использоваться в деталях и заявках.
        updateRow(
            row.copy(
                eventKey = row.eventKey.ifEmpty { previous.eventKey },
                transactionId = previous.transactionId,
                isProcessed = previous.isProcessed,
                status = if (previous.status == "ONLY_MAIN") previous.status else row.status,
                incomingClaimed = previous.incomingClaimed,
                autoAmlClaimed = previous.autoAmlClaimed,
                serverResponseReceived = previous.serverResponseReceived,
                commission = previous.commission,
            ),
        )
        return true
    }

    @Query("SELECT EXISTS(SELECT * FROM transactions WHERE tx_id = :txid)")
    suspend fun transactionExistsViaTxid(txid: String): Int

    @Query(
        """
        SELECT *, DATE(timestamp / 1000, 'unixepoch') AS transaction_date
        FROM transactions
        WHERE wallet_id = :walletId
        ORDER BY timestamp DESC, transaction_id DESC
        LIMIT 3
        """,
    )
    fun observeRecentTransactions(walletId: Long): Flow<List<TransactionModel>>

    @Query(
        """
        SELECT *, DATE(timestamp / 1000, 'unixepoch') AS transaction_date
        FROM transactions
        WHERE wallet_id = :walletId
        ORDER BY timestamp DESC, transaction_id DESC
        """,
    )
    fun pageTransactions(walletId: Long): PagingSource<Int, TransactionModel>

    @Query(
        """
        SELECT t.transaction_id AS id, t.event_key AS eventKey, t.wallet_id AS walletId,
               sender.wallet_id = t.wallet_id AS outgoing,
               recipient.wallet_id = t.wallet_id AS incoming,
               t.sender_address AS sender, t.receiver_address AS recipient,
               t.token_name AS token, t.amount AS amount
        FROM transactions AS t
        LEFT JOIN addresses AS sender ON sender.address_id = t.sender_address_id
        LEFT JOIN addresses AS recipient ON recipient.address_id = t.receiver_address_id
        WHERE t.tx_id = :txId AND (
            EXISTS(SELECT 1 FROM wallet_profile WHERE id = t.wallet_id)
            OR (t.wallet_id = 0 AND t.type = 4 AND t.receiver_address =
                (SELECT address FROM central_address ORDER BY central_id LIMIT 1))
        )
        """,
    )
    fun notificationTransfers(txId: String): Flow<List<NotificationTransfer>>

    @Query("SELECT * FROM transactions WHERE transaction_id = :transactionId")
    fun getTransactionFlowById(transactionId: Long): Flow<TransactionEntity?>

    @Query("SELECT * FROM transactions WHERE transaction_id = :id")
    suspend fun transactionForReceipt(id: Long): TransactionEntity?

    @Query("UPDATE transactions SET is_processed = 1 WHERE transaction_id = :id")
    suspend fun transactionSetProcessedUpdateTrueById(id: Long)

    @Query("UPDATE transactions SET is_processed = 0 WHERE transaction_id = :id")
    suspend fun transactionSetProcessedUpdateFalseById(id: Long)

    @Query("UPDATE transactions SET is_processed = 0 WHERE tx_id = :txId")
    suspend fun transactionSetProcessedUpdateFalseByTxId(txId: String)

    @Query("UPDATE transactions SET is_processed = 1 WHERE tx_id = :txId")
    suspend fun transactionSetProcessedUpdateTrueByTxId(txId: String)

    @Transaction
    @Query(
        """
        SELECT *, DATE(ROUND(transactions.timestamp / 1000), 'unixepoch') AS transaction_date
        FROM transactions
        WHERE wallet_id = :walletId
          AND token_name = :tokenName
          AND (
            (:isSender = 1 AND sender_address = :address)
            OR
            (:isSender = 0 AND receiver_address = :address)
          )
          AND (
            :isCentralAddress = 0 OR type = 4
          )
        ORDER BY timestamp DESC
        """,
    )
    fun getTransactionsByAddressAndTokenFlow(
        walletId: Long,
        address: String,
        tokenName: String,
        isSender: Boolean,
        isCentralAddress: Boolean,
    ): Flow<List<TransactionModel>>

    @Query("SELECT * FROM transactions WHERE tx_id = :txId ORDER BY transaction_id LIMIT 1")
    suspend fun getTransactionByTxId(txId: String): TransactionEntity

    @Query("SELECT EXISTS(SELECT * FROM transactions WHERE tx_id = :txid AND status_code = 1)")
    suspend fun isTransactionSuccessful(txid: String): Boolean
}

data class NotificationTransfer(
    val id: Long,
    val eventKey: String,
    val walletId: Long,
    val outgoing: Boolean?,
    val incoming: Boolean?,
    val sender: String,
    val recipient: String,
    val token: String,
    val amount: String,
)

private const val UNINDEXED_EVENT_PREFIX = "unindexed:"

private fun TransactionEntity.isUnindexed(): Boolean =
    eventKey.isEmpty() || eventKey.startsWith(UNINDEXED_EVENT_PREFIX)

private fun TransactionEntity.matchesTransfer(other: TransactionEntity): Boolean =
    tokenName == other.tokenName && senderAddress == other.senderAddress &&
        receiverAddress == other.receiverAddress && amount == other.amount

// Резервный список TRC-20 не содержит номер лога. Ключ хранится до прихода точного события.
private fun TransactionEntity.unindexedKey(): String =
    "$UNINDEXED_EVENT_PREFIX$tokenName:$senderAddress:$receiverAddress:$amount"

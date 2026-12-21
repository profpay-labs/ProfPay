package com.profpay.domain.wallet.repository.local

import androidx.paging.PagingData
import com.profpay.domain.wallet.model.Transaction
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.model.TransactionStatusCode
import kotlinx.coroutines.flow.Flow

/**
 * Локальный репозиторий транзакций.
 */
interface TransactionLocalRepository {

    suspend fun insertIfMissing(transaction: Transaction): Boolean

    /** Возвращает true только при первой обработке входящего push для кошелька и транзакции. */
    suspend fun recordIncoming(transaction: Transaction, eventKey: String, enqueueAml: Boolean = false): Boolean

    suspend fun countByTxId(txId: String): Int

    fun observeRecent(walletId: Long): Flow<List<TransactionSummary>>

    fun historyPages(walletId: Long): Flow<PagingData<TransactionSummary>>

    fun observeById(transactionId: Long): Flow<Transaction?>

    suspend fun getByTxId(txId: String): Transaction

    fun observeByAddressAndToken(
        walletId: Long,
        address: String,
        tokenName: String,
        isSender: Boolean,
        isCentralAddress: Boolean,
    ): Flow<List<TransactionSummary>>

    suspend fun isPending(txId: String): Boolean

    suspend fun isSuccessful(txId: String): Boolean

    suspend fun updateStatusAndTimestamp(
        txId: String,
        statusCode: TransactionStatusCode,
        timestamp: Long,
    )

    suspend fun markAsProcessed(transactionId: Long)

    suspend fun markAsProcessedByTxId(txId: String)

    suspend fun markAsUnprocessed(transactionId: Long)

    suspend fun markAsUnprocessedByTxId(txId: String)

    suspend fun deleteByTxId(txId: String)
}

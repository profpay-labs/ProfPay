package com.profpay.domain.wallet.repository.local

import androidx.paging.PagingData
import com.profpay.domain.wallet.model.Transaction
import com.profpay.domain.wallet.model.TransactionSummary
import kotlinx.coroutines.flow.Flow

/**
 * Локальный репозиторий транзакций.
 */
interface TransactionLocalRepository {

    suspend fun insertIfMissing(transaction: Transaction): Boolean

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

    suspend fun isSuccessful(txId: String): Boolean

    suspend fun markAsProcessed(transactionId: Long)

    suspend fun markAsProcessedByTxId(txId: String)

    suspend fun markAsUnprocessed(transactionId: Long)

    suspend fun markAsUnprocessedByTxId(txId: String)

    suspend fun deleteByTxId(txId: String)
}

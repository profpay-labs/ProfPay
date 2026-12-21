package com.profpay.data.wallet.repository.local

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import com.profpay.core.database.dao.TransactionsDao
import com.profpay.data.wallet.local.mapper.TransactionMapper.toDomain
import com.profpay.data.wallet.local.mapper.TransactionMapper.toEntity
import com.profpay.domain.wallet.model.Transaction
import com.profpay.domain.wallet.model.TransactionStatusCode
import com.profpay.domain.wallet.model.TransactionSummary
import com.profpay.domain.wallet.repository.local.TransactionLocalRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TransactionLocalRepositoryImpl @Inject constructor(
    private val transactionsDao: TransactionsDao,
) : TransactionLocalRepository {

    override suspend fun insertIfMissing(transaction: Transaction): Boolean =
        transactionsDao.insertIfMissing(transaction.toEntity())

    override suspend fun recordIncoming(transaction: Transaction, eventKey: String, enqueueAml: Boolean): Boolean =
        transactionsDao.recordIncoming(transaction.toEntity().copy(eventKey = eventKey), enqueueAml)

    override suspend fun countByTxId(txId: String): Int {
        return transactionsDao.transactionExistsViaTxid(txId)
    }

    override fun observeRecent(walletId: Long): Flow<List<TransactionSummary>> {
        return transactionsDao.observeRecentTransactions(walletId)
            .map { list -> list.map { it.toDomain() } }
    }

    override fun historyPages(walletId: Long): Flow<PagingData<TransactionSummary>> {
        return Pager(
            config = PagingConfig(
                pageSize = 40,
                initialLoadSize = 40,
                prefetchDistance = 10,
                enablePlaceholders = false,
                maxSize = 200,
            ),
            pagingSourceFactory = { transactionsDao.pageTransactions(walletId) },
        ).flow.map { page -> page.map { it.toDomain() } }
    }

    override fun observeById(transactionId: Long): Flow<Transaction?> {
        return transactionsDao.getTransactionFlowById(transactionId)
            .map { it?.toDomain() }
    }

    override suspend fun getByTxId(txId: String): Transaction {
        return transactionsDao.getTransactionByTxId(txId).toDomain()
    }

    override fun observeByAddressAndToken(
        walletId: Long,
        address: String,
        tokenName: String,
        isSender: Boolean,
        isCentralAddress: Boolean,
    ): Flow<List<TransactionSummary>> {
        return transactionsDao.getTransactionsByAddressAndTokenFlow(
            walletId = walletId,
            address = address,
            tokenName = tokenName,
            isSender = isSender,
            isCentralAddress = isCentralAddress,
        ).map { list -> list.map { it.toDomain() } }
    }

    override suspend fun isPending(txId: String): Boolean {
        return transactionsDao.isTransactionPending(txId)
    }

    override suspend fun isSuccessful(txId: String): Boolean {
        return transactionsDao.isTransactionSuccessful(txId)
    }

    override suspend fun updateStatusAndTimestamp(
        txId: String,
        statusCode: TransactionStatusCode,
        timestamp: Long,
    ) {
        transactionsDao.updateStatusAndTimestampByTxId(statusCode.code, timestamp, txId)
    }

    override suspend fun markAsProcessed(transactionId: Long) {
        transactionsDao.transactionSetProcessedUpdateTrueById(transactionId)
    }

    override suspend fun markAsProcessedByTxId(txId: String) {
        transactionsDao.transactionSetProcessedUpdateTrueByTxId(txId)
    }

    override suspend fun markAsUnprocessed(transactionId: Long) {
        transactionsDao.transactionSetProcessedUpdateFalseById(transactionId)
    }

    override suspend fun markAsUnprocessedByTxId(txId: String) {
        transactionsDao.transactionSetProcessedUpdateFalseByTxId(txId)
    }

    override suspend fun deleteByTxId(txId: String) {
        transactionsDao.deleteTransactionByTxId(txId)
    }
}

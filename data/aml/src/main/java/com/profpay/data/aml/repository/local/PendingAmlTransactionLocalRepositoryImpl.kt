package com.profpay.data.aml.repository.local

import com.profpay.core.database.dao.wallet.PendingAmlTransactionDao
import com.profpay.data.aml.mapper.PendingAmlTransactionMapper.toEntity
import com.profpay.data.aml.mapper.PendingAmlTransactionMapper.toLocal
import com.profpay.domain.aml.model.local.PendingAmlTransactionLocal
import com.profpay.domain.aml.repository.PendingAmlTransactionLocalRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PendingAmlTransactionLocalRepositoryImpl @Inject constructor(
    private val pendingAmlTransactionDao: PendingAmlTransactionDao,
) : PendingAmlTransactionLocalRepository {

    override suspend fun insert(pendingTransaction: PendingAmlTransactionLocal, automatic: Boolean): Long =
        pendingAmlTransactionDao.reservePayment(pendingTransaction.toEntity(), automatic)

    override suspend fun markAsSuccessful(txId: String, address: String, token: String) {
        pendingAmlTransactionDao.markAsSuccessful(txId, address, token)
    }

    override suspend fun markAsError(paymentId: Long) {
        pendingAmlTransactionDao.markAsError(paymentId)
    }

    override suspend fun blockingPayment(txId: String, address: String, token: String): PendingAmlTransactionLocal? =
        pendingAmlTransactionDao.blockingPayment(txId, address, token)?.toLocal()
}

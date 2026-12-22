package com.profpay.domain.aml.repository

import com.profpay.domain.aml.model.local.PendingAmlTransactionLocal

/**
 * Локальный репозиторий ожидающих AML транзакций.
 */
interface PendingAmlTransactionLocalRepository {

    /**
     * Вставить новую ожидающую транзакцию.
     * @return ID вставленной записи
     */
    suspend fun insert(pendingTransaction: PendingAmlTransactionLocal, automatic: Boolean = false): Long

    /**
     * Отметить транзакцию как успешную.
     */
    suspend fun markAsSuccessful(txId: String, address: String, token: String)

    /**
     * Отметить отказ по конкретной попытке оплаты.
     */
    suspend fun markAsError(paymentId: Long)

    /**
     * Возвращает ID оплаты, по которой результат неизвестен или подтверждён.
     */
    suspend fun blockingPayment(txId: String, address: String, token: String): PendingAmlTransactionLocal?
}

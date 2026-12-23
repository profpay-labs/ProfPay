package com.profpay.domain.transfer.repository

interface NotificationOperationLookup {
    data class Operation(val id: Long, val systemTrx: Boolean)

    suspend fun isRecorded(key: String): Boolean

    // Запись истории может появиться позже уведомления. Возвращаем только однозначную цель.
    suspend fun awaitTransfer(
        key: String,
        txId: String,
        incoming: Boolean,
        eventKey: String?,
    ): Operation?
}

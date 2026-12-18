package com.profpay.domain.transfer.model

/**
 * Параметры для создания перевода
 */
data class CreateTransferParams(
    val userId: Long,
    val txId: String,
    val requestId: String,
    val token: TransferToken,
    val transactionData: TransactionData,
    val commissionData: TransferCommissionData,
)

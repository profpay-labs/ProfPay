package com.profpay.core.database.entities.wallet

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "transfer_attempts",
    indices = [Index(value = ["owner", "sender", "recipient", "token", "amount"], unique = true)],
)
data class TransferAttempt(
    @PrimaryKey val requestId: String,
    val owner: String,
    val sender: String,
    val recipient: String,
    val token: String,
    val amount: String,
    val txId: String,
    val expiresAt: Long,
    val accepted: Boolean = false,
    val outcome: String? = null,
    val canonicalId: String? = null,
    val sourceTransactionId: Long? = null,
    val commissionPayer: String? = null,
    val reservedCommission: String? = null,
)

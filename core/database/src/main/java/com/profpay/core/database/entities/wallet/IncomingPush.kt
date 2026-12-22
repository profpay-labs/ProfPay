package com.profpay.core.database.entities.wallet

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "incoming_push",
    indices = [
        Index(
            value = ["txId", "eventKey", "sender", "recipient", "token", "amount", "blockTimestamp", "walletId"],
            unique = true,
            name = "index_incoming_push_claim",
        ),
        Index(value = ["retryAt", "id"]),
    ],
)
data class IncomingPush(
    val txId: String,
    val eventKey: String,
    val sender: String,
    val recipient: String,
    val token: String,
    val amount: String,
    val blockTimestamp: Long,
    val walletId: Long,
    val appId: String?,
    val allowPayments: Boolean,
    val receivedAt: Long,
    val retryAt: Long,
    val verifiedKey: String? = null,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
)

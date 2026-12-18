package com.profpay.core.database.entities.wallet

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "balance_refresh", indices = [Index(value = ["owner", "address", "token"], unique = true)])
data class BalanceRefresh(
    val owner: String,
    val address: String,
    val token: String,
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
)

@Entity(tableName = "wallet_sync")
data class WalletSync(
    @PrimaryKey val owner: String,
    val lastSuccessAt: Long?,
    val unavailable: Boolean,
)

@Entity(tableName = "shown_notifications")
data class ShownNotification(@PrimaryKey val eventId: String)

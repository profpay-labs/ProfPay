package com.profpay.core.database.entities.wallet

import androidx.room.ColumnInfo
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
    val balanceLastSuccessAt: Long? = null,
    @ColumnInfo(defaultValue = "0") val balanceUnavailable: Boolean = false,
    val reserveAddress: String? = null,
    val reserveLastSuccessAt: Long? = null,
    @ColumnInfo(defaultValue = "0") val reserveUnavailable: Boolean = false,
)

@Entity(tableName = "shown_notifications")
data class ShownNotification(@PrimaryKey val eventId: String)
